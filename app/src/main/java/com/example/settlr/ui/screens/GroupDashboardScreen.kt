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
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.MemberBalanceItem
import com.example.settlr.ui.components.LogoBadge

// Figma Exact Design Tokens
private val FigmaBackground = Color(0xFF0B0C0E)
private val FigmaCardBg = Color(0xFF1B1D22)
private val FigmaCardInnerBg = Color(0xFF131418)
private val FigmaAccentGreen = Color(0xFF00E599)
private val FigmaDarkBtnText = Color(0xFF003822)
private val FigmaTextWhite = Color(0xFFFFFFFF)
private val FigmaTextSecondary = Color(0xFF8F9CAE)
private val FigmaTextMuted = Color(0xFF5D6978)
private val FigmaBtnDark = Color(0xFF262930)
private val FigmaExpenseRed = Color(0xFFFF5252)

private enum class DashboardSubTab {
    BALANCES,
    EXPENSES
}

@Composable
fun GroupDashboardScreen(
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    groups: List<GroupDashboardState> = defaultGroupsList(),
    listState: LazyListState = rememberLazyListState(),
    expandedGroupIds: List<String>? = null,
    onToggleGroupExpand: ((String) -> Unit)? = null,
    onAddGroupClick: () -> Unit = {},
    onAddExpenseClick: (GroupDashboardState) -> Unit = {},
    onSettleUpClick: (GroupDashboardState) -> Unit = {},
    onScanOcrClick: (GroupDashboardState) -> Unit = {},
    onShareQrClick: (GroupDashboardState) -> Unit = {},
    onInviteFriendsClick: (GroupDashboardState) -> Unit = {}
) {
    // By default, the first group is expanded and the subsequent ones are collapsed (if no external state is provided)
    var internalExpandedGroupIds by rememberSaveable {
        mutableStateOf(listOf(groups.firstOrNull()?.id ?: "1"))
    }
    val currentExpandedIds = expandedGroupIds ?: internalExpandedGroupIds

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(FigmaBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top Header with Settlr branding, Notifications and User Profile
        item {
            GroupDashboardTopBar(
                userInitials = userInitials,
                onAddGroupClick = onAddGroupClick
            )
        }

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
                onScanOcrClick = { onScanOcrClick(group) },
                onShareQrClick = { onShareQrClick(group) },
                onInviteFriendsClick = { onInviteFriendsClick(group) }
            )
        }
    }
}

@Composable
fun GroupDashboardScreen(
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    state: GroupDashboardState,
    listState: LazyListState = rememberLazyListState(),
    onAddGroupClick: () -> Unit = {},
    onAddExpenseClick: () -> Unit = {},
    onSettleUpClick: () -> Unit = {},
    onScanOcrClick: () -> Unit = {},
    onShareQrClick: () -> Unit = {},
    onInviteFriendsClick: () -> Unit = {}
) {
    GroupDashboardScreen(
        modifier = modifier,
        userInitials = userInitials,
        groups = listOf(state),
        listState = listState,
        onAddGroupClick = onAddGroupClick,
        onAddExpenseClick = { onAddExpenseClick() },
        onSettleUpClick = { onSettleUpClick() },
        onScanOcrClick = { onScanOcrClick() },
        onShareQrClick = { onShareQrClick() },
        onInviteFriendsClick = { onInviteFriendsClick() }
    )
}

/**
 * Reusable widget representing a full expandable section for a single group:
 * - Header card with emoji, name, member count, status, and green up/down arrow.
 * - When expanded: balance card, quick actions (+ Expense, Settle up, Scan), tab switcher (Balance/Expenses), and items list.
 */
@Composable
fun GroupSectionWidget(
    state: GroupDashboardState,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onAddExpenseClick: () -> Unit = {},
    onSettleUpClick: () -> Unit = {},
    onScanOcrClick: () -> Unit = {},
    onShareQrClick: () -> Unit = {},
    onInviteFriendsClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable(state.id) { mutableStateOf(DashboardSubTab.BALANCES) }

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
            isExpanded = isExpanded,
            onToggleExpand = onToggleExpand,
            onShareQrClick = onShareQrClick,
            onInviteClick = onInviteFriendsClick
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
                    userContributions = state.userContributions
                )

                // Quick action buttons
                QuickActionsBar(
                    onAddExpenseClick = onAddExpenseClick,
                    onSettleUpClick = onSettleUpClick,
                    onScanOcrClick = onScanOcrClick
                )

                // Tab switcher: Balance (X) / Expenses
                SegmentedTabsHeader(
                    selectedTab = selectedTab,
                    balanceCount = state.balances.size,
                    onTabSelected = { selectedTab = it }
                )

                // List of member balances or group expenses
                if (selectedTab == DashboardSubTab.BALANCES) {
                    state.balances.forEach { item ->
                        MemberBalanceCard(
                            item = item,
                            onRemindClick = {
                                Toast.makeText(context, "Wysłano przypomnienie do ${item.name}", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                } else {
                    state.expenses.forEach { expense ->
                        GroupExpenseCard(expense = expense)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupDashboardTopBar(
    userInitials: String = "WZ",
    onAddGroupClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Grupy",
            color = FigmaTextWhite,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            // Add new group button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF0F261E))
                    .clickable(onClick = onAddGroupClick)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Dodaj grupę",
                        tint = FigmaAccentGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Nowa",
                        color = FigmaAccentGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(FigmaCardBg)
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = "Powiadomienia",
                    tint = FigmaTextWhite,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2C323B)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = userInitials,
                    color = FigmaAccentGreen,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun GroupHeaderBannerCard(
    groupName: String,
    emoji: String = "🏔️",
    memberCount: Int,
    isActive: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onShareQrClick: () -> Unit,
    onInviteClick: () -> Unit
) {
    Card(
        onClick = onToggleExpand,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = FigmaCardBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FigmaCardInnerBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 24.sp)
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = groupName,
                            color = FigmaTextWhite,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleExpand),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isExpanded) "Zwiń grupę" else "Rozwiń grupę",
                                tint = FigmaAccentGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = null,
                            tint = FigmaTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "$memberCount uczestników",
                            color = FigmaTextSecondary,
                            fontSize = 12.sp
                        )
                        Text(text = " • ", color = FigmaTextMuted, fontSize = 12.sp)
                        Text(
                            text = if (isActive) "Aktywna" else "Zakończona",
                            color = FigmaAccentGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(FigmaBtnDark)
                        .clickable(onClick = onShareQrClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode,
                        contentDescription = "Kod QR",
                        tint = FigmaTextWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(FigmaBtnDark)
                        .clickable(onClick = onInviteClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonAdd,
                        contentDescription = "Dodaj znajomego",
                        tint = FigmaTextWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MainBalanceCard(
    userBalance: Double,
    groupExpenses: Double,
    userContributions: Double
) {
    val isPositive = userBalance >= 0
    val balanceColor = if (isPositive) FigmaAccentGreen else Color(0xFFFF5252)
    val badgeBg = if (isPositive) Color(0xFF0F261E) else Color(0xFF2D1619)
    val badgeDot = if (isPositive) FigmaAccentGreen else Color(0xFFFF5252)
    val badgeText = if (isPositive) "Jesteś na plusie" else "Do oddania"
    val statusText = if (isPositive) "Inni są Ci winni pieniądze" else "Masz zaległości do spłaty"
    val formattedBalance = if (isPositive) {
        "+${String.format(java.util.Locale.GERMANY, "%.2f", userBalance)}"
    } else {
        String.format(java.util.Locale.GERMANY, "%.2f", userBalance)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = FigmaCardBg)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header Row: YOUR TOTAL BALANCE + Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TWÓJ OGÓLNY BILANS",
                    color = FigmaTextSecondary,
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
                    text = " zł",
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
                    color = FigmaTextSecondary,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Sub Stats Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FigmaCardInnerBg)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Wydatki grupy",
                        color = FigmaTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${String.format("%,.2f", groupExpenses).replace(',', ' ').replace('.', ',')} zł",
                        color = FigmaTextWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Twoje wpłaty",
                        color = FigmaTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${String.format("%,.2f", userContributions).replace(',', ' ').replace('.', ',')} zł",
                        color = FigmaAccentGreen,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionsBar(
    onAddExpenseClick: () -> Unit,
    onSettleUpClick: () -> Unit,
    onScanOcrClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // + Expense (Primary Button Full Pill)
        Button(
            onClick = onAddExpenseClick,
            colors = ButtonDefaults.buttonColors(containerColor = FigmaAccentGreen),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .weight(1.3f)
                .height(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = FigmaDarkBtnText,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Wydatek",
                color = FigmaDarkBtnText,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        // Settle up (Secondary Button Full Pill)
        Button(
            onClick = onSettleUpClick,
            colors = ButtonDefaults.buttonColors(containerColor = FigmaBtnDark),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .weight(1.1f)
                .height(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CreditCard,
                contentDescription = null,
                tint = FigmaAccentGreen,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Ureguluj",
                color = FigmaTextWhite,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }

        // Scan receipt OCR (Icon Button Circle/Pill)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(FigmaBtnDark)
                .clickable(onClick = onScanOcrClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.QrCodeScanner,
                contentDescription = "Skanuj paragon",
                tint = FigmaTextWhite,
                modifier = Modifier.size(20.dp)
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
            .background(FigmaCardBg)
            .padding(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Tab 1: Balance
            val isBalanceSelected = selectedTab == DashboardSubTab.BALANCES
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isBalanceSelected) FigmaBtnDark else Color.Transparent)
                    .clickable { onTabSelected(DashboardSubTab.BALANCES) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        tint = if (isBalanceSelected) FigmaAccentGreen else FigmaTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Bilans ($balanceCount)",
                        color = if (isBalanceSelected) FigmaTextWhite else FigmaTextMuted,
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
                    .background(if (isExpensesSelected) FigmaBtnDark else Color.Transparent)
                    .clickable { onTabSelected(DashboardSubTab.EXPENSES) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = if (isExpensesSelected) FigmaAccentGreen else FigmaTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wydatki",
                        color = if (isExpensesSelected) FigmaTextWhite else FigmaTextMuted,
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
        item.isSettled -> FigmaTextMuted
        isOwedByMe -> FigmaExpenseRed
        else -> FigmaAccentGreen
    }
    val amountColor = if (isOwedByMe) FigmaExpenseRed else FigmaAccentGreen

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = FigmaCardBg)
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
                        .background(Color(0xFF2C323B)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.initial,
                        color = FigmaTextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = item.name,
                        color = FigmaTextWhite,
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
                            .background(FigmaBtnDark)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = FigmaAccentGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Rozliczone",
                                color = FigmaTextSecondary,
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
                            color = FigmaTextMuted,
                            fontSize = 11.sp
                        )
                    }

                    if (item.canRemind) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0F261E))
                                .clickable(onClick = onRemindClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Przypomnij",
                                tint = FigmaAccentGreen,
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
private fun GroupExpenseCard(expense: GroupExpenseItem) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = FigmaCardBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(FigmaCardInnerBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = FigmaAccentGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = expense.title,
                        color = FigmaTextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Opłacił: ${expense.paidBy} • ${expense.date}",
                        color = FigmaTextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = expense.amount,
                color = FigmaTextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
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
    GroupDashboardScreen()
}
