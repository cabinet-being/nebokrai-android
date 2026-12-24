package org.nebokrai.launcher.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.executeCancellable
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** Why [SelfUpdater.download] failed. */
class UpdateException(val checksum: Boolean, message: String, cause: Throwable? = null) : Exception(message, cause)

/** Checks `/downloads/nebokrai-android[-test].json`, downloads the APK and hands it to the system installer. */
object SelfUpdater {
    private const val TAG = "Nebokrai"
    const val CHANNEL_PRODUCTION = "nebokrai-android.json"
    const val CHANNEL_TEST = "nebokrai-android-test.json"

    /** Version code of the running app. */
    val currentVersionCode: Int get() = BuildConfig.VERSION_CODE

    private val checkClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** The published update description, or null on any error (offline, bad JSON, ...). */
    suspend fun fetch(testChannel: Boolean): UpdateInfo? {
        val url = "${Nebokrai.SITE}/downloads/" + if (testChannel) CHANNEL_TEST else CHANNEL_PRODUCTION
        return try {
            val req = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
            val text = checkClient.newCall(req).executeCancellable { res ->
                if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                res.body.string()
            }
            UpdateJson.parse(text, Nebokrai.SITE).also {
                if (it == null) Logger.warning(TAG, "Update description at $url is not valid")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warning(TAG, "Update check failed: ${e.message}", e)
            null
        }
    }

    private fun updateDir(context: Context) = File(context.cacheDir, "update")

    /** Where [download] puts the APK of [info]. */
    fun targetFile(context: Context, info: UpdateInfo) = File(updateDir(context), "nebokrai-${info.versionCode}.apk")

    /**
     * Downloads the APK into the cache and verifies its SHA-256. A finished, matching file from an earlier
     * run (the process may have died) is reused. Throws [UpdateException] on a checksum mismatch or I/O error.
     */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (done: Long, total: Long) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = updateDir(context).also { it.mkdirs() }
            val target = targetFile(context, info)
            if (target.isFile && target.length() == info.size && sha256Hex(target) == info.sha256) {
                onProgress(info.size, info.size)
                return@withContext target
            }
            target.delete()
            val part = File(dir, target.name + ".part")
            part.delete()
            try {
                val req = Request.Builder().url(info.url).build()
                val digest = MessageDigest.getInstance("SHA-256")
                downloadClient.newCall(req).executeCancellable { res ->
                    if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                    val total = res.body.contentLength().takeIf { it > 0 } ?: info.size
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReport = 0L
                    part.outputStream().use { out ->
                        res.body.byteStream().use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                digest.update(buf, 0, n)
                                done += n
                                if (done - lastReport >= 256 * 1024) {
                                    lastReport = done
                                    onProgress(done, total)
                                }
                            }
                        }
                    }
                    onProgress(done, total)
                }
                coroutineContext.ensureActive()
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (actual != info.sha256 || part.length() != info.size) {
                    part.delete()
                    throw UpdateException(true, "checksum mismatch: $actual, ${part.length()} bytes")
                }
                if (!part.renameTo(target)) throw IOException("cannot rename ${part.name}")
            } catch (e: UpdateException) {
                throw e
            } catch (e: CancellationException) {
                part.delete()
                throw e
            } catch (e: Exception) {
                part.delete()
                throw UpdateException(false, e.message ?: e.javaClass.simpleName, e)
            }
            dir.listFiles()?.forEach { if (it.name != target.name) it.delete() }
            target
        }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** The system screen where the user allows this app to install packages. */
    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens the system package installer for [file]. */
    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
