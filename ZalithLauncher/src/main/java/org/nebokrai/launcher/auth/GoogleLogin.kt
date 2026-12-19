package org.nebokrai.launcher.auth

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.minutes

/** The browser half of Google sign-in: PKCE, Custom Tab, state check, code-for-session trade. */
object GoogleLogin {
    /**
     * Suspends until the browser comes back (or [timeout]); cancelling the coroutine abandons the attempt.
     * @throws NkAuthException `oauth:<code>`, `oauth:invalid_state`, `oauth:timeout`, ...
     */
    suspend fun run(context: Context, api: NebokraiAuthApi, timeout: kotlin.time.Duration = 10.minutes): GoogleOutcome {
        val verifier = Pkce.verifier()
        val state = Pkce.state()
        val waiting = OAuthBridge.begin()
        try {
            open(context, api.googleStartUrl(state, Pkce.challenge(verifier)))
            val result = try {
                withTimeout(timeout) { waiting.await() }
            } catch (_: TimeoutCancellationException) {
                throw NkAuthException("oauth:timeout")
            }
            return when (result) {
                is RedirectResult.Error -> {
                    if (result.state != state) throw NkAuthException("oauth:invalid_state")
                    throw NkAuthException("oauth:" + result.error)
                }
                is RedirectResult.Code -> {
                    if (result.state != state) throw NkAuthException("oauth:invalid_state")
                    api.googleToken(result.code, verifier)
                }
            }
        } finally {
            OAuthBridge.release(waiting)
        }
    }

    private fun open(context: Context, url: String) {
        val uri = url.toUri()
        try {
            CustomTabsIntent.Builder().build().apply {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK.takeIf { context !is android.app.Activity } ?: 0)
            }.launchUrl(context, uri)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
