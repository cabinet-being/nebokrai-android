package org.nebokrai.launcher.auth

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.nebokrai.launcher.Nebokrai
import org.nebokrai.launcher.executeCancellable
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** A Yggdrasil session as the backend returns it (password login, Google login, refresh). */
class NkSession(
    val accessToken: String,
    val clientToken: String,
    /** UUID without dashes. */
    val profileId: String,
    val name: String,
)

sealed interface GoogleOutcome {
    class Signed(val session: NkSession) : GoogleOutcome
    class NeedsName(val ticket: String, val email: String, val suggested: String) : GoogleOutcome
}

/**
 * Error with a stable [code] the UI translates: `auth:invalid`, `auth:unreachable`, `oauth:<code>`
 * (same codes as launcher/src/i18n.ts of the PC launcher).
 */
class NkAuthException(val code: String, cause: Throwable? = null) : Exception(code, cause)

/** Talks to the Nebokrai backend: Yggdrasil password login and the Google launcher flow. */
class NebokraiAuthApi(
    private val site: String = Nebokrai.SITE,
    private val client: OkHttpClient = defaultClient,
) {
    private val json = "application/json; charset=utf-8".toMediaType()

    /** `GET /api/v1/oauth/config` -> google enabled? Null when the backend is unreachable. */
    suspend fun googleAvailable(): Boolean? = withContext(Dispatchers.IO) {
        try {
            val res = call(Request.Builder().url("$site/api/v1/oauth/config").build())
            if (res.first !in 200..299) return@withContext false
            JsonParser.parseString(res.second).asJsonObject.get("google")?.asBoolean ?: false
        } catch (e: NkAuthException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    /** `POST /yggdrasil/authserver/authenticate`. */
    suspend fun passwordLogin(username: String, password: String): NkSession = withContext(Dispatchers.IO) {
        val clientToken = newClientToken()
        val body = JsonObject().apply {
            add("agent", JsonObject().apply { addProperty("name", "Minecraft"); addProperty("version", 1) })
            addProperty("username", username)
            addProperty("password", password)
            addProperty("clientToken", clientToken)
            addProperty("requestUser", true)
        }
        val (status, text) = call(post("${Nebokrai.YGGDRASIL}/authserver/authenticate", body))
        if (status == 403 || status == 401) throw NkAuthException("auth:invalid")
        if (status !in 200..299) throw NkAuthException("auth:unreachable")
        parseSession(text, "auth:unreachable") ?: throw NkAuthException("auth:unreachable")
    }

    /** `POST /yggdrasil/authserver/invalidate`, best effort. */
    suspend fun invalidate(accessToken: String, clientToken: String) = withContext(Dispatchers.IO) {
        runCatching {
            val body = JsonObject().apply { addProperty("accessToken", accessToken); addProperty("clientToken", clientToken) }
            call(post("${Nebokrai.YGGDRASIL}/authserver/invalidate", body))
        }
    }

    /** The URL to open in the browser for Google sign-in. */
    fun googleStartUrl(state: String, challenge: String): String =
        "$site/api/v1/oauth/google/start".toHttpUrl().newBuilder()
            .addQueryParameter("mode", "launcher")
            .addQueryParameter("redirect_uri", Nebokrai.REDIRECT)
            .addQueryParameter("state", state)
            .addQueryParameter("code_challenge", challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("lang", Nebokrai.lang())
            .build().toString()

    /** `POST /api/v1/oauth/launcher/token`: trades the one-time code and the PKCE verifier for a session. */
    suspend fun googleToken(code: String, verifier: String): GoogleOutcome = withContext(Dispatchers.IO) {
        val body = JsonObject().apply {
            addProperty("code", code)
            addProperty("code_verifier", verifier)
            addProperty("redirect_uri", Nebokrai.REDIRECT)
            addProperty("client_token", newClientToken())
        }
        parseGoogle(call(post("$site/api/v1/oauth/launcher/token", body)))
    }

    /** `POST /api/v1/oauth/google/complete`: creates the player (or links, with [password]). */
    suspend fun googleComplete(ticket: String, username: String, password: String?): NkSession = withContext(Dispatchers.IO) {
        val body = JsonObject().apply {
            addProperty("ticket", ticket)
            addProperty("username", username)
            addProperty("client_token", newClientToken())
            if (password != null) addProperty("password", password)
        }
        when (val r = parseGoogle(call(post("$site/api/v1/oauth/google/complete", body)))) {
            is GoogleOutcome.Signed -> r.session
            is GoogleOutcome.NeedsName -> throw NkAuthException("oauth:bad_response")
        }
    }

    private fun parseGoogle(res: Pair<Int, String>): GoogleOutcome {
        val (status, text) = res
        val obj = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
            ?: throw NkAuthException(if (status in 200..299) "oauth:bad_response" else "oauth:provider")
        if (status !in 200..299) throw NkAuthException("oauth:" + (obj.get("code")?.takeIf { it.isJsonPrimitive }?.asString ?: "provider"))
        if (obj.get("needsName")?.asBoolean == true) {
            val ticket = obj.get("ticket")?.asString ?: throw NkAuthException("oauth:bad_response")
            return GoogleOutcome.NeedsName(ticket, obj.get("email")?.asString.orEmpty(), obj.get("suggested")?.asString.orEmpty())
        }
        return GoogleOutcome.Signed(parseSession(text, "oauth:bad_response") ?: throw NkAuthException("oauth:bad_response"))
    }

    private fun post(url: String, body: JsonObject) =
        Request.Builder().url(url).post(Gson().toJson(body).toRequestBody(json)).build()

    private suspend fun call(request: Request): Pair<Int, String> =
        try {
            client.newCall(request).executeCancellable { it.code to it.body.string() }
        } catch (e: IOException) {
            throw NkAuthException("auth:unreachable", e)
        }

    companion object {
        val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun newClientToken(): String = UUID.randomUUID().toString().replace("-", "")

        /** Reads `accessToken`, `clientToken`, `selectedProfile{id,name}`. */
        fun parseSession(text: String, @Suppress("UNUSED_PARAMETER") errorCode: String): NkSession? = runCatching {
            val o = JsonParser.parseString(text).asJsonObject
            val p = o.getAsJsonObject("selectedProfile")
            NkSession(
                accessToken = o.get("accessToken").asString,
                clientToken = o.get("clientToken")?.asString ?: newClientToken(),
                profileId = p.get("id").asString.replace("-", ""),
                name = p.get("name").asString,
            )
        }.getOrNull()
    }
}
