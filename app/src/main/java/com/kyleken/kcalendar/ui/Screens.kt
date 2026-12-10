package com.kyleken.kcalendar.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kyleken.kcalendar.data.Kc
import com.kyleken.kcalendar.data.KcException
import com.kyleken.kcalendar.data.ListCache
import com.kyleken.kcalendar.data.ListDetail
import com.kyleken.kcalendar.data.ListItem
import com.kyleken.kcalendar.data.ListSummary
import com.kyleken.kcalendar.data.NotSignedInException
import com.kyleken.kcalendar.data.OfflineException
import com.kyleken.kcalendar.data.Pending
import com.kyleken.kcalendar.data.SyncWorker
import com.kyleken.kcalendar.widget.ListWidgetReceiver
import com.kyleken.kcalendar.widget.WidgetSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Work that should finish even if the screen closes, such as redrawing widgets. */
val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

fun refreshWidgets(context: Context, listId: String? = null) {
    val app = context.applicationContext
    AppScope.launch { runCatching { WidgetSync.refreshAll(app, listId) } }
}

@Composable
fun KcTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

// ---------------------------------------------------------------- Sign in

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreen(onSignedIn: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var server by remember { mutableStateOf(Kc.server(ctx).ifBlank { "http://umbrel.local:18070" }) }
    var email by remember { mutableStateOf(Kc.email(ctx)) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                Kc.signIn(ctx, server, email, password)
                refreshWidgets(ctx)
                onSignedIn()
            } catch (e: KcException) {
                error = e.message
            } catch (e: Exception) {
                error = "That server address doesn't look right."
            } finally {
                busy = false
            }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Sign in to Kcalendar") }) }) { pad ->
        Column(
            modifier = Modifier.padding(pad).padding(20.dp).fillMaxSize().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Use the same email and password you use for Kcalendar.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = server, onValueChange = { server = it },
                label = { Text("Kcalendar address") },
                supportingText = { Text("At home: http://umbrel.local:18070 or your Umbrel's IP with :18070. Away: your Tailscale address.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = email, onValueChange = { email = it },
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password, onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { submit() },
                enabled = !busy && server.isNotBlank() && email.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "Signing in…" else "Sign in") }
        }
    }
}

// ---------------------------------------------------------------- All lists

/**
 * Every Kcalendar list. Used by the app's home screen and by the "choose a list" screen
 * that opens when a widget is added.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListsScreen(
    title: String,
    intro: String,
    onPick: (ListSummary) -> Unit,
    onSignedOut: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val ctx = LocalContext.current
    var lists by remember { mutableStateOf<List<ListSummary>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        error = null
        try {
            lists = Kc.api(ctx).lists()
        } catch (e: NotSignedInException) {
            Kc.forgetSession(ctx)
            onSignedOut()
        } catch (e: KcException) {
            error = e.message
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                actions = {
                    IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") }
                    actions()
                },
            )
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text(intro, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp)) }
            error?.let { msg -> item { Text(msg, color = MaterialTheme.colorScheme.error) } }
            val l = lists
            if (l == null && error == null) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
            }
            items(l.orEmpty(), key = { it.id }) { list ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onPick(list) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(list.icon, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.padding(start = 12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(list.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${list.open} to get" + if (list.done > 0) " · ${list.done} ticked" else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- One list

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(listId: String, onBack: () -> Unit, onSignedOut: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Start from the saved copy (with any ticks made offline), so the list shows even with no signal.
    var detail by remember {
        mutableStateOf(ListCache.get(ctx, listId)?.let { runCatching { ListDetail.fromJson(Pending.overlay(ctx, listId, it)) }.getOrNull() })
    }
    var error by remember { mutableStateOf<String?>(null) }
    var offline by remember { mutableStateOf(false) }
    var waiting by remember { mutableIntStateOf(Pending.count(ctx, listId)) }
    var newItem by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    // Folded by default, like the wall display.
    var showDone by remember { mutableStateOf(false) }

    /** Sends ticks made offline, then loads the list from Kcalendar (or keeps the saved copy). */
    suspend fun load() {
        val flush = Pending.flush(ctx)
        try {
            if (flush.offline) throw OfflineException()
            val json = Kc.api(ctx).listJson(listId)
            ListCache.save(ctx, listId, json)
            detail = ListDetail.fromJson(Pending.overlay(ctx, listId, json))
            offline = false
            error = flush.rejected
        } catch (e: OfflineException) {
            offline = true
        } catch (e: NotSignedInException) {
            Kc.forgetSession(ctx)
            onSignedOut()
        } catch (e: KcException) {
            error = e.message
        }
        waiting = Pending.count(ctx, listId)
        if (Pending.count(ctx) > 0) SyncWorker.schedule(ctx)
    }

    /** Ticks or unticks: saved on the phone at once, sent now or when there's signal. */
    fun tick(item: ListItem, checked: Boolean) {
        Pending.add(ctx, listId, item.id, checked)
        detail = detail?.withChecked(item.id, checked)
        waiting = Pending.count(ctx, listId)
        scope.launch {
            load()
            refreshWidgets(ctx, listId)
        }
    }

    /** Adding and clearing need Kcalendar itself, so they wait for a connection. */
    fun change(block: suspend () -> Unit) {
        scope.launch {
            error = null
            try {
                block()
                load()
                refreshWidgets(ctx, listId)
            } catch (e: OfflineException) {
                offline = true
                error = "That needs a connection. Ticking items works offline."
            } catch (e: NotSignedInException) {
                Kc.forgetSession(ctx)
                onSignedOut()
            } catch (e: KcException) {
                error = e.message
            }
        }
    }

    LaunchedEffect(reload) { load() }

    fun add() {
        val text = newItem.trim()
        if (text.isEmpty()) return
        newItem = ""
        change { Kc.api(ctx).addItem(listId, text) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(detail?.let { "${it.summary.icon} ${it.summary.name}" } ?: "List") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newItem, onValueChange = { newItem = it },
                    label = { Text("Add an item, like \"2 lb chicken\"") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.padding(start = 8.dp))
                Button(onClick = { add() }, enabled = newItem.isNotBlank()) { Text("Add") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
            val ticks = if (waiting == 1) "1 tick" else "$waiting ticks"
            val status = when {
                offline && detail == null -> null
                offline -> "No signal. Showing the list from " +
                    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ListCache.savedAt(ctx, listId))) +
                    if (waiting > 0) ". $ticks will sync when you're back online." else ". Ticks you make are saved and sync later."
                waiting > 0 -> "$ticks waiting to sync."
                else -> null
            }
            status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            val d = detail
            if (d == null) {
                Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                    if (offline) {
                        Text("No signal, and this list isn't saved on the phone yet. Open it once with a connection and it will work offline after that.")
                    } else {
                        CircularProgressIndicator()
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f)) {
                    if (d.items.isEmpty()) {
                        item { Text("Nothing on this list yet.", modifier = Modifier.padding(16.dp)) }
                    }
                    for (g in d.aisleGroups()) {
                        if (g.name.isNotEmpty()) {
                            item(key = "aisle:${g.id}") {
                                Text(
                                    g.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp),
                                )
                            }
                        }
                        items(g.items, key = { it.id }) { item -> ItemRow(item) { i, c -> tick(i, c) } }
                    }
                    val done = d.checkedItems()
                    if (done.isNotEmpty()) {
                        item(key = "cart") {
                            Text(
                                (if (showDone) "▾ " else "▸ ") + "${d.checkedTitle} (${done.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().clickable { showDone = !showDone }
                                    .padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                            )
                        }
                        if (showDone) items(done, key = { it.id }) { item -> ItemRow(item) { i, c -> tick(i, c) } }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (d.summary.done > 0) {
                        TextButton(onClick = { change { Kc.api(ctx).clearChecked(listId) } }) {
                            Text("Clear ${d.summary.done} ticked")
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = { pinWidget(ctx, listId) }) { Text("Put on home screen") }
                }
            }
        }
    }
}

@Composable
private fun ItemRow(item: ListItem, onTick: (ListItem, Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTick(item, !item.checked) }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = item.checked,
            onCheckedChange = { c -> onTick(item, c) },
        )
        Text(
            item.label,
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (item.checked) TextDecoration.LineThrough else null,
            color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Asks the launcher to add a widget for this list (Android 8+, if the launcher allows it). */
private fun pinWidget(ctx: Context, listId: String) {
    val mgr = AppWidgetManager.getInstance(ctx)
    if (!mgr.isRequestPinAppWidgetSupported) {
        android.widget.Toast.makeText(
            ctx,
            "Long-press your home screen, tap Widgets, and find Kcalendar Lists.",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        return
    }
    Kc.setPendingPin(ctx, listId)
    mgr.requestPinAppWidget(ComponentName(ctx, ListWidgetReceiver::class.java), null, null)
}
