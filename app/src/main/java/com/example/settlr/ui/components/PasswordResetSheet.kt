package com.example.settlr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SurfaceContainer

/** Asks for the account's e-mail and sends a password reset link that opens the app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordResetSheet(
    initialEmail: String,
    onRequestLink: (email: String, onResult: (Result<String>) -> Unit) -> Unit,
    onDismissRequest: () -> Unit
) {
    var email by remember { mutableStateOf(initialEmail.trim()) }
    var linkSent by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    PasswordSheetScaffold(
        title = "Resetowanie hasła",
        subtitle = "Wyślemy link na adres e-mail Twojego konta. Otwórz go na tym telefonie, a aplikacja poprosi o nowe hasło.",
        onDismissRequest = onDismissRequest
    ) {
        InputField(
            label = "Adres e-mail",
            value = email,
            onValueChange = { email = it },
            placeholder = "jan.kowalski@email.com",
            leadingIcon = Icons.Outlined.Email,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )
        SheetMessage(message, isError)
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = if (linkSent) "Wyślij link ponownie" else "Wyślij link",
            isLoading = isLoading,
            onClick = {
                if (isLoading) return@PrimaryButton
                isLoading = true
                message = null
                onRequestLink(email) { result ->
                    isLoading = false
                    isError = result.isFailure
                    message = result.fold({ it }, { it.message ?: "Wystąpił błąd" })
                    if (result.isSuccess) linkSent = true
                }
            }
        )
    }
}

/** Shown after the reset link opened the app: choose the new password. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPasswordSheet(
    onSave: (password: String, confirm: String, onResult: (Result<String>) -> Unit) -> Unit,
    onDismissRequest: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val transformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation()

    PasswordSheetScaffold(
        title = "Ustaw nowe hasło",
        subtitle = "Po zapisaniu zalogujemy Cię nowym hasłem.",
        onDismissRequest = { if (!isLoading) onDismissRequest() }
    ) {
        InputField(
            label = "Nowe hasło",
            value = password,
            onValueChange = { password = it },
            placeholder = "Minimum 8 znaków",
            leadingIcon = Icons.Outlined.Lock,
            visualTransformation = transformation,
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        Spacer(Modifier.height(16.dp))
        InputField(
            label = "Powtórz nowe hasło",
            value = confirm,
            onValueChange = { confirm = it },
            leadingIcon = Icons.Outlined.Lock,
            visualTransformation = transformation,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        SheetMessage(error, isError = true)
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = "Zapisz nowe hasło",
            isLoading = isLoading,
            onClick = {
                if (isLoading) return@PrimaryButton
                isLoading = true
                error = null
                onSave(password, confirm) { result ->
                    isLoading = false
                    error = result.exceptionOrNull()?.let { it.message ?: "Wystąpił błąd" }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PasswordSheetScaffold(
    title: String,
    subtitle: String,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Text(title, color = OnSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = OnSurfaceVariant, fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SheetMessage(message: String?, isError: Boolean) {
    if (message == null) return
    Spacer(Modifier.height(12.dp))
    Text(message, color = if (isError) ExpenseRed else ElectricEmerald, fontSize = 13.sp)
}
