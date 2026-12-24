package org.nebokrai.launcher.pack

import android.content.Context
import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.Blake3
import java.io.InputStream

/** A mod jar that comes inside the APK instead of the server's pack. */
class BundledMod(val entry: FileEntry, val open: () -> InputStream)

/**
 * Test builds carry mods that the shared pack does not have yet in `assets/nebokrai_test_mods/`, so one phone can
 * try them before every player gets them. Ordinary builds have no such folder. The server still has to allow the jars.
 */
object BundledMods {
    private const val DIR = "nebokrai_test_mods"

    fun load(context: Context): List<BundledMod> =
        context.assets.list(DIR).orEmpty().filter { it.endsWith(".jar") }.sorted()
            .map { name -> of(name) { context.assets.open("$DIR/$name") } }

    internal fun of(name: String, open: () -> InputStream): BundledMod {
        val hash = Blake3.initHash()
        val buf = ByteArray(64 * 1024)
        var size = 0L
        open().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                hash.update(buf, 0, n)
                size += n
            }
        }
        return BundledMod(FileEntry("mods/$name", size, Hex.encodeHexString(hash.doFinalize(32))), open)
    }

    /** The pack wins: once it has a mod in any version (`Name-1.2.jar`), the bundled copy is left out. */
    internal fun missingFrom(files: List<FileEntry>, bundled: List<BundledMod>): List<BundledMod> {
        val inPack = files.mapTo(HashSet()) { modName(it.path) }
        return bundled.filter { modName(it.entry.path) !in inPack }
    }

    private fun modName(path: String) = path.substringBefore('-').removeSuffix(".jar").lowercase()
}
