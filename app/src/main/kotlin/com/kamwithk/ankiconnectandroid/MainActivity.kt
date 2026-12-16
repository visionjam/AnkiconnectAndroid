package com.kamwithk.ankiconnectandroid

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamwithk.ankiconnectandroid.ankidroid_api.IntegratedAPI
import com.kamwithk.ankiconnectandroid.ui.MainScreen
import com.kamwithk.ankiconnectandroid.ui.YomitanUrl
import com.kamwithk.ankiconnectandroid.ui.theme.AnkiconnectTheme

class MainActivity : ComponentActivity() {
    private lateinit var notificationManager: NotificationManager
    private lateinit var requestPermissionLauncher: ActivityResultLauncher<String>

    /** Set from the permission flow; observed by the Compose dialog. */
    private val showNotificationDialog = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        IntegratedAPI.authenticate(this)

        notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.app_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )

        // This cannot be inside attemptGrantNotificationPermissions(): it is called from a click
        // handler and registering there crashes the app (see stackoverflow.com/a/67582633).
        requestPermissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (!granted) {
                    toast(getString(R.string.toast_server_without_notification))
                }
                startService()
            }

        setContent {
            val serviceState by ServiceState.state.collectAsStateWithLifecycle()
            val urls =
                remember {
                    listOf(
                        YomitanUrl(R.string.url_label_ankiconnect, YomitanUrls.ankiConnect()),
                        YomitanUrl(R.string.url_label_local_audio, YomitanUrls.localAudio(this)),
                        YomitanUrl(R.string.url_label_forvo, YomitanUrls.forvo(this)),
                    )
                }

            AnkiconnectTheme {
                MainScreen(
                    serviceState = serviceState,
                    urls = urls,
                    onStart = { startServiceWithPermissionCheck() },
                    onStop = { stopServiceFromUi() },
                    onOpenSettings = {
                        startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                    },
                    onCopy = { copyToClipboard(it) },
                    showNotificationDialog = showNotificationDialog.value,
                    onNotificationDialogConfirm = {
                        showNotificationDialog.value = false
                        requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    onNotificationDialogDismiss = {
                        showNotificationDialog.value = false
                        startServiceWithoutNotifications()
                    },
                )
            }
        }
    }

    private fun startServiceWithPermissionCheck() {
        if (notificationManager.areNotificationsEnabled()) {
            startService()
        } else {
            attemptGrantNotificationPermissions()
        }
    }

    private fun attemptGrantNotificationPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            // Nothing else we can do on older SDK versions.
            startServiceWithoutNotifications()
            return
        }
        if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            showNotificationDialog.value = true
        } else {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun startServiceWithoutNotifications() {
        toast(getString(R.string.toast_server_without_notification))
        startService()
    }

    private fun startService() {
        ServiceState.set(ServiceState.State.STARTING)
        val serviceIntent = Intent(this, Service::class.java)
        try {
            ContextCompat.startForegroundService(this, serviceIntent)
        } catch (e: RuntimeException) {
            ServiceState.set(ServiceState.State.STOPPED)
            toast(getString(R.string.toast_server_start_failed, e.message))
        }
    }

    private fun stopServiceFromUi() {
        ServiceState.set(ServiceState.State.STOPPING)
        if (!stopService(Intent(this, Service::class.java))) {
            // The service was not running after all.
            ServiceState.set(ServiceState.State.STOPPED)
        }
    }

    private fun copyToClipboard(url: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), url))
        // Android 13+ shows its own "Copied" confirmation, so only toast on older releases.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            toast(getString(R.string.url_copied, url))
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val CHANNEL_ID = "ankiConnectAndroid"
    }
}
