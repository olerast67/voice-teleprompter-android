package com.olerast.suflyor.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.speech.SpeechPacks
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.overlay.CameraTarget

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptScreen(
    readiness: Readiness,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onRehearse: () -> Unit,
    onStartOverlay: (CameraTarget) -> Unit,
    onFixReadiness: () -> Unit,
    onShare: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val app = App.instance
    @Suppress("UNUSED_VARIABLE")
    val layoutVersion = app.scripts.layoutVersion // recompose when the layout is rebuilt
    val model = app.scripts.model
    val doc = app.scripts.document
    val state = rememberEngineState()
    val context = LocalContext.current
    val targets = remember { CameraTarget.entries.filter { it.isAvailable(context) } }
    var target by remember { mutableStateOf(CameraTarget.from(app.settings.overlayTarget).takeIf { it in targets } ?: CameraTarget.CAMERA) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showLang by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    // Read on every composition: the floating window's Aa row may have changed it meanwhile.
    val wpm = app.settings.autoScrollWpm
    val scriptId = app.scripts.currentId
    val lang = app.settings.speechLangFor(doc)

    Column(Modifier.fillMaxSize().background(Palette.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar(doc.title, onBack) {
            IconButton(onClick = onEdit) { Ic(R.drawable.ic_edit, stringResource(R.string.script_cd_edit), tint = Palette.TextSecondary) }
            IconButton(onClick = onShare) { Ic(R.drawable.ic_share, stringResource(R.string.script_cd_share), tint = Palette.TextSecondary) }
            IconButton(onClick = onDuplicate) {
                Ic(R.drawable.ic_copy, stringResource(R.string.script_cd_duplicate), tint = Palette.TextSecondary)
            }
            IconButton(onClick = { confirmDelete = true }) {
                Ic(R.drawable.ic_delete, stringResource(R.string.common_delete), tint = Palette.TextSecondary)
            }
        }

        val preview: @Composable (Modifier) -> Unit = { mod ->
            Box(mod.clip(RoundedCornerShape(24.dp)).background(Color.Black)) {
                Prompter(
                    model = model,
                    nextToken = state.nextToken,
                    fontSp = app.settings.fontSp,
                    linesAbove = 1f,
                    modifier = Modifier.fillMaxSize(),
                    onWordTap = { app.engine.jumpToToken(it) },
                )
                if (state.position > 0) {
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                        RoundIcon(
                            R.drawable.ic_replay,
                            stringResource(R.string.common_cd_restart),
                            onClick = { app.engine.restart() },
                            size = 36.dp,
                        )
                    }
                }
            }
        }

        val controls: @Composable () -> Unit = {
            // What changes per take is here, one tap away: the language the recognizer listens for, and the timed speed.
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionPill(stringResource(R.string.script_lang_chip, speechLangDisplayName(lang))) { showLang = true }
                ActionPill(stringResource(R.string.speed_value, wpm)) { showSpeed = true }
            }
            Text(
                stringResource(
                    R.string.script_stats,
                    formatDuration(model.durationSeconds(wpm)),
                    pluralStringResource(R.plurals.words_count, model.spokenTokens, model.spokenTokens),
                    formatLabel(doc.format),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextSecondary,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
            )
            doc.warnings.forEach {
                Text(
                    it.text(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted,
                    modifier = Modifier.padding(horizontal = 22.dp),
                )
            }

            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val packsVersionForCard = SpeechPackUi.version
                val ctx = LocalContext.current
                val langMissing = SpeechPacks.needsPack(lang) && !remember(packsVersionForCard, lang) { SpeechPacks.isInstalled(ctx, lang) }
                if (!readiness.overlayVoice || langMissing) {
                    Card(Modifier.fillMaxWidth(), onClick = onFixReadiness) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ic(R.drawable.ic_warning, null, tint = Palette.Accent, size = 20.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                when {
                                    !readiness.mic -> stringResource(R.string.script_setup_mic)
                                    !readiness.a11yRunning -> stringResource(R.string.script_setup_a11y)
                                    else -> stringResource(R.string.session_error_pack_missing, lang.label)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                ActionButton(stringResource(R.string.script_action_overlay), R.drawable.ic_layers, primary = true) { onStartOverlay(target) }
                // Wraps to a second line on narrow screens: a scrolling row cut the last app off with no hint it scrolls.
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targets.forEach { t ->
                        Pill(stringResource(t.label), t == target) {
                            target = t
                            app.settings.overlayTarget = t.name
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                ActionButton(stringResource(R.string.script_action_rehearse), R.drawable.ic_mic, onClick = onRehearse)
            }
            Spacer(Modifier.height(8.dp))
        }

        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                preview(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, bottom = 12.dp))
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    controls()
                }
            }
        } else {
            preview(Modifier.padding(horizontal = 16.dp).fillMaxWidth().weight(1f))
            controls()
        }
    }

    if (showLang && scriptId != null) {
        ModalBottomSheet(
            onDismissRequest = { showLang = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Palette.Surface,
            contentColor = Palette.Text,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(stringResource(R.string.script_lang_sheet_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.script_lang_sheet_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                )
                val defaultLang = app.settings.speechLangFor(doc.copy(speechLang = null))
                val packsVersion = SpeechPackUi.version
                val context = LocalContext.current
                (listOf(null to stringResource(R.string.script_lang_follow, speechLangDisplayName(defaultLang))) +
                    SpeechLang.entries.map { l ->
                        val missing = SpeechPacks.needsPack(l) && !remember(packsVersion, l) { SpeechPacks.isInstalled(context, l) }
                        l.code to (if (missing) "${l.label} · ${stringResource(R.string.script_lang_pack_missing)}" else l.label)
                    }
                ).forEach { (code, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                            showLang = false
                            app.scripts.setSpeechLang(scriptId, code)
                        }.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (doc.speechLang == code) Ic(R.drawable.ic_check, null, tint = Palette.Accent, size = 20.dp)
                    }
                }
            }
        }
    }

    if (showSpeed) {
        ModalBottomSheet(
            onDismissRequest = { showSpeed = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Palette.Surface,
            contentColor = Palette.Text,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
                Text(
                    stringResource(R.string.script_speed_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Text(
                    stringResource(R.string.script_speed_sheet_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                SpeedStepper(wpm) { app.settings.autoScrollWpm = it }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Palette.Surface,
            title = { Text(stringResource(R.string.script_delete_title)) },
            text = { Text(stringResource(R.string.script_delete_message, doc.title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.common_delete), color = Palette.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel), color = Palette.Text) }
            },
        )
    }
}
