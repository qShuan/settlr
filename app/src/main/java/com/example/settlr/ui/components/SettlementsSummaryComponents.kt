package com.example.settlr.ui.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.GroupSimplifiedPlan
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.formatSignedCents
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.BadgeGreenBg
import com.example.settlr.ui.theme.BadgeRedBg
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import androidx.compose.foundation.layout.PaddingValues
import com.example.settlr.ui.theme.SettlrShapes

/**
 * Top header containing title, matters badge and refresh button.
 */
@Composable
internal fun SettlementsHeader(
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
            // Same title style as the other tabs' top bars
            Text(
                text = "Centrum Rozliczeń",
                color = OnSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 24.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )

            Spacer(modifier = Modifier.width(8.dp))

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
                        color = ElectricEmerald,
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
                        .background(SurfaceContainerHighest)
                        .clickable(onClick = onRefreshClick),
                    contentAlignment = Alignment.Center
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = ElectricEmerald,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Odśwież rozliczenia",
                            tint = OnSurfaceVariant,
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
internal fun CurrencySelectorChips(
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
                    .background(if (isSelected) ElectricEmerald else SurfaceContainerHighest)
                    .clickable { onSelect(currency) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayText,
                    color = if (isSelected) DarkButtonText else OnSurface,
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
internal fun TotalBalanceHeroCard(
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
        isPositive -> ElectricEmerald
        isNegative -> ExpenseRed
        else -> OnSurface
    }
    val iconBg = when {
        isPositive -> AccentGreenContainer
        isNegative -> BadgeRedBg
        else -> SurfaceContainerHighest
    }

    GlowCard(contentPadding = PaddingValues(18.dp)) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Twój całkowity bilans",
                color = OnSurfaceVariant,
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
                .background(SurfaceContainerHigh)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // To receive detail
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CallReceived,
                        contentDescription = null,
                        tint = ElectricEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Do odebrania",
                        color = ElectricEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatMoney(totalToReceiveCents, currency),
                    color = OnSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (debtorsCount == 1) "od 1 znajomego" else "od $debtorsCount znajomych",
                    color = OnSurfaceVariant,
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
                    color = OnSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (creditorsCount == 1) "dla 1 osoby" else "dla $creditorsCount osób",
                    color = OnSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }
}
/**
 * Quick actions section.
 */
@Composable
internal fun QuickActionsSection(
    totalSimplifiedTransfersCount: Int,
    payableTransfersCount: Int,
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
            color = OnSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )

        // Settle optimally button: highlighted only while the user still has a transfer to make
        // (a payment waiting for approval or other members' transfers only open the plan)
        val canPayAny = payableTransfersCount > 0
        val contentColor = if (canPayAny) DarkButtonText else OnSurface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(if (canPayAny) ElectricEmerald else SurfaceContainerHighest)
                .clickable(onClick = onOptimalSettleClick)
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (canPayAny) "Ureguluj wszystko optymalnie" else "Plan spłat",
                        color = contentColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val pillText = when {
                    canPayAny -> formatTransfersLabel(payableTransfersCount)
                    totalSimplifiedTransfersCount > 0 -> formatTransfersLabel(totalSimplifiedTransfersCount)
                    else -> "Rozliczone"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceContainerHigh)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = pillText,
                        color = ElectricEmerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        softWrap = false
                    )
                }
            }
        }

        // Remind all button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(SurfaceContainerHighest)
                .clickable(onClick = onRemindAllClick)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = ElectricEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Przypomnij wszystkim",
                    color = OnSurface,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Standard section title.
 */
@Composable
internal fun SectionTitle(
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
        // The title takes the remaining width (wrapping on narrow phones); the count never shrinks
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                color = OnSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = badgeText,
            color = badgeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            softWrap = false
        )
    }
}
/**
 * Bottom card summarizing live debt optimization status across groups in the selected currency
 * and opening the full settlement plan sheet.
 */
@Composable
internal fun DebtOptimizationCard(
    plans: List<GroupSimplifiedPlan>,
    enabledGroupsCount: Int,
    totalGroupsCount: Int,
    currency: String,
    hasMultipleCurrencies: Boolean = false,
    onOpenPlanClick: () -> Unit
) {
    val enabledPlans = plans.filter { it.isSimplificationActive }
    val enabledRawCount = enabledPlans.sumOf { it.rawTransfersCount }
    val enabledSimplifiedCount = enabledPlans.sumOf { it.transfers.size }
    val savedCount = (enabledRawCount - enabledSimplifiedCount).coerceAtLeast(0)
    val enabledSavedVolumeCents = enabledPlans.sumOf { it.savedVolumeCents }
    val previewTransfers = enabledPlans.flatMap { it.transfers }.take(3)

    val allEnabled = totalGroupsCount > 0 && enabledGroupsCount == totalGroupsCount
    val noneEnabled = totalGroupsCount > 0 && enabledGroupsCount == 0
    val currencyCode = currency.trim().uppercase()
    val currencyQualifier = if (hasMultipleCurrencies && currencyCode.isNotBlank()) " w $currencyCode" else ""

    val badgeText = when {
        totalGroupsCount == 0 -> "Brak grup"
        noneEnabled -> "Wyłączona"
        savedCount > 0 -> "z $enabledRawCount → $enabledSimplifiedCount"
        allEnabled && enabledSimplifiedCount == 0 -> "Rozliczone"
        totalGroupsCount == 1 -> if (hasMultipleCurrencies && currencyCode.isNotBlank()) "1/1 ($currencyCode)" else "1/1 grupa"
        hasMultipleCurrencies && currencyCode.isNotBlank() -> "$enabledGroupsCount/$totalGroupsCount ($currencyCode)"
        else -> "$enabledGroupsCount/$totalGroupsCount grup"
    }
    val isBadgeHighlighted = !noneEnabled && totalGroupsCount > 0
    val scopePrefix = when {
        totalGroupsCount == 1 -> "Włączona w Twojej grupie$currencyQualifier"
        allEnabled -> "Włączona we wszystkich grupach$currencyQualifier ($enabledGroupsCount/$totalGroupsCount)"
        else -> "Włączona w $enabledGroupsCount z $totalGroupsCount grup$currencyQualifier"
    }
    val savedVolumeSuffix = if (enabledSavedVolumeCents > 0L) {
        ", mniej przepływów o ${formatMoney(enabledSavedVolumeCents, currency)}"
    } else {
        ""
    }

    val description = when {
        totalGroupsCount == 0 ->
            "Utwórz grupę lub dołącz do istniejącej, aby korzystać z upraszczania długów."
        noneEnabled ->
            "Upraszczanie długów jest wyłączone we wszystkich grupach${if (currencyCode.isNotBlank()) " w walucie $currencyCode" else ""}. Możesz je włączyć w ustawieniach wybranej grupy."
        savedCount > 0 ->
            "$scopePrefix. Zredukowano przelewy z $enabledRawCount do $enabledSimplifiedCount (oszczędność: ${formatTransfersLabel(savedCount)}$savedVolumeSuffix). Kliknij, aby zobaczyć pełny plan spłat."
        enabledSimplifiedCount > 0 && enabledSavedVolumeCents > 0L ->
            "$scopePrefix — liczba przelewów jest minimalna (${formatTransfersLabel(enabledSimplifiedCount)}), a łączna kwota przepływów spadła o ${formatMoney(enabledSavedVolumeCents, currency)}."
        enabledSimplifiedCount > 0 ->
            "$scopePrefix — liczba przelewów w uproszczonych grupach jest już minimalna (${formatTransfersLabel(enabledSimplifiedCount)})."
        else ->
            "$scopePrefix — w uproszczonych grupach wszystkie długi są uregulowane."
    }

    Card(
        onClick = onOpenPlanClick,
        modifier = Modifier.fillMaxWidth(),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isBadgeHighlighted) AccentGreenContainer else SurfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Hub,
                        contentDescription = null,
                        tint = if (isBadgeHighlighted) ElectricEmerald else OnSurfaceVariant,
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
                            color = OnSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isBadgeHighlighted) AccentGreenContainer else SurfaceContainerHighest)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = if (isBadgeHighlighted) ElectricEmerald else OnSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = description,
                        color = OnSurfaceVariant,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            if (previewTransfers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    previewTransfers.forEach { transfer ->
                        SimplifiedTransferRow(transfer = transfer, showGroupName = true)
                    }
                    val hiddenCount = enabledSimplifiedCount - previewTransfers.size
                    if (hiddenCount > 0) {
                        Text(
                            text = "+ jeszcze ${formatTransfersLabel(hiddenCount)} w pełnym planie",
                            color = ElectricEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
/**
 * Reusable empty state placeholder card.
 */
@Composable
internal fun EmptyStateCard(message: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceContainer)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                color = OnSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = OnSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
