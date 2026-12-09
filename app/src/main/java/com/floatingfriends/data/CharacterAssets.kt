package com.floatingfriends.data

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/** Opens files inside a character folder, whether it is bundled in assets or installed. */
class CharacterAssets(private val context: Context) {

    fun open(character: Character, relative: String): InputStream {
        return if (character.isBuiltin) {
            context.assets.open("${character.rootPath}/$relative")
        } else {
            FileInputStream(File(character.rootPath, relative))
        }
    }

    fun file(character: Character, relative: String): File? {
        if (!character.isBuiltin) return File(character.rootPath, relative)
        // Built-in art is decoded by copying to cache only when needed (GIFs).
        return null
    }

    fun decodePreview(character: Character, maxSize: Int = 512): Bitmap? {
        val path = character.previewPath ?: run {
            val spec = character.animation
            spec.sheet ?: spec.frames.firstOrNull() ?: spec.gif
        } ?: return null
        return if (character.isBuiltin) {
            val opts = android.graphics.BitmapFactory.Options()
            context.assets.open("${character.rootPath}/$path").use { input ->
                runCatching { android.graphics.BitmapFactory.decodeStream(input, null, opts) }.getOrNull()
            }
        } else {
            ImageGuard.decode(File(character.rootPath, path), maxSize)
        }
    }

    /** Copies a bundled file into cache so APIs that need a real file (GIF, ZIP) can use it. */
    fun copyToCache(character: Character, relative: String, cacheDir: File): File? {
        val target = File(cacheDir, "${character.id}-${relative.replace('/', '_')}")
        return runCatching {
            if (!target.exists()) {
                cacheDir.mkdirs()
                open(character, relative).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
            target.takeIf { it.isFile && it.length() > 0 }
        }.getOrNull()
    }
}
