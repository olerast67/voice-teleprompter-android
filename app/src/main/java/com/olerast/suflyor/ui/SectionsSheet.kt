package com.olerast.suflyor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.script.ScriptSection

/** The heading, or the opening words of the text that stands before the first one. */
fun ScriptSection.label(): String = title.ifEmpty { "$opening…" }

@Composable
fun sectionsChip(): String {
    val scripts = App.instance.scripts
    val sections = scripts.model.sections
    return stringResource(R.string.sections_chip, sections.count { it.key in scripts.filmed }, sections.size)
}

/** The script's sections: a tap opens the prompter at one, the circle marks it as filmed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionsSheet(nextToken: Int, onDismiss: () -> Unit) {
    val app = App.instance
    val scripts = app.scripts
    val model = scripts.model
    val current = model.sectionAt(nextToken)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (current - 2).coerceAtLeast(0))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Surface,
        contentColor = Palette.Text,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.sections_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (scripts.filmed.isNotEmpty()) {
                TextButton(onClick = { scripts.clearFilmed() }) {
                    Text(stringResource(R.string.sections_clear), color = Palette.TextSecondary)
                }
            }
        }
        LazyColumn(Modifier.padding(bottom = 24.dp), state = list) {
            itemsIndexed(model.sections, key = { _, s -> s.key }) { i, section ->
                val filmed = section.key in scripts.filmed
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        app.engine.jumpToSection(section.first)
                        onDismiss()
                    }.padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        section.label(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = when {
                            i == current -> Palette.Accent
                            filmed -> Palette.TextMuted
                            else -> Palette.Text
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        formatDuration(model.durationSeconds(section, app.settings.autoScrollWpm)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.TextMuted,
                    )
                    FilmedMark(filmed) { scripts.setFilmed(section.key, it) }
                }
            }
        }
    }
}

/** The circle that marks a script or a section as filmed. */
@Composable
fun FilmedMark(filmed: Boolean, onChange: (Boolean) -> Unit) {
    Ic(
        if (filmed) R.drawable.ic_check_circle else R.drawable.ic_circle,
        stringResource(R.string.section_filmed),
        tint = if (filmed) Palette.Accent else Palette.TextMuted,
        modifier = Modifier.clip(CircleShape).toggleable(value = filmed, role = Role.Checkbox, onValueChange = onChange).padding(12.dp),
    )
}
