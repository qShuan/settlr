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
        if (savedInstanceState == null) authViewModel.onPasswordRecoveryLink(intent?.dataString)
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
        authViewModel.onPasswordRecoveryLink(intent.dataString)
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
                startupPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
            } catch (_: Exception) {
                // Ignored if system permission dialog is unavailable on the device
            }
        }
    }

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
                    onDeleteAccount = { currentPassword, onResult ->
                        viewModel.deleteAccount(currentPassword) { result ->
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
