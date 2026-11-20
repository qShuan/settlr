package com.example.settlr.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.ui.screens.ActivityDirectionFilter
import com.example.settlr.ui.screens.ActivityFilter
import com.example.settlr.ui.screens.ActivityFilterCriteria
import com.example.settlr.ui.screens.civilDateFromEpochDay
import com.example.settlr.ui.screens.formatDateRangeLabel
import com.example.settlr.ui.theme.AccentGreen
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.BtnDark
import com.example.settlr.ui.theme.CardBg
import com.example.settlr.ui.theme.CardInnerBg
import com.example.settlr.ui.theme.ChipBorder
import com.example.settlr.ui.theme.ChipUnselected
import com.example.settlr.ui.theme.DarkBtnText
import com.example.settlr.ui.theme.TextMuted
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.theme.TextWhite

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * Interactive Material 3 calendar date range picker styled to match Settlr's dark theme.
 * Supports picking a single day or a multi-day range, quick presets, and clearing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityDateRangePickerDialog(
    initialStartEpochDay: Long?,
    initialEndEpochDay: Long?,
    todayEpochDay: Long,
    onDismiss: () -> Unit,
    onConfirm: (startEpochDay: Long?, endEpochDay: Long?) -> Unit
) {
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartEpochDay?.times(MILLIS_PER_DAY),
        initialSelectedEndDateMillis = initialEndEpochDay?.times(MILLIS_PER_DAY)
    )

    val (todayYear, todayMonth, _) = civilDateFromEpochDay(todayEpochDay)
    val startOfMonthEpochDay = epochDayOf(todayYear, todayMonth, 1)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        colors = DatePickerDefaults.colors(
            containerColor = CardBg
        ),
        confirmButton = {
            TextButton(
                onClick = {
                    val startDay = pickerState.selectedStartDateMillis?.let { Math.floorDiv(it, MILLIS_PER_DAY) }
                    val endDay = pickerState.selectedEndDateMillis?.let { Math.floorDiv(it, MILLIS_PER_DAY) } ?: startDay
                    onConfirm(startDay, endDay)
                }
            ) {
                Text(
                    text = "Zastosuj",
                    color = AccentGreen,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pickerState.selectedStartDateMillis != null || initialStartEpochDay != null) {
                    TextButton(
                        onClick = { onConfirm(null, null) }
                    ) {
                        Text(
                            text = "Wyczyść",
                            color = TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Anuluj",
                        color = TextSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Quick date presets row above calendar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DatePresetChip(label = "Dzisiaj") {
                    pickerState.setSelection(
                        startDateMillis = todayEpochDay * MILLIS_PER_DAY,
                        endDateMillis = todayEpochDay * MILLIS_PER_DAY
                    )
                }
                DatePresetChip(label = "Ostatnie 7 dni") {
                    pickerState.setSelection(
                        startDateMillis = (todayEpochDay - 6L) * MILLIS_PER_DAY,
                        endDateMillis = todayEpochDay * MILLIS_PER_DAY
                    )
                }
                DatePresetChip(label = "Ostatnie 30 dni") {
                    pickerState.setSelection(
                        startDateMillis = (todayEpochDay - 29L) * MILLIS_PER_DAY,
                        endDateMillis = todayEpochDay * MILLIS_PER_DAY
                    )
                }
                DatePresetChip(label = "Ten miesiąc") {
                    pickerState.setSelection(
                        startDateMillis = startOfMonthEpochDay * MILLIS_PER_DAY,
                        endDateMillis = todayEpochDay * MILLIS_PER_DAY
                    )
                }
            }

            HorizontalDivider(color = ChipBorder)

            DateRangePicker(
                state = pickerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp),
                showModeToggle = true,
                title = {
                    Text(
                        text = "Wybierz zakres dat",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp)
                    )
                },
                headline = {
                    val startDay = pickerState.selectedStartDateMillis?.let { Math.floorDiv(it, MILLIS_PER_DAY) }
                    val endDay = pickerState.selectedEndDateMillis?.let { Math.floorDiv(it, MILLIS_PER_DAY) }
                    Text(
                        text = formatDateRangeLabel(startDay, endDay).ifBlank { "Data początkowa – końcowa" },
                        color = TextWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                    )
                },
                colors = DatePickerDefaults.colors(
                    containerColor = CardBg,
                    titleContentColor = TextSecondary,
                    headlineContentColor = TextWhite,
                    weekdayContentColor = TextSecondary,
                    subheadContentColor = TextSecondary,
                    navigationContentColor = TextWhite,
                    yearContentColor = TextWhite,
                    currentYearContentColor = AccentGreen,
                    selectedYearContentColor = DarkBtnText,
                    selectedYearContainerColor = AccentGreen,
                    dayContentColor = TextWhite,
                    disabledDayContentColor = TextMuted,
                    selectedDayContentColor = DarkBtnText,
                    selectedDayContainerColor = AccentGreen,
                    dayInSelectionRangeContentColor = TextWhite,
                    dayInSelectionRangeContainerColor = AccentGreenContainer,
                    todayContentColor = AccentGreen,
                    todayDateBorderColor = AccentGreen
                )
            )
        }
    }
}

@Composable
private fun DatePresetChip(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(CardInnerBg)
            .border(1.dp, ChipBorder, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = TextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Full-featured filter bottom sheet for the Activity screen:
 * filters by type, balance direction, date range (with calendar launch), group, category, and currency.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ActivityFiltersBottomSheet(
    criteria: ActivityFilterCriteria,
    groups: List<GroupDashboardState>,
    availableCategories: List<String>,
    availableCurrencies: List<String>,
    todayEpochDay: Long,
    matchedCount: Int,
    onCriteriaChange: (ActivityFilterCriteria) -> Unit,
    onOpenCalendarClick: () -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (todayYear, todayMonth, _) = civilDateFromEpochDay(todayEpochDay)
    val startOfMonthEpochDay = epochDayOf(todayYear, todayMonth, 1)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardBg,
        contentColor = TextWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filtruj aktywność",
                    color = TextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (criteria.hasActiveFilters) {
                    Text(
                        text = "Wyczyść wszystko",
                        color = AccentGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetAll)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. Event type
                FilterSectionBlock(title = "Rodzaj zdarzenia") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActivityFilter.entries.forEach { typeFilter ->
                            SheetFilterPill(
                                label = typeFilter.label,
                                isSelected = criteria.typeFilter == typeFilter,
                                onClick = { onCriteriaChange(criteria.copy(typeFilter = typeFilter)) }
                            )
                        }
                    }
                }

                // 2. Balance impact / direction
                FilterSectionBlock(title = "Wpływ na saldo") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActivityDirectionFilter.entries.forEach { dir ->
                            SheetFilterPill(
                                label = dir.label,
                                isSelected = criteria.directionFilter == dir,
                                onClick = { onCriteriaChange(criteria.copy(directionFilter = dir)) }
                            )
                        }
                    }
                }

                // 3. Date range + interactive calendar trigger
                FilterSectionBlock(title = "Zakres dat") {
                    val activeRangeLabel = formatDateRangeLabel(
                        criteria.startEpochDay,
                        criteria.endEpochDay
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (activeRangeLabel.isNotBlank()) AccentGreenContainer else CardInnerBg)
                            .border(
                                1.dp,
                                if (activeRangeLabel.isNotBlank()) AccentGreen else ChipBorder,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable(onClick = onOpenCalendarClick)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DateRange,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = activeRangeLabel.ifBlank { "Otwórz kalendarz i wybierz zakres dni" },
                                color = if (activeRangeLabel.isNotBlank()) AccentGreen else TextWhite,
                                fontSize = 13.sp,
                                fontWeight = if (activeRangeLabel.isNotBlank()) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeRangeLabel.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Wyczyść zakres dat",
                                tint = AccentGreen,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        onCriteriaChange(criteria.copy(startEpochDay = null, endEpochDay = null))
                                    }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SheetFilterPill(
                            label = "Cały okres",
                            isSelected = criteria.startEpochDay == null && criteria.endEpochDay == null,
                            onClick = { onCriteriaChange(criteria.copy(startEpochDay = null, endEpochDay = null)) }
                        )
                        SheetFilterPill(
                            label = "Dzisiaj",
                            isSelected = criteria.startEpochDay == todayEpochDay && criteria.endEpochDay == todayEpochDay,
                            onClick = { onCriteriaChange(criteria.copy(startEpochDay = todayEpochDay, endEpochDay = todayEpochDay)) }
                        )
                        SheetFilterPill(
                            label = "Ostatnie 7 dni",
                            isSelected = criteria.startEpochDay == todayEpochDay - 6L && criteria.endEpochDay == todayEpochDay,
                            onClick = { onCriteriaChange(criteria.copy(startEpochDay = todayEpochDay - 6L, endEpochDay = todayEpochDay)) }
                        )
                        SheetFilterPill(
                            label = "Ostatnie 30 dni",
                            isSelected = criteria.startEpochDay == todayEpochDay - 29L && criteria.endEpochDay == todayEpochDay,
                            onClick = { onCriteriaChange(criteria.copy(startEpochDay = todayEpochDay - 29L, endEpochDay = todayEpochDay)) }
                        )
                        SheetFilterPill(
                            label = "Ten miesiąc",
                            isSelected = criteria.startEpochDay == startOfMonthEpochDay && criteria.endEpochDay == todayEpochDay,
                            onClick = { onCriteriaChange(criteria.copy(startEpochDay = startOfMonthEpochDay, endEpochDay = todayEpochDay)) }
                        )
                    }
                }

                // 4. Groups filter
                if (groups.isNotEmpty()) {
                    FilterSectionBlock(title = "Grupa") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SheetFilterPill(
                                label = "Wszystkie grupy",
                                isSelected = criteria.groupId == null,
                                onClick = { onCriteriaChange(criteria.copy(groupId = null)) }
                            )
                            groups.forEach { group ->
                                SheetFilterPill(
                                    label = "${group.emoji} ${group.groupName}",
                                    isSelected = criteria.groupId == group.id,
                                    onClick = {
                                        val next = if (criteria.groupId == group.id) null else group.id
                                        onCriteriaChange(criteria.copy(groupId = next))
                                    }
                                )
                            }
                        }
                    }
                }

                // 5. Categories filter
                if (availableCategories.isNotEmpty()) {
                    FilterSectionBlock(title = "Kategoria wydatku") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SheetFilterPill(
                                label = "Wszystkie kategorie",
                                isSelected = criteria.category == null,
                                onClick = { onCriteriaChange(criteria.copy(category = null)) }
                            )
                            availableCategories.forEach { category ->
                                val emoji = categoryEmoji(category)
                                val pillLabel = if (emoji.isNotBlank()) "$emoji $category" else category
                                SheetFilterPill(
                                    label = pillLabel,
                                    isSelected = criteria.category.equals(category, ignoreCase = true),
                                    onClick = {
                                        val next = if (criteria.category.equals(category, ignoreCase = true)) null else category
                                        onCriteriaChange(criteria.copy(category = next))
                                    }
                                )
                            }
                        }
                    }
                }

                // 6. Currency filter
                if (availableCurrencies.size > 1) {
                    FilterSectionBlock(title = "Waluta") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SheetFilterPill(
                                label = "Wszystkie",
                                isSelected = criteria.currency == null,
                                onClick = { onCriteriaChange(criteria.copy(currency = null)) }
                            )
                            availableCurrencies.forEach { currency ->
                                SheetFilterPill(
                                    label = currency,
                                    isSelected = criteria.currency.equals(currency, ignoreCase = true),
                                    onClick = {
                                        val next = if (criteria.currency.equals(currency, ignoreCase = true)) null else currency
                                        onCriteriaChange(criteria.copy(currency = next))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Footer buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onResetAll,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BtnDark,
                        contentColor = TextWhite
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(
                        text = "Resetuj",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentGreen,
                        contentColor = DarkBtnText
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .height(48.dp)
                ) {
                    Text(
                        text = "Pokaż wyniki ($matchedCount)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterSectionBlock(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun SheetFilterPill(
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
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected) DarkBtnText else TextWhite,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
