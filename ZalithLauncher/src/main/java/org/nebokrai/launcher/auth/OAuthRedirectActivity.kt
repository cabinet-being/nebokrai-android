package org.nebokrai.launcher.auth

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.movtery.zalithlauncher.ui.activities.MainActivity

/**
 * Receives `org.nebokrai.launcher:/oauth?code=…&state=…` from the browser (RFC 8252), passes it on to
 * [OAuthBridge] and brings [MainActivity] back in front of the Custom Tab. Has no UI of its own.
 */
class OAuthRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        OAuthBridge.deliver(intent?.data)
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(EXTRA_FROM_OAUTH, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        )
        finish()
    }

    companion object {
        const val EXTRA_FROM_OAUTH = "nebokrai_from_oauth"
    }
}
