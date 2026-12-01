package com.example.settlr.ui.screens

import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.model.canManageExpense
import java.util.Calendar
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.data.model.DEFAULT_EXPENSE_CATEGORY
import com.example.settlr.data.model.EXPENSE_CATEGORIES
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.GroupSettlementItem
import com.example.settlr.data.model.MemberBalanceItem
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.currentEpochDay
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.model.formatAmount
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.parseSignedAmountToCents
import com.example.settlr.ui.components.ActivityDateRangePickerDialog
import com.example.settlr.ui.components.ActivityFiltersBottomSheet
import com.example.settlr.ui.components.ExpenseDetailBottomSheet
import com.example.settlr.ui.components.MemberJoinedDetailBottomSheet
import com.example.settlr.ui.components.NotificationBellButton
import com.example.settlr.ui.components.SearchInputField
import com.example.settlr.ui.components.SettlementDetailBottomSheet
import com.example.settlr.ui.components.SkeletonBox
import com.example.settlr.ui.components.rememberShimmerBrush
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.ChipBorder
import com.example.settlr.ui.theme.CoralRose
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.SkyAccent
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import java.util.Locale
import com.example.settlr.ui.components.GlowCard
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.adaptiveContentWidth

/**
 * Filter options by event type for the activity timeline.
 */
internal enum class ActivityFilter(val label: String) {
    ALL("Wszystkie"),
    EXPENSES("Wydatki"),
    SETTLEMENTS("Rozliczenia"),
    MEMBERS("Członkowie")
}

/**
 * Filter options by balance impact direction.
 */
internal enum class ActivityDirectionFilter(val label: String) {
    ALL("Wszystkie"),
    POSITIVE("Na plus (+)"),
    NEGATIVE("Na minus (-)"),
    NEUTRAL("Neutralne")
}

/**
 * Aggregated filter state for the Activity timeline.
 */
internal data class ActivityFilterCriteria(
    val query: String = "",
    val typeFilter: ActivityFilter = ActivityFilter.ALL,
    val directionFilter: ActivityDirectionFilter = ActivityDirectionFilter.ALL,
    val groupId: String? = null,
    val category: String? = null,
    val currency: String? = null,
    val startEpochDay: Long? = null,
    val endEpochDay: Long? = null
) {
    val hasDateRange: Boolean
        get() = startEpochDay != null || endEpochDay != null

    val activeExtraFilterCount: Int
        get() = listOf(
            directionFilter != ActivityDirectionFilter.ALL,
            groupId != null,
            category != null,
            currency != null,
            hasDateRange
        ).count { it }

    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || typeFilter != ActivityFilter.ALL || activeExtraFilterCount > 0
}

/**
 * Types of activities and events displayed in the timeline feed.
 */
enum class ActivityEventType {
    EXPENSE_ADDED,
    SETTLEMENT_RECEIVED,
    SETTLEMENT_PAID,
    SETTLEMENT_OBSERVED,
    MEMBER_JOINED
}

/**
 * Represents a single activity or transaction item in the feed.
 */
data class ActivityEvent(
    val id: String,
    val type: ActivityEventType,
    val title: String,
    val subtitle: String,
    val amountText: String? = null,
    val amountSubtext: String? = null,
    val isPositive: Boolean = false,
    val isNegative: Boolean = false,
    val groupId: String? = null,
    val groupName: String? = null,
    val category: String? = null,
    val currency: String? = null,
    val badge: String? = null,
    val badgeColor: Color = SkyAccent,
    val timestamp: String = "",
    val displayDate: String = "",
    val epochDay: Long? = null,
    val emoji: String? = null,
    val rawTimestamp: String? = null,
    val expenseId: String? = null,
    val settlementId: String? = null,
    val memberUserId: String? = null
)

/**
 * Grouped activity events under a common date label.
 */
data class ActivitySection(
    val dateLabel: String,
    val eventCount: Int,
    val countLabel: String,
    val events: List<ActivityEvent>
)

/**
 * Monthly spending breakdown for a specific currency.
 */
data class MonthCurrencyTotal(
    val currency: String,
    val totalAmount: String,
    val percentChange: String? = null,
    val isIncreased: Boolean = false,
    val comparedTo: String? = null
)

/**
 * Summary metrics for the user's spending during the current month,
 * partitioned by currency without artificial cross-currency conversions.
 */
data class MonthSummary(
    val monthLabel: String = "",
    val totals: List<MonthCurrencyTotal> = emptyList()
) {
    val primaryTotal: MonthCurrencyTotal get() = totals.firstOrNull() ?: MonthCurrencyTotal("PLN", "0,00")
}

/**
 * Main activity and transaction history screen.
 * Displays monthly spending analytics, category filters, and an aggregated chronological timeline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    modifier: Modifier = Modifier,
    groups: List<GroupDashboardState> = emptyList(),
    profileSettings: UserProfileSettings? = null,
    isLoading: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onNavigateToGroup: (String) -> Unit = {},
    onEditExpense: (GroupDashboardState, GroupExpenseItem) -> Unit = { _, _ -> },
    onDeleteExpense: (expenseId: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> }
) {
    // Build timeline sections from group data
    val todayEpochDay = remember { currentEpochDay() }
    val sections = remember(groups, todayEpochDay) { buildActivitySections(groups, todayEpochDay) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(ActivityFilter.ALL) }
    var selectedDirection by rememberSaveable { mutableStateOf(ActivityDirectionFilter.ALL) }
    var selectedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    var startEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var endEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var selectedDetailType by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedDetailGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedDetailItemId by rememberSaveable { mutableStateOf<String?>(null) }
    val clearDetailSheet = {
        selectedDetailType = null
        selectedDetailGroupId = null
        selectedDetailItemId = null
    }

    val criteria = remember(
        searchQuery,
        selectedFilter,
        selectedDirection,
        selectedGroupId,
        selectedCategory,
        selectedCurrency,
        startEpochDay,
        endEpochDay
    ) {
        ActivityFilterCriteria(
            query = searchQuery,
            typeFilter = selectedFilter,
            directionFilter = selectedDirection,
            groupId = selectedGroupId,
            category = selectedCategory,
            currency = selectedCurrency,
            startEpochDay = startEpochDay,
            endEpochDay = endEpochDay
        )
    }

    val applyCriteria: (ActivityFilterCriteria) -> Unit = { updated ->
        searchQuery = updated.query
        selectedFilter = updated.typeFilter
        selectedDirection = updated.directionFilter
        selectedGroupId = updated.groupId
        selectedCategory = updated.category
        selectedCurrency = updated.currency
        startEpochDay = updated.startEpochDay
        endEpochDay = updated.endEpochDay
    }

    val resetAllFilters: () -> Unit = {
        searchQuery = ""
        selectedFilter = ActivityFilter.ALL
        selectedDirection = ActivityDirectionFilter.ALL
        selectedGroupId = null
        selectedCategory = null
        selectedCurrency = null
        startEpochDay = null
        endEpochDay = null
    }

    val availableCategories = remember(groups) {
        val fromExpenses = groups.flatMap { g -> g.expenses.mapNotNull { it.category.trim().takeIf(String::isNotEmpty) } }
        (fromExpenses + EXPENSE_CATEGORIES).distinct()
    }
    val availableCurrencies = remember(groups) {
        val expenseCurrencies = groups.flatMap { g ->
            listOf(g.currency) + g.expenses.mapNotNull { it.currency } + g.settlements.map { it.currency }
        }
        expenseCurrencies.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    val monthSummary = remember(groups, profileSettings) { computeMonthSummary(profileSettings, groups) }

    // Filter sections based on all active criteria (search, type, direction, group, category, currency, date range)
    val filteredSections = remember(sections, criteria) {
        filterSections(sections, criteria)
    }
    val filteredEventCount = remember(filteredSections) {
        filteredSections.sumOf { it.events.size }
    }
    val activeDateRangeLabel = remember(startEpochDay, endEpochDay) {
        formatDateRangeLabel(startEpochDay, endEpochDay)
    }
    val selectedGroupLabel = remember(groups, selectedGroupId) {
        groups.firstOrNull { it.id == selectedGroupId }?.let { "${it.emoji} ${it.groupName}" }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceBase)
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .adaptiveContentWidth(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Search bar + Calendar & Filters buttons
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchInputField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Szukaj wydatku, osoby, grupy, daty...",
                    modifier = Modifier.weight(1f)
                )

                // Interactive calendar date-range trigger button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (criteria.hasDateRange) AccentGreenContainer else SurfaceContainerHigh)
                        .border(
                            1.dp,
                            if (criteria.hasDateRange) ElectricEmerald else ChipBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { showDateRangeDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = "Filtruj po zakresie dat",
                        tint = if (criteria.hasDateRange) ElectricEmerald else OnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // All-filters bottom sheet trigger button with active count badge
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (criteria.activeExtraFilterCount > 0) AccentGreenContainer else SurfaceContainerHigh)
                        .border(
                            1.dp,
                            if (criteria.activeExtraFilterCount > 0) ElectricEmerald else ChipBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { showFiltersSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Wszystkie filtry",
                        tint = if (criteria.activeExtraFilterCount > 0) ElectricEmerald else OnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    if (criteria.activeExtraFilterCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(ElectricEmerald),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${criteria.activeExtraFilterCount}",
                                color = DarkButtonText,
                                fontSize = 10.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                    }
                }
            }
        }

        // Horizontal filter chip list (event types + calendar date range chip)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = if (criteria.activeExtraFilterCount > 0) 8.dp else 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActivityFilter.entries.forEach { filter ->
                    FilterChip(
                        label = filter.label,
                        isSelected = selectedFilter == filter,
                        onClick = { selectedFilter = filter }
                    )
                }

                // Calendar date range chip directly accessible in the filter bar
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (criteria.hasDateRange) ElectricEmerald else SurfaceContainerHigh)
                        .then(
                            if (!criteria.hasDateRange) Modifier.border(1.dp, ChipBorder, RoundedCornerShape(999.dp))
                            else Modifier
                        )
                        .clickable { showDateRangeDialog = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = null,
                        tint = if (criteria.hasDateRange) DarkButtonText else OnSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = activeDateRangeLabel.ifBlank { "Zakres dat" },
                        color = if (criteria.hasDateRange) DarkButtonText else OnSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = if (criteria.hasDateRange) FontWeight.Bold else FontWeight.Medium
                    )
                    if (criteria.hasDateRange) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Wyczyść zakres dat",
                            tint = DarkButtonText,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable {
                                    startEpochDay = null
                                    endEpochDay = null
                                }
                        )
                    }
                }
            }
        }

        // Active secondary filters strip (group, category, direction, currency, reset)
        if (criteria.activeExtraFilterCount > 0) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedDirection != ActivityDirectionFilter.ALL) {
                        ActiveFilterTag(
                            label = selectedDirection.label,
                            onRemove = { selectedDirection = ActivityDirectionFilter.ALL }
                        )
                    }
                    if (selectedGroupLabel != null) {
                        ActiveFilterTag(
                            label = selectedGroupLabel,
                            onRemove = { selectedGroupId = null }
                        )
                    }
                    if (selectedCategory != null) {
                        val catEmoji = categoryEmoji(selectedCategory!!)
                        val catLabel = if (catEmoji.isNotBlank()) "$catEmoji $selectedCategory" else selectedCategory!!
                        ActiveFilterTag(
                            label = catLabel,
                            onRemove = { selectedCategory = null }
                        )
                    }
                    if (selectedCurrency != null) {
                        ActiveFilterTag(
                            label = "Waluta: $selectedCurrency",
                            onRemove = { selectedCurrency = null }
                        )
                    }
                    if (criteria.hasDateRange && activeDateRangeLabel.isNotBlank()) {
                        ActiveFilterTag(
                            label = "📅 $activeDateRangeLabel",
                            onRemove = {
                                startEpochDay = null
                                endEpochDay = null
                            }
                        )
                    }
                    Text(
                        text = "Wyczyść filtry",
                        color = ElectricEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = resetAllFilters)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Monthly spending summary card
        item {
            MonthlySummaryCard(
                summary = monthSummary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item { Spacer(modifier = Modifier.height(18.dp)) }

        // Loading state
        if (isLoading) {
            items(ACTIVITY_SKELETON_COUNT) {
                ActivityEventSkeleton(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        } else if (filteredSections.isEmpty()) {
            item {
                if (groups.isEmpty()) {
                    // Empty state when no groups exist yet
                    EmptyActivityCard(
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                } else {
                    // Empty state for active filter or search query
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (criteria.hasActiveFilters) "Brak wyników" else "Brak aktywności",
                                color = OnSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (criteria.hasActiveFilters) {
                                    "Spróbuj zmienić wyszukiwanie, zakres dat lub filtry"
                                } else when (selectedFilter) {
                                    ActivityFilter.ALL -> "Brak zarejestrowanych zdarzeń w Twoich grupach"
                                    ActivityFilter.EXPENSES -> "Brak zarejestrowanych wydatków"
                                    ActivityFilter.SETTLEMENTS -> "Brak zarejestrowanych spłat lub rozliczeń"
                                    ActivityFilter.MEMBERS -> "Brak zdarzeń dołączenia nowych członków"
                                },
                                color = OnSurfaceVariant,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            if (criteria.hasActiveFilters) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(AccentGreenContainer)
                                        .clickable(onClick = resetAllFilters)
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Wyczyść wszystkie filtry",
                                        color = ElectricEmerald,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Chronological event sections grouped by date
            filteredSections.forEach { section ->
                // Date section header with event count
                item(key = "header_${section.dateLabel}") {
                    SectionHeader(
                        label = section.dateLabel,
                        countText = section.countLabel,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                // Individual event items for this date
                items(section.events, key = { it.id }) { event ->
                    val onEventClick: (() -> Unit)? = when {
                        event.expenseId != null && event.groupId != null -> {
                            {
                                selectedDetailType = "expense"
                                selectedDetailGroupId = event.groupId
                                selectedDetailItemId = event.expenseId
                            }
                        }
                        event.settlementId != null && event.groupId != null -> {
                            {
                                selectedDetailType = "settlement"
                                selectedDetailGroupId = event.groupId
                                selectedDetailItemId = event.settlementId
                            }
                        }
                        event.memberUserId != null && event.groupId != null -> {
                            {
                                selectedDetailType = "member"
                                selectedDetailGroupId = event.groupId
                                selectedDetailItemId = event.memberUserId
                            }
                        }
                        else -> null
                    }
                    ActivityEventCard(
                        event = event,
                        onClick = onEventClick,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
    }

    if (showDateRangeDialog) {
        ActivityDateRangePickerDialog(
            initialStartEpochDay = startEpochDay,
            initialEndEpochDay = endEpochDay,
            todayEpochDay = todayEpochDay,
            onDismiss = { showDateRangeDialog = false },
            onConfirm = { newStart, newEnd ->
                startEpochDay = newStart
                endEpochDay = newEnd
                showDateRangeDialog = false
            }
        )
    }

    if (showFiltersSheet) {
        ActivityFiltersBottomSheet(
            criteria = criteria,
            groups = groups,
            availableCategories = availableCategories,
            availableCurrencies = availableCurrencies,
            todayEpochDay = todayEpochDay,
            matchedCount = filteredEventCount,
            onCriteriaChange = applyCriteria,
            onOpenCalendarClick = {
                showFiltersSheet = false
                showDateRangeDialog = true
            },
            onResetAll = resetAllFilters,
            onDismiss = { showFiltersSheet = false }
        )
    }

    val detailGroup = selectedDetailGroupId?.let { id -> groups.find { it.id == id } }
    val detailItemId = selectedDetailItemId
    if (detailGroup != null && detailItemId != null) {
        when (selectedDetailType) {
            "expense" -> detailGroup.expenses.find { it.id == detailItemId }?.let { expense ->
                val canManage = detailGroup.canManageExpense(expense, SessionManager.currentUserId)
                ExpenseDetailBottomSheet(
                    expense = expense,
                    groupId = detailGroup.id,
                    groupName = detailGroup.groupName,
                    groupEmoji = detailGroup.emoji,
                    groupBalances = detailGroup.balances,
                    onDismissRequest = clearDetailSheet,
                    onGoToGroup = { onNavigateToGroup(detailGroup.id) },
                    onEdit = if (canManage) ({ onEditExpense(detailGroup, expense) }) else null,
                    onDelete = if (canManage) ({ onResult -> onDeleteExpense(expense.id, onResult) }) else null
                )
            }
            "settlement" -> detailGroup.settlements.find { it.id == detailItemId }?.let { settlement ->
                SettlementDetailBottomSheet(
                    settlement = settlement,
                    groupName = detailGroup.groupName,
                    groupEmoji = detailGroup.emoji,
                    onDismissRequest = clearDetailSheet,
                    onGoToGroup = { onNavigateToGroup(detailGroup.id) }
                )
            }
            "member" -> detailGroup.members.find { it.userId == detailItemId }?.let { member ->
                MemberJoinedDetailBottomSheet(
                    group = detailGroup,
                    joinedMember = member,
                    onDismissRequest = clearDetailSheet,
                    onGoToGroup = { onNavigateToGroup(detailGroup.id) }
                )
            }
        }
    }
}

@Composable
private fun ActiveFilterTag(
    label: String,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(AccentGreenContainer)
            .border(1.dp, ElectricEmerald.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .clickable(onClick = onRemove)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = ElectricEmerald,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Usuń filtr",
            tint = ElectricEmerald,
            modifier = Modifier.size(12.dp)
        )
    }
}

/**
 * Top app bar displaying screen title, notification bell, and user avatar or initials.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityTopBar(
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    avatarBitmap: ImageBitmap? = null,
    unreadNotificationsCount: Int = 0,
    onNotificationsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {}
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = "Aktywność",
                color = OnSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        actions = {
            NotificationBellButton(
                unreadCount = unreadNotificationsCount,
                onClick = onNotificationsClick
            )
            Spacer(modifier = Modifier.width(8.dp))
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
        colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceBase)
    )
}

/**
 * Clickable pill-shaped filter chip for filtering feed items by type.
 */
@Composable
private fun FilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (isSelected) ElectricEmerald else SurfaceContainerHigh)
            .then(
                if (!isSelected) Modifier.border(1.dp, ChipBorder, RoundedCornerShape(999.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected) DarkButtonText else OnSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/**
 * Card displaying total monthly spending and period-over-period percentage change.
 */
@Composable
private fun MonthlySummaryCard(
    summary: MonthSummary,
    modifier: Modifier = Modifier
) {
    val primary = summary.primaryTotal
    val currencySymbol = formatCurrencySymbol(primary.currency)
    val changeColor = if (primary.isIncreased) ExpenseRed else ElectricEmerald
    val changeIcon = if (primary.isIncreased) Icons.Default.TrendingUp else Icons.Default.TrendingDown

    GlowCard(modifier = modifier, contentPadding = PaddingValues(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "📅", fontSize = 14.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = summary.monthLabel,
                    color = OnSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (!primary.percentChange.isNullOrBlank() && !primary.comparedTo.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(changeColor.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = changeIcon,
                            contentDescription = null,
                            tint = changeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${primary.percentChange} vs ${primary.comparedTo}",
                            color = changeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = primary.totalAmount,
                color = OnSurface,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = currencySymbol,
                color = OnSurface,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }

        Text(
            text = "Twoich łącznych wydatków w tym miesiącu",
            color = OnSurfaceVariant,
            fontSize = 12.sp
        )

        if (summary.totals.size > 1) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Wydatki w innych walutach:",
                color = OnSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                summary.totals.drop(1).forEach { other ->
                    val otherSymbol = formatCurrencySymbol(other.currency)
                    val otherChangeColor = if (other.isIncreased) ExpenseRed else ElectricEmerald
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${other.totalAmount} $otherSymbol",
                                color = OnSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (!other.percentChange.isNullOrBlank() && !other.comparedTo.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${other.percentChange} vs ${other.comparedTo}",
                                    color = otherChangeColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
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
 * Timeline section header with a date label and the number of related events.
 */
@Composable
private fun SectionHeader(
    label: String,
    countText: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(OnSurfaceMuted)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = OnSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = countText,
            color = OnSurfaceVariant,
            fontSize = 12.sp
        )
    }
}

/**
 * Card for a single timeline event (expense, settlement, or group join).
 */
@Composable
private fun ActivityEventCard(
    event: ActivityEvent,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clip(SettlrShapes.Card).clickable(onClick = onClick)
                else Modifier
            ),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(eventIconBackground(event)),
                contentAlignment = Alignment.Center
            ) {
                if (!event.emoji.isNullOrBlank()) {
                    Text(
                        text = event.emoji,
                        fontSize = 20.sp
                    )
                } else {
                    Icon(
                        imageVector = eventIcon(event.type),
                        contentDescription = null,
                        tint = eventIconTint(event.type),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = event.title,
                        color = OnSurface,
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (event.badge != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(event.badgeColor.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = event.badge,
                                color = event.badgeColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Text(
                    text = event.subtitle,
                    color = OnSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                )
                if (event.displayDate.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = OnSurfaceMuted,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = event.displayDate,
                            color = OnSurfaceMuted,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            when {
                event.amountText != null -> {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = event.amountText,
                            color = when {
                                event.isPositive -> ElectricEmerald
                                event.isNegative -> ExpenseRed
                                else -> OnSurface
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (event.amountSubtext != null) {
                            Text(
                                text = event.amountSubtext,
                                color = when {
                                    event.isPositive -> ElectricEmerald.copy(alpha = 0.7f)
                                    event.isNegative -> ExpenseRed.copy(alpha = 0.7f)
                                    else -> OnSurfaceVariant
                                },
                                fontSize = 11.sp
                            )
                        }
                    }
                }
                event.type == ActivityEventType.MEMBER_JOINED -> {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(SurfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = null,
                            tint = OnSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private const val ACTIVITY_SKELETON_COUNT = 5

/**
 * Shimmer placeholder matching [ActivityEventCard] while the feed is loading.
 */
@Composable
private fun ActivityEventSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SettlrShapes.Card)
            .background(SurfaceContainer)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SkeletonBox(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(12.dp),
            brush = brush
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SkeletonBox(
                modifier = Modifier.width(130.dp).height(14.dp),
                shape = RoundedCornerShape(6.dp),
                brush = brush
            )
            SkeletonBox(
                modifier = Modifier.width(90.dp).height(11.dp),
                shape = RoundedCornerShape(5.dp),
                brush = brush
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        SkeletonBox(
            modifier = Modifier.width(60.dp).height(16.dp),
            shape = RoundedCornerShape(6.dp),
            brush = brush
        )
    }
}

/**
 * View encouraging the user to add their first expense when no activities are recorded.
 */
@Composable
private fun EmptyActivityCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = SettlrShapes.Card,
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(SurfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "📋", fontSize = 32.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Brak aktywności",
                color = OnSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Dodaj swój pierwszy wydatek do grupy,\naby zobaczyć tutaj historię transakcji.",
                color = OnSurfaceVariant,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Returns the vector icon corresponding to the given event type.
 */
private fun eventIcon(type: ActivityEventType): ImageVector = when (type) {
    ActivityEventType.EXPENSE_ADDED -> Icons.Outlined.ShoppingCart
    ActivityEventType.SETTLEMENT_RECEIVED -> Icons.Outlined.Payment
    ActivityEventType.SETTLEMENT_PAID -> Icons.Outlined.Payment
    ActivityEventType.SETTLEMENT_OBSERVED -> Icons.Outlined.Payment
    ActivityEventType.MEMBER_JOINED -> Icons.Outlined.PersonAdd
}

/**
 * Determines the tint color for the event icon.
 */
private fun eventIconTint(type: ActivityEventType): Color = when (type) {
    ActivityEventType.EXPENSE_ADDED -> ElectricEmerald
    ActivityEventType.SETTLEMENT_RECEIVED -> SkyAccent
    ActivityEventType.SETTLEMENT_PAID -> ElectricEmerald
    ActivityEventType.SETTLEMENT_OBSERVED -> OnSurfaceVariant
    ActivityEventType.MEMBER_JOINED -> OnSurfaceVariant
}

/**
 * Determines the icon tile background color based on the balance and entry type.
 */
private fun eventIconBackground(event: ActivityEvent): Color = when (event.type) {
    ActivityEventType.EXPENSE_ADDED -> {
        if (event.isNegative) CoralRose.copy(alpha = 0.15f)
        else AccentGreenContainer
    }
    ActivityEventType.SETTLEMENT_RECEIVED -> SkyAccent.copy(alpha = 0.15f)
    ActivityEventType.SETTLEMENT_PAID -> AccentGreenContainer
    ActivityEventType.SETTLEMENT_OBSERVED -> SurfaceContainerHigh
    ActivityEventType.MEMBER_JOINED -> SurfaceContainerHighest
}

/**
 * Extracts a leading emoji from the title and separates it from the remaining text.
 */
private fun extractLeadingEmoji(raw: String): Pair<String, String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return Pair("", raw)

    var idx = 0
    val len = trimmed.length
    while (idx < len) {
        val cp = Character.codePointAt(trimmed, idx)
        val type = Character.getType(cp)
        val isEmojiLike = type == Character.OTHER_SYMBOL.toInt() ||
                type == Character.SURROGATE.toInt() ||
                type == Character.FORMAT.toInt() ||
                type == Character.NON_SPACING_MARK.toInt() ||
                cp == 0xFE0F
        if (!isEmojiLike) break
        idx += Character.charCount(cp)
    }

    return if (idx > 0) {
        val emojiStr = trimmed.substring(0, idx)
        val rest = trimmed.substring(idx).trim()
        Pair(emojiStr, rest.ifEmpty { raw })
    } else {
        Pair("", raw)
    }
}

/**
 * Finds the first emoji anywhere in the given text.
 */
private fun findFirstEmoji(text: String): String? {
    var idx = 0
    val len = text.length
    while (idx < len) {
        val cp = Character.codePointAt(text, idx)
        val type = Character.getType(cp)
        val isEmojiLike = type == Character.OTHER_SYMBOL.toInt() ||
                type == Character.SURROGATE.toInt()
        if (isEmojiLike) {
            val start = idx
            while (idx < len) {
                val nextCp = Character.codePointAt(text, idx)
                val nextType = Character.getType(nextCp)
                val isNextEmoji = nextType == Character.OTHER_SYMBOL.toInt() ||
                        nextType == Character.SURROGATE.toInt() ||
                        nextType == Character.FORMAT.toInt() ||
                        nextType == Character.NON_SPACING_MARK.toInt() ||
                        nextCp == 0xFE0F
                if (!isNextEmoji) break
                idx += Character.charCount(nextCp)
            }
            return text.substring(start, idx)
        }
        idx += Character.charCount(cp)
    }
    return null
}

/**
 * Resolves the emoji for an expense based on its title or assigned category.
 */
private fun resolveExpenseEmojiAndTitle(title: String, category: String?): Pair<String, String> {
    val trimmedTitle = title.trim()

    val (leadingEmoji, restOfTitle) = extractLeadingEmoji(trimmedTitle)
    if (leadingEmoji.isNotEmpty()) {
        return Pair(leadingEmoji, restOfTitle)
    }

    val anyEmoji = findFirstEmoji(trimmedTitle)
    if (anyEmoji != null && anyEmoji.isNotBlank()) {
        val clean = trimmedTitle.replace(anyEmoji, "").trim()
        return Pair(anyEmoji, clean.ifEmpty { trimmedTitle })
    }

    val cat = category?.trim().orEmpty()
    if (cat.isNotEmpty()) {
        val (catLeading, _) = extractLeadingEmoji(cat)
        if (catLeading.isNotEmpty() && catLeading == cat) {
            return Pair(catLeading, trimmedTitle)
        }
        val fromCategory = categoryEmoji(cat)
        if (fromCategory.isNotBlank()) {
            return Pair(fromCategory, trimmedTitle)
        }
    }

    return Pair(categoryEmoji(DEFAULT_EXPENSE_CATEGORY), trimmedTitle)
}

/**
 * Computes an appropriate label for the count of events in a section,
 * differentiating between purely financial items, group-only events, and mixed feeds.
 */
internal fun formatActivitySectionCountLabel(events: List<ActivityEvent>): String {
    if (events.isEmpty()) return ""
    val hasOnlyGroupEvents = events.all { it.type == ActivityEventType.MEMBER_JOINED }
    val hasOnlyFinancial = events.all {
        it.type == ActivityEventType.EXPENSE_ADDED ||
        it.type == ActivityEventType.SETTLEMENT_RECEIVED ||
        it.type == ActivityEventType.SETTLEMENT_PAID ||
        it.type == ActivityEventType.SETTLEMENT_OBSERVED
    }
    return when {
        hasOnlyGroupEvents -> "Grupa"
        hasOnlyFinancial -> when {
            events.size == 1 -> "1 transakcja"
            events.size in 2..4 -> "${events.size} transakcje"
            else -> "${events.size} transakcji"
        }
        else -> when {
            events.size == 1 -> "1 zdarzenie"
            events.size in 2..4 -> "${events.size} zdarzenia"
            else -> "${events.size} zdarzeń"
        }
    }
}

private val POLISH_MONTH_NAMES_CAPITALIZED = listOf(
    "Styczeń", "Luty", "Marzec", "Kwiecień", "Maj", "Czerwiec",
    "Lipiec", "Sierpień", "Wrzesień", "Październik", "Listopad", "Grudzień"
)
private val POLISH_MONTH_GENITIVE = listOf(
    "stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca",
    "lipca", "sierpnia", "września", "października", "listopada", "grudnia"
)
private val POLISH_MONTH_SHORT = listOf(
    "sty", "lut", "mar", "kwi", "maj", "cze",
    "lip", "sie", "wrz", "paź", "lis", "gru"
)
private val POLISH_WEEKDAY_NAMES = listOf(
    "Poniedziałek", "Wtorek", "Środa", "Czwartek", "Piątek", "Sobota", "Niedziela"
)

private val ISO_DATE_TIME_REGEX = Regex(
    "^(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2}))?)?"
)

internal data class ActivityDateParts(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int?,
    val minute: Int?,
    val second: Int?,
    val epochDay: Long
)

/**
 * Parses an ISO-8601 date or timestamp into structured calendar components.
 */
internal fun parseActivityDateParts(rawTimestamp: String?): ActivityDateParts? {
    val trimmed = rawTimestamp?.trim() ?: return null
    val match = ISO_DATE_TIME_REGEX.find(trimmed) ?: return null
    val year = match.groups[1]?.value?.toIntOrNull() ?: return null
    val month = match.groups[2]?.value?.toIntOrNull() ?: return null
    val day = match.groups[3]?.value?.toIntOrNull() ?: return null
    if (month !in 1..12 || day !in 1..31) return null

    val hour = match.groups[4]?.value?.toIntOrNull()?.takeIf { it in 0..23 }
    val minute = match.groups[5]?.value?.toIntOrNull()?.takeIf { it in 0..59 }
    val second = match.groups[6]?.value?.toIntOrNull()?.takeIf { it in 0..59 }

    return ActivityDateParts(
        year = year,
        month = month,
        day = day,
        hour = hour,
        minute = minute,
        second = second,
        epochDay = epochDayOf(year, month, day)
    )
}

/**
 * Extracts epoch day from an ISO date/timestamp, or null when missing/invalid.
 */
internal fun parseActivityEpochDay(rawTimestamp: String?): Long? =
    parseActivityDateParts(rawTimestamp)?.epochDay

/**
 * Converts an epoch day (days since 1970-01-01) back into (year, month 1..12, day 1..31) without java.time (minSdk 24).
 */
internal fun civilDateFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
    val z = epochDay + 719468L
    val era = Math.floorDiv(z, 146097L)
    val doe = z - era * 146097L
    val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = (doy - (153L * mp + 2L) / 5L + 1L).toInt()
    val m = (mp + if (mp < 10L) 3L else -9L).toInt()
    val year = (y + if (m <= 2) 1L else 0L).toInt()
    return Triple(year, m, d)
}

/**
 * Formats an epoch day as "dd.MM.yyyy".
 */
internal fun formatEpochDayShort(epochDay: Long): String {
    val (y, m, d) = civilDateFromEpochDay(epochDay)
    return String.format(Locale.US, "%02d.%02d.%04d", d, m, y)
}

/**
 * Formats an optional epoch-day range for chips and calendar header (e.g. "10.11 – 20.11.2026" or "20.11.2026").
 */
internal fun formatDateRangeLabel(startEpochDay: Long?, endEpochDay: Long?): String {
    val start = startEpochDay ?: endEpochDay ?: return ""
    val end = endEpochDay ?: start
    val (lo, hi) = if (start <= end) start to end else end to start
    if (lo == hi) return formatEpochDayShort(lo)

    val (sy, sm, sd) = civilDateFromEpochDay(lo)
    val (ey, em, ed) = civilDateFromEpochDay(hi)
    return if (sy == ey) {
        String.format(Locale.US, "%02d.%02d – %02d.%02d.%04d", sd, sm, ed, em, ey)
    } else {
        "${formatEpochDayShort(lo)} – ${formatEpochDayShort(hi)}"
    }
}

/**
 * Formats the exact date (and time when available) displayed on every individual activity card.
 * Example: "20.11.2026, 14:30" or "20.11.2026".
 */
internal fun formatEventDateAndTime(rawTimestamp: String?, fallbackLabel: String = ""): String {
    val parts = parseActivityDateParts(rawTimestamp)
    if (parts != null) {
        val datePart = String.format(Locale.US, "%02d.%02d.%04d", parts.day, parts.month, parts.year)
        return if (parts.hour != null && parts.minute != null) {
            String.format(Locale.US, "%s, %02d:%02d", datePart, parts.hour, parts.minute)
        } else {
            datePart
        }
    }
    return fallbackLabel.trim().ifBlank { "Brak daty" }
}

/**
 * Parses a raw ISO timestamp (e.g. "2026-11-20T10:30:00Z" or "2026-11-20") into epoch milliseconds for chronological sorting.
 */
internal fun parseActivitySortTimestamp(rawTimestamp: String?): Long {
    val parts = parseActivityDateParts(rawTimestamp) ?: return 0L
    val hour = parts.hour ?: 0
    val min = parts.minute ?: 0
    val sec = parts.second ?: 0
    return parts.epochDay * 86_400_000L + hour * 3_600_000L + min * 60_000L + sec * 1_000L
}

/**
 * Computes a clean calendar-based date section header without crude "N dni temu" labels:
 * - Today: "Dzisiaj · 20 listopada 2026"
 * - Yesterday: "Wczoraj · 19 listopada 2026"
 * - Within last 7 days: "Wtorek, 17 listopada 2026"
 * - Older/other: "12 października 2026"
 */
internal fun computeEventDateLabel(
    rawTimestamp: String?,
    fallbackLabel: String,
    todayEpochDay: Long
): String {
    val parts = parseActivityDateParts(rawTimestamp)
    if (parts != null) {
        val monthGenitive = POLISH_MONTH_GENITIVE[parts.month - 1]
        val fullCalendarDate = "${parts.day} $monthGenitive ${parts.year}"
        return when (todayEpochDay - parts.epochDay) {
            0L -> "Dzisiaj · $fullCalendarDate"
            1L -> "Wczoraj · $fullCalendarDate"
            in 2L..6L -> {
                val weekdayIndex = Math.floorMod(parts.epochDay + 3L, 7L).toInt()
                "${POLISH_WEEKDAY_NAMES[weekdayIndex]}, $fullCalendarDate"
            }
            else -> fullCalendarDate
        }
    }
    return fallbackLabel.ifBlank { "Bez daty" }
}

/**
 * Determines whether an expense was paid by the current user based strictly on model data.
 */
internal fun isExpensePaidByUser(expense: GroupExpenseItem): Boolean =
    expense.isPaidByUser || (expense.userPaidCents ?: 0L) > 0L

/**
 * Formats the expense payer subtitle with neutral phrasing without grammatical gender guessing.
 */
internal fun formatExpensePayerSubtitle(
    paidBy: String,
    isPaidByUser: Boolean,
    groupName: String
): String {
    val trimmed = paidBy.trim()
    val isMultiple = trimmed.contains(" i ", ignoreCase = true) || trimmed.contains("+")

    val payerText = when {
        isPaidByUser && isMultiple -> "Współpłacone: $trimmed"
        isPaidByUser -> "Zapłacone przez Ciebie"
        trimmed.isBlank() -> ""
        else -> "Płatnik: $trimmed"
    }
    return if (payerText.isBlank()) groupName else "$groupName · $payerText"
}

internal data class EventAmountDisplay(
    val amountText: String?,
    val amountSubtext: String?,
    val isPositive: Boolean,
    val isNegative: Boolean
)

/**
 * Resolves the display amount and status subtext for an expense based on the user's actual split share and paid amount.
 */
internal fun resolveEventAmountDisplay(
    expense: GroupExpenseItem,
    group: GroupDashboardState
): EventAmountDisplay {
    val expenseCurrency = expense.currency ?: group.currency.ifBlank { "PLN" }

    // If user is explicitly not involved in this expense, show neutral amount without debt
    if (!expense.isUserInvolved) {
        return EventAmountDisplay(
            amountText = expense.amount,
            amountSubtext = "Brak Twojego udziału",
            isPositive = false,
            isNegative = false
        )
    }

    if (expense.userNetCents != null) {
        val net = expense.userNetCents
        return when {
            net > 0L -> EventAmountDisplay(
                amountText = "+${formatMoney(net, expenseCurrency)}",
                amountSubtext = "do odebrania",
                isPositive = true,
                isNegative = false
            )
            net < 0L -> EventAmountDisplay(
                amountText = "-${formatMoney(Math.abs(net), expenseCurrency)}",
                amountSubtext = "Twój dług",
                isPositive = false,
                isNegative = true
            )
            else -> {
                val wasInvolved = (expense.userPaidCents ?: 0L) > 0L || (expense.userShareCents ?: 0L) > 0L
                if (wasInvolved) {
                    EventAmountDisplay(
                        amountText = formatMoney(0L, expenseCurrency),
                        amountSubtext = "Rozliczone",
                        isPositive = false,
                        isNegative = false
                    )
                } else {
                    EventAmountDisplay(
                        amountText = expense.amount,
                        amountSubtext = "Brak Twojego udziału",
                        isPositive = false,
                        isNegative = false
                    )
                }
            }
        }
    }

    // When per-user net split is not available, only reflect positive amount if explicitly paid by user
    return if (expense.isPaidByUser) {
        EventAmountDisplay(
            amountText = "+${expense.amount}",
            amountSubtext = "do odebrania",
            isPositive = true,
            isNegative = false
        )
    } else {
        EventAmountDisplay(
            amountText = expense.amount,
            amountSubtext = "Brak Twojego udziału",
            isPositive = false,
            isNegative = false
        )
    }
}

/**
 * Builds timeline sections by chronologically grouping expenses, settlements, and member join events.
 */
internal fun buildActivitySections(
    groups: List<GroupDashboardState>,
    todayEpochDay: Long = currentEpochDay()
): List<ActivitySection> {
    if (groups.isEmpty()) return emptyList()

    val todayEpoch = todayEpochDay

    data class EventWithSort(
        val event: ActivityEvent,
        val sortTimestamp: Long,
        val dateLabel: String
    )

    val allEvents = mutableListOf<EventWithSort>()

    // Process expenses recorded in each group
    for (group in groups) {
        for (expense in group.expenses) {
            val isPaidByUser = isExpensePaidByUser(expense)
            val (resolvedEmoji, cleanTitle) = resolveExpenseEmojiAndTitle(
                title = expense.title,
                category = expense.category
            )
            val rawTs = expense.createdAt?.takeIf { it.isNotBlank() }
            val dateLabel = computeEventDateLabel(rawTs, expense.date, todayEpoch)
            val displayDate = formatEventDateAndTime(rawTs, expense.date)
            val eventEpochDay = parseActivityEpochDay(rawTs)
            val sortTs = parseActivitySortTimestamp(rawTs)
            val subtitle = formatExpensePayerSubtitle(
                paidBy = expense.paidBy,
                isPaidByUser = isPaidByUser,
                groupName = group.groupName
            )
            val amountDisplay = resolveEventAmountDisplay(expense, group)
            val expenseCurrency = (expense.currency ?: group.currency).ifBlank { "PLN" }.uppercase()
            val expenseCategory = expense.category.trim().ifBlank { DEFAULT_EXPENSE_CATEGORY }

            allEvents.add(
                EventWithSort(
                    event = ActivityEvent(
                        id = "expense_${expense.id}",
                        type = ActivityEventType.EXPENSE_ADDED,
                        title = cleanTitle,
                        subtitle = subtitle,
                        amountText = amountDisplay.amountText,
                        amountSubtext = amountDisplay.amountSubtext,
                        isPositive = amountDisplay.isPositive,
                        isNegative = amountDisplay.isNegative,
                        groupId = group.id,
                        groupName = group.groupName,
                        category = expenseCategory,
                        currency = expenseCurrency,
                        timestamp = dateLabel,
                        displayDate = displayDate,
                        epochDay = eventEpochDay,
                        emoji = resolvedEmoji,
                        rawTimestamp = rawTs,
                        expenseId = expense.id
                    ),
                    sortTimestamp = sortTs,
                    dateLabel = dateLabel
                )
            )
        }
    }

    // Process settlements recorded in each group
    for (group in groups) {
        for (settlement in group.settlements) {
            val rawTs = settlement.createdAt?.takeIf { it.isNotBlank() }
            val dateLabel = computeEventDateLabel(rawTs, settlement.date, todayEpoch)
            val displayDate = formatEventDateAndTime(rawTs, settlement.date)
            val eventEpochDay = parseActivityEpochDay(rawTs)
            val sortTs = parseActivitySortTimestamp(rawTs)
            val settlementCurrency = settlement.currency.ifBlank { group.currency.ifBlank { "PLN" } }.uppercase()

            val eventType = when {
                settlement.isReceivedByMe -> ActivityEventType.SETTLEMENT_RECEIVED
                settlement.isPaidByMe -> ActivityEventType.SETTLEMENT_PAID
                else -> ActivityEventType.SETTLEMENT_OBSERVED
            }

            val title = when {
                settlement.isReceivedByMe -> "Spłata od: ${settlement.fromName}"
                settlement.isPaidByMe -> "Spłata dla: ${settlement.toName}"
                else -> "Rozliczenie: ${settlement.fromName} → ${settlement.toName}"
            }

            val amountText = when {
                settlement.isReceivedByMe -> "+${settlement.amount}"
                settlement.isPaidByMe -> "-${settlement.amount}"
                else -> settlement.amount
            }

            val amountSubtext = when {
                settlement.isReceivedByMe -> "Otrzymano"
                settlement.isPaidByMe -> "Spłacono"
                else -> "Rozliczone"
            }

            allEvents.add(
                EventWithSort(
                    event = ActivityEvent(
                        id = "settlement_${settlement.id}",
                        type = eventType,
                        title = title,
                        subtitle = group.groupName,
                        amountText = amountText,
                        amountSubtext = amountSubtext,
                        isPositive = settlement.isReceivedByMe,
                        isNegative = settlement.isPaidByMe,
                        groupId = group.id,
                        groupName = group.groupName,
                        currency = settlementCurrency,
                        timestamp = dateLabel,
                        displayDate = displayDate,
                        epochDay = eventEpochDay,
                        emoji = "🤝",
                        rawTimestamp = rawTs,
                        settlementId = settlement.id
                    ),
                    sortTimestamp = sortTs,
                    dateLabel = dateLabel
                )
            )
        }
    }

    // Add entries for new members joining groups (skipping owner/creator)
    for (group in groups) {
        for (member in group.members) {
            val joinedAt = member.joinedAt
            val isOwner = member.role.equals("owner", ignoreCase = true) || member.userId == group.createdBy
            if (!member.isCurrentUser && !isOwner && !joinedAt.isNullOrBlank()) {
                val memberCountText = if (group.memberCount > 1) " (łącznie: ${group.memberCount} osób)" else ""
                val dateLabel = computeEventDateLabel(joinedAt, joinedAt, todayEpoch)
                val displayDate = formatEventDateAndTime(joinedAt, joinedAt)
                val eventEpochDay = parseActivityEpochDay(joinedAt)
                val sortTs = parseActivitySortTimestamp(joinedAt)

                allEvents.add(
                    EventWithSort(
                        event = ActivityEvent(
                            id = "member_join_${group.id}_${member.userId}",
                            type = ActivityEventType.MEMBER_JOINED,
                            title = "Nowy członek grupy: ${member.name}",
                            subtitle = "${group.groupName}$memberCountText",
                            groupId = group.id,
                            groupName = group.groupName,
                            currency = group.currency.ifBlank { "PLN" }.uppercase(),
                            timestamp = dateLabel,
                            displayDate = displayDate,
                            epochDay = eventEpochDay,
                            rawTimestamp = joinedAt,
                            memberUserId = member.userId
                        ),
                        sortTimestamp = sortTs,
                        dateLabel = dateLabel
                    )
                )
            }
        }
    }

    if (allEvents.isEmpty()) return emptyList()

    // Sort strictly chronologically descending across all groups and event types
    val sortedEvents = allEvents.sortedByDescending { it.sortTimestamp }

    // Group collected events by date (preserves chronological order of sections)
    val byDate = sortedEvents.groupBy { it.dateLabel }

    // Build sections with an appropriate label for the transaction or event count
    return byDate.map { (dateLabel, items) ->
        val sectionEvents = items.map { it.event }
        ActivitySection(
            dateLabel = dateLabel,
            eventCount = sectionEvents.size,
            countLabel = formatActivitySectionCountLabel(sectionEvents),
            events = sectionEvents
        )
    }
}

/**
 * Calculates user's spending in the current calendar month partitioned per currency,
 * preventing artificial cross-currency conversions and hardcoded exchange rates.
 */
internal fun computeMonthSummary(
    profileSettings: UserProfileSettings? = null,
    groups: List<GroupDashboardState>,
    calendar: Calendar = Calendar.getInstance(),
    todayEpochDay: Long = currentEpochDay()
): MonthSummary {
    val year = calendar.get(Calendar.YEAR)
    val monthIndex = calendar.get(Calendar.MONTH) // 0..11
    val currentMonthLabel = "${POLISH_MONTH_NAMES_CAPITALIZED[monthIndex]} $year"
    val preferredCurrency = profileSettings?.defaultCurrency?.takeIf { it.isNotBlank() }
        ?: groups.firstOrNull { it.currency.isNotBlank() }?.currency
        ?: "PLN"

    if (groups.isEmpty()) {
        return MonthSummary(
            monthLabel = currentMonthLabel,
            totals = listOf(
                MonthCurrencyTotal(
                    currency = preferredCurrency,
                    totalAmount = "0,00"
                )
            )
        )
    }

    val currentMonthPrefix = String.format(Locale.US, "%04d-%02d", year, monthIndex + 1)
    val prevMonthIndex = if (monthIndex == 0) 11 else monthIndex - 1
    val prevMonthYear = if (monthIndex == 0) year - 1 else year
    val prevMonthPrefix = String.format(Locale.US, "%04d-%02d", prevMonthYear, prevMonthIndex + 1)
    val prevMonthShort = POLISH_MONTH_SHORT[prevMonthIndex]

    val currentMonthByCurrency = mutableMapOf<String, Long>()
    val prevMonthByCurrency = mutableMapOf<String, Long>()

    for (group in groups) {
        val groupCurrency = group.currency.ifBlank { "PLN" }
        for (expense in group.expenses) {
            val expenseCurrency = (expense.currency ?: groupCurrency).ifBlank { "PLN" }
            val expenseCostCents = when {
                !expense.isUserInvolved -> 0L
                expense.userShareCents != null -> expense.userShareCents
                expense.userNetCents != null -> {
                    val paid = expense.userPaidCents ?: 0L
                    (paid - expense.userNetCents).coerceAtLeast(0L)
                }
                else -> {
                    parseSignedAmountToCents(expense.amount)?.let { Math.abs(it) } ?: 0L
                }
            }

            val rawTs = expense.createdAt?.takeIf { it.isNotBlank() }
            val expenseCal = rawTs?.let { ts ->
                val sortTs = parseActivitySortTimestamp(ts)
                if (sortTs > 0L) {
                    Calendar.getInstance(calendar.timeZone).apply { timeInMillis = sortTs }
                } else null
            }

            when {
                expenseCal != null &&
                    expenseCal.get(Calendar.YEAR) == year &&
                    expenseCal.get(Calendar.MONTH) == monthIndex -> {
                    currentMonthByCurrency[expenseCurrency] =
                        (currentMonthByCurrency[expenseCurrency] ?: 0L) + expenseCostCents
                }
                expenseCal != null &&
                    expenseCal.get(Calendar.YEAR) == prevMonthYear &&
                    expenseCal.get(Calendar.MONTH) == prevMonthIndex -> {
                    prevMonthByCurrency[expenseCurrency] =
                        (prevMonthByCurrency[expenseCurrency] ?: 0L) + expenseCostCents
                }
                expenseCal == null -> {
                    // No valid timestamp -> do not guess from relative string labels
                }
            }
        }
    }

    // Determine all active currencies across groups or spending
    val allCurrencies = (listOf(preferredCurrency) + groups.map { it.currency.ifBlank { "PLN" } } + currentMonthByCurrency.keys + prevMonthByCurrency.keys)
        .distinct()
        .sortedWith { a, b ->
            when {
                a.equals(preferredCurrency, ignoreCase = true) -> -1
                b.equals(preferredCurrency, ignoreCase = true) -> 1
                else -> a.compareTo(b)
            }
        }

    val totals = allCurrencies.mapNotNull { currency ->
        val currentCents = currentMonthByCurrency[currency] ?: 0L
        val prevCents = prevMonthByCurrency[currency] ?: 0L

        // Only omit if there is no activity at all in this currency and it is not the preferred currency
        if (currentCents == 0L && prevCents == 0L && !currency.equals(preferredCurrency, ignoreCase = true) && allCurrencies.size > 1) {
            return@mapNotNull null
        }

        val (percentText, isIncreased, comparedTo) = if (prevCents > 0L) {
            val diff = currentCents - prevCents
            val pct = Math.round((diff.toDouble() / prevCents) * 100).toInt()
            if (pct == 0) {
                Triple(null, false, null)
            } else {
                val sign = if (pct > 0) "+" else ""
                Triple("$sign$pct%", pct > 0, prevMonthShort)
            }
        } else {
            Triple(null, false, null)
        }

        MonthCurrencyTotal(
            currency = currency,
            totalAmount = formatAmount(currentCents / 100.0),
            percentChange = percentText,
            isIncreased = isIncreased,
            comparedTo = comparedTo
        )
    }.ifEmpty {
        listOf(
            MonthCurrencyTotal(
                currency = preferredCurrency,
                totalAmount = "0,00"
            )
        )
    }

    return MonthSummary(
        monthLabel = currentMonthLabel,
        totals = totals
    )
}

/**
 * Filters timeline entries based on search query, type, balance direction, group, category, currency, and date range.
 */
internal fun filterSections(
    sections: List<ActivitySection>,
    criteria: ActivityFilterCriteria
): List<ActivitySection> {
    val trimmedQuery = criteria.query.trim().lowercase()
    val rangeStart = criteria.startEpochDay
    val rangeEnd = criteria.endEpochDay
    val normalizedBounds: Pair<Long, Long>? = when {
        rangeStart != null && rangeEnd != null ->
            if (rangeStart <= rangeEnd) rangeStart to rangeEnd else rangeEnd to rangeStart
        rangeStart != null -> rangeStart to rangeStart
        rangeEnd != null -> rangeEnd to rangeEnd
        else -> null
    }

    return sections.mapNotNull { section ->
        val filteredEvents = section.events.filter { event ->
            val matchesType = when (criteria.typeFilter) {
                ActivityFilter.ALL -> true
                ActivityFilter.EXPENSES ->
                    event.type == ActivityEventType.EXPENSE_ADDED
                ActivityFilter.SETTLEMENTS ->
                    event.type == ActivityEventType.SETTLEMENT_RECEIVED ||
                    event.type == ActivityEventType.SETTLEMENT_PAID ||
                    event.type == ActivityEventType.SETTLEMENT_OBSERVED
                ActivityFilter.MEMBERS ->
                    event.type == ActivityEventType.MEMBER_JOINED
            }

            val matchesDirection = when (criteria.directionFilter) {
                ActivityDirectionFilter.ALL -> true
                ActivityDirectionFilter.POSITIVE -> event.isPositive
                ActivityDirectionFilter.NEGATIVE -> event.isNegative
                ActivityDirectionFilter.NEUTRAL -> !event.isPositive && !event.isNegative
            }

            val matchesGroup = criteria.groupId == null || event.groupId == criteria.groupId

            val matchesCategory = criteria.category == null ||
                (event.category != null && event.category.equals(criteria.category, ignoreCase = true))

            val matchesCurrency = criteria.currency == null ||
                (event.currency != null && event.currency.equals(criteria.currency, ignoreCase = true))

            val matchesDateRange = normalizedBounds == null || (
                event.epochDay != null && event.epochDay in normalizedBounds.first..normalizedBounds.second
            )

            val matchesSearch = trimmedQuery.isEmpty() ||
                event.title.lowercase().contains(trimmedQuery) ||
                event.subtitle.lowercase().contains(trimmedQuery) ||
                event.groupName?.lowercase()?.contains(trimmedQuery) == true ||
                event.category?.lowercase()?.contains(trimmedQuery) == true ||
                event.currency?.lowercase()?.contains(trimmedQuery) == true ||
                event.amountText?.lowercase()?.contains(trimmedQuery) == true ||
                event.displayDate.lowercase().contains(trimmedQuery) ||
                event.timestamp.lowercase().contains(trimmedQuery)

            matchesType &&
                matchesDirection &&
                matchesGroup &&
                matchesCategory &&
                matchesCurrency &&
                matchesDateRange &&
                matchesSearch
        }
        if (filteredEvents.isEmpty()) null
        else {
            section.copy(
                events = filteredEvents,
                eventCount = filteredEvents.size,
                countLabel = formatActivitySectionCountLabel(filteredEvents)
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0C0E12)
@Composable
private fun ActivityScreenPreview() {
    AppTheme {
        ActivityScreen(groups = defaultActivityPreviewGroups())
    }
}

private fun defaultActivityPreviewGroups() = listOf(
    GroupDashboardState(
        id = "1",
        groupName = "Wyjazd w Tatry",
        emoji = "🏔️",
        memberCount = 5,
        isActive = true,
        userBalance = 340.50,
        totalGroupExpenses = 2480.00,
        userContributions = 960.00,
        currency = "PLN",
        expenses = listOf(
            GroupExpenseItem(
                id = "a1",
                title = "Zakupy Biedronka",
                paidBy = "Ty",
                amount = "138,00 zł",
                date = "Dzisiaj",
                createdAt = "2026-11-20T10:00:00Z",
                category = "Zakupy",
                userNetCents = 11040L,
                userPaidCents = 13800L,
                userShareCents = 2760L,
                currency = "PLN"
            ),
            GroupExpenseItem(
                id = "a2",
                title = "Domek w Zakopanem",
                paidBy = "Ty",
                amount = "1 200,00 zł",
                date = "Wczoraj",
                createdAt = "2026-11-19T14:00:00Z",
                category = "Nocleg",
                userNetCents = 96000L,
                userPaidCents = 120000L,
                userShareCents = 24000L,
                currency = "PLN"
            ),
            GroupExpenseItem(
                id = "a3",
                title = "Obiad w Karczmie",
                paidBy = "Tomek K.",
                amount = "72,00 zł",
                date = "Wczoraj",
                createdAt = "2026-11-19T12:00:00Z",
                category = "Jedzenie",
                userNetCents = -1440L,
                userPaidCents = 0L,
                userShareCents = 1440L,
                currency = "PLN"
            ),
            GroupExpenseItem(
                id = "a4",
                title = "Karnety narciarskie",
                paidBy = "Ty",
                amount = "620,00 zł",
                date = "12 Października",
                createdAt = "2026-10-12T10:00:00Z",
                category = "Rozrywka",
                userNetCents = 49600L,
                userPaidCents = 62000L,
                userShareCents = 12400L,
                currency = "PLN"
            )
        ),
        balances = listOf(
            MemberBalanceItem("1", "Kasia M.", "KM", "K", "wisi Ci pieniądze", "+185,50 zł", "za paliwo", false, true),
            MemberBalanceItem("2", "Tomek K.", "TK", "T", "Rozliczone", "0,00 zł", "", true, false)
        ),
        settlements = listOf(
            GroupSettlementItem(
                id = "s1",
                fromUserId = "2",
                toUserId = "you",
                fromName = "Tomek K.",
                toName = "Ty",
                amount = "50,00 zł",
                rawAmountCents = 5000L,
                date = "Dzisiaj",
                createdAt = "2026-11-20T09:00:00Z",
                currency = "PLN",
                isReceivedByMe = true
            )
        ),
        members = listOf(
            GroupMemberItem(
                userId = "marta",
                name = "Marta",
                detail = "",
                initials = "M",
                joinedAt = "2026-10-12T08:00:00Z"
            )
        )
    ),
    GroupDashboardState(
        id = "2",
        groupName = "Wynajem mieszkania",
        emoji = "🏠",
        memberCount = 3,
        isActive = true,
        userBalance = -85.00,
        totalGroupExpenses = 1420.00,
        userContributions = 390.00,
        currency = "PLN",
        expenses = listOf(
            GroupExpenseItem(
                id = "b1",
                title = "Czynsz za mieszkanie",
                paidBy = "Ania Z.",
                amount = "950,00 zł",
                date = "Dzisiaj",
                createdAt = "2026-11-20T11:00:00Z",
                category = "Czynsz",
                userNetCents = -31667L,
                userPaidCents = 0L,
                userShareCents = 31667L,
                currency = "PLN"
            ),
            GroupExpenseItem(
                id = "b2",
                title = "Światłowód i prąd",
                paidBy = "Ania Z.",
                amount = "290,00 zł",
                date = "Wczoraj",
                createdAt = "2026-11-19T16:00:00Z",
                category = "Rachunki",
                userNetCents = -9667L,
                userPaidCents = 0L,
                userShareCents = 9667L,
                currency = "PLN"
            )
        ),
        balances = listOf(
            MemberBalanceItem("4", "Ania Z.", "AZ", "A", "wisisz jej pieniądze", "-85,00 zł", "za internet", false, false)
        ),
        settlements = listOf(
            GroupSettlementItem(
                id = "s2",
                fromUserId = "roommate1",
                toUserId = "roommate2",
                fromName = "Michał",
                toName = "Ania Z.",
                amount = "40,00 zł",
                rawAmountCents = 4000L,
                date = "Wczoraj",
                createdAt = "2026-11-19T14:00:00Z",
                currency = "PLN",
                isReceivedByMe = false,
                isPaidByMe = false
            )
        )
    ),
    GroupDashboardState(
        id = "3",
        groupName = "Wyjazd do Rzymu",
        emoji = "🍕",
        memberCount = 4,
        isActive = true,
        userBalance = 45.00,
        totalGroupExpenses = 320.00,
        userContributions = 125.00,
        currency = "EUR",
        expenses = listOf(
            GroupExpenseItem(
                id = "c1",
                title = "Kolacja Trastevere",
                paidBy = "Ty",
                amount = "84,00 €",
                date = "Dzisiaj",
                createdAt = "2026-11-20T13:00:00Z",
                category = "Jedzenie",
                userNetCents = 6300L,
                userPaidCents = 8400L,
                userShareCents = 2100L,
                currency = "EUR"
            ),
            GroupExpenseItem(
                id = "c2",
                title = "Bilety Koloseum",
                paidBy = "Marco",
                amount = "64,00 €",
                date = "Wczoraj",
                createdAt = "2026-11-19T15:00:00Z",
                category = "Bilety",
                userNetCents = -1600L,
                userPaidCents = 0L,
                userShareCents = 1600L,
                currency = "EUR"
            )
        ),
        balances = listOf(
            MemberBalanceItem("5", "Marco", "M", "M", "wisi Ci pieniądze", "+45,00 €", "za kolację", false, true)
        )
    ),
    GroupDashboardState(
        id = "4",
        groupName = "Subskrypcje US",
        emoji = "🎬",
        memberCount = 2,
        isActive = true,
        userBalance = 0.00,
        totalGroupExpenses = 35.00,
        userContributions = 17.50,
        currency = "USD",
        expenses = listOf(
            GroupExpenseItem(
                id = "d1",
                title = "Netflix & Spotify",
                paidBy = "Ty",
                amount = "35,00 $",
                date = "Dzisiaj",
                createdAt = "2026-11-20T08:30:00Z",
                category = "Subskrypcje",
                userNetCents = 1750L,
                userPaidCents = 3500L,
                userShareCents = 1750L,
                currency = "USD"
            )
        )
    )
)
