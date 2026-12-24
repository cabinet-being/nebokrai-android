package org.nebokrai.launcher

import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.Blake3
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.nebokrai.launcher.pack.BundledMod
import org.nebokrai.launcher.pack.BundledMods
import org.nebokrai.launcher.pack.PackException
import org.nebokrai.launcher.pack.PackStage
import org.nebokrai.launcher.pack.PackSync
import java.io.File
import java.nio.file.Files

class PackSyncTest {
    private lateinit var server: MockWebServer
    private lateinit var dir: File
    private val blobs = HashMap<String, ByteArray>() // blake3 -> bytes
    private var manifestJson = ""

    private fun b3(bytes: ByteArray) = Hex.encodeHexString(Blake3.initHash().apply { update(bytes) }.doFinalize(32))

    private fun entry(path: String, bytes: ByteArray, policy: String = "managed", servedAs: String? = null): String {
        val hash = b3(bytes)
        blobs[servedAs ?: hash] = bytes
        return """{"path":"$path","size":${bytes.size},"blake3":"$hash","policy":"$policy"}"""
    }

    private fun setManifest(vararg entries: String) {
        manifestJson = """{"format":1,"minecraft":"1.21.1","loader":"neoforge","loader_version":"21.1.172","files":[${entries.joinToString(",")}]}"""
    }

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("nksync").toFile()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                return when {
                    path == "/pack/mobile/manifest.json" -> MockResponse.Builder().body(manifestJson).build()
                    path.startsWith("/pack/files/") -> blobs[path.removePrefix("/pack/files/")]
                        ?.let { MockResponse.Builder().body(okio.Buffer().write(it)).build() }
                        ?: MockResponse.Builder().code(404).build()
                    else -> MockResponse.Builder().code(404).build()
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
        dir.deleteRecursively()
    }

    private fun sync(bundled: List<BundledMod> = emptyList()) = PackSync(
        dir,
        manifestUrl = server.url("/pack/mobile/manifest.json").toString(),
        fileUrl = { server.url("/pack/files/$it").toString() },
        bundled = bundled,
    )

    private fun runSync(): PackSync = sync().also { s ->
        runBlocking {
            val m = s.fetchManifest()
            s.apply(s.prepare(m))
        }
    }

    @Test
    fun fullCycle() {
        val a = "jar-a".toByteArray()
        val cfg = "cfg-default".toByteArray()
        setManifest(entry("mods/a.jar", a), entry("config/x.toml", cfg, "once"))
        File(dir, "mods").mkdirs()
        File(dir, "mods/stranger.jar").writeText("unknown")
        File(dir, "config").mkdirs()

        runSync()
        assertEquals("jar-a", File(dir, "mods/a.jar").readText())
        assertEquals("cfg-default", File(dir, "config/x.toml").readText())
        assertFalse(File(dir, "mods/stranger.jar").exists())
        assertEquals("unknown", File(dir, "mods-disabled/stranger.jar").readText())
        assertTrue(File(dir, ".launcher/state.json").isFile)
        assertTrue(dir.walkTopDown().none { it.name.endsWith(".part") })

        // player edits the config, a managed jar gets corrupted, pack drops nothing yet
        File(dir, "config/x.toml").writeText("player")
        File(dir, "mods/a.jar").writeText("tampered!")
        val requestsBefore = server.requestCount
        runSync()
        assertEquals("player", File(dir, "config/x.toml").readText())
        assertEquals("jar-a", File(dir, "mods/a.jar").readText())
        assertEquals(requestsBefore + 2, server.requestCount) // manifest + the one repaired jar

        // nothing to do: only the manifest is fetched
        val before = server.requestCount
        runSync()
        assertEquals(before + 1, server.requestCount)

        // the pack drops the jar: we installed it, so it goes; the player's own save stays
        File(dir, "saves").mkdirs()
        File(dir, "saves/world.dat").writeText("mine")
        setManifest(entry("config/x.toml", cfg, "once"))
        runSync()
        assertFalse(File(dir, "mods/a.jar").exists())
        assertEquals("mine", File(dir, "saves/world.dat").readText())
    }

    @Test
    fun bundledModStaysUntilThePackHasIt() {
        val touch = listOf(BundledMods.of("Touch-0.1.0.jar") { "from-apk".byteInputStream() })
        fun run(bundled: List<BundledMod>) = sync(bundled).let { s -> runBlocking { s.apply(s.prepare(s.fetchManifest())) } }
        setManifest(entry("mods/a.jar", "jar-a".toByteArray()))
        run(touch)
        assertEquals("from-apk", File(dir, "mods/Touch-0.1.0.jar").readText())
        assertEquals("jar-a", File(dir, "mods/a.jar").readText())

        // the pack got its own copy: it replaces the bundled one
        setManifest(entry("mods/a.jar", "jar-a".toByteArray()), entry("mods/Touch-0.2.0.jar", "from-pack".toByteArray()))
        run(touch)
        assertEquals("from-pack", File(dir, "mods/Touch-0.2.0.jar").readText())
        assertFalse(File(dir, "mods/Touch-0.1.0.jar").exists())

        // an ordinary build removes what a test build put there
        setManifest(entry("mods/a.jar", "jar-a".toByteArray()))
        run(emptyList())
        assertFalse(File(dir, "mods/Touch-0.2.0.jar").exists())
    }

    @Test
    fun progressReportsCurrentFileBasename() {
        setManifest(entry("mods/deep/a.jar", ByteArray(300_000) { 7 }))
        val s = sync()
        val seen = java.util.Collections.synchronizedList(ArrayList<String?>())
        runBlocking {
            val m = s.fetchManifest()
            val prepared = s.prepare(m)
            val job = launch(kotlinx.coroutines.Dispatchers.Unconfined) {
                s.progress.collect { if (it.stage == PackStage.DOWNLOADING) seen.add(it.currentFile) }
            }
            s.apply(prepared)
            job.cancel()
        }
        assertTrue("saw $seen", seen.contains("a.jar"))
        assertTrue(seen.none { it != null && it.contains('/') })
        assertEquals(null, s.progress.value.currentFile) // done: nothing active
    }

    @Test
    fun wrongContentIsRejectedAndLeavesNoFile() {
        val good = "expected".toByteArray()
        // the server answers with other bytes of the same length
        setManifest(entry("mods/a.jar", good, servedAs = null))
        blobs[b3(good)] = "EXPECTED".toByteArray()
        val s = sync()
        assertThrows(PackException::class.java) {
            runBlocking { s.apply(s.prepare(s.fetchManifest())) }
        }
        assertFalse(File(dir, "mods/a.jar").exists())
        assertTrue(dir.walkTopDown().none { it.name.endsWith(".part") })
    }

    @Test
    fun unsafeManifestIsRefusedBeforeAnyWrite() {
        setManifest(entry("../evil.jar", "x".toByteArray()))
        val s = sync()
        assertThrows(PackException::class.java) { runBlocking { s.prepare(s.fetchManifest()) } }
        assertFalse(File(dir.parentFile, "evil.jar").exists())
    }

    @Test
    fun progressReachesTotal() {
        val a = ByteArray(300_000) { (it % 251).toByte() }
        val b = ByteArray(200_000) { (it % 13).toByte() }
        setManifest(entry("mods/a.jar", a), entry("mods/b.jar", b))
        val s = runSync()
        val p = s.progress.value
        assertEquals(500_000, p.totalBytes)
        assertEquals(2, p.totalFiles)
    }
}
