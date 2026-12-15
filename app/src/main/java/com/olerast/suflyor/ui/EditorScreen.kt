package com.olerast.suflyor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.doc.MarkdownImporter
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.script.ScriptLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Plain-text editor. Formatting is Markdown-light: **bold**, # heading, [note that is not read]. */
@Composable
fun EditorScreen(
    isNew: Boolean,
    initialTitle: String,
    initialText: String,
    /** The script's own speech language, so the count follows the same word rules as the saved script. */
    speechLang: String? = null,
    onCancel: () -> Unit,
    onSave: (title: String, text: String) -> Unit,
) {
    val originalTitle = remember { initialTitle }
    val originalText = remember { initialText }
    // Saveable: typed text survives the app being killed in the background.
    var title by rememberSaveable { mutableStateOf(originalTitle) }
    var text by rememberSaveable { mutableStateOf(originalText) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    fun requestExit() {
        if (title != originalTitle || text != originalText) confirmDiscard = true else onCancel()
    }
    BackHandler(onBack = ::requestExit)

    val canSave = text.isNotBlank()
    val untitled = stringResource(R.string.common_untitled)
    // Live length of the take: counted like the saved script, off the main thread, after typing pauses.
    var words by remember { mutableIntStateOf(-1) }
    LaunchedEffect(text) {
        delay(300)
        words = withContext(Dispatchers.Default) { countSpokenWords(text, speechLang) }
    }
    val wpm = App.instance.settings.autoScrollWpm

    Column(Modifier.fillMaxSize().background(Palette.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopBar(stringResource(if (isNew) R.string.editor_title_new else R.string.editor_title_edit), onBack = ::requestExit) {
            TextButton(onClick = { if (canSave) onSave(title.ifBlank { untitled }, text) }) {
                Text(
                    stringResource(R.string.editor_action_done),
                    color = if (canSave) Palette.Accent else Palette.TextMuted,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Box {
                val titleHint = stringResource(R.string.editor_hint_title)
                if (title.isEmpty()) {
                    Text(
                        titleHint,
                        modifier = Modifier.clearAndSetSemantics {},
                        style = MaterialTheme.typography.headlineSmall,
                        color = Palette.TextMuted,
                    )
                }
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(color = Palette.Text),
                    cursorBrush = SolidColor(Palette.Accent),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = titleHint },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 14.dp), color = Palette.Outline)
            Box {
                val textHint = stringResource(R.string.editor_hint_text)
                if (text.isEmpty()) {
                    Text(
                        textHint,
                        modifier = Modifier.clearAndSetSemantics {},
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp),
                        color = Palette.TextMuted,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Palette.Text, fontSize = 18.sp, lineHeight = 27.sp),
                    cursorBrush = SolidColor(Palette.Accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp).semantics { contentDescription = textHint },
                )
            }
        }
        if (words >= 0) {
            Text(
                stringResource(
                    R.string.editor_stats,
                    pluralStringResource(R.plurals.words_count, words, words),
                    formatDuration(if (wpm > 0) (words * 60 + wpm - 1) / wpm else 0),
                    wpm,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = Palette.TextSecondary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            )
        }
        Text(
            stringResource(R.string.editor_syntax_help),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.TextMuted,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = Palette.Surface,
            title = { Text(stringResource(R.string.editor_discard_title)) },
            confirmButton = {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.editor_action_discard), color = Palette.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.editor_keep_editing), color = Palette.Text)
                }
            },
        )
    }
}

/** Words that will be read aloud, with the rules of the script's speech language (headings and [notes] don't count). */
private fun countSpokenWords(text: String, speechLang: String?): Int {
    if (text.isBlank()) return 0
    val doc = MarkdownImporter.parse(text, "").copy(speechLang = speechLang)
    val lang = App.instance.settings.speechLangFor(doc)
    return ScriptLayout.build(doc, phraseMode = false, lang = lang).spokenWords
}

/** Turns a document back into the editor's Markdown-light text. */
fun ScriptDocument.toEditableText(): String = MarkdownImporter.toMarkdown(this)
