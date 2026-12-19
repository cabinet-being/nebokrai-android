package org.nebokrai.launcher.pack

import com.google.gson.annotations.SerializedName

/** `{SITE}/pack/mobile/manifest.json`, see crates/manifest/src/lib.rs of the server monorepo. */
class Manifest(
    val format: Int = 0,
    val minecraft: String = "",
    val loader: String = "",
    @SerializedName("loader_version") val loaderVersion: String = "",
    val files: List<FileEntry> = emptyList(),
)

class FileEntry(
    val path: String = "",
    val size: Long = 0,
    val blake3: String = "",
    /** `managed` or `once`. */
    val policy: String = "managed",
) {
    val isOnce: Boolean get() = policy == "once"
}

class PackException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** `path -> [size, mtimeNs, blake3]` cache entry (state.json format from NEBOKRAI.md). */
class HashStamp(val size: Long, val mtimeNs: Long, val blake3: String)

/** What the file system looks like right now; the planner never touches the disk itself. */
interface PackFiles {
    fun exists(rel: String): Boolean

    /** BLAKE3 of the file (cached by size+mtime), null when missing. */
    fun blake3(rel: String): String?

    /** `*.jar` file names directly inside `mods/`. */
    fun modJars(): List<String>
}

class Plan(
    val downloads: List<FileEntry>,
    /** Paths we installed earlier that left the manifest (and still exist). */
    val removals: List<String>,
    /** Unknown jars in `mods/` that move to `mods-disabled/`. */
    val disable: List<String>,
    /** All manifest paths: the new `installed` set. */
    val wanted: Set<String>,
) {
    val downloadBytes: Long get() = downloads.sumOf { it.size }
}

object PackPlanner {
    /** Rejects absolute paths and `..` so a manifest cannot write outside the game dir. */
    fun isSafePath(rel: String): Boolean {
        if (rel.isEmpty() || rel.startsWith("/") || rel.startsWith("\\") || rel.contains('\u0000')) return false
        if (rel.contains('\\') || rel.contains(':')) return false
        return rel.split('/').none { it.isEmpty() || it == "." || it == ".." }
    }

    /** Installed NeoForge version vs. the manifest's `loader_version` (tolerates a `1.21.1-` style prefix). */
    fun sameLoader(installed: String?, wanted: String): Boolean =
        installed != null && (installed == wanted || installed.endsWith("-$wanted") || wanted.endsWith("-$installed"))

    fun plan(manifest: Manifest, installed: Set<String>, files: PackFiles): Plan {
        val wanted = LinkedHashSet<String>()
        val downloads = ArrayList<FileEntry>()
        for (f in manifest.files) {
            if (!isSafePath(f.path)) throw PackException("unsafe path in manifest: ${f.path}")
            if (f.blake3.length != 64 || !f.blake3.all { it in '0'..'9' || it in 'a'..'f' }) {
                throw PackException("bad hash for ${f.path}")
            }
            wanted += f.path
            val needs = if (f.isOnce) !files.exists(f.path) else files.blake3(f.path) != f.blake3
            if (needs) downloads += f
        }
        val removals = installed.filter { it !in wanted && isSafePath(it) && files.exists(it) }.sorted()
        val packJars = manifest.files.mapNotNull { it.path.removePrefix("mods/").takeIf { n -> n != it.path } }.toSet()
        val disable = files.modJars().filter { it !in packJars }.sorted()
        return Plan(downloads, removals, disable, wanted)
    }
}
