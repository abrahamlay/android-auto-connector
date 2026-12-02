package com.aaconnector.diagnostics

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.aaconnector.screens.DiagnosticsScreen
import com.aaconnector.theme.AppTheme

/**
 * Standalone diagnostics activity (can be launched from outside MainActivity).
 * For in-app navigation, use App composable with Screen.Diagnostics instead.
 */
class ConnectionDiagnosticsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            AppTheme {
                DiagnosticsScreen(onBack = { finish() })
            }
        }
    }
}
