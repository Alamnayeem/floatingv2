package com.floatingfriends.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Tiny, bounded remote preview loader (no third-party image library). */
object RemoteImages {

    private val worker = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private const val MAX_BYTES = 3 * 1024 * 1024

    fun load(context: Context, url: String, target: ImageView) {
        if (url.isBlank()) return
        if (!url.startsWith("https://") && !url.startsWith("http://localhost") && !url.startsWith("http://127.0.0.1")) return
        target.tag = url
        worker.execute {
            val bitmap = runCatching { fetch(context, url) }.getOrNull()
            main.post {
                if (target.tag == url && bitmap != null) {
                    target.setImageBitmap(bitmap)
                    target.scaleType = ImageView.ScaleType.FIT_CENTER
                }
            }
        }
    }

    private fun fetch(context: Context, url: String): Bitmap? {
        val cache = File(context.cacheDir, "previews").apply { mkdirs() }
        val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = File(cache, "$key.img")
        if (!file.isFile || file.length() == 0L) {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "FloatingFriends/2.0")
            val bytes = connection.inputStream.use { input ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BYTES) return null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
            file.writeBytes(bytes)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        if (bounds.outWidth > 2048 || bounds.outHeight > 2048) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) > 512) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }
}
