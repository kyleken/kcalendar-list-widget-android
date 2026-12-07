package com.kyleken.kcalendar.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kyleken.kcalendar.data.Kc
import kotlinx.coroutines.launch

/** The app: sign in, see your Kcalendar lists, open one to tick or add items. */
class MainActivity : ComponentActivity() {

    private var signedIn by mutableStateOf(false)
    private var openListId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        signedIn = Kc.isSignedIn(this)
        openListId = intent.getStringExtra(EXTRA_LIST_ID)
        // Opening the app is a good moment to bring the widgets up to date.
        if (signedIn) refreshWidgets(this)

        setContent {
            KcTheme {
                val scope = rememberCoroutineScope()
                val listId = openListId
                when {
                    !signedIn -> SignInScreen(onSignedIn = { signedIn = true })
                    listId != null -> {
                        BackHandler { openListId = null }
                        ListScreen(
                            listId = listId,
                            onBack = { openListId = null },
                            onSignedOut = { signedIn = false },
                        )
                    }
                    else -> ListsScreen(
                        title = "Your lists",
                        intro = "Tap a list to tick or add items. To put one on your home screen, open it and tap " +
                            "\"Put on home screen\", or long-press your home screen, tap Widgets, and drag out \"Kcalendar list\".",
                        onPick = { openListId = it.id },
                        onSignedOut = { signedIn = false },
                        actions = {
                            TextButton(onClick = {
                                scope.launch {
                                    Kc.signOut(this@MainActivity)
                                    signedIn = false
                                    refreshWidgets(this@MainActivity)
                                }
                            }) { Text("Sign out") }
                        },
                    )
                }
            }
        }
    }

    /** The widget's title was tapped while the app was already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_LIST_ID)?.let { openListId = it }
        signedIn = Kc.isSignedIn(this)
    }

    companion object {
        /** Matches the widget's OpenListKey, which Glance passes as an intent extra. */
        const val EXTRA_LIST_ID = "listId"
    }
}
