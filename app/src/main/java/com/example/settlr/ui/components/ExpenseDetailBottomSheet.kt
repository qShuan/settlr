package com.example.settlr.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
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
import com.example.settlr.ui.theme.SurfaceContainer
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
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
import androidx.compose.material3.SheetValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.ExpenseDebtTransfer
import com.example.settlr.data.model.ExpenseShareDetail
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.MemberBalanceItem
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.formatSignedCents
import com.example.settlr.data.remote.SendBulkReminderItem
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.data.repository.NotificationRepository
import com.example.settlr.ui.screens.formatEventDateAndTime
import com.example.settlr.ui.theme.AccentGreenContainer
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
import kotlinx.coroutines.launch
import java.math.BigDecimal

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

/**
 * Bottom sheet showing the full breakdown of a single expense.
 * Reminders are enabled only for participants who still have a positive balance owed to the current user
 * in [groupBalances], sending their actual net balance in the group.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseDetailBottomSheet(
    expense: GroupExpenseItem,
    groupId: String,
    groupName: String,
    groupEmoji: String,
    groupBalances: List<MemberBalanceItem> = emptyList(),
    onDismissRequest: () -> Unit,
    onGoToGroup: (() -> Unit)? = null,
    /** Shown only to the expense's author and group owners; null hides the edit button. */
    onEdit: (() -> Unit)? = null,
    /** Deletes the expense and reports the result (see GroupViewModel.deleteExpense); null hides the delete button. */
    onDelete: ((onResult: (Result<Unit>) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notificationRepository = remember { NotificationRepository() }
    var isDeleting by remember(expense.id) { mutableStateOf(false) }
    // The sheet stays open while the expense is being deleted
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !isDeleting }
    )
    val currency = expense.currency ?: "PLN"
    val formattedDate = remember(expense.createdAt, expense.date) {
        formatEventDateAndTime(expense.createdAt, expense.date).takeUnless { it == "Brak daty" }.orEmpty()
    }

    val balancesByUserId = remember(groupBalances) { groupBalances.associateBy { it.id } }
    val remindableBalancesByUserId = remember(groupBalances) {
        groupBalances.filter { it.canRemind }.associateBy { it.id }
    }
    val remindableDebtors = remember(expense.debts, remindableBalancesByUserId) {
        expense.debts.filter { it.isToCurrentUser && it.fromUserId in remindableBalancesByUserId }
    }
    var remindedUserIds by remember(expense.id) { mutableStateOf(emptySet<String>()) }
    var sendingUserIds by remember(expense.id) { mutableStateOf(emptySet<String>()) }
    var showDeleteConfirm by remember(expense.id) { mutableStateOf(false) }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Usunąć wydatek?", color = OnSurface, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "„${expense.title}” (${expense.amount}) zniknie z grupy, a salda wszystkich uczestników zostaną przeliczone. Tej operacji nie można cofnąć.",
                    color = OnSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    isDeleting = true
                    val appContext = context.applicationContext
                    onDelete { result ->
                        result.fold(
                            onSuccess = {
                                Toast.makeText(appContext, "Usunięto wydatek", Toast.LENGTH_SHORT).show()
                                isDeleting = false
                                onDismissRequest()
                            },
                            onFailure = { err ->
                                isDeleting = false
                                Toast.makeText(appContext, err.message ?: "Nie udało się usunąć wydatku", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }) {
                    Text("Usuń", color = ExpenseRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Anuluj", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    val sendSingleReminder: (ExpenseDebtTransfer) -> Unit = { debt ->
        val balanceItem = remindableBalancesByUserId[debt.fromUserId]
        if (groupId.isNotBlank() && balanceItem != null && debt.fromUserId !in sendingUserIds && debt.fromUserId !in remindedUserIds) {
            sendingUserIds = sendingUserIds + debt.fromUserId
            scope.launch {
                try {
                    notificationRepository.sendReminder(
                        recipientId = debt.fromUserId,
                        groupId = groupId,
                        amountText = balanceItem.amountText.removePrefix("+")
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
        val targets = remindableDebtors.filter { it.fromUserId !in remindedUserIds && it.fromUserId !in sendingUserIds }
        if (groupId.isNotBlank() && targets.isNotEmpty()) {
            val targetIds = targets.map { it.fromUserId }.toSet()
            val items = targets.mapNotNull { debt ->
                val balanceItem = remindableBalancesByUserId[debt.fromUserId] ?: return@mapNotNull null
                SendBulkReminderItem(
                    recipientId = debt.fromUserId,
                    groupId = groupId,
                    amountText = balanceItem.amountText.removePrefix("+")
                )
            }
            if (items.isNotEmpty()) {
                sendingUserIds = sendingUserIds + targetIds
                scope.launch {
                    try {
                        notificationRepository.sendBulkReminders(items).fold(
                            onSuccess = { sentRecipientIds ->
                                val uniqueSentIds = sentRecipientIds.distinct()
                                remindedUserIds = remindedUserIds + uniqueSentIds
                                val msg = when (uniqueSentIds.size) {
                                    0 -> "Nie wysłano nowych przypomnień (limit czasu lub brak uprawnień)"
                                    1 -> "Wysłano przypomnienie do 1 osoby"
                                    else -> "Wysłano przypomnienia do ${uniqueSentIds.size} osób"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { err ->
                                Toast.makeText(
                                    context,
                                    err.localizedMessage ?: "Nie udało się wysłać przypomnień",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    } finally {
                        sendingUserIds = sendingUserIds - targetIds
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isDeleting) onDismissRequest() },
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
                            val canRemind = debt.isToCurrentUser &&
                                groupId.isNotBlank() &&
                                debt.fromUserId in remindableBalancesByUserId
                            val isSettledInGroup = when {
                                groupBalances.isEmpty() -> false
                                debt.isToCurrentUser -> debt.fromUserId !in remindableBalancesByUserId
                                debt.isFromCurrentUser -> {
                                    val bal = balancesByUserId[debt.toUserId]
                                    bal == null || bal.isSettled || bal.canRemind
                                }
                                else -> false
                            }
                            DebtTransferRow(
                                debt = debt,
                                currency = currency,
                                isSettledInGroup = isSettledInGroup,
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

            if (remindableDebtors.isNotEmpty() && groupId.isNotBlank()) {
                val remainingCount = remindableDebtors.count { it.fromUserId !in remindedUserIds }
                val isSendingAny = remindableDebtors.any { it.fromUserId in sendingUserIds }
                val allReminded = remainingCount == 0
                val buttonLabel = when {
                    allReminded -> if (remindableDebtors.size == 1) "Przypomnienie wysłane" else "Wysłano przypomnienia wszystkim"
                    remindableDebtors.size == 1 -> "Przypomnij (${remindableDebtors.single().fromName})"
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

            if (onEdit != null || onDelete != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (onEdit != null) {
                        OutlinedButton(
                            onClick = {
                                onDismissRequest()
                                onEdit()
                            },
                            enabled = !isDeleting,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, SurfaceContainerHighest),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, tint = OnSurface, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Edytuj", color = OnSurface, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (onDelete != null) {
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !isDeleting,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            if (isDeleting) {
                                CircularProgressIndicator(color = ExpenseRed, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Usuń", color = ExpenseRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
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
    isSettledInGroup: Boolean = false,
    showRemindButton: Boolean = false,
    isReminded: Boolean = false,
    isSendingReminder: Boolean = false,
    onRemindClick: () -> Unit = {}
) {
    val amountColor = when {
        isSettledInGroup -> OnSurfaceVariant
        debt.isToCurrentUser -> ElectricEmerald
        debt.isFromCurrentUser -> ExpenseRed
        else -> OnSurface
    }
    val avatarBg = when {
        isSettledInGroup -> MemberAvatarNeutral
        debt.isFromCurrentUser -> MemberAvatarNegative
        debt.isToCurrentUser -> MemberAvatarYou
        else -> MemberAvatarNeutral
    }
    val avatarTint = when {
        isSettledInGroup -> OnSurfaceVariant
        debt.isFromCurrentUser -> ExpenseRed
        debt.isToCurrentUser -> ElectricEmerald
        else -> OnSurface
    }
    val statusHint = when {
        isSettledInGroup -> "Uregulowane w bilansie"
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
