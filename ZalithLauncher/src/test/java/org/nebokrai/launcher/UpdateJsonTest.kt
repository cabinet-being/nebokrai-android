package org.nebokrai.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nebokrai.launcher.update.UpdateInfo
import org.nebokrai.launcher.update.UpdateJson
import org.nebokrai.launcher.update.isNewer
import org.nebokrai.launcher.update.sha256Hex
import java.io.File

class UpdateJsonTest {
    private val site = "https://nebokrai.org"
    private val sha = "ab".repeat(32)

    private fun json(
        code: String = "4", name: String = "\"1.0.3\"", url: String = "\"https://nebokrai.org/downloads/a.apk\"",
        sha256: String = "\"$sha\"", size: String = "123456", notes: String = "{\"uk\":\"Нове\",\"en\":\"New\"}",
    ) = """{"versionCode":$code,"versionName":$name,"url":$url,"sha256":$sha256,"size":$size,"notes":$notes,"extra":1}"""

    @Test
    fun parsesValid() {
        val i = UpdateJson.parse(json(), site)!!
        assertEquals(4, i.versionCode)
        assertEquals("1.0.3", i.versionName)
        assertEquals("https://nebokrai.org/downloads/a.apk", i.url)
        assertEquals(sha, i.sha256)
        assertEquals(123456L, i.size)
        assertEquals("New", i.notes["en"])
    }

    @Test
    fun resolvesRelativeUrl() {
        assertEquals("https://nebokrai.org/downloads/x.apk", UpdateJson.parse(json(url = "\"/downloads/x.apk\""), site)!!.url)
        assertEquals("https://nebokrai.org/downloads/x.apk", UpdateJson.parse(json(url = "\"/downloads/x.apk\""), "$site/")!!.url)
    }

    @Test
    fun notesAreOptional() {
        val i = UpdateJson.parse("""{"versionCode":4,"versionName":"1","url":"/a.apk","sha256":"$sha","size":1}""", site)
        assertNotNull(i)
        assertNull(i!!.notesFor("uk"))
    }

    @Test
    fun invalidFieldsGiveNull() {
        assertNull(UpdateJson.parse(json(code = "0"), site))
        assertNull(UpdateJson.parse(json(code = "-3"), site))
        assertNull(UpdateJson.parse(json(code = "\"x\""), site))
        assertNull(UpdateJson.parse(json(name = "\"  \""), site))
        assertNull(UpdateJson.parse(json(sha256 = "\"abc\""), site))
        assertNull(UpdateJson.parse(json(sha256 = "\"${"g".repeat(64)}\""), site))
        assertNull(UpdateJson.parse(json(size = "0"), site))
        assertNull(UpdateJson.parse(json(url = "\"ftp://x/a.apk\""), site))
        assertNull(UpdateJson.parse(json(url = "\"\""), site))
        assertNull(UpdateJson.parse("""{"versionCode":4}""", site))
    }

    @Test
    fun garbageGivesNull() {
        assertNull(UpdateJson.parse("not json at all", site))
        assertNull(UpdateJson.parse("", site))
        assertNull(UpdateJson.parse("[1,2]", site))
        assertNull(UpdateJson.parse("null", site))
    }

    @Test
    fun uppercaseShaIsNormalised() {
        assertEquals(sha, UpdateJson.parse(json(sha256 = "\"${sha.uppercase()}\""), site)!!.sha256)
    }

    @Test
    fun newerComparesCodes() {
        val i = UpdateInfo(4, "1.0.3", "https://x/a.apk", sha, 1, emptyMap())
        assertTrue(isNewer(i, 3))
        assertFalse(isNewer(i, 4))
        assertFalse(isNewer(i, 5))
    }

    @Test
    fun notesFallback() {
        fun info(vararg n: Pair<String, String>) = UpdateInfo(1, "1", "https://x/a.apk", sha, 1, mapOf(*n))
        assertEquals("Ru", info("ru" to "Ru", "en" to "En", "uk" to "Uk").notesFor("ru"))
        assertEquals("En", info("en" to "En", "uk" to "Uk").notesFor("ru"))
        assertEquals("Uk", info("uk" to "Uk").notesFor("ru"))
        assertEquals("De", info("de" to "De").notesFor("ru"))
        assertEquals("En", info("ru" to "  ", "en" to "En").notesFor("ru"))
        assertNull(info("ru" to " ", "en" to "").notesFor("ru"))
        assertNull(info().notesFor("uk"))
    }

    @Test
    fun sha256OfFile() {
        val f = File.createTempFile("sha", ".bin")
        try {
            f.writeText("abc")
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex(f))
        } finally {
            f.delete()
        }
    }
}
