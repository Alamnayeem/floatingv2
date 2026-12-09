package com.floatingfriends.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/** Image decoding with hard limits, so a hostile character pack cannot exhaust memory. */
object ImageGuard {
    const val MAX_DIMENSION = 4096
    const val MAX_PIXELS = 12 * 1024 * 1024
    const val MAX_FILE_BYTES = 8L * 1024 * 1024

    fun readBounds(file: File): Pair<Int, Int>? {
        if (!file.isFile || file.length() > MAX_FILE_BYTES) return null
        if (!hasSupportedMagic(file)) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val w = opts.outWidth
        val h = opts.outHeight
        if (w < 8 || h < 8) return null
        if (w > MAX_DIMENSION || h > MAX_DIMENSION) return null
        if (w.toLong() * h.toLong() > MAX_PIXELS) return null
        return w to h
    }

    fun hasSupportedMagic(file: File): Boolean {
        val head = ByteArray(6)
        return runCatching {
            file.inputStream().use { input ->
                if (input.read(head) < 6) return false
                val png = head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() &&
                    head[2] == 'N'.code.toByte() && head[3] == 'G'.code.toByte()
                val gif = head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() && head[2] == 'F'.code.toByte()
                png || gif
            }
        }.getOrDefault(false)
    }

    fun decode(file: File, maxSize: Int = 1024): Bitmap? {
        val bounds = readBounds(file) ?: return null
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var sample = 1
        while (bounds.first / (sample * 2) >= maxSize && bounds.second / (sample * 2) >= maxSize) sample *= 2
        opts.inSampleSize = sample
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }
}
