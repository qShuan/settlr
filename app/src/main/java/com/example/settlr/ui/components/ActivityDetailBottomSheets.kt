package com.example.settlr.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.repository.NotificationRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.example.settlr.data.model.ExpenseDebtTransfer
import com.example.settlr.data.model.ExpenseShareDetail
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.GroupSettlementItem
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMemberJoinedDate
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.formatSignedCents
import com.example.settlr.data.remote.SETTLEMENT_STATUS_PENDING
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.ui.screens.formatEventDateAndTime
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AmberAccent
import com.example.settlr.ui.theme.BadgeGreenBg
import com.example.settlr.ui.theme.BadgeRedBg
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.MemberAvatarNegative
import com.example.settlr.ui.theme.MemberAvatarNeutral
import com.example.settlr.ui.theme.MemberAvatarYou
import com.example.settlr.ui.theme.MintText
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SkyAccent
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainerHighest
import java.math.BigDecimal

private val DetailTileShape = RoundedCornerShape(16.dp)

/** Maps a split method enum to its label shown in the UI. */
fun splitMethodDisplayLabel(method: SplitMethod?): String = when (method) {
    SplitMethod.EQUAL -> "Po równo"
    SplitMethod.EXACT -> "Dokładne kwoty"
    SplitMethod.PERCENT -> "Procentowo"
    SplitMethod.SHARES -> "Wagi / udziały"
    SplitMethod.ADJUSTMENT -> "Z korektami"
    SplitMethod.ITEMIZED -> "Pozycje z paragonu"
    null -> "Standardowy"
}

/** Bottom sheet showing the full breakdown of a single expense. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseDetailBottomSheet(
    expense: GroupExpenseItem,
    groupId: String,
    groupName: String,
    groupEmoji: String,
    onDismissRequest: () -> Unit,
    onGoToGroup: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notificationRepository = remember { NotificationRepository() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currency = expense.currency ?: "PLN"
    val formattedDate = remember(expense.createdAt, expense.date) {
        formatEventDateAndTime(expense.createdAt, expense.date).takeUnless { it == "Brak daty" }.orEmpty()
    }

    val debtorsToMe = remember(expense.debts) { expense.debts.filter { it.isToCurrentUser } }
    var remindedUserIds by remember(expense.id) { mutableStateOf(emptySet<String>()) }
    var sendingUserIds by remember(expense.id) { mutableStateOf(emptySet<String>()) }

    val sendSingleReminder: (ExpenseDebtTransfer) -> Unit = { debt ->
        if (groupId.isNotBlank() && debt.fromUserId !in sendingUserIds && debt.fromUserId !in remindedUserIds) {
            sendingUserIds = sendingUserIds + debt.fromUserId
            scope.launch {
                try {
                    notificationRepository.sendReminder(
                        recipientId = debt.fromUserId,
                        groupId = groupId,
                        amountText = formatMoney(debt.amountCents, currency)
                    ).fold(
                        onSuccess = {
                            remindedUserIds = remindedUserIds + debt.fromUserId
                            Toast.makeText(context, "Wysłano przypomnienie do ${debt.fromName}", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(
                                context,
                                err.localizedMessage ?: "Nie udało się wysłać przypomnienia",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                } finally {
                    sendingUserIds = sendingUserIds - debt.fromUserId
                }
            }
        }
    }

    val sendAllReminders: () -> Unit = {
        val targets = debtorsToMe.filter { it.fromUserId !in remindedUserIds && it.fromUserId !in sendingUserIds }
        if (groupId.isNotBlank() && targets.isNotEmpty()) {
            val targetIds = targets.map { it.fromUserId }.toSet()
            sendingUserIds = sendingUserIds + targetIds
            scope.launch {
                try {
                    val results = coroutineScope {
                        targets.map { debt ->
                            async {
                                val result = notificationRepository.sendReminder(
                                    recipientId = debt.fromUserId,
                                    groupId = groupId,
                                    amountText = formatMoney(debt.amountCents, currency)
                                )
                                debt.fromUserId to result.isSuccess
                            }
                        }.awaitAll()
                    }
                    val succeededIds = results.filter { it.second }.map { it.first }
                    val sentCount = succeededIds.size
                    val failedCount = results.size - sentCount
                    remindedUserIds = remindedUserIds + succeededIds

                    val message = when {
                        sentCount > 0 && failedCount == 0 ->
                            if (sentCount == 1) "Wysłano przypomnienie" else "Wysłano przypomnienia ($sentCount)"
                        sentCount > 0 -> "Wysłano: $sentCount, błędy: $failedCount"
                        else -> "Nie udało się wysłać przypomnień"
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                } finally {
                    sendingUserIds = sendingUserIds - targetIds
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SurfaceBase,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SheetDragHandle()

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
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = categoryEmoji(expense.category), fontSize = 22.sp)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = expense.title,
                            color = OnSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$groupEmoji $groupName",
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (formattedDate.isNotBlank()) {
                                Text(
                                    text = "  •  ",
                                    color = OnSurfaceMuted,
                                    fontSize = 12.sp
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = OnSurfaceMuted,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = formattedDate,
                                    color = OnSurfaceMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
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

            GlowCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "KWOTA WYDATKU")
                    DetailPill(
                        text = "${categoryEmoji(expense.category)} ${expense.category}",
                        containerColor = SurfaceContainerHigh,
                        contentColor = SkyAccent
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = expense.amount,
                    color = OnSurface,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailPill(
                        text = "Podział: ${splitMethodDisplayLabel(expense.splitMethod)}",
                        containerColor = AccentGreenContainer,
                        contentColor = MintText
                    )

                    UserNetImpactBadge(expense = expense, currency = currency)
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.AutoMirrored.Outlined.Notes,
                    title = "Notatka"
                )
                if (expense.description.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DetailTileShape)
                            .background(SurfaceContainerHigh)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = expense.description,
                            color = OnSurface,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                } else {
                    Text(
                        text = "Brak notatki do tego wydatku.",
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.AutoMirrored.Filled.CallSplit,
                    title = "Rozliczenie między uczestnikami"
                )
                if (expense.debts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        expense.debts.forEach { debt ->
                            val canRemind = debt.isToCurrentUser && groupId.isNotBlank()
                            DebtTransferRow(
                                debt = debt,
                                currency = currency,
                                showRemindButton = canRemind,
                                isReminded = debt.fromUserId in remindedUserIds,
                                isSendingReminder = debt.fromUserId in sendingUserIds,
                                onRemindClick = { sendSingleReminder(debt) }
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DetailTileShape)
                            .background(SurfaceContainerHigh)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = ElectricEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Brak zaległości za ten wydatek.",
                            color = OnSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    title = "Opłacono przez"
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (expense.payers.isNotEmpty()) {
                        expense.payers.forEach { payer ->
                            PersonAmountRow(
                                name = payer.name,
                                initials = payer.initials,
                                subtitle = "Zapłacono",
                                amountText = formatMoney(payer.amountCents, currency),
                                amountColor = MintText,
                                avatarBg = if (payer.isCurrentUser) MemberAvatarYou else MemberAvatarNeutral,
                                avatarTextColor = if (payer.isCurrentUser) ElectricEmerald else OnSurface
                            )
                        }
                    } else {
                        PersonAmountRow(
                            name = expense.paidBy,
                            initials = extractInitials(expense.paidBy),
                            subtitle = "Zapłacono",
                            amountText = expense.amount,
                            amountColor = MintText,
                            avatarBg = if (expense.isPaidByUser) MemberAvatarYou else MemberAvatarNeutral,
                            avatarTextColor = if (expense.isPaidByUser) ElectricEmerald else OnSurface
                        )
                    }
                }
            }

            if (expense.shares.isNotEmpty()) {
                SectionCard(verticalSpacing = 10.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            icon = Icons.Outlined.PieChart,
                            title = "Podział kosztów"
                        )
                        DetailPill(
                            text = splitMethodDisplayLabel(expense.splitMethod),
                            containerColor = SurfaceContainerHigh,
                            contentColor = OnSurfaceVariant
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        expense.shares.forEach { share ->
                            PersonAmountRow(
                                name = share.name,
                                initials = share.initials,
                                subtitle = shareMethodSubtitle(share, expense.splitMethod, currency),
                                amountText = formatMoney(share.amountCents, currency),
                                amountColor = OnSurface,
                                avatarBg = if (share.isCurrentUser) MemberAvatarYou else MemberAvatarNeutral,
                                avatarTextColor = if (share.isCurrentUser) ElectricEmerald else OnSurface
                            )
                        }
                    }
                }
            }

            if (expense.receiptItems.isNotEmpty()) {
                SectionCard(verticalSpacing = 10.dp) {
                    SectionHeader(
                        icon = Icons.AutoMirrored.Filled.ListAlt,
                        title = "Pozycje z paragonu"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        expense.receiptItems.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DetailTileShape)
                                    .background(SurfaceContainerHigh)
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name.ifBlank { "Pozycja" },
                                        color = OnSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.participantNames.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = item.participantNames.joinToString(", "),
                                            color = OnSurfaceVariant,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = formatMoney(item.amountCents, currency),
                                    color = OnSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (debtorsToMe.isNotEmpty() && groupId.isNotBlank()) {
                val remainingCount = debtorsToMe.count { it.fromUserId !in remindedUserIds }
                val isSendingAny = debtorsToMe.any { it.fromUserId in sendingUserIds }
                val allReminded = remainingCount == 0
                val buttonLabel = when {
                    allReminded -> if (debtorsToMe.size == 1) "Przypomnienie wysłane" else "Wysłano przypomnienia wszystkim"
                    debtorsToMe.size == 1 -> "Przypomnij (${debtorsToMe.single().fromName})"
                    else -> "Przypomnij wszystkim ($remainingCount)"
                }

                Button(
                    onClick = sendAllReminders,
                    enabled = !allReminded && !isSendingAny,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricEmerald,
                        disabledContainerColor = SurfaceContainerHighest
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (isSendingAny) {
                        CircularProgressIndicator(
                            color = ElectricEmerald,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (allReminded) Icons.Default.Check else Icons.Outlined.Notifications,
                            contentDescription = null,
                            tint = if (allReminded) ElectricEmerald else DarkButtonText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = buttonLabel,
                            color = if (allReminded) OnSurfaceVariant else DarkButtonText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (onGoToGroup != null) {
                GoToGroupButton(
                    onClick = {
                        onDismissRequest()
                        onGoToGroup()
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/** Bottom sheet showing details of a recorded settlement, including its note and status. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettlementDetailBottomSheet(
    settlement: GroupSettlementItem,
    groupName: String,
    groupEmoji: String,
    onDismissRequest: () -> Unit,
    onGoToGroup: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val formattedDate = remember(settlement.createdAt, settlement.date) {
        formatEventDateAndTime(settlement.createdAt, settlement.date).takeUnless { it == "Brak daty" }.orEmpty()
    }
    val isPending = settlement.status == SETTLEMENT_STATUS_PENDING

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SurfaceBase,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SheetDragHandle()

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
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AccentGreenContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🤝", fontSize = 22.sp)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Szczegóły spłaty",
                            color = OnSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$groupEmoji $groupName",
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (formattedDate.isNotBlank()) {
                                Text(text = "  •  ", color = OnSurfaceMuted, fontSize = 12.sp)
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = OnSurfaceMuted,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(text = formattedDate, color = OnSurfaceMuted, fontSize = 12.sp, maxLines = 1)
                            }
                        }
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

            GlowCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "KWOTA SPŁATY")
                    DetailPill(
                        text = if (isPending) "Oczekuje" else "Zatwierdzona",
                        containerColor = if (isPending) AmberAccent.copy(alpha = 0.16f) else BadgeGreenBg,
                        contentColor = if (isPending) AmberAccent else ElectricEmerald
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = settlement.amount,
                    color = when {
                        settlement.isReceivedByMe -> ElectricEmerald
                        settlement.isPaidByMe -> ExpenseRed
                        else -> OnSurface
                    },
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val roleLabel = when {
                        settlement.isReceivedByMe -> "Otrzymano spłatę"
                        settlement.isPaidByMe -> "Spłacono dług"
                        else -> "Rozliczenie w grupie"
                    }
                    DetailPill(
                        text = roleLabel,
                        containerColor = SurfaceContainerHigh,
                        contentColor = OnSurfaceVariant
                    )
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.AutoMirrored.Filled.CallSplit,
                    title = "Przepływ środków"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DetailTileShape)
                        .background(SurfaceContainerHigh)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        AvatarBadge(
                            initials = extractInitials(settlement.fromName),
                            backgroundColor = if (settlement.isPaidByMe) MemberAvatarNegative else MemberAvatarNeutral,
                            textColor = if (settlement.isPaidByMe) ExpenseRed else OnSurface
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = settlement.fromName,
                            color = OnSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ElectricEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = settlement.toName,
                            color = OnSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = settlement.amount,
                        color = when {
                            settlement.isReceivedByMe -> ElectricEmerald
                            settlement.isPaidByMe -> ExpenseRed
                            else -> OnSurface
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.AutoMirrored.Outlined.Notes,
                    title = "Notatka / metoda płatności"
                )
                if (settlement.note.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DetailTileShape)
                            .background(SurfaceContainerHigh)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = settlement.note,
                            color = OnSurface,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                } else {
                    Text(
                        text = "Brak notatki do tej spłaty.",
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            if (onGoToGroup != null) {
                GoToGroupButton(
                    onClick = {
                        onDismissRequest()
                        onGoToGroup()
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/** Bottom sheet for a member-joined activity item, listing all group members and highlighting the new one. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemberJoinedDetailBottomSheet(
    group: GroupDashboardState,
    joinedMember: GroupMemberItem,
    onDismissRequest: () -> Unit,
    onGoToGroup: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val joinedDateTime = remember(joinedMember.joinedAt) {
        formatEventDateAndTime(joinedMember.joinedAt, "").takeUnless { it == "Brak daty" }.orEmpty()
    }
    val totalMembersCount = group.members.size.coerceAtLeast(group.memberCount)
    val sortedMembers = remember(group.members, joinedMember.userId, group.createdBy) {
        group.members.sortedWith(
            compareByDescending<GroupMemberItem> { it.userId == joinedMember.userId }
                .thenByDescending { it.role.equals("owner", ignoreCase = true) || it.userId == group.createdBy }
                .thenByDescending { it.isCurrentUser }
                .thenBy { it.name.lowercase() }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SurfaceBase,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SheetDragHandle()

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
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AccentGreenContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = group.emoji, fontSize = 22.sp)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nowy członek grupy",
                            color = OnSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = group.groupName,
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (joinedDateTime.isNotBlank()) {
                                Text(text = "  •  ", color = OnSurfaceMuted, fontSize = 12.sp)
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = OnSurfaceMuted,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = joinedDateTime,
                                    color = OnSurfaceMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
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

            GlowCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "NOWA OSOBA W GRUPIE")
                    DetailPill(
                        text = "Nowy członek",
                        containerColor = BadgeGreenBg,
                        contentColor = ElectricEmerald
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MemberAvatarYou),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = joinedMember.initials.ifBlank { extractInitials(joinedMember.name) },
                            color = ElectricEmerald,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = joinedMember.name,
                            color = OnSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = joinedMember.detail.trim()
                            .takeIf { it.isNotBlank() && !it.equals(joinedMember.name, ignoreCase = true) }
                            ?: memberRoleLabel(joinedMember.role)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitleText,
                            color = OnSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailPill(
                        text = if (totalMembersCount == 1) "1 uczestnik w grupie" else "$totalMembersCount uczestników w grupie",
                        containerColor = AccentGreenContainer,
                        contentColor = MintText
                    )
                    DetailPill(
                        text = "Rola: ${memberRoleLabel(joinedMember.role)}",
                        containerColor = SurfaceContainerHigh,
                        contentColor = OnSurfaceVariant
                    )
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.Outlined.Group,
                    title = "Wszyscy członkowie ($totalMembersCount)"
                )

                if (sortedMembers.isEmpty()) {
                    Text(
                        text = "Brak listy członków dla tej grupy.",
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sortedMembers.forEach { member ->
                            val isNew = member.userId == joinedMember.userId
                            val isOwner = member.role.equals("owner", ignoreCase = true) || member.userId == group.createdBy
                            val isViewer = member.role.equals("viewer", ignoreCase = true)
                            val joinedDateShort = member.joinedAt?.let { formatMemberJoinedDate(it) }
                                ?.takeIf { it != "Brak danych" }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DetailTileShape)
                                    .background(SurfaceContainerHigh)
                                    .then(
                                        if (isNew) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = ElectricEmerald.copy(alpha = 0.45f),
                                                shape = DetailTileShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    AvatarBadge(
                                        initials = member.initials.ifBlank { extractInitials(member.name) },
                                        backgroundColor = if (isNew || member.isCurrentUser) MemberAvatarYou else MemberAvatarNeutral,
                                        textColor = if (isNew || member.isCurrentUser) ElectricEmerald else OnSurface
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = member.name,
                                                color = OnSurface,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isNew) {
                                                DetailPill(
                                                    text = "Nowy",
                                                    containerColor = BadgeGreenBg,
                                                    contentColor = ElectricEmerald
                                                )
                                            }
                                            if (member.isCurrentUser) {
                                                DetailPill(
                                                    text = "Ty",
                                                    containerColor = AccentGreenContainer,
                                                    contentColor = MintText
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val memberSubtitle = when {
                                            joinedDateShort != null -> "W grupie od: $joinedDateShort"
                                            member.detail.isNotBlank() && !member.detail.equals(member.name, ignoreCase = true) -> member.detail
                                            else -> memberRoleLabel(member.role)
                                        }
                                        Text(
                                            text = memberSubtitle,
                                            color = OnSurfaceVariant,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                val roleBadgeColor = when {
                                    isOwner -> SkyAccent
                                    isViewer -> AmberAccent
                                    else -> OnSurfaceVariant
                                }
                                DetailPill(
                                    text = memberRoleLabel(if (isOwner) "owner" else member.role),
                                    containerColor = SurfaceContainerHighest,
                                    contentColor = roleBadgeColor
                                )
                            }
                        }
                    }
                }
            }

            if (onGoToGroup != null) {
                GoToGroupButton(
                    onClick = {
                        onDismissRequest()
                        onGoToGroup()
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/** Full-width button navigating from a detail sheet directly to the group on the dashboard. */
@Composable
private fun GoToGroupButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = SurfaceContainerHighest),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Group,
            contentDescription = null,
            tint = ElectricEmerald,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Przejdź do grupy",
            color = OnSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = ElectricEmerald,
            modifier = Modifier.size(16.dp)
        )
    }
}

/** Translates a backend group role key to a display label. */
private fun memberRoleLabel(role: String): String = when (role.trim().lowercase()) {
    "owner" -> "Właściciel"
    "admin" -> "Admin"
    "viewer" -> "Obserwator"
    else -> "Członek"
}

@Composable
private fun SheetDragHandle() {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(SurfaceContainerHighest)
        )
    }
}

@Composable
private fun DetailPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Renders the current user's net impact badge for the expense. */
@Composable
private fun UserNetImpactBadge(expense: GroupExpenseItem, currency: String) {
    if (!expense.isUserInvolved) {
        DetailPill(
            text = "Brak Twojego udziału",
            containerColor = SurfaceContainerHighest,
            contentColor = OnSurfaceVariant
        )
        return
    }
    val net = expense.userNetCents
    when {
        net == null -> Unit
        net > 0L -> DetailPill(
            text = "+${formatMoney(net, currency)} do odebrania",
            containerColor = BadgeGreenBg,
            contentColor = ElectricEmerald
        )
        net < 0L -> DetailPill(
            text = "-${formatMoney(Math.abs(net), currency)} Twój dług",
            containerColor = BadgeRedBg,
            contentColor = ExpenseRed
        )
        else -> DetailPill(
            text = "Rozliczone",
            containerColor = SurfaceContainerHighest,
            contentColor = OnSurfaceVariant
        )
    }
}

/** Row displaying a single transfer from debtor to creditor with an optional reminder button. */
@Composable
private fun DebtTransferRow(
    debt: ExpenseDebtTransfer,
    currency: String,
    showRemindButton: Boolean = false,
    isReminded: Boolean = false,
    isSendingReminder: Boolean = false,
    onRemindClick: () -> Unit = {}
) {
    val amountColor = when {
        debt.isToCurrentUser -> ElectricEmerald
        debt.isFromCurrentUser -> ExpenseRed
        else -> OnSurface
    }
    val avatarBg = when {
        debt.isFromCurrentUser -> MemberAvatarNegative
        debt.isToCurrentUser -> MemberAvatarYou
        else -> MemberAvatarNeutral
    }
    val avatarTint = when {
        debt.isFromCurrentUser -> ExpenseRed
        debt.isToCurrentUser -> ElectricEmerald
        else -> OnSurface
    }
    val statusHint = when {
        debt.isFromCurrentUser -> "Do oddania"
        debt.isToCurrentUser -> "Do odebrania"
        else -> "Do rozliczenia"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DetailTileShape)
            .background(SurfaceContainerHigh)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            AvatarBadge(
                initials = debt.fromInitials,
                backgroundColor = avatarBg,
                textColor = avatarTint
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = debt.fromName,
                        color = OnSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = OnSurfaceMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = debt.toName,
                        color = OnSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusHint,
                    color = OnSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatMoney(debt.amountCents, currency),
                color = amountColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            if (showRemindButton) {
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isReminded) SurfaceContainerHighest else AccentGreenContainer)
                        .then(
                            if (!isReminded && !isSendingReminder) Modifier.clickable(onClick = onRemindClick)
                            else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isSendingReminder -> CircularProgressIndicator(
                            color = ElectricEmerald,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        isReminded -> Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Przypomnienie wysłane",
                            tint = ElectricEmerald,
                            modifier = Modifier.size(17.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "Przypomnij osobie ${debt.fromName}",
                            tint = ElectricEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Reusable row with an initials avatar, name, subtitle, and right-aligned amount. */
@Composable
private fun PersonAmountRow(
    name: String,
    initials: String,
    subtitle: String,
    amountText: String,
    amountColor: Color,
    avatarBg: Color,
    avatarTextColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DetailTileShape)
            .background(SurfaceContainerHigh)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            AvatarBadge(
                initials = initials,
                backgroundColor = avatarBg,
                textColor = avatarTextColor
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    color = OnSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = OnSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = amountText,
            color = amountColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AvatarBadge(
    initials: String,
    backgroundColor: Color,
    textColor: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Builds a short subtitle describing how a participant's share was calculated. */
private fun shareMethodSubtitle(
    share: ExpenseShareDetail,
    method: SplitMethod?,
    currency: String
): String = when (method) {
    SplitMethod.PERCENT -> share.sharePercent?.let { "${formatTrimmedDecimal(it)}%" } ?: "Procentowo"
    SplitMethod.SHARES -> share.shareWeight?.let { "Waga: ${formatTrimmedDecimal(it)}×" } ?: "Udziały"
    SplitMethod.ADJUSTMENT -> {
        val adj = share.shareAdjustmentCents
        if (adj != null && adj != 0L) {
            "Korekta: ${formatSignedCents(adj)} ${formatCurrencySymbol(currency)}"
        } else {
            "Po równo (bez korekty)"
        }
    }
    SplitMethod.EQUAL -> "Po równo"
    SplitMethod.EXACT -> "Dokładna kwota"
    SplitMethod.ITEMIZED -> "Z pozycji paragonu"
    null -> "Udział w wydatku"
}

/** Formats a decimal without trailing zeros using a Polish decimal comma. */
private fun formatTrimmedDecimal(value: BigDecimal): String =
    value.stripTrailingZeros().toPlainString().replace('.', ',')
