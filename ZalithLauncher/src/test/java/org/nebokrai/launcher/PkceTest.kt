package org.nebokrai.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nebokrai.launcher.auth.OAuthBridge
import org.nebokrai.launcher.auth.Pkce
import org.nebokrai.launcher.auth.RedirectResult

class PkceTest {
    @Test
    fun rfc7636AppendixBVector() {
        // RFC 7636, appendix B
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }

    @Test
    fun verifierIsUrlSafeAndLongEnough() {
        val v = Pkce.verifier()
        assertTrue(v.length in 43..128)
        assertTrue(v.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertNotEquals(v, Pkce.verifier())
        assertTrue(Pkce.state().length >= 16)
    }

    @Test
    fun redirectParsing() {
        val ok = OAuthBridge.parse("c1", null, "s1") as RedirectResult.Code
        assertEquals("c1", ok.code); assertEquals("s1", ok.state)
        val err = OAuthBridge.parse(null, "access_denied", "s1") as RedirectResult.Error
        assertEquals("access_denied", err.error)
        assertTrue(OAuthBridge.parse("c", "denied", "s") is RedirectResult.Error)
        assertNull(OAuthBridge.parse(null, null, "s"))
    }
}
