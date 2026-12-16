package com.kamwithk.ankiconnectandroid

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.kamwithk.ankiconnectandroid.routing.Router
import com.kamwithk.ankiconnectandroid.routing.database.LocalAudioDatabase
import java.io.IOException

class Service : android.app.Service() {
    private var server: Router? = null
    private var pausedForScreenOff = false
    private var screenStateReceiverRegistered = false

    private val screenStateReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                applyScreenState()
                updateNotification(
                    if (pausedForScreenOff) R.string.server_notification_paused else R.string.service_status_running,
                )
            }
        }

    /**
     * Reopens the listening socket so a change to the bind address (loopback vs all interfaces)
     * takes effect without the user having to stop and start the server manually.
     */
    private val bindPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (PREF_ALLOW_LAN_ACCESS == key) {
                Log.i(TAG, "Bind preference changed; reopening the server socket")
                server?.stop()
                server = null
                applyScreenState()
            }
        }

    override fun onCreate() {
        super.onCreate()
        ServiceState.set(ServiceState.State.STARTING)

        val screenStateFilter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            screenStateFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        screenStateReceiverRegistered = true

        PreferenceManager
            .getDefaultSharedPreferences(this)
            .registerOnSharedPreferenceChangeListener(bindPreferenceListener)
    }

    private fun startServer() {
        if (server != null) {
            return
        }
        try {
            server = Router(PORT, this)
        } catch (e: IOException) {
            Log.w(TAG, "The server was unable to bind port $PORT", e)
        }
    }

    /**
     * Closes the listening socket while the screen is off (when the user opted in) so the radio is
     * not kept busy by inbound connections, and reopens it once the screen is back on.
     */
    private fun applyScreenState() {
        if (pauseServerWhenScreenOffEnabled() && !isScreenOn()) {
            if (server != null) {
                Log.i(TAG, "Screen off: closing the server socket to save battery")
                server?.stop()
                server = null
            }
            pausedForScreenOff = true
        } else {
            pausedForScreenOff = false
            startServer()
        }
    }

    private fun pauseServerWhenScreenOffEnabled(): Boolean =
        PreferenceManager
            .getDefaultSharedPreferences(this)
            .getBoolean(PREF_PAUSE_SERVER_WHEN_SCREEN_OFF, false)

    private fun isScreenOn(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager == null || powerManager.isInteractive
    }

    private fun buildNotification(contentTextRes: Int): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent =
            PendingIntent.getActivity(
                this,
                0,
                notificationIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        val stopIntent = Intent(this, Service::class.java).setAction(ACTION_STOP)
        val stopPendingIntent =
            PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        return NotificationCompat
            .Builder(this, MainActivity.CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(contentTextRes))
            .setSmallIcon(R.mipmap.app_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            // The service is re-started (and re-posts this notification) on every onStartCommand,
            // including START_STICKY relaunches; without this each one would alert again.
            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_stop, getString(R.string.action_stop_service), stopPendingIntent)
            .build()
    }

    private fun updateNotification(contentTextRes: Int) {
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification(contentTextRes))
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent != null && ACTION_STOP == intent.action) {
            Log.i(TAG, "Stop requested from the notification")
            ServiceState.set(ServiceState.State.STOPPING)
            stopSelf()
            return START_NOT_STICKY
        }

        val paused = pauseServerWhenScreenOffEnabled() && !isScreenOn()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(
                if (paused) R.string.server_notification_paused else R.string.service_status_running,
            ),
        )

        // onCreate normally binds the port, but retry here in case it was still in use then (for
        // example during an app update). Otherwise the UI would claim the server is running while
        // nothing is listening.
        applyScreenState()
        if (!pausedForScreenOff && server == null) {
            Log.e(TAG, "Could not bind port $PORT; stopping the server")
            Toast.makeText(this, getString(R.string.toast_server_port_in_use, PORT), Toast.LENGTH_LONG).show()
            ServiceState.set(ServiceState.State.STOPPED)
            stopSelf()
            return START_NOT_STICKY
        }

        ServiceState.set(ServiceState.State.RUNNING)
        return START_STICKY
    }

    override fun onDestroy() {
        PreferenceManager
            .getDefaultSharedPreferences(this)
            .unregisterOnSharedPreferenceChangeListener(bindPreferenceListener)
        if (screenStateReceiverRegistered) {
            unregisterReceiver(screenStateReceiver)
            screenStateReceiverRegistered = false
        }
        server?.stop()
        server = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        LocalAudioDatabase.invalidate()
        ServiceState.set(ServiceState.State.STOPPED)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val PORT = 8765
        const val ACTION_STOP = "com.kamwithk.ankiconnectandroid.action.STOP"
        private const val TAG = "AnkiconnectAndroid"
        private const val NOTIFICATION_ID = 1
        private const val PREF_PAUSE_SERVER_WHEN_SCREEN_OFF = "pause_server_when_screen_off"
        private const val PREF_ALLOW_LAN_ACCESS = "allow_lan_access"
    }
}
