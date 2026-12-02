package com.example.settlr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import com.example.settlr.ui.components.NewPasswordSheet
import androidx.activity.viewModels
import android.widget.Toast
import android.content.Intent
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
import com.example.settlr.data.local.NotificationHelper
import com.example.settlr.data.local.NotificationSyncScheduler
import com.example.settlr.ui.screens.AuthScreen
import com.example.settlr.ui.screens.MainScreen
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.data.local.UserFriendsPreferences
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.ui.viewmodels.AuthViewModel

class MainActivity : FragmentActivity() {
    // Same instance as viewModel() inside SettlrApp: both use this activity's ViewModelStore
    private val authViewModel: AuthViewModel by viewModels {
        AuthViewModel.provideFactory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recreation (rotation) restores the intent, so only a fresh start reads the link
        if (savedInstanceState == null) {
            val link = intent?.dataString
            authViewModel.onPasswordRecoveryLink(link)
            authViewModel.onOAuthCallbackLink(link)
        }
        NotificationHelper.ensureChannel(this)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                SettlrApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val link = intent.dataString
        authViewModel.onPasswordRecoveryLink(link)
        authViewModel.onOAuthCallbackLink(link)
    }
}

@Composable
fun SettlrApp() {
    val context = LocalContext.current
    val viewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.provideFactory(context.applicationContext)
    )
    val uiState by viewModel.uiState.collectAsState()

    uiState.passwordRecovery?.let {
        NewPasswordSheet(
            onSave = { password, confirm, onResult ->
                viewModel.completePasswordReset(password, confirm) { result ->
                    onResult(result)
                    result.onSuccess { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
                }
            },
            onDismissRequest = viewModel::cancelPasswordRecovery
        )
    }

    // The login screen shows errors itself; signed-in users only see a broken reset link this way
    val isLoggedIn = uiState.authenticatedUser != null

    // Notifications are asked for once, after signing in, when they make sense. Contacts are asked
    // for only when the user picks someone from contacts (AddParticipantScreen).
    val notificationsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) NotificationHelper.ensureChannel(context)
    }
    LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        val prefs = context.getSharedPreferences("app_startup_prefs", Context.MODE_PRIVATE)
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission || prefs.getBoolean("notifications_permission_prompted", false)) return@LaunchedEffect
        prefs.edit().putBoolean("notifications_permission_prompted", true).apply()
        try {
            notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (_: Exception) {
            // Ignored if the system permission dialog is unavailable on the device
        }
    }
    LaunchedEffect(uiState.errorMessage, isLoggedIn) {
        val message = uiState.errorMessage
        if (isLoggedIn && message != null) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearMessages()
        }
    }

    // Every way of signing out (button, expired session, deleted account) stops background sync
    LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn) NotificationSyncScheduler.cancel(context)
    }

    // Keep Profile display name in sync with public.users used across Groups, Activity and Settlements
    LaunchedEffect(uiState.authenticatedUser?.id) {
        if (!uiState.authenticatedUser?.id.isNullOrBlank()) {
            viewModel.syncProfileNameFromCloud()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = SurfaceBase
    ) {
        // Keyed by the account, so signing in as someone else (e.g. through a password reset link)
        // starts the main screen and its view models from scratch
        AnimatedContent(
            targetState = uiState.authenticatedUser?.id,
            transitionSpec = {
                fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
            },
            label = "AuthNavTransition"
        ) { userId ->
            if (userId != null) {
                MainScreen(
                    currentUser = uiState.authenticatedUser?.takeIf { it.id == userId },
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
                    onLogout = viewModel::logout,
                    onDeleteAccount = { currentPassword, googleReauth, onResult ->
                        viewModel.deleteAccount(currentPassword, googleReauth) { result ->
                            if (result.isSuccess) {
                                UserProfilePreferences.clear(context, userId)
                                UserFriendsPreferences.clear(context, userId)
                            }
                            onResult(result)
                        }
                    }
                )
            } else {
                AuthScreen(viewModel = viewModel)
            }
        }
    }
}
