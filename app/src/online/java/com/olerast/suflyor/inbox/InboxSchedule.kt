package com.olerast.suflyor.inbox

import android.app.*
import android.content.Context
import android.content.Intent
import androidx.work.*
import com.olerast.suflyor.App
import com.olerast.suflyor.MainActivity
import com.olerast.suflyor.R
import java.util.concurrent.TimeUnit

internal object InboxSchedule {
    private const val NAME = "telegram-inbox"
    fun update(enabled: Boolean) {
        val work = WorkManager.getInstance(App.instance)
        if (!enabled) {
            work.cancelUniqueWork(NAME)
            return
        }
        val job = PeriodicWorkRequest.Builder(InboxWorker::class.java, 20, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, job)
    }
}

class InboxWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val names = mutableListOf<String>()
        val result = runCatching { TelegramInbox.checkBackground(names) }
        val c = applicationContext
        val manager = c.getSystemService(NotificationManager::class.java)
        if (names.isNotEmpty() && manager.areNotificationsEnabled()) {
            val title = c.getString(R.string.telegram_background)
            manager.createNotificationChannel(NotificationChannel("scripts", title, NotificationManager.IMPORTANCE_DEFAULT))
            val open = Intent(c, MainActivity::class.java).setAction("com.olerast.suflyor.INBOX")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val notification = Notification.Builder(c, "scripts")
                .setSmallIcon(R.drawable.ic_paste).setContentTitle(title).setNumber(names.size)
                .setContentText(names.joinToString(", ")).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(c, 71, open, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true).build()
            if (android.os.Build.VERSION.SDK_INT < 33 ||
                c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) manager.notify(710, notification)
        }
        return if (result.isSuccess) Result.success() else Result.retry()
    }
}
