package com.example.settlr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SurfaceContainer

/**
 * Two-step password reset: send a one-time code to the e-mail address, then enter the code
 * with a new password. A successful reset signs the user in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordResetSheet(
    initialEmail: String,
    onRequestCode: (email: String, onResult: (Result<String>) -> Unit) -> Unit,
    onReset: (email: String, code: String, password: String, confirm: String, onResult: (Result<String>) -> Unit) -> Unit,
    onDismissRequest: () -> Unit
) {
    var email by remember { mutableStateOf(initialEmail.trim()) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val showResult: (Result<String>) -> Unit = { result ->
        isLoading = false
        isError = result.isFailure
        message = result.fold({ it }, { it.message ?: "Wystąpił błąd" })
    }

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
            Text("Resetowanie hasła", color = OnSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                if (codeSent) {
                    "Wpisz kod z wiadomości e-mail i ustaw nowe hasło."
                } else {
                    "Wyślemy jednorazowy kod na adres e-mail Twojego konta."
                },
                color = OnSurfaceVariant,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(20.dp))

            InputField(
                label = "Adres e-mail",
                value = email,
                onValueChange = { email = it },
                placeholder = "jan.kowalski@email.com",
                leadingIcon = Icons.Outlined.Email,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )

            if (codeSent) {
                Spacer(Modifier.height(16.dp))
                InputField(
                    label = "Kod z e-maila",
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(10) },
                    placeholder = "123456",
                    leadingIcon = Icons.Outlined.Key,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                Spacer(Modifier.height(16.dp))
                InputField(
                    label = "Nowe hasło",
                    value = password,
                    onValueChange = { password = it },
                    placeholder = "Minimum 8 znaków",
                    leadingIcon = Icons.Outlined.Lock,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                Spacer(Modifier.height(16.dp))
                InputField(
                    label = "Powtórz nowe hasło",
                    value = confirm,
                    onValueChange = { confirm = it },
                    leadingIcon = Icons.Outlined.Lock,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
            }

            message?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = if (isError) ExpenseRed else ElectricEmerald, fontSize = 13.sp)
            }

            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                text = if (codeSent) "Ustaw nowe hasło" else "Wyślij kod",
                isLoading = isLoading,
                onClick = {
                    if (isLoading) return@PrimaryButton
                    isLoading = true
                    message = null
                    if (codeSent) {
                        onReset(email, code, password, confirm) { result ->
                            showResult(result)
                            if (result.isSuccess) onDismissRequest()
                        }
                    } else {
                        onRequestCode(email) { result ->
                            showResult(result)
                            if (result.isSuccess) codeSent = true
                        }
                    }
                }
            )
            if (codeSent) {
                TextButton(
                    onClick = {
                        isLoading = true
                        message = null
                        onRequestCode(email, showResult)
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Wyślij kod ponownie", color = ElectricEmerald)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
