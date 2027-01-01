package com.bluephoenixstudios.bobsbunnycarrotcity.data

import android.content.SharedPreferences
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobGraphicsQuality
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.model.CustomStudioBlock
import com.bluephoenixstudios.bobsbunnycarrotcity.model.DailyWeatherMutator
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlatformKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import com.bluephoenixstudios.bobsbunnycarrotcity.model.StudioLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemorySharedPreferences : SharedPreferences {
    val store = mutableMapOf<String, Any?>()
    var commitResult: Boolean = true
    var commitCount: Int = 0
    var applyCount: Int = 0

    override fun getAll(): MutableMap<String, *> = store.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? =
        if (store.containsKey(key)) store[key] as? String else defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        if (store.containsKey(key)) (store[key] as? Set<String>)?.toMutableSet() else defValues
    override fun getInt(key: String?, defValue: Int): Int = (store[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (store[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (store[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (store[key] as? Boolean) ?: defValue
    override fun contains(key: String?): Boolean = store.containsKey(key)
    override fun edit(): SharedPreferences.Editor = InMemoryEditor(this)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    private class InMemoryEditor(private val prefs: InMemorySharedPreferences) : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        private var clearRequested = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
            if (key != null) { removals.remove(key); pending[key] = value }
        }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
            if (key != null) { removals.remove(key); pending[key] = values?.toSet() }
        }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
            if (key != null) { removals.remove(key); pending[key] = value }
        }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
            if (key != null) { removals.remove(key); pending[key] = value }
        }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
            if (key != null) { removals.remove(key); pending[key] = value }
        }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
            if (key != null) { removals.remove(key); pending[key] = value }
        }
        override fun remove(key: String?): SharedPreferences.Editor = apply {
            if (key != null) { pending.remove(key); removals.add(key) }
        }
        override fun clear(): SharedPreferences.Editor = apply {
            clearRequested = true
            pending.clear()
        }
        private fun flush() {
            if (clearRequested) prefs.store.clear()
            removals.forEach { prefs.store.remove(it) }
            pending.forEach { (k, v) -> if (v == null) prefs.store.remove(k) else prefs.store[k] = v }
        }
        override fun commit(): Boolean {
            prefs.commitCount += 1
            if (!prefs.commitResult) return false
            flush()
            return true
        }
        override fun apply() {
            prefs.applyCount += 1
            flush()
        }
    }
}

class GameProgressRepositoryTest {

    private fun validStudioCode(): String = StudioLevel.encode(
        StudioLevel.Layout(
            StudioLevel.biomes.first(),
            List(6) { index -> CustomStudioBlock(index, PlatformKind.SOLID, null, null) }
        )
    )

    @Test
    fun preferencesAndSelectionsRoundTripAcrossReload() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        repo.selectBobSkin(BobSkin.ADVENTURE)
        repo.selectBobGraphicsQuality(BobGraphicsQuality.HIGH)
        repo.selectHero(PlayableHero.ROXY_SPARKS)
        repo.selectWeatherMutator(DailyWeatherMutator.entries.last())

        val reloaded = GameProgressRepository(prefs).state.value
        assertEquals(BobSkin.ADVENTURE, reloaded.bobSkin)
        assertEquals(BobGraphicsQuality.HIGH, reloaded.bobGraphicsQuality)
        assertEquals(PlayableHero.ROXY_SPARKS, reloaded.selectedHero)
        assertEquals(DailyWeatherMutator.entries.last(), reloaded.activeMutator)
    }

    @Test
    fun saveCustomStudioCodeRejectsInvalidAndHonorsFailedDurableCommit() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        assertFalse(repo.saveCustomStudioCode("NOT-A-VALID-CODE"))
        assertEquals("", repo.state.value.savedStudioCode)
        assertEquals(0, prefs.commitCount)

        val code = validStudioCode()
        prefs.commitResult = false
        assertFalse(repo.saveCustomStudioCode(code))
        assertEquals("", repo.state.value.savedStudioCode)
        assertEquals("", GameProgressRepository(prefs).state.value.savedStudioCode)

        prefs.commitResult = true
        assertTrue(repo.saveCustomStudioCode(code))
        assertEquals(code, repo.state.value.savedStudioCode)
        assertEquals(code, GameProgressRepository(prefs).state.value.savedStudioCode)
    }

    @Test
    fun claimCityQuestAwardsOnceAndRejectsDuplicateQuestId() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        val initialCarrots = repo.state.value.totalCarrots
        val initialShards = repo.state.value.goldenShards

        assertTrue(repo.claimCityQuest("quest_intro", 40, 2))
        assertEquals(initialCarrots + 40, repo.state.value.totalCarrots)
        assertEquals(initialShards + 2, repo.state.value.goldenShards)
        assertTrue("quest_intro" in repo.state.value.claimedQuestIds)

        assertFalse(repo.claimCityQuest("quest_intro", 40, 2))
        assertEquals(initialCarrots + 40, repo.state.value.totalCarrots)
        assertEquals(initialShards + 2, repo.state.value.goldenShards)
    }

    @Test
    fun recordStageClearKeepsBestStarsAndFastestPositiveTime() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        repo.recordStageClear(stageId = 3, carrotsEarned = 50, shardsEarned = 1, starsEarned = 3, clearTimeSeconds = 42.5f)
        repo.recordStageClear(stageId = 3, carrotsEarned = 20, shardsEarned = 0, starsEarned = 1, clearTimeSeconds = 55.0f)
        repo.recordStageClear(stageId = 3, carrotsEarned = 10, shardsEarned = 0, starsEarned = 2, clearTimeSeconds = 38.2f)
        repo.recordStageClear(stageId = 3, carrotsEarned = 5, shardsEarned = 0, starsEarned = 5, clearTimeSeconds = -1f)

        val reloaded = GameProgressRepository(prefs).state.value
        assertEquals(3, reloaded.stageStars[3])
        assertEquals(38.2f, reloaded.bestStageTimesSec[3] ?: -1f, 1e-4f)
        assertEquals(20, reloaded.highestUnlockedStage)
        assertEquals(250 + 85, reloaded.totalCarrots)
        assertEquals(6, reloaded.goldenShards)
    }

    @Test
    fun invalidPurchasesNeverWriteOrChangePersistedBalances() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        assertTrue(repo.purchaseOrEquipItem("kicks_gold_boots", "KICKS", 100))
        val before = repo.state.value
        val writes = prefs.applyCount + prefs.commitCount
        assertFalse(repo.purchaseOrEquipItem("hat", "HEADGEAR", -20))
        assertFalse(repo.purchaseOrEquipItem("  ", "TRAIL", 5))
        assertFalse(repo.purchaseOrEquipItem("unknown", "OTHER", 5))
        assertEquals(writes, prefs.applyCount + prefs.commitCount)
        assertEquals(before, repo.state.value)
        assertEquals(before, GameProgressRepository(prefs).state.value)
    }

    @Test
    fun purchaseOrEquipItemChecksAffordabilityAndEquipsOwnedForFree() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        assertFalse(repo.purchaseOrEquipItem("head_expensive_crown", "HEADGEAR", cost = 999))
        assertFalse("head_expensive_crown" in repo.state.value.ownedItemIds)
        assertEquals(250, repo.state.value.totalCarrots)

        assertTrue(repo.purchaseOrEquipItem("kicks_gold_boots", "KICKS", cost = 100))
        assertEquals(150, repo.state.value.totalCarrots)
        assertEquals("kicks_gold_boots", repo.state.value.equippedKicksId)

        // Switching away and re-equipping owned item charges nothing
        assertTrue(repo.purchaseOrEquipItem("kicks_high_tops", "KICKS", cost = 100))
        assertTrue(repo.purchaseOrEquipItem("kicks_gold_boots", "KICKS", cost = 100))
        assertEquals(150, repo.state.value.totalCarrots)
        assertEquals("kicks_gold_boots", repo.state.value.equippedKicksId)
    }

    @Test
    fun recordCityProgressValidatesDeltasUnlocksCourtAndRollsBackOnCommitFailure() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        assertFalse(repo.recordCityProgress(-1, 0, emptySet()))
        assertFalse(repo.recordCityProgress(0, -1, emptySet()))
        assertFalse(repo.recordCityProgress(0, 0, emptySet(), teamworkLevelGain = -1))
        assertFalse(repo.state.value.cosmicCourtUnlocked)

        // No-op call returns true without writing
        assertTrue(repo.recordCityProgress(0, 0, emptySet()))
        assertEquals(0, prefs.commitCount)

        // Failed durable commit preserves prior state
        prefs.commitResult = false
        assertFalse(repo.recordCityProgress(25, 1, setOf("npc_dj_turnip"), teamworkLevelGain = 1))
        assertEquals(250, repo.state.value.totalCarrots)
        assertFalse(repo.state.value.cosmicCourtUnlocked)
        assertTrue(repo.state.value.npcTalkedIds.isEmpty())

        // Retry succeeds durably
        prefs.commitResult = true
        assertTrue(repo.recordCityProgress(25, 1, setOf("npc_dj_turnip"), teamworkLevelGain = 1))
        val reloaded = GameProgressRepository(prefs).state.value
        assertEquals(275, reloaded.totalCarrots)
        assertEquals(6, reloaded.goldenShards)
        assertEquals(2, reloaded.teamworkLevel)
        assertTrue(reloaded.cosmicCourtUnlocked)
        assertTrue("npc_dj_turnip" in reloaded.npcTalkedIds)
    }

    @Test
    fun recordCosmicCourtMatchIsIdempotentAndHonorsFailedDurableCommit() {
        val prefs = InMemorySharedPreferences()
        val repo = GameProgressRepository(prefs)
        assertFalse(repo.recordCosmicCourtMatch("", won = true, carrotsEarned = 50))
        assertFalse(repo.recordCosmicCourtMatch("m1", won = true, carrotsEarned = -5))
        assertFalse(repo.recordCosmicCourtMatch("m1", won = true, carrotsEarned = 10, shardsEarned = -1))

        prefs.commitResult = false
        assertFalse(repo.recordCosmicCourtMatch("match-1", won = true, carrotsEarned = 50, shardsEarned = 1))
        assertEquals(0, repo.state.value.cosmicCourtWins)
        assertFalse("match-1" in repo.state.value.settledCourtMatchIds)

        prefs.commitResult = true
        assertTrue(repo.recordCosmicCourtMatch("match-1", won = true, carrotsEarned = 50, shardsEarned = 1))
        // Duplicate settlement ID does not double-mint rewards or wins
        assertTrue(repo.recordCosmicCourtMatch("match-1", won = true, carrotsEarned = 50, shardsEarned = 1))
        assertTrue(repo.recordCosmicCourtMatch("match-2", won = false, carrotsEarned = 15, shardsEarned = 0))

        val reloaded = GameProgressRepository(prefs).state.value
        assertTrue(reloaded.cosmicCourtUnlocked)
        assertEquals(1, reloaded.cosmicCourtWins)
        assertEquals(1, reloaded.cosmicCourtLosses)
        assertEquals(2, reloaded.teamworkLevel)
        assertEquals(250 + 65, reloaded.totalCarrots)
        assertEquals(6, reloaded.goldenShards)
        assertEquals(setOf("match-1", "match-2"), reloaded.settledCourtMatchIds)
    }
}
