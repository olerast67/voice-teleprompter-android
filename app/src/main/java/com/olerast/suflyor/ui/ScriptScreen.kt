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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.overlay.LaunchTarget

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptScreen(
    readiness: Readiness,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onRehearse: () -> Unit,
    onStartOverlay: (LaunchTarget) -> Unit,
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
    var showLang by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showSections by remember { mutableStateOf(false) }
    var showMic by remember { mutableStateOf(false) }
    val mics = rememberMics()
    // Read on every composition: the floating window's Aa row may have changed it meanwhile.
    val wpm = app.settings.autoScrollWpm
    val scriptId = app.scripts.currentId
    val lang = app.settings.speechLangFor(doc)

    Column(Modifier.fillMaxSize().background(Palette.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar(doc.title, onBack) {
            IconButton(onClick = onEdit) { Ic(R.drawable.ic_edit, stringResource(R.string.script_cd_edit), tint = Palette.TextSecondary) }
            val context = androidx.compose.ui.platform.LocalContext.current
            var share by remember { mutableStateOf(false) }
            var more by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { if (chatLinked) share = true else onShare() }) {
                    Ic(R.drawable.ic_share, stringResource(R.string.script_cd_share), tint = Palette.TextSecondary)
                }
                androidx.compose.material3.DropdownMenu(expanded = share, onDismissRequest = { share = false },
                    containerColor = Palette.SurfaceHigh) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.script_cd_share)) },
                        leadingIcon = { Ic(R.drawable.ic_share, null, tint = Palette.TextSecondary, size = 20.dp) },
                        onClick = { share = false; onShare() })
                    androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.send_chat)) },
                        leadingIcon = { Ic(R.drawable.ic_send, null, tint = Palette.TextSecondary, size = 20.dp) },
                        onClick = { share = false; scriptId?.let { sendScriptsToChat(listOf(it)) } })
                }
            }
            IconButton(onClick = { scriptId?.let { copyScripts(context, listOf(it)) } }) {
                Ic(R.drawable.ic_copy, stringResource(R.string.script_copy_text), tint = Palette.TextSecondary)
            }
            IconButton(onClick = onDelete) {
                Ic(R.drawable.ic_delete, stringResource(R.string.common_delete), tint = Palette.TextSecondary)
            }
            Box {
                IconButton(onClick = { more = true }) {
                    Ic(R.drawable.ic_more, stringResource(R.string.library_cd_menu), tint = Palette.TextSecondary)
                }
                androidx.compose.material3.DropdownMenu(expanded = more, onDismissRequest = { more = false },
                    containerColor = Palette.SurfaceHigh) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.script_cd_duplicate)) },
                        leadingIcon = { Ic(R.drawable.ic_plus, null, tint = Palette.TextSecondary, size = 20.dp) },
                        onClick = { more = false; onDuplicate() })
                }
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
                // The line above the current one is cut by the frame; fading it out keeps half-letters off the edge.
                Box(
                    Modifier.fillMaxWidth().height(48.dp).align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 0f)))),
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
                if (model.sections.isNotEmpty()) ActionPill(sectionsChip()) { showSections = true }
                ActionPill(stringResource(R.string.script_lang_chip, speechLangDisplayName(lang))) { showLang = true }
                ActionPill(stringResource(R.string.speed_value, wpm)) { showSpeed = true }
                if (offersMic(mics, app.settings.mic)) ActionPill(micChip(mics)) { showMic = true }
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
                val history = com.olerast.suflyor.session.TakeHistory
                val hasTakes by androidx.compose.runtime.produceState(false, scriptId, history.revision) {
                    value = scriptId != null && history.hasHistory(scriptId)
                }
                if (scriptId != null && hasTakes) {
                    androidx.compose.material3.TextButton(onClick = { history.opened = scriptId }) {
                        Text(stringResource(R.string.take_review))
                    }
                }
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
                LaunchSection(onLaunch = onStartOverlay)
                ActionButton(stringResource(R.string.camera_target_window_only), R.drawable.ic_layers) {
                    onStartOverlay(LaunchTarget.WindowOnly)
                }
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
            // A radio group, so TalkBack says which language is chosen: the check mark alone is silent.
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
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
                        l to (SpeechPacks.needsPack(l) && !remember(packsVersion, l) { SpeechPacks.isInstalled(context, l) })
                    }.sortedBy { it.second }.map { (l, missing) ->
                        l.code to (if (missing) "${l.label} (${stringResource(R.string.script_lang_pack_missing)})" else l.label)
                    }
                ).forEach { (code, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).selectable(selected = doc.speechLang == code, role = Role.RadioButton) {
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

    if (showSections) SectionsSheet(state.nextToken) { showSections = false }

    if (showMic) {
        ModalBottomSheet(
            onDismissRequest = { showMic = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Palette.Surface,
            contentColor = Palette.Text,
        ) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(stringResource(R.string.settings_section_mic), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(14.dp))
                MicPicker { showMic = false }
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

}
