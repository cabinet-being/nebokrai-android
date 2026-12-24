package org.nebokrai.launcher.pack

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.Blake3
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.executeCancellable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class PackStage { IDLE, MANIFEST, CHECKING, DOWNLOADING, CLEANING, DONE }

data class PackProgress(
    val stage: PackStage = PackStage.IDLE,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    val doneFiles: Int = 0,
    val totalFiles: Int = 0,
    /** Basename of the most recently started file that is still downloading, null when none. */
    val currentFile: String? = null,
)

/** Files being downloaded right now; [current] is the most recently started one still active. Thread-safe. */
class ActiveFiles {
    private val active = ArrayList<String>()

    fun start(path: String) = synchronized(active) { active.add(path); Unit }

    fun finish(path: String) = synchronized(active) { active.remove(path); Unit }

    /** Basename of the newest active file. */
    fun current(): String? = synchronized(active) { active.lastOrNull()?.substringAfterLast('/') }
}

/** The plan together with the state it was computed from, so [PackSync.apply] does not recompute it. */
class PreparedSync(val manifest: Manifest, val plan: Plan, internal val state: SyncState)

/** `.launcher/state.json`: paths we installed + the hash cache. Same shape as the PC launcher's. */
class SyncState(
    val installed: MutableSet<String> = linkedSetOf(),
    val hashes: MutableMap<String, HashStamp> = linkedMapOf(),
) {
    fun toJson(): String {
        val o = JsonObject()
        o.add("installed", JsonArray().also { a -> installed.sorted().forEach(a::add) })
        o.add("custom", JsonArray())
        val h = JsonObject()
        for ((k, v) in hashes.toSortedMap()) {
            h.add(k, JsonArray().also { it.add(v.size); it.add(v.mtimeNs); it.add(v.blake3) })
        }
        o.add("hashes", h)
        return Gson().toJson(o)
    }

    companion object {
        fun parse(text: String): SyncState = runCatching {
            val o = JsonParser.parseString(text).asJsonObject
            val s = SyncState()
            o.getAsJsonArray("installed")?.forEach { s.installed += it.asString }
            o.getAsJsonObject("hashes")?.entrySet()?.forEach { (k, v) ->
                val a = v.asJsonArray
                s.hashes[k] = HashStamp(a[0].asLong, a[1].asLong, a[2].asString)
            }
            s
        }.getOrElse { SyncState() }
    }
}

/**
 * Port of crates/launcher-core/src/sync.rs (Server mode) for the Android instance
 * `versions/Nebokrai` ([gameDir]). The planning itself is pure, see [PackPlanner].
 */
class PackSync(
    private val gameDir: File,
    private val client: OkHttpClient = defaultClient,
    private val manifestUrl: String = Nebokrai.MANIFEST_URL,
    private val fileUrl: (String) -> String = Nebokrai::fileUrl,
    private val parallelism: Int = 4,
    private val bundled: List<BundledMod> = emptyList(),
) {
    private val _progress = MutableStateFlow(PackProgress())
    val progress: StateFlow<PackProgress> = _progress.asStateFlow()

    private val stateFile get() = File(gameDir, STATE_FILE)

    suspend fun fetchManifest(): Manifest = withContext(Dispatchers.IO) {
        _progress.value = PackProgress(PackStage.MANIFEST)
        val text = httpGet(manifestUrl)
        val m = try {
            Gson().fromJson(text, Manifest::class.java)
        } catch (e: Exception) {
            throw PackException("bad manifest", e)
        }
        if (m == null || m.format != 1 || m.minecraft.isEmpty() || m.loaderVersion.isEmpty()) {
            throw PackException("unsupported manifest")
        }
        if (m.loader != "neoforge") throw PackException("unsupported loader ${m.loader}")
        val extra = BundledMods.missingFrom(m.files, bundled)
        if (extra.isEmpty()) m else Manifest(m.format, m.minecraft, m.loader, m.loaderVersion, m.files + extra.map { it.entry })
    }

    /** Hashes local files (cached) and decides what to download. */
    suspend fun prepare(manifest: Manifest): PreparedSync = withContext(Dispatchers.IO) {
        val state = if (stateFile.isFile) SyncState.parse(stateFile.readText()) else SyncState()
        val files = DiskFiles(gameDir, state)
        val total = manifest.files.size
        _progress.value = PackProgress(PackStage.CHECKING, totalFiles = total)
        // Warm the hash cache with progress; the planner then only reads it.
        manifest.files.forEachIndexed { i, f ->
            ensureActive()
            if (PackPlanner.isSafePath(f.path) && !f.isOnce) files.blake3(f.path)
            if (i % 8 == 0) _progress.value = PackProgress(PackStage.CHECKING, doneFiles = i, totalFiles = total)
        }
        val plan = PackPlanner.plan(manifest, state.installed, files)
        _progress.value = PackProgress(
            PackStage.CHECKING, doneFiles = total, totalFiles = total, totalBytes = plan.downloadBytes,
        )
        PreparedSync(manifest, plan, state)
    }

    /** Downloads, removes, disables, saves the state. Cancel by cancelling the calling coroutine. */
    suspend fun apply(prepared: PreparedSync) = withContext(Dispatchers.IO) {
        val plan = prepared.plan
        val state = prepared.state
        val totalBytes = plan.downloadBytes
        val doneBytes = AtomicLong(0)
        val doneFiles = java.util.concurrent.atomic.AtomicInteger(0)
        val active = ActiveFiles()
        fun report() {
            _progress.value = PackProgress(
                PackStage.DOWNLOADING, doneBytes.get().coerceAtMost(totalBytes), totalBytes,
                doneFiles.get(), plan.downloads.size, active.current(),
            )
        }
        report()

        val sem = Semaphore(parallelism)
        coroutineScope {
            plan.downloads.map { entry ->
                async {
                    sem.withPermit {
                        active.start(entry.path)
                        report()
                        try {
                            downloadOne(entry) { n -> doneBytes.addAndGet(n); report() }
                        } finally {
                            active.finish(entry.path)
                        }
                        doneFiles.incrementAndGet()
                        report()
                    }
                }
            }.awaitAll()
        }

        _progress.value = _progress.value.copy(stage = PackStage.CLEANING)
        for (old in plan.removals) {
            File(gameDir, old).delete()
            state.hashes.remove(old)
        }
        for (name in plan.disable) {
            moveAside(File(gameDir, "mods/$name"), File(gameDir, "mods-disabled"))
            state.hashes.remove("mods/$name")
        }
        state.installed.clear()
        state.installed.addAll(plan.wanted)
        for (entry in plan.downloads) {
            val f = File(gameDir, entry.path)
            stamp(f)?.let { (size, mtime) -> state.hashes[entry.path] = HashStamp(size, mtime, entry.blake3) }
        }
        state.hashes.keys.retainAll(state.installed)
        saveState(state)
        _progress.value = PackProgress(PackStage.DONE, totalBytes, totalBytes, plan.downloads.size, plan.downloads.size)
    }

    private fun saveState(state: SyncState) {
        stateFile.parentFile!!.mkdirs()
        val tmp = File(stateFile.path + ".tmp")
        tmp.writeText(state.toJson())
        Files.move(tmp.toPath(), stateFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private suspend fun downloadOne(entry: FileEntry, onBytes: (Long) -> Unit) {
        val dest = File(gameDir, entry.path)
        dest.parentFile!!.mkdirs()
        val part = File(dest.path + ".part")
        var lastError: Exception? = null
        for (attempt in 1..3) {
            var counted = 0L
            try {
                downloadAttempt(entry, part) { n -> counted += n; onBytes(n) }
                if (part.length() != entry.size) throw IOException("size mismatch for ${entry.path}")
                try {
                    Files.move(part.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    Files.move(part.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                return
            } catch (e: CancellationException) {
                part.delete()
                throw e
            } catch (e: Exception) {
                part.delete()
                onBytes(-counted) // this attempt's bytes do not count
                lastError = e
                currentCoroutineContext().ensureActive()
                if (e is HttpStatus && e.code in 400..499) break
                kotlinx.coroutines.delay(attempt * 800L)
            }
        }
        throw PackException("download failed: ${entry.path}", lastError)
    }

    private class HttpStatus(val code: Int) : IOException("HTTP $code")

    private suspend fun downloadAttempt(entry: FileEntry, part: File, onBytes: (Long) -> Unit) {
        val local = bundled.find { it.entry.path == entry.path && it.entry.blake3 == entry.blake3 }
        if (local != null) {
            local.open().use { copyVerified(it, entry, part, onBytes) }
            return
        }
        client.newCall(Request.Builder().url(fileUrl(entry.blake3)).build()).executeCancellable { res ->
            if (!res.isSuccessful) throw HttpStatus(res.code)
            res.body.byteStream().use { copyVerified(it, entry, part, onBytes) }
        }
    }

    private fun copyVerified(input: InputStream, entry: FileEntry, part: File, onBytes: (Long) -> Unit) {
        val hash = Blake3.initHash()
        val buf = ByteArray(64 * 1024)
        part.outputStream().use { out ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                hash.update(buf, 0, n)
                onBytes(n.toLong())
            }
        }
        val got = Hex.encodeHexString(hash.doFinalize(32))
        if (got != entry.blake3) throw IOException("hash mismatch for ${entry.path}")
    }

    private suspend fun httpGet(url: String): String {
        try {
            return client.newCall(Request.Builder().url(url).build()).executeCancellable { res ->
                if (!res.isSuccessful) throw PackException("HTTP ${res.code} for $url")
                res.body.string()
            }
        } catch (e: IOException) {
            throw PackException("network: ${e.message}", e)
        }
    }

    companion object {
        const val STATE_FILE = ".launcher/state.json"

        val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }

        fun stamp(f: File): Pair<Long, Long>? = try {
            val a = Files.readAttributes(f.toPath(), BasicFileAttributes::class.java)
            if (!a.isRegularFile) null else a.size() to a.lastModifiedTime().to(TimeUnit.NANOSECONDS)
        } catch (_: IOException) {
            null
        }

        fun moveAside(src: File, dir: File) {
            if (!src.exists()) return
            dir.mkdirs()
            var target = File(dir, src.name)
            var n = 1
            while (target.exists()) target = File(dir, "${src.name}.${n++}")
            Files.move(src.toPath(), target.toPath())
        }
    }
}

/** [PackFiles] over the real directory, with the size+mtime hash cache from [SyncState]. */
internal class DiskFiles(private val root: File, private val state: SyncState) : PackFiles {
    override fun exists(rel: String): Boolean = File(root, rel).exists()

    override fun blake3(rel: String): String? {
        val f = File(root, rel)
        val (size, mtime) = PackSync.stamp(f) ?: return null
        state.hashes[rel]?.let { if (it.size == size && it.mtimeNs == mtime) return it.blake3 }
        val h = Blake3.initHash()
        val buf = ByteArray(256 * 1024)
        f.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                h.update(buf, 0, n)
            }
        }
        val hex = Hex.encodeHexString(h.doFinalize(32))
        state.hashes[rel] = HashStamp(size, mtime, hex)
        return hex
    }

    override fun modJars(): List<String> =
        File(root, "mods").listFiles()?.filter { it.isFile && it.name.endsWith(".jar") }?.map { it.name } ?: emptyList()
}
