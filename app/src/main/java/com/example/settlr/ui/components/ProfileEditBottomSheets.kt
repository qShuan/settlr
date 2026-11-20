package com.example.settlr.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.model.SUPPORTED_CURRENCIES
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.Border
import com.example.settlr.ui.theme.ChipBorder
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainerHighest

private val SheetBg = SurfaceContainer
private val InputBg = SurfaceContainerHigh
private val InputBorder = Border

/** Tells the user who can see their phone number / IBAN (shared with group members in Supabase). */
@Composable
private fun PaymentDetailsVisibilityNote() {
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Numer będzie widoczny dla członków Twoich grup, żeby mogli oddać Ci pieniądze. Możesz go usunąć w każdej chwili.",
        color = OnSurfaceVariant,
        fontSize = 12.sp
    )
}

@Composable
fun EditIbanBottomSheet(
    currentIban: String,
    onDismissRequest: () -> Unit,
    onSaveIban: (String) -> Unit,
    onClearIban: () -> Unit
) {
    var ibanInput by remember(currentIban) {
        mutableStateOf(UserProfilePreferences.formatIbanForInput(currentIban))
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ProfileModalBottomSheet(
        title = "Numer konta do zwrotów",
        subtitle = "Wpisz swój numer IBAN lub 26 cyfr rachunku",
        onDismissRequest = onDismissRequest
    ) {
        ProfileSheetInput(
            label = "NUMER KONTA (IBAN)",
            value = ibanInput,
            onValueChange = {
                ibanInput = it.uppercase()
                if (errorMessage != null) errorMessage = null
            },
            placeholder = "np. PL 84 1050 1025 1000 0090 3014 9201",
            errorMessage = errorMessage,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii
            )
        )

        PaymentDetailsVisibilityNote()

        Spacer(modifier = Modifier.height(22.dp))

        ProfileSheetPrimaryButton(
            text = "Zapisz numer konta",
            onClick = {
                UserProfilePreferences.normalizeAndValidateIban(ibanInput).fold(
                    onSuccess = { normalized -> onSaveIban(normalized) },
                    onFailure = { err -> errorMessage = err.message }
                )
            }
        )

        if (currentIban.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onClearIban,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = "Usuń zapisany numer konta",
                    color = ExpenseRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun EditPhoneBottomSheet(
    currentPhone: String,
    onDismissRequest: () -> Unit,
    onSavePhone: (String) -> Unit,
    onClearPhone: () -> Unit
) {
    var phoneInput by remember(currentPhone) { mutableStateOf(currentPhone) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ProfileModalBottomSheet(
        title = "Numer telefonu BLIK",
        subtitle = "Używany w profilu oraz do przelewów na telefon",
        onDismissRequest = onDismissRequest
    ) {
        ProfileSheetInput(
            label = "NUMER TELEFONU",
            value = phoneInput,
            onValueChange = {
                phoneInput = it
                if (errorMessage != null) errorMessage = null
            },
            placeholder = "np. +48 501 234 567",
            errorMessage = errorMessage,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )

        PaymentDetailsVisibilityNote()

        Spacer(modifier = Modifier.height(22.dp))

        ProfileSheetPrimaryButton(
            text = "Zapisz numer telefonu",
            onClick = {
                UserProfilePreferences.normalizeAndValidatePhone(phoneInput).fold(
                    onSuccess = { formatted -> onSavePhone(formatted) },
                    onFailure = { err -> errorMessage = err.message }
                )
            }
        )

        if (currentPhone.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onClearPhone,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = "Usuń zapisany numer telefonu",
                    color = ExpenseRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun DefaultCurrencyBottomSheet(
    selectedCurrency: String,
    onDismissRequest: () -> Unit,
    onSelectCurrency: (String) -> Unit
) {
    ProfileModalBottomSheet(
        title = "Domyślna waluta aplikacji",
        subtitle = "Wybierz domyślną walutę używaną w aplikacji",
        onDismissRequest = onDismissRequest
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SUPPORTED_CURRENCIES.forEach { option ->
                val isSelected = option.code.equals(selectedCurrency, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) AccentGreenContainer else SurfaceContainer)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) ElectricEmerald else InputBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelectCurrency(option.code) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) ElectricEmerald.copy(alpha = 0.2f) else InputBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.symbol,
                                color = if (isSelected) ElectricEmerald else OnSurface,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = option.code,
                                color = OnSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = UserProfilePreferences.currencyFullLabel(option.code),
                                color = OnSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(ElectricEmerald),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Wybrana waluta",
                                tint = DarkButtonText,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileModalBottomSheet(
    title: String,
    subtitle: String,
    onDismissRequest: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SheetBg,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ChipBorder)
                )
            }
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = OnSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        color = OnSurfaceVariant,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(SurfaceContainerHighest)
                        .clickable(onClick = onDismissRequest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Zamknij",
                        tint = OnSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            content()
        }
    }
}

@Composable
private fun ProfileSheetInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    errorMessage: String?,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    Text(
        text = label,
        color = OnSurfaceMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.5.sp
    )

    Spacer(modifier = Modifier.height(8.dp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InputBg)
            .border(
                width = 1.dp,
                color = if (errorMessage != null) ExpenseRed else InputBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(color = OnSurface, fontSize = 15.sp),
            cursorBrush = SolidColor(ElectricEmerald),
            singleLine = true,
            keyboardOptions = keyboardOptions,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = OnSurfaceMuted,
                        fontSize = 15.sp
                    )
                }
                innerTextField()
            }
        )
    }

    if (errorMessage != null) {
        Text(
            text = errorMessage,
            color = ExpenseRed,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun ProfileSheetPrimaryButton(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(ElectricEmerald)
            .clickable(onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = DarkButtonText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

