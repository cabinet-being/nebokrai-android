package org.nebokrai.launcher.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** PKCE (RFC 7636, S256) and `state` helpers. Pure JVM, covered by unit tests. */
object Pkce {
    private val b64 = Base64.getUrlEncoder().withoutPadding()
    private val random = SecureRandom()

    private fun randomB64(bytes: Int): String = ByteArray(bytes).also(random::nextBytes).let(b64::encodeToString)

    /** 32 random bytes -> 43 characters, the minimum RFC 7636 allows. */
    fun verifier(): String = randomB64(32)

    fun state(): String = randomB64(16)

    fun challenge(verifier: String): String =
        b64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
}
