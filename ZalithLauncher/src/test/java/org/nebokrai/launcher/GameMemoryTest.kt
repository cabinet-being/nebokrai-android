package org.nebokrai.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nebokrai.launcher.game.GameMemory

class GameMemoryTest {
    /** Same rule as upstream `getMaxMemoryForSettings` on a 64-bit device. */
    private fun max(ram: Int) = if (ram < 2048) minOf(1024, ram) else ram - (if (ram < 3064) 800 else 1024)
    private fun best(ram: Int) = GameMemory.recommended(ram, max(ram))

    @Test
    fun phonesWith4To6GbGetMoreThanTheCrashing1536() {
        assertEquals(2048, best(3700)) // "4 GB"
        assertEquals(2048, best(4096))
        assertEquals(2304, best(5530)) // "6 GB", the phone from the crash log
        assertEquals(2304, best(6143))
        assertEquals(2304, best(7500))
        assertEquals(2304, best(11500))
    }

    @Test
    fun smallDevicesKeepUpstreamValues() {
        assertEquals(296, best(900))
        assertEquals(448, best(1500))
        assertEquals(656, best(2000))
        assertEquals(936, best(3000))
    }

    @Test
    fun neverAboveTheLimitAndNeverLessWithMoreRam() {
        var prev = 0
        for (ram in 512..16384) {
            val v = best(ram)
            assertTrue("$ram MB: $v", v <= max(ram))
            assertTrue("$ram MB: $v < $prev", v >= prev)
            prev = v
        }
        assertEquals(1900, GameMemory.recommended(5530, 1900))
    }

    @Test
    fun savedValueIsRaisedOnce() {
        assertEquals(2304, GameMemory.valueToSave(1536, 2304, alreadyRaised = false))
        assertNull(GameMemory.valueToSave(1536, 2304, alreadyRaised = true)) // the player lowered it later
    }

    @Test
    fun biggerOrEqualSavedValueStays() {
        assertNull(GameMemory.valueToSave(3072, 2304, alreadyRaised = false))
        assertNull(GameMemory.valueToSave(2304, 2304, alreadyRaised = false))
    }

    @Test
    fun missingValueIsFilledIn() {
        assertEquals(2304, GameMemory.valueToSave(null, 2304, alreadyRaised = false))
        assertEquals(2304, GameMemory.valueToSave(null, 2304, alreadyRaised = true))
    }
}
