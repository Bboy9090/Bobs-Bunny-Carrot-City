package com.bluephoenixstudios.bobsbunnycarrotcity

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bluephoenixstudios.bobsbunnycarrotcity.data.GameProgressRepository
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CourtRewardPersistenceTest {
    @Test fun legacySaveAndRepeatSettlementAcrossRepositoryRecreation() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "court_qualification_" + UUID.randomUUID()
        val isolated = object : ContextWrapper(target) {
            override fun getSharedPreferences(nameIgnored: String?, mode: Int): SharedPreferences =
                target.getSharedPreferences(name, mode)
        }
        try {
            val prefs = target.getSharedPreferences(name, Context.MODE_PRIVATE)
            assertTrue(prefs.edit().putInt("total_carrots", 412).putInt("golden_shards", 7)
                .putStringSet("npc_talked_ids", setOf("npc_dj_turnip")).commit())
            val repo = GameProgressRepository(isolated)
            assertTrue(repo.state.value.settledCourtMatchIds.isEmpty())
            assertFalse(repo.recordCosmicCourtMatch("", true, 35, 1))
            assertFalse(repo.recordCosmicCourtMatch("bad", true, -35, 1))
            assertTrue(repo.recordCosmicCourtMatch("winner-1", true, 35, 1))
            assertEquals(447, repo.state.value.totalCarrots)
            assertEquals(8, repo.state.value.goldenShards)
            val restored = GameProgressRepository(isolated)
            assertTrue(restored.recordCosmicCourtMatch("winner-1", true, 35, 1))
            assertEquals(447, restored.state.value.totalCarrots)
            assertEquals(1, restored.state.value.cosmicCourtWins)
            assertTrue(restored.recordCosmicCourtMatch("rematch-2", false, 10, 0))
            val final = GameProgressRepository(isolated).state.value
            assertEquals(457, final.totalCarrots)
            assertEquals(1, final.cosmicCourtWins)
            assertEquals(1, final.cosmicCourtLosses)
            assertEquals(setOf("winner-1", "rematch-2"), final.settledCourtMatchIds)
            assertEquals(setOf("npc_dj_turnip"), final.npcTalkedIds)
        } finally {
            target.deleteSharedPreferences(name)
        }
    }

    @Test fun failedCommitNeverReportsAwardAndCanRetry() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "court_failed_write_qualification_" + UUID.randomUUID()
        val prefs = target.getSharedPreferences(name, Context.MODE_PRIVATE)
        val failing = object : SharedPreferences by prefs {
            override fun edit(): SharedPreferences.Editor {
                val editor = prefs.edit()
                return object : SharedPreferences.Editor by editor {
                    override fun commit(): Boolean = false
                }
            }
        }
        val failingContext = object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = failing
        }
        val retryContext = object : ContextWrapper(target) {
            override fun getSharedPreferences(nameIgnored: String?, mode: Int): SharedPreferences = prefs
        }
        try {
            val repo = GameProgressRepository(failingContext)
            val original = repo.state.value
            assertFalse(repo.recordCosmicCourtMatch("write-failed", true, 35, 1))
            assertEquals(original, repo.state.value)
            val retry = GameProgressRepository(retryContext)
            assertTrue(retry.recordCosmicCourtMatch("write-failed", true, 35, 1))
            assertEquals(original.totalCarrots + 35, retry.state.value.totalCarrots)
        } finally {
            target.deleteSharedPreferences(name)
        }
    }
}
