package com.floatingfriends.net

import com.floatingfriends.settings.AppSettings
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Minimal HTTP client for the optional backend. No third-party networking library,
 * no secrets in the APK: premium state only ever comes from the server.
 */
class BackendApi(private val settings: AppSettings) {

    class ApiException(message: String, val statusCode: Int = 0) : IOException(message)

    data class CatalogEntry(
        val id: String,
        val name: String,
        val description: String,
        val premium: Boolean,
        val priceLabel: String,
        val version: Int,
        val packUrl: String,
        val sha256: String,
        val previewUrl: String,
        val sizeBytes: Long
    )

    fun baseUrl(): String = settings.backendUrl.trimEnd('/')

    fun catalogUrl(): String {
        val base = settings.catalogUrl
        if (base.isNotBlank()) return base
        return if (baseUrl().isBlank()) "" else "${baseUrl()}/api/catalog"
    }

    fun isConfigured(): Boolean = catalogUrl().isNotBlank()

    fun fetchConfig(): JSONObject? {
        if (baseUrl().isBlank()) return null
        return runCatching { getJson("${baseUrl()}/api/config") }.getOrNull()
    }

    fun register(): JSONObject? {
        if (baseUrl().isBlank()) return null
        return runCatching {
            postJson("${baseUrl()}/api/identify", JSONObject().put("userId", settings.userId))
        }.getOrNull()
    }

    fun fetchCatalog(): List<CatalogEntry> {
        val url = catalogUrl()
        if (url.isBlank()) throw ApiException("Offline mode: no catalog configured.")
        val json = getJson(url)
        val array = json.optJSONArray("characters") ?: json.optJSONArray("items") ?: JSONArray()
        val entries = ArrayList<CatalogEntry>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("id")
            val pack = item.optString("packUrl")
            if (id.isBlank() || pack.isBlank()) continue
            entries.add(
                CatalogEntry(
                    id = id,
                    name = item.optString("name", id),
                    description = item.optString("description"),
                    premium = item.optBoolean("premium", false),
                    priceLabel = item.optString("priceLabel", if (item.optBoolean("premium")) "Premium" else "Free"),
                    version = item.optInt("version", 1),
                    packUrl = absolute(pack),
                    sha256 = item.optString("sha256"),
                    previewUrl = absolute(item.optString("previewUrl")),
                    sizeBytes = item.optLong("sizeBytes", 0)
                )
            )
        }
        return entries
    }

    fun downloadPack(entry: CatalogEntry, target: File, onProgress: (Int) -> Unit = {}): File {
        download(entry.packUrl, target, entry.sha256, onProgress)
        return target
    }

    fun download(url: String, target: File, sha256: String = "", onProgress: (Int) -> Unit = {}): File {
        if (target.exists() && target.length() > 0 && sha256.isNotBlank() && sha256.equals(shaOf(target), true)) {
            onProgress(100)
            return target
        }
        var lastError: Throwable? = null
        repeat(3) { attempt ->
            try {
                target.parentFile?.mkdirs()
                val temp = File(target.parentFile, target.name + ".part")
                temp.delete()
                val connection = open(url)
                connection.connectTimeout = 20000
                connection.readTimeout = 20000
                connection.instanceFollowRedirects = true
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read = 0L
                        var lastPercent = -1
                        while (true) {
                            val n = input.read(buffer)
                            if (n <= 0) break
                            read += n
                            if (read > MAX_DOWNLOAD) throw ApiException("Download is too large.")
                            output.write(buffer, 0, n)
                            if (total > 0) {
                                val percent = ((read * 100) / total).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
                if (sha256.isNotBlank() && !sha256.equals(shaOf(temp), true)) {
                    temp.delete()
                    throw ApiException("Download was corrupted. Please try again.")
                }
                target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                onProgress(100)
                return target
            } catch (t: Throwable) {
                lastError = t
                Thread.sleep(600L * (attempt + 1))
            }
        }
        throw ApiException(lastError?.message ?: "Download failed.")
    }

    fun createOrder(itemId: String, itemType: String, amount: Int, transactionRef: String): JSONObject {
        requireConfigured()
        return postJson(
            "${baseUrl()}/api/orders",
            JSONObject()
                .put("userId", settings.userId)
                .put("itemId", itemId)
                .put("itemType", itemType)
                .put("amount", amount)
                .put("transactionRef", transactionRef)
        )
    }

    fun fetchOrders(): JSONArray {
        if (baseUrl().isBlank()) return JSONArray()
        return getJson("${baseUrl()}/api/orders?userId=${settings.userId}").optJSONArray("orders") ?: JSONArray()
    }

    fun fetchEntitlements(): Set<String> {
        if (baseUrl().isBlank()) return emptySet()
        val json = getJson("${baseUrl()}/api/entitlements?userId=${settings.userId}")
        val array = json.optJSONArray("entitlements") ?: return emptySet()
        val result = HashSet<String>()
        for (i in 0 until array.length()) {
            val value = array.optString(i)
            if (value.isNotBlank()) result.add(value)
        }
        return result
    }

    fun getJson(url: String): JSONObject {
        val connection = open(url)
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        return connection.inputStream.bufferedReader().use { reader ->
            val text = reader.readText()
            if (text.isBlank()) throw ApiException("Empty response from server.")
            JSONObject(text)
        }
    }

    fun postJson(url: String, body: JSONObject): JSONObject {
        val connection = open(url)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        return connection.inputStream.bufferedReader().use { reader ->
            val text = reader.readText()
            if (text.isBlank()) throw ApiException("Empty response from server.")
            JSONObject(text)
        }
    }

    private fun open(url: String): HttpURLConnection {
        val column = url.indexOf("://")
        if (column <= 0) throw ApiException("Invalid URL")
        val scheme = url.substring(0, column).lowercase()
        val host = url.substring(column + 3).substringBefore('/')
        val local = host.startsWith("localhost") || host.startsWith("127.0.0.1") || host.startsWith("10.0.2.2")
        if (scheme != "https" && !(scheme == "http" && local)) {
            throw ApiException("Only HTTPS connections are allowed.")
        }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "FloatingFriends/2.0")
        connection.setRequestProperty("X-User-Id", settings.userId)
        return connection
    }

    private fun requireConfigured() {
        if (baseUrl().isBlank()) throw ApiException("No backend configured. Add one in Settings.")
    }

    private fun absolute(url: String): String {
        if (url.isBlank()) return url
        if (url.startsWith("http://") || url.startsWith("https://")) return url
        return baseUrl().trimEnd('/') + "/" + url.trimStart('/')
    }

    private fun shaOf(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_DOWNLOAD = 30L * 1024 * 1024
    }
}
