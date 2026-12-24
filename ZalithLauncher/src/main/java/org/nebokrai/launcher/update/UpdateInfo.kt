package org.nebokrai.launcher.update

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.security.MessageDigest

/** Answer of `/downloads/nebokrai-android.json`. Pure Kotlin so that it can be unit-tested on the JVM. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    /** Absolute http(s) URL of the APK (a relative one is already resolved against the site). */
    val url: String,
    /** 64 lowercase hex characters. */
    val sha256: String,
    val size: Long,
    /** Language code -> release notes. */
    val notes: Map<String, String>,
) {
    /** Notes in [lang], else English, else Ukrainian, else any; null when all are blank. */
    fun notesFor(lang: String): String? {
        for (key in listOf(lang, "en", "uk")) {
            notes[key]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return notes.values.firstNotNullOfOrNull { it.trim().takeIf { s -> s.isNotEmpty() } }
    }
}

object UpdateJson {
    private val SHA_RE = Regex("^[0-9a-fA-F]{64}$")

    /** Null (never an exception) when the text is not a valid update description. */
    fun parse(text: String, site: String): UpdateInfo? = try {
        val o = JsonParser.parseString(text).takeIf { it.isJsonObject }?.asJsonObject
        o?.let { build(it, site) }
    } catch (e: Exception) {
        null
    }

    private fun build(o: JsonObject, site: String): UpdateInfo? {
        val code = o.get("versionCode")?.takeIf { it.isJsonPrimitive }?.asInt ?: return null
        if (code <= 0) return null
        val name = o.get("versionName")?.takeIf { it.isJsonPrimitive }?.asString?.trim() ?: return null
        if (name.isEmpty()) return null
        val sha = o.get("sha256")?.takeIf { it.isJsonPrimitive }?.asString?.trim() ?: return null
        if (!SHA_RE.matches(sha)) return null
        val size = o.get("size")?.takeIf { it.isJsonPrimitive }?.asLong ?: return null
        if (size <= 0) return null
        val rawUrl = o.get("url")?.takeIf { it.isJsonPrimitive }?.asString?.trim() ?: return null
        val url = resolveUrl(rawUrl, site) ?: return null
        val notes = LinkedHashMap<String, String>()
        o.get("notes")?.takeIf { it.isJsonObject }?.asJsonObject?.entrySet()?.forEach { (k, v) ->
            if (v.isJsonPrimitive) notes[k] = v.asString
        }
        return UpdateInfo(code, name, url, sha.lowercase(), size, notes)
    }

    private fun resolveUrl(raw: String, site: String): String? = when {
        raw.isEmpty() -> null
        raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
        raw.contains("://") || raw.startsWith("//") -> null
        else -> site.trimEnd('/') + "/" + raw.trimStart('/')
    }
}

fun isNewer(remote: UpdateInfo, currentCode: Int): Boolean = remote.versionCode > currentCode

/** SHA-256 of a file as 64 lowercase hex characters; streams, so a big APK does not fill the heap. */
fun sha256Hex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    file.inputStream().use { input ->
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}
