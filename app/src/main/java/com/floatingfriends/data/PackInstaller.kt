package com.floatingfriends.data

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

/**
 * Validates and installs a character pack ZIP in two steps:
 * inspect() extracts to a staging folder so the user can preview it,
 * commit() moves the validated folder into permanent storage.
 *
 * Hard limits: 256 entries, 60 MB unpacked, 10 MB per file, 25 MB download.
 * Rejects path traversal, absolute paths, symlinks, duplicate names, unsupported
 * file types, oversized images and packs with invalid metadata.
 */
class PackInstaller(
    private val context: Context,
    private val repository: CharacterRepository
) {

    class InstallException(message: String) : Exception(message)

    data class Progress(val fraction: Float, val label: String)

    /** A validated pack that has not been installed yet. */
    inner class Inspection internal constructor(
        val character: Character,
        internal val staging: File
    ) {
        fun commit(): Character = commitStaged(character, staging)
        fun discard() {
            staging.deleteRecursively()
        }
    }

    fun inspect(uri: Uri, onProgress: (Progress) -> Unit = {}): Inspection {
        val temp = File(context.cacheDir, "import-${UUID.randomUUID()}.zip")
        try {
            onProgress(Progress(0.05f, "Reading file"))
            val size = copyUri(uri, temp)
            if (size <= 0L) throw InstallException("That file is empty.")
            if (size > MAX_DOWNLOAD_BYTES) throw InstallException("Character pack is larger than 25 MB.")
            return inspect(temp, onProgress)
        } finally {
            temp.delete()
        }
    }

    fun inspect(zipFile: File, onProgress: (Progress) -> Unit = {}): Inspection {
        if (!zipFile.isFile) throw InstallException("Character pack not found.")
        val workRoot = File(context.cacheDir, "inspect-${UUID.randomUUID()}")
        try {
            workRoot.mkdirs()
            onProgress(Progress(0.12f, "Checking pack"))
            val jsonText = extractSafely(zipFile, workRoot, onProgress)
            onProgress(Progress(0.72f, "Validating character"))
            val draft = CharacterParser.parsePack(jsonText, workRoot)
            validateAssets(draft, workRoot)
            if (repository.isBuiltinId(draft.id)) {
                throw InstallException("The id \"${draft.id}\" belongs to a built-in friend.")
            }
            onProgress(Progress(0.9f, "Ready to preview"))
            return Inspection(draft, workRoot)
        } catch (e: InstallException) {
            workRoot.deleteRecursively()
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Pack inspection failed", t)
            workRoot.deleteRecursively()
            throw InstallException(t.message ?: "Could not read that pack.")
        }
    }

    fun install(uri: Uri, onProgress: (Progress) -> Unit = {}): Character {
        val inspection = inspect(uri, onProgress)
        return runCatching { inspection.commit() }
            .onFailure { inspection.discard() }
            .getOrThrow()
    }

    fun install(file: File, onProgress: (Progress) -> Unit = {}): Character {
        val inspection = inspect(file, onProgress)
        return runCatching { inspection.commit() }
            .onFailure { inspection.discard() }
            .getOrThrow()
    }

    private fun commitStaged(character: Character, staging: File): Character {
        val destination = File(context.filesDir, "characters/${character.id}")
        destination.parentFile?.mkdirs()
        val backup = File(context.filesDir, "characters/.old-${character.id}")
        backup.deleteRecursively()
        if (destination.exists() && !destination.renameTo(backup)) {
            throw InstallException("Could not replace the existing version.")
        }
        val moved = staging.renameTo(destination)
        if (!moved) {
            staging.copyRecursively(destination, overwrite = true)
            staging.deleteRecursively()
        }
        backup.deleteRecursively()
        repository.reload()
        val installed = repository.byId(character.id)
            ?: throw InstallException("Pack installed but could not be loaded.")
        return installed
    }

    private fun copyUri(uri: Uri, target: File): Long {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw InstallException("Could not open that file.")
        return input.use { source ->
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_DOWNLOAD_BYTES) throw InstallException("Character pack is larger than 25 MB.")
                    out.write(buffer, 0, read)
                }
                total
            }
        }
    }

    private fun extractSafely(zipFile: File, target: File, onProgress: (Progress) -> Unit): String {
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries().toList().filterNot {
                it.isDirectory || it.name.startsWith("__MACOSX/") || it.name.endsWith(".DS_Store")
            }
            if (entries.isEmpty()) throw InstallException("That ZIP is empty.")
            if (entries.size > MAX_ENTRIES) throw InstallException("Too many files in pack (max $MAX_ENTRIES).")

            val manifestEntry = entries.firstOrNull { it.name == "character.json" }
                ?: entries.firstOrNull { it.name.count { ch -> ch == '/' } == 1 && it.name.endsWith("/character.json") }
                ?: throw InstallException("Pack is missing character.json.")
            val prefix = manifestEntry.name.removeSuffix("character.json")

            var total = 0L
            val seen = HashSet<String>()
            for ((index, entry) in entries.withIndex()) {
                if (!entry.name.startsWith(prefix)) continue
                val relative = entry.name.removePrefix(prefix)
                val safe = safeEntry(relative)
                    ?: throw InstallException("Unsafe file path in pack: ${entry.name}")
                if (!seen.add(safe)) throw InstallException("Duplicate file in pack: $safe")
                if (!ALLOWED_EXTENSIONS.contains(safe.substringAfterLast('.', "").lowercase())) {
                    throw InstallException("Unsupported file type: $safe")
                }
                if (entry.size > MAX_ENTRY_BYTES) throw InstallException("$safe is too large.")
                if (total + entry.size > MAX_TOTAL_BYTES) throw InstallException("Pack is too large when unpacked.")

                val out = File(target, safe)
                out.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    out.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var written = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            written += read
                            total += read
                            if (written > MAX_ENTRY_BYTES || total > MAX_TOTAL_BYTES) {
                                throw InstallException("Pack expands beyond the allowed size.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                onProgress(Progress(0.15f + 0.55f * (index.toFloat() / entries.size), "Unpacking"))
            }
            val manifest = File(target, "character.json")
            if (!manifest.isFile) throw InstallException("Pack is missing character.json.")
            return manifest.readText()
        }
    }

    private fun validateAssets(character: Character, root: File) {
        val spec = character.animation
        when (spec.type) {
            AnimationType.SPRITE_SHEET -> {
                val sheet = File(root, spec.sheet ?: throw InstallException("Missing sprite sheet"))
                val bounds = ImageGuard.readBounds(sheet)
                    ?: throw InstallException("Sprite sheet is not a valid PNG.")
                if (bounds.first < spec.columns * spec.frameWidth || bounds.second < spec.rows * spec.frameHeight) {
                    throw InstallException("Sprite sheet is smaller than its frame grid.")
                }
            }
            AnimationType.FRAMES -> spec.frames.forEach { relative ->
                if (ImageGuard.readBounds(File(root, relative)) == null) {
                    throw InstallException("$relative is not a valid image.")
                }
            }
            AnimationType.GIF -> {
                val gif = File(root, spec.gif ?: throw InstallException("Missing GIF"))
                if (ImageGuard.readBounds(gif) == null) throw InstallException("GIF is not a valid image.")
            }
        }
        character.previewPath?.let { preview ->
            if (ImageGuard.readBounds(File(root, preview)) == null) {
                throw InstallException("Preview image is not valid.")
            }
        }
    }

    private fun safeEntry(relative: String): String? {
        if (relative.isBlank() || relative.length > 180) return null
        if (relative.contains('\u0000') || relative.contains('\\')) return null
        if (relative.startsWith("/") || relative.contains(":")) return null
        val parts = relative.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
        if (parts.size > 4) return null
        return parts.joinToString("/")
    }

    private companion object {
        const val TAG = "PackInstaller"
        const val MAX_ENTRIES = 256
        const val MAX_DOWNLOAD_BYTES = 25L * 1024 * 1024
        const val MAX_TOTAL_BYTES = 60L * 1024 * 1024
        const val MAX_ENTRY_BYTES = 10L * 1024 * 1024
        val ALLOWED_EXTENSIONS = setOf("json", "png", "gif", "txt", "md", "properties")
    }
}
