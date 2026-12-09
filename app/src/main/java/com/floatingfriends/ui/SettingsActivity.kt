package com.floatingfriends.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.floatingfriends.FloatingFriendsApp
import com.floatingfriends.permissions.PermissionHelper
import com.floatingfriends.service.FloatingService

class SettingsActivity : AppCompatActivity() {

    private lateinit var app: FloatingFriendsApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as FloatingFriendsApp
        render()
    }

    private fun render() {
        val p = Ui.palette(this)
        Ui.page(this, title = "Settings", subtitle = "Support, privacy and appearance", back = true) { column ->
            val identity = Ui.card(this)
            val idBox = Ui.cardContent(identity)
            idBox.addView(Ui.title(this, "Your app ID", 17f))
            idBox.addView(Ui.body(this, app.settings.userId, 15f).apply {
                setTextColor(p.primary)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(0, Ui.dp(this@SettingsActivity, 8), 0, 0)
            })
            idBox.addView(Ui.body(this, "This ID links your orders and purchases. It is created once and never changes.", 12.5f))
            idBox.addView(Ui.button(this, "Copy app ID", primary = false) {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Floating Friends ID", app.settings.userId))
                Ui.toast(this, "Copied")
            })
            column.addView(identity)

            val theme = Ui.card(this)
            val themeBox = Ui.cardContent(theme)
            themeBox.addView(Ui.title(this, "Appearance", 17f))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("System" to 0, "Light" to 1, "Dark" to 2).forEach { (label, mode) ->
                row.addView(Ui.chip(this, label, app.settings.themeMode == mode) {
                    app.settings.themeMode = mode
                    Ui.applyTheme(this, mode)
                    recreate()
                })
            }
            themeBox.addView(row)
            column.addView(theme)

            val support = Ui.card(this)
            val supportBox = Ui.cardContent(support)
            supportBox.addView(Ui.title(this, "Help & support", 17f))
            supportBox.addView(Ui.body(this, PermissionHelper.batteryHint(), 12.5f))
            if (app.settings.supportNumber.isNotBlank()) {
                supportBox.addView(Ui.button(this, "Chat on WhatsApp", primary = false) {
                    val digits = app.settings.supportNumber.filter { it.isDigit() }
                    val text = Uri.encode("Hi! I need help with Floating Friends. My app ID is ${app.settings.userId}.")
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$text")))
                    }
                })
            }
            column.addView(support)

            val backend = Ui.card(this)
            val backendBox = Ui.cardContent(backend)
            backendBox.addView(Ui.title(this, "Online features (optional)", 17f))
            backendBox.addView(Ui.body(
                this,
                if (app.api.isConfigured()) "Connected to ${app.api.baseUrl()}"
                else "Offline mode. Everything except the catalog and approvals works without internet.",
                12.5f
            ))
            backendBox.addView(Ui.button(this, "Set backend URL", primary = false) {
                Ui.prompt(this, "Backend URL", "https://your-backend.example.com", app.settings.backendUrl) { value ->
                    app.settings.backendUrl = value
                    app.settings.catalogUrl = ""
                    Ui.toast(this, "Saved")
                    render()
                }
            })
            column.addView(backend)

            column.addView(Ui.button(this, "Stop floating friend", primary = false) {
                FloatingService.stop(this)
                app.settings.overlayRequested = false
                Ui.toast(this, "Stopped")
            })
            column.addView(Ui.body(
                this,
                "Floating Friends stores your characters, settings and ID only on this device. " +
                    "Nothing is uploaded unless you configure a backend and send an order.",
                12f
            ))
        }
    }
}
