package com.floatingfriends.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.floatingfriends.FloatingFriendsApp
import com.floatingfriends.data.Character
import com.floatingfriends.permissions.PermissionHelper
import com.floatingfriends.service.FloatingService
import com.floatingfriends.settings.VisualEffect
import com.google.android.material.slider.Slider

class CharacterDetailActivity : AppCompatActivity() {

    private lateinit var app: FloatingFriendsApp
    private lateinit var preview: AnimationPreviewView
    private var character: Character? = null
    private var colorRow: LinearLayout? = null
    private var effectRow: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as FloatingFriendsApp
        val id = intent.getStringExtra(EXTRA_ID) ?: app.settings.activeCharacterId
        character = id?.let { app.repository.byId(it) } ?: app.repository.active()
        if (character == null) {
            finish()
            return
        }
        render()
    }

    private fun render() {
        val c = character ?: return
        val p = Ui.palette(this)
        Ui.page(this, title = c.name, subtitle = "by ${c.author}", back = true) { column ->
            preview = AnimationPreviewView(this).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(this@CharacterDetailActivity, 230))
                show(c, app.animationFactory)
                tintColor = app.settings.tintColor
                effect = app.settings.effect
            }
            column.addView(preview)

            val badges = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, Ui.dp(this@CharacterDetailActivity, 10), 0, Ui.dp(this@CharacterDetailActivity, 6))
            }
            val unlocked = app.repository.isUnlocked(c)
            badges.addView(Ui.badge(
                this,
                when {
                    !unlocked -> "LOCKED"
                    c.premium -> "PREMIUM"
                    else -> "FREE"
                },
                when {
                    !unlocked -> p.muted
                    c.premium -> p.accent
                    else -> 0xFF35C48B.toInt()
                }
            ))
            badges.addView(Ui.chip(this, if (c.isBuiltin) "built-in" else "imported").apply {
                layoutParams = LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { leftMargin = Ui.dp(this@CharacterDetailActivity, 6) }
            })
            column.addView(badges)

            column.addView(Ui.body(this, c.description.ifBlank { "A friendly little companion." }, 14.5f).apply {
                gravity = Gravity.CENTER
            })

            if (!unlocked) {
                column.addView(Ui.button(this, "Unlock with ${c.priceLabel}") {
                    startActivity(Intent(this, StoreActivity::class.java))
                })
            } else {
                column.addView(Ui.button(this, "Use ${c.name}") { useFriend(c) })
            }

            column.addView(Ui.spacer(this, 6))
            column.addView(customizationCard(c))
            column.addView(manageCard(c))
            column.addView(packInfoCard(c))
        }
    }

    private fun customizationCard(c: Character): View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "Make it yours", 17f))
        box.addView(Ui.body(this, "Changes save automatically and apply to the floating friend instantly."))

        box.addView(sliderRow("Size", app.settings.sizeScale, 0.6f, 1.6f, 0.05f) { value ->
            app.settings.sizeScale = value
            refreshOverlay()
        })
        box.addView(sliderRow("Move speed", app.settings.speedScale, 0.5f, 1.8f, 0.05f) { value ->
            app.settings.speedScale = value
            refreshOverlay()
        })
        box.addView(sliderRow("Animation speed", app.settings.fpsScale, 0.5f, 1.8f, 0.05f) { value ->
            app.settings.fpsScale = value
        })

        box.addView(Ui.body(this, "Tint", 13f).apply { setPadding(0, Ui.dp(this@CharacterDetailActivity, 6), 0, Ui.dp(this@CharacterDetailActivity, 6)) })
        val scroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        colorRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        scroll.addView(colorRow)
        box.addView(scroll)
        renderColors(c)

        box.addView(Ui.body(this, "Effect", 13f).apply { setPadding(0, Ui.dp(this@CharacterDetailActivity, 8), 0, Ui.dp(this@CharacterDetailActivity, 6)) })
        effectRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        box.addView(effectRow)
        renderEffects()
        return card
    }

    private fun sliderRow(
        label: String,
        initial: Float,
        from: Float,
        to: Float,
        step: Float,
        onChange: (Float) -> Unit
    ): View {
        val p = Ui.palette(this)
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(this@CharacterDetailActivity, 8), 0, 0)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        header.addView(Ui.body(this, label, 13f), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        val valueLabel = TextView(this).apply {
            text = "%.2f\u00D7".format(initial)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(p.primary)
        }
        header.addView(valueLabel)
        wrapper.addView(header)
        val slider = Slider(this).apply {
            valueFrom = from
            valueTo = to
            stepSize = step
            value = initial.coerceIn(from, to)
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP)
            addOnChangeListener { _, value, fromUser ->
                if (fromUser) {
                    valueLabel.text = "%.2f\u00D7".format(value)
                    onChange(value)
                }
            }
        }
        wrapper.addView(slider)
        return wrapper
    }

    private fun renderColors(c: Character) {
        val row = colorRow ?: return
        row.removeAllViews()
        val p = Ui.palette(this)
        val swatches = listOf(
            0 to "Original",
            0xFFFF6FAE.toInt() to "Pink",
            0xFF7C5CFF.toInt() to "Violet",
            0xFF38BDF8.toInt() to "Sky",
            0xFF35C48B.toInt() to "Mint",
            0xFFFBBF24.toInt() to "Gold",
            0xFFFF7043.toInt() to "Coral"
        )
        swatches.forEachIndexed { index, pair ->
            val premium = index >= 5
            val circle = View(this).apply {
                val diameter = Ui.dp(this@CharacterDetailActivity, 40)
                layoutParams = LinearLayout.LayoutParams(diameter, diameter).apply {
                    rightMargin = Ui.dp(this@CharacterDetailActivity, 10)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (pair.first == 0) (if (p.isNight) 0xFF3A2F55.toInt() else 0xFFFFFFFF.toInt()) else pair.first)
                    setStroke(
                        Ui.dp(this@CharacterDetailActivity, if (app.settings.tintColor == pair.first) 3 else 1),
                        if (app.settings.tintColor == pair.first) p.primary else p.border
                    )
                }
                alpha = if (!c.tintable) 0.3f else 1f
                isClickable = true
                contentDescription = pair.second
                setOnClickListener {
                    if (!c.tintable) {
                        Ui.toast(this@CharacterDetailActivity, "This friend does not support tinting.")
                        return@setOnClickListener
                    }
                    if (premium && !app.settings.isEntitled("effects_pack")) {
                        Ui.confirm(
                            this@CharacterDetailActivity,
                            "Premium colour",
                            "Gold and coral tints are part of the style pack. Order it from the store and unlock it after approval.",
                            "Open store"
                        ) { startActivity(Intent(this@CharacterDetailActivity, StoreActivity::class.java)) }
                        return@setOnClickListener
                    }
                    app.settings.tintColor = pair.first
                    preview.tintColor = pair.first
                    refreshOverlay()
                    renderColors(c)
                }
            }
            row.addView(circle)
        }
    }

    private fun renderEffects() {
        val row = effectRow ?: return
        row.removeAllViews()
        val premium = setOf(VisualEffect.SPARKLE, VisualEffect.HEARTS)
        VisualEffect.values().forEach { effect ->
            val selected = app.settings.effect == effect
            val chip = Ui.chip(this, effect.name.lowercase().replaceFirstChar { it.uppercase() }, selected) {
                if (effect in premium && !app.settings.isEntitled("effects_pack")) {
                    Ui.confirm(
                        this,
                        "Premium effect",
                        "Sparkles and hearts are included in the style pack. Unlock them after your order is approved.",
                        "Open store"
                    ) { startActivity(Intent(this, StoreActivity::class.java)) }
                } else {
                    app.settings.effect = effect
                    preview.effect = effect
                    renderEffects()
                    refreshOverlay()
                }
            }
            row.addView(chip)
        }
    }

    private fun manageCard(c: Character): View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "Manage", 17f))
        val available = app.repository.isAvailable(c)
        box.addView(Ui.body(
            this,
            if (available) "This friend is visible in the floating rotation."
            else "This friend is hidden and will not appear when floating."
        ))
        box.addView(Ui.button(this, if (available) "Hide from rotation" else "Show in rotation", primary = false) {
            app.repository.setEnabled(c, !available)
            if (!available && app.settings.activeCharacterId == null) app.repository.setActive(c)
            refreshOverlay()
            render()
        })
        if (!c.isBuiltin) {
            box.addView(Ui.button(this, "Delete imported friend", primary = false) {
                Ui.confirm(
                    this,
                    "Delete ${c.name}?",
                    "This removes the downloaded files from your phone. You can install the pack again later.",
                    "Delete",
                    destructive = true
                ) {
                    app.repository.delete(c)
                    finish()
                }
            })
        }
        return card
    }

    private fun packInfoCard(c: Character): View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "Pack details", 15f))
        val type = c.animation.type.name.replace('_', ' ').lowercase()
        val details = buildString {
            append("Version ${c.version}\n")
            append("Animation: $type \u2022 ${c.animation.frameCount.coerceAtLeast(1)} frames \u2022 ${c.animation.fps} fps\n")
            append("Movement: ${c.movement.name.lowercase()} \u2022 base speed ${"%.1f".format(c.speed)}\u00D7\n")
            append(if (c.isBuiltin) "Bundled with the app" else "Stored on this device")
        }
        box.addView(Ui.body(this, details, 12.5f))
        return card
    }

    private fun useFriend(c: Character) {
        if (!app.repository.isUnlocked(c)) {
            startActivity(Intent(this, StoreActivity::class.java))
            return
        }
        app.repository.setActive(c)
        if (PermissionHelper.canDrawOverlays(this)) {
            app.settings.overlayRequested = true
            if (!com.floatingfriends.service.ServiceState.running) FloatingService.start(this)
            else FloatingService.refresh(this)
            Ui.toast(this, "${c.name} is ready to float!")
            finish()
        } else {
            Ui.confirm(
                this,
                "Allow display over apps",
                getString(com.floatingfriends.R.string.overlay_permission_hint),
                "Open settings"
            ) { PermissionHelper.openOverlaySettings(this) }
        }
    }

    private fun refreshOverlay() {
        FloatingService.refresh(this)
    }

    companion object {
        const val EXTRA_ID = "character_id"
    }
}
