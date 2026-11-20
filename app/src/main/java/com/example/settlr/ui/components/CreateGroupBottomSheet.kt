package com.example.settlr.ui.components

import com.example.settlr.data.model.GROUP_EMOJI_OPTIONS
import com.example.settlr.data.model.CURRENCY_CODES
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.Border
import com.example.settlr.ui.theme.ChipBorder
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface

private val SheetBackground = SurfaceContainer
private val InputBg = SurfaceContainerHigh
private val InputBorder = Border
private val ErrorRed = ExpenseRed

private val EMOJI_OPTIONS = GROUP_EMOJI_OPTIONS
private val CURRENCY_OPTIONS = CURRENCY_CODES

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupBottomSheet(
    isCreating: Boolean,
    initialCurrency: String = CURRENCY_OPTIONS.first(),
    onDismissRequest: () -> Unit,
    onCreateGroup: (name: String, description: String?, emoji: String, currency: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SheetBackground,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ChipBorder)
                )
            }
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        CreateGroupSheetContent(
            isCreating = isCreating,
            initialCurrency = initialCurrency,
            onCloseClick = onDismissRequest,
            onCreateGroup = onCreateGroup
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateGroupSheetContent(
    isCreating: Boolean,
    initialCurrency: String,
    onCloseClick: () -> Unit,
    onCreateGroup: (name: String, description: String?, emoji: String, currency: String) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var groupDescription by remember { mutableStateOf("") }
    var selectedEmoji by remember { mutableStateOf(EMOJI_OPTIONS.first()) }
    var selectedCurrency by remember(initialCurrency) {
        mutableStateOf(if (initialCurrency in CURRENCY_OPTIONS) initialCurrency else CURRENCY_OPTIONS.first())
    }
    var nameError by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    // Absorbs upward overscroll deltas when at top, preventing bottom sheet oscillation/jumping
    val preventJitterConnection = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // If user drags up and scroll is already at the top, consume delta to prevent sheet jitter
                return if (available.y < 0f && scrollState.value == 0) {
                    Offset(0f, available.y)
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // Absorb any leftover upward delta
                return if (available.y < 0f) {
                    Offset(0f, available.y)
                } else {
                    Offset.Zero
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .nestedScroll(preventJitterConnection)
            .verticalScroll(scrollState)
            .navigationBarsPadding()
            .padding(bottom = 24.dp)
    ) {
        // Title + Close button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Nowa grupa rozliczeniowa",
                    color = OnSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Wprowadź nazwę i wybierz ikonę",
                    color = OnSurfaceVariant,
                    fontSize = 13.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SurfaceContainerHighest)
                    .clickable(onClick = onCloseClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Zamknij",
                    tint = OnSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Emoji picker section
        Text(
            text = "IKONA GRUPY",
            color = OnSurfaceMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EMOJI_OPTIONS.chunked(4).forEach { rowEmojis ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowEmojis.forEach { emoji ->
                        val isSelected = emoji == selectedEmoji
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) AccentGreenContainer else SurfaceContainerHigh)
                                .then(
                                    if (isSelected) Modifier.border(
                                        1.5.dp,
                                        ElectricEmerald,
                                        RoundedCornerShape(14.dp)
                                    )
                                    else Modifier
                                )
                                .clickable { selectedEmoji = emoji },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 24.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Group name input
        Text(
            text = "NAZWA GRUPY",
            color = OnSurfaceMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(InputBg)
                .border(
                    1.dp,
                    if (nameError) ErrorRed else InputBorder,
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = groupName,
                onValueChange = {
                    groupName = it
                    if (nameError && it.isNotBlank()) nameError = false
                },
                textStyle = TextStyle(color = OnSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(ElectricEmerald),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { innerTextField ->
                    if (groupName.isEmpty()) {
                        Text(
                            text = "np. Wyjazd w Tatry, Mieszkanie",
                            color = OnSurfaceMuted,
                            fontSize = 15.sp
                        )
                    }
                    innerTextField()
                }
            )
        }

        if (nameError) {
            Text(
                text = "Nazwa grupy jest wymagana",
                color = ErrorRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 20.dp, top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Group description input (optional)
        Text(
            text = "OPIS (OPCJONALNIE)",
            color = OnSurfaceMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(InputBg)
                .border(1.dp, InputBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = groupDescription,
                onValueChange = { groupDescription = it },
                textStyle = TextStyle(color = OnSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(ElectricEmerald),
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { innerTextField ->
                    if (groupDescription.isEmpty()) {
                        Text(
                            text = "np. Wydatki na domek, karnety i jedzenie",
                            color = OnSurfaceMuted,
                            fontSize = 15.sp
                        )
                    }
                    innerTextField()
                }
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Currency selector
        Text(
            text = "WALUTA",
            color = OnSurfaceMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CURRENCY_OPTIONS.forEach { currency ->
                val isSelected = currency == selectedCurrency
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) AccentGreenContainer else SurfaceContainerHigh)
                        .then(
                            if (isSelected) Modifier.border(
                                1.5.dp,
                                ElectricEmerald,
                                RoundedCornerShape(12.dp)
                            )
                            else Modifier
                        )
                        .clickable { selectedCurrency = currency }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = currency,
                        color = if (isSelected) ElectricEmerald else OnSurfaceVariant,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Create button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (isCreating) ElectricEmerald.copy(alpha = 0.6f) else ElectricEmerald)
                .clickable(enabled = !isCreating) {
                    if (groupName.isBlank()) {
                        nameError = true
                    } else {
                        onCreateGroup(
                            groupName,
                            groupDescription.trim(),
                            selectedEmoji,
                            selectedCurrency
                        )
                    }
                }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isCreating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = DarkButtonText,
                    strokeWidth = 2.5.dp
                )
            } else {
                Text(
                    text = "Utwórz grupę",
                    color = DarkButtonText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
