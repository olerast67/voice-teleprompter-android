import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: environment variables (CI) or the gitignored keystore.properties (local). Without them the release
// APK is left unsigned — never signed with a debug key.
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun signingValue(env: String, prop: String): String? = System.getenv(env) ?: keystoreProps.getProperty(prop)

val releaseStoreFile = signingValue("SUFLYOR_KEYSTORE_FILE", "storeFile")

android {
    sourceSets.getByName("release").java.srcDir("src/noNetwork/java")
    sourceSets.getByName("debug").java.srcDir("src/noNetwork/java")
    namespace = "com.olerast.suflyor"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.olerast.suflyor"
        minSdk = 29
        targetSdk = 36
        versionCode = 30
        versionName = "0.30"
        ndk {
            abiFilters += providers.gradleProperty("suflyor.abis")
                .orElse("arm64-v8a")
                .get()
                .split(",")
                .map { it.trim() }
        }
        // Russian, English and Turkish models are inside the APK; the online build leaves them out (see below).
        buildConfigField("boolean", "BUNDLED_MODELS", "true")
        // Only the online build may connect (speech packs, app updates, scripts from Telegram); see src/online/AndroidManifest.xml.
        buildConfigField("boolean", "NETWORK", "false")
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = signingValue("SUFLYOR_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("SUFLYOR_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("SUFLYOR_KEY_PASSWORD", "keyPassword")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // Installs next to the release app, so testing never touches the real script library.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // Suflyor-<version>-online.apk, the main download: the release build without speech models (about 100 MB
        // smaller) and with the internet permission (src/online/AndroidManifest.xml). Every language, Russian, English
        // and Turkish too, is a speech pack downloaded from Settings with one tap; the app installs its own updates and
        // takes scripts from the Telegram bot. The release build is Suflyor-<version>-offline.apk: models inside, no
        // network. Same package and key, so either installs over the other and keeps the scripts.
        create("online") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            versionNameSuffix = "-online"
            buildConfigField("boolean", "BUNDLED_MODELS", "false")
            buildConfigField("boolean", "NETWORK", "true")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        // The speech model is read straight from assets; keep it uncompressed so loading is fast.
        noCompress += listOf("onnx")
        // Only the app's own languages: library strings (Compose, Material) otherwise show up in a third language.
        localeFilters += listOf("en", "ru", "tr", "pt-rBR", "ko", "es", "sv", "da", "de", "it", "pl", "fr", "zh-rCN", "uk", "th", "bn", "ro", "zh-rTW", "ja", "nb", "in")
    }

    packaging {
        jniLibs {
            // The JNI library links only onnxruntime; sherpa-onnx's C and C++ API libraries are not used.
            excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
            // The libraries come already stripped. A computer with the NDK would strip them again and change
            // libonnxruntime.so, so the APK would differ from the one GitHub builds without the NDK.
            keepDebugSymbols += "**/*.so"
        }
    }

    // CI runs lintDebug and lintOnline: new problems fail the build, the ones known when lint was added sit in the baseline.
    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
        checkReleaseBuilds = false
    }

    // No encrypted dependency blob for Google in the APK: keeps builds reproducible and scanners quiet.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    // The manifest configures InitializationProvider directly, including in builds without WorkManager.
    implementation("androidx.startup:startup-runtime:1.1.1")
    add("onlineImplementation", "androidx.work:work-runtime:2.10.1")
    // sherpa-onnx v1.13.8 (Apache-2.0), downloaded by fetchSpeechAssets.
    implementation(files("libs/sherpa-onnx-1.13.8.aar"))

    // 2026.06.01 = Compose 1.11 / Material3 1.4: the last line that builds with AGP 9.0 and compileSdk 36.
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")

    testImplementation("junit:junit:4.13.2")
    // The real org.json for JVM tests: android.jar only has stubs that throw.
    testImplementation("org.json:json:20260814")
}

// ---- Speech engine, Russian, English and Turkish models -------------------------------------------------------
// Not stored in git (about 155 MB of binaries): downloaded once from their official sources, pinned to exact revisions and
// checked by SHA-256. Licenses: see THIRD_PARTY_NOTICES.md.

private val modelBase =
    "https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16/resolve/31fa603e4f31279c6e1f7600fed13dc4312663ab"

private val enModelBase =
    "https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26/resolve/672fbf1b30579d6585301139bb363f42a0ad4a24"

// Turkish: there is no k2-fsa Turkish streaming model, so this is seda-v0.2-tiny (CC BY-SA 4.0), a plain sherpa-onnx
// streaming Zipformer2 transducer (4.5M parameters, int8). Its c16/ export uses 0.32 s chunks, like the English model.
private val trModelBase =
    "https://huggingface.co/atasoglu/seda-v0.2-tiny/resolve/7a6fd02a9134bf7c2847b03fe2de9435c3b74f67"

private val speechAssets = listOf(
    Triple(
        "libs/sherpa-onnx-1.13.8.aar",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.8/sherpa-onnx-1.13.8.aar",
        "633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96",
    ),
    Triple("src/main/assets/asr-ru/encoder.int8.onnx", "$modelBase/encoder.int8.onnx", "e0db705e94ec35d803b1df4f40cda23d064e1142977c80ab288430b109777a9d"),
    Triple("src/main/assets/asr-ru/decoder.onnx", "$modelBase/decoder.onnx", "89b3088a9e20e1ef7f2e85ce1a3478afe6a9c4ac57369cabcc4beb8e95328ea0"),
    Triple("src/main/assets/asr-ru/joiner.int8.onnx", "$modelBase/joiner.int8.onnx", "b55784b071ab7512eab4c7c44e4f5478284ef33c83562cc6a249b972515a31e5"),
    Triple("src/main/assets/asr-ru/tokens.txt", "$modelBase/tokens.txt", "93bbbc0bae6b78c0bbb743d4aa9fded3bb5ff3aac5f0200e3a769a5a05e0fdf6"),
    // The model's BPE vocabulary for script-word hints; its pieces match tokens.txt.
    Triple(
        "src/main/assets/asr-ru/bpe.vocab",
        "https://huggingface.co/alphacep/vosk-model-small-streaming-ru/resolve/e18123ee13f694036a1eea82eb43f9895387cb59/lang/unigram_500.vocab",
        "b159479dd209823a82698ea4092b2627272d96fbe616b91409ed02bc6cfb8df4",
    ),
    // English: streaming Zipformer trained on LibriSpeech (icefall 2023-05-17, 320 ms chunks), int8 encoder and joiner.
    Triple("src/main/assets/asr-en/encoder.int8.onnx", "$enModelBase/encoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx", "563fde436d16cf7607cf408cd6b30909819d03162652ef389c2450ced3f45ac1"),
    Triple("src/main/assets/asr-en/decoder.onnx", "$enModelBase/decoder-epoch-99-avg-1-chunk-16-left-128.onnx", "7bf787f90b194b307e5a4ad6a34fadb4e748304c35f78a8d66358a05b13ee6ef"),
    Triple("src/main/assets/asr-en/joiner.int8.onnx", "$enModelBase/joiner-epoch-99-avg-1-chunk-16-left-128.int8.onnx", "d944208d660d67c8d72cd2acaeac971fa5ceb8c80e76c1968148846fedd6e297"),
    Triple("src/main/assets/asr-en/tokens.txt", "$enModelBase/tokens.txt", "49e3c2646595fd907228b3c6787069658f67b17377c60aeb8619c4551b2316fb"),
    // The same LibriSpeech BPE-500 vocabulary (its model file equals the one in the repo above), for script-word hints.
    Triple(
        "src/main/assets/asr-en/bpe.vocab",
        "https://huggingface.co/csukuangfj/icefall-asr-librispeech-conformer-ctc-jit-bpe-500-2021-11-09/resolve/66448a2164b7a67cc4d2118a2f1b2709d9fde148/data/lang_bpe_500/unigram_500.vocab",
        "28c02989b3cd8c2ffa974b1e33f97ec6cded170bda622ca627b7330b41c6c827",
    ),
    // Turkish: lowercase spoken-form output, numbers as words. The repository has no BPE vocabulary, so no hotwords.
    Triple("src/main/assets/asr-tr/encoder.int8.onnx", "$trModelBase/c16/encoder.int8.onnx", "1a342823d6dfd9e3d8bb8377fc9002f3f42119d1a330c357ab48d85db521b46f"),
    Triple("src/main/assets/asr-tr/decoder.onnx", "$trModelBase/c16/decoder.onnx", "5e30aa55ec9a83b7ca8fa830cee654b1336d3b67ac32ec4219c260204b7ab7ad"),
    Triple("src/main/assets/asr-tr/joiner.int8.onnx", "$trModelBase/c16/joiner.int8.onnx", "fff218a9176204908377193313caf01496dd673022cb79347deeb0a195ad8633"),
    // The chunk exports share the root's tokens (same weights, same 500 BPE units).
    Triple("src/main/assets/asr-tr/tokens.txt", "$trModelBase/tokens.txt", "f6e134fa357558d0c4ab56fbe380323c30e3d50a13fe402a68328d5a13c2236b"),
)

private fun sha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private fun download(url: String, to: File) {
    var lastError: Exception? = null
    repeat(3) { attempt ->
        try {
            val conn = URI(url).toURL().openConnection() as HttpURLConnection
            conn.connectTimeout = 30_000
            conn.readTimeout = 60_000
            conn.instanceFollowRedirects = true
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
            return
        } catch (e: Exception) {
            lastError = e
            if (attempt < 2) Thread.sleep(2_000L * (attempt + 1))
        }
    }
    throw GradleException("Could not download $url", lastError)
}

val fetchSpeechAssets by tasks.registering {
    group = "build setup"
    description = "Downloads the speech recognition library and the speech models (not stored in git)."
    val dir = layout.projectDirectory.asFile
    doLast {
        for ((path, url, sha) in speechAssets) {
            val target = File(dir, path)
            if (target.exists() && sha256(target) == sha) continue
            target.parentFile.mkdirs()
            logger.lifecycle("Downloading $url")
            val part = File(target.parentFile, target.name + ".part")
            download(url, part)
            val got = sha256(part)
            if (got != sha) {
                part.delete()
                throw GradleException("Checksum mismatch for $path: expected $sha, got $got")
            }
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

tasks.named("preBuild") { dependsOn(fetchSpeechAssets) }

// The online build packs no model folders (asr-ru, asr-en, asr-tr); they stay in src/main/assets for the other builds.
androidComponents {
    onVariants(selector().withBuildType("online")) { variant ->
        variant.androidResources.ignoreAssetsPatterns.add("<dir>asr-*")
    }
}
