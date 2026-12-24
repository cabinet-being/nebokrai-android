package org.nebokrai.launcher.controls

import android.content.Context
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.ControlSettings
import com.movtery.zalithlauncher.setting.enums.MouseControlMode
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.security.MessageDigest

/** Installs our touch layout (buttons for Cobblemon and the server's mods) next to the player's own layouts. */
object NebokraiControls {
    const val FILE_NAME = "nebokrai.json"
    internal const val MARKER_NAME = ".nebokrai-layout.sha256"
    /** Layout for the game with the TouchController mod, which draws its own buttons: only "close" and the keyboard. */
    const val TOUCH_FILE_NAME = "nebokrai-touch.json"
    internal const val TOUCH_MARKER_NAME = ".nebokrai-touch-layout.sha256"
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
     * Runs before every launch, when the mods are known. The first time TouchController is there, a player on our
     * layout gets the small one, and windows are tapped directly instead of through a cursor. Later choices of the
     * player stay. Without the mod the small layout would leave the game with no buttons, so ours comes back.
     * @return true when the selected layout changed
     */
    @Synchronized
    fun onGameMods(context: Context, touchController: Boolean): Boolean {
        try {
            val selected = ControlSettings.controlLayout.getValue()
            if (!touchController) {
                if (selected != TOUCH_FILE_NAME) return false
                ControlSettings.controlLayout.save(FILE_NAME)
                return true
            }
            val ours = context.assets.open("nebokrai_layout.json").use { it.readBytes() }
            val touch = context.assets.open("nebokrai_touch_layout.json").use { it.readBytes() }
            val first = !File(PathManager.DIR_CONTROL_LAYOUTS, TOUCH_MARKER_NAME).isFile
            val select = installInto(PathManager.DIR_CONTROL_LAYOUTS, touch, ours, selected, TOUCH_FILE_NAME, TOUCH_MARKER_NAME)
            if (first) ControlSettings.mouseControlMode.save(MouseControlMode.CLICK)
            if (select) ControlSettings.controlLayout.save(TOUCH_FILE_NAME)
            return select
        } catch (e: Exception) {
            Logger.warning(TAG, "Failed to install the TouchController layout", e)
            return false
        }
    }

    /**
     * Writes or updates [name] in [dir]. A copy the player edited or deleted is left alone.
     * @return true when our layout should become the selected one: it is new here, and the player has either
     * no valid selection or the untouched [stock] one. A layout the player made stays selected.
     */
    internal fun installInto(
        dir: File,
        ours: ByteArray,
        stock: ByteArray,
        selected: String,
        name: String = FILE_NAME,
        markerName: String = MARKER_NAME
    ): Boolean {
        val file = File(dir, name)
        val marker = File(dir, markerName)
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
