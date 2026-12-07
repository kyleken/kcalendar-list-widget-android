package com.kyleken.kcalendar.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import com.kyleken.kcalendar.data.Kc
import com.kyleken.kcalendar.data.KcException
import com.kyleken.kcalendar.data.ListDetail
import com.kyleken.kcalendar.data.NotSignedInException

val ItemIdKey = ActionParameters.Key<String>("itemId")
val CheckedKey = ActionParameters.Key<Boolean>("checked")
val OpenListKey = ActionParameters.Key<String>("listId")

/** Ticks or unticks an item: shows it at once, sends it to Kcalendar, then reloads. */
class ToggleItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val itemId = parameters[ItemIdKey] ?: return
        val checked = parameters[CheckedKey] ?: return
        val state = WidgetSync.state(context, glanceId)
        val listId = state[WidgetKeys.listId] ?: return

        state[WidgetKeys.listJson]?.let { raw ->
            updateAppWidgetState(context, glanceId) {
                it[WidgetKeys.listJson] = ListDetail.withChecked(raw, itemId, checked)
            }
            ListWidget().update(context, glanceId)
        }

        val problem = try {
            Kc.api(context).setChecked(itemId, checked)
            null
        } catch (e: NotSignedInException) {
            Kc.forgetSession(context)
            "Signed out. Tap to sign in."
        } catch (e: KcException) {
            e.message ?: "Couldn't save that."
        }

        if (problem == null) {
            // Saved. Reload from Kcalendar, which also updates any other widget on this list.
            WidgetSync.refreshAll(context, listId)
        } else {
            // Not saved: put the tick back the way it was and say why.
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs[WidgetKeys.listJson]?.let { prefs[WidgetKeys.listJson] = ListDetail.withChecked(it, itemId, !checked) }
                prefs[WidgetKeys.error] = problem
            }
            ListWidget().update(context, glanceId)
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetSync.refresh(context, glanceId)
        ListWidget().update(context, glanceId)
    }
}

/** Opens or folds the "In the cart" section. */
class ToggleCartAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { it[WidgetKeys.showDone] = !(it[WidgetKeys.showDone] ?: false) }
        ListWidget().update(context, glanceId)
    }
}
