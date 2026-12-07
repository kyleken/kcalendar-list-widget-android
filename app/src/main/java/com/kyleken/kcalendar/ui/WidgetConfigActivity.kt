package com.kyleken.kcalendar.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.kyleken.kcalendar.data.Kc
import com.kyleken.kcalendar.widget.WidgetSync
import kotlinx.coroutines.launch

/**
 * Opens when a widget is added (and when it is reconfigured, or its "Tap to choose a list" is
 * tapped). Signs in if needed, then asks which list the widget should show.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var signedIn by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        // Backing out without choosing cancels adding the widget.
        setResult(RESULT_CANCELED, result)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        signedIn = Kc.isSignedIn(this)
        setContent {
            KcTheme {
                if (!signedIn) {
                    SignInScreen(onSignedIn = { signedIn = true })
                } else {
                    ListsScreen(
                        title = "Choose a list",
                        intro = "Which list should this widget show?",
                        onPick = { list ->
                            lifecycleScope.launch {
                                Kc.setPendingPin(this@WidgetConfigActivity, null)
                                val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)
                                WidgetSync.assign(this@WidgetConfigActivity, glanceId, list.id)
                                setResult(RESULT_OK, result)
                                finish()
                            }
                        },
                        onSignedOut = { signedIn = false },
                    )
                }
            }
        }
    }
}
