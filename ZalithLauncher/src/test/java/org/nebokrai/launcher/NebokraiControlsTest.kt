package org.nebokrai.launcher

import com.movtery.layer_controller.event.ClickEvent
import com.movtery.layer_controller.layout.loadLayoutFromFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.nebokrai.launcher.controls.NebokraiControls
import org.nebokrai.launcher.controls.NebokraiControls.installInto
import java.io.File

class NebokraiControlsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val ours = "ours-1".toByteArray()
    private val stock = "stock".toByteArray()
    private val layout get() = File(tmp.root, NebokraiControls.FILE_NAME)

    @Test
    fun freshInstallSelectsOurs() {
        assertTrue(installInto(tmp.root, ours, stock, ""))
        assertEquals("ours-1", layout.readText())
        assertFalse(installInto(tmp.root, ours, stock, NebokraiControls.FILE_NAME))
    }

    @Test
    fun untouchedStockIsReplacedAsSelection() {
        File(tmp.root, "a.json").writeBytes(stock)
        assertTrue(installInto(tmp.root, ours, stock, "a.json"))
        assertTrue(File(tmp.root, "a.json").exists())
    }

    @Test
    fun playersOwnLayoutStaysSelected() {
        File(tmp.root, "a.json").writeText("edited")
        assertFalse(installInto(tmp.root, ours, stock, "a.json"))
        assertTrue(layout.exists())
        assertEquals("edited", File(tmp.root, "a.json").readText())
    }

    @Test
    fun updateReplacesOnlyUntouchedCopy() {
        installInto(tmp.root, ours, stock, "")
        installInto(tmp.root, "ours-2".toByteArray(), stock, NebokraiControls.FILE_NAME)
        assertEquals("ours-2", layout.readText())
        layout.writeText("edited")
        installInto(tmp.root, "ours-3".toByteArray(), stock, NebokraiControls.FILE_NAME)
        assertEquals("edited", layout.readText())
        layout.delete()
        installInto(tmp.root, "ours-3".toByteArray(), stock, "")
        assertFalse(layout.exists())
    }

    /** The bundled file must be readable by the launcher's own parser and its layer switches must point somewhere. */
    @Test
    fun bundledLayoutParses() {
        val parsed = loadLayoutFromFile(File("src/main/assets/nebokrai_layout.json"))
        val ids = parsed.layers.map { it.uuid }.toSet()
        val events = parsed.layers.flatMap { it.normalButtons }.flatMap { it.clickEvents }
        assertTrue(events.filter { it.isAboutLayers() }.all { it.key in ids })
        val keys = events.filter { it.type == ClickEvent.Type.Key }.map { it.key }
        for (k in listOf("R", "UP", "DOWN", "M", "K", "B", "V")) assertTrue(k, "GLFW_KEY_$k" in keys)
    }
}
