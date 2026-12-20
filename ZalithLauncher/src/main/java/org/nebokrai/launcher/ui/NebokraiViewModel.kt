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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.auth.GoogleLogin
import org.nebokrai.launcher.auth.GoogleOutcome
import org.nebokrai.launcher.auth.NebokraiAuthApi
import org.nebokrai.launcher.auth.NebokraiSession
import org.nebokrai.launcher.auth.NkAuthException
import org.nebokrai.launcher.game.GameSetup
import org.nebokrai.launcher.pack.PackException
import com.movtery.zalithlauncher.keepalive.TaskKeepAlive
import org.nebokrai.launcher.pack.PackStage
import org.nebokrai.launcher.pack.PackSync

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
        val sync = PackSync(GameSetup.gameDir())
        playState = PlayState.Working(PlayStage.MANIFEST)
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

    companion object {
        val NAME_RE = Regex("^[A-Za-z0-9_]{3,16}$")
    }
}
