package com.floatingfriends.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.floatingfriends.settings.AppSettings

/** Restores the floating friend after a reboot, but only if the user left it running. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val settings = AppSettings(context)
        if (!settings.overlayRequested) return
        if (!Settings.canDrawOverlays(context)) return
        runCatching { FloatingService.start(context) }
    }
}
