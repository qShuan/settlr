package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.settlr.ui.components.BottomNavBar
import com.example.settlr.ui.components.NavDestination
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.TextSecondary

@Composable
fun MainScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf(NavDestination.GROUPS) }

    Scaffold(
        modifier = modifier,
        containerColor = Background,
        bottomBar = {
            BottomNavBar(
                selected = selected,
                onDestinationSelected = { selected = it },
                onAddExpenseClick = {
                    Toast.makeText(context, "Dodawanie wydatku...", Toast.LENGTH_SHORT).show()
                }
            )
        }
    ) { padding ->
        // Placeholder until the destination screens exist.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            Text(text = selected.label, color = TextSecondary)
        }
    }
}
