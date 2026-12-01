package com.example.settlr.ui.screens

import androidx.compose.foundation.layout.FlowRow
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.BalanceState
import com.example.settlr.data.model.balanceState
import com.example.settlr.data.model.formatAmount
import com.example.settlr.data.model.formatSignedBalance
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.model.canManageExpense
import com.example.settlr.data.model.canAddExpenses
import com.example.settlr.data.model.inviteCode
import com.example.settlr.data.model.isCurrentUserViewer
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.MemberBalanceItem
import com.example.settlr.data.model.SimplifiedTransferItem
import com.example.settlr.data.model.isSimplificationActive
import com.example.settlr.data.model.savedTransfersCount
import com.example.settlr.ui.components.SimplifiedTransferRow
import com.example.settlr.ui.theme.SurfaceBase
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.example.settlr.data.repository.NotificationRepository
import com.example.settlr.ui.components.ExpenseDetailBottomSheet
import com.example.settlr.ui.components.GlowCard
import com.example.settlr.ui.components.NotificationBellButton
import kotlinx.coroutines.launch
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.BadgeRedBg
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.MaxContentWidth
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.adaptiveContentWidth


/** Narrowest a group column may get before the grid falls back to fewer columns. */
private val GroupColumnMinWidth = 360.dp

/** Two group columns side by side; wider than that the cards would stretch without showing more. */
private val MaxGridWidth = 1040.dp

private enum class DashboardSubTab {
    BALANCES,
    EXPENSES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDashboardScreen(
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    groups: List<GroupDashboardState> = defaultGroupsList(),
    isLoading: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    listState: LazyGridState = rememberLazyGridState(),
    expandedGroupIds: List<String>? = null,
    onToggleGroupExpand: ((String) -> Unit)? = null,
    onAddGroupClick: () -> Unit = {},
    onJoinQrClick: () -> Unit = {},
    onAddExpenseClick: (GroupDashboardState) -> Unit = {},
    onSettleUpClick: (GroupDashboardState) -> Unit = {},
    onShareQrClick: (GroupDashboardState) -> Unit = {},
    onInviteFriendsClick: (GroupDashboardState) -> Unit = {},
    onManageGroupClick: (GroupDashboardState) -> Unit = {},
    onEditExpense: (GroupDashboardState, GroupExpenseItem) -> Unit = { _, _ -> },
    onDeleteExpense: (expenseId: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> }
) {
    // By default, the first group is expanded and the subsequent ones are collapsed (if no external state is provided)
    var internalExpandedGroupIds by rememberSaveable {
        mutableStateOf(listOf(groups.firstOrNull()?.id ?: "1"))
    }
    val currentExpandedIds = expandedGroupIds ?: internalExpandedGroupIds

    // One column on phones, two on tablets and in landscape. A regular grid (not staggered)
    // keeps every group in its column, so expanding one never moves the others across.
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceBase)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = GroupColumnMinWidth),
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                // A lone group would sit in the left column of an otherwise empty grid
                .adaptiveContentWidth(if (groups.size > 1) MaxGridWidth else MaxContentWidth),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isLoading && groups.isEmpty()) {
                items(2) {
                    com.example.settlr.ui.components.GroupCardSkeleton()
                }
            } else if (groups.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyGroupsCard(
                        onAddGroupClick = onAddGroupClick,
                        onJoinQrClick = onJoinQrClick
                    )
                }
            } else {
                // 2. Expandable Group Sections (as independent widgets for each group)
                items(groups, key = { it.id }) { group ->
                    val isExpanded = currentExpandedIds.contains(group.id)
                    GroupSectionWidget(
                        state = group,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            if (onToggleGroupExpand != null) {
                                onToggleGroupExpand(group.id)
                            } else {
                                internalExpandedGroupIds = if (isExpanded) {
                                    internalExpandedGroupIds - group.id
                                } else {
                                    internalExpandedGroupIds + group.id
                                }
                            }
                        },
                        onAddExpenseClick = { onAddExpenseClick(group) },
                        onSettleUpClick = { onSettleUpClick(group) },
                        onShareQrClick = { onShareQrClick(group) },
                        onInviteFriendsClick = { onInviteFriendsClick(group) },
                        onManageGroupClick = { onManageGroupClick(group) },
                        onEditExpense = { expense -> onEditExpense(group, expense) },
                        onDeleteExpense = onDeleteExpense
                    )
                }
            }
        }
    }
}

@Composable
fun GroupDashboardScreen(
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    state: GroupDashboardState,
    isLoading: Boolean = false,
    listState: LazyGridState = rememberLazyGridState(),
    onAddGroupClick: () -> Unit = {},
    onAddExpenseClick: () -> Unit = {},
    onSettleUpClick: () -> Unit = {},
    onShareQrClick: () -> Unit = {},
    onInviteFriendsClick: () -> Unit = {},
    onManageGroupClick: (GroupDashboardState) -> Unit = {}
) {
    GroupDashboardScreen(
        modifier = modifier,
        userInitials = userInitials,
        groups = listOf(state),
        isLoading = isLoading,
        listState = listState,
        onAddGroupClick = onAddGroupClick,
        onAddExpenseClick = { onAddExpenseClick() },
        onSettleUpClick = { onSettleUpClick() },
        onShareQrClick = { onShareQrClick() },
        onInviteFriendsClick = { onInviteFriendsClick() },
        onManageGroupClick = onManageGroupClick
    )
}

/**
 * Reusable widget representing a full expandable section for a single group:
 * - Header card with emoji, name, member count, status, and green up/down arrow.
 * - When expanded: balance card, quick actions (+ Expense, Settle up), tab switcher (Balance/Expenses), and items list.
 */
@Composable
fun GroupSectionWidget(
    state: GroupDashboardState,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onAddExpenseClick: () -> Unit = {},
    onSettleUpClick: () -> Unit = {},
    onShareQrClick: () -> Unit = {},
    onInviteFriendsClick: () -> Unit = {},
    onManageGroupClick: () -> Unit = {},
    onEditExpense: (GroupExpenseItem) -> Unit = {},
    onDeleteExpense: (expenseId: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val remindScope = rememberCoroutineScope()
    val notificationRepository = remember { NotificationRepository() }
    var selectedTab by rememberSaveable(state.id) { mutableStateOf(DashboardSubTab.BALANCES) }
    var selectedExpenseId by rememberSaveable(state.id) { mutableStateOf<String?>(null) }
    val selectedExpense = selectedExpenseId?.let { id -> state.expenses.find { it.id == id } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Group header with green arrow
        GroupHeaderBannerCard(
            groupName = state.groupName,
            emoji = state.emoji,
            memberCount = state.memberCount,
            isActive = state.isActive,
            hasInviteCode = state.inviteCode.isNotBlank(),
            isExpanded = isExpanded,
            onToggleExpand = onToggleExpand,
            onShareQrClick = onShareQrClick,
            onInviteClick = onInviteFriendsClick,
            onManageGroupClick = onManageGroupClick
        )

        // Expandable group content
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Group balance card
                MainBalanceCard(
                    userBalance = state.userBalance,
                    groupExpenses = state.totalGroupExpenses,
                    userContributions = state.userContributions,
                    currency = state.currency
                )

                // Quick actions. A viewer can't add expenses, but can still pay debts from before
                // the role change (record_settlement allows it), so "Ureguluj" stays when they owe.
                if (state.canAddExpenses || state.userBalance < 0.0) {
                    QuickActionsBar(
                        onAddExpenseClick = onAddExpenseClick.takeIf { state.canAddExpenses },
                        onSettleUpClick = onSettleUpClick
                    )
                }
                if (state.isCurrentUserViewer) {
                    Text(
                        text = "Tryb obserwatora — możesz przeglądać grupę i spłacać swoje długi",
                        color = OnSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                // Tab switcher: Balance (X) / Expenses
                SegmentedTabsHeader(
                    selectedTab = selectedTab,
                    balanceCount = state.balances.size,
                    onTabSelected = { selectedTab = it }
                )

                // List of member balances or group expenses
                if (selectedTab == DashboardSubTab.BALANCES) {
                    val showSimplifiedCard = state.isSimplificationActive && state.simplifiedTransfers.isNotEmpty()
                    if (showSimplifiedCard) {
                        GroupSimplifiedTransfersCard(
                            transfers = state.simplifiedTransfers,
                            rawTransfersCount = state.rawTransfersCount,
                            savedTransfersCount = state.savedTransfersCount,
                            savedVolumeCents = state.savedVolumeCents,
                            currency = state.currency
                        )
                    } else if (state.simplificationPausedForFormerMembers) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SurfaceContainer)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Upraszczanie długów zostało tymczasowo przełączone na widok par, ponieważ były członek grupy ma nierozliczone saldo.",
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                    if (state.balances.isEmpty() && !showSimplifiedCard) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(SurfaceContainer)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Wszystkie bilanse są uregulowane (brak zaległości)",
                                color = OnSurfaceVariant,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        state.balances.forEach { item ->
                            MemberBalanceCard(
                                item = item,
                                onRemindClick = {
                                    remindScope.launch {
                                        notificationRepository.sendReminder(
                                            recipientId = item.id,
                                            groupId = state.id,
                                            amountText = item.amountText
                                        ).fold(
                                            onSuccess = {
                                                Toast.makeText(context, "Wysłano przypomnienie do ${item.name}", Toast.LENGTH_SHORT).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.localizedMessage ?: "Nie udało się wysłać przypomnienia",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                } else {
                    if (state.expenses.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(SurfaceContainer)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Brak zarejestrowanych wydatków w tej grupie.",
                                color = OnSurfaceVariant,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        state.expenses.forEach { expense ->
                            GroupExpenseCard(
                                expense = expense,
                                share = resolveEventAmountDisplay(expense, state),
                                onClick = { selectedExpenseId = expense.id }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedExpense?.let { expense ->
        val canManage = state.canManageExpense(expense, SessionManager.currentUserId)
        ExpenseDetailBottomSheet(
            expense = expense,
            groupId = state.id,
            groupName = state.groupName,
            groupEmoji = state.emoji,
            groupBalances = state.balances,
            onDismissRequest = { selectedExpenseId = null },
            onEdit = if (canManage) ({ onEditExpense(expense) }) else null,
            onDelete = if (canManage) ({ onResult -> onDeleteExpense(expense.id, onResult) }) else null
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDashboardTopBar(
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    avatarBitmap: ImageBitmap? = null,
    unreadNotificationsCount: Int = 0,
    onAddGroupClick: () -> Unit = {},
    onJoinQrClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {}
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = "Grupy",
                color = OnSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        actions = {
            // Join via QR button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceContainerHighest)
                    .clickable(onClick = onJoinQrClick)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.QrCodeScanner,
                        contentDescription = "Dołącz przez QR",
                        tint = ElectricEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Dołącz",
                        color = OnSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Add new group button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(AccentGreenContainer)
                    .clickable(onClick = onAddGroupClick)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Dodaj grupę",
                        tint = ElectricEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Nowa",
                        color = ElectricEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            NotificationBellButton(
                unreadCount = unreadNotificationsCount,
                onClick = onNotificationsClick
            )

            Spacer(modifier = Modifier.width(8.dp))

            // User avatar / initials badge
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(SurfaceContainerHighest)
                    .clickable(onClick = onProfileClick),
                contentAlignment = Alignment.Center
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap,
                        contentDescription = "Profil użytkownika",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = userInitials,
                        color = ElectricEmerald,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = SurfaceBase
        )
    )
}

@Composable
private fun GroupHeaderBannerCard(
    groupName: String,
    emoji: String = "🏔️",
    memberCount: Int,
    isActive: Boolean,
    hasInviteCode: Boolean = true,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onShareQrClick: () -> Unit,
    onInviteClick: () -> Unit,
    onManageGroupClick: () -> Unit = {}
) {
    Card(
        onClick = onToggleExpand,
        modifier = Modifier.fillMaxWidth(),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(SurfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 22.sp)
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = groupName,
                            color = OnSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleExpand),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isExpanded) "Zwiń grupę" else "Rozwiń grupę",
                                tint = ElectricEmerald,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    // On narrow phones the status moves to its own line instead of cutting the member count
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Group,
                                contentDescription = null,
                                tint = OnSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (memberCount == 1) "1 uczestnik" else "$memberCount uczestników",
                                color = OnSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(ElectricEmerald)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isActive) "Aktywna" else "Zakończona",
                                color = ElectricEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceContainerHighest)
                        .clickable(onClick = onManageGroupClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Zarządzaj grupą",
                        tint = OnSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (hasInviteCode) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceContainerHighest)
                            .clickable(onClick = onShareQrClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode,
                            contentDescription = "Kod QR",
                            tint = OnSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceContainerHighest)
                        .clickable(onClick = onInviteClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonAdd,
                        contentDescription = "Dodaj znajomego",
                        tint = OnSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

// uses centralized formatCurrencySymbol from com.example.settlr.data.model

@Composable
private fun MainBalanceCard(
    userBalance: Double,
    groupExpenses: Double,
    userContributions: Double,
    currency: String = "PLN"
) {
    val currencySymbol = formatCurrencySymbol(currency)
    val state = balanceState(userBalance)
    val isSettled = state == BalanceState.SETTLED
    val isPositive = state == BalanceState.POSITIVE
    val balanceColor = when {
        isSettled -> OnSurface
        isPositive -> ElectricEmerald
        else -> ExpenseRed
    }
    val badgeBg = when {
        isSettled -> SurfaceContainerHighest
        isPositive -> AccentGreenContainer
        else -> BadgeRedBg
    }
    val badgeDot = if (isSettled) OnSurfaceVariant else balanceColor
    val badgeText = when {
        isSettled -> "Rozliczone"
        isPositive -> "Jesteś na plusie"
        else -> "Do oddania"
    }
    val statusText = when {
        isSettled -> "Nikt nikomu nic nie jest winien"
        isPositive -> "Inni są Ci winni pieniądze"
        else -> "Masz zaległości do spłaty"
    }
    val formattedBalance = formatSignedBalance(userBalance)

    GlowCard(contentPadding = PaddingValues(18.dp)) {
        // Header Row: YOUR TOTAL BALANCE + Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TWÓJ OGÓLNY BILANS",
                color = OnSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(badgeDot)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = badgeText,
                        color = balanceColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Large Amount: +340.50 PLN or -85.00 PLN
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = formattedBalance,
                color = balanceColor,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = " $currencySymbol",
                color = balanceColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = balanceColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = statusText,
                color = OnSurfaceVariant,
                fontSize = 13.sp
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Sub Stats Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceContainerHigh)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Wydatki grupy",
                    color = OnSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${formatAmount(groupExpenses)} $currencySymbol",
                    color = OnSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Twoje wpłaty",
                    color = OnSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${formatAmount(userContributions)} $currencySymbol",
                    color = ElectricEmerald,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun QuickActionsBar(
    onAddExpenseClick: (() -> Unit)?,
    onSettleUpClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // + Expense (Primary Button Full Pill), absent for viewers
        if (onAddExpenseClick != null) Button(
            onClick = onAddExpenseClick,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricEmerald),
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = DarkButtonText,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Wydatek",
                color = DarkButtonText,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        // Settle up (Secondary Button Full Pill)
        Button(
            onClick = onSettleUpClick,
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceContainerHighest),
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CreditCard,
                contentDescription = null,
                tint = ElectricEmerald,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Ureguluj",
                color = OnSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SegmentedTabsHeader(
    selectedTab: DashboardSubTab,
    balanceCount: Int,
    onTabSelected: (DashboardSubTab) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(SurfaceContainer)
            .padding(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Tab 1: Balance
            val isBalanceSelected = selectedTab == DashboardSubTab.BALANCES
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isBalanceSelected) SurfaceContainerHighest else Color.Transparent)
                    .clickable { onTabSelected(DashboardSubTab.BALANCES) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        tint = if (isBalanceSelected) ElectricEmerald else OnSurfaceMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Bilans ($balanceCount)",
                        color = if (isBalanceSelected) OnSurface else OnSurfaceMuted,
                        fontSize = 13.sp,
                        fontWeight = if (isBalanceSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }

            // Tab 2: Expenses
            val isExpensesSelected = selectedTab == DashboardSubTab.EXPENSES
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isExpensesSelected) SurfaceContainerHighest else Color.Transparent)
                    .clickable { onTabSelected(DashboardSubTab.EXPENSES) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = if (isExpensesSelected) ElectricEmerald else OnSurfaceMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wydatki",
                        color = if (isExpensesSelected) OnSurface else OnSurfaceMuted,
                        fontSize = 13.sp,
                        fontWeight = if (isExpensesSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun MemberBalanceCard(
    item: MemberBalanceItem,
    onRemindClick: () -> Unit
) {
    val isOwedByMe = item.amountText.startsWith("-") || item.statusText.contains("wisisz", ignoreCase = true)
    val statusColor = when {
        item.isSettled -> OnSurfaceMuted
        isOwedByMe -> ExpenseRed
        else -> ElectricEmerald
    }
    val amountColor = if (isOwedByMe) ExpenseRed else ElectricEmerald

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Avatar with initials
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(SurfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.initial,
                        color = OnSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = item.name,
                        color = OnSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.statusText,
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = if (isOwedByMe) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (item.isSettled) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(SurfaceContainerHighest)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = ElectricEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Rozliczone",
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            text = item.amountText,
                            color = amountColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = item.description,
                            color = OnSurfaceMuted,
                            fontSize = 11.sp
                        )
                    }

                    if (item.canRemind) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AccentGreenContainer)
                                .clickable(onClick = onRemindClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Przypomnij",
                                tint = ElectricEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSimplifiedTransfersCard(
    transfers: List<SimplifiedTransferItem>,
    rawTransfersCount: Int,
    savedTransfersCount: Int,
    savedVolumeCents: Long,
    currency: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.AltRoute,
                        contentDescription = null,
                        tint = ElectricEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Uproszczony plan spłat",
                        color = OnSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(AccentGreenContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (savedTransfersCount > 0) {
                            "z $rawTransfersCount → ${transfers.size}"
                        } else {
                            "Optymalny"
                        },
                        color = ElectricEmerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        softWrap = false
                    )
                }
            }

            if (savedVolumeCents > 0L) {
                Text(
                    text = "Mniej zbędnych przepływów o ${formatMoney(savedVolumeCents, currency)}",
                    color = OnSurfaceVariant,
                    fontSize = 11.sp
                )
            }

            transfers.forEach { transfer ->
                SimplifiedTransferRow(transfer = transfer)
            }
        }
    }
}

@Composable
private fun GroupExpenseCard(
    expense: GroupExpenseItem,
    share: EventAmountDisplay,
    onClick: () -> Unit = {}
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = categoryEmoji(expense.category), fontSize = 20.sp)
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = expense.title,
                        color = OnSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Opłacił: ${expense.paidBy} • ${expense.date}",
                        color = OnSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (expense.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = expense.description,
                            color = OnSurfaceMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = expense.amount,
                    color = OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                val shareText = when {
                    share.isPositive || share.isNegative -> "${share.amountText} ${share.amountSubtext}"
                    else -> share.amountSubtext
                }
                if (shareText != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = shareText,
                        color = when {
                            share.isPositive -> ElectricEmerald
                            share.isNegative -> ExpenseRed
                            else -> OnSurfaceMuted
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyGroupsCard(
    onAddGroupClick: () -> Unit,
    onJoinQrClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(SurfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "👥", fontSize = 32.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Brak grup rozliczeniowych",
                color = OnSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Nie należysz jeszcze do żadnej grupy.\nUtwórz swoją pierwszą grupę, aby dzielić wydatki ze znajomymi!",
                color = OnSurfaceVariant,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onAddGroupClick,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricEmerald),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.height(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = DarkButtonText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Utwórz pierwszą grupę",
                    color = DarkButtonText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onJoinQrClick,
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceContainerHighest),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.QrCodeScanner,
                    contentDescription = null,
                    tint = ElectricEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Dołącz kodem lub QR",
                    color = OnSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

fun defaultGroupDashboardState() = GroupDashboardState(
    id = "1",
    groupName = "Wyjazd w Tatry",
    emoji = "🏔️",
    memberCount = 4,
    isActive = true,
    userBalance = 340.50,
    totalGroupExpenses = 2480.00,
    userContributions = 960.00,
    balances = listOf(
        MemberBalanceItem(
            id = "1",
            name = "Kasia M.",
            initial = "KM",
            badgeLetter = "K",
            statusText = "wisi Ci pieniądze",
            amountText = "+185,50 zł",
            description = "za paliwo, domek",
            isSettled = false,
            canRemind = true
        ),
        MemberBalanceItem(
            id = "2",
            name = "Tomek K.",
            initial = "TK",
            badgeLetter = "T",
            statusText = "wisi Ci pieniądze",
            amountText = "+155,00 zł",
            description = "za karnety",
            isSettled = false,
            canRemind = true
        ),
        MemberBalanceItem(
            id = "3",
            name = "Piotr W.",
            initial = "PW",
            badgeLetter = "P",
            statusText = "Brak zaległości",
            amountText = "0,00 zł",
            description = "Wszystko uregulowane",
            isSettled = true,
            canRemind = false
        )
    ),
    expenses = listOf(
        GroupExpenseItem("1", "Domek w Zakopanem", "Ty", "1 200,00 zł", "Wczoraj", "Nocleg"),
        GroupExpenseItem("2", "Karnety narciarskie", "Ty", "620,00 zł", "Wczoraj", "Rozrywka"),
        GroupExpenseItem("3", "Zakupy w Biedronce", "Kasia M.", "360,00 zł", "2 dni temu", "Jedzenie"),
        GroupExpenseItem("4", "Paliwo", "Tomek K.", "300,00 zł", "3 dni temu", "Paliwo")
    )
)

fun defaultSecondGroupState() = GroupDashboardState(
    id = "2",
    groupName = "Wynajem mieszkania",
    emoji = "🏠",
    memberCount = 3,
    isActive = true,
    userBalance = -85.00,
    totalGroupExpenses = 1420.00,
    userContributions = 390.00,
    balances = listOf(
        MemberBalanceItem(
            id = "4",
            name = "Ania Z.",
            initial = "AZ",
            badgeLetter = "A",
            statusText = "wisisz jej pieniądze",
            amountText = "-85,00 zł",
            description = "za internet i prąd",
            isSettled = false,
            canRemind = false
        ),
        MemberBalanceItem(
            id = "5",
            name = "Michał B.",
            initial = "MB",
            badgeLetter = "M",
            statusText = "Brak zaległości",
            amountText = "0,00 zł",
            description = "Czynsz uregulowany",
            isSettled = true,
            canRemind = false
        )
    ),
    expenses = listOf(
        GroupExpenseItem("5", "Czynsz za mieszkanie", "Ania Z.", "950,00 zł", "3 dni temu", "Czynsz"),
        GroupExpenseItem("6", "Światłowód i prąd", "Ania Z.", "290,00 zł", "5 dni temu", "Rachunki"),
        GroupExpenseItem("7", "Chemia do domu", "Ty", "180,00 zł", "W zeszłym tyg.", "Zakupy")
    )
)

fun defaultGroupsList() = listOf(
    defaultGroupDashboardState(),
    defaultSecondGroupState(),
    GroupDashboardState(
        id = "3",
        groupName = "Alpy 2025",
        emoji = "⛷️",
        memberCount = 5,
        isActive = true,
        userBalance = 230.00,
        totalGroupExpenses = 3200.00,
        userContributions = 870.00
    ),
    GroupDashboardState(
        id = "4",
        groupName = "Piątkowe Kolacje",
        emoji = "🍕",
        memberCount = 4,
        isActive = true,
        userBalance = 0.00,
        totalGroupExpenses = 480.00,
        userContributions = 120.00
    )
)

@Preview
@Composable
fun GroupDashboardScreenPreview() {
    Scaffold(
        containerColor = SurfaceBase,
        topBar = { GroupDashboardTopBar() }
    ) { padding ->
        GroupDashboardScreen(modifier = Modifier.padding(padding))
    }
}
