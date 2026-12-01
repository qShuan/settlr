package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.remote.SendBulkReminderItem
import com.example.settlr.data.repository.NotificationRepository
import com.example.settlr.ui.components.CreditorPersonCard
import com.example.settlr.ui.components.CurrencySelectorChips
import com.example.settlr.ui.components.DebtOptimizationCard
import com.example.settlr.ui.components.DebtorPersonCard
import com.example.settlr.ui.components.EmptyStateCard
import com.example.settlr.ui.components.OptimalSettlementPlanBottomSheet
import com.example.settlr.ui.components.QuickActionsSection
import com.example.settlr.ui.components.SectionTitle
import com.example.settlr.ui.components.SettleUpSheetHost
import com.example.settlr.ui.components.SettlementsHeader
import com.example.settlr.ui.components.SkeletonBox
import com.example.settlr.ui.components.TotalBalanceHeroCard
import com.example.settlr.ui.components.rememberShimmerBrush
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.viewmodels.SettlementsViewModel
import com.example.settlr.ui.theme.adaptiveContentWidth

import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettlementsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettlementsViewModel = viewModel(),
    listState: LazyListState = rememberLazyListState(),
    onGroupsRefreshed: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val notificationRepository = remember { NotificationRepository() }
    val uiState by viewModel.uiState.collectAsState()

    var settlingPerson by remember { mutableStateOf<SettlementPersonItem?>(null) }
    var showOptimalPlanSheet by remember { mutableStateOf(false) }
    var expandedPersonIds by rememberSaveable { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) {
        if (uiState.hasLoadedOnce) {
            viewModel.loadSettlements(silent = true, showRefreshing = false)
        } else {
            viewModel.loadSettlements(silent = false)
        }
    }

    val approveSettlement: (String) -> Unit = { settlementId ->
        viewModel.approveSettlement(
            settlementId = settlementId,
            onSuccess = {
                onGroupsRefreshed()
                Toast.makeText(context, "Zatwierdzono odbiór spłaty!", Toast.LENGTH_SHORT).show()
            },
            onError = { error ->
                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            }
        )
    }
    val rejectSettlement: (String) -> Unit = { settlementId ->
        viewModel.rejectSettlement(
            settlementId = settlementId,
            onSuccess = {
                onGroupsRefreshed()
                Toast.makeText(context, "Odrzucono rozliczenie", Toast.LENGTH_SHORT).show()
            },
            onError = { error ->
                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            }
        )
    }

    val cancelSettlement: (String) -> Unit = { settlementId ->
        viewModel.rejectSettlement(
            settlementId = settlementId,
            onSuccess = {
                onGroupsRefreshed()
                Toast.makeText(context, "Wycofano spłatę", Toast.LENGTH_SHORT).show()
            },
            onError = { error ->
                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            }
        )
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = {
            viewModel.loadSettlements(silent = true)
            onGroupsRefreshed()
        },
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceBase)
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .adaptiveContentWidth()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            SettlementsHeader(
                mattersCount = uiState.totalMattersCount,
                isRefreshing = uiState.isRefreshing,
                onRefreshClick = {
                    // Confirm only once fresh data is shown; a failure shows the error card instead
                    viewModel.loadSettlements(silent = true) { loaded ->
                        if (loaded) {
                            Toast.makeText(context, "Odświeżono rozliczenia", Toast.LENGTH_SHORT).show()
                        }
                    }
                    onGroupsRefreshed()
                }
            )
        }

        // Without data an empty list would read as "everyone is settled": show loading or the error instead
        uiState.errorMessage?.let { error ->
            item {
                EmptyStateCard(
                    message = "Nie udało się pobrać rozliczeń",
                    subtitle = "$error. Odśwież, aby spróbować ponownie."
                )
            }
            return@LazyColumn
        }
        if (uiState.isLoading || !uiState.hasLoadedOnce) {
            item {
                SettlementsBalanceHeroSkeleton()
            }
            item {
                SettlementsQuickActionsSkeleton()
            }
            items(SETTLEMENTS_SKELETON_COUNT) {
                SettlementsPersonCardSkeleton()
            }
            return@LazyColumn
        }

        // Currency selector if multiple currencies exist
        if (uiState.availableCurrencies.size > 1) {
            item {
                CurrencySelectorChips(
                    currencies = uiState.availableCurrencies,
                    selectedCurrency = uiState.selectedCurrency,
                    onSelect = { viewModel.selectCurrency(it) }
                )
            }
        }

        // Balance hero card
        item {
            TotalBalanceHeroCard(
                totalBalanceCents = uiState.totalBalanceCents,
                totalToReceiveCents = uiState.totalToReceiveCents,
                totalToPayCents = uiState.totalToPayCents,
                debtorsCount = uiState.debtorsCount,
                creditorsCount = uiState.creditorsCount,
                currency = uiState.selectedCurrency
            )
        }

        // Quick actions
        item {
            QuickActionsSection(
                totalSimplifiedTransfersCount = uiState.totalSimplifiedTransfersCount,
                payableTransfersCount = uiState.simplifiedPlans.sumOf { plan ->
                    plan.transfers.count { viewModel.buildSettlePersonForTransfer(it) != null }
                },
                onOptimalSettleClick = {
                    showOptimalPlanSheet = true
                },
                onRemindAllClick = {
                    val debtors = uiState.waitingForReturnList.filter { it.totalBalanceCents > 0L }
                    if (debtors.isEmpty()) {
                        Toast.makeText(context, "Brak osób do przypomnienia", Toast.LENGTH_SHORT).show()
                    } else {
                        val items = debtors.map { person ->
                            SendBulkReminderItem(
                                recipientId = person.userId,
                                amountText = formatMoney(person.totalBalanceCents, person.currency)
                            )
                        }
                        coroutineScope.launch {
                            notificationRepository.sendBulkReminders(items).fold(
                                onSuccess = { sentRecipientIds ->
                                    val uniqueSentIds = sentRecipientIds.distinct()
                                    uniqueSentIds.forEach { recipientId -> viewModel.remindPerson(recipientId) }
                                    val msg = when (uniqueSentIds.size) {
                                        0 -> "Nie wysłano nowych przypomnień (limit czasu lub brak uprawnień)"
                                        1 -> "Wysłano przypomnienie do 1 osoby"
                                        else -> "Wysłano przypomnienia do ${uniqueSentIds.size} osób"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Błąd wysyłania przypomnień", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            )
        }

        // expandable per-group debts, colors sign and sign per group
        item {
            SectionTitle(
                title = "Musisz oddać (Do spłaty)",
                dotColor = ExpenseRed,
                badgeText = when (uiState.creditorsCount) {
                    0 -> "0 zaległości"
                    1 -> "1 zaległość"
                    else -> "${uiState.creditorsCount} zaległości"
                },
                badgeColor = ExpenseRed
            )
        }

        if (uiState.mustPayList.isEmpty()) {
            item {
                EmptyStateCard(
                    message = "Brak zaległości do spłaty",
                    subtitle = "Wszystkie Twoje zobowiązania są uregulowane."
                )
            }
        } else {
            val groupsById = uiState.allGroups.associateBy { it.id }
            items(uiState.mustPayList, key = { "must_pay_${it.userId}" }) { person ->
                val isExpanded = expandedPersonIds.contains(person.userId)
                CreditorPersonCard(
                    person = person,
                    isExpanded = isExpanded,
                    processingSettlementIds = uiState.processingSettlementIds,
                    onToggleExpand = {
                        expandedPersonIds = if (isExpanded) {
                            expandedPersonIds - person.userId
                        } else {
                            expandedPersonIds + person.userId
                        }
                    },
                    onSettleClick = {
                        settlingPerson = person
                    },
                    onApproveSettlement = approveSettlement,
                    onRejectSettlement = rejectSettlement,
                    onCancelSettlement = cancelSettlement,
                    groupsById = groupsById
                )
            }
        }

        // expandable per-group amounts
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionTitle(
                title = "Czekasz na zwrot (Do odebrania)",
                dotColor = ElectricEmerald,
                badgeText = when (uiState.debtorsCount) {
                    0 -> "0 oczekujących"
                    1 -> "1 oczekująca"
                    in 2..4 -> "${uiState.debtorsCount} oczekujące"
                    else -> "${uiState.debtorsCount} oczekujących"
                },
                badgeColor = ElectricEmerald
            )
        }

        if (uiState.waitingForReturnList.isEmpty()) {
            item {
                EmptyStateCard(
                    message = "Wszyscy są z Tobą rozliczeni",
                    subtitle = "Brak oczekujących zwrotów od znajomych."
                )
            }
        } else {
            items(uiState.waitingForReturnList, key = { "waiting_${it.userId}" }) { person ->
                val isExpanded = expandedPersonIds.contains(person.userId)
                DebtorPersonCard(
                    person = person,
                    isExpanded = isExpanded,
                    processingSettlementIds = uiState.processingSettlementIds,
                    onToggleExpand = {
                        expandedPersonIds = if (isExpanded) {
                            expandedPersonIds - person.userId
                        } else {
                            expandedPersonIds + person.userId
                        }
                    },
                    onRemindClick = {
                        coroutineScope.launch {
                            notificationRepository.sendReminder(
                                recipientId = person.userId,
                                amountText = formatMoney(person.totalBalanceCents, person.currency)
                            ).fold(
                                onSuccess = {
                                    viewModel.remindPerson(person.userId)
                                    Toast.makeText(
                                        context,
                                        "Wysłano przypomnienie do ${person.name}",
                                        Toast.LENGTH_SHORT
                                    ).show()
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
                    },
                    onApproveSettlement = approveSettlement,
                    onRejectSettlement = rejectSettlement,
                    onCancelSettlement = cancelSettlement
                )
            }
        }
        // Debt optimization section
        item {
            Spacer(modifier = Modifier.height(6.dp))
            val activeCurrencyGroups = uiState.allGroups.filter {
                it.currency.trim().equals(uiState.selectedCurrency, ignoreCase = true)
            }
            val pausedGroupIds = uiState.simplifiedPlans
                .filter { it.simplificationPausedForFormerMembers }
                .mapTo(HashSet()) { it.groupId }
            DebtOptimizationCard(
                plans = uiState.simplifiedPlans,
                enabledGroupsCount = activeCurrencyGroups.count { it.simplifyDebts && it.id !in pausedGroupIds },
                totalGroupsCount = activeCurrencyGroups.size,
                currency = uiState.selectedCurrency,
                hasMultipleCurrencies = uiState.availableCurrencies.size > 1,
                onOpenPlanClick = { showOptimalPlanSheet = true }
            )
        }
    }
    }

    if (showOptimalPlanSheet) {
        OptimalSettlementPlanBottomSheet(
            plans = uiState.simplifiedPlans,
            totalRawTransfersCount = uiState.totalRawTransfersCount,
            totalSimplifiedTransfersCount = uiState.totalSimplifiedTransfersCount,
            canPayTransfer = { transfer ->
                viewModel.buildSettlePersonForTransfer(transfer) != null
            },
            onPayTransferClick = { transfer ->
                val target = viewModel.buildSettlePersonForTransfer(transfer)
                if (target != null) {
                    showOptimalPlanSheet = false
                    settlingPerson = target
                } else {
                    Toast.makeText(
                        context,
                        "Ta spłata czeka już na zatwierdzenie",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismissRequest = { showOptimalPlanSheet = false }
        )
    }

    // Modal sheet to settle debts: splits across groups, clamps max amount
    SettleUpSheetHost(
        person = settlingPerson,
        viewModel = viewModel,
        onDismiss = { settlingPerson = null },
        onSettled = onGroupsRefreshed
    )
}

private const val SETTLEMENTS_SKELETON_COUNT = 3

@Composable
private fun SettlementsBalanceHeroSkeleton() {
    val brush = rememberShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceContainer)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SkeletonBox(
            modifier = Modifier.width(140.dp).height(13.dp),
            shape = RoundedCornerShape(6.dp),
            brush = brush
        )
        SkeletonBox(
            modifier = Modifier.width(190.dp).height(32.dp),
            shape = RoundedCornerShape(8.dp),
            brush = brush
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SkeletonBox(
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(14.dp),
                brush = brush
            )
            SkeletonBox(
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(14.dp),
                brush = brush
            )
        }
    }
}

@Composable
private fun SettlementsQuickActionsSkeleton() {
    val brush = rememberShimmerBrush()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SkeletonBox(
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(14.dp),
            brush = brush
        )
        SkeletonBox(
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(14.dp),
            brush = brush
        )
    }
}

@Composable
private fun SettlementsPersonCardSkeleton() {
    val brush = rememberShimmerBrush()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceContainer)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SkeletonBox(
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            brush = brush
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SkeletonBox(
                modifier = Modifier.width(120.dp).height(14.dp),
                shape = RoundedCornerShape(6.dp),
                brush = brush
            )
            SkeletonBox(
                modifier = Modifier.width(85.dp).height(11.dp),
                shape = RoundedCornerShape(5.dp),
                brush = brush
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        SkeletonBox(
            modifier = Modifier.width(70.dp).height(18.dp),
            shape = RoundedCornerShape(6.dp),
            brush = brush
        )
    }
}
