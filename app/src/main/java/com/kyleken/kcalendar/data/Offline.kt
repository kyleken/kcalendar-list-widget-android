package com.kyleken.kcalendar.data

import android.content.Context
import android.content.SharedPreferences
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Ticks that haven't reached Kcalendar yet, for when there's no signal (at the store, say).
 *
 * Each item keeps only its latest wanted state, so ticking and unticking offline sends one change
 * or none. The queue lives in the app's private storage, so it survives the app being closed or
 * the phone restarting, and is sent as soon as Kcalendar can be reached again.
 */
object Pending {
    private const val PREFS = "kcalendar_pending"
    private const val KEY = "ops"
    private val lock = Any()
    private val flushing = Mutex()

    data class Op(val listId: String, val checked: Boolean, val at: Long)

    /** What sending the queue did. */
    data class FlushResult(
        /** Changes still waiting. */
        val remaining: Int,
        /** True when Kcalendar couldn't be reached, so there's no point trying anything else now. */
        val offline: Boolean,
        /** Why Kcalendar turned a change down (it was dropped), if it did. */
        val rejected: String?,
    )

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(ctx: Context): JSONObject =
        runCatching { JSONObject(prefs(ctx).getString(KEY, "{}")!!) }.getOrDefault(JSONObject())

    fun all(ctx: Context): Map<String, Op> = synchronized(lock) {
        val o = read(ctx)
        o.keys().asSequence().associateWith { id ->
            val op = o.getJSONObject(id)
            Op(op.getString("listId"), op.getBoolean("checked"), op.optLong("at"))
        }
    }

    fun count(ctx: Context, listId: String? = null): Int =
        all(ctx).values.count { listId == null || it.listId == listId }

    /** Remembers that [itemId] should end up [checked]. */
    fun add(ctx: Context, listId: String, itemId: String, checked: Boolean) = synchronized(lock) {
        val o = read(ctx)
        o.put(itemId, JSONObject().put("listId", listId).put("checked", checked).put("at", System.currentTimeMillis()))
        prefs(ctx).edit().putString(KEY, o.toString()).apply()
    }

    /** Forgets a change once it's sent, unless it was changed again in the meantime. */
    private fun done(ctx: Context, itemId: String, op: Op) = synchronized(lock) {
        val o = read(ctx)
        val now = o.optJSONObject(itemId) ?: return@synchronized
        if (now.optLong("at") == op.at) {
            o.remove(itemId)
            prefs(ctx).edit().putString(KEY, o.toString()).apply()
        }
    }

    /** Applies the waiting changes for [listId] to a copy of the list, so it shows what you ticked. */
    fun overlay(ctx: Context, listId: String, raw: String): String =
        all(ctx).filterValues { it.listId == listId }.entries
            .fold(raw) { json, (itemId, op) -> ListDetail.withChecked(json, itemId, op.checked) }

    /** Sends every waiting change to Kcalendar, oldest first. Stops at the first sign of no signal. */
    suspend fun flush(ctx: Context): FlushResult = flushing.withLock {
        val ops = all(ctx).entries.sortedBy { it.value.at }
        if (ops.isEmpty()) return FlushResult(0, offline = false, rejected = null)
        if (!Kc.isSignedIn(ctx)) return FlushResult(ops.size, offline = false, rejected = null)

        val api = Kc.api(ctx)
        var offline = false
        var rejected: String? = null
        for ((itemId, op) in ops) {
            try {
                api.setChecked(itemId, op.checked)
                done(ctx, itemId, op)
            } catch (e: OfflineException) {
                offline = true
                break
            } catch (e: NotSignedInException) {
                Kc.forgetSession(ctx)
                break
            } catch (e: KcException) {
                // 404: the item was deleted meanwhile, nothing to do. Anything else Kcalendar refused
                // (for example a role that can't change lists) won't work on a retry either.
                if (e.status != 404) rejected = e.message ?: "Kcalendar didn't accept a change."
                done(ctx, itemId, op)
            }
        }
        FlushResult(count(ctx), offline, rejected)
    }
}

/** The last copy of each list fetched from Kcalendar, so the app can show it with no signal. */
object ListCache {
    private const val PREFS = "kcalendar_lists"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(ctx: Context, listId: String, json: String) {
        prefs(ctx).edit().putString(listId, json).putLong("$listId@", System.currentTimeMillis()).apply()
    }

    fun get(ctx: Context, listId: String): String? = prefs(ctx).getString(listId, null)

    /** When the saved copy was fetched (ms), or 0. */
    fun savedAt(ctx: Context, listId: String): Long = prefs(ctx).getLong("$listId@", 0L)
}

/**
 * Sends waiting ticks in the background as soon as the phone has a connection, even if you don't
 * open the app or touch the widget, then redraws the widgets.
 *
 * While ticks are still waiting (for example on mobile data without Tailscale, where the phone is
 * online but Kcalendar isn't reachable), it tries again every few minutes, so they go through soon
 * after you get home.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val result = Pending.flush(ctx)
        // Redraw the widgets with Kcalendar's copy now that the changes are in (or mark them offline).
        runCatching { com.kyleken.kcalendar.widget.WidgetSync.refreshAll(ctx) }
        if (Pending.count(ctx) > 0 && Kc.isSignedIn(ctx)) {
            enqueue(ctx, ExistingWorkPolicy.APPEND_OR_REPLACE, delayMinutes = RETRY_MINUTES)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "kcalendar-sync"
        private const val RETRY_MINUTES = 3L

        /** Sends waiting ticks as soon as there's a connection. Call after a new tick. */
        fun sendNow(ctx: Context) = enqueue(ctx, ExistingWorkPolicy.REPLACE, delayMinutes = 0)

        /** Makes sure a send is waiting for the next connection, without disturbing one already planned. */
        fun schedule(ctx: Context) = enqueue(ctx, ExistingWorkPolicy.KEEP, delayMinutes = 0)

        private fun enqueue(ctx: Context, policy: ExistingWorkPolicy, delayMinutes: Long) {
            val work = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(NAME, policy, work)
        }
    }
}
