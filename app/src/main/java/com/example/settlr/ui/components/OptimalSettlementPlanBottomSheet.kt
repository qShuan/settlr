package com.example.settlr.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.GroupSimplifiedPlan
import com.example.settlr.data.model.SimplifiedTransferItem
import com.example.settlr.data.model.formatMoney
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.DividerDark
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainerHighest

/**
 * Formats noun count for "przelew".
 */
internal fun formatTransfersLabel(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        count == 1 -> "1 przelew"
        mod10 in 2..4 && mod100 !in 12..14 -> "$count przelewy"
        else -> "$count przelewów"
    }
}

/**
 * Modal bottom sheet presenting the simplified (minimum-transfer) settlement plan across active groups.
 * Allows the current user to settle any outgoing transfer directly via [SettleUpBottomSheet].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OptimalSettlementPlanBottomSheet(
    plans: List<GroupSimplifiedPlan>,
    totalRawTransfersCount: Int,
    totalSimplifiedTransfersCount: Int,
    canPayTransfer: (SimplifiedTransferItem) -> Boolean,
    onPayTransferClick: (SimplifiedTransferItem) -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val savedCount = (totalRawTransfersCount - totalSimplifiedTransfersCount).coerceAtLeast(0)
    val myOutgoingTransfers = plans.flatMap { it.transfers }.filter { it.isFromCurrentUser }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentGreenContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.AltRoute,
                            contentDescription = null,
                            tint = ElectricEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Optymalny plan rozliczeń",
                            color = OnSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val hasNonSimplifiedPlans = plans.any { !it.isSimplificationActive }
                        val scopeSuffix = if (hasNonSimplifiedPlans) " (wszystkie grupy)" else ""
                        Text(
                            text = if (savedCount > 0) {
                                "Łącznie ${formatTransfersLabel(totalSimplifiedTransfersCount)}$scopeSuffix — zredukowano z $totalRawTransfersCount"
                            } else if (totalSimplifiedTransfersCount > 0) {
                                "Łącznie do wykonania$scopeSuffix: ${formatTransfersLabel(totalSimplifiedTransfersCount)}"
                            } else {
                                "Brak otwartych długów do rozliczenia"
                            },
                            color = if (savedCount > 0) ElectricEmerald else OnSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (savedCount > 0) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }

                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Zamknij",
                        tint = OnSurfaceVariant
                    )
                }
            }

            if (plans.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceContainerHigh)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = ElectricEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Wszystkie długi w grupach są uregulowane.",
                            color = OnSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Section 1: Transfers the current user should execute
                    if (myOutgoingTransfers.isNotEmpty()) {
                        Text(
                            text = "TWOJE PRZELEWY DO WYKONANIA",
                            color = OnSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            myOutgoingTransfers.forEach { transfer ->
                                val canPay = canPayTransfer(transfer)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(SurfaceContainerHigh)
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text(
                                            text = "${transfer.groupEmoji} ${transfer.groupName}",
                                            color = OnSurfaceVariant,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "Ty",
                                                color = OnSurface,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = null,
                                                tint = ElectricEmerald,
                                                modifier = Modifier
                                                    .padding(horizontal = 5.dp)
                                                    .size(14.dp)
                                            )
                                            Text(
                                                text = transfer.toName,
                                                color = OnSurface,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = formatMoney(transfer.amountCents, transfer.currency),
                                            color = ExpenseRed,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Button(
                                        onClick = { onPayTransferClick(transfer) },
                                        enabled = canPay,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricEmerald,
                                            contentColor = DarkButtonText,
                                            disabledContainerColor = SurfaceContainerHighest,
                                            disabledContentColor = OnSurfaceMuted
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 40.dp)
                                    ) {
                                        Text(
                                            text = if (canPay) "Ureguluj" else "Oczekuje",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = DividerDark, thickness = 1.dp)
                    } else {
                        val anyReduced = plans.any { it.isSimplificationActive && (it.savedTransfersCount > 0 || it.savedVolumeCents > 0L) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AccentGreenContainer)
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                        ) {
                            Text(
                                text = if (anyReduced) {
                                    "Nie musisz robić żadnego przelewu — po uproszczeniu długów Twoje saldo nie wymaga spłaty."
                                } else {
                                    "Nie masz żadnych przelewów do wykonania — pozostali uczestnicy rozliczają się z Tobą lub między sobą."
                                },
                                color = ElectricEmerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    // Section 2: Full per-group simplified plan (including transfers between other members)
                    Text(
                        text = "PEŁNY PLAN ROZLICZEŃ W GRUPACH",
                        color = OnSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )

                    plans.forEach { plan ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SurfaceContainerHigh)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${plan.groupEmoji} ${plan.groupName}",
                                    color = OnSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                val badgeText = when {
                                    !plan.simplifyDebtsEnabled -> "Bez uproszczenia"
                                    plan.simplificationPausedForFormerMembers -> "Tryb par (były członek)"
                                    plan.savedTransfersCount > 0 -> "z ${plan.rawTransfersCount} → ${plan.transfers.size}"
                                    else -> "Optymalny"
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (plan.isSimplificationActive) AccentGreenContainer else SurfaceContainerHighest)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = if (plan.isSimplificationActive) ElectricEmerald else OnSurfaceVariant,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = false
                                    )
                                }
                            }

                            if (plan.isSimplificationActive && plan.savedVolumeCents > 0L) {
                                Text(
                                    text = "Mniej zbędnych przepływów o ${formatMoney(plan.savedVolumeCents, plan.currency)}",
                                    color = OnSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }

                            plan.transfers.forEach { transfer ->
                                SimplifiedTransferRow(transfer = transfer)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact single-line transfer row shared between the optimal plan sheet and the group dashboard card.
 */
@Composable
internal fun SimplifiedTransferRow(
    transfer: SimplifiedTransferItem,
    showGroupName: Boolean = false
) {
    val amountColor = when {
        transfer.isToCurrentUser -> ElectricEmerald
        transfer.isFromCurrentUser -> ExpenseRed
        else -> OnSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceContainerHighest)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = transfer.fromName,
                    color = if (transfer.isFromCurrentUser) ExpenseRed else OnSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = ElectricEmerald,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(14.dp)
                )
                Text(
                    text = transfer.toName,
                    color = if (transfer.isToCurrentUser) ElectricEmerald else OnSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (showGroupName) {
                Text(
                    text = "${transfer.groupEmoji} ${transfer.groupName}",
                    color = OnSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = formatMoney(transfer.amountCents, transfer.currency),
            color = amountColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            softWrap = false
        )
    }
}
