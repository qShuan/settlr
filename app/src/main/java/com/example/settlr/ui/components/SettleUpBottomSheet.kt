package com.example.settlr.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.model.GroupDebtBreakdown
import com.example.settlr.data.model.RecipientPaymentDetails
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.outgoingPendingCents
import com.example.settlr.data.model.payableGroups
import com.example.settlr.data.model.centsToDecimal
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.parseAmountToCents
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.Border
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.viewmodels.GroupSettlementItem

private enum class SettlePaymentMethod(val label: String) {
    BLIK("BLIK"),
    CASH("Gotówka"),
    TRANSFER("Przelew")
}
data class GroupAllocation(
    val groupId: String,
    val groupName: String,
    val emoji: String,
    val debtCents: Long,
    val allocatedCents: Long,
    val currency: String
)
fun calculateDebtAllocations(
    debtGroups: List<GroupDebtBreakdown>,
    primaryGroupId: String?,
    totalPaymentCents: Long
): List<GroupAllocation> {
    if (debtGroups.isEmpty()) return emptyList()

    val ordered = if (!primaryGroupId.isNullOrBlank()) {
        val primary = debtGroups.find { it.groupId == primaryGroupId }
        val others = debtGroups.filter { it.groupId != primaryGroupId }
            .sortedByDescending { Math.abs(it.amountCents) }
        listOfNotNull(primary) + others
    } else {
        debtGroups.sortedByDescending { Math.abs(it.amountCents) }
    }

    var remainingToAllocate = Math.max(0L, totalPaymentCents)
    return ordered.map { group ->
        val debt = Math.abs(group.amountCents)
        val allocated = Math.min(debt, remainingToAllocate)
        remainingToAllocate -= allocated
        GroupAllocation(
            groupId = group.groupId,
            groupName = group.groupName,
            emoji = group.emoji,
            debtCents = debt,
            allocatedCents = allocated,
            currency = group.currency
        )
    }
}
/**
 * Modal bottom sheet allowing the user to settle debt with BLIK, Cash or Transfer.
 * Features:
 * 1. Multi-group debt settlement with spillover across groups where the user has debts to this person.
 * 2. Maximum payment validation: the user cannot enter more than the total debt amount.
 * 3. Read-only recipient phone (for BLIK) and IBAN (for Transfer) with copy buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettleUpBottomSheet(
    person: SettlementPersonItem,
    paymentDetails: RecipientPaymentDetails?,
    isSubmitting: Boolean,
    onDismissRequest: () -> Unit,
    onSubmitSettlements: (allocations: List<GroupSettlementItem>, note: String?) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Groups where we still owe money, minus payments already waiting for approval
    val debtGroups = remember(person) {
        person.payableGroups()
    }
    // What this person owes us in other groups; it does not reduce the debt in the groups above
    val owedToUserCents = remember(person) {
        person.groupBreakdowns.filter { it.amountCents > 0L }.sumOf { it.amountCents }
    }

    val maxDebtCents = remember(debtGroups) {
        debtGroups.sumOf { Math.abs(it.amountCents) }
    }
    val maxDebtText = centsToDecimal(maxDebtCents).toPlainString()

    // Load recipient settings to get phone number (for BLIK) and bank account (IBAN for transfer)
    val rawPhone = paymentDetails?.phoneNumber.orEmpty()
    val hasPhone = rawPhone.isNotBlank()

    val rawIban = paymentDetails?.iban.orEmpty()
    val hasIban = rawIban.isNotBlank()
    val formattedIban = if (hasIban) UserProfilePreferences.formatIbanForInput(rawIban) else ""
    val missingDetailsText = when {
        paymentDetails == null || paymentDetails.isLoading -> "Wczytywanie…"
        paymentDetails.errorMessage != null -> paymentDetails.errorMessage
        else -> "Użytkownik nie podał informacji"
    }

    var selectedPrimaryGroupId by remember(debtGroups) {
        mutableStateOf(debtGroups.maxByOrNull { Math.abs(it.amountCents) }?.groupId ?: "")
    }
    var selectedMethod by remember { mutableStateOf(SettlePaymentMethod.BLIK) }
    var amountText by remember(maxDebtCents) {
        mutableStateOf(maxDebtText)
    }
    var noteText by remember { mutableStateOf("") }

    val copyToClipboard: (String, String) -> Unit = { value, label ->
        clipboardManager.setText(AnnotatedString(value))
        Toast.makeText(context, "Skopiowano $label", Toast.LENGTH_SHORT).show()
    }

    val totalCentsToAllocate = parseAmountToCents(amountText) ?: 0L

    val allocations = remember(debtGroups, selectedPrimaryGroupId, totalCentsToAllocate) {
        calculateDebtAllocations(debtGroups, selectedPrimaryGroupId, totalCentsToAllocate)
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SurfaceContainer,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Row: Title & Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Ureguluj rozliczenie",
                        color = OnSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Odbiorca: ${person.name}",
                        color = OnSurfaceVariant,
                        fontSize = 13.sp
                    )
                }

                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Zamknij",
                        tint = OnSurfaceVariant
                    )
                }
            }

            // Priority group selector if debt spans multiple groups
            if (debtGroups.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Spłać w pierwszej kolejności (priorytet):",
                        color = OnSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        debtGroups.forEach { grp ->
                            val isSelected = grp.groupId == selectedPrimaryGroupId
                            val grpDebtStr = formatMoney(Math.abs(grp.amountCents), grp.currency)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isSelected) ElectricEmerald else SurfaceContainerHighest)
                                    .clickable { selectedPrimaryGroupId = grp.groupId }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "${grp.emoji} ${grp.groupName} ($grpDebtStr)",
                                    color = if (isSelected) DarkButtonText else OnSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Payment method selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Metoda płatności:",
                    color = OnSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettlePaymentMethod.values().forEach { method ->
                        val isSelected = method == selectedMethod
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) AccentGreenContainer else SurfaceContainerHighest)
                                .clickable { selectedMethod = method }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = method.label,
                                color = if (isSelected) ElectricEmerald else OnSurface,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Read-only recipient payment details
            when (selectedMethod) {
                SettlePaymentMethod.BLIK -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceContainerHigh)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Numer telefonu do spłaty BLIK:",
                            color = OnSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hasPhone) rawPhone else missingDetailsText,
                                color = if (hasPhone) OnSurface else OnSurfaceMuted,
                                fontSize = 15.sp,
                                fontWeight = if (hasPhone) FontWeight.Bold else FontWeight.Normal
                            )
                            if (hasPhone) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceContainerHighest)
                                        .clickable { copyToClipboard(rawPhone, "numer telefonu") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Kopiuj numer telefonu",
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                SettlePaymentMethod.TRANSFER -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceContainerHigh)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Numer rachunku bankowego (IBAN):",
                            color = OnSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hasIban) formattedIban else missingDetailsText,
                                color = if (hasIban) OnSurface else OnSurfaceMuted,
                                fontSize = 14.sp,
                                fontWeight = if (hasIban) FontWeight.Bold else FontWeight.Normal
                            )
                            if (hasIban) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceContainerHighest)
                                        .clickable { copyToClipboard(rawIban, "numer konta") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Kopiuj numer konta",
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                SettlePaymentMethod.CASH -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceContainerHigh)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Rozliczenie bezpośrednie w gotówce",
                            color = OnSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // Amount field with maximum cap
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        val parsedCents = parseAmountToCents(input)
                        if (input.isBlank()) {
                            amountText = ""
                        } else if (parsedCents != null) {
                            // Enforce maximum debt limit
                            if (parsedCents <= maxDebtCents) {
                                amountText = input
                            }
                        } else if (input.matches(Regex("^[0-9]*[.,]?[0-9]{0,2}$"))) {
                            amountText = input
                        }
                    },
                    label = { Text("Kwota spłaty (${formatCurrencySymbol(person.currency)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricEmerald,
                        unfocusedBorderColor = Border,
                        focusedTextColor = OnSurface,
                        unfocusedTextColor = OnSurface
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Maks. do uregulowania: ${formatMoney(maxDebtCents, person.currency)}",
                            color = OnSurfaceVariant,
                            fontSize = 11.sp
                        )
                        if (person.outgoingPendingCents > 0L) {
                            Text(
                                text = "Bez spłat czekających na zatwierdzenie (${formatMoney(person.outgoingPendingCents, person.currency)})",
                                color = OnSurfaceMuted,
                                fontSize = 11.sp
                            )
                        }
                        if (owedToUserCents > 0L) {
                            Text(
                                text = "W innych grupach ${person.name} jest Ci winien/winna ${formatMoney(owedToUserCents, person.currency)}, stąd niższe saldo łączne",
                                color = OnSurfaceMuted,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(SurfaceContainerHighest)
                            .clickable {
                                amountText = maxDebtText
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Ustaw całość",
                            color = ElectricEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Live Group Allocation Breakdown
            if (debtGroups.size > 1 && allocations.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceContainerHigh)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Podział spłaty na grupy:",
                        color = OnSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    allocations.forEach { alloc ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${alloc.emoji} ${alloc.groupName}",
                                    color = OnSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                val statusText = when {
                                    alloc.allocatedCents >= alloc.debtCents -> "Spłaca całość długu"
                                    alloc.allocatedCents > 0L -> "Pozostanie do spłaty: ${formatMoney(alloc.debtCents - alloc.allocatedCents, alloc.currency)}"
                                    else -> "Brak pokrycia z tej kwoty"
                                }
                                Text(
                                    text = statusText,
                                    color = if (alloc.allocatedCents > 0L) ElectricEmerald else OnSurfaceMuted,
                                    fontSize = 11.sp
                                )
                            }

                            Text(
                                text = formatMoney(alloc.allocatedCents, alloc.currency),
                                color = if (alloc.allocatedCents > 0L) ElectricEmerald else OnSurfaceMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Optional note
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Notatka (opcjonalnie)") },
                singleLine = true,
                placeholder = { Text("np. Spłata długu", color = OnSurfaceMuted) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricEmerald,
                    unfocusedBorderColor = Border,
                    focusedTextColor = OnSurface,
                    unfocusedTextColor = OnSurface
                )
            )

            // Submit Button
            val canSubmit = totalCentsToAllocate in 1L..maxDebtCents && !isSubmitting
            Button(
                onClick = {
                    val note = noteText.ifBlank {
                        when (selectedMethod) {
                            SettlePaymentMethod.BLIK -> "Płatność BLIK"
                            SettlePaymentMethod.TRANSFER -> "Przelew bankowy"
                            SettlePaymentMethod.CASH -> "Gotówka"
                        }
                    }

                    // Build group settlement items based on allocations
                    val itemsToSettle = allocations
                        .filter { it.allocatedCents > 0L }
                        .map { GroupSettlementItem(it.groupId, it.allocatedCents) }

                    if (itemsToSettle.isNotEmpty()) {
                        // Always pending: the recipient confirms receipt in their Settlements tab
                        onSubmitSettlements(itemsToSettle, note)
                    }
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricEmerald),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = DarkButtonText,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = "Wyślij do zatwierdzenia",
                        color = DarkButtonText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}
