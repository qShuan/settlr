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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.settlr.data.local.GroupMemberPreferences
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.ParticipantGroupStats
import com.example.settlr.data.model.formatMemberJoinedDate
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.calculateParticipantGroupStats
import com.example.settlr.ui.theme.SurfaceBase
import kotlin.math.abs
import kotlinx.coroutines.launch
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.MaxFormWidth
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.adaptiveContentWidth

private val EditParticipantCardBg = SurfaceContainer
private val EditParticipantCardInner = SurfaceContainerHigh
private val EditParticipantAccent = ElectricEmerald
private val EditParticipantAccentContainer = AccentGreenContainer
private val EditParticipantRed = ExpenseRed
private val EditParticipantTextWhite = Color(0xFFFFFFFF)
private val EditParticipantTextSecondary = OnSurfaceVariant
private val EditParticipantTextMuted = OnSurfaceMuted
private val EditParticipantSelectedBg = SurfaceContainerHigh

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditParticipantScreen(
    group: GroupDashboardState,
    member: GroupMemberItem,
    onBackClick: () -> Unit,
    onMemberUpdated: () -> Unit = {},
    onMemberRemoved: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val groupRepository = remember { GroupRepository() }
    val expenseRepository = remember { ExpenseRepository() }

    var currentRole by remember(member.userId, member.role) { mutableStateOf(member.role) }
    var isSavingRole by remember { mutableStateOf(false) }

    var isExcludedFromNewExpenses by remember(group.id, member.userId) {
        mutableStateOf(GroupMemberPreferences.isMemberExcluded(context, group.id, member.userId))
    }

    var stats by remember(group.id, member.userId) { mutableStateOf(ParticipantGroupStats()) }
    var isLoadingStats by remember(group.id, member.userId) { mutableStateOf(true) }

    var showRemoveConfirmDialog by remember { mutableStateOf(false) }
    var isRemovingMember by remember { mutableStateOf(false) }

    LaunchedEffect(group.id, member.userId) {
        isLoadingStats = true
        val expenses = expenseRepository.getExpenses(listOf(group.id)).getOrDefault(emptyList())
        val settlements = expenseRepository.getSettlements(listOf(group.id)).getOrDefault(emptyList())
        stats = calculateParticipantGroupStats(
            userId = member.userId,
            expenses = expenses,
            settlements = settlements
        )
        isLoadingStats = false
    }

    fun updateRole(newRole: String) {
        if (!member.canEditRole || isSavingRole || currentRole == newRole) return
        val previousRole = currentRole
        currentRole = newRole
        isSavingRole = true
        coroutineScope.launch {
            val res = groupRepository.updateMemberRole(group.id, member.userId, newRole)
            isSavingRole = false
            res.fold(
                onSuccess = {
                    val label = when (newRole) {
                        "owner" -> "Administrator"
                        "viewer" -> "Obserwator"
                        else -> "Pełny uczestnik"
                    }
                    Toast.makeText(context, "Zmieniono rolę na: $label", Toast.LENGTH_SHORT).show()
                    onMemberUpdated()
                },
                onFailure = { err ->
                    currentRole = previousRole
                    Toast.makeText(context, err.localizedMessage ?: "Nie udało się zmienić roli", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SurfaceBase,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Edytuj uczestnika",
                        color = EditParticipantTextWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Wróć",
                            tint = EditParticipantTextWhite
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceBase,
                    titleContentColor = EditParticipantTextWhite
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .adaptiveContentWidth(MaxFormWidth)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Participant identity & join date card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(EditParticipantCardBg)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (member.isCurrentUser) EditParticipantAccentContainer else Color(0xFF282C36)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = member.initials,
                                    color = if (member.isCurrentUser) EditParticipantAccent else EditParticipantTextWhite,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = member.name,
                                        color = EditParticipantTextWhite,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val (roleBadgeText, roleBadgeBg, roleBadgeFg) = when (currentRole) {
                                        "owner" -> Triple("Administrator", EditParticipantAccentContainer, EditParticipantAccent)
                                        "viewer" -> Triple("Obserwator", SurfaceContainerHighest, EditParticipantTextSecondary)
                                        else -> Triple("Uczestnik", Color(0xFF202632), Color(0xFF7DD3FC))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(roleBadgeBg)
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = roleBadgeText,
                                            color = roleBadgeFg,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(3.dp))

                                Text(
                                    text = member.detail,
                                    color = EditParticipantTextSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(EditParticipantCardInner)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = EditParticipantAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Data dołączenia do grupy:",
                                color = EditParticipantTextSecondary,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = formatMemberJoinedDate(member.joinedAt),
                                color = EditParticipantTextWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // 2. Current balance in group & activity statistics
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(EditParticipantCardBg)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = EditParticipantAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Saldo i aktywność w grupie",
                                color = EditParticipantTextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isLoadingStats) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = EditParticipantAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Obliczanie salda i statystyk...",
                                    color = EditParticipantTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            val balanceColor = when {
                                stats.balanceCents > 0L -> EditParticipantAccent
                                stats.balanceCents < 0L -> EditParticipantRed
                                else -> EditParticipantTextSecondary
                            }
                            val balancePrefix = when {
                                stats.balanceCents > 0L -> "+"
                                stats.balanceCents < 0L -> "-"
                                else -> ""
                            }
                            val balanceStatus = when {
                                stats.balanceCents > 0L -> "odzyskuje w grupie"
                                stats.balanceCents < 0L -> "do spłaty w grupie"
                                else -> "wszystko rozliczone"
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(EditParticipantCardInner)
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Aktualne saldo w grupie",
                                        color = EditParticipantTextSecondary,
                                        fontSize = 12.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = balanceStatus,
                                        color = balanceColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = "$balancePrefix${formatMoney(abs(stats.balanceCents), group.currency)}",
                                    color = balanceColor,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatTile(
                                    modifier = Modifier.weight(1f),
                                    title = "Opłacone wydatki",
                                    countText = "${stats.expensesPaidCount}",
                                    amountText = formatMoney(stats.totalPaidCents, group.currency)
                                )
                                StatTile(
                                    modifier = Modifier.weight(1f),
                                    title = "Udział w kosztach",
                                    countText = "${stats.expensesParticipatedCount}",
                                    amountText = formatMoney(stats.totalShareCents, group.currency)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Role management (moved from AddParticipantScreen)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(EditParticipantCardBg)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                tint = EditParticipantAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Rola w grupie ${group.groupName}",
                                color = EditParticipantTextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (currentRole == "owner" && !member.canEditRole) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EditParticipantCardInner)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "Administrator grupy posiada pełne uprawnienia zarządzania grupą i jej uczestnikami.",
                                    color = EditParticipantTextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        } else {
                            val isOwnerSelected = currentRole == "owner"
                            RoleOptionRow(
                                title = "Administrator",
                                badge = "Pełna kontrola",
                                description = "Może zarządzać grupą, kodem zaproszenia, uczestnikami oraz nadawać role.",
                                selected = isOwnerSelected,
                                enabled = member.canEditRole && !isSavingRole,
                                onClick = { updateRole("owner") }
                            )

                            val isFullSelected = currentRole == "member" || (currentRole != "owner" && currentRole != "viewer")
                            RoleOptionRow(
                                title = "Pełny uczestnik",
                                badge = "Domyślna",
                                description = "Może dodawać rachunki, zapraszać znajomych i zatwierdzać zwroty gotówki.",
                                selected = isFullSelected,
                                enabled = member.canEditRole && !isSavingRole,
                                onClick = { updateRole("member") }
                            )

                            val isViewSelected = currentRole == "viewer"
                            RoleOptionRow(
                                title = "Obserwator",
                                badge = null,
                                description = "Widzi aktualne saldo i podsumowanie kosztów wyprawy, bez możliwości dodawania transakcji.",
                                selected = isViewSelected,
                                enabled = member.canEditRole && !isSavingRole,
                                onClick = { updateRole("viewer") }
                            )

                            if (!member.canEditRole) {
                                Text(
                                    text = "Tylko administrator grupy może zmieniać role uczestników.",
                                    color = EditParticipantTextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            // 4. Exclude from new expenses toggle
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(EditParticipantCardBg)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Block,
                                contentDescription = null,
                                tint = EditParticipantAccent,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Wyklucz z nowych wydatków",
                                    color = EditParticipantTextWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Uczestnik nie będzie domyślnie zaznaczany przy dodawaniu kolejnych rachunków w tej grupie.",
                                    color = EditParticipantTextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Switch(
                            checked = isExcludedFromNewExpenses,
                            onCheckedChange = { checked ->
                                isExcludedFromNewExpenses = checked
                                GroupMemberPreferences.setMemberExcluded(
                                    context = context,
                                    groupId = group.id,
                                    userId = member.userId,
                                    excluded = checked
                                )
                                val msg = if (checked) {
                                    "Wykluczono z nowych wydatków"
                                } else {
                                    "Przywrócono do nowych wydatków"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = DarkButtonText,
                                checkedTrackColor = EditParticipantAccent,
                                uncheckedThumbColor = EditParticipantTextSecondary,
                                uncheckedTrackColor = SurfaceContainerHighest
                            )
                        )
                    }
                }
            }

            // 5. Remove participant from group (only when current user has owner/admin permission)
            if (member.canRemove) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(EditParticipantRed.copy(alpha = 0.14f))
                            .clickable(enabled = !isRemovingMember) {
                                showRemoveConfirmDialog = true
                            }
                            .padding(vertical = 15.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = null,
                                tint = EditParticipantRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Usuń uczestnika z grupy",
                                color = EditParticipantRed,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRemoveConfirmDialog) {
        val balanceWarning = if (stats.balanceCents != 0L) {
            "\n\nUwaga: ten uczestnik ma jeszcze nierozliczone saldo w tej grupie (${formatMoney(abs(stats.balanceCents), group.currency)})."
        } else {
            ""
        }
        AlertDialog(
            onDismissRequest = { if (!isRemovingMember) showRemoveConfirmDialog = false },
            containerColor = EditParticipantCardBg,
            title = {
                Text(
                    text = "Usunąć uczestnika?",
                    color = EditParticipantTextWhite,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Czy na pewno chcesz usunąć ${member.name} z grupy ${group.groupName}? Straci dostęp do nowych rozliczeń.$balanceWarning",
                    color = EditParticipantTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isRemovingMember = true
                        coroutineScope.launch {
                            val res = groupRepository.removeMemberFromGroup(group.id, member.userId)
                            isRemovingMember = false
                            res.fold(
                                onSuccess = {
                                    showRemoveConfirmDialog = false
                                    Toast.makeText(context, "Usunięto ${member.name} z grupy", Toast.LENGTH_SHORT).show()
                                    onMemberRemoved()
                                },
                                onFailure = { err ->
                                    Toast.makeText(
                                        context,
                                        err.localizedMessage ?: "Błąd usuwania uczestnika",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    },
                    enabled = !isRemovingMember,
                    colors = ButtonDefaults.buttonColors(containerColor = EditParticipantRed)
                ) {
                    if (isRemovingMember) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(text = "Usuń z grupy", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRemoveConfirmDialog = false },
                    enabled = !isRemovingMember
                ) {
                    Text(text = "Anuluj", color = EditParticipantTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StatTile(
    title: String,
    countText: String,
    amountText: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(EditParticipantCardInner)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.ReceiptLong,
                contentDescription = null,
                tint = EditParticipantTextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                color = EditParticipantTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "$countText wyd.",
            color = EditParticipantTextWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = amountText,
            color = EditParticipantAccent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun RoleOptionRow(
    title: String,
    badge: String?,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) EditParticipantSelectedBg else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(
            selected = selected,
            onClick = if (enabled) onClick else null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(
                selectedColor = EditParticipantAccent,
                unselectedColor = EditParticipantTextMuted
            )
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = EditParticipantTextWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (badge != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(EditParticipantAccentContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badge,
                            color = EditParticipantAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                color = EditParticipantTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

