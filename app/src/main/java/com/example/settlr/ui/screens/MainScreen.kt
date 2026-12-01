package com.example.settlr.ui.screens

import com.example.settlr.data.model.GroupExpenseItem
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.settlr.data.local.BiometricAvailability
import com.example.settlr.data.local.BiometricLockController
import com.example.settlr.data.local.NotificationHelper
import com.example.settlr.data.local.NotificationSyncScheduler
import com.example.settlr.data.local.UserFriendsPreferences
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.local.authenticateWithBiometrics
import com.example.settlr.data.local.checkBiometricAvailability
import com.example.settlr.data.local.shouldLockOnForegroundResume
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.canAddExpenses
import com.example.settlr.data.model.canAddParticipants
import com.example.settlr.data.model.inviteCode
import com.example.settlr.data.model.buildQuickExpenseCandidates
import com.example.settlr.data.model.collectFriendSharedGroups
import com.example.settlr.data.model.countUniqueFriends
import com.example.settlr.data.remote.NotificationDto
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.NotificationRepository
import com.example.settlr.data.repository.ProfileRepository
import com.example.settlr.ui.components.BiometricLockOverlay
import com.example.settlr.ui.components.BottomNavBar
import com.example.settlr.ui.components.CreateGroupBottomSheet
import com.example.settlr.ui.components.GroupQrCodeDialog
import com.example.settlr.ui.components.JoinGroupQrDialog
import com.example.settlr.ui.components.NavDestination
import com.example.settlr.ui.components.NotificationsBottomSheet
import com.example.settlr.ui.components.QuickPersonItem
import com.example.settlr.ui.components.SelectExpenseGroupBottomSheet
import com.example.settlr.ui.components.SelectSettleCreditorBottomSheet
import com.example.settlr.ui.components.SettleUpSheetHost
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.viewmodels.GroupSettleUpLookup
import com.example.settlr.ui.viewmodels.GroupViewModel
import com.example.settlr.ui.viewmodels.SettlementsViewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.settlr.ui.components.SettlrNavigationRail
import com.example.settlr.ui.theme.WindowWidth
import com.example.settlr.ui.theme.currentWindowWidth

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    currentUser: SupabaseUser? = null,
    requireInitialBiometricUnlock: Boolean = false,
    onUpdateAccountProfile: (String, String, (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onUpdateEmail: (String, String, (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onUpdatePassword: (String, String, String, (Result<String>) -> Unit) -> Unit = { _, _, _, _ -> },
    onLogout: () -> Unit = {},
    onDeleteAccount: (String, (Result<String>) -> Unit) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val userInitials = currentUser?.initials ?: "WZ"
    val profileRepository = remember { ProfileRepository() }
    var profileSettings by remember(currentUser?.id) {
        mutableStateOf(UserProfilePreferences.load(context, currentUser?.id))
    }
    var savedFriends by remember(currentUser?.id) {
        mutableStateOf(UserFriendsPreferences.load(context, currentUser?.id))
    }
    val avatarBitmap = remember(profileSettings.avatarPath, profileSettings.avatarVersion) {
        UserProfilePreferences.loadAvatarBitmap(profileSettings.avatarPath)
    }
    var selected by rememberSaveable { mutableStateOf(NavDestination.GROUPS) }
    var showSelectGroupSheet by rememberSaveable { mutableStateOf(false) }
    var showCreateGroupSheet by rememberSaveable { mutableStateOf(false) }
    var showFriendsScreen by rememberSaveable { mutableStateOf(false) }
    // Open sub-screens are saved (groups by id) so they survive rotation, folding and window resizes
    var managingGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingParticipantGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingParticipantMember by rememberSaveable(stateSaver = GroupMemberItemSaver) { mutableStateOf<GroupMemberItem?>(null) }
    var addingParticipantGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var showingQrGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var showJoinQrDialog by rememberSaveable { mutableStateOf(false) }
    var addingExpenseGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingExpenseGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingExpenseId by rememberSaveable { mutableStateOf<String?>(null) }
    var quickExpensePerson by rememberSaveable(stateSaver = QuickPersonItemSaver) { mutableStateOf<QuickPersonItem?>(null) }
    val groupRepository = remember { GroupRepository() }
    val notificationRepository = remember { NotificationRepository() }
    val coroutineScope = rememberCoroutineScope()
    var notificationsList by remember(currentUser?.id) { mutableStateOf<List<NotificationDto>>(emptyList()) }
    var hasLoadedNotifications by remember(currentUser?.id) { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var settleGroupCreditors by remember { mutableStateOf<Pair<GroupDashboardState, List<SettlementPersonItem>>?>(null) }
    var settlingPerson by remember { mutableStateOf<SettlementPersonItem?>(null) }
    var isResolvingSettleUp by remember { mutableStateOf(false) }
    val unreadNotificationsCount = remember(notificationsList) { notificationsList.count { !it.isRead } }
    var quickProfilesByUserId by remember { mutableStateOf<Map<String, UserSearchResultDto>>(emptyMap()) }
    val initialLockNeeded = remember(currentUser?.id, requireInitialBiometricUnlock) {
        val biometricsEnabled = UserProfilePreferences.load(context, currentUser?.id).biometricsEnabled
        requireInitialBiometricUnlock &&
            biometricsEnabled &&
            checkBiometricAvailability(context) == BiometricAvailability.Available
    }
    var isAppLocked by remember(currentUser?.id) { mutableStateOf(initialLockNeeded) }
    var biometricLockError by remember(currentUser?.id) { mutableStateOf<String?>(null) }
    var isBiometricPromptActive by remember { mutableStateOf(false) }
    var wasInBackground by remember { mutableStateOf(false) }

    val triggerBiometricUnlock: () -> Unit = {
        if (!isBiometricPromptActive) {
            isBiometricPromptActive = true
            biometricLockError = null
            authenticateWithBiometrics(
                context = context,
                title = "Odblokuj Settlr",
                subtitle = "Potwierdź tożsamość odciskiem palca",
                onSuccess = {
                    isAppLocked = false
                    biometricLockError = null
                },
                onError = { message ->
                    if (!message.isNullOrBlank()) {
                        biometricLockError = message
                    }
                },
                onFinished = {
                    isBiometricPromptActive = false
                }
            )
        }
    }

    // State preserved across bottom bar tab switches
    val saveableStateHolder = rememberSaveableStateHolder()
    val groupsListState = rememberLazyGridState()

    // GroupViewModel and SettlementsViewModel load live data from Supabase. One pair per account,
    // so nothing (reminders, selected currency, lists) carries over to another account
    val groupViewModel: GroupViewModel = viewModel(key = "groups-${currentUser?.id}")
    val settlementsViewModel: SettlementsViewModel = viewModel(key = "settlements-${currentUser?.id}")
    val groupUiState by groupViewModel.uiState.collectAsState()
    val currentDestination by rememberUpdatedState(selected)
    val lifecycleOwner = LocalLifecycleOwner.current

    val handleJoinQrClick = {
        showJoinQrDialog = true
    }

    // Load groups once unlocked (an expired token is refreshed by ApiClient on the first 401)
    LaunchedEffect(currentUser?.id, isAppLocked) {
        if (!isAppLocked) {
            groupViewModel.loadGroups()
        }
    }

    // Refresh the active tab immediately on destination switches
    LaunchedEffect(selected, isAppLocked, currentUser?.id) {
        if (isAppLocked || currentUser?.id.isNullOrBlank()) return@LaunchedEffect
        when (selected) {
            NavDestination.GROUPS, NavDestination.ACTIVITY -> groupViewModel.loadGroups(silent = true)
            NavDestination.SETTLEMENTS -> settlementsViewModel.loadSettlements(silent = true, showRefreshing = false)
            NavDestination.PROFILE -> Unit
        }
    }

    // Keep groups, expenses and settlements fresh while the app stays open in foreground
    LaunchedEffect(currentUser?.id, isAppLocked, lifecycleOwner) {
        if (isAppLocked || currentUser?.id.isNullOrBlank()) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(45_000L)
                groupViewModel.loadGroups(silent = true)
                if (currentDestination == NavDestination.SETTLEMENTS) {
                    settlementsViewModel.loadSettlements(silent = true, showRefreshing = false)
                }
            }
        }
    }

    // Keep background WorkManager notification polling aligned with user preference
    LaunchedEffect(currentUser?.id, profileSettings.pushNotificationsEnabled) {
        val uid = currentUser?.id
        if (!uid.isNullOrBlank() && profileSettings.pushNotificationsEnabled) {
            NotificationSyncScheduler.schedule(context)
        } else {
            NotificationSyncScheduler.cancel(context)
        }
    }

    // Fetch & poll notifications while unlocked; respect user's pushNotificationsEnabled setting
    LaunchedEffect(currentUser?.id, isAppLocked, profileSettings.pushNotificationsEnabled, lifecycleOwner) {
        if (isAppLocked || currentUser?.id.isNullOrBlank()) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                notificationRepository.getNotifications().onSuccess { fetched ->
                    val previousIds = notificationsList.mapTo(HashSet()) { it.id }
                    val hasNewNotifications = hasLoadedNotifications && fetched.any { it.id !in previousIds }
                    notificationsList = fetched
                    hasLoadedNotifications = true
                    NotificationHelper.notifyNewUnread(
                        context = context,
                        userId = currentUser?.id,
                        notifications = fetched,
                        notificationsEnabled = profileSettings.pushNotificationsEnabled
                    )
                    if (hasNewNotifications) {
                        groupViewModel.loadGroups(silent = true)
                        if (currentDestination == NavDestination.SETTLEMENTS) {
                            settlementsViewModel.loadSettlements(silent = true, showRefreshing = false)
                        }
                    }
                }
                delay(30_000L)
            }
        }
    }

    // Sync the user's avatar and payment details with Supabase when the signed-in user changes
    LaunchedEffect(currentUser?.id) {
        val uid = currentUser?.id
        if (!uid.isNullOrBlank()) {
            val synced = profileRepository.syncAvatarFromCloud(
                context = context,
                userId = uid,
                currentSettings = profileSettings
            )
            if (synced != null) {
                profileSettings = synced
            }
            val paymentSynced = profileRepository.syncPaymentDetailsWithCloud(
                context = context,
                userId = uid,
                currentSettings = profileSettings
            )
            if (paymentSynced != null) {
                profileSettings = paymentSynced
            }
        }
    }

    // Lock when returning from background if fingerprint lock is enabled; refresh groups on resume
    DisposableEffect(lifecycleOwner, profileSettings.biometricsEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isBiometricPromptActive) {
                        wasInBackground = true
                    }
                }
                Lifecycle.Event.ON_START -> {
                    val suppressNextLock = BiometricLockController.consumeBackgroundLockSuppression()
                    if (shouldLockOnForegroundResume(
                            biometricsEnabled = profileSettings.biometricsEnabled,
                            wasInBackground = wasInBackground,
                            suppressNextLock = suppressNextLock
                        ) && checkBiometricAvailability(context) == BiometricAvailability.Available
                    ) {
                        biometricLockError = null
                        isAppLocked = true
                    }
                    wasInBackground = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!isAppLocked) {
                        groupViewModel.loadGroups(silent = true)
                        if (currentDestination == NavDestination.SETTLEMENTS) {
                            settlementsViewModel.loadSettlements(silent = true, showRefreshing = false)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Poll groups periodically while QR code dialog is visible so changes appear live
    LaunchedEffect(showingQrGroupId) {
        if (showingQrGroupId != null) {
            while (true) {
                delay(2000)
                groupViewModel.loadGroups(silent = true)
            }
        }
    }

    // The live group list from the backend (replaces old mock defaultGroupsList())
    val groupsList = groupUiState.groups
    // Sub-screens always show the latest version of their group
    val managingGroup = managingGroupId?.let { id -> groupsList.find { it.id == id } }
    val addingParticipantGroup = addingParticipantGroupId?.let { id -> groupsList.find { it.id == id } }
    val addingExpenseGroup = addingExpenseGroupId?.let { id -> groupsList.find { it.id == id } }
    val editingExpense = editingExpenseGroupId?.let { id -> groupsList.find { it.id == id } }
        ?.let { group -> group.expenses.find { it.id == editingExpenseId }?.let { group to it } }
    val onEditExpense: (GroupDashboardState, GroupExpenseItem) -> Unit = { group, expense ->
        editingExpenseGroupId = group.id
        editingExpenseId = expense.id
    }
    val onDeleteExpense: (String, (Result<Unit>) -> Unit) -> Unit = { expenseId, onResult ->
        groupViewModel.deleteExpense(expenseId) { result ->
            if (result.isSuccess) settlementsViewModel.loadSettlements(silent = true, showRefreshing = false, force = true)
            onResult(result)
        }
    }
    val showingQrGroup = showingQrGroupId?.let { id -> groupsList.find { it.id == id } }
    val editingParticipant = editingParticipantMember?.let { member ->
        groupsList.find { it.id == editingParticipantGroupId }?.let { it to member }
    }
    // A group can leave the list while its screen is open (deleted or the user was removed
    // elsewhere): close that screen for good and say why. An empty list is skipped, because
    // it is also what the first load after process death starts from.
    LaunchedEffect(groupsList) {
        if (groupsList.isEmpty()) return@LaunchedEffect
        val ids = groupsList.mapTo(HashSet()) { it.id }
        fun String?.isGone() = this != null && this !in ids
        val editedExpenseGroupGone = editingExpenseGroupId.isGone()
        val editedExpenseGone = editingExpenseGroupId != null &&
            groupsList.none { group -> group.id == editingExpenseGroupId && group.expenses.any { it.id == editingExpenseId } }
        if (editedExpenseGone) {
            editingExpenseGroupId = null
            editingExpenseId = null
            if (!editedExpenseGroupGone) Toast.makeText(context, "Ten wydatek został usunięty", Toast.LENGTH_SHORT).show()
        }
        val anyGone = managingGroupId.isGone() || addingParticipantGroupId.isGone() ||
            addingExpenseGroupId.isGone() || showingQrGroupId.isGone() || editingParticipantGroupId.isGone() ||
            editedExpenseGroupGone
        if (anyGone) {
            if (managingGroupId.isGone()) managingGroupId = null
            if (addingParticipantGroupId.isGone()) addingParticipantGroupId = null
            if (addingExpenseGroupId.isGone()) addingExpenseGroupId = null
            if (showingQrGroupId.isGone()) showingQrGroupId = null
            if (editingParticipantGroupId.isGone()) {
                editingParticipantGroupId = null
                editingParticipantMember = null
            }
            Toast.makeText(context, "Ta grupa nie jest już dostępna", Toast.LENGTH_SHORT).show()
        }
    }
    val friendUserIds = remember(groupsList, currentUser?.id) {
        collectFriendSharedGroups(groupsList, currentUser?.id).keys
    }
    LaunchedEffect(showSelectGroupSheet, friendUserIds, savedFriends, currentUser?.id) {
        if (showSelectGroupSheet) {
            val candidateIds = (savedFriends.map { it.userId } + friendUserIds)
                .filter { it.isNotBlank() && it != currentUser?.id }
                .distinct()
            if (candidateIds.isNotEmpty()) {
                quickProfilesByUserId = groupRepository.getUsersByIdsMap(candidateIds)
            }
        }
    }
    val quickPeople = remember(savedFriends, groupsList, quickProfilesByUserId, currentUser?.id) {
        buildQuickExpenseCandidates(
            savedFriends = savedFriends,
            groups = groupsList,
            profilesByUserId = quickProfilesByUserId,
            currentUserId = currentUser?.id,
            limit = 3
        ).map { candidate ->
            QuickPersonItem(
                userId = candidate.userId,
                name = candidate.name,
                initial = candidate.initials,
                balanceText = candidate.subtitle,
                balanceColor = if (candidate.isFriend) ElectricEmerald else OnSurfaceVariant
            )
        }
    }
    val totalFriendsCount = remember(friendUserIds, savedFriends, currentUser?.id) {
        countUniqueFriends(
            sharedFriendIds = friendUserIds,
            savedFriends = savedFriends,
            currentUserId = currentUser?.id
        )
    }

    var expandedGroupIds by rememberSaveable {
        mutableStateOf(listOf(groupsList.firstOrNull()?.id ?: "1"))
    }
    var pendingScrollToGroupId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selected, pendingScrollToGroupId, groupsList) {
        val targetId = pendingScrollToGroupId ?: return@LaunchedEffect
        if (selected != NavDestination.GROUPS) {
            pendingScrollToGroupId = null
            return@LaunchedEffect
        }
        val index = groupsList.indexOfFirst { it.id == targetId }
        if (index >= 0) {
            withFrameNanos { }
            groupsListState.animateScrollToItem(index)
            pendingScrollToGroupId = null
        } else if (groupsList.isNotEmpty()) {
            pendingScrollToGroupId = null
        }
    }

    // On successful group creation, close sheet + show toast
    LaunchedEffect(groupUiState.groupCreatedSuccessfully) {
        if (groupUiState.groupCreatedSuccessfully) {
            showCreateGroupSheet = false
            Toast.makeText(context, "Grupa została utworzona!", Toast.LENGTH_SHORT).show()
            groupViewModel.consumeGroupCreatedEvent()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            quickExpensePerson != null -> {
                val targetPerson = quickExpensePerson!!
                BackHandler(enabled = !isAppLocked) {
                    quickExpensePerson = null
                }

                QuickExpenseScreen(
                    person = targetPerson,
                    profileSettings = profileSettings,
                    onBackClick = { quickExpensePerson = null }
                )
            }

            editingExpense != null -> {
                val (targetGroup, targetExpense) = editingExpense
                val closeEditor = {
                    editingExpenseGroupId = null
                    editingExpenseId = null
                }
                BackHandler(enabled = !isAppLocked) { closeEditor() }

                AddExpenseRoute(
                    group = targetGroup,
                    userInitials = userInitials,
                    editingExpense = targetExpense,
                    onClose = closeEditor,
                    onSaved = {
                        closeEditor()
                        groupViewModel.loadGroups(silent = true, force = true)
                        settlementsViewModel.loadSettlements(silent = true, showRefreshing = false, force = true)
                        Toast.makeText(context, "Zapisano zmiany w wydatku", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            addingExpenseGroup != null -> {
                val targetGroup = addingExpenseGroup
                BackHandler(enabled = !isAppLocked) {
                    addingExpenseGroupId = null
                }

                AddExpenseRoute(
                    group = targetGroup,
                    userInitials = userInitials,
                    onClose = { addingExpenseGroupId = null },
                    onSaved = {
                        addingExpenseGroupId = null
                        expandedGroupIds = (expandedGroupIds + targetGroup.id).distinct()
                        groupViewModel.loadGroups(silent = true, force = true)
                        settlementsViewModel.loadSettlements(silent = true, showRefreshing = false, force = true)
                        Toast.makeText(context, "Dodano wydatek do grupy ${targetGroup.groupName}", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            editingParticipant != null -> {
                val (currentGroup, targetMember) = editingParticipant
                BackHandler(enabled = !isAppLocked) {
                    editingParticipantMember = null
                }

                EditParticipantScreen(
                    group = currentGroup,
                    member = targetMember,
                    onBackClick = {
                        editingParticipantMember = null
                        groupViewModel.loadGroups(silent = true)
                    },
                    onMemberUpdated = {
                        groupViewModel.loadGroups(silent = true)
                    },
                    onMemberRemoved = {
                        editingParticipantMember = null
                        groupViewModel.loadGroups(silent = true)
                    }
                )
            }

            addingParticipantGroup != null -> {
                val targetGroup = addingParticipantGroup
                BackHandler(enabled = !isAppLocked) {
                    addingParticipantGroupId = null
                }

                AddParticipantScreen(
                    group = targetGroup,
                    allGroups = groupsList,
                    savedFriends = savedFriends,
                    onBackClick = {
                        addingParticipantGroupId = null
                        groupViewModel.loadGroups(silent = true)
                    },
                    onRefreshGroup = { groupViewModel.loadGroups(silent = true) },
                    onAddParticipants = { count ->
                        addingParticipantGroupId = null
                        groupViewModel.loadGroups(silent = true)
                        Toast.makeText(context, "Dodano $count uczestników do grupy ${targetGroup.groupName}!", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            managingGroup != null -> {
                val currentGroup = managingGroup
                BackHandler(enabled = !isAppLocked) {
                    managingGroupId = null
                }

                GroupManagementScreen(
                    group = currentGroup,
                    userInitials = userInitials,
                    isSaving = groupUiState.isUpdatingGroup,
                    isDeleting = groupUiState.isDeletingGroup,
                    isLeaving = groupUiState.isLeavingGroup,
                    onBackClick = {
                        managingGroupId = null
                        groupViewModel.loadGroups(silent = true)
                    },
                    onRefreshGroup = { groupViewModel.loadGroups(silent = true) },
                    onAddParticipantClick = {
                        addingParticipantGroupId = currentGroup.id
                    },
                    onEditParticipantClick = { member ->
                        editingParticipantGroupId = currentGroup.id
                        editingParticipantMember = member
                    },
                    onSaveGroup = { name, description, emoji, currency, simplifyDebts ->
                        groupViewModel.updateGroup(
                            groupId = currentGroup.id,
                            name = name,
                            description = description,
                            emoji = emoji,
                            currency = currency,
                            simplifyDebts = simplifyDebts,
                            onSuccess = {
                                managingGroupId = null
                                settlementsViewModel.loadSettlements(silent = true, showRefreshing = false, force = true)
                                Toast.makeText(context, "Zapisano zmiany w grupie!", Toast.LENGTH_SHORT).show()
                            },
                            onError = { error ->
                                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                    onDeleteGroup = { groupId ->
                        groupViewModel.deleteGroup(
                            groupId = groupId,
                            onSuccess = {
                                managingGroupId = null
                                Toast.makeText(context, "Grupa została usunięta", Toast.LENGTH_SHORT).show()
                            },
                            onError = { error ->
                                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                    onLeaveGroup = { groupId ->
                        val targetGroup = groupViewModel.uiState.value.groups.find { it.id == groupId }
                        val isSoleMember = targetGroup == null || targetGroup.memberCount <= 1
                        groupViewModel.leaveGroup(
                            groupId = groupId,
                            onSuccess = {
                                managingGroupId = null
                                val message = if (isSoleMember) {
                                    "Grupa została usunięta (byłeś jedynym członkiem)"
                                } else {
                                    "Opuszczono grupę"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            },
                            onError = { error ->
                                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                )
            }

            showFriendsScreen -> {
                BackHandler(enabled = !isAppLocked) {
                    showFriendsScreen = false
                }

                FriendsScreen(
                    groups = groupsList,
                    currentUserId = currentUser?.id,
                    savedFriends = savedFriends,
                    onAddFriend = { record ->
                        savedFriends = UserFriendsPreferences.addFriend(context, currentUser?.id, record)
                    },
                    onRemoveFriend = { friendUserId ->
                        savedFriends = UserFriendsPreferences.removeFriend(context, currentUser?.id, friendUserId)
                    },
                    onBackClick = { showFriendsScreen = false },
                    onBrowseGroupsClick = {
                        showFriendsScreen = false
                        selected = NavDestination.GROUPS
                    }
                )
            }

            else -> {
                // Tablets, foldables and landscape get a side rail instead of the bottom bar
                val useNavigationRail = currentWindowWidth() != WindowWidth.Compact
                Row(modifier = Modifier.fillMaxSize().background(SurfaceBase)) {
                    if (useNavigationRail) {
                        SettlrNavigationRail(
                            selected = selected,
                            onDestinationSelected = { selected = it },
                            onAddExpenseClick = { showSelectGroupSheet = true }
                        )
                    }
                    Scaffold(
                        modifier = modifier.weight(1f),
                        containerColor = SurfaceBase,
                        contentWindowInsets = if (useNavigationRail) {
                            ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                        } else {
                            ScaffoldDefaults.contentWindowInsets
                        },
                        topBar = {
                            when (selected) {
                                NavDestination.GROUPS -> {
                                    GroupDashboardTopBar(
                                        userInitials = userInitials,
                                        avatarBitmap = avatarBitmap,
                                        unreadNotificationsCount = unreadNotificationsCount,
                                        onAddGroupClick = {
                                            showCreateGroupSheet = true
                                        },
                                        onJoinQrClick = handleJoinQrClick,
                                        onNotificationsClick = {
                                            showNotificationsSheet = true
                                        },
                                        onProfileClick = {
                                            selected = NavDestination.PROFILE
                                        }
                                    )
                                }
                                NavDestination.ACTIVITY -> {
                                    ActivityTopBar(
                                        userInitials = userInitials,
                                        avatarBitmap = avatarBitmap,
                                        unreadNotificationsCount = unreadNotificationsCount,
                                        onNotificationsClick = {
                                            showNotificationsSheet = true
                                        },
                                        onProfileClick = {
                                            selected = NavDestination.PROFILE
                                        }
                                    )
                                }
                                else -> {}
                            }
                        },
                        bottomBar = {
                            if (!useNavigationRail) {
                                BottomNavBar(
                                    selected = selected,
                                    onDestinationSelected = { selected = it },
                                    onAddExpenseClick = {
                                        showSelectGroupSheet = true
                                    }
                                )
                            }
                        }
                    ) { padding ->
                        // SaveableStateProvider preserves state for each tab (scroll position, expansions, forms)
                        saveableStateHolder.SaveableStateProvider(key = selected) {
                            when (selected) {
                                NavDestination.GROUPS -> {
                                    GroupDashboardScreen(
                                        modifier = Modifier.padding(padding),
                                        userInitials = userInitials,
                                        groups = groupsList,
                                        isLoading = groupUiState.isLoading,
                                        isRefreshing = groupUiState.isRefreshing,
                                        onRefresh = {
                                            groupViewModel.loadGroups(silent = true, showRefreshing = true)
                                        },
                                        listState = groupsListState,
                                        expandedGroupIds = expandedGroupIds,
                                        onToggleGroupExpand = { groupId ->
                                            expandedGroupIds = if (expandedGroupIds.contains(groupId)) {
                                                expandedGroupIds - groupId
                                            } else {
                                                expandedGroupIds + groupId
                                            }
                                        },
                                        onAddGroupClick = {
                                            showCreateGroupSheet = true
                                        },
                                        onJoinQrClick = handleJoinQrClick,
                                        onManageGroupClick = { group ->
                                            managingGroupId = group.id
                                        },
                                        onEditExpense = onEditExpense,
                                        onDeleteExpense = onDeleteExpense,
                                        onAddExpenseClick = { group ->
                                            if (group.canAddExpenses) {
                                                addingExpenseGroupId = group.id
                                            } else {
                                                Toast.makeText(context, "Rola obserwatora nie pozwala na dodawanie wydatków", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onSettleUpClick = { group ->
                                            if (!group.canAddExpenses) {
                                                Toast.makeText(context, "Rola obserwatora nie pozwala na rozliczanie", Toast.LENGTH_SHORT).show()
                                            } else if (!isResolvingSettleUp) {
                                                isResolvingSettleUp = true
                                                settlementsViewModel.resolvePayableCreditorsForGroup(group) { lookup ->
                                                    isResolvingSettleUp = false
                                                    when (lookup) {
                                                        is GroupSettleUpLookup.Ready -> {
                                                            if (lookup.creditors.size == 1) {
                                                                settlingPerson = lookup.creditors.single()
                                                            } else {
                                                                settleGroupCreditors = group to lookup.creditors
                                                            }
                                                        }
                                                        GroupSettleUpLookup.AllPendingApproval -> {
                                                            Toast.makeText(
                                                                context,
                                                                "Twoje spłaty w tej grupie czekają już na zatwierdzenie",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                        GroupSettleUpLookup.NoDebts -> {
                                                            Toast.makeText(
                                                                context,
                                                                "Brak zaległości do spłaty w tej grupie",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                        is GroupSettleUpLookup.Error -> {
                                                            Toast.makeText(context, lookup.message, Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onShareQrClick = { group ->
                                            if (group.inviteCode.isNotBlank()) {
                                                showingQrGroupId = group.id
                                            } else {
                                                Toast.makeText(context, "Kod zaproszenia został unieważniony", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onInviteFriendsClick = { group ->
                                            if (group.canAddParticipants) {
                                                addingParticipantGroupId = group.id
                                            } else {
                                                Toast.makeText(context, "Rola obserwatora nie pozwala na dodawanie uczestników", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                                NavDestination.PROFILE -> {
                                    ProfileScreen(
                                        currentUser = currentUser,
                                        modifier = Modifier.padding(padding),
                                        groupsCount = groupsList.size,
                                        friendsCount = totalFriendsCount,
                                        profileSettings = profileSettings,
                                        onProfileSettingsChanged = { profileSettings = it },
                                        onUpdateAccountProfile = onUpdateAccountProfile,
                                        onUpdateEmail = onUpdateEmail,
                                        onUpdatePassword = onUpdatePassword,
                                        onLogout = onLogout,
                                        onDeleteAccount = onDeleteAccount,
                                        onManageGroupsClick = {
                                            selected = NavDestination.GROUPS
                                        },
                                        onFriendsClick = {
                                            showFriendsScreen = true
                                        }
                                    )
                                }
                                NavDestination.ACTIVITY -> {
                                    ActivityScreen(
                                        modifier = Modifier.padding(padding),
                                        groups = groupsList,
                                        profileSettings = profileSettings,
                                        isLoading = groupUiState.isLoading,
                                        isRefreshing = groupUiState.isRefreshing,
                                        onRefresh = {
                                            groupViewModel.loadGroups(silent = true, showRefreshing = true)
                                        },
                                        onNavigateToGroup = { groupId ->
                                            expandedGroupIds = listOf(groupId)
                                            pendingScrollToGroupId = groupId
                                            selected = NavDestination.GROUPS
                                        },
                                        onEditExpense = onEditExpense,
                                        onDeleteExpense = onDeleteExpense
                                    )
                                }
                                NavDestination.SETTLEMENTS -> {
                                    SettlementsScreen(
                                        modifier = Modifier.padding(padding),
                                        viewModel = settlementsViewModel,
                                        onGroupsRefreshed = {
                                            groupViewModel.loadGroups(silent = true)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Select group for a new expense
                if (!isAppLocked && showSelectGroupSheet) {
                    SelectExpenseGroupBottomSheet(
                        groups = groupsList.filter { it.canAddExpenses },
                        quickPeople = quickPeople,
                        onDismissRequest = { showSelectGroupSheet = false },
                        onGroupSelected = { chosenGroup ->
                            showSelectGroupSheet = false
                            if (chosenGroup.canAddExpenses) {
                                addingExpenseGroupId = chosenGroup.id
                            } else {
                                Toast.makeText(context, "Rola obserwatora nie pozwala na dodawanie wydatków", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onQuickPersonSelected = { person ->
                            showSelectGroupSheet = false
                            quickExpensePerson = person
                        }
                    )
                }

                // Create a new group
                if (!isAppLocked && showCreateGroupSheet) {
                    CreateGroupBottomSheet(
                        isCreating = groupUiState.isCreatingGroup,
                        initialCurrency = profileSettings.defaultCurrency,
                        onDismissRequest = { showCreateGroupSheet = false },
                        onCreateGroup = { name, description, emoji, currency ->
                            groupViewModel.createGroup(
                                name = name,
                                description = description,
                                emoji = emoji,
                                currency = currency
                            )
                        }
                    )
                }

                // Group QR code presentation dialog
                if (!isAppLocked && showingQrGroup != null) {
                    val currentGroup = showingQrGroup
                    if (currentGroup.inviteCode.isNotBlank()) {
                        GroupQrCodeDialog(
                            group = currentGroup,
                            onDismissRequest = {
                                showingQrGroupId = null
                                groupViewModel.loadGroups(silent = true)
                            }
                        )
                    } else {
                        showingQrGroupId = null
                    }
                }

                // Join group via QR code or invite link dialog
                if (!isAppLocked && showJoinQrDialog) {
                    JoinGroupQrDialog(
                        onDismissRequest = { showJoinQrDialog = false },
                        onJoinGroup = { codeOrUrl ->
                            showJoinQrDialog = false
                            groupViewModel.joinGroup(
                                groupIdOrLink = codeOrUrl,
                                onSuccess = { joined ->
                                    Toast.makeText(context, "Dołączono do grupy: ${joined.groupName}", Toast.LENGTH_SHORT).show()
                                },
                                onError = { error ->
                                    Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    )
                }

                // In-app notifications sheet
                if (!isAppLocked && showNotificationsSheet) {
                    NotificationsBottomSheet(
                        notifications = notificationsList,
                        notificationsEnabled = profileSettings.pushNotificationsEnabled,
                        onMarkAsRead = { notificationId ->
                            notificationsList = notificationsList.map {
                                if (it.id == notificationId) it.copy(isRead = true) else it
                            }
                            coroutineScope.launch {
                                notificationRepository.markAsRead(notificationId)
                            }
                        },
                        onMarkAllAsRead = {
                            notificationsList = notificationsList.map { it.copy(isRead = true) }
                            coroutineScope.launch {
                                notificationRepository.markAllAsRead()
                            }
                        },
                        onDismiss = { showNotificationsSheet = false }
                    )
                }

                // Group "Settle up" creditor picker and settle-up sheet
                if (!isAppLocked) {
                    settleGroupCreditors?.let { (targetGroup, creditors) ->
                        SelectSettleCreditorBottomSheet(
                            group = targetGroup,
                            creditors = creditors,
                            onDismissRequest = { settleGroupCreditors = null },
                            onCreditorSelected = { person ->
                                settleGroupCreditors = null
                                settlingPerson = person
                            }
                        )
                    }

                    SettleUpSheetHost(
                        person = settlingPerson,
                        viewModel = settlementsViewModel,
                        onDismiss = { settlingPerson = null },
                        onSettled = {
                            groupViewModel.loadGroups(silent = true)
                            settlementsViewModel.loadSettlements(silent = true, showRefreshing = false)
                        }
                    )
                }
            }
        }

        if (isAppLocked && profileSettings.biometricsEnabled) {
            BackHandler {
                // Consume back navigation while biometric lock overlay is active
            }
            BiometricLockOverlay(
                onUnlockClick = triggerBiometricUnlock,
                onLogoutClick = {
                    isAppLocked = false
                    biometricLockError = null
                    onLogout()
                },
                errorMessage = biometricLockError
            )
        }
    }
}

// Keyed (not positional) so adding or reordering a field cannot silently shift the others;
// an empty map stands for "no screen open".
private val GroupMemberItemSaver = mapSaver<GroupMemberItem?>(
    save = { member ->
        member?.let {
            mapOf(
                "userId" to it.userId,
                "name" to it.name,
                "detail" to it.detail,
                "initials" to it.initials,
                "role" to it.role,
                "isCurrentUser" to it.isCurrentUser,
                "canRemove" to it.canRemove,
                "canEditRole" to it.canEditRole,
                "joinedAt" to it.joinedAt
            )
        } ?: emptyMap()
    },
    restore = { values ->
        if (values.isEmpty()) {
            null
        } else {
            GroupMemberItem(
                userId = values["userId"] as String,
                name = values["name"] as String,
                detail = values["detail"] as String,
                initials = values["initials"] as String,
                role = values["role"] as String,
                isCurrentUser = values["isCurrentUser"] as Boolean,
                canRemove = values["canRemove"] as Boolean,
                canEditRole = values["canEditRole"] as Boolean,
                joinedAt = values["joinedAt"] as String?
            )
        }
    }
)

private val QuickPersonItemSaver = mapSaver<QuickPersonItem?>(
    save = { person ->
        person?.let {
            mapOf(
                "userId" to it.userId,
                "name" to it.name,
                "initial" to it.initial,
                "balanceText" to it.balanceText,
                "balanceColor" to it.balanceColor.toArgb()
            )
        } ?: emptyMap()
    },
    restore = { values ->
        if (values.isEmpty()) {
            null
        } else {
            QuickPersonItem(
                userId = values["userId"] as String,
                name = values["name"] as String,
                initial = values["initial"] as String,
                balanceText = values["balanceText"] as String,
                balanceColor = Color(values["balanceColor"] as Int)
            )
        }
    }
)
