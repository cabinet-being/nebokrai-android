package org.nebokrai.launcher.game

/**
 * Java heap for the Nebokrai pack. The pack does not fit into 1536 MB: the first resource load ends with
 * `OutOfMemoryError: Java heap space`, so every 64-bit device that can afford it gets at least 2 GB.
 * Pure functions, see GameMemoryTest.
 */
object GameMemory {
    /** MMKV key: the saved heap size was already checked against this scale (raised once, then it is the player's choice). */
    const val KEY_RAISED = "nebokraiRamRaised108"

    /**
     * Recommended heap in MB for a 64-bit device.
     * @param deviceRam RAM the system reports, MB (a "6 GB" phone reports about 5400, a "4 GB" one about 3700)
     * @param maxRam upper limit of the setting, MB
     */
    fun recommended(deviceRam: Int, maxRam: Int): Int = when {
        // Below 3 GB the pack does not fit anyway: upstream's values.
        deviceRam < 1024 -> 296
        deviceRam < 1536 -> 448
        deviceRam < 2048 -> 656
        deviceRam < 3064 -> 936
        deviceRam < 5120 -> 2048
        else -> 2304
    }.coerceAtMost(maxRam)

    /** The value to save at start, or null when the saved one stays. A missing value is always filled in. */
    fun valueToSave(saved: Int?, recommended: Int, alreadyRaised: Boolean): Int? = when {
        saved == null -> recommended
        !alreadyRaised && saved < recommended -> recommended
        else -> null
    }
}
