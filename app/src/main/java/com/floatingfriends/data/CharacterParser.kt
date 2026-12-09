package com.floatingfriends.data

import org.json.JSONObject
import java.io.File
import java.util.Properties

/** Parses built-in meta.properties files and character pack character.json files. */
object CharacterParser {

    const val FORMAT_VERSION = 1
    private val ID_PATTERN = Regex("^[a-z0-9][a-z0-9_-]{1,40}$")

    class InvalidPackException(message: String) : IllegalArgumentException(message)

    fun isValidId(id: String): Boolean = ID_PATTERN.matches(id)

    fun parseBuiltin(id: String, props: Properties, rootPath: String): Character? {
        if (!isValidId(id)) return null
        val name = props.getProperty("name")?.trim().orEmpty().ifEmpty { id.replaceFirstChar { it.uppercase() } }
        val frames = props.getProperty("frames")?.toIntOrNull() ?: 1
        val fps = props.getProperty("fps")?.toIntOrNull()?.coerceIn(1, 60) ?: 12
        return Character(
            id = id,
            name = name,
            description = props.getProperty("description").orEmpty(),
            version = props.getProperty("version")?.toIntOrNull() ?: 1,
            source = CharacterSource.BUILTIN,
            rootPath = rootPath,
            animation = AnimationSpec(
                type = AnimationType.SPRITE_SHEET,
                sheet = props.getProperty("sheet") ?: "sheet.png",
                frameWidth = props.getProperty("frameWidth")?.toIntOrNull() ?: 256,
                frameHeight = props.getProperty("frameHeight")?.toIntOrNull() ?: 256,
                columns = frames,
                rows = 1,
                frameCount = frames,
                fps = fps
            ),
            previewPath = props.getProperty("preview") ?: "preview.png",
            speed = props.getProperty("speed")?.toFloatOrNull()?.coerceIn(0.2f, 3f) ?: 1f,
            sizeDp = props.getProperty("size")?.toIntOrNull()?.coerceIn(56, 260) ?: 140,
            movement = parseMovement(props.getProperty("movement")),
            premium = props.getProperty("premium")?.toBooleanStrictOrNull() ?: false,
            tintable = props.getProperty("tintable")?.toBooleanStrictOrNull() ?: true,
            author = props.getProperty("author") ?: "Floating Friends"
        )
    }

    fun parsePack(jsonText: String, root: File): Character {
        val json = try {
            JSONObject(jsonText)
        } catch (t: Throwable) {
            throw InvalidPackException("character.json is not valid JSON")
        }
        val format = json.optInt("format", 0)
        if (format != FORMAT_VERSION) {
            throw InvalidPackException("Unsupported pack format $format (expected $FORMAT_VERSION)")
        }
        val id = json.optString("id").trim()
        if (!isValidId(id)) throw InvalidPackException("Invalid character id")
        val name = cleanText(json.optString("name"), 40)
            .ifEmpty { throw InvalidPackException("Missing character name") }
        val description = cleanText(json.optString("description"), 240)

        val animationJson = json.optJSONObject("animation")
            ?: throw InvalidPackException("Missing animation block")
        val type = when (animationJson.optString("type").lowercase()) {
            "sprite_sheet", "spritesheet", "sheet" -> AnimationType.SPRITE_SHEET
            "frames", "sequence", "png_frames" -> AnimationType.FRAMES
            "gif" -> AnimationType.GIF
            else -> throw InvalidPackException("Unknown animation type")
        }

        val spec = when (type) {
            AnimationType.SPRITE_SHEET -> {
                val sheet = safeRelativePath(animationJson.optString("sheet"))
                val cols = animationJson.optInt("columns", 0)
                val rows = animationJson.optInt("rows", 1)
                val frames = animationJson.optInt("frames", cols * rows)
                val fw = animationJson.optInt("frameWidth", 0)
                val fh = animationJson.optInt("frameHeight", 0)
                if (cols < 1 || rows < 1 || frames < 1 || frames > 120) {
                    throw InvalidPackException("Sprite sheet needs 1-120 frames")
                }
                if (fw < 8 || fh < 8 || fw > 1024 || fh > 1024) {
                    throw InvalidPackException("Frame size must be 8-1024 px")
                }
                if (cols * rows < frames) throw InvalidPackException("Grid is smaller than frame count")
                if (!File(root, sheet).isFile) throw InvalidPackException("Missing $sheet")
                AnimationSpec(type, sheet = sheet, frameWidth = fw, frameHeight = fh,
                    columns = cols, rows = rows, frameCount = frames, fps = cleanFps(animationJson))
            }
            AnimationType.FRAMES -> {
                val arr = animationJson.optJSONArray("frameFiles")
                    ?: throw InvalidPackException("Missing frameFiles list")
                if (arr.length() < 1 || arr.length() > 120) {
                    throw InvalidPackException("A pack needs 1-120 frames")
                }
                val files = (0 until arr.length()).map { i ->
                    safeRelativePath(arr.optString(i)).also {
                        if (!File(root, it).isFile) throw InvalidPackException("Missing $it")
                    }
                }
                val bounds = ImageGuard.readBounds(File(root, files.first()))
                    ?: throw InvalidPackException("Frame 1 is not a readable image")
                AnimationSpec(type, frames = files, frameWidth = bounds.first,
                    frameHeight = bounds.second, frameCount = files.size, fps = cleanFps(animationJson))
            }
            AnimationType.GIF -> {
                val gif = safeRelativePath(animationJson.optString("gif"))
                if (!File(root, gif).isFile) throw InvalidPackException("Missing $gif")
                if (ImageGuard.readBounds(File(root, gif)) == null) {
                    throw InvalidPackException("$gif is not a readable image")
                }
                AnimationSpec(type, gif = gif, fps = cleanFps(animationJson))
            }
        }

        val preview = json.optString("preview").takeIf { it.isNotBlank() }?.let {
            safeRelativePath(it).also { p -> if (!File(root, p).isFile) throw InvalidPackException("Missing $p") }
        }

        val movement = json.optJSONObject("movement")
        val customization = json.optJSONObject("customization")

        return Character(
            id = id,
            name = name,
            description = description,
            version = json.optInt("version", 1).coerceIn(1, 100000),
            source = CharacterSource.INSTALLED,
            rootPath = root.absolutePath,
            animation = spec,
            previewPath = preview,
            speed = (movement?.optDouble("speed", 1.0)?.toFloat() ?: 1f).coerceIn(0.2f, 3f),
            sizeDp = (movement?.optInt("size", 140) ?: 140).coerceIn(56, 260),
            movement = parseMovement(movement?.optString("style")),
            premium = json.optBoolean("premium", false),
            priceLabel = cleanText(json.optString("priceLabel"), 24).ifEmpty { "Premium" },
            tintable = customization?.optBoolean("tintable", true) ?: true,
            author = cleanText(json.optString("author"), 40).ifEmpty { "Community" },
            installedAt = System.currentTimeMillis()
        )
    }

    private fun cleanFps(json: JSONObject): Int = json.optInt("fps", 12).coerceIn(1, 60)

    private fun cleanText(value: String, max: Int): String =
        value.replace(Regex("[\\p{Cntrl}&&[^\\n\\t]]"), "").trim().take(max)

    fun parseMovement(raw: String?): MovementStyle = when (raw?.uppercase()) {
        "FLUTTER" -> MovementStyle.FLUTTER
        "ZIGZAG" -> MovementStyle.ZIGZAG
        "CRAWL" -> MovementStyle.CRAWL
        "HOVER" -> MovementStyle.HOVER
        else -> MovementStyle.FLOAT
    }

    /** Rejects absolute paths, traversal, NUL bytes and Windows separators. */
    fun safeRelativePath(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty()) throw InvalidPackException("Empty asset path")
        if (value.length > 180) throw InvalidPackException("Asset path too long")
        if (value.contains('\u0000') || value.contains('\\')) throw InvalidPackException("Illegal asset path")
        if (value.startsWith("/") || value.startsWith("~")) throw InvalidPackException("Absolute asset paths are not allowed")
        val parts = value.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) throw InvalidPackException("Illegal asset path")
        if (!Regex("^[A-Za-z0-9._/-]+$").matches(value)) throw InvalidPackException("Illegal characters in asset path")
        if (!Regex("(?i).+\\.(png|gif)$").matches(value)) throw InvalidPackException("Assets must be PNG or GIF")
        return value
    }
}
