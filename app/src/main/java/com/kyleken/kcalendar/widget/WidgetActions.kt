package com.kyleken.kcalendar.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import com.kyleken.kcalendar.data.ListDetail
import com.kyleken.kcalendar.data.Pending
import com.kyleken.kcalendar.data.SyncWorker

val ItemIdKey = ActionParameters.Key<String>("itemId")
val CheckedKey = ActionParameters.Key<Boolean>("checked")
val OpenListKey = ActionParameters.Key<String>("listId")

/**
 * Ticks or unticks an item. The tick shows at once and is saved on the phone first, so it's never
 * lost: it's sent to Kcalendar now if there's signal, or later when there is.
 */
class ToggleItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val itemId = parameters[ItemIdKey] ?: return
        val checked = parameters[CheckedKey] ?: return
        val listId = WidgetSync.state(context, glanceId)[WidgetKeys.listId] ?: return

        Pending.add(context, listId, itemId, checked)
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[WidgetKeys.listJson]?.let { prefs[WidgetKeys.listJson] = ListDetail.withChecked(it, itemId, checked) }
            prefs[WidgetKeys.pending] = Pending.count(context, listId)
        }
        ListWidget().update(context, glanceId)

        // Send it from the background as soon as there's a connection; that also reloads the
        // widgets, or marks them offline. (A widget tap must finish quickly, so it doesn't wait here.)
        SyncWorker.sendNow(context)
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
