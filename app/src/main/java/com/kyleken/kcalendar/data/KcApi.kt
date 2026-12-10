package com.kyleken.kcalendar.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Kcalendar answered with an error. [message] is Kcalendar's own wording, ready to show. */
open class KcException(message: String, val status: Int = 0) : Exception(message)

/** No sign-in, or the sign-in has run out (Kcalendar keeps one for 30 days after last use). */
class NotSignedInException : KcException("Sign in to Kcalendar again.", 401)

/** Kcalendar couldn't be reached at all (no signal, not on home Wi-Fi or Tailscale, server down). */
class OfflineException : KcException("Can't reach Kcalendar. Check that you're on your home Wi-Fi or Tailscale.", 0)

/**
 * Talks to Kcalendar's API (/api/v1).
 *
 * Kcalendar signs people in with a session cookie (kc_session) and guards every change with a
 * double-submit token: the kc_csrf cookie must match the x-csrf-token header. A phone app has no
 * browser cookie jar, so this sends both cookies by hand, with a token the app chose itself.
 */
class KcApi(
    baseUrl: String,
    private val sessionToken: String?,
    private val csrfToken: String,
) {
    private val api = normalizeServer(baseUrl) + "/api/v1"

    // ---- Sign-in ----

    /** Signs in and returns the new session token. */
    suspend fun login(email: String, password: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("email", email).put("password", password)
        call("POST", "/auth/login", body, signedInCall = false).use { res ->
            if (!res.isSuccessful) throw errorFrom(res)
            res.headers("Set-Cookie")
                .firstNotNullOfOrNull { Regex("""^kc_session=([^;]+)""").find(it)?.groupValues?.get(1) }
                ?: throw KcException("Kcalendar signed you in but sent no session. Check the server address.")
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { call("POST", "/auth/logout", JSONObject()).close() }
    }

    // ---- Lists ----

    suspend fun lists(): List<ListSummary> = withContext(Dispatchers.IO) {
        ListSummary.listFromJson(JSONArray(send("GET", "/lists")))
    }

    /** The list with its items, as raw JSON (the widget keeps this copy for when it's offline). */
    suspend fun listJson(listId: String): String = withContext(Dispatchers.IO) {
        send("GET", "/lists/$listId")
    }

    suspend fun setChecked(itemId: String, checked: Boolean) = withContext(Dispatchers.IO) {
        send("PATCH", "/list-items/$itemId", JSONObject().put("checked", checked))
        Unit
    }

    /** Adds what was typed, such as "2 lb chicken". Kcalendar works out the amount and aisle. */
    suspend fun addItem(listId: String, text: String) = withContext(Dispatchers.IO) {
        send("POST", "/lists/$listId/items", JSONObject().put("text", text))
        Unit
    }

    suspend fun clearChecked(listId: String) = withContext(Dispatchers.IO) {
        send("POST", "/lists/$listId/clear-checked", JSONObject())
        Unit
    }

    // ---- Plumbing ----

    private fun send(method: String, path: String, body: JSONObject? = null): String =
        call(method, path, body).use { res ->
            if (!res.isSuccessful) throw errorFrom(res)
            // The connection can still drop while the answer is coming in.
            try { res.body?.string().orEmpty() } catch (e: IOException) { throw OfflineException() }
        }

    private fun call(method: String, path: String, body: JSONObject?, signedInCall: Boolean = true): Response {
        if (signedInCall && sessionToken == null) throw NotSignedInException()
        val cookies = buildString {
            append("kc_csrf=").append(csrfToken)
            if (sessionToken != null) append("; kc_session=").append(sessionToken)
        }
        val req = Request.Builder()
            .url(api + path)
            .header("Cookie", cookies)
            .header("x-csrf-token", csrfToken)
            .header("Accept", "application/json")
            // Kcalendar names signed-in devices from this ("browser on Android").
            .header("User-Agent", "KcalendarLists/0.3 (Android)")
            .method(method, body?.toString()?.toRequestBody(JSON))
            .build()
        return try {
            client.newCall(req).execute()
        } catch (e: IOException) {
            throw OfflineException()
        }
    }

    private fun errorFrom(res: Response): KcException {
        val msg = runCatching {
            JSONObject(res.body?.string().orEmpty()).getJSONObject("error").getString("message")
        }.getOrNull()
        // A 401 on sign-in itself means a wrong email or password, not an expired session.
        if (res.code == 401 && !res.request.url.encodedPath.endsWith("/auth/login")) return NotSignedInException()
        return KcException(msg ?: "Kcalendar answered with error ${res.code}.", res.code)
    }

    companion object {
        private val JSON = "application/json".toMediaType()

        private val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        /** "192.168.1.20:18070/" becomes "http://192.168.1.20:18070". */
        fun normalizeServer(input: String): String {
            var s = input.trim().trimEnd('/')
            if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) s = "http://$s"
            return s
        }
    }
}
