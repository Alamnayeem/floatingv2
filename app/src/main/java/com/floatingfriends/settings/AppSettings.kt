package com.floatingfriends.settings

import android.content.Context
import android.content.SharedPreferences
import com.floatingfriends.BuildConfig
import java.util.UUID

enum class VisualEffect { NONE, GLOW, SPARKLE, HEARTS }

/** All persistent user state. Everything is local-first; the network only adds catalog data. */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("floating_friends", Context.MODE_PRIVATE)

    val userId: String
        get() {
            val existing = prefs.getString(KEY_USER_ID, null)
            if (existing != null) return existing
            val generated = "FF-" + UUID.randomUUID().toString().replace("-", "").take(16).uppercase()
            prefs.edit().putString(KEY_USER_ID, generated).apply()
            return generated
        }

    var activeCharacterId: String?
        get() = prefs.getString(KEY_ACTIVE, null)
        set(value) = prefs.edit().putString(KEY_ACTIVE, value).apply()

    var sizeScale: Float
        get() = prefs.getFloat(KEY_SIZE, 1f).coerceIn(0.5f, 1.8f)
        set(value) = prefs.edit().putFloat(KEY_SIZE, value.coerceIn(0.5f, 1.8f)).apply()

    var speedScale: Float
        get() = prefs.getFloat(KEY_SPEED, 1f).coerceIn(0.4f, 2f)
        set(value) = prefs.edit().putFloat(KEY_SPEED, value.coerceIn(0.4f, 2f)).apply()

    var fpsScale: Float
        get() = prefs.getFloat(KEY_FPS, 1f).coerceIn(0.5f, 2f)
        set(value) = prefs.edit().putFloat(KEY_FPS, value.coerceIn(0.5f, 2f)).apply()

    var tintColor: Int
        get() = prefs.getInt(KEY_TINT, 0)
        set(value) = prefs.edit().putInt(KEY_TINT, value).apply()

    var effect: VisualEffect
        get() = runCatching { VisualEffect.valueOf(prefs.getString(KEY_EFFECT, "NONE")!!) }
            .getOrDefault(VisualEffect.NONE)
        set(value) = prefs.edit().putString(KEY_EFFECT, value.name).apply()

    var overlayRequested: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_ON, false)
        set(value) = prefs.edit().putBoolean(KEY_OVERLAY_ON, value).apply()

    var lastX: Int
        get() = prefs.getInt(KEY_X, -1)
        set(value) = prefs.edit().putInt(KEY_X, value).apply()

    var lastY: Int
        get() = prefs.getInt(KEY_Y, -1)
        set(value) = prefs.edit().putInt(KEY_Y, value).apply()

    var themeMode: Int
        get() = prefs.getInt(KEY_THEME, 0)
        set(value) = prefs.edit().putInt(KEY_THEME, value).apply()

    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_BACKEND_URL
        set(value) = prefs.edit().putString(KEY_BACKEND, value.trim()).apply()

    var catalogUrl: String
        get() = prefs.getString(KEY_CATALOG, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_CATALOG_URL
        set(value) = prefs.edit().putString(KEY_CATALOG, value.trim()).apply()

    /** Locally cached result of server-side entitlement checks. Never set by the UI. */
    fun entitledIds(): Set<String> = prefs.getStringSet(KEY_ENTITLED, emptySet())?.toSet() ?: emptySet()

    fun replaceEntitlements(ids: Set<String>) =
        prefs.edit().putStringSet(KEY_ENTITLED, ids.toMutableSet()).apply()

    fun isEntitled(characterId: String): Boolean = entitledIds().contains(characterId)

    fun disabledIds(): Set<String> = prefs.getStringSet(KEY_DISABLED, emptySet())?.toSet() ?: emptySet()

    fun setEnabled(characterId: String, enabled: Boolean) {
        val ids = disabledIds().toMutableSet()
        if (enabled) ids.remove(characterId) else ids.add(characterId)
        prefs.edit().putStringSet(KEY_DISABLED, ids).apply()
    }

    var cachedAnnouncement: String
        get() = prefs.getString(KEY_ANNOUNCEMENT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_ANNOUNCEMENT, value).apply()

    var supportNumber: String
        get() = prefs.getString(KEY_SUPPORT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SUPPORT, value).apply()

    var paymentInstructions: String
        get() = prefs.getString(KEY_PAYMENT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PAYMENT, value).apply()

    fun changed() = prefs.edit().putLong(KEY_UPDATED, System.currentTimeMillis()).apply()

    private companion object {
        const val KEY_USER_ID = "user_id"
        const val KEY_ACTIVE = "active_character"
        const val KEY_SIZE = "size_scale"
        const val KEY_SPEED = "speed_scale"
        const val KEY_FPS = "fps_scale"
        const val KEY_TINT = "tint_color"
        const val KEY_EFFECT = "effect"
        const val KEY_OVERLAY_ON = "overlay_on"
        const val KEY_X = "overlay_x"
        const val KEY_Y = "overlay_y"
        const val KEY_THEME = "theme_mode"
        const val KEY_BACKEND = "backend_url"
        const val KEY_CATALOG = "catalog_url"
        const val KEY_ENTITLED = "entitled_ids"
        const val KEY_DISABLED = "disabled_ids"
        const val KEY_ANNOUNCEMENT = "announcement"
        const val KEY_SUPPORT = "support_number"
        const val KEY_PAYMENT = "payment_instructions"
        const val KEY_UPDATED = "updated_at"
    }
}
