package com.aaconnector

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aaconnector.screens.HomeScreen
import com.aaconnector.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ConnectorApplication

        setContent {
            AppTheme {
                HomeScreen(
                    manager = app.connectionManager,
                    onNavigateSettings = { /* TODO: nav controller */ },
                    onNavigateDiagnostics = { /* TODO: nav controller */ }
                )
            }
        }
    }
}
