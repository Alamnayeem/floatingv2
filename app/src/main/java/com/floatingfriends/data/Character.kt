package com.floatingfriends.data

import java.io.File

enum class AnimationType { SPRITE_SHEET, FRAMES, GIF }

enum class MovementStyle { FLOAT, FLUTTER, ZIGZAG, CRAWL, HOVER }

enum class CharacterSource { BUILTIN, INSTALLED }

/**
 * Everything the renderer needs to play one animation, independent of where the
 * files came from (bundled assets or a user-installed character pack).
 */
data class AnimationSpec(
    val type: AnimationType,
    val sheet: String? = null,
    val frames: List<String> = emptyList(),
    val gif: String? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val columns: Int = 0,
    val rows: Int = 1,
    val frameCount: Int = 0,
    val fps: Int = 12,
    val loop: Boolean = true
)

data class Character(
    val id: String,
    val name: String,
    val description: String,
    val version: Int = 1,
    val source: CharacterSource = CharacterSource.BUILTIN,
    /** Asset folder ("characters/bird") for built-ins, absolute path for installed packs. */
    val rootPath: String,
    val animation: AnimationSpec,
    val previewPath: String? = null,
    val speed: Float = 1f,
    val sizeDp: Int = 140,
    val movement: MovementStyle = MovementStyle.FLOAT,
    val premium: Boolean = false,
    val priceLabel: String = "Free",
    val tintable: Boolean = true,
    val author: String = "Floating Friends",
    val installedAt: Long = 0L
) {
    val isBuiltin: Boolean get() = source == CharacterSource.BUILTIN

    /** Absolute file for installed characters, or null for built-ins. */
    fun file(relative: String): File? =
        if (isBuiltin) null else File(rootPath, relative).takeIf { it.isFile }

    fun stableKey(): String = "$source:$id"
}
