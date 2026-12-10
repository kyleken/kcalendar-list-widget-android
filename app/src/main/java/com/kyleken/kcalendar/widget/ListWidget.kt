package com.kyleken.kcalendar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import com.kyleken.kcalendar.R
import java.text.DateFormat
import java.util.Date
import com.kyleken.kcalendar.data.Kc
import com.kyleken.kcalendar.data.ListDetail
import com.kyleken.kcalendar.data.ListItem
import com.kyleken.kcalendar.ui.MainActivity
import com.kyleken.kcalendar.ui.WidgetConfigActivity

class ListWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ListWidget()
}

class ListWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)

        // A widget pinned from the app's "Put on home screen" button takes that list.
        if (WidgetSync.state(context, id)[WidgetKeys.listId] == null) {
            Kc.takePendingPin(context)?.let { listId ->
                updateAppWidgetState(context, id) { it[WidgetKeys.listId] = listId }
            }
        }

        // Fetch a fresh copy when this one is old (this also runs on Android's 30-minute update).
        val state = WidgetSync.state(context, id)
        val triedAt = state[WidgetKeys.triedAt] ?: 0L
        if (state[WidgetKeys.listId] != null && System.currentTimeMillis() - triedAt > WidgetSync.STALE_MS) {
            WidgetSync.refresh(context, id)
        }

        val chooseList = actionStartActivity(
            Intent(context, WidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )

        provideContent {
            GlanceTheme {
                Content(currentState<Preferences>(), chooseList)
            }
        }
    }
}

@Composable
private fun Content(state: Preferences, chooseList: Action) {
    val listId = state[WidgetKeys.listId]
    val detail = state[WidgetKeys.listJson]?.let { runCatching { ListDetail.fromJson(it) }.getOrNull() }
    val error = state[WidgetKeys.error]

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (listId == null) {
            Box(
                modifier = GlanceModifier.fillMaxSize().clickable(chooseList),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (error?.let { "$it\n" } ?: "") + "Tap to choose a list",
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp),
                )
            }
        } else {
            ListBody(detail, listId, error, statusLine(state), state[WidgetKeys.showDone] ?: false)
        }
    }
}

@Composable
private fun ListBody(detail: ListDetail?, listId: String, error: String?, status: String?, showDone: Boolean) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Header(detail, listId)

        if (error == null && status != null) {
            Text(
                text = status,
                modifier = GlanceModifier.padding(bottom = 4.dp),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                maxLines = 2,
            )
        }

        if (error != null) {
            Text(
                text = error,
                modifier = GlanceModifier.padding(bottom = 4.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                style = TextStyle(color = GlanceTheme.colors.error, fontSize = 12.sp),
                maxLines = 2,
            )
        }

        when {
            detail == null -> Text(
                text = "Loading…",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
            )
            detail.items.isEmpty() -> Text(
                text = "Nothing on this list.",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
            )
            else -> {
                val rows = widgetRows(detail, showDone)
                LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    items(rows, itemId = { it.key.hashCode().toLong() }) { row ->
                        when (row) {
                            is WidgetRow.Aisle -> Text(
                                text = row.name,
                                modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            )
                            is WidgetRow.Cart -> Text(
                                text = (if (showDone) "▾ " else "▸ ") + "${row.title} (${row.count})",
                                modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)
                                    .clickable(actionRunCallback<ToggleCartAction>()),
                                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            )
                            is WidgetRow.Entry -> ItemRow(row.item)
                        }
                    }
                }
            }
        }
    }
}

/**
 * A quiet grey line under the title about connection and sync, or null when all is well:
 * "No signal · list from 6:42 PM · 3 ticks will sync" or "2 ticks waiting to sync".
 */
private fun statusLine(state: Preferences): String? {
    val waiting = state[WidgetKeys.pending] ?: 0
    val ticks = if (waiting == 1) "1 tick" else "$waiting ticks"
    if (state[WidgetKeys.offline] == true) {
        val at = state[WidgetKeys.fetchedAt]?.let { " · list from " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: ""
        return "No signal$at" + if (waiting > 0) " · $ticks will sync" else ""
    }
    return if (waiting > 0) "$ticks waiting to sync" else null
}

/** One row of the widget's list: an aisle heading, an item, or the "In the cart" heading. */
private sealed class WidgetRow(val key: String) {
    class Aisle(val name: String, id: String) : WidgetRow("aisle:$id")
    class Entry(val item: ListItem) : WidgetRow("item:${item.id}")
    class Cart(val title: String, val count: Int) : WidgetRow("cart")
}

/** The same layout as the wall display: aisles in store order, then the ticked items, folded away unless opened. */
private fun widgetRows(detail: ListDetail, showDone: Boolean): List<WidgetRow> {
    val rows = mutableListOf<WidgetRow>()
    for (g in detail.aisleGroups()) {
        if (g.name.isNotEmpty()) rows.add(WidgetRow.Aisle(g.name, g.id))
        g.items.forEach { rows.add(WidgetRow.Entry(it)) }
    }
    val done = detail.checkedItems()
    if (done.isNotEmpty()) {
        rows.add(WidgetRow.Cart(detail.checkedTitle, done.size))
        if (showDone) done.forEach { rows.add(WidgetRow.Entry(it)) }
    }
    return rows
}

@Composable
private fun ItemRow(item: ListItem) {
    CheckBox(
        checked = item.checked,
        onCheckedChange = actionRunCallback<ToggleItemAction>(
            actionParametersOf(ItemIdKey to item.id, CheckedKey to !item.checked),
        ),
        text = item.label,
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 1.dp),
        style = TextStyle(
            color = if (item.checked) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
            fontSize = 15.sp,
            textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
        ),
        maxLines = 2,
    )
}

@Composable
private fun Header(detail: ListDetail?, listId: String) {
    val openApp = actionStartActivity<MainActivity>(actionParametersOf(OpenListKey to listId))
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = detail?.let { "${it.summary.icon} ${it.summary.name}" } ?: "Kcalendar",
            modifier = GlanceModifier.defaultWeight().clickable(openApp),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        if (detail != null) {
            Text(
                text = "${detail.summary.open} left",
                modifier = GlanceModifier.padding(horizontal = 6.dp).clickable(openApp),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            )
        }
        Image(
            provider = ImageProvider(R.drawable.ic_refresh),
            contentDescription = "Refresh",
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
            modifier = GlanceModifier.size(32.dp).padding(4.dp).clickable(actionRunCallback<RefreshAction>()),
        )
    }
}
