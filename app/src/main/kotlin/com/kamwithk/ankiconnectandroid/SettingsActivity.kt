package com.kamwithk.ankiconnectandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.kamwithk.ankiconnectandroid.ui.SettingsScreen
import com.kamwithk.ankiconnectandroid.ui.theme.AnkiconnectTheme

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AnkiconnectTheme {
                SettingsScreen(onBack = { finish() })
            }
        }
    }
}
