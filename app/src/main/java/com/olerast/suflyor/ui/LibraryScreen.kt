package com.olerast.suflyor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.data.ScriptRepository
import com.olerast.suflyor.speech.SpeechPack
import com.olerast.suflyor.speech.SpeechPacks
import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    requestMic: () -> Unit,
    download: (SpeechPack) -> Unit,
    readiness: Readiness,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onFixReadiness: () -> Unit,
    onPickFile: () -> Unit,
    onPaste: () -> Unit,
    onWrite: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    val app = App.instance
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val choosing = app.scripts.chooseQueue
    val queue = app.scripts.queue
    val gone = Trash.pending
    val items = app.scripts.items.filter { it.id !in gone && (query.isBlank() || it.title.contains(query.trim(), ignoreCase = true)) }
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    val selected = picked.filter { id -> items.any { it.id == id } }
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.activity.compose.BackHandler(enabled = selected.isNotEmpty()) { picked = emptyList() }

    Box(Modifier.fillMaxSize().background(Palette.Bg)) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            if (selected.isNotEmpty()) item {
                SelectionBar(
                    count = selected.size,
                    onClose = { picked = emptyList() },
                    onCopy = { copyScripts(context, selected); picked = emptyList() },
                    onShare = { shareScripts(context, selected); picked = emptyList() },
                    onSend = if (chatLinked) ({ sendScriptsToChat(selected); picked = emptyList() }) else null,
                    onDelete = { Trash.delete(selected); picked = emptyList() },
                )
            } else item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { app.scripts.chooseQueue = !choosing }) {
                        Ic(if (choosing) R.drawable.ic_close else R.drawable.ic_camera,
                            stringResource(R.string.shoot_queue), tint = Palette.Accent)
                    }
                    IconButton(onClick = onSettings) {
                        Ic(R.drawable.ic_settings, stringResource(R.string.settings_title), tint = Palette.TextSecondary)
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Ic(R.drawable.ic_more, stringResource(R.string.library_cd_menu), tint = Palette.TextSecondary)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = Palette.SurfaceHigh,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_backup_title)) },
                                leadingIcon = { Ic(R.drawable.ic_file, null, tint = Palette.TextSecondary, size = 20.dp) },
                                onClick = {
                                    showMenu = false
                                    onBackup()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_restore_title)) },
                                leadingIcon = { Ic(R.drawable.ic_replay, null, tint = Palette.TextSecondary, size = 20.dp) },
                                onClick = {
                                    showMenu = false
                                    onRestore()
                                },
                            )
                        }
                    }
                }
            }
            if (!readiness.overlayVoice) {
                item { ReadinessBanner(readiness, onFixReadiness, requestMic, download) }
            }
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().height(48.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Palette.Surface).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Ic(R.drawable.ic_search, null, tint = Palette.TextMuted, size = 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        val searchHint = stringResource(R.string.library_search_hint)
                        if (query.isEmpty()) {
                            Text(
                                searchHint,
                                modifier = Modifier.clearAndSetSemantics {},
                                color = Palette.TextMuted,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Palette.Text),
                            cursorBrush = SolidColor(Palette.Accent),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = searchHint },
                        )
                    }
                }
            }
            if (choosing) item {
                Button(onClick = {
                    if (queue.complete) app.scripts.saveQueue(emptyList())
                    else app.startActivity(android.content.Intent(app, com.olerast.suflyor.overlay.ShootActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }, enabled = queue.order.isNotEmpty(), modifier = Modifier.padding(horizontal = 16.dp)) {
                    Ic(if (queue.complete) R.drawable.ic_plus else R.drawable.ic_play, null, tint = Palette.OnAccent)
                    Text(stringResource(R.string.shoot_queue) + ", ${queue.done}/${queue.order.size}", Modifier.padding(start = 8.dp))
                }
            }
            items(items, key = { it.id }) { meta ->
                if (choosing) {
                    val position = queue.order.indexOf(meta.id)
                    Row(Modifier.fillMaxWidth().toggleable(value = position >= 0, role = Role.Checkbox) {
                        app.scripts.saveQueue(queue.toggle(meta.id))
                    }.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (position < 0) "+" else (position + 1).toString(), Modifier.width(40.dp), color = Palette.Accent)
                        Text(meta.title, Modifier.weight(1f))
                        if (meta.id in app.scripts.filmedScripts) Text(stringResource(R.string.section_filmed))
                    }
                    return@items
                }
                val selecting = selected.isNotEmpty()
                val card = @Composable {
                    ScriptCard(
                        meta,
                        current = meta.id == app.scripts.currentId,
                        filmed = meta.id in app.scripts.filmedScripts,
                        selected = if (selecting) meta.id in selected else null,
                        onFilmed = { app.scripts.setScriptFilmed(meta.id, it) },
                        onClick = {
                            if (!selecting) onOpen(meta.id)
                            else picked = if (meta.id in selected) selected - meta.id else selected + meta.id
                        },
                        onLongClick = { if (meta.id !in selected) picked = selected + meta.id },
                    )
                }
                if (selecting) Box(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { card() } else SwipeToDelete(onDelete = { Trash.delete(listOf(meta.id)) }, content = card)
            }
            if (items.isEmpty() && query.isBlank()) {
                // No scripts at all: "Nothing found" would read like a failed search, so offer the first steps instead.
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.library_empty),
                            color = Palette.TextMuted,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
                        )
                        SheetAction(
                            R.drawable.ic_edit,
                            stringResource(R.string.library_add_write),
                            stringResource(R.string.library_add_write_hint),
                            onClick = onWrite,
                        )
                        SheetAction(
                            R.drawable.ic_file,
                            stringResource(R.string.library_add_file),
                            stringResource(R.string.library_add_file_formats),
                            onClick = onPickFile,
                        )
                    }
                }
            } else if (items.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.library_search_empty),
                        color = Palette.TextMuted,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }

        Box(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp).size(62.dp)
                .clip(RoundedCornerShape(20.dp)).background(Palette.Accent).clickable(role = Role.Button) { showAdd = true },
            contentAlignment = Alignment.Center,
        ) { Ic(R.drawable.ic_plus, stringResource(R.string.library_cd_add), tint = Palette.OnAccent, size = 30.dp) }
    }

    if (showAdd) {
        ModalBottomSheet(
            onDismissRequest = { showAdd = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Palette.Surface,
            contentColor = Palette.Text,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.library_add_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
                SheetAction(
                    R.drawable.ic_file,
                    stringResource(R.string.library_add_file),
                    stringResource(R.string.library_add_file_formats),
                ) {
                    showAdd = false
                    onPickFile()
                }
                SheetAction(
                    R.drawable.ic_paste,
                    stringResource(R.string.library_add_paste),
                    stringResource(R.string.library_add_paste_hint),
                ) {
                    showAdd = false
                    onPaste()
                }
                SheetAction(
                    R.drawable.ic_edit,
                    stringResource(R.string.library_add_write),
                    stringResource(R.string.library_add_write_hint),
                ) {
                    showAdd = false
                    onWrite()
                }
                SheetAction(
                    R.drawable.ic_replay,
                    stringResource(R.string.library_add_archive),
                    stringResource(R.string.library_add_archive_hint),
                ) {
                    showAdd = false
                    onRestore()
                }
            }
        }
    }
}

@Composable
private fun ScriptCard(
    meta: ScriptRepository.Meta,
    current: Boolean,
    filmed: Boolean,
    selected: Boolean?,
    onFilmed: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val wpm = App.instance.settings.autoScrollWpm
    val secs = if (wpm > 0) (meta.words * 60 + wpm - 1) / wpm else 0
    val shape = CardShape
    Card(
        Modifier.fillMaxWidth().clip(shape)
            .then(if (selected == true) Modifier.border(2.dp, Palette.Accent, shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier),
        color = if (selected == true) Palette.AccentSoft else Palette.Surface,
    ) {
        Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 16.dp)) {
                Text(meta.title, style = MaterialTheme.typography.titleMedium, color = if (filmed) Palette.TextMuted else Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${formatLabel(meta.format)}, ${wordsLabel(meta.words)}, ≈${formatDuration(secs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (filmed) Palette.TextMuted else Palette.TextSecondary,
                )
            }
            if (current) {
                Spacer(Modifier.width(10.dp))
                StatusDot(Palette.Accent)
            }
            if (selected == null) FilmedMark(filmed, onFilmed) else Spacer(Modifier.width(12.dp))
        }
    }
}

/** Swiping a script to the left deletes it; [Trash] keeps it for "Undo". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    // remember, not rememberSaveable: a card brought back by "Undo" must come back in place, not swiped away.
    // The default threshold is 56 dp, so a scroll that drifts sideways would delete; ask for 40% of the card.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val state = remember {
        androidx.compose.material3.SwipeToDismissBoxState(
            androidx.compose.material3.SwipeToDismissBoxValue.Settled, density, positionalThreshold = { it * 0.4f })
    }
    val shape = CardShape
    androidx.compose.material3.SwipeToDismissBox(
        state = state,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = {
            Box(Modifier.fillMaxSize().clip(shape).background(Palette.Danger).padding(end = 24.dp),
                contentAlignment = Alignment.CenterEnd) {
                Ic(R.drawable.ic_delete, stringResource(R.string.common_delete), tint = Palette.Bg)
            }
        },
    ) { content() }
}

@Composable
private fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSend: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Ic(R.drawable.ic_close, stringResource(R.string.common_cancel), tint = Palette.Text) }
        Text(count.toString(), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
        IconButton(onClick = onCopy) { Ic(R.drawable.ic_copy, stringResource(R.string.script_copy_text), tint = Palette.TextSecondary) }
        IconButton(onClick = onShare) { Ic(R.drawable.ic_share, stringResource(R.string.script_cd_share), tint = Palette.TextSecondary) }
        if (onSend != null) IconButton(onClick = onSend) { Ic(R.drawable.ic_send, stringResource(R.string.send_chat), tint = Palette.TextSecondary) }
        IconButton(onClick = onDelete) { Ic(R.drawable.ic_delete, stringResource(R.string.common_delete), tint = Palette.Danger) }
    }
}

@Composable
private fun SheetAction(icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.SurfaceHigh).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ic(icon, null, tint = Palette.Accent)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.TextSecondary)
        }
    }
}

@Composable
private fun ReadinessBanner(
    readiness: Readiness,
    onSetup: () -> Unit,
    requestMic: () -> Unit,
    download: (SpeechPack) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var returned by rememberSaveable { mutableStateOf(false) }
    val service = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { returned = true }
    val step = setupStep(readiness.mic, readiness.a11yRunning, readiness.speechModel)
    Card(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), onClick = onSetup) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Palette.AccentSoft), contentAlignment = Alignment.Center) {
                Ic(R.drawable.ic_layers, null, tint = Palette.Accent, size = 22.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.library_setup_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        if (com.olerast.suflyor.BuildConfig.BUNDLED_MODELS) R.string.library_setup_progress else R.string.library_setup_progress_online,
                        readiness.doneCount,
                        readiness.total,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextSecondary,
                )
                if (step != SetupStep.DONE) Spacer(Modifier.height(12.dp))
                when (step) {
                    SetupStep.MIC -> Button(onClick = requestMic) { Text(stringResource(R.string.settings_mic_title)) }
                    SetupStep.SERVICE -> {
                        if (offerDetails(android.os.Build.VERSION.SDK_INT, returned, readiness.a11yEnabled)) {
                            TextButton(onClick = {
                                returned = false
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.fromParts("package", context.packageName, null)))
                            }) {
                                Text(stringResource(R.string.settings_app_info))
                                Ic(R.drawable.ic_more, null, tint = Palette.Accent, size = 20.dp)
                            }
                        }
                        Button(onClick = { service.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                            Text(stringResource(if (readiness.a11yEnabled) R.string.settings_a11y_not_running
                                else R.string.settings_a11y_title))
                        }
                    }
                    SetupStep.PACK -> {
                        val language = android.content.res.Resources.getSystem().configuration.locales[0].language
                        val pack = SpeechPacks.catalog.firstOrNull { it.lang.code == language }
                            ?: SpeechPacks.catalog.first { it.lang.code == "en" }
                        val size = android.text.format.Formatter.formatShortFileSize(context, pack.bytes)
                        Button(enabled = !SpeechPackUi.busy, onClick = { download(pack) }) {
                            Text(SpeechPackUi.installing ?: "${speechLangDisplayName(pack.lang)}, $size")
                        }
                    }
                    SetupStep.DONE -> Unit
                }
            }
        }
    }
}
