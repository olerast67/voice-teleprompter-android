package com.olerast.suflyor.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.olerast.suflyor.R
import com.olerast.suflyor.session.TakeHistory

@Composable
internal fun TakeCard() {
    val id = TakeHistory.opened ?: return
    val history = remember(id) { TakeHistory.history(id) }
    if (history.length() == 0) return
    var index by remember(id) { mutableIntStateOf(0) }
    val take = history.getJSONObject(index)
    val skipped = Color(0xFFFFAB76)
    val repeated = Color(0xFF86C8FF)
    val body = remember(take) {
        val text = take.getString("text")
        buildAnnotatedString {
            append(text)
            for ((name, color) in listOf("skip" to skipped, "repeat" to repeated)) {
                val marks = take.getJSONArray(name)
                repeat(marks.length()) {
                    val start = marks.getInt(it)
                    val end = text.indexOf('\n', start).let { n -> if (n < 0) text.length else n }
                    addStyle(SpanStyle(color = color), start, end)
                }
            }
        }
    }
    Dialog(onDismissRequest = { TakeHistory.opened = null }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp)) {
                Row {
                    Text(stringResource(R.string.take_review), Modifier.weight(1f))
                    IconButton(onClick = { TakeHistory.opened = null }) {
                        Ic(R.drawable.ic_close, stringResource(R.string.take_review))
                    }
                }
                Row {
                    repeat(history.length()) { n ->
                        TextButton(onClick = { index = n }, modifier = Modifier.weight(1f)) {
                            Text((history.length() - n).toString(), color = if (index == n) Palette.Accent else Palette.Text)
                        }
                    }
                }
                Text(DateUtils.formatElapsedTime(take.getLong("seconds")) + "  " +
                    stringResource(R.string.rehearsal_status_auto, take.getInt("wpm")))
                Text(stringResource(R.string.take_skip) + "  " + take.getJSONArray("skip").length(), color = skipped)
                Text(stringResource(R.string.take_repeat) + "  " + take.getJSONArray("repeat").length(), color = repeated)
                key(index) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        val parts = take.getJSONArray("parts")
                        repeat(parts.length()) { n ->
                            Text("${n + 1}   " + DateUtils.formatElapsedTime(parts.getLong(n) / 1000))
                        }
                        Text(body)
                    }
                }
            }
        }
    }
}
