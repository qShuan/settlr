package com.example.settlr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.settlr.data.local.BiometricLockController
import com.example.settlr.data.local.NotificationHelper
import com.example.settlr.data.local.NotificationSyncScheduler
import com.example.settlr.ui.screens.AuthScreen
import com.example.settlr.ui.screens.MainScreen
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.viewmodels.AuthViewModel

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                SettlrApp()
            }
        }
    }
}

@Composable
fun SettlrApp() {
    val context = LocalContext.current
    val startupPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            results[Manifest.permission.POST_NOTIFICATIONS] == true
        ) {
            NotificationHelper.ensureChannel(context)
        }
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("app_startup_prefs", Context.MODE_PRIVATE)
        val permissionsToRequest = mutableListOf<String>()

        val contactsPrompted = prefs.getBoolean("contacts_permission_prompted", false)
        val hasContactsPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!contactsPrompted && !hasContactsPermission) {
            permissionsToRequest.add(Manifest.permission.READ_CONTACTS)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notificationsPrompted = prefs.getBoolean("notifications_permission_prompted", false)
            val hasNotificationsPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!notificationsPrompted && !hasNotificationsPermission) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            prefs.edit().apply {
                if (Manifest.permission.READ_CONTACTS in permissionsToRequest) {
                    putBoolean("contacts_permission_prompted", true)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    Manifest.permission.POST_NOTIFICATIONS in permissionsToRequest
                ) {
                    putBoolean("notifications_permission_prompted", true)
                }
            }.apply()
            try {
                BiometricLockController.suppressNextBackgroundLock()
                startupPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
            } catch (_: Exception) {
                BiometricLockController.consumeBackgroundLockSuppression()
                // Ignored if system permission dialog is unavailable on the device
            }
        }
    }

    val viewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.provideFactory(context.applicationContext)
    )
    val uiState by viewModel.uiState.collectAsState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = SurfaceBase
    ) {
        AnimatedContent(
            targetState = uiState.authenticatedUser != null,
            transitionSpec = {
                fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
            },
            label = "AuthNavTransition"
        ) { isLoggedIn ->
            if (isLoggedIn) {
                MainScreen(
                    currentUser = uiState.authenticatedUser,
                    sessionToken = uiState.token,
                    requireInitialBiometricUnlock = uiState.isSessionRestored,
                    onUpdateAccountProfile = { newName, currentPassword, onResult ->
                        viewModel.updateAccountProfile(newName, currentPassword, onResult)
                    },
                    onUpdateEmail = { newEmail, currentPassword, onResult ->
                        viewModel.updateEmail(newEmail, currentPassword, onResult)
                    },
                    onUpdatePassword = { currentPassword, newPassword, confirmPassword, onResult ->
                        viewModel.updatePassword(currentPassword, newPassword, confirmPassword, onResult)
                    },
                    onLogout = {
                        NotificationSyncScheduler.cancel(context)
                        viewModel.logout()
                    }
                )
            } else {
                AuthScreen(
                    viewModel = viewModel,
                    onBiometricAuthClick = {
                        Toast.makeText(
                            context,
                            "Zaloguj się kontem i włącz odblokowanie odciskiem palca w Profilu",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }
}
