package org.nebokrai.launcher.auth

import android.net.Uri
import kotlinx.coroutines.CompletableDeferred

/** What the browser brought back to `org.nebokrai.launcher:/oauth`. */
sealed interface RedirectResult {
    class Code(val code: String, val state: String?) : RedirectResult
    class Error(val error: String, val state: String?) : RedirectResult
}

/**
 * Hands the redirect from [OAuthRedirectActivity] to the coroutine waiting for it.
 * One sign-in at a time: [begin] cancels a previous wait.
 */
object OAuthBridge {
    @Volatile
    private var pending: CompletableDeferred<RedirectResult>? = null

    fun begin(): CompletableDeferred<RedirectResult> {
        pending?.cancel()
        return CompletableDeferred<RedirectResult>().also { pending = it }
    }

    /** Drops [d] if it is still the one being waited for (a newer [begin] stays untouched). */
    fun release(d: CompletableDeferred<RedirectResult>) {
        if (pending === d) pending = null
        d.cancel()
    }

    /** @return true when somebody was waiting for it. */
    fun deliver(uri: Uri?): Boolean {
        val result = parse(uri?.getQueryParameter("code"), uri?.getQueryParameter("error"), uri?.getQueryParameter("state"))
            ?: return false
        val p = pending ?: return false
        pending = null
        return p.complete(result)
    }

    /** Pure part of [deliver], unit-tested. */
    fun parse(code: String?, error: String?, state: String?): RedirectResult? = when {
        error != null -> RedirectResult.Error(error, state)
        code != null -> RedirectResult.Code(code, state)
        else -> null
    }
}
