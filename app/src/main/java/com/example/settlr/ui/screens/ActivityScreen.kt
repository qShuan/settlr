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
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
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
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.currentEpochDay
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.model.formatAmount
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatExpenseDate
import com.example.settlr.data.model.formatMoney
import com.example.settlr.ui.components.SearchInputField
import com.example.settlr.ui.theme.AccentGreen
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AmberAccent
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.AvatarBgDark
import com.example.settlr.ui.theme.Background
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
    SETTLEMENTS("Spłaty / Settle")
}

/**
 * Types of activities and events displayed in the timeline feed.
 */
enum class ActivityEventType {
    EXPENSE_ADDED,
    SETTLEMENT_RECEIVED,
    SETTLEMENT_PAID,
    SETTLEMENT_OBSERVED,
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
    val emoji: String? = null,
    val rawTimestamp: String? = null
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
    val totalAmount: String get() = primaryTotal.totalAmount
    val currency: String get() = primaryTotal.currency
    val percentChange: String? get() = primaryTotal.percentChange
    val isIncreased: Boolean get() = primaryTotal.isIncreased
    val comparedTo: String? get() = primaryTotal.comparedTo
}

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
    // Build timeline sections from group data
    val sections = remember(groups) { buildActivitySections(groups) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(ActivityFilter.ALL) }
    val monthSummary = remember(groups, profileSettings) { computeMonthSummary(profileSettings, groups) }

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
        // Search bar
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
                totals = monthSummary.totals,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item { Spacer(modifier = Modifier.height(18.dp)) }

        // Loading state
        if (isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = AccentGreen,
                        modifier = Modifier.size(36.dp),
                        strokeWidth = 3.dp
                    )
                }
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
                                text = if (searchQuery.isNotEmpty()) "Brak wyników" else "Brak aktywności",
                                color = TextWhite,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (searchQuery.isNotEmpty()) {
                                    "Spróbuj zmienić wyszukiwanie lub filtry"
                                } else when (selectedFilter) {
                                    ActivityFilter.ALL -> "Brak zarejestrowanych zdarzeń w Twoich grupach"
                                    ActivityFilter.EXPENSES -> "Brak zarejestrowanych wydatków"
                                    ActivityFilter.SETTLEMENTS -> "Brak zarejestrowanych spłat lub rozliczeń"
                                },
                                color = TextSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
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
                    ActivityEventCard(
                        event = event,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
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
 * Card displaying total monthly spending and period-over-period percentage change.
 */
@Composable
private fun MonthlySummaryCard(
    monthLabel: String,
    totalAmount: String,
    currency: String,
    percentChange: String?,
    isIncreased: Boolean,
    comparedTo: String?,
    totals: List<MonthCurrencyTotal> = emptyList(),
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

                if (!percentChange.isNullOrBlank() && !comparedTo.isNullOrBlank()) {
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

            if (totals.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Wydatki w innych walutach:",
                    color = TextSecondary,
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
                    totals.drop(1).forEach { other ->
                        val otherSymbol = formatCurrencySymbol(other.currency)
                        val otherChangeColor = if (other.isIncreased) ExpenseRed else AccentGreen
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardInnerBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${other.totalAmount} $otherSymbol",
                                    color = TextWhite,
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
    ActivityEventType.SETTLEMENT_OBSERVED -> Icons.Outlined.Payment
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
    ActivityEventType.SETTLEMENT_OBSERVED -> TextSecondary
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
    ActivityEventType.SETTLEMENT_OBSERVED -> CardInnerBg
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
private val POLISH_MONTH_SHORT = listOf(
    "sty", "lut", "mar", "kwi", "maj", "cze",
    "lip", "sie", "wrz", "paź", "lis", "gru"
)

private val ISO_DATE_TIME_REGEX = Regex(
    "^(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2}))?)?"
)

/**
 * Parses a raw ISO timestamp (e.g. "2026-11-20T10:30:00Z" or "2026-11-20") into epoch milliseconds for chronological sorting.
 */
internal fun parseActivitySortTimestamp(rawTimestamp: String?): Long {
    val trimmed = rawTimestamp?.trim() ?: return 0L
    val match = ISO_DATE_TIME_REGEX.find(trimmed) ?: return 0L
    val (yStr, mStr, dStr) = match.destructured
    val year = yStr.toIntOrNull() ?: return 0L
    val month = mStr.toIntOrNull() ?: return 0L
    val day = dStr.toIntOrNull() ?: return 0L
    if (month !in 1..12 || day !in 1..31) return 0L

    val epochDay = epochDayOf(year, month, day)
    val hour = match.groups[4]?.value?.toIntOrNull() ?: 0
    val min = match.groups[5]?.value?.toIntOrNull() ?: 0
    val sec = match.groups[6]?.value?.toIntOrNull() ?: 0
    return epochDay * 86_400_000L + hour * 3_600_000L + min * 60_000L + sec * 1_000L
}

/**
 * Computes a human-readable date label for an event using raw timestamp or fallback display date.
 */
internal fun computeEventDateLabel(
    rawTimestamp: String?,
    fallbackLabel: String,
    todayEpochDay: Long
): String {
    if (!rawTimestamp.isNullOrBlank()) {
        val formatted = formatExpenseDate(rawTimestamp, todayEpochDay)
        if (formatted.isNotBlank()) {
            return formatted
        }
    }
    return fallbackLabel.ifBlank { "Dzisiaj" }
}

/**
 * Determines whether an expense was paid by the current user based strictly on model data.
 */
internal fun isExpensePaidByUser(
    expense: GroupExpenseItem,
    @Suppress("UNUSED_PARAMETER") group: GroupDashboardState? = null
): Boolean = expense.isPaidByUser || (expense.userPaidCents ?: 0L) > 0L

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
internal fun buildActivitySections(groups: List<GroupDashboardState>): List<ActivitySection> {
    if (groups.isEmpty()) return emptyList()

    val todayEpoch = currentEpochDay()

    data class EventWithSort(
        val event: ActivityEvent,
        val sortTimestamp: Long,
        val dateLabel: String
    )

    val allEvents = mutableListOf<EventWithSort>()

    // Process expenses recorded in each group
    for (group in groups) {
        for (expense in group.expenses) {
            val isPaidByUser = expense.isPaidByUser || (expense.userPaidCents ?: 0L) > 0L
            val (resolvedEmoji, cleanTitle) = resolveExpenseEmojiAndTitle(
                title = expense.title,
                category = expense.category
            )
            val rawTs = expense.createdAt?.takeIf { it.isNotBlank() }
            val dateLabel = computeEventDateLabel(rawTs, expense.date, todayEpoch)
            val sortTs = parseActivitySortTimestamp(rawTs)
            val subtitle = formatExpensePayerSubtitle(
                paidBy = expense.paidBy,
                isPaidByUser = isPaidByUser,
                groupName = group.groupName
            )
            val amountDisplay = resolveEventAmountDisplay(expense, group)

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
                        groupName = group.groupName,
                        timestamp = dateLabel,
                        emoji = resolvedEmoji,
                        rawTimestamp = rawTs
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
            val sortTs = parseActivitySortTimestamp(rawTs)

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
                        groupName = group.groupName,
                        timestamp = dateLabel,
                        emoji = "🤝",
                        rawTimestamp = rawTs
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
                val sortTs = parseActivitySortTimestamp(joinedAt)

                allEvents.add(
                    EventWithSort(
                        event = ActivityEvent(
                            id = "member_join_${group.id}_${member.userId}",
                            type = ActivityEventType.MEMBER_JOINED,
                            title = "Nowy członek grupy: ${member.name}",
                            subtitle = "${group.groupName}$memberCountText",
                            groupName = group.groupName,
                            timestamp = dateLabel,
                            rawTimestamp = joinedAt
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
    calendar: java.util.Calendar = java.util.Calendar.getInstance()
): MonthSummary {
    val year = calendar.get(java.util.Calendar.YEAR)
    val monthIndex = calendar.get(java.util.Calendar.MONTH) // 0..11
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

    val currentMonthPrefix = String.format(java.util.Locale.US, "%04d-%02d", year, monthIndex + 1)
    val prevMonthIndex = if (monthIndex == 0) 11 else monthIndex - 1
    val prevMonthYear = if (monthIndex == 0) year - 1 else year
    val prevMonthPrefix = String.format(java.util.Locale.US, "%04d-%02d", prevMonthYear, prevMonthIndex + 1)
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
                    com.example.settlr.data.model.parseSignedAmountToCents(expense.amount)?.let { Math.abs(it) } ?: 0L
                }
            }

            val rawTs = expense.createdAt?.takeIf { it.isNotBlank() }
            when {
                rawTs != null && rawTs.startsWith(currentMonthPrefix) -> {
                    currentMonthByCurrency[expenseCurrency] =
                        (currentMonthByCurrency[expenseCurrency] ?: 0L) + expenseCostCents
                }
                rawTs != null && rawTs.startsWith(prevMonthPrefix) -> {
                    prevMonthByCurrency[expenseCurrency] =
                        (prevMonthByCurrency[expenseCurrency] ?: 0L) + expenseCostCents
                }
                rawTs == null -> {
                    // Preview or relative date without timestamp: "Dzisiaj", "Wczoraj", etc. count as current month
                    if (expense.date.equals("Dzisiaj", ignoreCase = true) ||
                        expense.date.equals("Wczoraj", ignoreCase = true) ||
                        expense.date.contains("dni temu", ignoreCase = true)
                    ) {
                        currentMonthByCurrency[expenseCurrency] =
                            (currentMonthByCurrency[expenseCurrency] ?: 0L) + expenseCostCents
                    }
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
            val sign = if (pct > 0) "+" else ""
            Triple("$sign$pct%", pct > 0, prevMonthShort)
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
                    event.type == ActivityEventType.SETTLEMENT_RECEIVED ||
                    event.type == ActivityEventType.SETTLEMENT_PAID ||
                    event.type == ActivityEventType.SETTLEMENT_OBSERVED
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.MemberBalanceItem("1", "Kasia M.", "KM", "K", "wisi Ci pieniądze", "+185,50 zł", "za paliwo", false, true),
            com.example.settlr.data.model.MemberBalanceItem("2", "Tomek K.", "TK", "T", "Rozliczone", "0,00 zł", "", true, false)
        ),
        settlements = listOf(
            com.example.settlr.data.model.GroupSettlementItem(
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
            com.example.settlr.data.model.GroupMemberItem(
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.MemberBalanceItem("4", "Ania Z.", "AZ", "A", "wisisz jej pieniądze", "-85,00 zł", "za internet", false, false)
        ),
        settlements = listOf(
            com.example.settlr.data.model.GroupSettlementItem(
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.GroupExpenseItem(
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
            com.example.settlr.data.model.MemberBalanceItem("5", "Marco", "M", "M", "wisi Ci pieniądze", "+45,00 €", "za kolację", false, true)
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
            com.example.settlr.data.model.GroupExpenseItem(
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
