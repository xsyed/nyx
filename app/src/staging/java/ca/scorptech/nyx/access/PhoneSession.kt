package ca.scorptech.nyx.access

import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_VERIFIED
import android.net.Uri
import android.os.SystemClock
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import ca.scorptech.nyx.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues

internal interface PhoneAccess {
    val hasGrant: Boolean
    fun signIn(launch: (Intent) -> Unit)
    suspend fun complete(data: Intent?): Boolean
    suspend fun signOut(): Boolean
    fun close()
}

internal class PhoneSession(private val context: Context) : PhoneAccess {
    private val origin = BuildConfig.NYX_ORIGIN
    private val api = GrantApi(origin)
    private val tokens = SessionTokens(PhoneCredentials(context, origin), SystemClock::elapsedRealtime) { api.rotate(it) }
    private var service: AuthorizationService? = null
    private var pending: AuthorizationRequest? = null
        set(value) {
            CallbackActivity.pendingState = value?.state
            field = value
        }
    override val hasGrant: Boolean get() = tokens.hasGrant

    private fun verifiedLink(): Boolean = runCatching {
        val host = Uri.parse(origin).host ?: return@runCatching false
        val state = context.getSystemService(DomainVerificationManager::class.java)
            ?.getDomainVerificationUserState(context.packageName)
        state != null && state.isLinkHandlingAllowed &&
            state.hostToStateMap[host] == DOMAIN_STATE_VERIFIED
    }.getOrDefault(false)

    override fun signIn(launch: (Intent) -> Unit) {
        check(!hasGrant && verifiedLink())
        val config = AuthorizationServiceConfiguration(
            Uri.parse(api.base + "authorize/"),
            Uri.parse(api.base + "token/"),
        )
        // AppAuth generates fresh state and PKCE verifier for each new builder.
        val request = AuthorizationRequest.Builder(config, CLIENT, ResponseTypeValues.CODE, Uri.parse(api.callback))
            .setScope(PHONE_SCOPE)
            .setNonce(null)
            .build()
        check(request.codeVerifierChallengeMethod == "S256" && !request.state.isNullOrEmpty())
        val browser = service ?: AuthorizationService(context).also { service = it }
        launch(browser.getAuthorizationRequestIntent(request).also { pending = request })
    }

    override suspend fun complete(data: Intent?): Boolean {
        val request = pending ?: return false
        pending = null
        val redirect = data?.data ?: return false
        if (redirect.buildUpon().clearQuery().build() != request.redirectUri || !verifiedLink()) return false
        val result = runCatching { AuthorizationResponse.fromIntent(data) }.getOrNull() ?: return false
        val code = result.authorizationCode?.takeIf { it.isNotBlank() } ?: return false
        if (result.state != request.state || redirect.getQueryParameters("state") != listOf(request.state) ||
            redirect.getQueryParameters("code") != listOf(code) || redirect.queryParameterNames.contains("error")
        ) return false
        val verifier = request.codeVerifier ?: return false
        return withContext(Dispatchers.IO) { tokens.authorize { api.exchange(code, verifier) } }
    }

    suspend fun token(rejected: String? = null): String? =
        withContext(Dispatchers.IO) { tokens.token(rejected) }

    override suspend fun signOut(): Boolean {
        pending = null
        return withContext(Dispatchers.IO + NonCancellable) { tokens.signOut { api.revoke(it) } }
    }

    override fun close() {
        pending = null
        service?.dispose()
        service = null
    }
}

internal fun unlockPrompt(activity: FragmentActivity, result: (Boolean) -> Unit): () -> Unit {
    val prompt = BiometricPrompt(activity, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(authentication: BiometricPrompt.AuthenticationResult) = result(true)
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = result(false)
    })
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock Nyx")
        .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        .build()
    return { prompt.authenticate(info) }
}
