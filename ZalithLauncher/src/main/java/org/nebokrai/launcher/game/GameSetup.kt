package org.nebokrai.launcher.game

import android.content.Context
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.AndroidStringText
import org.nebokrai.launcher.ui.WorkDetails
import com.movtery.zalithlauncher.coroutine.TitledTask
import com.movtery.zalithlauncher.coroutine.TaskStage
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.addons.modloader.forgelike.neoforge.NeoForgeVersions
import com.movtery.zalithlauncher.game.download.game.GameDownloadInfo
import com.movtery.zalithlauncher.game.download.game.GameInstaller
import com.movtery.zalithlauncher.game.path.getGameHome
import com.movtery.zalithlauncher.game.path.getVersionsHome
import com.movtery.zalithlauncher.game.version.installed.SettingState
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionConfig
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.game.version.installed.getZalithVersionPath
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.utils.platform.getMaxMemoryForSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.pack.Manifest
import org.nebokrai.launcher.pack.PackException
import org.nebokrai.launcher.pack.PackPlanner
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class InstallSnapshot(
    val fraction: Float?,
    val details: WorkDetails?,
    /** Changes whenever something visible moves; fed to the stall timer. */
    val signature: Any? = null,
)

/** Makes sure upstream version `Nebokrai` exists with the manifest's Minecraft + NeoForge and our settings. */
object GameSetup {
    /** Rough size of vanilla + NeoForge, used only for the mobile-data warning. */
    const val INSTALL_ESTIMATE_BYTES = 400L * 1024 * 1024

    fun versionDir(): File = File(getVersionsHome(), Nebokrai.VERSION_NAME)

    /** The game directory (isolation on): `versions/Nebokrai/`. */
    fun gameDir(): File = versionDir()

    private fun versionJson(): File = File(versionDir(), "${Nebokrai.VERSION_NAME}.json")

    /** NeoForge version of the installed `Nebokrai`, null when absent. */
    fun installedLoader(): String? =
        VersionsManager.loadVersion(getGameHome(), Nebokrai.VERSION_NAME)
            ?.getVersionInfo()?.getLoader(ModLoader.NEOFORGE)?.version

    fun installedMinecraft(): String? =
        VersionsManager.loadVersion(getGameHome(), Nebokrai.VERSION_NAME)?.getVersionInfo()?.minecraftVersion

    fun needsInstall(manifest: Manifest): Boolean {
        if (!versionJson().isFile) return true
        return !PackPlanner.sameLoader(installedLoader(), manifest.loaderVersion) || installedMinecraft() != manifest.minecraft
    }

    /**
     * Installs (or reinstalls on a loader mismatch) through upstream [GameInstaller].
     * A reinstall removes only `Nebokrai.json` and the launcher config; mods, config and saves stay.
     * @param onUpdate polled twice a second: overall 0..1 and what the running upstream task is doing
     */
    suspend fun install(context: Context, manifest: Manifest, scope: CoroutineScope, onUpdate: (InstallSnapshot) -> Unit) {
        val list = NeoForgeVersions.fetchNeoForgeList(gameVersion = manifest.minecraft)
            ?: throw PackException("NeoForge list unavailable")
        val neoforge = list.firstOrNull { it.versionName == manifest.loaderVersion }
            ?: throw PackException("NeoForge ${manifest.loaderVersion} not found for ${manifest.minecraft}")

        val hadDir = versionDir().isDirectory
        withContext(Dispatchers.IO) {
            if (hadDir) {
                versionJson().delete()
                File(getZalithVersionPath(versionDir()), "version.config").delete()
            }
        }
        val installer = GameInstaller(
            context = context,
            info = GameDownloadInfo(manifest.minecraft, Nebokrai.VERSION_NAME, neoforge = neoforge),
            scope = scope,
        )
        val watcher = scope.launch {
            // Task progress/message/speed are separate flows of each task: poll them instead of the list flow.
            while (true) {
                onUpdate(snapshot(installer.tasksFlow.value))
                delay(500)
            }
        }
        try {
            suspendCancellableCoroutine { cont ->
                installer.installGame(
                    onInstalled = { if (cont.isActive) cont.resume(Unit) },
                    onError = { if (cont.isActive) cont.resumeWithException(it) },
                    onGameAlreadyInstalled = { if (cont.isActive) cont.resume(Unit) },
                )
                cont.invokeOnCancellation { installer.cancelInstall(clearTarget = !hadDir) }
            }
        } finally {
            watcher.cancel()
        }
    }

    /** The running task of the upstream install as shown on the home screen. */
    internal fun snapshot(tasks: List<TitledTask>): InstallSnapshot {
        val idx = tasks.indexOfFirst { it.task.stage.value == TaskStage.RUNNING }
        val fraction = overall(tasks)
        if (idx < 0) return InstallSnapshot(fraction, null, fraction)
        val t = tasks[idx]
        val title = t.title
        val processing = title is AndroidStringText.StringRes && title.key == R.string.download_game_install_base_install
        val own = t.task.progress.value.takeIf { it >= 0f }
        val message = t.task.message.value
        val speed = t.task.rateBytesPerSec.value?.takeIf { it > 0 }
        val details = WorkDetails(
            title = title, message = message, taskFraction = own,
            step = idx + 1, steps = tasks.size, speedBps = speed, processing = processing,
        )
        return InstallSnapshot(fraction, details, listOf(idx, own, message, t.task.rateBytesPerSec.value))
    }

    private fun overall(tasks: List<TitledTask>): Float? {
        if (tasks.isEmpty()) return null
        val sum = tasks.sumOf { t ->
            when (t.task.stage.value) {
                TaskStage.COMPLETED -> 1.0
                TaskStage.RUNNING -> t.task.progress.value.coerceIn(0f, 1f).toDouble()
                else -> 0.0
            }
        }
        return (sum / tasks.size).toFloat()
    }

    /** Applies our settings (renderer, RAM, server address, isolation) to `versions/Nebokrai` and returns it. */
    suspend fun configure(context: Context): Version = withContext(Dispatchers.IO) {
        val dir = versionDir()
        val cfg = VersionConfig.parseConfig(dir)
        cfg.isolationType = SettingState.ENABLE
        cfg.renderer = RendererSettings.renderer.getValue().ifEmpty { Nebokrai.DEFAULT_RENDERER }
        val ram = GameSettings.ramAllocation.getValue()
        cfg.ramAllocation = (ram ?: -1).let { if (it > 0) it.coerceAtMost(getMaxMemoryForSettings(context)) else it }
        cfg.serverIp = Nebokrai.SERVER
        cfg.save()
        VersionsManager.loadVersion(getGameHome(), Nebokrai.VERSION_NAME)
            ?: throw PackException("version ${Nebokrai.VERSION_NAME} is missing after install")
    }

    /** Selects the version in the upstream manager (the settings screens and the launch flow read it). */
    fun select() = VersionsManager.refresh("Nebokrai", Nebokrai.VERSION_NAME)
}
