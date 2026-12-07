package com.kyleken.kcalendar.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.kyleken.kcalendar.data.Kc
import com.kyleken.kcalendar.data.KcException
import com.kyleken.kcalendar.data.NotSignedInException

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
}

object WidgetSync {
    /** The widget refreshes itself when it is redrawn and its copy is older than this. */
    const val STALE_MS = 60_000L

    suspend fun state(context: Context, id: GlanceId): Preferences =
        getAppWidgetState(context, PreferencesGlanceStateDefinition, id)

    /** Fetches the widget's list from Kcalendar into its saved state. Does not redraw. */
    suspend fun refresh(context: Context, id: GlanceId) {
        val listId = state(context, id)[WidgetKeys.listId] ?: return
        updateAppWidgetState(context, id) { it[WidgetKeys.triedAt] = System.currentTimeMillis() }
        try {
            val json = Kc.api(context).listJson(listId)
            updateAppWidgetState(context, id) {
                it[WidgetKeys.listJson] = json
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
