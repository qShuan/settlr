package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.ui.components.QuickPersonItem
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.PillBorder
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import java.util.Locale
import com.example.settlr.ui.components.mintGlow
import com.example.settlr.ui.theme.MaxFormWidth
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.adaptiveContentWidth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickExpenseScreen(
    person: QuickPersonItem,
    profileSettings: UserProfileSettings,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    var amountInput by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var paidByMe by rememberSaveable { mutableStateOf(true) }
    var splitHalf by rememberSaveable { mutableStateOf(true) }

    val currency = profileSettings.defaultCurrency.ifBlank { "PLN" }
    val parsedAmount = amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0
    val owedAmount = if (splitHalf) parsedAmount / 2.0 else parsedAmount
    val formattedOwed = String.format(Locale("pl", "PL"), "%.2f", owedAmount)

    val rawIban = profileSettings.iban.trim()
    val rawPhone = profileSettings.phoneNumber.trim()
    val formattedIban = if (rawIban.isBlank()) {
        "Nie ustawiono (uzupełnij w Profilu)"
    } else {
        UserProfilePreferences.formatIbanForInput(rawIban)
    }
    val formattedPhone = rawPhone.ifBlank { "Nie ustawiono (uzupełnij w Profilu)" }

    val copyToClipboard: (String, String) -> Unit = { value, label ->
        clipboardManager.setText(AnnotatedString(value))
        Toast.makeText(context, "Skopiowano $label", Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SurfaceBase,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Szybki wydatek 1-na-1",
                        color = OnSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Wróć",
                            tint = OnSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceBase)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .adaptiveContentWidth(MaxFormWidth)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Recipient header card
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettlrShapes.Card)
                        .background(SurfaceContainer)
                        .mintGlow()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(SurfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = person.initial,
                            color = ElectricEmerald,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = person.name,
                            color = OnSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(AccentGreenContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = person.balanceText,
                                color = ElectricEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Quick split calculator card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettlrShapes.Card)
                        .background(SurfaceContainer)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Szczegóły wydatku",
                        color = OnSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { raw ->
                            if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                                amountInput = raw
                            }
                        },
                        label = { Text("Kwota ($currency)", color = OnSurfaceVariant) },
                        placeholder = { Text("0.00", color = OnSurfaceMuted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        colors = quickExpenseFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Za co?", color = OnSurfaceVariant) },
                        placeholder = { Text("np. Kawa, obiad, przejazd", color = OnSurfaceMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = quickExpenseFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Kto płacił?",
                        color = OnSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickOptionChip(
                            label = "Ty płaciłeś",
                            selected = paidByMe,
                            onClick = { paidByMe = true },
                            modifier = Modifier.weight(1f)
                        )
                        QuickOptionChip(
                            label = person.name,
                            selected = !paidByMe,
                            onClick = { paidByMe = false },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Podział kwoty",
                        color = OnSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickOptionChip(
                            label = "Po połowie (50/50)",
                            selected = splitHalf,
                            onClick = { splitHalf = true },
                            modifier = Modifier.weight(1f)
                        )
                        QuickOptionChip(
                            label = "Całość (100%)",
                            selected = !splitHalf,
                            onClick = { splitHalf = false },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceContainerHigh)
                            .padding(14.dp)
                    ) {
                        val summaryText = when {
                            parsedAmount <= 0.0 -> "Wpisz kwotę, aby obliczyć rozliczenie"
                            paidByMe -> "${person.name} oddaje Ci $formattedOwed $currency"
                            else -> "Oddajesz ${person.name}: $formattedOwed $currency"
                        }
                        Text(
                            text = summaryText,
                            color = if (parsedAmount > 0.0) ElectricEmerald else OnSurfaceMuted,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Copyable payment details card (IBAN & BLIK phone)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettlrShapes.Card)
                        .background(SurfaceContainer)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Dane do przelewu i BLIK",
                        color = OnSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Skopiuj numer konta lub numer telefonu do przelewu BLIK.",
                        color = OnSurfaceVariant,
                        fontSize = 12.sp
                    )

                    CopyablePaymentRow(
                        icon = Icons.Outlined.AccountBalance,
                        label = "Numer konta (IBAN)",
                        valueText = formattedIban,
                        canCopy = rawIban.isNotBlank(),
                        onCopyClick = { copyToClipboard(rawIban, "numer konta") }
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(PillBorder)
                    )

                    CopyablePaymentRow(
                        icon = Icons.Outlined.Phone,
                        label = "Numer telefonu (BLIK)",
                        valueText = formattedPhone,
                        canCopy = rawPhone.isNotBlank(),
                        onCopyClick = { copyToClipboard(rawPhone, "numer telefonu") }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AccentGreenContainer else SurfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) ElectricEmerald else OnSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CopyablePaymentRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    canCopy: Boolean,
    onCopyClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (canCopy) ElectricEmerald else OnSurfaceMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = label,
                    color = OnSurfaceVariant,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = valueText,
                    color = if (canCopy) OnSurface else OnSurfaceMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (canCopy) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(AccentGreenContainer)
                    .clickable(onClick = onCopyClick)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Kopiuj",
                    tint = ElectricEmerald,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Kopiuj",
                    color = ElectricEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun quickExpenseFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = OnSurface,
    unfocusedTextColor = OnSurface,
    focusedContainerColor = SurfaceContainerHigh,
    unfocusedContainerColor = SurfaceContainerHigh,
    focusedBorderColor = ElectricEmerald,
    unfocusedBorderColor = PillBorder,
    cursorColor = ElectricEmerald
)

