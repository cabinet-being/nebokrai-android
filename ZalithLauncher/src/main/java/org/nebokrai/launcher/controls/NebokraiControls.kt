package org.nebokrai.launcher.controls

import android.content.Context
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.ControlSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.security.MessageDigest

/** Installs our touch layout (buttons for Cobblemon and the server's mods) next to the player's own layouts. */
object NebokraiControls {
    const val FILE_NAME = "nebokrai.json"
    internal const val MARKER_NAME = ".nebokrai-layout.sha256"
    private const val TAG = "NebokraiControls"

    /** Runs on every activity resume; cheap when there is nothing to do. */
    @Synchronized
    fun install(context: Context) {
        try {
            val ours = context.assets.open("nebokrai_layout.json").use { it.readBytes() }
            val stock = context.assets.open("default_layout.json").use { it.readBytes() }
            val selected = ControlSettings.controlLayout.getValue()
            if (installInto(PathManager.DIR_CONTROL_LAYOUTS, ours, stock, selected)) {
                ControlSettings.controlLayout.save(FILE_NAME)
            }
        } catch (e: Exception) {
            Logger.warning(TAG, "Failed to install the Nebokrai control layout", e)
        }
    }

    /**
     * Writes or updates [FILE_NAME] in [dir]. A copy the player edited or deleted is left alone.
     * @return true when our layout should become the selected one: it is new here, and the player has either
     * no valid selection or the untouched upstream default. A layout the player made stays selected.
     */
    internal fun installInto(dir: File, ours: ByteArray, stock: ByteArray, selected: String): Boolean {
        val file = File(dir, FILE_NAME)
        val marker = File(dir, MARKER_NAME)
        val installed = if (marker.isFile) marker.readText().trim() else null
        val hash = sha256(ours)

        if (installed != null) {
            if (installed != hash && file.isFile && sha256(file.readBytes()) == installed) {
                write(file, ours)
                marker.writeText(hash)
            }
            return false
        }

        dir.mkdirs()
        write(file, ours)
        marker.writeText(hash)
        val current = File(dir, selected)
        return selected.isEmpty() || !current.isFile || current.readBytes().contentEquals(stock)
    }

    private fun write(file: File, bytes: ByteArray) {
        val part = File(file.path + ".part")
        part.writeBytes(bytes)
        if (!part.renameTo(file)) {
            file.writeBytes(bytes)
            part.delete()
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
