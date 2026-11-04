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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.ui.components.BottomNavBar
import com.example.settlr.ui.components.CreateGroupBottomSheet
import com.example.settlr.ui.components.NavDestination
import com.example.settlr.ui.components.SelectExpenseGroupBottomSheet
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.viewmodels.GroupViewModel

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    currentUser: SupabaseUser? = null
) {
    val context = LocalContext.current
    val userInitials = currentUser?.initials ?: "WZ"
    var selected by rememberSaveable { mutableStateOf(NavDestination.GROUPS) }
    var showSelectGroupSheet by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var managingGroup by remember { mutableStateOf<GroupDashboardState?>(null) }

    // State preserved across bottom bar tab switches
    val saveableStateHolder = rememberSaveableStateHolder()
    val groupsListState = rememberLazyListState()

    // GroupViewModel, loads groups from Supabase
    val groupViewModel: GroupViewModel = viewModel()
    val groupUiState by groupViewModel.uiState.collectAsState()

    // Load groups from the backend when the screen first appears
    LaunchedEffect(Unit) {
        groupViewModel.loadGroups()
    }

    // The live group list from the backend (replaces old mock defaultGroupsList())
    val groupsList = groupUiState.groups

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

    // If managing a group, show the GroupManagementScreen
    if (managingGroup != null) {
        val currentGroup = managingGroup!!
        BackHandler {
            managingGroup = null
        }

        GroupManagementScreen(
            group = currentGroup,
            userInitials = userInitials,
            isSaving = groupUiState.isUpdatingGroup,
            isDeleting = groupUiState.isDeletingGroup,
            isLeaving = groupUiState.isLeavingGroup,
            onBackClick = { managingGroup = null },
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

    Scaffold(
        modifier = modifier,
        containerColor = Background,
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
                        onManageGroupClick = { group ->
                            managingGroup = group
                        },
                        onAddExpenseClick = { group ->
                            Toast.makeText(context, "Przejście do ekranu wydatku dla grupy: ${group.groupName}", Toast.LENGTH_SHORT).show()
                        },
                        onSettleUpClick = { group ->
                            Toast.makeText(context, "Rozliczanie: ${group.groupName}...", Toast.LENGTH_SHORT).show()
                        },
                        onScanOcrClick = { group ->
                            Toast.makeText(context, "Skanowanie paragonu dla: ${group.groupName}", Toast.LENGTH_SHORT).show()
                        },
                        onShareQrClick = { group ->
                            Toast.makeText(context, "Kod QR: ${group.groupName}", Toast.LENGTH_SHORT).show()
                        },
                        onInviteFriendsClick = { group ->
                            Toast.makeText(context, "Zaproś znajomych do ${group.groupName}", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(
                    context,
                    "Przejście do ekranu wydatku dla grupy: ${chosenGroup.groupName}",
                    Toast.LENGTH_SHORT
                ).show()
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
}
