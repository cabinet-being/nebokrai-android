package org.nebokrai.launcher

import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.Blake3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nebokrai.launcher.pack.FileEntry
import org.nebokrai.launcher.pack.HashStamp
import org.nebokrai.launcher.pack.Manifest
import org.nebokrai.launcher.pack.PackException
import org.nebokrai.launcher.pack.PackFiles
import org.nebokrai.launcher.pack.PackPlanner
import org.nebokrai.launcher.pack.PackSync
import org.nebokrai.launcher.pack.SyncState
import java.io.File
import java.nio.file.Files

class PackPlanTest {
    private fun h(c: Char) = c.toString().repeat(64)

    private class Fake(
        val present: Map<String, String>, // path -> blake3
        val jars: List<String> = emptyList(),
    ) : PackFiles {
        override fun exists(rel: String) = rel in present
        override fun blake3(rel: String) = present[rel]
        override fun modJars() = jars
    }

    private fun manifest(vararg f: FileEntry) = Manifest(1, "1.21.1", "neoforge", "21.1.172", f.toList())

    @Test
    fun managedDownloadsWhenMissingOrDifferent() {
        val m = manifest(
            FileEntry("mods/a.jar", 10, h('a'), "managed"),
            FileEntry("mods/b.jar", 10, h('b'), "managed"),
            FileEntry("mods/c.jar", 10, h('c'), "managed"),
        )
        val files = Fake(mapOf("mods/a.jar" to h('a'), "mods/b.jar" to h('x')), listOf("a.jar", "b.jar"))
        val plan = PackPlanner.plan(m, emptySet(), files)
        assertEquals(listOf("mods/b.jar", "mods/c.jar"), plan.downloads.map { it.path })
        assertEquals(20, plan.downloadBytes)
    }

    @Test
    fun oncePolicyOnlyWhenMissing() {
        val m = manifest(
            FileEntry("config/x.toml", 5, h('a'), "once"),
            FileEntry("options.txt", 5, h('b'), "once"),
        )
        // present but with different content: untouched
        val files = Fake(mapOf("config/x.toml" to h('z')))
        val plan = PackPlanner.plan(m, emptySet(), files)
        assertEquals(listOf("options.txt"), plan.downloads.map { it.path })
    }

    @Test
    fun removesOnlyWhatWeInstalledAndStillExists() {
        val m = manifest(FileEntry("mods/a.jar", 1, h('a'), "managed"))
        val files = Fake(mapOf("mods/a.jar" to h('a'), "mods/old.jar" to h('o'), "saves/own.dat" to h('s')), listOf("a.jar", "old.jar"))
        val plan = PackPlanner.plan(m, setOf("mods/a.jar", "mods/old.jar", "config/gone.toml"), files)
        assertEquals(listOf("mods/old.jar"), plan.removals) // gone.toml does not exist; own.dat was never ours
        assertEquals(setOf("mods/a.jar"), plan.wanted)
    }

    @Test
    fun unknownJarsAreDisabledNotDeleted() {
        val m = manifest(FileEntry("mods/a.jar", 1, h('a'), "managed"), FileEntry("config/a.toml", 1, h('b'), "once"))
        val files = Fake(mapOf("mods/a.jar" to h('a')), listOf("a.jar", "cheat.jar", "other.jar"))
        val plan = PackPlanner.plan(m, emptySet(), files)
        assertEquals(listOf("cheat.jar", "other.jar"), plan.disable)
        assertTrue(plan.removals.isEmpty())
    }

    @Test
    fun rejectsUnsafePaths() {
        for (bad in listOf("../evil", "mods/../../evil", "/etc/passwd", "", "a//b", "./a", "a\\b", "C:/x", "mods/")) {
            assertFalse("should reject '$bad'", PackPlanner.isSafePath(bad))
            val m = manifest(FileEntry(bad, 1, h('a'), "managed"))
            assertThrows(PackException::class.java) { PackPlanner.plan(m, emptySet(), Fake(emptyMap())) }
        }
        assertTrue(PackPlanner.isSafePath("mods/a b+c.jar"))
        assertTrue(PackPlanner.isSafePath("config/sub/x.toml"))
    }

    @Test
    fun rejectsBadHash() {
        val m = manifest(FileEntry("mods/a.jar", 1, "XYZ", "managed"))
        assertThrows(PackException::class.java) { PackPlanner.plan(m, emptySet(), Fake(emptyMap())) }
    }

    @Test
    fun loaderComparison() {
        assertTrue(PackPlanner.sameLoader("21.1.172", "21.1.172"))
        assertTrue(PackPlanner.sameLoader("1.21.1-21.1.172", "21.1.172"))
        assertFalse(PackPlanner.sameLoader("21.1.171", "21.1.172"))
        assertFalse(PackPlanner.sameLoader(null, "21.1.172"))
        assertFalse(PackPlanner.sameLoader("121.1.172", "21.1.172"))
    }

    @Test
    fun stateJsonRoundTrip() {
        val s = SyncState()
        s.installed += "mods/a.jar"
        s.hashes["mods/a.jar"] = HashStamp(12, 1_700_000_000_123_456_789L, h('a'))
        val back = SyncState.parse(s.toJson())
        assertEquals(setOf("mods/a.jar"), back.installed)
        val st = back.hashes.getValue("mods/a.jar")
        assertEquals(12, st.size)
        assertEquals(1_700_000_000_123_456_789L, st.mtimeNs)
        assertEquals(h('a'), st.blake3)
        assertTrue(SyncState.parse("not json").installed.isEmpty())
    }

    @Test
    fun blake3MatchesKnownVector() {
        // BLAKE3 of the empty input
        val hex = Hex.encodeHexString(Blake3.initHash().doFinalize(32))
        assertEquals("af1349b9f5f9a1a6a0404dea36dcc9499bcb25c9adc112b7cc9a93cae41f3262", hex)
    }

    @Test
    fun movesJarAsideWithoutOverwriting() {
        val dir = Files.createTempDirectory("nk").toFile()
        try {
            val aside = File(dir, "mods-disabled")
            for (i in 1..2) {
                val jar = File(dir, "x.jar").also { it.writeText("v$i") }
                PackSync.moveAside(jar, aside)
            }
            assertEquals(setOf("x.jar", "x.jar.1"), aside.list()!!.toSet())
            assertNotNull(aside.listFiles()!!.find { it.readText() == "v2" })
        } finally {
            dir.deleteRecursively()
        }
    }
}
