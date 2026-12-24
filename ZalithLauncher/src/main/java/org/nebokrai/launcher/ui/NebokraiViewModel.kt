package org.nebokrai.launcher.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.os.SystemClock
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.delay
import org.nebokrai.launcher.SpeedMeter
import org.nebokrai.launcher.StallTimer
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.auth.GoogleLogin
import org.nebokrai.launcher.auth.GoogleOutcome
import org.nebokrai.launcher.auth.NebokraiAuthApi
import org.nebokrai.launcher.auth.NebokraiSession
import org.nebokrai.launcher.auth.NkAuthException
import org.nebokrai.launcher.game.GameSetup
import org.nebokrai.launcher.pack.BundledMods
import org.nebokrai.launcher.pack.PackException
import com.movtery.zalithlauncher.keepalive.TaskKeepAlive
import org.nebokrai.launcher.pack.PackStage
import org.nebokrai.launcher.pack.PackSync
import org.nebokrai.launcher.update.SelfUpdater
import org.nebokrai.launcher.update.UpdateException
import org.nebokrai.launcher.update.UpdateInfo
import org.nebokrai.launcher.update.UpdatePrefs
import org.nebokrai.launcher.update.isNewer
import java.io.File

/** Set from MainActivity: true while the upstream launch flow or one of its dialogs is on screen. */
object NebokraiLaunch {
    val active = MutableStateFlow(false)
}

enum class PlayStage { MANIFEST, CHECKING, DOWNLOAD, INSTALL, LAUNCH }

sealed interface PlayState {
    data object Idle : PlayState
    data class Working(
        val stage: PlayStage,
        /** 0..1 or null (indeterminate). */
        val fraction: Float? = null,
        val doneBytes: Long = 0,
        val totalBytes: Long = 0,
        val doneFiles: Int = 0,
        val totalFiles: Int = 0,
        /** What exactly is going on right now (install and download stages), null for the others. */
        val details: WorkDetails? = null,
    ) : PlayState

    data class AskMobileData(val bytes: Long) : PlayState
    data class Failed(val code: String, val detail: String? = null) : PlayState
}

/** The live "what is downloading now" block of the home screen. */
data class WorkDetails(
    /** Install: title of the running upstream task (localized by upstream). */
    val title: AndroidStringText? = null,
    /** Install: that task's message (file counts, current step...). */
    val message: AndroidStringText? = null,
    /** Install: that task's own 0..1, null when indeterminate. */
    val taskFraction: Float? = null,
    val step: Int = 0,
    val steps: Int = 0,
    val speedBps: Long? = null,
    /** NeoForge processor step: CPU work in a separate JVM, no traffic expected. */
    val processing: Boolean = false,
    /** Pack sync: basename of the file being downloaded. */
    val currentFile: String? = null,
    /** Seconds without any change once above the threshold, else null. */
    val stalledSec: Int? = null,
)

/** Self-update of the launcher APK, shown as a banner on the home screen. */
sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateState
    /** The APK is downloaded but Android does not let us install packages yet. */
    data class NeedPermission(val info: UpdateInfo, val file: File) : UpdateState
    /** The system installer was opened; if the user comes back (or cancels) they can open it again. */
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    /** [reason]: `download`, `checksum` or `install`. */
    data class Failed(val info: UpdateInfo, val reason: String) : UpdateState
}

/** Result of the manual «check for updates» button in settings. */
enum class ManualCheck { IDLE, CHECKING, UP_TO_DATE, UNREACHABLE, FOUND }

sealed interface LoginView {
    data object Form : LoginView
    data object GoogleWait : LoginView
    data class Name(val ticket: String, val email: String, val link: Boolean) : LoginView
}

/** Activity-scoped: the sign-in and the play pipeline survive navigation between our screens. */
class NebokraiViewModel : ViewModel() {
    private val api = NebokraiAuthApi()

    // ---- login ----
    val googleAvailable: StateFlow<Boolean?> get() = _google
    private val _google = MutableStateFlow<Boolean?>(null)

    var loginView by mutableStateOf<LoginView>(LoginView.Form)
        private set
    var loginBusy by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)

    private var loginJob: Job? = null

    fun loadGoogleAvailability() {
        if (_google.value != null) return
        viewModelScope.launch { _google.value = api.googleAvailable() ?: false }
    }

    fun clearLoginError() {
        loginError = null
    }

    fun passwordLogin(username: String, password: String) {
        if (username.isBlank() || password.isEmpty()) {
            loginError = "fill_in"
            return
        }
        runLogin { NebokraiSession.signIn(api.passwordLogin(username.trim(), password)) }
    }

    fun startGoogle(context: Context) {
        loginError = null
        loginView = LoginView.GoogleWait
        loginJob?.cancel()
        loginJob = viewModelScope.launch {
            try {
                when (val r = GoogleLogin.run(context, api)) {
                    is GoogleOutcome.Signed -> {
                        NebokraiSession.signIn(r.session)
                        loginView = LoginView.Form
                    }
                    is GoogleOutcome.NeedsName -> {
                        nameSuggestion = r.suggested
                        loginView = LoginView.Name(r.ticket, r.email, link = false)
                    }
                }
            } catch (e: CancellationException) {
                loginView = LoginView.Form
                throw e
            } catch (e: NkAuthException) {
                loginView = LoginView.Form
                loginError = e.code
            } catch (e: Exception) {
                Logger.error("Nebokrai", "Google sign-in failed", e)
                loginView = LoginView.Form
                loginError = "oauth:provider"
            }
        }
    }

    var nameSuggestion by mutableStateOf("")
        private set

    fun toggleLink() {
        (loginView as? LoginView.Name)?.let { loginView = it.copy(link = !it.link); loginError = null }
    }

    fun completeGoogle(username: String, password: String) {
        val v = loginView as? LoginView.Name ?: return
        if (!NAME_RE.matches(username)) {
            loginError = "bad_name"
            return
        }
        if (v.link && password.isEmpty()) {
            loginError = "fill_in"
            return
        }
        runLogin(onError = { code -> if (code == "oauth:ticket_expired") loginView = LoginView.Form }) {
            NebokraiSession.signIn(api.googleComplete(v.ticket, username, if (v.link) password else null))
            loginView = LoginView.Form
        }
    }

    /** Cancels the Google wait or the name step and returns to the form. */
    fun cancelGoogle() {
        loginJob?.cancel()
        loginView = LoginView.Form
        loginError = null
    }

    private fun runLogin(onError: (String) -> Unit = {}, block: suspend () -> Unit) {
        if (loginBusy) return
        loginBusy = true
        loginError = null
        loginJob = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: NkAuthException) {
                loginError = e.code
                onError(e.code)
            } catch (e: Exception) {
                Logger.error("Nebokrai", "Sign-in failed", e)
                loginError = "auth:unreachable"
            } finally {
                loginBusy = false
            }
        }
    }

    fun signOut() {
        playJob?.cancel()
        playState = PlayState.Idle
        viewModelScope.launch { NebokraiSession.signOut(api) }
    }

    // ---- play ----
    var playState by mutableStateOf<PlayState>(PlayState.Idle)
        private set
    private var playJob: Job? = null
    private var mobileDataAllowed = false
    private val stall = StallTimer()
    private val speed = SpeedMeter()

    private fun nowMs() = SystemClock.elapsedRealtime()

    /** Adds the up-to-date stall time (and, for the pack download, the moving-average speed) to [w]. */
    private fun refreshed(w: PlayState.Working): PlayState.Working {
        val d = w.details ?: return w
        val now = nowMs()
        return w.copy(
            details = d.copy(
                stalledSec = stall.stalledSeconds(now),
                speedBps = if (w.stage == PlayStage.DOWNLOAD) speed.bytesPerSecond(now) else d.speedBps,
            ),
        )
    }

    /** Once a second: a stall or a decaying speed must show up even when no progress event arrives. */
    private fun startTicker(): Job = viewModelScope.launch {
        while (true) {
            delay(1000)
            (playState as? PlayState.Working)?.let { w ->
                val r = refreshed(w)
                if (r != w) playState = r
            }
        }
    }
    val isWorking: Boolean get() = playState is PlayState.Working

    fun cancelPlay() {
        playJob?.cancel()
        playState = PlayState.Idle
    }

    fun dismissPlayError() {
        if (playState is PlayState.Failed) playState = PlayState.Idle
    }

    fun denyMobileData() {
        playState = PlayState.Idle
    }

    fun allowMobileData(context: Context, events: EventViewModel) {
        mobileDataAllowed = true
        play(context, events)
    }

    /** sync -> install -> configure -> upstream launch. */
    fun play(context: Context, events: EventViewModel) {
        if (playJob?.isActive == true) return
        val app = context.applicationContext
        playJob = viewModelScope.launch {
            // NEBOKRAI: hold upstream's foreground keep-alive service for the whole pipeline (sync included),
            // so downloads go on with the app in the background; GameInstaller alone only covered the install.
            TaskKeepAlive.acquire()
            val ticker = startTicker()
            try {
                runPlay(context, app, events)
            } catch (e: CancellationException) {
                playState = PlayState.Idle
                throw e
            } catch (e: PackException) {
                Logger.error("Nebokrai", "Pack sync failed", e)
                playState = PlayState.Failed("pack", e.message)
            } catch (e: Exception) {
                Logger.error("Nebokrai", "Play failed", e)
                playState = PlayState.Failed("install", e.message)
            } finally {
                ticker.cancel()
                TaskKeepAlive.release()
            }
        }
    }

    private suspend fun runPlay(context: Context, app: Context, events: EventViewModel) {
        playState = PlayState.Working(PlayStage.MANIFEST)
        val bundled = withContext(Dispatchers.IO) { BundledMods.load(app) }
        val sync = PackSync(GameSetup.gameDir(), bundled = bundled)
        val manifest = sync.fetchManifest()

        val needInstall = GameSetup.needsInstall(manifest)
        playState = PlayState.Working(PlayStage.CHECKING)
        val watcher = viewModelScope.launch {
            sync.progress.collect { p ->
                if (p.stage == PackStage.CHECKING) {
                    playState = PlayState.Working(
                        PlayStage.CHECKING,
                        fraction = if (p.totalFiles > 0) p.doneFiles.toFloat() / p.totalFiles else null,
                        doneFiles = p.doneFiles, totalFiles = p.totalFiles,
                    )
                }
            }
        }
        val prepared = try {
            sync.prepare(manifest)
        } finally {
            watcher.cancel()
        }

        val total = prepared.plan.downloadBytes + if (needInstall) GameSetup.INSTALL_ESTIMATE_BYTES else 0
        if (!mobileDataAllowed && total > Nebokrai.MOBILE_DATA_WARN_BYTES && isMetered(app)) {
            playState = PlayState.AskMobileData(total)
            return
        }

        if (needInstall) {
            playState = PlayState.Working(PlayStage.INSTALL)
            stall.reset(nowMs())
            GameSetup.install(context, manifest, viewModelScope) { snap ->
                stall.touch(nowMs(), snap.signature)
                playState = refreshed(PlayState.Working(PlayStage.INSTALL, fraction = snap.fraction, details = snap.details))
            }
        }

        stall.reset(nowMs())
        speed.reset()
        val dl = viewModelScope.launch {
            sync.progress.collect { p ->
                if (p.stage == PackStage.DOWNLOADING || p.stage == PackStage.CLEANING) {
                    val now = nowMs()
                    speed.record(now, p.doneBytes)
                    stall.touch(now, listOf(p.doneBytes, p.doneFiles, p.currentFile))
                    playState = refreshed(PlayState.Working(
                        PlayStage.DOWNLOAD,
                        fraction = if (p.totalBytes > 0) p.doneBytes.toFloat() / p.totalBytes else null,
                        p.doneBytes, p.totalBytes, p.doneFiles, p.totalFiles,
                        details = WorkDetails(currentFile = p.currentFile),
                    ))
                }
            }
        }
        try {
            sync.apply(prepared)
        } finally {
            dl.cancel()
        }

        playState = PlayState.Working(PlayStage.LAUNCH)
        val version = GameSetup.configure(context)
        GameSetup.select()
        mobileDataAllowed = false
        handOver(events, version)
    }

    private suspend fun handOver(events: EventViewModel, version: com.movtery.zalithlauncher.game.version.installed.Version) {
        NebokraiLaunch.active.value = false
        events.sendEvent(EventViewModel.Event.Launch.Game(version))
        // Upstream shows its own task dialog; wait for it to appear and to go away again (cancel/failure).
        val started = withTimeoutOrNull(15_000) { NebokraiLaunch.active.first { it } } != null
        if (started) NebokraiLaunch.active.first { !it }
        playState = PlayState.Idle
    }

    private fun isMetered(context: Context): Boolean =
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)?.isActiveNetworkMetered == true

    // ---- self-update ----
    var updateState by mutableStateOf<UpdateState>(UpdateState.None)
        private set
    /** The banner is hidden for this session (a running download still shows). */
    var updateDismissed by mutableStateOf(false)
        private set
    var manualCheck by mutableStateOf(ManualCheck.IDLE)
        private set
    private var updateChecked = false
    private var updateJob: Job? = null

    val updatesBusy: Boolean get() = isWorking || updateState is UpdateState.Downloading

    /** Once per process (and again after the test channel was switched); silent when offline. */
    fun checkForUpdate(context: Context) {
        if (updateChecked) return
        updateChecked = true
        val app = context.applicationContext
        viewModelScope.launch { runCatching { lookForUpdate(app) } }
    }

    /** @return the newer version found, null if there is none or the server is unreachable. */
    private suspend fun lookForUpdate(app: Context): UpdateInfo? {
        val info = SelfUpdater.fetch(UpdatePrefs.isTestChannel(app)) ?: return null
        if (!isNewer(info, SelfUpdater.currentVersionCode)) return null
        if (updateState is UpdateState.None || updateState is UpdateState.Available) {
            updateState = UpdateState.Available(info)
        }
        return info
    }

    /** Settings button: always asks the server, un-hides the banner if something is found. */
    fun checkUpdateNow(context: Context) {
        if (manualCheck == ManualCheck.CHECKING) return
        val app = context.applicationContext
        updateChecked = true
        manualCheck = ManualCheck.CHECKING
        viewModelScope.launch {
            val reachable = SelfUpdater.fetch(UpdatePrefs.isTestChannel(app))
            manualCheck = when {
                reachable == null -> ManualCheck.UNREACHABLE
                isNewer(reachable, SelfUpdater.currentVersionCode) -> {
                    lookForUpdate(app)
                    updateDismissed = false
                    ManualCheck.FOUND
                }
                else -> ManualCheck.UP_TO_DATE
            }
        }
    }

    fun clearManualCheck() {
        if (manualCheck != ManualCheck.CHECKING) manualCheck = ManualCheck.IDLE
    }

    fun testChannel(context: Context): Boolean = UpdatePrefs.isTestChannel(context)

    /** Hidden switch: the other channel is read on the next home visit. */
    fun toggleTestChannel(context: Context): Boolean {
        val on = !UpdatePrefs.isTestChannel(context)
        UpdatePrefs.setTestChannel(context, on)
        updateJob?.cancel()
        updateState = UpdateState.None
        updateDismissed = false
        updateChecked = false
        manualCheck = ManualCheck.IDLE
        return on
    }

    fun dismissUpdate() {
        updateDismissed = true
    }

    /** Download (or reuse the file already in the cache) and open the installer. */
    fun startUpdate(context: Context) {
        if (updatesBusy) return
        val info = when (val s = updateState) {
            is UpdateState.Available -> s.info
            is UpdateState.Failed -> s.info
            is UpdateState.Ready -> s.info
            is UpdateState.NeedPermission -> s.info
            else -> return
        }
        val app = context.applicationContext
        updateJob = viewModelScope.launch {
            updateState = UpdateState.Downloading(info, 0, info.size)
            try {
                val file = SelfUpdater.download(app, info) { done, total ->
                    updateState = UpdateState.Downloading(info, done, total)
                }
                installOrAsk(app, info, file)
            } catch (e: CancellationException) {
                updateState = UpdateState.Available(info)
                throw e
            } catch (e: UpdateException) {
                Logger.error("Nebokrai", "Update download failed", e)
                updateState = UpdateState.Failed(info, if (e.checksum) "checksum" else "download")
            } catch (e: Exception) {
                Logger.error("Nebokrai", "Update failed", e)
                updateState = UpdateState.Failed(info, "download")
            }
        }
    }

    fun cancelUpdateDownload() {
        updateJob?.cancel()
    }

    /** «Install» after the installer was left: no new download. */
    fun installAgain(context: Context) {
        if (isWorking) return
        val s = updateState
        val (info, file) = when (s) {
            is UpdateState.Ready -> s.info to s.file
            is UpdateState.NeedPermission -> s.info to s.file
            else -> return
        }
        installOrAsk(context.applicationContext, info, file)
    }

    private fun installOrAsk(app: Context, info: UpdateInfo, file: File) {
        if (!SelfUpdater.canInstall(app)) {
            updateState = UpdateState.NeedPermission(info, file)
            return
        }
        updateState = try {
            SelfUpdater.install(app, file)
            UpdateState.Ready(info, file)
        } catch (e: Exception) {
            Logger.error("Nebokrai", "Cannot open the installer", e)
            UpdateState.Failed(info, "install")
        }
    }

    /** The user declined the permission dialog. */
    fun declinePermission() {
        (updateState as? UpdateState.NeedPermission)?.let { updateState = UpdateState.Ready(it.info, it.file) }
    }

    /** Back from the system settings screen: carry on if the permission was granted. */
    fun onResume(context: Context) {
        if (updateState is UpdateState.NeedPermission && !isWorking && SelfUpdater.canInstall(context)) {
            installAgain(context)
        }
    }

    companion object {
        val NAME_RE = Regex("^[A-Za-z0-9_]{3,16}$")
    }
}
