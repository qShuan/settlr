package com.example.settlr.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.outgoingPendingCents
import com.example.settlr.data.model.payableGroups
import com.example.settlr.data.model.decimalToCents
import com.example.settlr.data.model.formatMoney
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.DividerDark
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface

/**
 * Person card when user is in debt.
 * When clicked, expands to reveal the exact debt breakdown by group.
 * Group breakdown displays RED for negative amounts (with '-') and GREEN for positive amounts (with '+').
 */
@Composable
internal fun CreditorPersonCard(
    person: SettlementPersonItem,
    isExpanded: Boolean,
    processingSettlementIds: Set<String>,
    onToggleExpand: () -> Unit,
    onSettleClick: () -> Unit,
    onApproveSettlement: (String) -> Unit,
    onRejectSettlement: (String) -> Unit,
    onCancelSettlement: (String) -> Unit,
    groupsById: Map<String, GroupDashboardState> = emptyMap()
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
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
                            .background(SurfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = person.initials,
                            color = OnSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = person.name,
                            color = OnSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val subtitle = when {
                            person.groupBreakdowns.size > 1 -> "${person.groupBreakdowns.size} grupy z zaległościami"
                            person.groupBreakdowns.size == 1 -> person.groupBreakdowns.first().groupName
                            person.outgoingPendingCents > 0L -> "Oczekuje na zatwierdzenie"
                            else -> "Grupowe"
                        }
                        Text(
                            text = subtitle,
                            color = OnSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        val isPendingOnlyZero = person.totalBalanceCents == 0L && person.outgoingPendingCents > 0L
                        Text(
                            text = formatMoney(person.totalBalanceCents, person.currency),
                            color = if (isPendingOnlyZero) OnSurfaceVariant else ExpenseRed,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isPendingOnlyZero) "oczekuje" else "grupowe",
                            color = OnSurfaceMuted,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Zwiń" else "Rozwiń grupy",
                        tint = OnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // This person may also have paid the user in another group: approve it here too
            PendingApprovalBanners(
                person = person,
                processingSettlementIds = processingSettlementIds,
                onApproveSettlement = onApproveSettlement,
                onRejectSettlement = onRejectSettlement
            )

            // Payments the user already sent to this person; they do not change the balance until approved
            val outgoingPendingCents = person.outgoingPendingCents
            val canSettle = person.payableGroups().isNotEmpty()
            val coveredByOtherGroupPending = !canSettle &&
                outgoingPendingCents == 0L &&
                person.groupBreakdowns.any { it.amountCents < 0L }
            if (outgoingPendingCents > 0L) {
                OutgoingPendingNotices(person, processingSettlementIds, onCancelSettlement)
            } else if (coveredByOtherGroupPending) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "W grupie czeka już Twoja spłata na zatwierdzenie",
                    color = OnSurfaceVariant,
                    fontSize = 12.sp
                )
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

                    if (person.groupBreakdowns.isNotEmpty()) {
                        Text(
                            text = "Z jakich grup masz dług:",
                            color = OnSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )

                        person.groupBreakdowns.forEach { breakdown ->
                            val isPositive = breakdown.amountCents > 0L
                            val isNegative = breakdown.amountCents < 0L
                            val amountColor = when {
                                isPositive -> ElectricEmerald
                                isNegative -> ExpenseRed
                                else -> OnSurface
                            }
                            val amountText = when {
                                isPositive -> "+${formatMoney(breakdown.amountCents, breakdown.currency)}"
                                else -> formatMoney(breakdown.amountCents, breakdown.currency)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceContainerHigh)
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
                                        color = OnSurface,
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
                    } else if (person.outgoingPendingSettlements.isNotEmpty()) {
                        Text(
                            text = "Spłaty oczekujące na zatwierdzenie:",
                            color = OnSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )

                        person.outgoingPendingSettlements.forEach { pending ->
                            val grp = groupsById[pending.groupId]
                            val emoji = grp?.emoji ?: "👥"
                            val groupLabel = grp?.groupName ?: "Grupa"
                            val pendingCurrency = pending.currency ?: person.currency
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceContainerHigh)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = emoji, fontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = groupLabel,
                                        color = OnSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = formatMoney(decimalToCents(pending.amount), pendingCurrency),
                                    color = OnSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    // Single action button; disabled when pending payments already cover the whole debt
                    Button(
                        onClick = onSettleClick,
                        enabled = canSettle,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricEmerald,
                            contentColor = DarkButtonText,
                            disabledContainerColor = SurfaceContainerHighest,
                            disabledContentColor = OnSurfaceMuted
                        ),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = if (canSettle) "Ureguluj" else "Spłata czeka na zatwierdzenie",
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
internal fun DebtorPersonCard(
    person: SettlementPersonItem,
    isExpanded: Boolean,
    processingSettlementIds: Set<String>,
    onToggleExpand: () -> Unit,
    onRemindClick: () -> Unit,
    onApproveSettlement: (String) -> Unit,
    onRejectSettlement: (String) -> Unit,
    onCancelSettlement: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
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
                            .background(SurfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = person.initials,
                            color = OnSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = person.name,
                            color = OnSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val hasPending = person.pendingSettlements.isNotEmpty()
                        val subtitle = if (hasPending) {
                            "Oczekuje na zatwierdzenie spłaty"
                        } else if (person.groupBreakdowns.size > 1) {
                            "${person.groupBreakdowns.size} grupy"
                        } else {
                            person.groupBreakdowns.firstOrNull()?.groupName ?: "Grupowe"
                        }
                        Text(
                            text = subtitle,
                            color = if (hasPending) ElectricEmerald else OnSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (hasPending) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        val pendingList = person.pendingSettlements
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
                        val totalColor = if (displayCents >= 0L) ElectricEmerald else ExpenseRed

                        Text(
                            text = formattedTotal,
                            color = totalColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (pendingList.isNotEmpty()) "Do zatwierdzenia" else "Oczekuje",
                            color = OnSurfaceMuted,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Zwiń" else "Rozwiń grupy",
                        tint = OnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Pending settlement confirmation banner(s)
            PendingApprovalBanners(
                person = person,
                processingSettlementIds = processingSettlementIds,
                onApproveSettlement = onApproveSettlement,
                onRejectSettlement = onRejectSettlement
            )

            // Outgoing payments the user sent to this person (e.g. from another group) remain visible
            OutgoingPendingNotices(person, processingSettlementIds, onCancelSettlement)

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
                        color = OnSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )

                    person.groupBreakdowns.forEach { breakdown ->
                        val isPositive = breakdown.amountCents > 0L
                        val isNegative = breakdown.amountCents < 0L
                        val amountColor = when {
                            isPositive -> ElectricEmerald
                            isNegative -> ExpenseRed
                            else -> OnSurface
                        }
                        val amountText = when {
                            isPositive -> "+${formatMoney(breakdown.amountCents, breakdown.currency)}"
                            else -> formatMoney(breakdown.amountCents, breakdown.currency)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceContainerHigh)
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
                                    color = OnSurface,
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

                    if (person.pendingSettlements.isEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        if (person.isReminded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(SurfaceContainerHighest.copy(alpha = 0.6f))
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Wysłano przypomnienie",
                                        color = OnSurfaceVariant,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = onRemindClick,
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceContainerHighest),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = null,
                                    tint = ElectricEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Przypomnij o spłacie",
                                    color = OnSurface,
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
 * Payments [SettlementPersonItem.pendingSettlements] the person sent to the current user, each with
 * approve / reject buttons. Shown on both card types, because a person can owe the user in one group
 * while the user owes them more in another.
 */
@Composable
private fun PendingApprovalBanners(
    person: SettlementPersonItem,
    processingSettlementIds: Set<String>,
    onApproveSettlement: (String) -> Unit,
    onRejectSettlement: (String) -> Unit
) {
    val pendingList = person.pendingSettlements
    if (pendingList.isNotEmpty()) {
        pendingList.forEach { pending ->
            val isProcessing = processingSettlementIds.contains(pending.id)
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceContainerHigh)
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Payments,
                        contentDescription = null,
                        tint = ElectricEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val methodNote = pending.note?.takeIf { it.isNotBlank() } ?: "w gotówce"
                    val pendingCurrency = pending.currency ?: person.currency
                    val formattedPendingAmount = formatMoney(decimalToCents(pending.amount), pendingCurrency)
                    Text(
                        text = "${person.name} oznaczył(a) oddanie $formattedPendingAmount ($methodNote)",
                        color = OnSurface,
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
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricEmerald),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(40.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = DarkButtonText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Zatwierdź odbiór",
                                color = DarkButtonText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Button(
                        onClick = { onRejectSettlement(pending.id) },
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceContainerHighest),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Text(
                            text = "Odrzuć",
                            color = OnSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Payments the current user sent to this person that still wait for approval. They don't change the
 * balance yet, so the user can withdraw one (e.g. a wrong amount) instead of waiting for a rejection.
 */
@Composable
private fun OutgoingPendingNotices(
    person: SettlementPersonItem,
    processingSettlementIds: Set<String>,
    onCancelSettlement: (String) -> Unit
) {
    person.outgoingPendingSettlements.forEach { pending ->
        val pendingCurrency = pending.currency ?: person.currency
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Czeka na zatwierdzenie przez ${person.name}: " +
                    formatMoney(decimalToCents(pending.amount), pendingCurrency),
                color = OnSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { onCancelSettlement(pending.id) },
                enabled = !processingSettlementIds.contains(pending.id)
            ) {
                Text("Wycofaj", color = ExpenseRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
