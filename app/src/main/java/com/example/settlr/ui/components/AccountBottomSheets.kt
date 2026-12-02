package com.example.settlr.ui.components

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.settlr.data.local.findFragmentActivity
import com.example.settlr.data.remote.GoogleIdTokenResult
import com.example.settlr.data.remote.requestGoogleIdToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.PillBorder
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAccountNameBottomSheet(
    currentName: String,
    requiresPassword: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (String, String, (Result<String>) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var currentPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = SurfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Zmień nazwę użytkownika",
                color = OnSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (requiresPassword) {
                    "Potwierdź zmianę obecnym hasłem. Nowa nazwa będzie widoczna dla innych uczestników grup i znajomych."
                } else {
                    "Nowa nazwa będzie widoczna dla innych uczestników grup i znajomych."
                },
                color = OnSurfaceVariant,
                fontSize = 13.sp
            )

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorMessage = null
                },
                label = { Text("Nowa nazwa użytkownika", color = OnSurfaceVariant) },
                placeholder = { Text("np. Jan Kowalski", color = OnSurfaceMuted) },
                singleLine = true,
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                colors = accountTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            if (requiresPassword) {
                CurrentPasswordField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        errorMessage = null
                    },
                    passwordVisible = passwordVisible,
                    onToggleVisibility = { passwordVisible = !passwordVisible },
                    enabled = !isSaving
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage!!,
                    color = ExpenseRed,
                    fontSize = 12.sp
                )
            }

            SheetActionButtons(
                isSaving = isSaving,
                saveLabel = "Zapisz nazwę",
                onCancel = onDismiss,
                onSave = {
                    val trimmed = name.trim()
                    if (trimmed.isBlank()) {
                        errorMessage = "Nazwa użytkownika nie może być pusta"
                        return@SheetActionButtons
                    }
                    if (trimmed == currentName.trim()) {
                        errorMessage = "Nowa nazwa użytkownika jest taka sama jak obecna"
                        return@SheetActionButtons
                    }
                    if (requiresPassword && currentPassword.isBlank()) {
                        errorMessage = "Podaj obecne hasło"
                        return@SheetActionButtons
                    }
                    isSaving = true
                    errorMessage = null
                    onSave(trimmed, if (requiresPassword) currentPassword else "") { result ->
                        isSaving = false
                        result.onFailure { errorMessage = it.message ?: "Nie udało się zapisać zmian" }
                    }
                }
            )
        }
    }
}

@Composable
private fun CurrentPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    passwordVisible: Boolean,
    onToggleVisibility: () -> Unit,
    enabled: Boolean
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("Obecne hasło", color = OnSurfaceVariant) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = onToggleVisibility) {
                Icon(
                    imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (passwordVisible) "Ukryj hasło" else "Pokaż hasło",
                    tint = OnSurfaceVariant
                )
            }
        },
        shape = RoundedCornerShape(14.dp),
        colors = accountTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAccountEmailBottomSheet(
    currentEmail: String,
    onDismiss: () -> Unit,
    onSave: (String, String, (Result<String>) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var email by remember { mutableStateOf("") }
    var currentPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = SurfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Zmień adres e-mail",
                color = OnSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Potwierdź zmianę obecnym hasłem. Na nowy adres zostanie wysłany link weryfikacyjny.",
                color = OnSurfaceVariant,
                fontSize = 13.sp
            )

            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    errorMessage = null
                },
                label = { Text("Nowy adres e-mail", color = OnSurfaceVariant) },
                placeholder = { Text("jan@domena.pl", color = OnSurfaceMuted) },
                singleLine = true,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(14.dp),
                colors = accountTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            CurrentPasswordField(
                value = currentPassword,
                onValueChange = {
                    currentPassword = it
                    errorMessage = null
                },
                passwordVisible = passwordVisible,
                onToggleVisibility = { passwordVisible = !passwordVisible },
                enabled = !isSaving
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage!!,
                    color = ExpenseRed,
                    fontSize = 12.sp
                )
            }

            SheetActionButtons(
                isSaving = isSaving,
                saveLabel = "Zapisz e-mail",
                onCancel = onDismiss,
                onSave = {
                    val trimmed = email.trim()
                    if (!trimmed.contains("@") || !trimmed.substringAfter("@").contains(".")) {
                        errorMessage = "Podaj prawidłowy adres e-mail"
                        return@SheetActionButtons
                    }
                    if (trimmed.equals(currentEmail.trim(), ignoreCase = true)) {
                        errorMessage = "Nowy adres e-mail jest taki sam jak obecny"
                        return@SheetActionButtons
                    }
                    if (currentPassword.isBlank()) {
                        errorMessage = "Podaj obecne hasło"
                        return@SheetActionButtons
                    }
                    isSaving = true
                    errorMessage = null
                    onSave(trimmed, currentPassword) { result ->
                        isSaving = false
                        result.onFailure { errorMessage = it.message ?: "Nie udało się zmienić adresu e-mail" }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePasswordBottomSheet(
    onDismiss: () -> Unit,
    onSave: (String, String, String, (Result<String>) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = SurfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Zmień hasło",
                color = OnSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Potwierdź zmianę obecnym hasłem. Nowe hasło musi mieć co najmniej 8 znaków.",
                color = OnSurfaceVariant,
                fontSize = 13.sp
            )

            CurrentPasswordField(
                value = currentPassword,
                onValueChange = {
                    currentPassword = it
                    errorMessage = null
                },
                passwordVisible = passwordVisible,
                onToggleVisibility = { passwordVisible = !passwordVisible },
                enabled = !isSaving
            )

            OutlinedTextField(
                value = newPassword,
                onValueChange = {
                    newPassword = it
                    errorMessage = null
                },
                label = { Text("Nowe hasło", color = OnSurfaceVariant) },
                singleLine = true,
                enabled = !isSaving,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                colors = accountTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    errorMessage = null
                },
                label = { Text("Powtórz nowe hasło", color = OnSurfaceVariant) },
                singleLine = true,
                enabled = !isSaving,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                colors = accountTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage!!,
                    color = ExpenseRed,
                    fontSize = 12.sp
                )
            }

            SheetActionButtons(
                isSaving = isSaving,
                saveLabel = "Zmień hasło",
                onCancel = onDismiss,
                onSave = {
                    when {
                        currentPassword.isBlank() -> {
                            errorMessage = "Podaj obecne hasło"
                            return@SheetActionButtons
                        }
                        newPassword.length < 8 -> {
                            errorMessage = "Nowe hasło musi mieć minimum 8 znaków"
                            return@SheetActionButtons
                        }
                        newPassword == currentPassword -> {
                            errorMessage = "Nowe hasło musi różnić się od obecnego"
                            return@SheetActionButtons
                        }
                        newPassword != confirmPassword -> {
                            errorMessage = "Hasła nie są takie same"
                            return@SheetActionButtons
                        }
                    }
                    isSaving = true
                    errorMessage = null
                    onSave(currentPassword, newPassword, confirmPassword) { result ->
                        isSaving = false
                        result.onFailure { errorMessage = it.message ?: "Nie udało się zmienić hasła" }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteAccountBottomSheet(
    requiresPassword: Boolean = true,
    onDismiss: () -> Unit,
    onDelete: (String, GoogleIdTokenResult?, (Result<String>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentPassword by remember { mutableStateOf("") }
    var confirmationText by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        sheetState = sheetState,
        containerColor = SurfaceContainer
    ) {
        // Scrolls above the keyboard so the delete button stays reachable on small screens and in landscape
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(text = "Usuń konto", color = ExpenseRed, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "Konto można usunąć, gdy w żadnej grupie nikomu nic nie jesteś winien i nikt nie jest winien Tobie. " +
                    "Opuścisz wszystkie grupy, a Twoje dane (e-mail, nazwa, zdjęcie, numer konta i telefon) zostaną usunięte. " +
                    "Wspólne wydatki i spłaty zostaną w grupach jako „Usunięte konto”, żeby salda innych osób się nie zmieniły. " +
                    "Tej operacji nie można cofnąć.",
                color = OnSurfaceVariant,
                fontSize = 13.sp
            )

            if (requiresPassword) {
                CurrentPasswordField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        errorMessage = null
                    },
                    passwordVisible = passwordVisible,
                    onToggleVisibility = { passwordVisible = !passwordVisible },
                    enabled = !isDeleting
                )
            } else {
                OutlinedTextField(
                    value = confirmationText,
                    onValueChange = {
                        confirmationText = it
                        errorMessage = null
                    },
                    label = { Text("Wpisz USUŃ, aby potwierdzić", color = OnSurfaceVariant) },
                    placeholder = { Text("USUŃ", color = OnSurfaceMuted) },
                    singleLine = true,
                    enabled = !isDeleting,
                    shape = RoundedCornerShape(14.dp),
                    colors = accountTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(text = errorMessage!!, color = ExpenseRed, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = onDismiss, enabled = !isDeleting, modifier = Modifier.weight(1f)) {
                    Text(text = "Anuluj", color = OnSurfaceVariant, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        if (requiresPassword) {
                            if (currentPassword.isBlank()) {
                                errorMessage = "Podaj obecne hasło"
                                return@Button
                            }
                        } else {
                            val normalized = confirmationText.trim().uppercase()
                            if (normalized != "USUŃ" && normalized != "USUN") {
                                errorMessage = "Wpisz USUŃ, aby potwierdzić usunięcie konta"
                                return@Button
                            }
                        }
                        isDeleting = true
                        errorMessage = null
                        val onDeleteResult: (Result<String>) -> Unit = { result ->
                            isDeleting = false
                            result.onFailure { errorMessage = it.message ?: "Nie udało się usunąć konta" }
                        }
                        if (requiresPassword) {
                            onDelete(currentPassword, null, onDeleteResult)
                        } else {
                            // Google-only accounts have no password: confirm identity with a fresh Google sign-in.
                            coroutineScope.launch {
                                try {
                                    val google = requestGoogleIdToken(context.findFragmentActivity() ?: context)
                                    onDelete("", google, onDeleteResult)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: GetCredentialCancellationException) {
                                    isDeleting = false
                                    errorMessage = "Potwierdź usunięcie, wybierając swoje konto Google"
                                } catch (e: GetCredentialException) {
                                    isDeleting = false
                                    errorMessage = "Nie udało się potwierdzić konta Google: ${e.errorMessage ?: e.type}"
                                } catch (e: Exception) {
                                    isDeleting = false
                                    errorMessage = e.message ?: "Nie udało się potwierdzić konta Google"
                                }
                            }
                        }
                    },
                    enabled = !isDeleting,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = OnSurface),
                    modifier = Modifier.weight(1.4f)
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(color = OnSurface, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Text(text = "Usuń konto", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetActionButtons(
    isSaving: Boolean,
    saveLabel: String,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(
            onClick = onCancel,
            enabled = !isSaving,
            modifier = Modifier.weight(1f)
        ) {
            Text(text = "Anuluj", color = OnSurfaceVariant, fontWeight = FontWeight.SemiBold)
        }
        Button(
            onClick = onSave,
            enabled = !isSaving,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricEmerald,
                contentColor = Color.Black
            ),
            modifier = Modifier.weight(1.4f)
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    color = Color.Black,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Text(text = saveLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun accountTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = OnSurface,
    unfocusedTextColor = OnSurface,
    focusedContainerColor = SurfaceContainerHigh,
    unfocusedContainerColor = SurfaceContainerHigh,
    focusedBorderColor = ElectricEmerald,
    unfocusedBorderColor = PillBorder,
    cursorColor = ElectricEmerald
)

