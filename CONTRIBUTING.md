# Contributing

Thanks for wanting to make Suflyor better! Bug reports, testing on your phone, translations and code are all welcome.

## Your first pull request

Open tasks for newcomers have the [good first issue](https://github.com/olerast67/voice-teleprompter-android/labels/good%20first%20issue) label. Each one names the files to change and how to check the result. Translations have the [translation](https://github.com/olerast67/voice-teleprompter-android/labels/translation) label and need no Android Studio: the strings are XML files you can edit in the browser.

1. Write in the issue that you want it, in any words: "I'll take it", "/take", "Can I work on this?" or "беру". A workflow assigns it to you right away, so two people don't do the same work. If you can't finish, write that too, and the issue goes back to the list. After 7 days without a pull request the bot asks how it is going, and after 14 days it puts the issue back on the list; a draft pull request with part of the work keeps it yours.
   You can claim up to 7 tasks in any 24 hours. Each slot opens up 24 hours after the bot assigns the task, even if you finish it sooner. This limit applies only to task assignments. You can open as many pull requests as you need.
2. Fork the repository, make a branch, change the files.
3. Open a pull request and add `Closes #<issue number>` to its description.
4. The CI build runs the unit tests and lint on every pull request. If it fails, the log is under **Details** next to the check. Ask in the pull request if the error is unclear.
5. When the build passes, its APK is on the check's **Summary** page under **Artifacts** (you need to be signed in to GitHub). It installs next to the regular app as "Suflyor debug", so your scripts in the regular app stay as they are. Testers can install it from there too.

I reply to issues and review pull requests within a few days.

## Reporting bugs

Open an issue using the **Bug report** form. The most useful thing you can attach is the app log: **Settings → About → Log → Share** (Настройки → О приложении → Журнал → Поделиться). It shows what the microphone and the speech recognizer were doing, and the device model and Android version.

Phones differ a lot (Samsung, Xiaomi, Honor…), so "works on my phone / doesn't on mine" reports are valuable too. The **Phone report** form asks for this; the app opens it with your phone's model filled in from **Settings → Help the project → Report how it works on your phone**.

## Building

You need JDK 17 and the Android SDK (platform 36). On first build Gradle downloads the speech library (about 50 MB) and the Russian, English and Turkish models and checks their SHA-256.

```bash
./gradlew assembleDebug testDebugUnitTest
```

By default, the APK targets `arm64-v8a`. To build for an x86-64 Android emulator, specify the ABI using the `suflyor.abis` Gradle property:

```bash
./gradlew assembleDebug -Psuflyor.abis=x86_64
```

Multiple ABIs can be specified as a comma-separated list.

On Windows you can also use `.\build.ps1` and `.\install.ps1`. They read `sdk.dir` and `jdk.dir` from `local.properties`.

Release builds (`./gradlew assembleRelease assembleOnline`) are signed only when a key is configured, through `keystore.properties` or the `SUFLYOR_*` environment variables; without one they come out unsigned. See [RELEASING.md](RELEASING.md).

## How voice following works

```mermaid
flowchart LR
    Mic["Microphone"] --> ASR["sherpa-onnx or tinyasr<br/>streaming recognizer<br/>(on the phone)"]
    ASR -->|"last recognized words"| Tracker["Script tracker<br/>fuzzy local alignment<br/>over the whole script"]
    Tracker -->|"position"| View["Prompter window<br/>over the camera app"]
    Script["Your script"] --> Tracker
```

The tracker (`track/ScriptTracker.kt`) aligns the last few recognized words against the entire script. It keeps only matches that end on one of the last two words said (the newest counts more), and weighs every word by how rare it is in the script. Small steps forward need a single good match. Going back to a nearby line needs about two words from its start. A far jump needs at least three words and a clear lead over every other place in the script; unless four or more rare words match, it also waits for the next update to agree. [docs/tracker-metrics.md](docs/tracker-metrics.md) has the measurements.

The code: `ui` holds the Compose screens, `overlay` the floating window, accessibility service and Quick Settings tile, `speech` the microphone and recognizer, `session` the session engine and foreground service, `doc` the importers, `script` word normalization and phrase layout, `inbox` the Telegram client. The bot's server is in `server/`.

## Code

- **Language and UI.** Kotlin with Jetpack Compose; the floating window uses plain Views because it lives in the accessibility service.
- **Where logic lives.** Keep the logic that can run on the JVM (importers, text layout, voice tracker) free of Android APIs and cover it with unit tests in `app/src/test`. The tracker has a random stress test; a change to `ScriptTracker` must keep it passing.
- **Style.** Match the surrounding code; comments explain *why*, not *what*.
- **No emojis** in the app's text, the docs, the website, commit messages or release notes; a heart next to a donation link is the only exception. Where a picture helps, use an icon (a vector drawable in the app, an inline SVG on the website).
- **Pull requests.** One topic per pull request. Describe how you tested it and on which phone.

## Translating the interface

The interface is in English, Russian, Turkish, Brazilian Portuguese, Korean, Spanish, German, French, Italian, Swedish, Polish, Simplified Chinese, Ukrainian, Thai, Bengali, Romanian, Norwegian Bokmål, Japanese, Traditional Chinese, Indonesian and Danish. The voice following works in 42 languages, and speakers of 25 of them see the menus in English. A translation is about 390 short strings in six files.

1. Copy the folder `app/src/main/res/values` to `values-<code>`, for example `values-es`, `values-de` or `values-zh-rCN`. Delete `colors.xml` and `themes.xml` from the copy. With Python, `python tools/new_translation.py es` does this step and step 4 for you.
2. Translate the text between the tags. Leave out every string marked `translatable="false"`: those are brand names. Keep placeholders such as `%1$s` and `%d`, and escape apostrophes as `\'`.
3. In `<plurals>`, write the forms your language uses. Lint checks this: Russian needs `one`, `few`, `many` and `other`, Chinese only `other`.
4. Add the language to `app/src/main/res/xml/locales_config.xml` and to `localeFilters` in `app/build.gradle.kts`. Without these two lines the APK leaves your strings out.
5. Lint fails the build if any string is missing, so translate all of them before marking the pull request ready. A draft pull request with part of the work is fine.

To check it on a phone with Android 13 or newer, choose the language in **Settings → Apps → Suflyor → Language**. The `values-pt-rBR` and `values-tr` folders are finished translations to compare with.

The store description lives in `fastlane/metadata/android/<locale>/`. Translating it is a separate, optional pull request.

## Languages

The recognizer is sherpa-onnx, which has streaming models for many languages. English and Russian show the pattern for adding one:

1. **Model.** Add its files to `fetchSpeechAssets` in `app/build.gradle.kts` (pinned revision and SHA-256) under `assets/asr-<code>/`, and its config to `SherpaAsr.create`. Check the license allows redistribution in a GPL-3.0 app and add it to THIRD_PARTY_NOTICES.md.
2. **Speech rules.** Add an entry to `SpeechLang` and a normalizer like `script/EnglishNorm.kt`: how words are split and normalized, stop words, fillers, word weights, stems and similarity, abbreviations. Russian (`TextNorm`) must stay byte-identical: `RussianGoldenTest` guards it.
3. **Tests.** A tracker test like `EnglishTrackerTest` and a stress test in `TrackerStressTest.kt` with the language's own recognizer noise.
4. **Interface** (optional, separately): `values-<code>/strings*.xml` and the language in `res/xml/locales_config.xml` and `localeFilters`.

The second engine is [tinyasr](https://github.com/dkaraush/tinyasr) with Telegram's models, for languages that sherpa-onnx has no small streaming model for; Hindi (`script/HindiNorm.kt`) shows the pattern. Its model goes into a speech pack: add it to `TINYASR` in `tools/speech-packs/build.py`. The native library is kept in git, and `tools/tinyasr/build.py` rebuilds it.

Open an issue first so we can plan it together.

## License

By contributing you agree that your contribution is licensed under the GPL-3.0, like the rest of the project.
