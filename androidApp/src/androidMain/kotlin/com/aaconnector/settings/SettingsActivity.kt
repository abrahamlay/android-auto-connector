package com.aaconnector.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.aaconnector.ConnectorApplication
import com.aaconnector.screens.SettingsScreen
import com.aaconnector.theme.AppTheme

/**
 * Standalone settings activity (can be launched from outside MainActivity).
 * For in-app navigation, use App composable with Screen.Settings instead.
 */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as? ConnectorApplication
        val store = app?.settingsStore

        if (store != null) {
            setContent {
                AppTheme {
                    SettingsScreen(
                        store = store,
                        onBack = { finish() }
                    )
                }
            }
        } else {
            finish()
        }
    }
}
