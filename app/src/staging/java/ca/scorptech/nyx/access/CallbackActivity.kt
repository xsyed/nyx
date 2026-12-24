package ca.scorptech.nyx.access

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import ca.scorptech.nyx.BuildConfig
import net.openid.appauth.AuthorizationManagementActivity
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun callbackCode(raw: String?, callback: String, state: String): String? {
    if (raw == null || !raw.startsWith("$callback?") || '#' in raw || state.isBlank()) return null
    val url = raw.toHttpUrlOrNull() ?: return null
    if (url.querySize != 2 || url.queryParameter("state") != state) return null
    return url.queryParameter("code")?.takeIf { it.isNotBlank() }
}

class CallbackActivity : Activity() {
    companion object {
        // Main-thread only. Losing the process also retires the pending browser attempt.
        internal var pendingState: String? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = pendingState
        pendingState = null
        if (state != null) {
            val callback = BuildConfig.NYX_ORIGIN + "/nyx/callback"
            val raw = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString
            val code = callbackCode(raw, callback, state)
            // AppAuth 0.11.1 logs mismatched states. A return without data cancels its flow.
            val destination = AuthorizationManagementActivity.createResponseHandlingIntent(this, Uri.EMPTY)
            destination.data = if (code == null) null else Uri.parse(callback).buildUpon()
                .appendQueryParameter("state", state)
                .appendQueryParameter("code", code)
                .build()
            startActivity(destination)
        }
        finish()
    }
}
