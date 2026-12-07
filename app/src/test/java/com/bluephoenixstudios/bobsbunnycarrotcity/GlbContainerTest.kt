package com.bluephoenixstudios.bobsbunnycarrotcity

import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.GlbContainer
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GlbContainerTest {
    private fun master(): ByteArray =
        File("../assets/models/characters/bobs_bunny.glb").readBytes()

    private fun reject(bytes: ByteArray) {
        try {
            GlbContainer.parse(bytes)
            fail("Invalid GLB was accepted")
        } catch (_: IllegalArgumentException) {
            // Expected negative validation.
        }
    }

    @Test
    fun parsesActualRepairedCandidateBytes() {
        val decoded = GlbContainer.parse(master())
        assertTrue(decoded.json.contains("\"skins\""))
        assertTrue(decoded.json.contains("\"animations\""))
        assertFalse(decoded.binary.isEmpty())
    }

    @Test
    fun rejectsTruncation() = reject(master().copyOfRange(0, 64))

    @Test
    fun rejectsWrongMagic() {
        val copy = master()
        copy[0] = 'X'.code.toByte()
        reject(copy)
    }

    @Test
    fun rejectsForgedContainerLength() {
        val copy = master()
        copy[8] = (copy[8].toInt() xor 1).toByte()
        reject(copy)
    }

    @Test
    fun rejectsMissingFirstJsonChunk() {
        val copy = master()
        copy[16] = 'B'.code.toByte()
        reject(copy)
    }

    @Test
    fun preservesExactSourceBinarySize() {
        val decoded = GlbContainer.parse(master())
        assertTrue(decoded.binary.size > 1000)
        assertEquals(master().size, 12 + 8 + decoded.json.toByteArray().size + (4 - decoded.json.toByteArray().size % 4) % 4 + 8 + decoded.binary.size)
    }
}
