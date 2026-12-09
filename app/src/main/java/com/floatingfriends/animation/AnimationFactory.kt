package com.floatingfriends.animation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Movie
import android.util.Log
import com.floatingfriends.data.AnimationType
import com.floatingfriends.data.Character
import com.floatingfriends.data.ImageGuard
import java.io.File

/** Builds a player for built-in or installed characters, enforcing a memory budget. */
class AnimationFactory(private val context: Context) {

    private val frameBudgetPixels = 8_000_000L

    fun create(character: Character): AnimationPlayer? = runCatching {
        val spec = character.animation
        when (spec.type) {
            AnimationType.SPRITE_SHEET -> createSheet(character)
            AnimationType.FRAMES -> createFrames(character)
            AnimationType.GIF -> createGif(character)
        }
    }.onFailure { Log.w(TAG, "Could not build animation for ${character.id}", it) }.getOrNull()

    private fun createSheet(character: Character): AnimationPlayer? {
        val spec = character.animation
        val rel = spec.sheet ?: return null
        val bitmap: Bitmap = if (character.isBuiltin) {
            val bytes = context.assets.open("${character.rootPath}/$rel").use { it.readBytes() }
            val opts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sampleFor(bytes.size.toLong(), spec)
            }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        } else {
            ImageGuard.decode(File(character.rootPath, rel), 2048) ?: return null
        }
        return SheetPlayer(
            sheet = bitmap,
            frameWidth = spec.frameWidth,
            frameHeight = spec.frameHeight,
            columns = spec.columns,
            rows = spec.rows,
            frameCount = spec.frameCount,
            fps = spec.fps
        )
    }

    private fun sampleFor(size: Long, spec: com.floatingfriends.data.AnimationSpec): Int {
        val sheetPixels = (spec.columns * spec.frameWidth).toLong() * (spec.rows * spec.frameHeight)
        if (sheetPixels <= frameBudgetPixels) return 1
        return 2
    }

    private fun createFrames(character: Character): AnimationPlayer? {
        val spec = character.animation
        if (spec.frames.isEmpty()) return null
        val perFrameBudget = (frameBudgetPixels / spec.frames.size).coerceIn(64L * 64L, 512L * 512L)
        val maxSide = kotlin.math.sqrt(perFrameBudget.toDouble()).toInt().coerceIn(64, 512)
        val assets = com.floatingfriends.data.CharacterAssets(context)
        val frames = ArrayList<Bitmap>(spec.frames.size)
        for (rel in spec.frames) {
            val bitmap = if (character.isBuiltin) {
                android.graphics.BitmapFactory.decodeStream(assets.open(character, rel))
            } else {
                ImageGuard.decode(File(character.rootPath, rel), maxSide)
            } ?: continue
            frames.add(bitmap)
        }
        if (frames.isEmpty()) return null
        return FramePlayer(frames, spec.fps, spec.loop)
    }

    private fun createGif(character: Character): AnimationPlayer? {
        val rel = character.animation.gif ?: return null
        val movie = if (character.isBuiltin) {
            val temp = File(context.cacheDir, "gif-${character.id}.gif")
            if (!temp.exists()) {
                context.assets.open("${character.rootPath}/$rel").use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
            }
            Movie.decodeFile(temp.absolutePath)
        } else {
            Movie.decodeFile(File(character.rootPath, rel).absolutePath)
        } ?: return null
        return GifPlayer(movie)
    }

    private companion object {
        const val TAG = "AnimationFactory"
    }
}
