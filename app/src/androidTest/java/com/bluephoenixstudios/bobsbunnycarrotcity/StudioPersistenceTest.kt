package com.bluephoenixstudios.bobsbunnycarrotcity

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bluephoenixstudios.bobsbunnycarrotcity.data.GameProgressRepository
import com.bluephoenixstudios.bobsbunnycarrotcity.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StudioPersistenceTest {
    @Test fun legacySavePreservedUntilValidReplacementAndReopen() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "studio_test_" + UUID.randomUUID()
        val prefs = target.getSharedPreferences(name, Context.MODE_PRIVATE)
        val isolated = object : ContextWrapper(target) {
            override fun getSharedPreferences(nameIgnored: String?, mode: Int): SharedPreferences = prefs
        }
        try {
            val legacy = "STUDIO-GOL-001122334455"
            assertTrue(prefs.edit().putString("saved_studio_code", legacy).putInt("total_carrots", 412).commit())
            val repo = GameProgressRepository(isolated)
            val before = repo.state.value
            assertEquals(legacy, before.savedStudioCode)
            assertFalse(repo.saveCustomStudioCode("broken"))
            assertEquals(before, repo.state.value)
            assertEquals(legacy, prefs.getString("saved_studio_code", null))
            val layout = StudioLevel.Layout(BiomeTheme.NEON_ROOFTOPS, List(6) { i ->
                CustomStudioBlock(i, StudioLevel.platforms[i], StudioLevel.enemies[i], StudioLevel.powerUps[i])
            })
            val code = StudioLevel.encode(layout)
            val failing = object : SharedPreferences by prefs {
                override fun edit(): SharedPreferences.Editor {
                    val delegated = prefs.edit()
                    return object : SharedPreferences.Editor by delegated {
                        // Return this wrapper from putString so a chained call cannot bypass failed commit.
                        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                            delegated.putString(key, value)
                            return this
                        }
                        override fun commit(): Boolean = false
                    }
                }
            }
            val failureContext = object : ContextWrapper(target) {
                override fun getSharedPreferences(nameIgnored: String?, mode: Int): SharedPreferences = failing
            }
            val failureRepo = GameProgressRepository(failureContext)
            assertFalse(failureRepo.saveCustomStudioCode(code))
            assertEquals(before, failureRepo.state.value)
            assertEquals(legacy, prefs.getString("saved_studio_code", null))
            assertTrue(repo.saveCustomStudioCode(code))
            val reopened = GameProgressRepository(isolated).state.value
            assertEquals(layout, StudioLevel.decode(reopened.savedStudioCode))
            assertEquals(412, reopened.totalCarrots)
            assertEquals(before.copy(savedStudioCode = code), reopened)
        } finally {
            target.deleteSharedPreferences(name)
        }
    }
}
