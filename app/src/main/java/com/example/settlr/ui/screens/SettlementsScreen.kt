package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupDebtBreakdown
import com.example.settlr.data.model.RecipientPaymentDetails
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.centsToDecimal
import com.example.settlr.data.model.decimalToCents
import com.example.settlr.data.model.formatAmount
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.formatSignedCents
import com.example.settlr.data.model.parseAmountToCents
import com.example.settlr.ui.theme.AccentGreen
import com.example.settlr.ui.theme.BadgeGreenBg
import com.example.settlr.ui.theme.BadgeRedBg
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.BtnDark
import com.example.settlr.ui.theme.CardBg
import com.example.settlr.ui.theme.CardInnerBg
import com.example.settlr.ui.theme.CardSurface
import com.example.settlr.ui.theme.DarkBtnText
import com.example.settlr.ui.theme.DividerDark
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.PillBackground
import com.example.settlr.ui.theme.TextMuted
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.theme.TextWhite
import com.example.settlr.ui.viewmodels.GroupSettlementItem
import com.example.settlr.ui.viewmodels.SettlementsViewModel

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

@Composable
fun SettlementsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettlementsViewModel = viewModel(),
    listState: LazyListState = rememberLazyListState(),
    onGroupsRefreshed: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    var settlingPerson by remember { mutableStateOf<SettlementPersonItem?>(null) }
    var expandedPersonIds by rememberSaveable { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) {
        viewModel.loadSettlements(silent = false)
    }

    // Recipient's BLIK phone / IBAN come from Supabase whenever the settle-up sheet opens
    LaunchedEffect(settlingPerson?.userId) {
        val recipientId = settlingPerson?.userId
        if (recipientId == null) {
            viewModel.clearRecipientPaymentDetails()
        } else {
            viewModel.loadRecipientPaymentDetails(recipientId)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            SettlementsHeader(
                mattersCount = uiState.totalMattersCount,
                isRefreshing = uiState.isRefreshing,
                onRefreshClick = {
                    viewModel.loadSettlements(silent = true)
                    onGroupsRefreshed()
                    Toast.makeText(context, "Odświeżono rozliczenia", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Without data an empty list would read as "everyone is settled": show loading or the error instead
        uiState.errorMessage?.let { error ->
            item {
                EmptyStateCard(
                    message = "Nie udało się pobrać rozliczeń",
                    subtitle = "$error. Odśwież, aby spróbować ponownie."
                )
            }
            return@LazyColumn
        }
        if (uiState.isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AccentGreen)
                }
            }
            return@LazyColumn
        }

        // Currency selector if multiple currencies exist
        if (uiState.availableCurrencies.size > 1) {
            item {
                CurrencySelectorChips(
                    currencies = uiState.availableCurrencies,
                    selectedCurrency = uiState.selectedCurrency,
                    onSelect = { viewModel.selectCurrency(it) }
                )
            }
        }

        // Balance hero card
        item {
            TotalBalanceHeroCard(
                totalBalanceCents = uiState.totalBalanceCents,
                totalToReceiveCents = uiState.totalToReceiveCents,
                totalToPayCents = uiState.totalToPayCents,
                debtorsCount = uiState.debtorsCount,
                creditorsCount = uiState.creditorsCount,
                currency = uiState.selectedCurrency
            )
        }

        // Quick actions
        item {
            QuickActionsSection(
                debtorsCount = uiState.debtorsCount,
                onOptimalSettleClick = {
                    Toast.makeText(context, "Optymalne rozliczenie jest w przygotowaniu", Toast.LENGTH_SHORT).show()
                },
                onRemindAllClick = {
                    if (uiState.debtorsCount > 0) {
                        viewModel.remindAll()
                        Toast.makeText(
                            context,
                            "Wysłano przypomnienia do wszystkich oczekujących (${uiState.debtorsCount})!",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, "Brak osób oczekujących na przypomnienie", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        // expandable per-group debts, colors sign and sign per group
        item {
            SectionTitle(
                title = "Musisz oddać (Do spłaty)",
                dotColor = ExpenseRed,
                badgeText = when (uiState.creditorsCount) {
                    0 -> "0 zaległości"
                    1 -> "1 zaległość"
                    else -> "${uiState.creditorsCount} zaległości"
                },
                badgeColor = ExpenseRed
            )
        }

        if (uiState.mustPayList.isEmpty()) {
            item {
                EmptyStateCard(
                    message = "Brak zaległości do spłaty",
                    subtitle = "Wszystkie Twoje zobowiązania są uregulowane."
                )
            }
        } else {
            items(uiState.mustPayList, key = { "must_pay_${it.userId}" }) { person ->
                val isExpanded = expandedPersonIds.contains(person.userId)
                CreditorPersonCard(
                    person = person,
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        expandedPersonIds = if (isExpanded) {
                            expandedPersonIds - person.userId
                        } else {
                            expandedPersonIds + person.userId
                        }
                    },
                    onSettleClick = {
                        settlingPerson = person
                    }
                )
            }
        }

        // expandable per-group amounts
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionTitle(
                title = "Czekasz na zwrot (Do odebrania)",
                dotColor = AccentGreen,
                badgeText = when (uiState.debtorsCount) {
                    0 -> "0 oczekujących"
                    1 -> "1 oczekująca"
                    in 2..4 -> "${uiState.debtorsCount} oczekujące"
                    else -> "${uiState.debtorsCount} oczekujących"
                },
                badgeColor = AccentGreen
            )
        }

        if (uiState.waitingForReturnList.isEmpty()) {
            item {
                EmptyStateCard(
                    message = "Wszyscy są z Tobą rozliczeni",
                    subtitle = "Brak oczekujących zwrotów od znajomych."
                )
            }
        } else {
            items(uiState.waitingForReturnList, key = { "waiting_${it.userId}" }) { person ->
                val isExpanded = expandedPersonIds.contains(person.userId)
                DebtorPersonCard(
                    person = person,
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        expandedPersonIds = if (isExpanded) {
                            expandedPersonIds - person.userId
                        } else {
                            expandedPersonIds + person.userId
                        }
                    },
                    onRemindClick = {
                        Toast.makeText(
                            context,
                            "Powiadomienia: funkcja w przygotowaniu",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onApproveSettlement = { settlementId ->
                        viewModel.approveSettlement(
                            settlementId = settlementId,
                            onSuccess = {
                                onGroupsRefreshed()
                                Toast.makeText(context, "Zatwierdzono odbiór spłaty!", Toast.LENGTH_SHORT).show()
                            },
                            onError = { error ->
                                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                    onRejectSettlement = { settlementId ->
                        viewModel.rejectSettlement(
                            settlementId = settlementId,
                            onSuccess = {
                                onGroupsRefreshed()
                                Toast.makeText(context, "Odrzucono rozliczenie", Toast.LENGTH_SHORT).show()
                            },
                            onError = { error ->
                                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                )
            }
        }
        // Debt optimization section
        item {
            Spacer(modifier = Modifier.height(6.dp))
            DebtOptimizationWipCard()
        }
    }

    // Modal sheet to settle debts: splits across groups, clamps max amount
    if (settlingPerson != null) {
        val targetPerson = settlingPerson!!
        SettleUpBottomSheet(
            person = targetPerson,
            allGroups = uiState.allGroups,
            paymentDetails = uiState.recipientPaymentDetails?.takeIf { it.userId == targetPerson.userId },
            isSubmitting = uiState.isSubmittingSettlement,
            onDismissRequest = { settlingPerson = null },
            onSubmitSettlements = { settlementItems, note ->
                viewModel.recordSettlements(
                    items = settlementItems,
                    toUserId = targetPerson.userId,
                    note = note,
                    onSuccess = {
                        settlingPerson = null
                        onGroupsRefreshed()
                        Toast.makeText(
                            context,
                            "Wysłano rozliczenie do zatwierdzenia dla ${targetPerson.name}!",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onError = { error ->
                        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        )
    }
}

/**
 * Top header containing title, matters badge and refresh button.
 */
@Composable
private fun SettlementsHeader(
    mattersCount: Int,
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Centrum\nRozliczeń",
                color = TextWhite,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 32.sp
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Badge: "X spraw"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(BadgeGreenBg)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val label = when (mattersCount) {
                        1 -> "1 sprawa"
                        in 2..4 -> "$mattersCount sprawy"
                        else -> "$mattersCount spraw"
                    }
                    Text(
                        text = label,
                        color = AccentGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                // Refresh icon button
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(BtnDark)
                        .clickable(onClick = onRefreshClick),
                    contentAlignment = Alignment.Center
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = AccentGreen,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Odśwież rozliczenia",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Currency selector chip row displayed when groups have multiple currencies.
 */
@Composable
private fun CurrencySelectorChips(
    currencies: List<String>,
    selectedCurrency: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        currencies.forEach { currency ->
            val isSelected = currency.equals(selectedCurrency, ignoreCase = true)
            val symbol = formatCurrencySymbol(currency)
            val displayText = if (symbol.isNotBlank() && symbol != currency) "$currency ($symbol)" else currency
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isSelected) AccentGreen else BtnDark)
                    .clickable { onSelect(currency) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayText,
                    color = if (isSelected) DarkBtnText else TextWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Total balance card displaying net balance, along with sub-box for details.
 */
@Composable
private fun TotalBalanceHeroCard(
    totalBalanceCents: Long,
    totalToReceiveCents: Long,
    totalToPayCents: Long,
    debtorsCount: Int,
    creditorsCount: Int,
    currency: String = "PLN"
) {
    val isPositive = totalBalanceCents > 0
    val isNegative = totalBalanceCents < 0
    val balanceColor = when {
        isPositive -> AccentGreen
        isNegative -> ExpenseRed
        else -> TextWhite
    }
    val iconBg = when {
        isPositive -> Color(0xFF0F261E)
        isNegative -> BadgeRedBg
        else -> BtnDark
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Twój całkowity bilans",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isNegative) Icons.AutoMirrored.Outlined.TrendingDown else Icons.AutoMirrored.Outlined.TrendingUp,
                        contentDescription = null,
                        tint = balanceColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main ammount
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatSignedCents(totalBalanceCents),
                    color = balanceColor,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = " ${formatCurrencySymbol(currency)}",
                    color = balanceColor,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Details for sub-box banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardInnerBg)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // To receive detail
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CallReceived,
                            contentDescription = null,
                            tint = AccentGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Do odebrania",
                            color = AccentGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatMoney(totalToReceiveCents, currency),
                        color = TextWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (debtorsCount == 1) "od 1 znajomego" else "od $debtorsCount znajomych",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                // To settle detail
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CallMade,
                            contentDescription = null,
                            tint = ExpenseRed,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Do oddania",
                            color = ExpenseRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatMoney(totalToPayCents, currency),
                        color = TextWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (creditorsCount == 1) "dla 1 osoby" else "dla $creditorsCount osób",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Quick actions section.
 */
@Composable
private fun QuickActionsSection(
    debtorsCount: Int,
    onOptimalSettleClick: () -> Unit,
    onRemindAllClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Section header
        Text(
            text = "SZYBKIE AKCJE",
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )

        // Settle optimally button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(AccentGreen.copy(alpha = 0.35f))
                .clickable(onClick = onOptimalSettleClick)
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = DarkBtnText,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Ureguluj wszystko optymalnie",
                        color = DarkBtnText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF131418))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "In progress",
                        color = AccentGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        // Remind all button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(BtnDark)
                .clickable(onClick = onRemindAllClick)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = TextWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Przypomnij wszystkim",
                        color = TextWhite,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "(W przygtowaniu)",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PillBackground)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = debtorsCount.toString(),
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Standard section title.
 */
@Composable
private fun SectionTitle(
    title: String,
    dotColor: Color,
    badgeText: String,
    badgeColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                color = TextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = badgeText,
            color = badgeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Person card when user is in debt.
 * When clicked, expands to reveal the exact debt breakdown by group.
 * Group breakdown displays RED for negative amounts (with '-') and GREEN for positive amounts (with '+').
 */
@Composable
private fun CreditorPersonCard(
    person: SettlementPersonItem,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSettleClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Avatar, Name, Total debt amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2C323B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = person.initials,
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = person.name,
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val subtitle = if (person.groupBreakdowns.size > 1) {
                            "${person.groupBreakdowns.size} grupy z zaległościami"
                        } else {
                            person.groupBreakdowns.firstOrNull()?.groupName ?: "Grupowe"
                        }
                        Text(
                            text = subtitle,
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatMoney(person.totalBalanceCents, person.currency),
                            color = ExpenseRed,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "grupowe",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Zwiń" else "Rozwiń grupy",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Expandable breakdown by group
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = DividerDark, thickness = 1.dp)

                    Text(
                        text = "Z jakich grup masz dług:",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )

                    person.groupBreakdowns.forEach { breakdown ->
                        val isPositive = breakdown.amountCents > 0L
                        val isNegative = breakdown.amountCents < 0L
                        val amountColor = when {
                            isPositive -> AccentGreen
                            isNegative -> ExpenseRed
                            else -> TextWhite
                        }
                        val amountText = when {
                            isPositive -> "+${formatMoney(breakdown.amountCents, breakdown.currency)}"
                            else -> formatMoney(breakdown.amountCents, breakdown.currency)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardInnerBg)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = breakdown.emoji, fontSize = 14.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = breakdown.groupName,
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = amountText,
                                color = amountColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Single action button
                    Button(
                        onClick = onSettleClick,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = "Ureguluj",
                            color = DarkBtnText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Person card when someone is in debt with user.
 * Supports expandable group breakdown (with green + / red -) and pending settlement confirmation.
 */
@Composable
private fun DebtorPersonCard(
    person: SettlementPersonItem,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onRemindClick: () -> Unit,
    onApproveSettlement: (String) -> Unit,
    onRejectSettlement: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Avatar, Name, Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2C323B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = person.initials,
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = person.name,
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val hasPending = person.pendingSettlements.isNotEmpty() || person.pendingSettlement != null
                        val subtitle = if (hasPending) {
                            "Oczekuje na zatwierdzenie spłaty"
                        } else if (person.groupBreakdowns.size > 1) {
                            "${person.groupBreakdowns.size} grupy"
                        } else {
                            person.groupBreakdowns.firstOrNull()?.groupName ?: "Grupowe"
                        }
                        Text(
                            text = subtitle,
                            color = if (hasPending) AccentGreen else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (hasPending) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        val pendingList = if (person.pendingSettlements.isNotEmpty()) person.pendingSettlements else listOfNotNull(person.pendingSettlement)
                        val displayCents = if (person.totalBalanceCents > 0L) {
                            person.totalBalanceCents
                        } else if (pendingList.isNotEmpty()) {
                            pendingList.sumOf { decimalToCents(it.amount) }
                        } else {
                            person.totalBalanceCents
                        }
                        val formattedTotal = if (displayCents > 0L) {
                            "+${formatMoney(displayCents, person.currency)}"
                        } else {
                            formatMoney(displayCents, person.currency)
                        }
                        val totalColor = if (displayCents >= 0L) AccentGreen else ExpenseRed

                        Text(
                            text = formattedTotal,
                            color = totalColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (pendingList.isNotEmpty()) "Do zatwierdzenia" else "Oczekuje",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Zwiń" else "Rozwiń grupy",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Pending settlement confirmation banner(s)
            val pendingList = if (person.pendingSettlements.isNotEmpty()) person.pendingSettlements else listOfNotNull(person.pendingSettlement)
            if (pendingList.isNotEmpty()) {
                pendingList.forEach { pending ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardInnerBg)
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Payments,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val methodNote = pending.note?.takeIf { it.isNotBlank() } ?: "w gotówce"
                            val pendingCurrency = pending.currency ?: person.currency
                            val formattedPendingAmount = formatMoney(decimalToCents(pending.amount), pendingCurrency)
                            Text(
                                text = "${person.name} oznaczył(a) oddanie $formattedPendingAmount ($methodNote)",
                                color = TextWhite,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApproveSettlement(pending.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = DarkBtnText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Zatwierdź odbiór",
                                    color = DarkBtnText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            Button(
                                onClick = { onRejectSettlement(pending.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = BtnDark),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Text(
                                    text = "Odrzuć",
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Expandable section with groups breakdown
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = DividerDark, thickness = 1.dp)

                    Text(
                        text = "Z jakich grup należności:",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )

                    person.groupBreakdowns.forEach { breakdown ->
                        val isPositive = breakdown.amountCents > 0L
                        val isNegative = breakdown.amountCents < 0L
                        val amountColor = when {
                            isPositive -> AccentGreen
                            isNegative -> ExpenseRed
                            else -> TextWhite
                        }
                        val amountText = when {
                            isPositive -> "+${formatMoney(breakdown.amountCents, breakdown.currency)}"
                            else -> formatMoney(breakdown.amountCents, breakdown.currency)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardInnerBg)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = breakdown.emoji, fontSize = 14.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = breakdown.groupName,
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = amountText,
                                color = amountColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (person.pendingSettlement == null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        if (person.isReminded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(BtnDark.copy(alpha = 0.6f))
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = AccentGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Wysłano przypomnienie",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = onRemindClick,
                                colors = ButtonDefaults.buttonColors(containerColor = BtnDark),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = null,
                                    tint = AccentGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Przypomnij (W przygotowaniu)",
                                    color = TextWhite,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bottom card for debt optimization.
 */
@Composable
private fun DebtOptimizationWipCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F261E)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = AccentGreen,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Optymalizacja długów",
                        color = TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF0F261E))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "W przygotowaniu",
                            color = AccentGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Inteligentny algorytm Settlr redukujący wieloosobowe pętle zadłużeń jest obecnie wdrażany. Pozwoli zastąpić pośrednie przelewy minimalną liczbą bezpośrednich spłat.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

/**
 * Reusable empty state placeholder card.
 */
@Composable
private fun EmptyStateCard(message: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                color = TextWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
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
private fun SettleUpBottomSheet(
    person: SettlementPersonItem,
    allGroups: List<GroupDashboardState>,
    paymentDetails: RecipientPaymentDetails?,
    isSubmitting: Boolean,
    onDismissRequest: () -> Unit,
    onSubmitSettlements: (allocations: List<GroupSettlementItem>, note: String?) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Filter to groups where we actually owe money (amountCents < 0)
    val debtGroups = remember(person, allGroups) {
        val negative = person.groupBreakdowns.filter { it.amountCents < 0L }
        if (negative.isNotEmpty()) {
            negative
        } else {
            // Fallback: groups matched by id or overall balance
            val sharedIds = person.groupBreakdowns.map { it.groupId }.toSet()
            allGroups.filter { sharedIds.contains(it.id) }.map {
                GroupDebtBreakdown(it.id, it.groupName, it.emoji, it.currency, person.totalBalanceCents)
            }
        }
    }

    val maxDebtCents = remember(debtGroups, person) {
        val sum = debtGroups.sumOf { Math.abs(it.amountCents) }
        if (sum > 0L) sum else Math.abs(person.totalBalanceCents)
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
        containerColor = CardSurface,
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
                        color = TextWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Odbiorca: ${person.name}",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }

                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Zamknij",
                        tint = TextSecondary
                    )
                }
            }

            // Priority group selector if debt spans multiple groups
            if (debtGroups.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Spłać w pierwszej kolejności (priorytet):",
                        color = TextSecondary,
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
                                    .background(if (isSelected) AccentGreen else BtnDark)
                                    .clickable { selectedPrimaryGroupId = grp.groupId }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "${grp.emoji} ${grp.groupName} ($grpDebtStr)",
                                    color = if (isSelected) DarkBtnText else TextWhite,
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
                    color = TextSecondary,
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
                                .background(if (isSelected) Color(0xFF0F261E) else BtnDark)
                                .clickable { selectedMethod = method }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = method.label,
                                color = if (isSelected) AccentGreen else TextWhite,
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
                            .background(CardInnerBg)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Numer telefonu do spłaty BLIK:",
                            color = TextSecondary,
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
                                color = if (hasPhone) TextWhite else TextMuted,
                                fontSize = 15.sp,
                                fontWeight = if (hasPhone) FontWeight.Bold else FontWeight.Normal
                            )
                            if (hasPhone) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(BtnDark)
                                        .clickable { copyToClipboard(rawPhone, "numer telefonu") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Kopiuj numer telefonu",
                                        tint = AccentGreen,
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
                            .background(CardInnerBg)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Numer rachunku bankowego (IBAN):",
                            color = TextSecondary,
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
                                color = if (hasIban) TextWhite else TextMuted,
                                fontSize = 14.sp,
                                fontWeight = if (hasIban) FontWeight.Bold else FontWeight.Normal
                            )
                            if (hasIban) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(BtnDark)
                                        .clickable { copyToClipboard(rawIban, "numer konta") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Kopiuj numer konta",
                                        tint = AccentGreen,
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
                            .background(CardInnerBg)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Rozliczenie bezpośrednie w gotówce",
                            color = TextSecondary,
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
                        focusedBorderColor = AccentGreen,
                        unfocusedBorderColor = Color(0xFF2B2F38),
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Maks. do uregulowania: ${formatMoney(maxDebtCents, person.currency)}",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(BtnDark)
                            .clickable {
                                amountText = maxDebtText
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Ustaw całość",
                            color = AccentGreen,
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
                        .background(CardInnerBg)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Podział spłaty na grupy:",
                        color = TextSecondary,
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
                                    color = TextWhite,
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
                                    color = if (alloc.allocatedCents > 0L) AccentGreen else TextMuted,
                                    fontSize = 11.sp
                                )
                            }

                            Text(
                                text = formatMoney(alloc.allocatedCents, alloc.currency),
                                color = if (alloc.allocatedCents > 0L) AccentGreen else TextMuted,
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
                placeholder = { Text("np. Spłata długu", color = TextMuted) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentGreen,
                    unfocusedBorderColor = Color(0xFF2B2F38),
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite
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
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = DarkBtnText,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = "Wyślij do zatwierdzenia",
                        color = DarkBtnText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}
