package com.kamwithk.ankiconnectandroid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import com.kamwithk.ankiconnectandroid.routing.database.LocalAudioImporter
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground service that imports a user-selected {@code android.db} so a multi-gigabyte copy is
 * not killed while the app is in the background.
 */
class LocalAudioImportService : android.app.Service() {
    private val cancelled = AtomicBoolean(false)
    private var notificationManager: NotificationManager? = null
    private var worker: Thread? = null
    private var lastProgressUpdate = 0L

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        val progressChannel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_import),
                NotificationManager.IMPORTANCE_LOW,
            )
        // A separate, higher-importance channel for the result. Channel importance cannot be
        // raised after creation, so the result must not share the low-importance progress channel.
        val resultChannel =
            NotificationChannel(
                RESULT_CHANNEL_ID,
                getString(R.string.notification_channel_import_results),
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        notificationManager?.createNotificationChannels(listOf(progressChannel, resultChannel))
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (ACTION_CANCEL == intent.action) {
            cancelled.set(true)
            return START_NOT_STICKY
        }

        val uri = intent.data
        if (uri == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(
            NOTIFICATION_ID,
            buildProgressNotification(getString(R.string.import_progress), 0, -1),
        )

        if (worker?.isAlive == true) {
            return START_NOT_STICKY
        }

        worker = Thread({ runImport(uri) }, "local-audio-import").also { it.start() }
        return START_NOT_STICKY
    }

    private fun runImport(uri: Uri) {
        val result = LocalAudioImporter.importFromUri(this, uri, ::updateProgress, cancelled)

        PreferenceManager
            .getDefaultSharedPreferences(this)
            .edit()
            .putString(PREF_LAST_RESULT, result.message)
            .apply()

        val manager = notificationManager
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildResultNotification(result.message))
            stopForeground(STOP_FOREGROUND_DETACH)
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }

        // Toast also works when notifications are disabled, so the outcome is never silent.
        showToast(result.message)
        stopSelf()
    }

    /**
     * Progress updates are throttled: a fast local copy can produce hundreds of callbacks per
     * second, which the notification manager rate-limits anyway.
     */
    private fun updateProgress(
        copied: Long,
        total: Long,
    ) {
        val manager = notificationManager ?: return
        val now = SystemClock.elapsedRealtime()
        val percent = if (total > 0) minOf(100L, copied * 100 / total).toInt() else -1
        if (percent != 100 && now - lastProgressUpdate < PROGRESS_THROTTLE_MS) {
            return
        }
        lastProgressUpdate = now

        val text =
            if (percent >= 0) {
                getString(R.string.import_progress_percent, percent)
            } else {
                getString(R.string.import_progress)
            }
        manager.notify(NOTIFICATION_ID, buildProgressNotification(text, copied, total))
    }

    /** Called on Android 15+ when a {@code dataSync} foreground service hits its time limit. */
    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        cancelled.set(true)
        showToast(getString(R.string.import_timeout))
        stopSelf()
    }

    private fun showToast(message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun buildProgressNotification(
        text: String,
        copied: Long,
        total: Long,
    ): Notification {
        val builder =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(text)
                .setSmallIcon(R.mipmap.app_launcher)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, getString(R.string.action_cancel), cancelPendingIntent())

        if (total > 0) {
            builder.setProgress(100, minOf(100L, copied * 100 / total).toInt(), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun buildResultNotification(message: String): Notification =
        NotificationCompat
            .Builder(this, RESULT_CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(message)
            .setSmallIcon(R.mipmap.app_launcher)
            .setAutoCancel(true)
            .build()

    private fun cancelPendingIntent(): PendingIntent {
        val intent = Intent(this, LocalAudioImportService::class.java).setAction(ACTION_CANCEL)
        return PendingIntent.getService(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    override fun onDestroy() {
        worker?.interrupt()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_IMPORT = "com.kamwithk.ankiconnectandroid.action.IMPORT_LOCAL_AUDIO"
        const val ACTION_CANCEL = "com.kamwithk.ankiconnectandroid.action.CANCEL_LOCAL_AUDIO_IMPORT"
        const val EXTRA_URI = "uri"

        /** Preference key holding the last import result, surfaced in the settings screen. */
        const val PREF_LAST_RESULT = "local_audio_last_import_result"

        private const val CHANNEL_ID = "localAudioImport"
        private const val RESULT_CHANNEL_ID = "localAudioImportResult"
        private const val NOTIFICATION_ID = 2
        private const val PROGRESS_THROTTLE_MS = 500L

        /** Intent used to start an import from an activity. */
        fun importIntent(
            context: Context,
            uri: Uri,
        ): Intent =
            Intent(context, LocalAudioImportService::class.java).apply {
                action = ACTION_IMPORT
                data = uri
            }
    }
}
