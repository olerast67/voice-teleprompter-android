package com.olerast.suflyor.overlay

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.olerast.suflyor.App
import com.olerast.suflyor.MainActivity
import com.olerast.suflyor.R
import com.olerast.suflyor.doc.DocumentImporter
import com.olerast.suflyor.doc.ImportException
import com.olerast.suflyor.ui.Readiness
import com.olerast.suflyor.ui.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PasteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.paste_widget)
        val intent = Intent(context, PasteActivity::class.java)
        views.setOnClickPendingIntent(R.id.paste_script,
            PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        manager.updateAppWidget(ids, views)
    }
}

class PasteActivity : ComponentActivity() {
    private var started = false

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || started) return
        started = true
        if (!Readiness.check(this).overlayVoice) {
            startActivity(Intent(this, MainActivity::class.java).setAction("com.olerast.suflyor.SETUP"))
            finish()
            return
        }
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (text.isNullOrBlank()) return close(getString(R.string.import_clipboard_empty))
        lifecycleScope.launch {
            val doc = try {
                withContext(Dispatchers.Default) {
                    val title = text.trimStart().lineSequence().first().trim().take(80)
                    DocumentImporter.checkSize(DocumentImporter.fromPlainText(text, title))
                }
            } catch (e: ImportException) {
                return@launch close(e.error.text(this@PasteActivity))
            }
            if (!hasWindowFocus()) return@launch finish()
            if (doc.isEmpty) return@launch close(getString(R.string.main_no_words))
            val app = App.instance
            if (app.engine.state.mode == com.olerast.suflyor.session.SessionEngine.Mode.IN_APP) app.engine.stop()
            app.scripts.activeQueueId = null
            if (app.scripts.add(doc) == null) return@launch finish()
            val target = app.settings.launchRecent.mapNotNull { LaunchTarget.fromKey(it) }
                .firstOrNull { it != LaunchTarget.WindowOnly } ?: LaunchTarget.Camera
            val problem = OverlayHost.startSession(this@PasteActivity)
            if (problem != null) return@launch close(getString(problem.message))
            val launch = target.launchIntent(this@PasteActivity) ?: LaunchTarget.Camera.launchIntent(this@PasteActivity)
            if (launch != null) runCatching { startActivity(launch) }.onFailure {
                OverlayHost.stopSession(this@PasteActivity)
                close(getString(R.string.main_open_app_failed, LaunchTargets.displayName(this@PasteActivity, target)))
            }
            finish()
        }
    }

    private fun close(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}
