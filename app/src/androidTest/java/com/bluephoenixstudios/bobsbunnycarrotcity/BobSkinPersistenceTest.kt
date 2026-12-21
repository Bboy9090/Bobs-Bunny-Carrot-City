package com.bluephoenixstudios.bobsbunnycarrotcity

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bluephoenixstudios.bobsbunnycarrotcity.data.GameProgressRepository
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobGraphicsQuality
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BobSkinPersistenceTest {
    @Test fun legacySaveAndUnknownValueAndRecreatedRepository() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val isolatedName = "bob_skin_qualification_" + UUID.randomUUID()
        val isolated = object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
                target.getSharedPreferences(isolatedName, mode)
        }
        val prefs = target.getSharedPreferences(isolatedName, Context.MODE_PRIVATE)
        try {
            prefs.edit().putInt("total_carrots", 412).putInt("golden_shards", 7).commit()
            val initial = GameProgressRepository(isolated)
            val original = initial.state.value
            assertEquals(BobSkin.CLASSIC, original.bobSkin)
            initial.selectBobSkin(BobSkin.ADVENTURE)
            initial.selectBobGraphicsQuality(BobGraphicsQuality.LOW)
            val restored = GameProgressRepository(isolated).state.value
            assertEquals(BobSkin.ADVENTURE, restored.bobSkin)
            assertEquals(BobGraphicsQuality.LOW, restored.bobGraphicsQuality)
            assertEquals(original, restored.copy(bobSkin = original.bobSkin, bobGraphicsQuality = original.bobGraphicsQuality))
            prefs.edit().putString("bob_skin", "unknown_future_skin").commit()
            assertEquals(BobSkin.CLASSIC, GameProgressRepository(isolated).state.value.bobSkin)
        } finally {
            target.deleteSharedPreferences(isolatedName)
        }
    }
}
