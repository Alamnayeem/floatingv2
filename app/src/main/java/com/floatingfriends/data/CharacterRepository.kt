package com.floatingfriends.data

import android.content.Context
import android.util.Log
import com.floatingfriends.settings.AppSettings
import java.io.File
import java.util.Properties

/**
 * Single source of truth for available characters: bundled assets plus installed packs.
 * Adding a character never requires touching this class.
 */
class CharacterRepository(private val context: Context, private val settings: AppSettings) {

    private val installedRoot: File get() = File(context.filesDir, "characters").apply { mkdirs() }
    private val assets = CharacterAssets(context)

    @Volatile
    private var cache: List<Character>? = null

    fun all(): List<Character> {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: loadAll().also { cache = it }
        }
    }

    fun reload() {
        synchronized(this) { cache = loadAll() }
    }

    private fun loadAll(): List<Character> {
        val builtins = loadBuiltins()
        val installed = loadInstalled()
        return (builtins + installed).sortedWith(compareBy({ it.premium }, { it.name.lowercase() }))
    }

    private fun loadBuiltins(): List<Character> = runCatching {
        val ids = context.assets.list("characters")?.toList().orEmpty()
        ids.mapNotNull { id ->
            runCatching {
                val props = Properties()
                context.assets.open("characters/$id/meta.properties").use { props.load(it) }
                CharacterParser.parseBuiltin(id, props, "characters/$id")
            }.onFailure { Log.w(TAG, "Skipping bundled character $id", it) }.getOrNull()
        }
    }.getOrDefault(emptyList())

    private fun loadInstalled(): List<Character> = runCatching {
        installedRoot.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            runCatching {
                val json = File(dir, "character.json").readText()
                CharacterParser.parsePack(json, dir)
            }.onFailure { Log.w(TAG, "Skipping installed character ${dir.name}", it) }.getOrNull()
        }.orEmpty()
    }.getOrDefault(emptyList())

    fun byId(id: String): Character? = all().firstOrNull { it.id == id }

    fun exists(id: String): Boolean = byId(id) != null

    fun active(): Character? {
        val id = settings.activeCharacterId
        val candidates = all()
        return candidates.firstOrNull { it.id == id && isAvailable(it) }
            ?: candidates.firstOrNull { isAvailable(it) && !it.premium }
            ?: candidates.firstOrNull { isAvailable(it) }
    }

    fun isAvailable(character: Character): Boolean =
        settings.disabledIds().none { it == character.stableKey() || it == character.id }

    fun isUnlocked(character: Character): Boolean = !character.premium || settings.isEntitled(character.id)

    fun isUsable(character: Character): Boolean = isAvailable(character) && isUnlocked(character)

    fun setActive(character: Character) {
        settings.activeCharacterId = character.id
    }

    fun setEnabled(character: Character, enabled: Boolean) {
        settings.setEnabled(character.id, enabled)
        settings.setEnabled(character.stableKey(), enabled)
        cache = cache?.map { if (it.id == character.id) it else it }
    }

    fun delete(character: Character): Boolean {
        if (character.isBuiltin) return false
        val dir = File(character.rootPath)
        if (!dir.canonicalPath.startsWith(installedRoot.canonicalPath)) return false
        val deleted = runCatching { dir.deleteRecursively() }.getOrDefault(false)
        if (settings.activeCharacterId == character.id) settings.activeCharacterId = null
        reload()
        return deleted
    }

    fun installedBytes(): Long =
        all().sumOf { character -> if (character.isBuiltin) 0L else dirSize(File(character.rootPath)) }

    private fun dirSize(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun isBuiltinId(id: String): Boolean = all().any { it.isBuiltin && it.id == id }

    fun assets(): CharacterAssets = assets

    private companion object {
        const val TAG = "CharacterRepository"
    }
}
