package com.floatingfriends.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.floatingfriends.FloatingFriendsApp
import com.floatingfriends.data.Character
import com.floatingfriends.data.PackInstaller
import java.util.concurrent.Executors

class LibraryActivity : AppCompatActivity() {

    private lateinit var app: FloatingFriendsApp
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private val pickZip = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) inspectPack(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as FloatingFriendsApp
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val characters = app.repository.all()
        Ui.page(
            this,
            title = "My friends",
            subtitle = "${characters.size} in your collection",
            back = true,
            action = "Import" to { pickZip.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed", "*/*")) }
        ) { column ->
            column.addView(importCard())
            column.addView(chipRow(characters))
            val rows = characters.chunked(2)
            rows.forEach { pair ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, Ui.dp(this@LibraryActivity, 12))
                }
                pair.forEachIndexed { index, character ->
                    val params = LinearLayout.LayoutParams(0, Ui.WRAP, 1f)
                    if (pair.size == 1) {
                        row.addView(characterCard(character), params)
                        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                    } else {
                        params.rightMargin = if (index == 0) Ui.dp(this@LibraryActivity, 6) else 0
                        params.leftMargin = if (index == 1) Ui.dp(this@LibraryActivity, 6) else 0
                        row.addView(characterCard(character), params)
                    }
                }
                column.addView(row)
            }
        }
    }

    private fun chipRow(characters: List<Character>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@LibraryActivity, 2), 0, Ui.dp(this@LibraryActivity, 12))
        }
        row.addView(Ui.chip(this, "${characters.count { it.isBuiltin }} built-in", selected = true))
        row.addView(Ui.chip(this, "${characters.count { !it.isBuiltin }} imported"))
        return row
    }

    private fun importCard(): View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "Add a new friend", 17f))
        box.addView(Ui.body(this, "Install a character pack (.zip) made by you or downloaded from the premium store. Everything stays on your phone and works offline."))
        box.addView(Ui.button(this, "Choose a .zip pack") {
            pickZip.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed", "*/*"))
        })
        return card
    }

    private fun characterCard(character: Character): View {
        val p = Ui.palette(this)
        val card = Ui.card(this).apply {
            isClickable = true
            setOnClickListener { open(character) }
        }
        val box = Ui.cardContent(card)
        val preview = AnimationPreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(this@LibraryActivity, 108))
            show(character, app.animationFactory)
            tintColor = if (app.repository.isUnlocked(character)) app.settings.tintColor else 0
            alpha = if (app.repository.isUsable(character)) 1f else 0.45f
        }
        box.addView(preview)
        box.addView(Ui.title(this, character.name, 15.5f).apply {
            setPadding(0, Ui.dp(this@LibraryActivity, 6), 0, 0)
            maxLines = 1
        })
        val badges = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@LibraryActivity, 5), 0, 0)
        }
        val unlocked = app.repository.isUnlocked(character)
        badges.addView(Ui.badge(
            this,
            when {
                !unlocked -> "LOCKED"
                character.premium -> "PREMIUM"
                else -> "FREE"
            },
            when {
                !unlocked -> p.muted
                character.premium -> p.accent
                else -> 0xFF35C48B.toInt()
            }
        ))
        if (!app.repository.isAvailable(character)) {
            badges.addView(Ui.chip(this, "hidden").apply {
                layoutParams = LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { leftMargin = Ui.dp(this@LibraryActivity, 4) }
            })
        }
        box.addView(badges)
        return card
    }

    private fun open(character: Character) {
        startActivity(Intent(this, CharacterDetailActivity::class.java)
            .putExtra(CharacterDetailActivity.EXTRA_ID, character.id))
    }

    private fun inspectPack(uri: android.net.Uri) {
        val label = dialogLabel("Checking your pack\u2026")
        val dialog = progressDialog(label)
        dialog.show()
        worker.execute {
            val result = runCatching { app.packInstaller.inspect(uri) { progress ->
                handler.post { label.text = progress.label + "\u2026" }
            } }
            handler.post {
                runCatching { dialog.dismiss() }
                result.onSuccess { inspection -> showPreview(inspection) }
                    .onFailure { Ui.toast(this, it.message ?: "That pack could not be read.") }
            }
        }
    }

    private fun showPreview(inspection: PackInstaller.Inspection) {
        val character = inspection.character
        val p = Ui.palette(this)
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@LibraryActivity, 20), Ui.dp(this@LibraryActivity, 6), Ui.dp(this@LibraryActivity, 20), 0)
        }
        val preview = AnimationPreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(this@LibraryActivity, 190))
            show(character, app.animationFactory)
        }
        view.addView(preview)
        view.addView(Ui.title(this, character.name, 20f).apply { gravity = Gravity.CENTER })
        view.addView(Ui.body(this, character.description.ifBlank { "A new friend for your collection." }, 13.5f).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@LibraryActivity, 6), 0, 0)
        })
        val details = TextView(this).apply {
            text = buildString {
                append("By ${character.author}\n")
                append(character.animation.type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() })
                append(" \u2022 ${character.animation.frameCount.coerceAtLeast(1)} frame(s) \u2022 ${character.animation.fps} fps\n")
                append("Speed ${"%.1f".format(character.speed)}x \u2022 Size ${character.sizeDp}dp")
                if (character.premium) append("\nPremium character \u2013 ${character.priceLabel}")
            }
            textSize = 12.5f
            setTextColor(p.muted)
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@LibraryActivity, 10), 0, 0)
        }
        view.addView(details)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(view)
            .setNegativeButton("Cancel") { _, _ -> inspection.discard() }
            .setPositiveButton("Install") { _, _ -> commit(inspection) }
            .setOnCancelListener { inspection.discard() }
            .create()
        dialog.show()
    }

    private fun commit(inspection: PackInstaller.Inspection) {
        val dialog = progressDialog(dialogLabel("Installing\u2026"))
        dialog.show()
        worker.execute {
            val result = runCatching { inspection.commit() }
            handler.post {
                runCatching { dialog.dismiss() }
                result.onSuccess {
                    Ui.toast(this, "${it.name} joined your friends!")
                    render()
                }.onFailure {
                    inspection.discard()
                    Ui.toast(this, it.message ?: "Could not install that pack.")
                }
            }
        }
    }

    private fun dialogLabel(message: String): TextView = TextView(this).apply {
        text = message
        setPadding(Ui.dp(this@LibraryActivity, 24), Ui.dp(this@LibraryActivity, 10), Ui.dp(this@LibraryActivity, 24), 0)
        textSize = 14f
        setTextColor(Ui.palette(this@LibraryActivity).text)
    }

    private fun progressDialog(label: TextView): AlertDialog = AlertDialog.Builder(this)
        .setTitle("Please wait")
        .setView(label)
        .setCancelable(false)
        .create()
}
