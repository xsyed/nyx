package ca.scorptech.nyx

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.access.CallbackActivity
import net.openid.appauth.AuthorizationManagementActivity
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmulatorCallbackTest {
    @Test fun explicitConsentDenialCancelsAppAuthWithoutExchangingACode() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(context.packageName == "ca.scorptech.nyx.staging.emulator")
        val origin = "https://nyx-emulator.invalid"
        assertEquals(origin, BuildConfig.NYX_ORIGIN)
        val config = AuthorizationServiceConfiguration(
            Uri.parse("$origin/expense-tracker/o/authorize/"),
            Uri.parse("$origin/expense-tracker/o/token/"),
        )
        val redirect = Uri.parse("$origin/nyx/callback")
        val request = AuthorizationRequest.Builder(config, "nyx-lab", ResponseTypeValues.CODE, redirect)
            .setNonce(null).setScope("read").build()
        val state = checkNotNull(request.state)
        val denied = redirect.buildUpon().appendQueryParameter("error", "access_denied")
            .appendQueryParameter("state", state).build()
        // Deliver the same denial as Django directly to Nyx. No browser or network is involved.
        val response = Intent(context, CallbackActivity::class.java).setAction(Intent.ACTION_VIEW).setData(denied)
        val start = AuthorizationManagementActivity.createStartForResultIntent(context, request, response)
        instrumentation.runOnMainSync { CallbackActivity.pendingState = state }
        try {
            ActivityScenario.launchActivityForResult<AuthorizationManagementActivity>(start).use {
                assertEquals(Activity.RESULT_CANCELED, it.result.resultCode)
                instrumentation.runOnMainSync { assertNull(CallbackActivity.pendingState) }
            }
        } finally {
            instrumentation.runOnMainSync { CallbackActivity.pendingState = null }
        }
    }
}
