package com.olerast.suflyor.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.speech.SpeechPack
import com.olerast.suflyor.speech.SpeechPacks
import java.util.Locale

/** What the screens show about speech packs; MainActivity changes it when a pack is installed. */
object SpeechPackUi {
    /** Bumped after an install or delete: the screens re-read what is on disk. */
    var version by mutableIntStateOf(0)

    /** The button's text while a pack is downloaded, copied or checked ("Downloading… 45 MB of 150 MB"), null otherwise. */
    var installing by mutableStateOf<String?>(null)

    private var deleting by mutableStateOf(false)
    val busy: Boolean get() = installing != null || deleting

    // Deletion can finish after the user leaves Settings. Refresh the other screens and recognizer too.
    fun delete(lang: SpeechLang, name: String) {
        if (busy) return
        deleting = true
        val app = App.instance
        Thread {
            val removed = runCatching { SpeechPacks.delete(app, lang) }
            app.mainExecutor.execute {
                deleting = false
                version++
                app.engine.onRecognizerSettingChanged()
                val message = if (removed.getOrDefault(false)) {
                    DiagLog.i("Speech pack ${lang.code} deleted")
                    app.getString(R.string.pack_deleted, name)
                } else {
                    DiagLog.e("Could not delete speech pack ${lang.code}", removed.exceptionOrNull())
                    app.getString(R.string.pack_delete_failed, name)
                }
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
            }
        }.start()
    }
}

/** A language's name for running text, in the app's language: "Portuguese", "португальский". */
@Composable
fun speechLangDisplayName(lang: SpeechLang): String {
    if (!lang.isPack) return stringResource(speechLangName(lang))
    // The configuration always has at least one locale: the app's language, or the system's.
    val appLocale: Locale = LocalConfiguration.current.locales[0]
    val name = Locale.forLanguageTag(lang.code).getDisplayLanguage(appLocale)
    // Russian and Turkish write language names in lowercase in running text, like the built-in strings.
    return if (appLocale.language == "en" || appLocale.language == "pt") name.replaceFirstChar { it.titlecase(appLocale) } else name
}

/** A locale's language as [SpeechLang] codes write it: Android still says "iw", "in" and "nb" for Hebrew, Indonesian and Norwegian. */
private fun languageCode(locale: Locale): String = when (val code = locale.language) {
    "iw" -> "he"
    "in" -> "id"
    "nb", "nn" -> "no"
    else -> code
}

/** Settings → Voice following: the downloadable languages, their state, and the install button. */
@Composable
fun SpeechPacksSection(onInstallFile: () -> Unit, onDownload: (SpeechPack) -> Unit) {
    val context = LocalContext.current
    val version = SpeechPackUi.version
    SectionTitle(stringResource(R.string.settings_packs_title))
    Text(
        stringResource(if (com.olerast.suflyor.BuildConfig.BUNDLED_MODELS) R.string.settings_packs_hint else R.string.settings_packs_hint_online),
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.TextMuted,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
    val installed = remember(version) { SpeechPacks.offered.associateWith { SpeechPacks.installedVersion(context, it.lang) } }
    // The list is long: first what the user has or likely needs, the rest on request.
    val locales = LocalConfiguration.current.locales
    val near = (0 until locales.size()).map { languageCode(locales[it]) } + App.instance.settings.speechLangFor(App.instance.scripts.document).code
    val (first, rest) = installed.keys.partition { installed[it] != null || it.lang.code in near }
    var showAll by rememberSaveable { mutableStateOf(false) }
    first.forEach { PackRow(it, installed[it], context, onDownload) }
    if (showAll) {
        rest.sortedBy { it.lang.label.lowercase() }.forEach { PackRow(it, installed[it], context, onDownload) }
    } else if (rest.isNotEmpty()) {
        Text(
            stringResource(R.string.settings_packs_show_all),
            style = MaterialTheme.typography.labelLarge,
            color = Palette.Accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { showAll = true }.padding(horizontal = 12.dp, vertical = 14.dp),
        )
    }
    val installing = SpeechPackUi.installing
    Text(
        installing ?: stringResource(R.string.settings_pack_install_file),
        style = MaterialTheme.typography.labelLarge,
        color = if (installing != null) Palette.TextMuted else Palette.OnAccent,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp).clip(RoundedCornerShape(14.dp))
            .background(if (installing != null) Palette.SurfaceHigh else Palette.Accent)
            .clickable(enabled = !SpeechPackUi.busy, role = Role.Button, onClick = onInstallFile).padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun PackRow(pack: SpeechPack, installedVersion: Int?, context: Context, onDownload: (SpeechPack) -> Unit) {
    val size = Formatter.formatShortFileSize(context, pack.bytes)
    val name = speechLangDisplayName(pack.lang)
    var confirmDelete by remember(pack, SpeechPackUi.version) { mutableStateOf(false) }
    val status = when {
        installedVersion == null -> stringResource(R.string.settings_pack_not_installed, size)
        installedVersion < pack.version -> stringResource(R.string.settings_pack_update, size)
        else -> stringResource(R.string.settings_pack_installed, size)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // "Português (Portuguese)"; just "Русский" when the app speaks that language already.
            val title = if (name.equals(pack.lang.label, ignoreCase = true)) pack.lang.label else "${pack.lang.label} ($name)"
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(status, style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
        }
        if (installedVersion == null || installedVersion < pack.version) {
            SmallButton(stringResource(R.string.settings_pack_download), Palette.AccentSoft, Palette.Accent) {
                if (com.olerast.suflyor.BuildConfig.NETWORK) {
                    // While another pack is on its way the tap does nothing: the button below shows the progress.
                    if (!SpeechPackUi.busy) onDownload(pack)
                } else {
                    DiagLog.i("Speech pack ${pack.lang.code}: opening the download in the browser")
                    openInBrowser(context, SpeechPacks.downloadUrl(pack))
                }
            }
        } else {
            SmallButton(stringResource(R.string.settings_pack_delete), Palette.SurfaceHigh, Palette.Text) {
                if (!SpeechPackUi.busy) confirmDelete = true
            }
        }
    }
    if (confirmDelete) {
        ConfirmDeletionDialog(
            title = stringResource(R.string.settings_pack_confirm_delete, name, size),
            action = stringResource(R.string.settings_pack_delete),
            onDismiss = { confirmDelete = false },
            onConfirm = { SpeechPackUi.delete(pack.lang, name) },
        )
    }
}

@Composable
private fun SmallButton(text: String, background: Color, foreground: Color, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = foreground,
        modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(12.dp)).background(background)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** The full build has no internet permission: the browser downloads the pack, and the user picks the file. */
private fun openInBrowser(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(context, url, Toast.LENGTH_LONG).show() }
}
