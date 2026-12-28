package com.olerast.suflyor.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.olerast.suflyor.session.takeLines
import com.olerast.suflyor.session.TakeLine
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.olerast.suflyor.R
import com.olerast.suflyor.session.TakeHistory

@Composable
internal fun TakeCard() {
    val id = TakeHistory.opened ?: return
    key(id, TakeHistory.revision) { TakeDetails(id) }
}

@Composable
private fun TakeDetails(id: String) {
    val history by produceState(org.json.JSONArray()) { value = TakeHistory.history(id) }
    if (history.length() == 0) return
    var index by remember(id) { mutableIntStateOf(0) }
    val take = history.getJSONObject(index)
    val skipped = Palette.Danger
    val repeated = Palette.Accent
    val skipLabel = stringResource(R.string.take_skip)
    val repeatLabel = stringResource(R.string.take_repeat)
    Dialog(onDismissRequest = { TakeHistory.opened = null }) {
        Surface(shape = MaterialTheme.shapes.large, color = Palette.Surface, contentColor = Palette.Text) {
            Column(Modifier.padding(16.dp)) {
                Row {
                    Text(stringResource(R.string.take_review), Modifier.weight(1f).align(Alignment.CenterVertically),
                        style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { TakeHistory.opened = null }) {
                        Ic(R.drawable.ic_close, stringResource(R.string.overlay_cd_close))
                    }
                }
                Row(Modifier.selectableGroup()) {
                    repeat(history.length()) { n ->
                        TextButton(onClick = { index = n }, modifier = Modifier.weight(1f).semantics {
                            selected = index == n
                            role = Role.RadioButton
                        }) {
                            Text((history.length() - n).toString(), color = if (index == n) Palette.Accent else Palette.TextSecondary)
                        }
                    }
                }
                Text(DateUtils.formatElapsedTime(take.getLong("seconds")) + ", " +
                    stringResource(R.string.rehearsal_status_auto, take.getInt("wpm")))
                Marked(skipLabel + ": " + take.getJSONArray("skip").length(), skipped, null)
                Marked(repeatLabel + ": " + take.getJSONArray("repeat").length(), repeated, null)
                key(index) {
                    val lines by produceState(emptyList<TakeLine>()) {
                        value = withContext(Dispatchers.Default) { takeLines(take) }
                    }
                    val parts = take.getJSONArray("parts")
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        items(parts.length()) { n ->
                            Text("${n + 1}: " + DateUtils.formatElapsedTime(parts.getLong(n) / 1000), color = Palette.TextSecondary)
                        }
                        items(lines) { line ->
                            when {
                                line.repeated -> Marked(line.text, repeated, repeatLabel)
                                line.skipped -> Marked(line.text, skipped, skipLabel)
                                else -> Text(line.text, Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A bar at the start shows the mark by shape too, and TalkBack says what it is. */
@Composable
private fun Marked(text: String, color: Color, state: String?) {
    Row(Modifier.height(IntrinsicSize.Min).semantics(mergeDescendants = true) { if (state != null) stateDescription = state }) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(color))
        Text(text, Modifier.padding(start = 8.dp))
    }
}
