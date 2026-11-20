package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import com.example.settlr.data.local.BiometricAvailability
import com.example.settlr.data.local.BiometricLockController
import com.example.settlr.data.local.UserFriendsPreferences
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.local.authenticateWithBiometrics
import com.example.settlr.data.local.checkBiometricAvailability
import com.example.settlr.data.local.shouldLockOnForegroundResume
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.canAddExpenses
import com.example.settlr.data.model.canAddParticipants
import com.example.settlr.data.model.inviteCode
import com.example.settlr.data.model.buildQuickExpenseCandidates
import com.example.settlr.data.model.collectFriendSharedGroups
import com.example.settlr.data.model.countUniqueFriends
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.ProfileRepository
import com.example.settlr.ui.components.BiometricLockOverlay
import com.example.settlr.ui.components.BottomNavBar
import com.example.settlr.ui.components.CreateGroupBottomSheet
import com.example.settlr.ui.components.GroupQrCodeDialog
import com.example.settlr.ui.components.JoinGroupQrDialog
import com.example.settlr.ui.components.NavDestination
import com.example.settlr.ui.components.QuickPersonItem
import com.example.settlr.ui.components.SelectExpenseGroupBottomSheet
import com.example.settlr.ui.theme.AccentGreen
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.viewmodels.GroupViewModel

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    currentUser: SupabaseUser? = null,
    sessionToken: String? = null,
    requireInitialBiometricUnlock: Boolean = false,
    onUpdateAccountProfile: (String, String, (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onUpdateEmail: (String, String, (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onUpdatePassword: (String, String, String, (Result<String>) -> Unit) -> Unit = { _, _, _, _ -> },
    onLogout: () -> Unit = {}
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
    var showSelectGroupSheet by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var showFriendsScreen by rememberSaveable { mutableStateOf(false) }
    var managingGroup by remember { mutableStateOf<GroupDashboardState?>(null) }
    var editingParticipant by remember { mutableStateOf<Pair<GroupDashboardState, GroupMemberItem>?>(null) }
    var addingParticipantGroup by remember { mutableStateOf<GroupDashboardState?>(null) }
    var showingQrGroup by remember { mutableStateOf<GroupDashboardState?>(null) }
    var showJoinQrDialog by remember { mutableStateOf(false) }
    var addingExpenseGroup by remember { mutableStateOf<GroupDashboardState?>(null) }
    var quickExpensePerson by remember { mutableStateOf<QuickPersonItem?>(null) }
    val groupRepository = remember { GroupRepository() }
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
    val groupsListState = rememberLazyListState()

    // GroupViewModel, loads groups from Supabase
    val groupViewModel: GroupViewModel = viewModel()
    val groupUiState by groupViewModel.uiState.collectAsState()

    val handleJoinQrClick = {
        showJoinQrDialog = true
    }

    // Load groups once unlocked and reload automatically if the restored access token is refreshed
    LaunchedEffect(currentUser?.id, sessionToken, isAppLocked) {
        if (!isAppLocked) {
            groupViewModel.loadGroups()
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
    val lifecycleOwner = LocalLifecycleOwner.current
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
                    groupViewModel.loadGroups(silent = true)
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
    LaunchedEffect(showingQrGroup) {
        if (showingQrGroup != null) {
            while (true) {
                delay(2000)
                groupViewModel.loadGroups(silent = true)
            }
        }
    }

    // The live group list from the backend (replaces old mock defaultGroupsList())
    val groupsList = groupUiState.groups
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
                balanceColor = if (candidate.isFriend) AccentGreen else TextSecondary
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

            addingExpenseGroup != null -> {
                val targetGroup = groupsList.find { it.id == addingExpenseGroup?.id } ?: addingExpenseGroup!!
                BackHandler(enabled = !isAppLocked) {
                    addingExpenseGroup = null
                }

                AddExpenseRoute(
                    group = targetGroup,
                    userInitials = userInitials,
                    onClose = { addingExpenseGroup = null },
                    onSaved = {
                        addingExpenseGroup = null
                        expandedGroupIds = (expandedGroupIds + targetGroup.id).distinct()
                        groupViewModel.loadGroups(silent = true)
                        Toast.makeText(context, "Dodano wydatek do grupy ${targetGroup.groupName}", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            editingParticipant != null -> {
                val (targetGroup, targetMember) = editingParticipant!!
                val currentGroup = groupsList.find { it.id == targetGroup.id } ?: targetGroup
                BackHandler(enabled = !isAppLocked) {
                    editingParticipant = null
                }

                EditParticipantScreen(
                    group = currentGroup,
                    member = targetMember,
                    onBackClick = {
                        editingParticipant = null
                        groupViewModel.loadGroups(silent = true)
                    },
                    onMemberUpdated = {
                        groupViewModel.loadGroups(silent = true)
                    },
                    onMemberRemoved = {
                        editingParticipant = null
                        groupViewModel.loadGroups(silent = true)
                    }
                )
            }

            addingParticipantGroup != null -> {
                val targetGroup = groupsList.find { it.id == addingParticipantGroup?.id } ?: addingParticipantGroup!!
                BackHandler(enabled = !isAppLocked) {
                    addingParticipantGroup = null
                }

                AddParticipantScreen(
                    group = targetGroup,
                    allGroups = groupsList,
                    savedFriends = savedFriends,
                    onBackClick = {
                        addingParticipantGroup = null
                        groupViewModel.loadGroups(silent = true)
                    },
                    onRefreshGroup = { groupViewModel.loadGroups(silent = true) },
                    onAddParticipants = { count ->
                        addingParticipantGroup = null
                        groupViewModel.loadGroups(silent = true)
                        Toast.makeText(context, "Dodano $count uczestników do grupy ${targetGroup.groupName}!", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            managingGroup != null -> {
                val currentGroup = groupsList.find { it.id == managingGroup?.id } ?: managingGroup!!
                BackHandler(enabled = !isAppLocked) {
                    managingGroup = null
                }

                GroupManagementScreen(
                    group = currentGroup,
                    userInitials = userInitials,
                    isSaving = groupUiState.isUpdatingGroup,
                    isDeleting = groupUiState.isDeletingGroup,
                    isLeaving = groupUiState.isLeavingGroup,
                    onBackClick = {
                        managingGroup = null
                        groupViewModel.loadGroups(silent = true)
                    },
                    onRefreshGroup = { groupViewModel.loadGroups(silent = true) },
                    onAddParticipantClick = {
                        addingParticipantGroup = currentGroup
                    },
                    onEditParticipantClick = { member ->
                        editingParticipant = currentGroup to member
                    },
                    onSaveGroup = { name, description, emoji, currency ->
                        groupViewModel.updateGroup(
                            groupId = currentGroup.id,
                            name = name,
                            description = description,
                            emoji = emoji,
                            currency = currency,
                            onSuccess = {
                                managingGroup = null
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
                                managingGroup = null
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
                                managingGroup = null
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
                Scaffold(
                    modifier = modifier,
                    containerColor = Background,
        topBar = {
            when (selected) {
                NavDestination.GROUPS -> {
                    GroupDashboardTopBar(
                        userInitials = userInitials,
                        avatarBitmap = avatarBitmap,
                        onAddGroupClick = {
                            showCreateGroupSheet = true
                        },
                        onJoinQrClick = handleJoinQrClick,
                        onProfileClick = {
                            selected = NavDestination.PROFILE
                        }
                    )
                }
                NavDestination.ACTIVITY -> {
                    ActivityTopBar(
                        userInitials = userInitials,
                        avatarBitmap = avatarBitmap,
                        onNotificationsClick = { /* TODO */ },
                        onProfileClick = {
                            selected = NavDestination.PROFILE
                        }
                    )
                }
                else -> {}
            }
        },
        bottomBar = {
            BottomNavBar(
                selected = selected,
                onDestinationSelected = { selected = it },
                onAddExpenseClick = {
                    showSelectGroupSheet = true
                }
            )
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
                            managingGroup = group
                        },
                        onAddExpenseClick = { group ->
                            if (group.canAddExpenses) {
                                addingExpenseGroup = group
                            } else {
                                Toast.makeText(context, "Rola obserwatora nie pozwala na dodawanie wydatków", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onSettleUpClick = { group ->
                            if (group.canAddExpenses) {
                                Toast.makeText(context, "Rozliczanie: ${group.groupName}...", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Rola obserwatora nie pozwala na rozliczanie", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onScanOcrClick = { group ->
                            if (group.canAddExpenses) {
                                Toast.makeText(context, "Skanowanie paragonu dla: ${group.groupName}", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Rola obserwatora nie pozwala na dodawanie wydatków", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onShareQrClick = { group ->
                            if (group.inviteCode.isNotBlank()) {
                                showingQrGroup = group
                            } else {
                                Toast.makeText(context, "Kod zaproszenia został unieważniony", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onInviteFriendsClick = { group ->
                            if (group.canAddParticipants) {
                                addingParticipantGroup = group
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
                        isLoading = groupUiState.isLoading
                    )
                }
                NavDestination.SETTLEMENTS -> {
                    SettlementsScreen(
                        modifier = Modifier.padding(padding),
                        onGroupsRefreshed = {
                            groupViewModel.loadGroups(silent = true)
                        }
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = selected.label, color = TextSecondary)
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
                    addingExpenseGroup = chosenGroup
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
        val currentGroup = groupsList.find { it.id == showingQrGroup?.id } ?: showingQrGroup!!
        if (currentGroup.inviteCode.isNotBlank()) {
            GroupQrCodeDialog(
                group = currentGroup,
                onDismissRequest = {
                    showingQrGroup = null
                    groupViewModel.loadGroups(silent = true)
                }
            )
        } else {
            showingQrGroup = null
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
