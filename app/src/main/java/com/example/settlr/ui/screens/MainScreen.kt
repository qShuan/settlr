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
import com.example.settlr.data.local.UserFriendsPreferences
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.collectFriendSharedGroups
import com.example.settlr.data.model.countUniqueFriends
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.repository.ProfileRepository
import com.example.settlr.ui.components.BottomNavBar
import com.example.settlr.ui.components.CreateGroupBottomSheet
import com.example.settlr.ui.components.GroupQrCodeDialog
import com.example.settlr.ui.components.JoinGroupQrDialog
import com.example.settlr.ui.components.startGoogleQrScanner
import com.example.settlr.ui.components.NavDestination
import com.example.settlr.ui.components.SelectExpenseGroupBottomSheet
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.viewmodels.GroupViewModel

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    currentUser: SupabaseUser? = null,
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
    var addingParticipantGroup by remember { mutableStateOf<GroupDashboardState?>(null) }
    var showingQrGroup by remember { mutableStateOf<GroupDashboardState?>(null) }
    var showJoinQrDialog by remember { mutableStateOf(false) }
    var addingExpenseGroup by remember { mutableStateOf<GroupDashboardState?>(null) }

    // State preserved across bottom bar tab switches
    val saveableStateHolder = rememberSaveableStateHolder()
    val groupsListState = rememberLazyListState()

    // GroupViewModel, loads groups from Supabase
    val groupViewModel: GroupViewModel = viewModel()
    val groupUiState by groupViewModel.uiState.collectAsState()

    val handleJoinQrClick = {
        startGoogleQrScanner(
            context = context,
            onSuccess = { scanned ->
                groupViewModel.joinGroup(
                    groupIdOrLink = scanned,
                    onSuccess = { joined ->
                        Toast.makeText(context, "Dołączono do grupy: ${joined.groupName}", Toast.LENGTH_SHORT).show()
                    },
                    onError = { error ->
                        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                    }
                )
            },
            onFailure = { err ->
                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                showJoinQrDialog = true
            }
        )
    }

    // Load groups from the backend when the screen first appears
    LaunchedEffect(Unit) {
        groupViewModel.loadGroups()
    }

    // Sync the user's avatar from Supabase Storage / public.users when the signed-in user changes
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
        }
    }

    // Refresh groups silently whenever the app resumes into foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                groupViewModel.loadGroups(silent = true)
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

    // If adding an expense to a group, show the AddExpenseScreen
    if (addingExpenseGroup != null) {
        val targetGroup = groupsList.find { it.id == addingExpenseGroup?.id } ?: addingExpenseGroup!!
        BackHandler {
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
        return
    }

    // If adding a participant to a group, show the AddParticipantScreen
    if (addingParticipantGroup != null) {
        val targetGroup = groupsList.find { it.id == addingParticipantGroup?.id } ?: addingParticipantGroup!!
        BackHandler {
            addingParticipantGroup = null
        }

        AddParticipantScreen(
            group = targetGroup,
            userInitials = userInitials,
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
        return
    }

    // If managing a group, show the GroupManagementScreen
    if (managingGroup != null) {
        val currentGroup = groupsList.find { it.id == managingGroup?.id } ?: managingGroup!!
        BackHandler {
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
        return
    }

    // Friends directory screen opened from Profile -> Znajomi
    if (showFriendsScreen) {
        BackHandler {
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
        return
    }

    Scaffold(
        modifier = modifier,
        containerColor = Background,
        topBar = {
            if (selected == NavDestination.GROUPS) {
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
                            addingExpenseGroup = group
                        },
                        onSettleUpClick = { group ->
                            Toast.makeText(context, "Rozliczanie: ${group.groupName}...", Toast.LENGTH_SHORT).show()
                        },
                        onScanOcrClick = { group ->
                            Toast.makeText(context, "Skanowanie paragonu dla: ${group.groupName}", Toast.LENGTH_SHORT).show()
                        },
                        onShareQrClick = { group ->
                            showingQrGroup = group
                        },
                        onInviteFriendsClick = { group ->
                            addingParticipantGroup = group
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
                        onLogout = onLogout,
                        onManageGroupsClick = {
                            selected = NavDestination.GROUPS
                        },
                        onFriendsClick = {
                            showFriendsScreen = true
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
    if (showSelectGroupSheet) {
        SelectExpenseGroupBottomSheet(
            groups = groupsList,
            onDismissRequest = { showSelectGroupSheet = false },
            onGroupSelected = { chosenGroup ->
                showSelectGroupSheet = false
                addingExpenseGroup = chosenGroup
            },
            onQuickPersonSelected = { personName ->
                showSelectGroupSheet = false
                Toast.makeText(
                    context,
                    "Przejście do ekranu wydatku 1-na-1 z: $personName",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // Create a new group
    if (showCreateGroupSheet) {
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
    if (showingQrGroup != null) {
        val currentGroup = groupsList.find { it.id == showingQrGroup?.id } ?: showingQrGroup!!
        GroupQrCodeDialog(
            group = currentGroup,
            onDismissRequest = {
                showingQrGroup = null
                groupViewModel.loadGroups(silent = true)
            }
        )
    }

    // Join group via QR code or invite link dialog
    if (showJoinQrDialog) {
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
