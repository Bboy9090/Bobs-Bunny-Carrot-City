package com.bluephoenixstudios.bobsbunnycarrotcity

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.GlbContainer
import java.io.IOException
import java.security.MessageDigest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Qualifies DEBUG asset packaging, NOT GLB scene rendering or rig animation. */
@RunWith(AndroidJUnit4::class)
class GlbAssetPackagingInstrumentedTest {
    @Test
    fun packagedAll25ManifestModels_matchExactManifestAndParseContainer() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val manifest = assets.open("models/SHA256SUMS").bufferedReader().use { it.readLines() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        assertEquals("Unexpected model count in SHA-256 checksum manifest", 25, manifest.size)
        val seen = mutableSetOf<String>()
        var animated = 0
        var worlds = 0
        var skies = 0
        for (line in manifest) {
            val parts = line.split(Regex("\\s+"), limit = 2)
            assertEquals("Malformed SHA256SUMS entry", 2, parts.size)
            val expected = parts[0].lowercase()
            val path = parts[1]
            assertTrue("Bad SHA-256 string", expected.matches(Regex("[0-9a-f]{64}")))
            assertTrue("Unsafe model path: $path", path.matches(Regex("(characters|villains|worlds|sky)/[a-z0-9_]+\\.glb")))
            assertTrue("Duplicate model: $path", seen.add(path))
            val bytes = assets.open("models/$path").use { it.readBytes() }
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            assertEquals("Exact packaged model hash mismatch: $path", expected, sha)
            val model = GlbContainer.parse(bytes)
            val json = JSONObject(model.json)
            assertEquals("2.0", json.getJSONObject("asset").getString("version"))
            assertTrue("No parsed buffers: $path", json.getJSONArray("buffers").length() > 0)
            when {
                path.startsWith("worlds/") -> {
                    assertFalse("World GLB unexpectedly skinned: $path", json.has("skins"))
                    worlds++
                }
                path.startsWith("sky/") -> {
                    assertFalse("Sky GLB unexpectedly skinned: $path", json.has("skins"))
                    skies++
                }
                else -> {
                    assertTrue("Animated rig has no skin: $path", json.getJSONArray("skins").length() > 0)
                    assertEquals("Animation clips missing: $path", 22, json.getJSONArray("animations").length())
                    animated++
                }
            }
        }
        assertEquals(12, animated)
        assertEquals(11, worlds)
        assertEquals(2, skies)
    }

    @Test
    fun dualSkinBobLodsPackaged_andAuthoringBackupsExcluded() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val dualSkinLods = listOf(
            "models/characters/bobs_bunny_classic.glb",
            "models/characters/bobs_bunny_classic_lod1.glb",
            "models/characters/bobs_bunny_classic_lod2.glb",
            "models/characters/bobs_bunny_adventure.glb",
            "models/characters/bobs_bunny_adventure_lod1.glb",
            "models/characters/bobs_bunny_adventure_lod2.glb"
        )
        for (assetPath in dualSkinLods) {
            val bytes = assets.open(assetPath).use { it.readBytes() }
            val model = GlbContainer.parse(bytes)
            val json = JSONObject(model.json)
            assertEquals("2.0", json.getJSONObject("asset").getString("version"))
            assertTrue("Missing skin in $assetPath", json.getJSONArray("skins").length() > 0)
            assertEquals("Animation clips missing in $assetPath", 22, json.getJSONArray("animations").length())
        }

        val excludedAuthoringAssets = listOf(
            "models/characters/source_meshy/bob_classic_meshy_source.glb",
            "models/characters/source_meshy/bob_adventure_meshy_source.glb",
            "models/characters/bobs_bunny_v1_backup.glb"
        )
        for (excludedPath in excludedAuthoringAssets) {
            try {
                assets.open(excludedPath).use { it.read() }
                fail("Authoring/backup asset should not be packaged: $excludedPath")
            } catch (_: IOException) {
                // Expected: excluded by androidResources.ignoreAssetsPatterns.
            }
        }
    }
}
