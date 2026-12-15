package com.olerast.suflyor.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.inbox.TelegramInbox

/**
 * Deleting without a question: the scripts leave the library at once and are deleted for good 8 seconds later,
 * unless "Undo" is tapped. Until then the file, the filmed marks and the takes stay, so undo brings all of it back.
 */
object Trash {
    var pending by mutableStateOf<List<String>>(emptyList())
        private set
    private val main = Handler(Looper.getMainLooper())
    private val commitLater = Runnable { commit() }

    fun delete(ids: Collection<String>) {
        if (ids.isEmpty()) return
        commit()
        pending = ids.toList()
        main.postDelayed(commitLater, UNDO_MS)
    }

    fun undo() {
        main.removeCallbacks(commitLater)
        pending = emptyList()
    }

    /** Deletes what is waiting now: when the time is up, on the next delete or when the app leaves the screen. */
    fun commit() {
        main.removeCallbacks(commitLater)
        val ids = pending
        if (ids.isEmpty()) return
        pending = emptyList()
        ids.forEach { App.instance.scripts.delete(it) }
    }

    private const val UNDO_MS = 8_000L
}

@Composable
fun UndoBar(modifier: Modifier = Modifier) {
    val count = Trash.pending.size
    if (count == 0) return
    Row(
        modifier.navigationBarsPadding().padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Palette.SurfaceHigh).padding(start = 18.dp, end = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.library_deleted, count, count),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
        )
        TextButton(onClick = Trash::undo) { Text(stringResource(R.string.common_undo), color = Palette.Accent) }
    }
}

/** The scripts' text as the share sheet and the clipboard get it; several are separated by their titles. */
fun scriptsText(ids: List<String>): String {
    val scripts = App.instance.scripts
    val docs = ids.mapNotNull { scripts.documentOf(it) }
    return if (docs.size == 1) docs[0].toEditableText()
    else docs.joinToString("\n\n\n") { "${it.title}\n\n${it.toEditableText()}" }
}

fun copyScripts(context: Context, ids: List<String>) {
    val text = scriptsText(ids)
    if (text.isEmpty()) return
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), text))
    // Android 13 and newer show their own confirmation of a copy.
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.common_copied, Toast.LENGTH_SHORT).show()
}

fun shareScripts(context: Context, ids: List<String>) {
    val text = scriptsText(ids)
    if (text.isEmpty()) return
    val title = ids.singleOrNull()?.let { App.instance.scripts.documentOf(it)?.title }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    if (title != null) send.putExtra(Intent.EXTRA_SUBJECT, title)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.script_share_title)))
}

fun sendScriptsToChat(ids: List<String>) {
    val scripts = App.instance.scripts
    TelegramInbox.send(ids.mapNotNull { id -> scripts.documentOf(id)?.paragraphs?.joinToString("\n") { it.text } })
}

val chatLinked: Boolean
    get() = com.olerast.suflyor.BuildConfig.NETWORK && TelegramInbox.state is com.olerast.suflyor.inbox.InboxState.Linked
