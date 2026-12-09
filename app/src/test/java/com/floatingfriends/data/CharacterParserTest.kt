package com.floatingfriends.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CharacterParserTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun validPack(overrides: String = ""): File {
        val root = temp.newFolder("pack")
        File(root, "sheet.png").writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
        File(root, "preview.png").writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
        val json = """
            {
              "format": 1,
              "id": "cloud_friend",
              "name": "Cloud Friend",
              "description": "Soft and floaty",
              "version": 3,
              "author": "Test",
              "preview": "preview.png",
              "premium": true,
              "priceLabel": "199",
              "movement": { "style": "FLUTTER", "speed": 1.5, "size": 180 },
              "animation": {
                "type": "sprite_sheet", "sheet": "sheet.png",
                "frameWidth": 64, "frameHeight": 64,
                "columns": 8, "rows": 1, "frames": 8, "fps": 10
              }
            }
            $overrides
        """.trimIndent()
        return File(root, "character.json").apply { writeText(json) }
    }

    @Test
    fun parsesValidSpriteSheetPack() {
        val pack = validPack()
        val character = CharacterParser.parsePack(pack.readText(), pack.parentFile!!)
        assertEquals("cloud_friend", character.id)
        assertEquals("Cloud Friend", character.name)
        assertEquals(3, character.version)
        assertTrue(character.premium)
        assertEquals(MovementStyle.FLUTTER, character.movement)
        assertEquals(1.5f, character.speed, 0.001f)
        assertEquals(180, character.sizeDp)
        assertEquals(AnimationType.SPRITE_SHEET, character.animation.type)
        assertEquals(8, character.animation.frameCount)
        assertEquals(10, character.animation.fps)
        assertEquals(CharacterSource.INSTALLED, character.source)
        assertFalse(character.isBuiltin)
        val sheet = character.file("sheet.png")
        assertNotNull(sheet)
        assertTrue(sheet!!.isFile)
    }

    @Test
    fun appliesSafeDefaultsForMissingOptionalFields() {
        val root = temp.newFolder("minimal")
        File(root, "sheet.png").writeText("x")
        val json = """{"format":1,"id":"minimal_pet","name":"Minimal","animation":{"type":"sprite_sheet","sheet":"sheet.png","frameWidth":32,"frameHeight":32,"columns":2,"frames":2}}"""
        val character = CharacterParser.parsePack(json, root)
        assertEquals(12, character.animation.fps)
        assertEquals(1f, character.speed, 0.001f)
        assertEquals(140, character.sizeDp)
        assertEquals(MovementStyle.FLOAT, character.movement)
        assertFalse(character.premium)
        assertTrue(character.tintable)
    }

    @Test
    fun rejectsUnsupportedFormatVersion() {
        val pack = validPack()
        val broken = pack.readText().replace("\"format\": 1", "\"format\": 99")
        expectInvalid { CharacterParser.parsePack(broken, pack.parentFile!!) }
    }

    @Test
    fun rejectsInvalidId() {
        val pack = validPack()
        val broken = pack.readText().replace("\"cloud_friend\"", "\"Cloud Friend!\"")
        expectInvalid { CharacterParser.parsePack(broken, pack.parentFile!!) }
    }

    @Test
    fun rejectsMissingSheetFile() {
        val pack = validPack()
        File(pack.parentFile, "sheet.png").delete()
        expectInvalid { CharacterParser.parsePack(pack.readText(), pack.parentFile!!) }
    }

    @Test
    fun rejectsFrameGridLargerThanImageCount() {
        val pack = validPack()
        val broken = pack.readText().replace("\"columns\": 8", "\"columns\": 4")
        expectInvalid { CharacterParser.parsePack(broken, pack.parentFile!!) }
    }

    @Test
    fun rejectsMissingName() {
        val pack = validPack()
        val broken = pack.readText().replace("\"name\": \"Cloud Friend\",", "")
        expectInvalid { CharacterParser.parsePack(broken, pack.parentFile!!) }
    }

    @Test
    fun rejectsUnknownAnimationType() {
        val pack = validPack()
        val broken = pack.readText().replace("\"sprite_sheet\"", "\"remote_dex\"")
        expectInvalid { CharacterParser.parsePack(broken, pack.parentFile!!) }
    }

    @Test
    fun rejectsMalformedJson() {
        expectInvalid { CharacterParser.parsePack("{ not json", temp.newFolder()) }
    }

    @Test
    fun rejectsTraversalAndAbsoluteAssetPaths() {
        listOf("../evil.png", "/etc/passwd.png", "a/../../b.png", "a\\\\b.png", "sheet.exe", "~/x.png")
            .forEach { path ->
                expectInvalid { CharacterParser.safeRelativePath(path) }
            }
    }

    @Test
    fun acceptsNestedSafeAssetPath() {
        assertEquals("frames/01.png", CharacterParser.safeRelativePath("frames/01.png"))
        assertEquals("a.gif", CharacterParser.safeRelativePath(" a.gif "))
    }

    @Test
    fun idRulesMatchDocumentation() {
        assertTrue(CharacterParser.isValidId("cloud_friend"))
        assertTrue(CharacterParser.isValidId("pet-2"))
        assertFalse(CharacterParser.isValidId("A"))
        assertFalse(CharacterParser.isValidId("_leading"))
        assertFalse(CharacterParser.isValidId("has space"))
        assertFalse(CharacterParser.isValidId("emoji😀"))
    }

    @Test
    fun parsesBuiltinProperties() {
        val props = java.util.Properties().apply {
            setProperty("name", "Bird")
            setProperty("description", "Sky friend")
            setProperty("fps", "999")
            setProperty("frames", "8")
            setProperty("size", "5000")
            setProperty("movement", "zigzag")
        }
        val character = CharacterParser.parseBuiltin("bird", props, "characters/bird")
        assertNotNull(character)
        assertEquals("Bird", character!!.name)
        assertTrue(character.isBuiltin)
        assertEquals(60, character.animation.fps)   // clamped
        assertEquals(260, character.sizeDp)         // clamped
        assertEquals(MovementStyle.ZIGZAG, character.movement)
    }

    @Test
    fun builtinWithInvalidIdIsSkipped() {
        assertNull(CharacterParser.parseBuiltin("Bad ID", java.util.Properties(), "characters/bad"))
    }

    private fun expectInvalid(block: () -> Unit) {
        try {
            block()
            fail("Expected InvalidPackException")
        } catch (expected: CharacterParser.InvalidPackException) {
            assertTrue(expected.message!!.isNotBlank())
        }
    }
}
