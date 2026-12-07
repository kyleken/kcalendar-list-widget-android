package com.kyleken.kcalendar.data

import android.content.Context
import android.content.SharedPreferences
import java.security.SecureRandom

/**
 * The saved sign-in: server address, session token and the app's own CSRF token.
 * Kept in the app's private storage, which other apps can't read.
 */
object Kc {
    private const val PREFS = "kcalendar"
    private const val SERVER = "server"
    private const val SESSION = "session"
    private const val CSRF = "csrf"
    private const val EMAIL = "email"
    private const val PENDING_PIN = "pendingPinListId"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun server(ctx: Context): String = prefs(ctx).getString(SERVER, "").orEmpty()
    fun email(ctx: Context): String = prefs(ctx).getString(EMAIL, "").orEmpty()
    fun isSignedIn(ctx: Context): Boolean = prefs(ctx).getString(SESSION, null) != null && server(ctx).isNotBlank()

    fun api(ctx: Context): KcApi =
        KcApi(server(ctx).ifBlank { "http://localhost" }, prefs(ctx).getString(SESSION, null), csrf(ctx))

    suspend fun signIn(ctx: Context, server: String, email: String, password: String) {
        val address = KcApi.normalizeServer(server)
        val token = KcApi(address, null, csrf(ctx)).login(email.trim(), password)
        prefs(ctx).edit()
            .putString(SERVER, address)
            .putString(EMAIL, email.trim())
            .putString(SESSION, token)
            .apply()
    }

    suspend fun signOut(ctx: Context) {
        api(ctx).logout()
        prefs(ctx).edit().remove(SESSION).apply()
    }

    /** Called when Kcalendar says the session ran out, so screens show the sign-in again. */
    fun forgetSession(ctx: Context) {
        prefs(ctx).edit().remove(SESSION).apply()
    }

    /** Remembers the list the next widget pinned from the app should show. */
    fun setPendingPin(ctx: Context, listId: String?) {
        prefs(ctx).edit().apply { if (listId == null) remove(PENDING_PIN) else putString(PENDING_PIN, listId) }.apply()
    }

    fun takePendingPin(ctx: Context): String? {
        val p = prefs(ctx)
        val id = p.getString(PENDING_PIN, null) ?: return null
        p.edit().remove(PENDING_PIN).apply()
        return id
    }

    private fun csrf(ctx: Context): String {
        val p = prefs(ctx)
        p.getString(CSRF, null)?.let { return it }
        val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val token = bytes.joinToString("") { "%02x".format(it) }
        p.edit().putString(CSRF, token).apply()
        return token
    }
}
