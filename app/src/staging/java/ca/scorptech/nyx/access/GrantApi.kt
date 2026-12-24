package ca.scorptech.nyx.access

import ca.scorptech.nyx.BuildConfig
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink

internal val CLIENT = if (BuildConfig.BUILD_TYPE == "release") "nyx-android" else "nyx-lab"
internal val PHONE_SCOPE = if (BuildConfig.BUILD_TYPE == "release") "read write" else "read"

internal class RenewalNotSent : IOException()

@Serializable
private class TokenReply(
    @SerialName("access_token") val access: String,
    @SerialName("refresh_token") val refresh: String,
    @SerialName("token_type") val type: String,
    @SerialName("expires_in") val seconds: Long,
    val scope: String = "read",
)

internal class GrantApi(origin: String, client: OkHttpClient = OkHttpClient()) {
    val base = "$origin/expense-tracker/o/"
    val callback = "$origin/nyx/callback"
    private val json = Json { ignoreUnknownKeys = true }
    private val http = client.newBuilder()
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun exchange(code: String, verifier: String): Grant? = issue(
        FormBody.Builder().add("grant_type", "authorization_code")
            .add("redirect_uri", callback)
            .add("code", code)
            .add("code_verifier", verifier),
    )

    fun rotate(refresh: String): Grant? = issue(
        FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", refresh),
        renewing = true,
    )

    fun revoke(refresh: String): Boolean {
        val body = FormBody.Builder().add("token", refresh).add("token_type_hint", "refresh_token")
        return post("revoke/", body)?.use { it.code == 200 } ?: false
    }

    private fun issue(form: FormBody.Builder, renewing: Boolean = false): Grant? {
        val response = post("token/", form, renewing) ?: return null
        val reply = try {
            response.use {
                if (it.code != 200) return null
                json.decodeFromString<TokenReply>(it.body?.string() ?: return null)
            }
        } catch (_: IOException) {
            return null
        } catch (_: SerializationException) {
            return null
        }
        if (!reply.type.equals("Bearer", ignoreCase = true) ||
            reply.scope.split(' ').toSet() != PHONE_SCOPE.split(' ').toSet()
        ) return null
        if (reply.access.any { it !in '!'..'~' }) return null
        return Grant(reply.access, reply.refresh, reply.seconds)
    }

    private fun post(path: String, builder: FormBody.Builder, renewing: Boolean = false): Response? {
        val form = builder.add("client_id", CLIENT).build()
        val once = object : RequestBody() {
            var started = false
            override fun isOneShot() = true
            override fun contentType() = form.contentType()
            override fun contentLength() = form.contentLength()
            override fun writeTo(sink: BufferedSink) {
                started = true
                form.writeTo(sink)
            }
        }
        val request = Request.Builder().url(base + path).post(once).build()
        return try {
            http.newCall(request).execute()
        } catch (failure: IOException) {
            if (renewing && !once.started &&
                (failure is UnknownHostException || failure is NoRouteToHostException || failure is ConnectException)
            ) throw RenewalNotSent()
            null
        }
    }
}
