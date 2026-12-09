package com.floatingfriends.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.floatingfriends.FloatingFriendsApp
import com.floatingfriends.net.BackendApi
import com.floatingfriends.service.FloatingService
import java.util.concurrent.Executors

/** Premium store, manual order flow and order history. Server approval only. */
class StoreActivity : AppCompatActivity() {

    private lateinit var app: FloatingFriendsApp
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var status: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as FloatingFriendsApp
        render()
    }

    private fun render() {
        val p = Ui.palette(this)
        Ui.page(this, title = "Premium store", subtitle = "One-time unlocks, no subscription", back = true) { column ->
            column.addView(Ui.body(
                this,
                "Premium friends and styles are unlocked by a person, not by an automated check. " +
                    "After you send payment, submit the order and wait for approval."
            ))
            column.addView(itemCard("Style pack", "Gold & coral tints, sparkle and heart effects.", "৳149", "effects_pack"))
            column.addView(itemCard("Premium friend", "Any friend marked Premium in the catalog.", "৳199", "premium_friend"))
            column.addView(paymentCard())
            column.addView(ordersCard())

            status?.let { message ->
                val card = Ui.card(this)
                val box = Ui.cardContent(card)
                box.addView(Ui.title(this, "Last update", 15f))
                box.addView(Ui.body(this, message, 13f))
                column.addView(card)
            }

            if (app.api.isConfigured()) {
                column.addView(Ui.button(this, "Refresh purchases", primary = false) { refresh() })
            } else {
                column.addView(Ui.body(
                    this,
                    "No backend is configured yet, so orders stay on this device and cannot be approved. " +
                        "See docs/BACKEND.md to deploy the free backend, then paste its URL in Settings.",
                    12.5f
                ))
            }
            column.addView(TextView(this).apply {
                text = "Your app ID: ${app.settings.userId}"
                textSize = 12f
                setTextColor(p.muted)
                gravity = Gravity.CENTER
                setPadding(0, Ui.dp(this@StoreActivity, 10), 0, 0)
            })
        }
    }

    private fun itemCard(title: String, description: String, price: String, sku: String): android.view.View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(Ui.title(this, title, 17f), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        header.addView(Ui.badge(this, price, Ui.palette(this).primary))
        box.addView(header)
        box.addView(Ui.body(this, description, 13f))
        box.addView(Ui.button(this, "Order $title") { order(sku, title, price) })
        return card
    }

    private fun paymentCard(): android.view.View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "How to pay", 17f))
        val instructions = app.settings.paymentInstructions.ifBlank {
            "Payment details appear here after the administrator publishes them in the dashboard. " +
                "Never send money to an account you cannot verify."
        }
        box.addView(Ui.body(this, instructions, 13f))
        return card
    }

    private fun ordersCard(): android.view.View {
        val card = Ui.card(this)
        val box = Ui.cardContent(card)
        box.addView(Ui.title(this, "Your orders", 17f))
        box.addView(Ui.body(this, "Orders are checked against your app ID. Only an administrator can approve them.", 12.5f))
        return card
    }

    private fun order(sku: String, title: String, price: String) {
        Ui.prompt(this, "Send ${price.removePrefix("৳")} for $title", "Transaction reference (TrxID) after you pay", multiline = false) { ref ->
            if (ref.length < 4) {
                Ui.toast(this, "Enter the transaction reference from your payment.")
                return@prompt
            }
            if (!app.api.isConfigured()) {
                status = "Backend not configured. Your reference was not submitted, so nothing was unlocked."
                render()
                return@prompt
            }
            status = "Sending order\u2026"
            render()
            worker.execute {
                val result = runCatching {
                    app.api.createOrder(sku, "character", price.filter { it.isDigit() }.toIntOrNull() ?: 0, ref)
                }
                handler.post {
                    status = result.fold(
                        { "Order submitted. Status: ${it.optString("status", "pending")}. You will see it here once approved." },
                        { "Could not submit: ${it.message}" }
                    )
                    render()
                }
            }
        }
    }

    private fun refresh() {
        status = "Checking purchases\u2026"
        render()
        worker.execute {
            val config = app.api.fetchConfig()
            val entitlements = runCatching { app.api.fetchEntitlements() }.getOrNull()
            handler.post {
                config?.let {
                    app.settings.cachedAnnouncement = it.optString("announcement", "")
                    app.settings.supportNumber = it.optString("supportNumber", "")
                    app.settings.paymentInstructions = it.optString("paymentInstructions", "")
                }
                entitlements?.let { app.settings.replaceEntitlements(it) }
                FloatingService.refresh(this)
                status = if (entitlements == null) "Could not reach the server." else "Purchases updated."
                render()
            }
        }
    }
}
