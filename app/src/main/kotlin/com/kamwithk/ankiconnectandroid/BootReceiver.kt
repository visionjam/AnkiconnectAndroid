package com.kamwithk.ankiconnectandroid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager

/**
 * Optionally starts the AnkiConnect server after a reboot.
 *
 * <p>The {@code BOOT_COMPLETED} broadcast is one of the allowed exemptions to Android's background
 * foreground-service start restrictions.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action
        if (Intent.ACTION_BOOT_COMPLETED != action &&
            "android.intent.action.QUICKBOOT_POWERON" != action &&
            "com.htc.intent.action.QUICKBOOT_POWERON" != action
        ) {
            return
        }

        val startOnBoot =
            PreferenceManager
                .getDefaultSharedPreferences(context)
                .getBoolean("start_on_boot", true)
        if (!startOnBoot) {
            return
        }

        ContextCompat.startForegroundService(context, Intent(context, Service::class.java))
    }
}
