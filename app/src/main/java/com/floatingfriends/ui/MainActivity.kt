package com.floatingfriends.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.floatingfriends.FloatingFriendsApp
import com.floatingfriends.R
import com.floatingfriends.data.Character
import com.floatingfriends.permissions.PermissionHelper
import com.floatingfriends.service.FloatingService
import com.floatingfriends.service.ServiceState
import com.floatingfriends.settings.AppSettings
import com.google.android.material.card.MaterialCardView

class MainActivity : AppCompatActivity() {

    private lateinit var app: FloatingFriendsApp
    private lateinit var settings: AppSettings
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as FloatingFriendsApp
        settings = app.settings
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val active = app.repository.active()
        val p = Ui.palette(this)
        Ui.page(
            this,
            title = "Floating Friends",
            subtitle = "Little companions, everywhere you go.",
            action = "My ID" to { showUserId() }
        ) { column ->
            column.addView(heroCard(active))
            if (!PermissionHelper.canDrawOverlays(this) || PermissionHelper.needsNotificationPermission(this)) {
                column.addView(permissionCard())
            }
            settings.cachedAnnouncement.takeIf { it.isNotBlank() }?.let { message ->
                column.addView(announcementCard(message))
            }
            column.addView(sectionLabel("Explore"))
            column.addView(quickActions())
            column.addView(supportCard())
            column.addView(TextView(this).apply {
                text = "Floating Friends V2 \u2022 ${settings.userId}"
                textSize = 11.5f
                setTextColor(p.muted)
                gravity = Gravity.CENTER
                setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0)
            })
        }
    }

    private fun sectionLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        letterSpacing = 0.08f
        setTextColor(Ui.palette(this@MainActivity).muted)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setPadding(Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 8), 0, Ui.dp(this@MainActivity, 10))
    }

    private fun heroCard(active: Character?): View {
        val p = Ui.palette(this)
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        if (active == null) {
            box.addView(Ui.title(this, "No friends yet"))
            box.addView(Ui.body(this, "Install a character pack to get started."))
            box.addView(Ui.button(this, "Open library") { startActivity(Intent(this, LibraryActivity::class.java)) })
            return card
        }
        val running = ServiceState.running || settings.overlayRequested
        val preview = AnimationPreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(this@MainActivity, 190))
            show(active, app.animationFactory)
            tintColor = settings.tintColor
            effect = settings.effect
        }
        box.addView(preview)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0)
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(Ui.title(this, active.name, 22f))
        titles.addView(Ui.body(this, if (running) "Floating above your apps" else "Ready to float", 13f).apply {
            setTextColor(if (running) 0xFF35C48B.toInt() else p.muted)
        })
        row.addView(titles, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Ui.badge(this, "ACTIVE", p.primary))
        box.addView(row)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
        }
        val startStop = Ui.button(this, if (running) "Stop floating" else "Start floating", primary = !running) {
            toggleOverlay(running)
        }
        startStop.layoutParams = LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { rightMargin = Ui.dp(this@MainActivity, 8) }
        val customize = Ui.button(this, "Customize", primary = false) { openDetail(active) }
        customize.layoutParams = LinearLayout.LayoutParams(0, Ui.WRAP, 1f)
        actions.addView(startStop)
        actions.addView(customize)
        box.addView(actions)

        box.addView(Ui.body(this, "Tap to say hi \u2022 double-tap to play \u2022 long-press for options", 11.5f).apply {
            setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0)
        })
        return card
    }

    private fun toggleOverlay(running: Boolean) {
        if (running) {
            FloatingService.stop(this)
            settings.overlayRequested = false
            Ui.toast(this, "Your friend is resting.")
            handler.postDelayed({ render() }, 350)
            return
        }
        if (!PermissionHelper.canDrawOverlays(this)) {
            Ui.confirm(
                this,
                "Allow display over apps",
                getString(R.string.overlay_permission_hint),
                "Open settings"
            ) {
                PermissionHelper.openOverlaySettings(this)
            }
            return
        }
        if (PermissionHelper.needsNotificationPermission(this)) {
            PermissionHelper.requestNotificationPermission(this)
        }
        settings.overlayRequested = true
        FloatingService.start(this)
        Ui.toast(this, "Your friend is floating!")
        handler.postDelayed({ render() }, 600)
    }

    private fun permissionCard(): View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "One quick setup step", 16f))
        if (!PermissionHelper.canDrawOverlays(this)) {
            box.addView(Ui.body(this, getString(R.string.overlay_permission_hint)))
            box.addView(Ui.button(this, "Allow display over apps") {
                PermissionHelper.openOverlaySettings(this)
            })
        } else {
            box.addView(Ui.body(this, "Turn on notifications so you always see the stop button for your floating friend."))
            box.addView(Ui.button(this, "Allow notifications") {
                PermissionHelper.requestNotificationPermission(this)
            })
        }
        return card
    }

    private fun announcementCard(message: String): View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.badge(this, "NEWS", Ui.palette(this).accent))
        box.addView(Ui.body(this, message).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        return card
    }

    private fun quickActions(): View {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        grid.addView(actionRow(
            action("My friends", "${app.repository.all().size} available", "#7C5CFF") {
                startActivity(Intent(this, LibraryActivity::class.java))
            },
            action("Premium store", "New looks & extras", "#FF6FAE") {
                startActivity(Intent(this, StoreActivity::class.java))
            }
        ))
        grid.addView(actionRow(
            action("Customize", "Colours, size, mood", "#38BDF8") {
                app.repository.active()?.let { openDetail(it) }
            },
            action("Settings", "Support & privacy", "#FBBF24") {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
        ))
        return grid
    }

    private class Action(val title: String, val subtitle: String, val tint: String, val onClick: () -> Unit)

    private fun action(title: String, subtitle: String, tint: String, onClick: () -> Unit) =
        Action(title, subtitle, tint, onClick)

    private fun actionRow(first: Action, second: Action): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 12))
        }
        row.addView(actionCard(first), LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply {
            rightMargin = Ui.dp(this@MainActivity, 6)
        })
        row.addView(actionCard(second), LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply {
            leftMargin = Ui.dp(this@MainActivity, 6)
        })
        return row
    }

    private fun actionCard(action: Action): View {
        val card = Ui.card(this).apply {
            isClickable = true
            setOnClickListener { action.onClick() }
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP)
        }
        val box = Ui.cardContent(card)
        box.addView(TextView(this).apply {
            text = "\u25CF"
            textSize = 18f
            setTextColor(android.graphics.Color.parseColor(action.tint))
        })
        box.addView(Ui.title(this, action.title, 15.5f).apply {
            setPadding(0, Ui.dp(this@MainActivity, 6), 0, 0)
        })
        box.addView(Ui.body(this, action.subtitle, 12f))
        return card
    }

    private fun supportCard(): View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "Help & support", 16f))
        box.addView(Ui.body(this, "Stuck, found a bug, or want to suggest a new friend? Message us on WhatsApp."))
        val number = settings.supportNumber
        if (number.isNotBlank()) {
            box.addView(Ui.button(this, "Chat on WhatsApp", primary = false) {
                openWhatsApp(number)
            })
        }
        box.addView(Ui.link(this, "Tips for smooth floating") {
            Ui.confirm(this, "Keep it smooth", PermissionHelper.batteryHint(), "Got it", onConfirm = {})
        })
        return card
    }

    private fun openWhatsApp(number: String) {
        val digits = number.filter { it.isDigit() }
        val text = Uri.encode("Hi! I need help with Floating Friends. My app ID is ${settings.userId}.")
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$text"))) }
            .onFailure { Ui.toast(this, "No app can open WhatsApp links.") }
    }

    private fun openDetail(character: Character) {
        startActivity(Intent(this, CharacterDetailActivity::class.java)
            .putExtra(CharacterDetailActivity.EXTRA_ID, character.id))
    }

    private fun showUserId() {
        val id = settings.userId
        Ui.prompt(this, "Your app ID", "Share this ID when you order premium items", initial = id) {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Floating Friends ID", id))
            Ui.toast(this, "App ID copied")
        }
    }
}
