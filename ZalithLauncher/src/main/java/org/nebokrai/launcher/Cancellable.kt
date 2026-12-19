package org.nebokrai.launcher

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Response
import java.io.IOException

/**
 * Runs the blocking [Call.execute] + [block] on the IO dispatcher. Cancelling the coroutine cancels the
 * HTTP call, so a blocked read throws instead of waiting for the end of the body.
 */
internal suspend fun <T> Call.executeCancellable(block: (Response) -> T): T = coroutineScope {
    val watcher = launch {
        try {
            awaitCancellation()
        } finally {
            cancel()
        }
    }
    try {
        withContext(Dispatchers.IO) { execute().use(block) }
    } catch (e: IOException) {
        // our own cancel() makes the blocked read fail with an IOException
        if (isCanceled()) throw CancellationException("HTTP call cancelled", e)
        throw e
    } finally {
        watcher.cancel()
    }
}
