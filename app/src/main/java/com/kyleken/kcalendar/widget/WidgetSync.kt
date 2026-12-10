package com.kyleken.kcalendar.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.kyleken.kcalendar.data.Kc
import com.kyleken.kcalendar.data.KcException
import com.kyleken.kcalendar.data.ListCache
import com.kyleken.kcalendar.data.NotSignedInException
import com.kyleken.kcalendar.data.OfflineException
import com.kyleken.kcalendar.data.Pending
import com.kyleken.kcalendar.data.SyncWorker

/** What each widget remembers. Every widget has its own copy, so two widgets can show two lists. */
object WidgetKeys {
    /** The Kcalendar list this widget shows. */
    val listId = stringPreferencesKey("listId")
    /** The last copy of the list from Kcalendar, shown while offline. */
    val listJson = stringPreferencesKey("listJson")
    /** When the widget last asked Kcalendar for the list (ms). */
    val triedAt = longPreferencesKey("triedAt")
    /** A problem to show under the title, or absent when all is well. */
    val error = stringPreferencesKey("error")
    /** Whether the "In the cart" section is open. Folded by default, like the wall display. */
    val showDone = booleanPreferencesKey("showDone")
    /** When the list was last fetched from Kcalendar (ms). */
    val fetchedAt = longPreferencesKey("fetchedAt")
    /** True while Kcalendar can't be reached; the widget shows its saved copy. */
    val offline = booleanPreferencesKey("offline")
    /** Ticks on this list waiting to reach Kcalendar. */
    val pending = intPreferencesKey("pending")
}

object WidgetSync {
    /** The widget refreshes itself when it is redrawn and its copy is older than this. */
    const val STALE_MS = 60_000L

    suspend fun state(context: Context, id: GlanceId): Preferences =
        getAppWidgetState(context, PreferencesGlanceStateDefinition, id)

    /**
     * Sends any ticks made offline, then fetches the widget's list from Kcalendar into its saved
     * state. With no connection it keeps showing the saved copy (with your ticks on it) and marks
     * itself offline. Does not redraw.
     */
    suspend fun refresh(context: Context, id: GlanceId) {
        val listId = state(context, id)[WidgetKeys.listId] ?: return
        updateAppWidgetState(context, id) { it[WidgetKeys.triedAt] = System.currentTimeMillis() }
        val flush = Pending.flush(context)
        try {
            if (flush.offline) throw OfflineException()
            val json = Kc.api(context).listJson(listId)
            ListCache.save(context, listId, json)
            val shown = Pending.overlay(context, listId, json)
            updateAppWidgetState(context, id) {
                it[WidgetKeys.listJson] = shown
                it[WidgetKeys.fetchedAt] = System.currentTimeMillis()
                it[WidgetKeys.offline] = false
                if (flush.rejected != null) it[WidgetKeys.error] = flush.rejected else it.remove(WidgetKeys.error)
            }
        } catch (e: OfflineException) {
            updateAppWidgetState(context, id) {
                val saved = it[WidgetKeys.listJson] ?: ListCache.get(context, listId)
                if (saved != null) it[WidgetKeys.listJson] = Pending.overlay(context, listId, saved)
                it[WidgetKeys.offline] = true
                it.remove(WidgetKeys.error)
            }
        } catch (e: NotSignedInException) {
            Kc.forgetSession(context)
            updateAppWidgetState(context, id) { it[WidgetKeys.error] = "Signed out. Tap to sign in." }
        } catch (e: KcException) {
            if (e.status == 404) {
                // The list was deleted in Kcalendar: let the person choose another.
                updateAppWidgetState(context, id) {
                    it.remove(WidgetKeys.listId)
                    it.remove(WidgetKeys.listJson)
                    it[WidgetKeys.error] = "That list was deleted."
                }
            } else {
                updateAppWidgetState(context, id) { it[WidgetKeys.error] = e.message ?: "Couldn't refresh." }
            }
        } catch (e: Exception) {
            updateAppWidgetState(context, id) { it[WidgetKeys.error] = "Couldn't refresh." }
        }
        val waiting = Pending.count(context, listId)
        updateAppWidgetState(context, id) { it[WidgetKeys.pending] = waiting }
        if (Pending.count(context) > 0) SyncWorker.schedule(context)
    }

    /** Sets which list a widget shows and loads it. */
    suspend fun assign(context: Context, id: GlanceId, listId: String) {
        updateAppWidgetState(context, id) {
            if (it[WidgetKeys.listId] != listId) it.remove(WidgetKeys.listJson)
            it[WidgetKeys.listId] = listId
            it.remove(WidgetKeys.error)
        }
        refresh(context, id)
        ListWidget().update(context, id)
    }

    /** Refreshes and redraws every widget, or only those showing [listId]. */
    suspend fun refreshAll(context: Context, listId: String? = null) {
        val ids = GlanceAppWidgetManager(context).getGlanceIds(ListWidget::class.java)
        for (id in ids) {
            if (listId == null || state(context, id)[WidgetKeys.listId] == listId) {
                refresh(context, id)
                ListWidget().update(context, id)
            }
        }
    }
}
