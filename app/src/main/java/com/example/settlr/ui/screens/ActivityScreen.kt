package com.example.settlr.ui.screens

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
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.data.model.DEFAULT_EXPENSE_CATEGORY
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.formatAmount
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.ui.components.SearchInputField
import com.example.settlr.ui.theme.AccentGreen
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AmberAccent
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.AvatarBgDark
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.BtnDark
import com.example.settlr.ui.theme.CardBg
import com.example.settlr.ui.theme.CardInnerBg
import com.example.settlr.ui.theme.ChipBorder
import com.example.settlr.ui.theme.ChipUnselected
import com.example.settlr.ui.theme.CoralRose
import com.example.settlr.ui.theme.DarkBtnText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.SkyAccent
import com.example.settlr.ui.theme.TextMuted
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.theme.TextWhite

/**
 * Filter options for the activity timeline.
 */
private enum class ActivityFilter(val label: String) {
    ALL("Wszystkie"),
    EXPENSES("Wydatki"),
    SETTLEMENTS("Spłaty / Settle"),
    REMINDERS("Przypomnienia")
}

/**
 * Types of activities and events displayed in the timeline feed.
 */
enum class ActivityEventType {
    EXPENSE_ADDED,
    SETTLEMENT_RECEIVED,
    SETTLEMENT_PAID,
    REMINDER,
    MEMBER_JOINED,
    GROUP_HISTORY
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
    val groupName: String? = null,
    val badge: String? = null,
    val badgeColor: Color = SkyAccent,
    val timestamp: String = "",
    val actionLabel: String? = null,
    val emoji: String? = null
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
 * Summary information for a group's overall transaction history.
 */
data class GroupHistoryEntry(
    val groupName: String,
    val subtitle: String,
    val emoji: String = "🏔️"
)

/**
 * Summary metrics for the user's spending during the current month.
 */
data class MonthSummary(
    val monthLabel: String = "Listopad 2026",
    val totalAmount: String = "0,00",
    val currency: String = "PLN",
    val percentChange: String = "0%",
    val isIncreased: Boolean = false,
    val comparedTo: String = "paź",
    val dayRangeIndex: Int = 2
)

/**
 * Main activity and transaction history screen.
 * Displays monthly spending analytics, category filters, and an aggregated chronological timeline.
 */
@Composable
fun ActivityScreen(
    modifier: Modifier = Modifier,
    groups: List<GroupDashboardState> = emptyList(),
    profileSettings: UserProfileSettings? = null,
    isLoading: Boolean = false
) {
    // Build timeline sections and group history entries from group data
    val sections = remember(groups) { buildActivitySections(groups) }
    val groupHistoryEntries = remember(groups) { buildGroupHistoryEntries(groups) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(ActivityFilter.ALL) }
    val monthSummary = remember(groups) { computeMonthSummary(profileSettings, groups) }

    // Filter sections based on search query and active category filter
    val filteredSections = remember(sections, searchQuery, selectedFilter) {
        filterSections(sections, searchQuery, selectedFilter)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Background),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Search bar and export action button
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchInputField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Szukaj wydatku, osoby, grupy...",
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardInnerBg)
                        .clickable { }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = "Eksport",
                            tint = AccentGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Eksport",
                            color = AccentGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Horizontal filter chip list
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActivityFilter.entries.forEach { filter ->
                    FilterChip(
                        label = filter.label,
                        isSelected = selectedFilter == filter,
                        onClick = { selectedFilter = filter }
                    )
                }
            }
        }

        // Monthly spending summary card
        item {
            MonthlySummaryCard(
                monthLabel = monthSummary.monthLabel,
                totalAmount = monthSummary.totalAmount,
                currency = monthSummary.currency,
                percentChange = monthSummary.percentChange,
                isIncreased = monthSummary.isIncreased,
                comparedTo = monthSummary.comparedTo,
                dayRangeIndex = monthSummary.dayRangeIndex,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item { Spacer(modifier = Modifier.height(18.dp)) }

        // Empty state when no events match current search or filters
        if (filteredSections.isEmpty() && searchQuery.isNotEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Brak wyników",
                            color = TextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Spróbuj zmienić wyszukiwanie lub filtry",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else if (filteredSections.isEmpty() && groups.isEmpty()) {
            // Empty state when no groups or transactions exist yet
            item {
                EmptyActivityCard(
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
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
                    ActivityEventCard(
                        event = event,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }

        // Group history cards shown in the default unfiltered view
        if (groupHistoryEntries.isNotEmpty() && searchQuery.isEmpty() && selectedFilter == ActivityFilter.ALL) {
            item { Spacer(modifier = Modifier.height(8.dp)) }
            items(groupHistoryEntries, key = { it.groupName }) { entry ->
                GroupHistoryCard(
                    entry = entry,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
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
    onNotificationsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {}
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Column {
                Text(
                    text = "Aktywność i Historia",
                    color = TextWhite,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Transakcji",
                    color = TextWhite,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        actions = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(BtnDark)
                    .clickable(onClick = onNotificationsClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = "Powiadomienia",
                    tint = TextWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AvatarBgDark)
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
                        color = AccentGreen,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Background)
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
            .background(if (isSelected) AccentGreen else ChipUnselected)
            .then(
                if (!isSelected) Modifier.border(1.dp, ChipBorder, RoundedCornerShape(999.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected) DarkBtnText else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/**
 * Card displaying total monthly spending, period-over-period percentage change, and day interval selector.
 */
@Composable
private fun MonthlySummaryCard(
    monthLabel: String,
    totalAmount: String,
    currency: String,
    percentChange: String,
    isIncreased: Boolean,
    comparedTo: String,
    dayRangeIndex: Int,
    modifier: Modifier = Modifier
) {
    val currencySymbol = formatCurrencySymbol(currency)
    val changeColor = if (isIncreased) ExpenseRed else AccentGreen
    val changeIcon = if (isIncreased) Icons.Default.TrendingUp else Icons.Default.TrendingDown

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "📅", fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = monthLabel,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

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
                            text = "$percentChange vs $comparedTo",
                            color = changeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = totalAmount,
                    color = TextWhite,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = currencySymbol,
                    color = TextWhite,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            Text(
                text = "Twoich łącznych wydatków w tym miesiącu",
                color = TextSecondary,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            DayRangeSelector(selectedIndex = dayRangeIndex)
        }
    }
}

/**
 * Day range selector within the month.
 */
@Composable
private fun DayRangeSelector(selectedIndex: Int) {
    val ranges = listOf("1-5", "6-10", "11-15", "16-20", "21-25", "26+")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ranges.forEachIndexed { index, label ->
            val isSelected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) AccentGreen else CardInnerBg)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isSelected) DarkBtnText else TextMuted,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                )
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
                    .background(TextMuted)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = TextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = countText,
            color = TextSecondary,
            fontSize = 12.sp
        )
    }
}

/**
 * Card for a single timeline event (expense, settlement, reminder, or group join).
 */
@Composable
private fun ActivityEventCard(
    event: ActivityEvent,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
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

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = event.title,
                        color = TextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = event.subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            when {
                event.actionLabel != null -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(AccentGreen.copy(alpha = 0.12f))
                            .clickable { /* TODO */ }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = event.actionLabel,
                                color = AccentGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.Default.ArrowForward,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                event.amountText != null -> {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = event.amountText,
                            color = when {
                                event.isPositive -> AccentGreen
                                event.isNegative -> ExpenseRed
                                else -> TextWhite
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (event.amountSubtext != null) {
                            Text(
                                text = event.amountSubtext,
                                color = when {
                                    event.isPositive -> AccentGreen.copy(alpha = 0.7f)
                                    event.isNegative -> ExpenseRed.copy(alpha = 0.7f)
                                    else -> TextSecondary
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
                            .background(CardInnerBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Card leading to a group's activity and expense history.
 */
@Composable
private fun GroupHistoryCard(
    entry: GroupHistoryEntry,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AccentGreenContainer),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "HISTORIA",
                        color = AccentGreen,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "GRUPY",
                        color = AccentGreen,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    Text(text = entry.emoji, fontSize = 16.sp)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.groupName,
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = entry.subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(BtnDark),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowForward,
                    contentDescription = "Zobacz historię",
                    tint = TextWhite,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * View encouraging the user to add their first expense when no activities are recorded.
 */
@Composable
private fun EmptyActivityCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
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
                    .background(CardInnerBg),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "📋", fontSize = 32.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Brak aktywności",
                color = TextWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Dodaj swój pierwszy wydatek do grupy,\naby zobaczyć tutaj historię transakcji.",
                color = TextSecondary,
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
    ActivityEventType.REMINDER -> Icons.Outlined.Notifications
    ActivityEventType.MEMBER_JOINED -> Icons.Outlined.PersonAdd
    ActivityEventType.GROUP_HISTORY -> Icons.AutoMirrored.Outlined.ReceiptLong
}

/**
 * Determines the tint color for the event icon.
 */
private fun eventIconTint(type: ActivityEventType): Color = when (type) {
    ActivityEventType.EXPENSE_ADDED -> AccentGreen
    ActivityEventType.SETTLEMENT_RECEIVED -> SkyAccent
    ActivityEventType.SETTLEMENT_PAID -> AccentGreen
    ActivityEventType.REMINDER -> AmberAccent
    ActivityEventType.MEMBER_JOINED -> TextSecondary
    ActivityEventType.GROUP_HISTORY -> TextSecondary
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
    ActivityEventType.REMINDER -> AmberAccent.copy(alpha = 0.15f)
    ActivityEventType.MEMBER_JOINED -> AvatarBgDark
    ActivityEventType.GROUP_HISTORY -> CardInnerBg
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
 * Builds timeline sections by chronologically grouping expenses and member join events.
 */
private fun buildActivitySections(groups: List<GroupDashboardState>): List<ActivitySection> {
    if (groups.isEmpty()) return emptyList()

    data class EventWithDate(
        val event: ActivityEvent,
        val dateLabel: String
    )

    val allEvents = mutableListOf<EventWithDate>()

    // Process expenses recorded in each group
    for (group in groups) {
        for (expense in group.expenses) {
            val isPaidByUser = expense.paidBy == "Ty"
            val (resolvedEmoji, cleanTitle) = resolveExpenseEmojiAndTitle(
                title = expense.title,
                category = expense.category
            )
            allEvents.add(
                EventWithDate(
                    event = ActivityEvent(
                        id = "expense_${expense.id}",
                        type = ActivityEventType.EXPENSE_ADDED,
                        title = cleanTitle,
                        subtitle = "${group.groupName} · ${if (isPaidByUser) "Ty opłaciłeś" else "Opłacił: ${expense.paidBy}"}",
                        amountText = if (isPaidByUser) "+${expense.amount}" else "-${expense.amount}",
                        amountSubtext = if (isPaidByUser) "do odebrania" else "Twój dług",
                        isPositive = isPaidByUser,
                        isNegative = !isPaidByUser,
                        groupName = group.groupName,
                        timestamp = expense.date,
                        emoji = resolvedEmoji
                    ),
                    dateLabel = expense.date.ifBlank { "Dzisiaj" }
                )
            )
        }
    }

    // Add entries for new members joining groups
    for (group in groups) {
        for (member in group.members) {
            if (!member.isCurrentUser && !member.joinedAt.isNullOrBlank()) {
                val isFemale = member.name.trim().endsWith("a", ignoreCase = true)
                val verb = if (isFemale) "dołączyła" else "dołączył"
                val memberCountText = if (group.memberCount > 1) " (łącznie: ${group.memberCount} osób)" else ""
                allEvents.add(
                    EventWithDate(
                        event = ActivityEvent(
                            id = "member_join_${group.id}_${member.userId}",
                            type = ActivityEventType.MEMBER_JOINED,
                            title = "${member.name} $verb do grupy",
                            subtitle = "${group.groupName}$memberCountText",
                            groupName = group.groupName,
                            timestamp = member.joinedAt
                        ),
                        dateLabel = member.joinedAt
                    )
                )
            }
        }
    }

    if (allEvents.isEmpty()) return emptyList()

    // Group collected events by date
    val byDate = allEvents.groupBy { it.dateLabel }

    // Build sections with an appropriate label for the transaction or event count
    return byDate.map { (dateLabel, items) ->
        val sectionEvents = items.map { it.event }
        val hasOnlyGroupEvents = sectionEvents.all { it.type == ActivityEventType.MEMBER_JOINED }
        val hasOnlyFinancial = sectionEvents.all {
            it.type == ActivityEventType.EXPENSE_ADDED ||
            it.type == ActivityEventType.SETTLEMENT_RECEIVED ||
            it.type == ActivityEventType.SETTLEMENT_PAID
        }
        val countWord = when {
            hasOnlyGroupEvents -> "Grupa"
            hasOnlyFinancial -> when {
                sectionEvents.size == 1 -> "1 transakcja"
                sectionEvents.size in 2..4 -> "${sectionEvents.size} transakcje"
                else -> "${sectionEvents.size} transakcji"
            }
            else -> when {
                sectionEvents.size == 1 -> "1 zdarzenie"
                sectionEvents.size in 2..4 -> "${sectionEvents.size} zdarzenia"
                else -> "${sectionEvents.size} zdarzeń"
            }
        }
        ActivitySection(
            dateLabel = dateLabel,
            eventCount = sectionEvents.size,
            countLabel = countWord,
            events = sectionEvents
        )
    }
}

/**
 * Prepares summary entries for groups that have recorded expenses.
 */
private fun buildGroupHistoryEntries(groups: List<GroupDashboardState>): List<GroupHistoryEntry> {
    return groups.filter { it.expenses.isNotEmpty() }.map { group ->
        val expenseCount = group.expenses.size
        val settledCount = group.balances.count { it.isSettled }
        GroupHistoryEntry(
            groupName = group.groupName,
            subtitle = "Łącznie $expenseCount wydatków · $settledCount rozliczone",
            emoji = group.emoji
        )
    }
}

/**
 * Calculates total expenses across all groups and prepares monthly summary data.
 */
private fun computeMonthSummary(profileSettings: UserProfileSettings? = null , groups: List<GroupDashboardState>): MonthSummary {
    if (groups.isEmpty()) return MonthSummary()

    val totalExpenses = groups.sumOf { it.totalGroupExpenses }
    var currency = groups.firstOrNull()?.currency ?: "PLN"

    if (profileSettings != null) {
        currency = profileSettings.defaultCurrency;
    }

    val formatted = formatAmount(totalExpenses)

    return MonthSummary(
        monthLabel = "Listopad 2026",
        totalAmount = formatted,
        currency = currency,
        percentChange = "-12%",
        isIncreased = false,
        comparedTo = "paź",
        dayRangeIndex = 2
    )
}

/**
 * Filters timeline entries based on the selected filter and search query.
 */
private fun filterSections(
    sections: List<ActivitySection>,
    query: String,
    filter: ActivityFilter
): List<ActivitySection> {
    val trimmedQuery = query.trim().lowercase()
    return sections.mapNotNull { section ->
        val filteredEvents = section.events.filter { event ->
            val matchesFilter = when (filter) {
                ActivityFilter.ALL -> true
                ActivityFilter.EXPENSES ->
                    event.type == ActivityEventType.EXPENSE_ADDED
                ActivityFilter.SETTLEMENTS ->
                    event.type == ActivityEventType.SETTLEMENT_RECEIVED || event.type == ActivityEventType.SETTLEMENT_PAID
                ActivityFilter.REMINDERS ->
                    event.type == ActivityEventType.REMINDER
            }
            val matchesSearch = trimmedQuery.isEmpty() ||
                event.title.lowercase().contains(trimmedQuery) ||
                event.subtitle.lowercase().contains(trimmedQuery) ||
                event.groupName?.lowercase()?.contains(trimmedQuery) == true ||
                event.amountText?.lowercase()?.contains(trimmedQuery) == true

            matchesFilter && matchesSearch
        }
        if (filteredEvents.isEmpty()) null
        else {
            val countWord = when {
                filteredEvents.size == 1 -> "1 transakcja"
                filteredEvents.size in 2..4 -> "${filteredEvents.size} transakcje"
                else -> "${filteredEvents.size} transakcji"
            }
            section.copy(
                events = filteredEvents,
                eventCount = filteredEvents.size,
                countLabel = countWord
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
            com.example.settlr.data.model.GroupExpenseItem("a1", "Zakupy Biedronka", "Ty", "138,00 zł", "Dzisiaj", "Zakupy"),
            com.example.settlr.data.model.GroupExpenseItem("a2", "Domek w Zakopanem", "Ty", "1 200,00 zł", "Wczoraj", "Nocleg"),
            com.example.settlr.data.model.GroupExpenseItem("a3", "Obiad w Karczmie", "Tomek K.", "72,00 zł", "Wczoraj", "Jedzenie"),
            com.example.settlr.data.model.GroupExpenseItem("a4", "Karnety narciarskie", "Ty", "620,00 zł", "12 Października", "Rozrywka")
        ),
        balances = listOf(
            com.example.settlr.data.model.MemberBalanceItem("1", "Kasia M.", "KM", "K", "wisi Ci pieniądze", "+185,50 zł", "za paliwo", false, true),
            com.example.settlr.data.model.MemberBalanceItem("2", "Tomek K.", "TK", "T", "Rozliczone", "0,00 zł", "", true, false)
        ),
        members = listOf(
            com.example.settlr.data.model.GroupMemberItem(
                userId = "marta",
                name = "Marta",
                detail = "",
                initials = "M",
                joinedAt = "12 Października"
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
            com.example.settlr.data.model.GroupExpenseItem("b1", "Czynsz za mieszkanie", "Ania Z.", "950,00 zł", "Dzisiaj", "Czynsz"),
            com.example.settlr.data.model.GroupExpenseItem("b2", "Światłowód i prąd", "Ania Z.", "290,00 zł", "Wczoraj", "Rachunki")
        ),
        balances = listOf(
            com.example.settlr.data.model.MemberBalanceItem("4", "Ania Z.", "AZ", "A", "wisisz jej pieniądze", "-85,00 zł", "za internet", false, false)
        )
    )
)
