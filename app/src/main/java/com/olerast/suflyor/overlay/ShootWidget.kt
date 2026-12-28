package com.olerast.suflyor.overlay

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.graphics.createBitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshotFlow
import androidx.core.graphics.drawable.toBitmap
import com.olerast.suflyor.App
import com.olerast.suflyor.MainActivity
import com.olerast.suflyor.R
import com.olerast.suflyor.ui.Readiness
import kotlinx.coroutines.*

private fun camera() = App.instance.settings.launchRecent.mapNotNull { LaunchTarget.fromKey(it) }
    .firstOrNull { it != LaunchTarget.WindowOnly } ?: LaunchTarget.Camera

class ShootActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val scripts = App.instance.scripts
        val next = scripts.queue.next
        if (next == null || !Readiness.check(this).overlayVoice) {
            val action = if (Readiness.check(this).overlayVoice) "com.olerast.suflyor.QUEUE" else "com.olerast.suflyor.SETUP"
            startActivity(Intent(this, MainActivity::class.java).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        } else {
            val engine = App.instance.engine
            if (engine.state.mode == com.olerast.suflyor.session.SessionEngine.Mode.IN_APP) engine.stop()
            scripts.select(next)
            if (scripts.currentId == next) {
                scripts.activeQueueId = next
                val target = camera()
                val problem = OverlayHost.startSession(this)
                if (problem != null) {
                    scripts.activeQueueId = null
                    Toast.makeText(this, problem.message, Toast.LENGTH_SHORT).show()
                } else {
                    runCatching { startActivity(target.launchIntent(this) ?: LaunchTarget.Camera.launchIntent(this)) }
                        .onFailure {
                            OverlayHost.stopSession(this)
                            Toast.makeText(this, getString(R.string.main_open_app_failed, LaunchTargets.displayName(this, target)), Toast.LENGTH_SHORT).show()
                        }
                }
            }
        }
        finish()
    }
}

class ShootWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == PROMOTE) {
            val scripts = App.instance.scripts
            val id = intent.getStringExtra("script") ?: return
            scripts.saveQueue(scripts.queue.promote(id))
        } else super.onReceive(context, intent)
    }

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, options: Bundle) =
        onUpdate(c, m, intArrayOf(id))

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val app = App.instance
        val queue = app.scripts.queue
        val ready = Readiness.check(c).overlayVoice
        val target = LaunchTargets.entry(c, camera())
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun open(type: Class<*>) = PendingIntent.getActivity(c, 0, Intent(c, type), flags)
        for (id in ids) {
            val options = m.getAppWidgetOptions(id)
            val large = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 210 &&
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) >= 90
            val views = RemoteViews(c.packageName, R.layout.shoot_widget)
            fun visible(view: Int, show: Boolean) = views.setViewVisibility(view, if (show) View.VISIBLE else View.GONE)
            val empty = queue.order.isEmpty()
            visible(R.id.queue_paste, large || empty)
            views.setOnClickPendingIntent(R.id.queue_paste, open(PasteActivity::class.java))
            visible(R.id.segments, large && !empty)
            if (large && !empty) {
                val bar = createBitmap(800, 8)
                val canvas = Canvas(bar)
                val paint = Paint()
                val width = 800f / queue.order.size
                for (n in queue.order.indices) {
                    paint.color = if (n < queue.done) 0xff53dfab.toInt() else 0xff62646a.toInt()
                    canvas.drawRect(n * width, 0f, (n + 1) * width - minOf(width / 4, 4f), 8f, paint)
                }
                views.setImageViewBitmap(R.id.segments, bar)
                views.setContentDescription(R.id.segments, "${queue.done}/${queue.order.size}")
            }
            listOf(R.id.take0, R.id.take1, R.id.take2).forEachIndexed { i, view ->
                val key = queue.remaining.getOrNull(i)
                val item = app.scripts.items.find { it.id == key }
                visible(view, i == 0 || (large && item != null))
                if (item != null) {
                    val seconds = kotlin.math.ceil(item.words * 60.0 / app.settings.autoScrollWpm.coerceAtLeast(1)).toLong()
                    val duration = android.text.format.DateUtils.formatElapsedTime(seconds)
                    views.setTextViewText(view, if (i == 0) "$duration  ${item.title}" else item.title)
                    val intent = Intent(c, ShootWidget::class.java).setAction(PROMOTE).putExtra("script", key)
                    views.setOnClickPendingIntent(view, PendingIntent.getBroadcast(c, id * 3 + i, intent, flags))
                } else if (i == 0) {
                    views.setTextViewText(view, c.getString(if (empty) R.string.import_title_clipboard else R.string.section_filmed))
                    views.setOnClickPendingIntent(view, open(if (empty) PasteActivity::class.java else MainActivity::class.java))
                }
            }
            val icon = target?.icon
            when {
                !ready -> views.setImageViewResource(R.id.queue_start, R.drawable.ic_warning)
                queue.next == null -> views.setImageViewResource(R.id.queue_start, R.drawable.ic_plus)
                icon != null -> views.setImageViewBitmap(R.id.queue_start, icon.toBitmap(96, 96))
                else -> views.setImageViewResource(R.id.queue_start, R.drawable.ic_camera)
            }
            views.setInt(R.id.queue_start, "setBackgroundResource",
                if (ready) R.drawable.record_circle else R.drawable.setup_circle)
            views.setOnClickPendingIntent(R.id.queue_start, open(ShootActivity::class.java))
            m.updateAppWidget(id, views)
        }
    }

    companion object {
        private const val PROMOTE = "com.olerast.suflyor.PROMOTE"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        fun observe(app: App) {
            PrompterAccessibilityService.stateListeners += { schedule() }
            scope.launch {
                snapshotFlow { Triple(app.scripts.queue.order, app.scripts.filmedScripts, app.scripts.items) }
                    .collect { schedule() }
            }
        }
        fun schedule() {
            scope.launch {
                val app = App.instance
                val manager = AppWidgetManager.getInstance(app)
                val ids = manager.getAppWidgetIds(ComponentName(app, ShootWidget::class.java))
                ShootWidget().onUpdate(app, manager, ids)
            }
        }
    }
}
