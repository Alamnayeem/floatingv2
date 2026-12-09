package com.floatingfriends.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

data class Palette(
    val bgTop: Int,
    val bgBottom: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val text: Int,
    val muted: Int,
    val primary: Int,
    val accent: Int,
    val border: Int,
    val danger: Int,
    val isNight: Boolean
)

/** Small design system so every screen shares the same spacing, type and colour. */
object Ui {

    fun palette(context: Context): Palette {
        val night = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return if (night) {
            Palette(
                bgTop = 0xFF171128.toInt(), bgBottom = 0xFF0E0A18.toInt(),
                surface = 0xFF221A36.toInt(), surfaceAlt = 0xFF2C2246.toInt(),
                text = 0xFFF5F0FF.toInt(), muted = 0xFFA99BC4.toInt(),
                primary = 0xFF9B85FF.toInt(), accent = 0xFFFF8FC4.toInt(),
                border = 0x33FFFFFF, danger = 0xFFFF8A80.toInt(), isNight = true
            )
        } else {
            Palette(
                bgTop = 0xFFF7F2FF.toInt(), bgBottom = 0xFFEDE4FF.toInt(),
                surface = 0xFFFFFFFF.toInt(), surfaceAlt = 0xFFF4EEFF.toInt(),
                text = 0xFF241B3A.toInt(), muted = 0xFF7A6C96.toInt(),
                primary = 0xFF6B4EFF.toInt(), accent = 0xFFFF6FAE.toInt(),
                border = 0x1A241B3A, danger = 0xFFD64545.toInt(), isNight = false
            )
        }
    }

    fun dp(context: Context, value: Float): Int = (value * context.resources.displayMetrics.density).toInt()
    fun dp(context: Context, value: Int): Int = dp(context, value.toFloat())

    fun gradient(context: Context): GradientDrawable {
        val p = palette(context)
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.bgTop, p.bgBottom))
    }

    fun rounded(color: Int, radiusDp: Float, context: Context, strokeColor: Int = 0, strokeDp: Float = 0f) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, radiusDp).toFloat()
            setColor(color)
            if (strokeColor != 0) setStroke(dp(context, strokeDp).coerceAtLeast(1), strokeColor)
        }

    fun page(
        activity: Activity,
        title: String?,
        subtitle: String? = null,
        back: Boolean = false,
        action: Pair<String, () -> Unit>? = null,
        scroll: Boolean = true,
        content: (LinearLayout) -> Unit
    ): LinearLayout {
        val p = palette(activity)
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        activity.window.statusBarColor = Color.TRANSPARENT
        activity.window.navigationBarColor = Color.TRANSPARENT

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = gradient(activity)
            layoutParams = ViewGroup.LayoutParams(MATCH, MATCH)
        }
        applyInsets(activity.window, root)

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 18), dp(activity, 10), dp(activity, 18), dp(activity, 4))
        }
        if (back) {
            val backButton = TextView(activity).apply {
                text = "\u2039"
                textSize = 30f
                setTextColor(p.text)
                gravity = Gravity.CENTER
                setPadding(dp(activity, 10), 0, dp(activity, 14), dp(activity, 4))
                isClickable = true
                setOnClickListener { activity.finish() }
                contentDescription = "Back"
            }
            header.addView(backButton)
        }
        val titleBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        if (title != null) {
            titleBox.addView(TextView(activity).apply {
                text = title
                textSize = 26f
                typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                setTextColor(p.text)
                letterSpacing = -0.02f
            })
            if (subtitle != null) {
                titleBox.addView(TextView(activity).apply {
                    text = subtitle
                    textSize = 13.5f
                    setTextColor(p.muted)
                    setPadding(0, dp(activity, 3), 0, 0)
                })
            }
        }
        header.addView(titleBox, LinearLayout.LayoutParams(0, WRAP, 1f))
        if (action != null) {
            val actionButton = TextView(activity).apply {
                text = action.first
                textSize = 13.5f
                setTextColor(p.primary)
                typeface = Typeface.DEFAULT_BOLD
                isClickable = true
                setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 4), dp(activity, 10))
                setOnClickListener { action.second() }
            }
            header.addView(actionButton)
        }
        root.addView(header)

        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 18), dp(activity, 6), dp(activity, 18), dp(activity, 36))
        }
        val body: View = if (scroll) {
            ScrollView(activity).apply {
                isFillViewport = true
                clipToPadding = false
                overScrollMode = View.OVER_SCROLL_NEVER
                addView(column, ViewGroup.LayoutParams(MATCH, WRAP))
            }
        } else column
        root.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
        content(column)
        activity.setContentView(root)
        return column
    }

    private fun applyInsets(window: Window, root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.updatePadding(top = bars.top, bottom = bars.bottom, left = bars.left, right = bars.right)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    fun card(context: Context): MaterialCardView = MaterialCardView(context).apply {
        val p = palette(context)
        setCardBackgroundColor(android.content.res.ColorStateList.valueOf(p.surface))
        setStrokeColor(p.border)
        setStrokeWidth(dp(context, 1))
        setRadius(dp(context, 24).toFloat())
        setCardElevation(0f)
        isClickable = false
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(context, 14) }
    }

    fun cardContent(card: MaterialCardView): LinearLayout {
        val box = LinearLayout(card.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(card.context, 18), dp(card.context, 18), dp(card.context, 18), dp(card.context, 18))
        }
        card.addView(box, ViewGroup.LayoutParams(MATCH, WRAP))
        return box
    }

    fun title(context: Context, text: String, size: Float = 19f): TextView = TextView(context).apply {
        this.text = text
        textSize = size
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(palette(context).text)
    }

    fun body(context: Context, text: String, size: Float = 14f): TextView = TextView(context).apply {
        this.text = text
        textSize = size
        setTextColor(palette(context).muted)
        setLineSpacing(0f, 1.18f)
    }

    fun button(context: Context, text: String, primary: Boolean = true, onClick: () -> Unit): MaterialButton =
        MaterialButton(context).apply {
            val p = palette(context)
            this.text = text
            textSize = 15f
            isAllCaps = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            cornerRadius = dp(context, 18)
            insetTop = 0
            insetBottom = 0
            minHeight = dp(context, 52)
            if (primary) {
                backgroundTintList = android.content.res.ColorStateList.valueOf(p.primary)
                setTextColor(Color.WHITE)
            } else {
                backgroundTintList = android.content.res.ColorStateList.valueOf(
                    if (p.isNight) 0xFF302650.toInt() else 0xFFEFE8FF.toInt()
                )
                setTextColor(p.primary)
            }
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(context, 10) }
            setOnClickListener { onClick() }
        }

    fun chip(context: Context, text: String, selected: Boolean = false, onClick: (() -> Unit)? = null): TextView =
        TextView(context).apply {
            val p = palette(context)
            this.text = text
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(context, 13), dp(context, 7), dp(context, 13), dp(context, 7))
            background = rounded(if (selected) p.primary else p.surfaceAlt, 999f, context,
                if (selected) 0 else p.border, 1f)
            setTextColor(if (selected) Color.WHITE else p.text)
            if (onClick != null) {
                isClickable = true
                setOnClickListener { onClick() }
            }
            layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(context, 8) }
        }

    fun badge(context: Context, text: String, color: Int): TextView = TextView(context).apply {
        this.text = text
        textSize = 10.5f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.06f
        setTextColor(Color.WHITE)
        setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4))
        background = rounded(color, 999f, context)
    }

    fun spacer(context: Context, heightDp: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH, dp(context, heightDp))
    }

    fun divider(context: Context): View = View(context).apply {
        setBackgroundColor(palette(context).border)
        layoutParams = LinearLayout.LayoutParams(MATCH, 1).apply { topMargin = dp(context, 12); bottomMargin = dp(context, 12) }
    }

    fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun confirm(
        context: Context,
        title: String,
        message: String,
        confirmLabel: String = "OK",
        destructive: Boolean = false,
        onConfirm: () -> Unit
    ) {
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(confirmLabel) { _, _ -> onConfirm() }
            .create()
        dialog.setOnShowListener {
            val p = palette(context)
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                .setTextColor(if (destructive) p.danger else p.primary)
        }
        dialog.show()
    }

    fun prompt(
        context: Context,
        title: String,
        hint: String,
        initial: String = "",
        multiline: Boolean = false,
        onValue: (String) -> Unit
    ) {
        val input = EditText(context).apply {
            this.hint = hint
            setText(initial)
            setSingleLine(!multiline)
            if (multiline) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 3
            }
            setTextColor(palette(context).text)
            setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 12))
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ -> onValue(input.text.toString().trim()) }
            .show()
    }

    fun link(context: Context, text: String, onClick: () -> Unit): TextView =
        body(context, text).apply {
            setTextColor(palette(context).primary)
            typeface = Typeface.DEFAULT_BOLD
            isClickable = true
            setPadding(0, dp(context, 8), 0, dp(context, 8))
            setOnClickListener { onClick() }
        }

    fun applyTheme(context: Context, mode: Int) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    const val MATCH = -1
    const val WRAP = -2
}
