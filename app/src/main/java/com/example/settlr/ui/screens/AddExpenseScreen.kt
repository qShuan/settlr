package com.example.settlr.ui.screens

import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import com.example.settlr.data.model.currentEpochDay
import com.example.settlr.data.model.formatExpenseDate
import com.example.settlr.data.model.isoDateOfEpochDay
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.runtime.remember
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.settlr.data.model.EXPENSE_CATEGORIES
import com.example.settlr.data.model.ExpenseShare
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.categoryEmoji
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.parseAmountToCents
import com.example.settlr.ui.theme.AmberAccent
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.MintText
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.viewmodels.AddExpenseUiState
import com.example.settlr.ui.viewmodels.AddExpenseViewModel
import com.example.settlr.ui.viewmodels.ParticipantInput
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.settlr.ui.components.GlowCard
import com.example.settlr.ui.components.SectionCard
import com.example.settlr.ui.components.SectionHeader
import com.example.settlr.ui.components.SectionLabel
import com.example.settlr.ui.components.primaryButtonColor
import com.example.settlr.ui.theme.MaxFormWidth
import com.example.settlr.ui.theme.MemberAvatarYou
import com.example.settlr.ui.theme.WindowHeight
import com.example.settlr.ui.theme.WindowWidth
import com.example.settlr.ui.theme.adaptiveContentWidth
import com.example.settlr.ui.theme.currentWindowHeight
import com.example.settlr.ui.theme.currentWindowWidth

private val TileShape = RoundedCornerShape(16.dp)
private val MintTint = MintText.copy(alpha = 0.10f)

/** Every user action of the add-expense form; kept together so the screen stays stateless and previewable. */
data class AddExpenseActions(
    val onClose: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onExpenseDateChange: (epochDay: Long) -> Unit = {},
    val onCategorySelected: (String) -> Unit = {},
    val onPayerSelected: (String) -> Unit = {},
    val onMultiplePayersToggled: () -> Unit = {},
    val onPayerToggled: (String) -> Unit = {},
    val onPayerAmountChange: (userId: String, value: String) -> Unit = { _, _ -> },
    val onSplitMethodSelected: (SplitMethod) -> Unit = {},
    val onParticipantToggled: (String) -> Unit = {},
    val onShareInputChange: (method: SplitMethod, userId: String, value: String) -> Unit = { _, _, _ -> },
    val onItemAdded: () -> Unit = {},
    val onItemRemoved: (key: Int) -> Unit = {},
    val onItemNameChange: (key: Int, value: String) -> Unit = { _, _ -> },
    val onItemAmountChange: (key: Int, value: String) -> Unit = { _, _ -> },
    val onItemParticipantToggled: (key: Int, userId: String) -> Unit = { _, _ -> },
    val onSaveAsGroupDefaultToggled: () -> Unit = {},
    val onSubmit: () -> Unit = {}
)

/**
 * Add-expense flow for [group]: owns the [AddExpenseViewModel], reports errors as toasts
 * and calls [onSaved] once the expense is stored.
 */
@Composable
fun AddExpenseRoute(
    group: GroupDashboardState,
    userInitials: String,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    editingExpense: GroupExpenseItem? = null,
    viewModel: AddExpenseViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()

    // Start a fresh form only when the screen opens, not when rotation or a window resize
    // recreates it (the view model still holds what the user typed). After process death the
    // flag is restored but the view model is new, hence the group check.
    var started by rememberSaveable(group.id, editingExpense?.id) { mutableStateOf(false) }
    LaunchedEffect(group.id, editingExpense?.id) {
        val current = viewModel.uiState.value
        if (!started || current.group?.id != group.id || current.editingExpenseId != editingExpense?.id) {
            if (editingExpense != null) {
                viewModel.startEdit(group = group, expense = editingExpense)
            } else {
                viewModel.start(
                    group = group,
                    excludedMemberIds = com.example.settlr.data.local.GroupMemberPreferences.getExcludedMemberIds(context, group.id)
                )
            }
            started = true
        }
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearError()
        }
    }

    LaunchedEffect(state.isSaved) {
        if (state.isSaved) {
            viewModel.consumeSaved()
            onSaved()
        }
    }

    val actions = remember(viewModel, onClose) {
        AddExpenseActions(
            onClose = onClose,
            onTitleChange = viewModel::onTitleChange,
            onAmountChange = viewModel::onAmountChange,
            onDescriptionChange = viewModel::onDescriptionChange,
            onExpenseDateChange = viewModel::onExpenseDateChange,
            onCategorySelected = viewModel::onCategorySelected,
            onPayerSelected = viewModel::onPayerSelected,
            onMultiplePayersToggled = viewModel::onMultiplePayersToggled,
            onPayerToggled = viewModel::onPayerToggled,
            onPayerAmountChange = viewModel::onPayerAmountChange,
            onSplitMethodSelected = viewModel::onSplitMethodSelected,
            onParticipantToggled = viewModel::onParticipantToggled,
            onShareInputChange = { method, userId, value ->
                when (method) {
                    SplitMethod.EXACT -> viewModel.onExactAmountChange(userId, value)
                    SplitMethod.PERCENT -> viewModel.onPercentChange(userId, value)
                    SplitMethod.SHARES -> viewModel.onWeightChange(userId, value)
                    SplitMethod.ADJUSTMENT -> viewModel.onAdjustmentChange(userId, value)
                    SplitMethod.EQUAL, SplitMethod.ITEMIZED -> Unit
                }
            },
            onItemAdded = viewModel::onItemAdded,
            onItemRemoved = viewModel::onItemRemoved,
            onItemNameChange = viewModel::onItemNameChange,
            onItemAmountChange = viewModel::onItemAmountChange,
            onItemParticipantToggled = viewModel::onItemParticipantToggled,
            onSaveAsGroupDefaultToggled = viewModel::onSaveAsGroupDefaultToggled,
            onSubmit = viewModel::submit
        )
    }

    AddExpenseScreen(state = state, userInitials = userInitials, actions = actions)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseScreen(
    state: AddExpenseUiState,
    userInitials: String,
    actions: AddExpenseActions,
    modifier: Modifier = Modifier
) {
    val currency = state.group?.currency ?: "PLN"
    val amountCents = parseAmountToCents(state.amountText)?.takeIf { it > 0 && state.amountError == null }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SurfaceBase,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.editingExpenseId != null) "Edytuj wydatek" else "Dodaj wydatek",
                        color = OnSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                },
                navigationIcon = {
                    IconButton(onClick = actions.onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć", tint = OnSurface)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceBase)
            )
        },
        bottomBar = {
            SubmitButton(
                amountText = amountCents?.let { formatMoney(it, currency) },
                isSaving = state.isSaving,
                isEnabled = state.canSubmit,
                title = if (state.editingExpenseId != null) "Zapisz zmiany" else "Zatwierdź wydatek",
                onClick = actions.onSubmit,
                // edge-to-edge: adjustResize alone doesn't move the bar, so lift it above the keyboard
                modifier = Modifier
                    .navigationBarsPadding()
                    .imePadding()
                    .adaptiveContentWidth(MaxFormWidth)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    ) { padding ->
        val groupLabel: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GroupLabel(groupName = state.group?.groupName.orEmpty())
                state.editWarning?.let { EditWarning(text = it, isBlocking = state.isEditBlocked) }
            }
        }
        val amountCard: @Composable () -> Unit = {
            AmountCard(
                amountText = state.amountText,
                currency = currency,
                amountError = state.amountError,
                splitSummary = splitSummary(state.splitMethod, state.participants.count { it.isSelected }),
                onAmountChange = actions.onAmountChange
            )
        }
        val titleCard: @Composable () -> Unit = {
            TitleAndCategoryCard(
                title = state.title,
                category = state.category,
                onTitleChange = actions.onTitleChange,
                onCategorySelected = actions.onCategorySelected
            )
        }
        val dateCard: @Composable () -> Unit = {
            DateCard(epochDay = state.expenseEpochDay, onDateChange = actions.onExpenseDateChange)
        }
        val payerCard: @Composable () -> Unit = { PayerCard(state = state, currency = currency, actions = actions) }
        val splitCard: @Composable () -> Unit = {
            SplitCard(state = state, currency = currency, amountCents = amountCents, actions = actions)
        }
        val noteCard: @Composable () -> Unit = {
            NoteCard(description = state.description, onDescriptionChange = actions.onDescriptionChange)
        }

        if (currentWindowWidth() == WindowWidth.Expanded) {
            // Tablets and landscape phones: what the expense is on the left, how it is split on the right
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                FormPane(Modifier.weight(1f), listOf(groupLabel, amountCard, titleCard, dateCard, payerCard, noteCard))
                FormPane(Modifier.weight(1f), listOf(splitCard))
            }
        } else {
            FormPane(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .adaptiveContentWidth(MaxFormWidth),
                sections = listOf(groupLabel, amountCard, titleCard, dateCard, payerCard, splitCard, noteCard)
            )
        }
    }
}

@Composable
private fun FormPane(modifier: Modifier, sections: List<@Composable () -> Unit>) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        items(sections.size) { index -> sections[index]() }
    }
}

/** Which group the expense goes to; saving happens with the pinned button at the bottom. */
@Composable
private fun GroupLabel(groupName: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Groups, contentDescription = null, tint = MintText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = groupName,
            color = OnSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Lasting notice in edit mode (a toast would vanish before it is read). */
@Composable
private fun EditWarning(text: String, isBlocking: Boolean) {
    val accent = if (isBlocking) ExpenseRed else AmberAccent
    Text(
        text = text,
        color = OnSurface,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    )
}

@Composable
private fun AmountCard(
    amountText: String,
    currency: String,
    amountError: String?,
    splitSummary: String,
    onAmountChange: (String) -> Unit
) {
    GlowCard(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "KWOTA TRANSAKCJI",
            color = OnSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            BasicTextField(
                value = amountText,
                onValueChange = onAmountChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(
                    color = MintText,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(MintText),
                modifier = Modifier
                    .width(IntrinsicSize.Min)
                    .widthIn(min = 96.dp, max = 224.dp)
                    .semantics { contentDescription = "Kwota transakcji" },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.Center) {
                        if (amountText.isEmpty()) {
                            Text(
                                "0,00",
                                color = MintText.copy(alpha = 0.35f),
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-1).sp
                            )
                        }
                        inner()
                    }
                }
            )
            Spacer(Modifier.width(8.dp))
            Text(
                currency,
                color = MintText.copy(alpha = 0.7f),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        if (amountError != null) {
            Text(amountError, color = ExpenseRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        } else {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(SurfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Group, contentDescription = null, tint = OnSurfaceVariant, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    splitSummary,
                    color = OnSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.44.sp
                )
            }
        }
    }
}

@Composable
private fun TitleAndCategoryCard(
    title: String,
    category: String,
    onTitleChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit
) {
    SectionCard(verticalSpacing = 12.dp) {
        Column {
            SectionLabel("OPIS WYDATKU")
            Spacer(Modifier.height(8.dp))
            InputRow(
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                value = title,
                placeholder = "Np. Zakupy spożywcze",
                onValueChange = onTitleChange,
                contentDescription = "Opis wydatku"
            )
        }
        Column {
            Text(
                "Kategoria",
                color = OnSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.44.sp,
                modifier = Modifier.padding(start = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EXPENSE_CATEGORIES) { item ->
                    val selected = item == category
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) MintText.copy(alpha = 0.15f) else SurfaceContainerHigh)
                            .clickable(role = Role.RadioButton) { onCategorySelected(item) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(categoryEmoji(item), fontSize = 15.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            item,
                            color = if (selected) MintText else OnSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.24.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PayerCard(state: AddExpenseUiState, currency: String, actions: AddExpenseActions) {
    SectionCard(verticalSpacing = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionHeader(icon = Icons.Outlined.AccountBalanceWallet, title = "Kto zapłacił?")
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Switch, onClick = actions.onMultiplePayersToggled)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (state.isMultiPayer) "Zmień na: Jedna osoba" else "Zmień na: Kilka osób",
                    color = MintText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.24.sp
                )
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.CallSplit, contentDescription = null, tint = MintText, modifier = Modifier.size(14.dp))
            }
        }
        if (state.isLoadingMembers) {
            LoadingRow()
            return@SectionCard
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 4.dp)
        ) {
            items(state.participants, key = { it.userId }) { person ->
                val selected = if (state.isMultiPayer) person.isPayer else person.userId == state.payerId
                PayerTile(
                    person = person,
                    selected = selected,
                    role = if (state.isMultiPayer) Role.Checkbox else Role.RadioButton,
                    onClick = {
                        if (state.isMultiPayer) actions.onPayerToggled(person.userId) else actions.onPayerSelected(person.userId)
                    }
                )
            }
        }
        if (state.isMultiPayer) {
            val payers = state.participants.filter { it.isPayer }
            if (payers.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    payers.forEach { person ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TileShape)
                                .background(SurfaceContainerHigh)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InitialsAvatar(person.initials, size = 32)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                person.name,
                                color = OnSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ShareInput(
                                value = person.paidAmount,
                                suffix = formatCurrencySymbol(currency),
                                contentDescription = "Wpłata: ${person.name}",
                                onValueChange = { actions.onPayerAmountChange(person.userId, it) }
                            )
                        }
                    }
                }
            } else if (payers.size == 1 && state.payerPreview.isNotEmpty()) {
                HintText("${payers.single().name} płaci całą kwotę. Zaznacz kolejne osoby, aby podzielić wpłatę.")
            }
            state.payerError?.let { ErrorText(it) }
        }
    }
}

@Composable
private fun PayerTile(person: ParticipantInput, selected: Boolean, role: Role, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(TileShape)
            .background(if (selected) MintTint else SurfaceContainerHigh)
            .clickable(role = role, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .widthIn(min = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            InitialsAvatar(person.initials, size = 48, highlighted = selected)
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(ElectricEmerald),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = DarkButtonText, modifier = Modifier.size(12.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            person.name,
            color = if (selected) MintText else OnSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.44.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 72.dp)
        )
    }
}

@Composable
private fun SplitCard(
    state: AddExpenseUiState,
    currency: String,
    amountCents: Long?,
    actions: AddExpenseActions
) {
    val shares: Map<String, ExpenseShare> = state.preview.associateBy { it.userId }
    val perPerson = state.preview.takeIf { state.splitMethod == SplitMethod.EQUAL && it.isNotEmpty() }
        ?.let { formatMoney(it.minOf { share -> share.amountCents }, currency) }

    SectionCard(verticalSpacing = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionHeader(icon = Icons.Outlined.PieChart, title = "Jak podzielić wydatek?")
            if (perPerson != null) {
                Badge("$perPerson / os.")
            } else if (state.groupDefaultApplied) {
                Badge("Domyślny")
            }
        }

        SplitMethodSelector(selected = state.splitMethod, onSelected = actions.onSplitMethodSelected)

        if (state.isLoadingMembers) {
            LoadingRow()
        } else {
            if (state.splitMethod == SplitMethod.ITEMIZED) {
                ItemsSection(state = state, currency = currency, amountCents = amountCents, actions = actions)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.participants.forEach { person ->
                    SplitMemberRow(
                        person = person,
                        method = state.splitMethod,
                        share = shares[person.userId],
                        currency = currency,
                        showAmounts = amountCents != null,
                        hasPreview = state.preview.isNotEmpty(),
                        onToggle = { actions.onParticipantToggled(person.userId) },
                        onInputChange = { actions.onShareInputChange(state.splitMethod, person.userId, it) }
                    )
                }
            }
        }

        state.splitError?.let { ErrorText(it) }

        if (state.canSaveAsGroupDefault) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TileShape)
                    .clickable(role = Role.Checkbox, onClick = actions.onSaveAsGroupDefaultToggled)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CheckSquare(checked = state.saveAsGroupDefault)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Zapisz jako domyślny podział grupy", color = OnSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Kolejne wydatki w tej grupie zaczną od tego podziału", color = OnSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ItemsSection(state: AddExpenseUiState, currency: String, amountCents: Long?, actions: AddExpenseActions) {
    val itemsTotal = state.items.sumOf { parseAmountToCents(it.amountText) ?: 0L }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.items.forEachIndexed { index, item ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TileShape)
                    .background(SurfaceContainerHigh)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = item.name,
                        onValueChange = { actions.onItemNameChange(item.key, it) },
                        singleLine = true,
                        textStyle = TextStyle(color = OnSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(MintText),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Nazwa pozycji ${index + 1}" },
                        decorationBox = { inner ->
                            Box {
                                if (item.name.isEmpty()) {
                                    Text("Pozycja ${index + 1}", color = OnSurfaceVariant.copy(alpha = 0.6f), fontSize = 15.sp)
                                }
                                inner()
                            }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    ShareInput(
                        value = item.amountText,
                        suffix = formatCurrencySymbol(currency),
                        contentDescription = "Kwota pozycji ${index + 1}",
                        onValueChange = { actions.onItemAmountChange(item.key, it) }
                    )
                    IconButton(onClick = { actions.onItemRemoved(item.key) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Usuń pozycję ${index + 1}", tint = OnSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.participants, key = { it.userId }) { person ->
                        val included = person.userId in item.userIds
                        Text(
                            person.name,
                            color = if (included) MintText else OnSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (included) MintText.copy(alpha = 0.15f) else SurfaceContainerHighest)
                                .clickable(role = Role.Checkbox) { actions.onItemParticipantToggled(item.key, person.userId) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MintTint)
                    .clickable(role = Role.Button, onClick = actions.onItemAdded)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = MintText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Dodaj pozycję", color = MintText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (amountCents != null) {
                val left = amountCents - itemsTotal
                Text(
                    if (left == 0L) "Wszystko rozpisane" else "Pozostało: ${formatMoney(left, currency)}",
                    color = if (left == 0L) MintText else OnSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** All split methods at once, in a 3×2 grid, so none is hidden off-screen. */
@Composable
private fun SplitMethodSelector(selected: SplitMethod, onSelected: (SplitMethod) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceContainerHigh)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SplitMethod.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { method ->
                    SplitMethodTab(
                        method = method,
                        isSelected = method == selected,
                        onClick = { onSelected(method) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SplitMethodTab(method: SplitMethod, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = if (isSelected) DarkButtonText else OnSurfaceVariant
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (isSelected) ElectricEmerald else Color.Transparent)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        when (method) {
            SplitMethod.EQUAL -> Icon(Icons.Filled.DragHandle, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
            SplitMethod.EXACT -> Text("123", color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            SplitMethod.PERCENT -> Text("%", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            SplitMethod.SHARES -> Icon(Icons.Filled.Balance, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
            SplitMethod.ADJUSTMENT -> Text("±", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            SplitMethod.ITEMIZED -> Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(
            method.label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** "Równo na 2 osoby", "Procentowo na 5 osób": what the amount above will be split into. */
internal fun splitSummary(method: SplitMethod, people: Int): String {
    val how = when (method) {
        SplitMethod.EQUAL -> "Równo"
        SplitMethod.EXACT -> "Kwotami"
        SplitMethod.PERCENT -> "Procentowo"
        SplitMethod.SHARES -> "Wagami"
        SplitMethod.ADJUSTMENT -> "Z korektami"
        SplitMethod.ITEMIZED -> "Według pozycji"
    }
    val noun = when {
        people == 1 -> "osobę"
        people % 10 in 2..4 && people % 100 !in 12..14 -> "osoby"
        else -> "osób"
    }
    return "$how na $people $noun"
}

private val SplitMethod.label: String
    get() = when (this) {
        SplitMethod.EQUAL -> "Równo"
        SplitMethod.EXACT -> "Kwota"
        SplitMethod.PERCENT -> "Procent"
        SplitMethod.SHARES -> "Wagi"
        SplitMethod.ADJUSTMENT -> "Korekty"
        SplitMethod.ITEMIZED -> "Pozycje"
    }

@Composable
private fun SplitMemberRow(
    person: ParticipantInput,
    method: SplitMethod,
    share: ExpenseShare?,
    currency: String,
    showAmounts: Boolean,
    hasPreview: Boolean,
    onToggle: () -> Unit,
    onInputChange: (String) -> Unit
) {
    val shareText = share?.let { formatMoney(it.amountCents, currency) }
    // In the itemized split participation comes from the items, so members are not toggled here
    val included = if (method == SplitMethod.ITEMIZED) share != null || !hasPreview else person.isSelected
    val hasInput = method != SplitMethod.EQUAL && method != SplitMethod.ITEMIZED
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (included || method == SplitMethod.ITEMIZED) 1f else 0.55f)
            .clip(TileShape)
            .background(SurfaceContainerHigh)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InitialsAvatar(person.initials, size = 36)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(person.name, color = OnSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = when {
                    // Only meaningful once the items are valid; until then nobody has a share
                    method == SplitMethod.ITEMIZED && share == null && showAmounts && hasPreview -> "Brak pozycji"
                    !included -> "Nie uczestniczy"
                    hasInput && showAmounts && shareText != null -> shareText
                    else -> "Udział w kosztach"
                },
                color = OnSurfaceVariant,
                fontSize = 12.sp,
                // Next to an input and a checkbox a 360dp phone leaves too little width for one line
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        if (!hasInput) {
            if (included && showAmounts && shareText != null) {
                Text(shareText, color = MintText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        } else if (person.isSelected) {
            ShareInput(
                value = when (method) {
                    SplitMethod.EXACT -> person.exactAmount
                    SplitMethod.PERCENT -> person.percent
                    SplitMethod.ADJUSTMENT -> person.adjustment
                    else -> person.weight
                },
                suffix = when (method) {
                    SplitMethod.EXACT, SplitMethod.ADJUSTMENT -> formatCurrencySymbol(currency)
                    SplitMethod.PERCENT -> "%"
                    else -> "×"
                },
                placeholder = if (method == SplitMethod.ADJUSTMENT) "±0" else "0",
                // Corrections need a minus sign, which decimal keyboards often lack
                keyboardType = if (method == SplitMethod.ADJUSTMENT) KeyboardType.Text else KeyboardType.Decimal,
                contentDescription = "Udział: ${person.name}",
                onValueChange = onInputChange
            )
        }
        if (method != SplitMethod.ITEMIZED) {
            Spacer(Modifier.width(12.dp))
            SelectionBox(checked = person.isSelected, label = person.name, onToggle = onToggle)
        }
    }
}

@Composable
private fun ShareInput(
    value: String,
    suffix: String,
    contentDescription: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "0",
    keyboardType: KeyboardType = KeyboardType.Decimal
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceContainerHighest)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = TextStyle(color = MintText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End),
            cursorBrush = SolidColor(MintText),
            modifier = Modifier
                .width(64.dp)
                .semantics { this.contentDescription = contentDescription },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) Text(placeholder, color = OnSurfaceVariant.copy(alpha = 0.5f), fontSize = 15.sp)
                    inner()
                }
            }
        )
        Spacer(Modifier.width(4.dp))
        Text(suffix, color = OnSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SelectionBox(checked: Boolean, label: String, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = if (checked) "Wyklucz: $label" else "Uwzględnij: $label" },
        contentAlignment = Alignment.Center
    ) {
        CheckSquare(checked)
    }
}

@Composable
private fun CheckSquare(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(2.5.dp))
            .background(if (checked) MintText else Color.Transparent)
            .border(BorderStroke(1.5.dp, if (checked) MintText else OnSurfaceVariant), RoundedCornerShape(2.5.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Icon(Icons.Filled.Check, contentDescription = null, tint = DarkButtonText, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun Badge(text: String) {
    Text(
        text,
        color = MintText,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.44.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(MintTint)
            .padding(horizontal = 10.dp, vertical = 2.dp)
    )
}

@Composable
private fun ErrorText(text: String) {
    Text(text, color = ExpenseRed, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
}

@Composable
private fun HintText(text: String) {
    Text(text, color = OnSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
}

/** Day the expense happened; a past day can be chosen for expenses added later (e.g. after a trip). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateCard(epochDay: Long, onDateChange: (Long) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val today = currentEpochDay()
    val fullDate = formatEpochDayShort(epochDay)
    val relative = formatExpenseDate(isoDateOfEpochDay(epochDay), today)
    SectionCard(verticalSpacing = 8.dp) {
        SectionLabel("DATA")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceContainerHigh)
                .clickable(role = Role.Button, onClickLabel = "Zmień datę") { showPicker = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = OnSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (today - epochDay in 0L..6L) "$relative · $fullDate" else fullDate,
                color = OnSurface,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f)
            )
            Text("Zmień", color = MintText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = epochDay * MILLIS_PER_DAY,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) <= today
            }
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            colors = DatePickerDefaults.colors(containerColor = SurfaceContainer),
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onDateChange(Math.floorDiv(it, MILLIS_PER_DAY)) }
                    showPicker = false
                }) { Text("Wybierz", color = MintText, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Anuluj", color = OnSurfaceVariant) }
            }
        ) {
            DatePicker(
                state = pickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = SurfaceContainer,
                    titleContentColor = OnSurfaceVariant,
                    headlineContentColor = OnSurface,
                    weekdayContentColor = OnSurfaceVariant,
                    subheadContentColor = OnSurfaceVariant,
                    navigationContentColor = OnSurface,
                    yearContentColor = OnSurface,
                    currentYearContentColor = MintText,
                    selectedYearContentColor = DarkButtonText,
                    selectedYearContainerColor = MintText,
                    dayContentColor = OnSurface,
                    disabledDayContentColor = OnSurfaceVariant.copy(alpha = 0.4f),
                    selectedDayContentColor = DarkButtonText,
                    selectedDayContainerColor = MintText,
                    todayContentColor = MintText,
                    todayDateBorderColor = MintText
                )
            )
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

@Composable
private fun NoteCard(description: String, onDescriptionChange: (String) -> Unit) {
    SectionCard(verticalSpacing = 8.dp) {
        SectionLabel("NOTATKA")
        InputRow(
            icon = Icons.AutoMirrored.Outlined.Notes,
            value = description,
            placeholder = "Np. Kiełbaski, chleb...",
            onValueChange = onDescriptionChange,
            contentDescription = "Notatka",
            singleLine = false
        )
    }
}

@Composable
private fun SubmitButton(
    amountText: String?,
    isSaving: Boolean,
    isEnabled: Boolean,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // On short screens (small phones, landscape) the pinned button must leave room for the form
    val compact = currentWindowHeight() == WindowHeight.Compact
    val textSize = if (compact) 16.sp else 18.sp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(primaryButtonColor(isEnabled || isSaving))
            .clickable(enabled = !isSaving, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = if (compact) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isSaving) {
            CircularProgressIndicator(color = DarkButtonText, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
            Icon(Icons.Filled.Payments, contentDescription = null, tint = DarkButtonText, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        // One line: the title gives way (ellipsis) before the amount does
        Text(
            title,
            color = DarkButtonText,
            fontSize = textSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (amountText != null) {
            Text(
                " · $amountText",
                color = DarkButtonText,
                fontSize = textSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

// ---------- small building blocks ----------

@Composable
private fun InputRow(
    icon: ImageVector,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    contentDescription: String,
    singleLine: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = OnSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 4,
            textStyle = TextStyle(color = OnSurface, fontSize = 16.sp),
            cursorBrush = SolidColor(MintText),
            modifier = Modifier
                .weight(1f)
                .semantics { this.contentDescription = contentDescription },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(placeholder, color = OnSurfaceVariant.copy(alpha = 0.6f), fontSize = 16.sp)
                    inner()
                }
            }
        )
    }
}

@Composable
private fun InitialsAvatar(initials: String, size: Int, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (highlighted) MemberAvatarYou else SurfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initials,
            color = if (highlighted) MintText else OnSurface,
            fontSize = (size * 0.33f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun LoadingRow() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        repeat(3) {
            com.example.settlr.ui.components.PersonRowSkeleton(showCardBackground = false)
        }
    }
}

// ---------- preview ----------

@Preview(showBackground = true, backgroundColor = 0xFF111317, heightDp = 1400)
@Composable
private fun AddExpenseScreenPreview() {
    val participants = listOf(
        ParticipantInput("me", "Ty", "TY"),
        ParticipantInput("k", "Kasia", "KM"),
        ParticipantInput("t", "Tomek", "TK"),
        ParticipantInput("p", "Piotr", "PW")
    )
    AddExpenseScreen(
        state = AddExpenseUiState(
            group = GroupDashboardState(id = "g", groupName = "Wyjazd w Tatry", currency = "PLN"),
            title = "Zakupy spożywcze Biedronka",
            amountText = "184,00",
            category = "Zakupy",
            payerId = "me",
            participants = participants,
            preview = participants.map { ExpenseShare(it.userId, 4600) }
        ),
        userInitials = "JK",
        actions = AddExpenseActions()
    )
}
