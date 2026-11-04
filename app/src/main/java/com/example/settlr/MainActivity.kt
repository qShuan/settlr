package com.example.settlr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.settlr.ui.screens.AuthScreen
import com.example.settlr.ui.screens.MainScreen
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.Background

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Background
                ) {
                    var isLoggedIn by rememberSaveable { mutableStateOf(false) }
                    if (isLoggedIn) {
                        MainScreen()
                    } else {
                        AuthScreen(
                            onLoginClick = { _, _ -> isLoggedIn = true },
                            onRegisterClick = { _, _, _ -> isLoggedIn = true }
                        )
                    }
                }
            }
        }
    }
}