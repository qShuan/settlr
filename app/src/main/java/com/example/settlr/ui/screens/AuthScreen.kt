package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.settlr.ui.components.AuthMode
import com.example.settlr.ui.components.DividerText
import com.example.settlr.ui.components.GoogleIcon
import com.example.settlr.ui.components.InputField
import com.example.settlr.ui.components.LogoBadge
import com.example.settlr.ui.components.PrimaryButton
import com.example.settlr.ui.components.SecurityBanner
import com.example.settlr.ui.components.SegmentedTab
import com.example.settlr.ui.components.SocialButton
import com.example.settlr.ui.components.TermsFooter
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.viewmodels.AuthViewModel
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.BadgeRedBg
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.adaptiveContentWidth

/** Sign-in is a short, single-purpose form, so it stays phone-sized on tablets. */
private val AuthFormWidth = 480.dp

@Composable
fun AuthScreen(
    modifier: Modifier = Modifier,
    initialMode: AuthMode = AuthMode.LOGIN,
    viewModel: AuthViewModel = viewModel(),
    onForgotPasswordClick: () -> Unit = {},
    onGoogleAuthClick: () -> Unit = {},
    onBiometricAuthClick: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onPrivacyClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    val uiState by viewModel.uiState.collectAsState()

    var authMode by remember { mutableStateOf(initialMode) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.checkServerHealth()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceBase)
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .adaptiveContentWidth(AuthFormWidth)
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Logo and app title
            LogoBadge()

            Spacer(modifier = Modifier.height(20.dp))

            // Supabase connection status indicator
            if (uiState.isServerConnected != null) {
                val isConnected = uiState.isServerConnected == true
                val statusText = if (isConnected) "Supabase REST API: Połączono" else "Supabase: Brak połączenia"
                val pillBg = if (isConnected) AccentGreenContainer else BadgeRedBg
                val pillBorder = if (isConnected) ElectricEmerald else ExpenseRed

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(pillBg)
                        .border(1.dp, pillBorder.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(pillBorder)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusText,
                        color = pillBorder,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 2. Login / create an account
            SegmentedTab(
                selectedMode = authMode,
                onModeSelected = {
                    authMode = it
                    viewModel.clearMessages()
                }
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Success or error message from the Supabase server
            AnimatedVisibility(
                visible = uiState.errorMessage != null || uiState.successMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val isSuccess = uiState.successMessage != null
                val messageText = uiState.successMessage ?: uiState.errorMessage ?: ""
                val bannerBg = if (isSuccess) AccentGreenContainer else BadgeRedBg
                val bannerBorder = if (isSuccess) ElectricEmerald else ExpenseRed
                val iconColor = if (isSuccess) ElectricEmerald else ExpenseRed

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bannerBg)
                        .border(1.dp, bannerBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isSuccess) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = messageText,
                        color = OnSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 3. Registration form: User name
            if (authMode == AuthMode.REGISTER) {
                InputField(
                    label = "Nazwa użytkownika",
                    value = username,
                    onValueChange = { username = it },
                    placeholder = "jankowalski",
                    leadingIcon = Icons.Outlined.Person,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))
            }

            // 4. Login / registration email field
            InputField(
                label = "Adres e-mail",
                value = email,
                onValueChange = { email = it },
                placeholder = "jan.kowalski@email.com",
                leadingIcon = Icons.Outlined.Email,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 5. Password form
            InputField(
                label = "Hasło",
                value = password,
                onValueChange = { password = it },
                placeholder = if (authMode == AuthMode.LOGIN) "Wprowadź hasło" else "Minimum 6 znaków",
                leadingIcon = Icons.Outlined.Lock,
                trailingLabel = if (authMode == AuthMode.LOGIN) "Zapomniałeś hasła?" else null,
                onTrailingLabelClick = {
                    onForgotPasswordClick()
                    Toast.makeText(context, "Resetowanie hasła...", Toast.LENGTH_SHORT).show()
                },
                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                        Icon(
                            imageVector = if (isPasswordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (isPasswordVisible) "Ukryj hasło" else "Pokaż hasło",
                            tint = OnSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() }
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            // 6. Primary button
            val buttonText = if (authMode == AuthMode.LOGIN) {
                "Zaloguj się do Settlr"
            } else {
                "Utwórz konto w Settlr"
            }

            PrimaryButton(
                text = buttonText,
                isLoading = uiState.isLoading,
                onClick = {
                    focusManager.clearFocus()
                    if (authMode == AuthMode.LOGIN) {
                        viewModel.login(identifier = email, password = password)
                    } else {
                        viewModel.register(username = username, email = email, password = password)
                    }
                }
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 7. Or continue via
            DividerText()

            Spacer(modifier = Modifier.height(18.dp))

            // 8. Google, biometrics
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SocialButton(
                    title = "Google",
                    icon = { GoogleIcon() },
                    onClick = {
                        onGoogleAuthClick()
                        Toast.makeText(context, "Logowanie z Google...", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                )

                SocialButton(
                    title = "Biometria",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            tint = ElectricEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        onBiometricAuthClick()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 9. Information banner
            SecurityBanner()

            Spacer(modifier = Modifier.height(24.dp))

            // 10. Terms and conditions, privacy policy
            TermsFooter(
                onTermsClick = {
                    onTermsClick()
                    Toast.makeText(context, "Regulamin serwisu Settlr", Toast.LENGTH_SHORT).show()
                },
                onPrivacyClick = {
                    onPrivacyClick()
                    Toast.makeText(context, "Polityka prywatności Settlr", Toast.LENGTH_SHORT).show()
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Preview(name = "Logowanie", showBackground = true, backgroundColor = 0xFF0C1015)
@Composable
fun AuthScreenLoginPreview() {
    AppTheme {
        AuthScreen(initialMode = AuthMode.LOGIN)
    }
}

@Preview(name = "Rejestracja", showBackground = true, backgroundColor = 0xFF0C1015)
@Composable
fun AuthScreenRegisterPreview() {
    AppTheme {
        AuthScreen(initialMode = AuthMode.REGISTER)
    }
}