package org.nebokrai.launcher

import com.movtery.zalithlauncher.BuildKeys
import java.util.Locale

/** Endpoints and constants of the Nebokrai server (see NEBOKRAI.md). */
object Nebokrai {
    /** Site root without a trailing slash, e.g. `https://nebokrai.org`. */
    val SITE: String = BuildKeys.SITE.trimEnd('/')

    /** Game server address, `host:port`. */
    val SERVER: String = BuildKeys.SERVER

    /** Name of the only upstream version (`versions/Nebokrai`). */
    const val VERSION_NAME = "Nebokrai"

    /** OAuth redirect URI (RFC 8252 private-use scheme), exactly as the backend expects it. */
    const val REDIRECT = "org.nebokrai.launcher:/oauth"
    const val REDIRECT_SCHEME = "org.nebokrai.launcher"

    /** `Account.accountType` of our accounts. */
    const val ACCOUNT_TYPE = "Небокрай"

    /** MobileGlues, the default renderer. */
    const val DEFAULT_RENDERER = "acaf8100-bbaf-4d68-b30d-38bf42fcd640"

    /** Threshold for the mobile-data warning. */
    const val MOBILE_DATA_WARN_BYTES = 50L * 1024 * 1024

    val YGGDRASIL: String get() = "$SITE/yggdrasil"
    val MANIFEST_URL: String get() = "$SITE/pack/mobile/manifest.json"
    fun fileUrl(blake3: String): String = "$SITE/pack/files/$blake3"

    /** UI language for the backend's browser pages: uk, en or ru. */
    fun lang(): String = when (Locale.getDefault().language) {
        "ru" -> "ru"
        "uk" -> "uk"
        "en" -> "en"
        else -> "uk"
    }
}
