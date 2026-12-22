package com.bluephoenixstudios.bobsbunnycarrotcity

import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.GlbContainer
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlbManifestUnitTest {
    private val modelsDir = File("../assets/models")

    @Test
    fun manifestMatchesAll25SourceModelsAndParsesContainers() {
        val manifestFile = File(modelsDir, "SHA256SUMS")
        assertTrue("Missing SHA256SUMS manifest", manifestFile.isFile)
        val lines = manifestFile.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals("Unexpected model count in SHA256SUMS", 25, lines.size)

        val seen = mutableSetOf<String>()
        val pathRegex = Regex("(characters|villains|worlds|sky)/[a-z0-9_]+\\.glb")
        val shaRegex = Regex("[0-9a-f]{64}")
        var animated = 0
        var worlds = 0
        var skies = 0

        for (line in lines) {
            val parts = line.split(Regex("\\s+"), limit = 2)
            assertEquals("Malformed SHA256SUMS entry: $line", 2, parts.size)
            val expectedSha = parts[0].lowercase()
            val relPath = parts[1]
            assertTrue("Invalid SHA-256 hex: $expectedSha", shaRegex.matches(expectedSha))
            assertTrue("Unexpected model path: $relPath", pathRegex.matches(relPath))
            assertTrue("Duplicate manifest entry: $relPath", seen.add(relPath))

            val file = File(modelsDir, relPath)
            assertTrue("Missing source model: $relPath", file.isFile)
            val bytes = file.readBytes()
            val actualSha = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
            assertEquals("SHA-256 mismatch for $relPath", expectedSha, actualSha)

            val parsed = GlbContainer.parse(bytes)
            assertTrue(
                "Invalid glTF version in $relPath",
                parsed.json.contains("\"version\":\"2.0\"") || parsed.json.contains("\"version\": \"2.0\"")
            )
            assertFalse("Empty binary chunk in $relPath", parsed.binary.isEmpty())

            when {
                relPath.startsWith("worlds/") -> {
                    assertFalse("World GLB unexpectedly contains skins: $relPath", parsed.json.contains("\"skins\""))
                    worlds++
                }
                relPath.startsWith("sky/") -> {
                    assertFalse("Sky GLB unexpectedly contains skins: $relPath", parsed.json.contains("\"skins\""))
                    skies++
                }
                else -> {
                    assertTrue("Animated GLB missing skins: $relPath", parsed.json.contains("\"skins\""))
                    assertTrue("Animated GLB missing animations: $relPath", parsed.json.contains("\"animations\""))
                    animated++
                }
            }
        }

        assertEquals(12, animated)
        assertEquals(11, worlds)
        assertEquals(2, skies)
    }

    @Test
    fun dualSkinBobLodsParseAsSkinnedAnimatedGlbs() {
        val dualSkinLods = listOf(
            "characters/bobs_bunny_classic.glb",
            "characters/bobs_bunny_classic_lod1.glb",
            "characters/bobs_bunny_classic_lod2.glb",
            "characters/bobs_bunny_adventure.glb",
            "characters/bobs_bunny_adventure_lod1.glb",
            "characters/bobs_bunny_adventure_lod2.glb"
        )
        for (relPath in dualSkinLods) {
            val file = File(modelsDir, relPath)
            assertTrue("Missing dual-skin Bob LOD: $relPath", file.isFile)
            val parsed = GlbContainer.parse(file.readBytes())
            assertTrue("Missing skins in $relPath", parsed.json.contains("\"skins\""))
            assertTrue("Missing animations in $relPath", parsed.json.contains("\"animations\""))
            assertFalse("Empty binary chunk in $relPath", parsed.binary.isEmpty())
        }
    }
}
