package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.Mint
import com.example.settlr.ui.theme.TextSecondary

@Composable
fun AuthScreen(
    modifier: Modifier = Modifier,
    initialMode: AuthMode = AuthMode.LOGIN,
    onLoginClick: (emailOrUsername: String, password: String) -> Unit = { _, _ -> },
    onRegisterClick: (username: String, email: String, password: String) -> Unit = { _, _, _ -> },
    onForgotPasswordClick: () -> Unit = {},
    onGoogleAuthClick: () -> Unit = {},
    onBiometricAuthClick: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onPrivacyClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    var authMode by remember { mutableStateOf(initialMode) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Logo i tytul aplikacji
            LogoBadge()

            Spacer(modifier = Modifier.height(28.dp))

            // 2. Zaloguj / Utworz konto
            SegmentedTab(
                selectedMode = authMode,
                onModeSelected = { authMode = it }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // 3. Formularz rejestracji: Nazwa uzytkownika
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

            // 4. Formularz email / login
            InputField(
                label = if (authMode == AuthMode.LOGIN) "Adres e-mail lub nazwa użytkownika" else "Adres e-mail",
                value = email,
                onValueChange = { email = it },
                placeholder = if (authMode == AuthMode.LOGIN) "jan.kowalski@email.com lub jankowalski" else "jan.kowalski@email.com",
                leadingIcon = Icons.Outlined.Email,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (authMode == AuthMode.LOGIN) KeyboardType.Text else KeyboardType.Email,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 5. Formularz hasla
            InputField(
                label = "Hasło",
                value = password,
                onValueChange = { password = it },
                placeholder = if (authMode == AuthMode.LOGIN) "Wprowadź hasło" else "Minimum 8 znaków",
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
                            tint = TextSecondary,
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

            // 6. Przyciski glowne
            val buttonText = if (authMode == AuthMode.LOGIN) {
                "Zaloguj się do Settlr"
            } else {
                "Utwórz konto w Settlr"
            }

            PrimaryButton(
                text = buttonText,
                onClick = {
                    focusManager.clearFocus()
                    if (authMode == AuthMode.LOGIN) {
                        onLoginClick(email, password)
                        Toast.makeText(context, "Logowanie do Settlr...", Toast.LENGTH_SHORT).show()
                    } else {
                        onRegisterClick(username, email, password)
                        Toast.makeText(context, "Rejestracja konta...", Toast.LENGTH_SHORT).show()
                    }
                }
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 7. Lub kontynuuj przez
            DividerText()

            Spacer(modifier = Modifier.height(18.dp))

            // 8. Google, biometria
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
                            tint = Mint,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        onBiometricAuthClick()
                        Toast.makeText(context, "Autoryzacja biometryczna...", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 9. Baner informatyjny
            SecurityBanner()

            Spacer(modifier = Modifier.height(24.dp))

            // 10. Regulamin, polityka prywatnosci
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
