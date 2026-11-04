package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.ui.components.BottomNavBar
import com.example.settlr.ui.components.NavDestination
import com.example.settlr.ui.components.SelectExpenseGroupBottomSheet
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.TextSecondary

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    currentUser: SupabaseUser? = null
) {
    val context = LocalContext.current
    val userInitials = currentUser?.initials ?: "WZ"
    var selected by rememberSaveable { mutableStateOf(NavDestination.GROUPS) }
    var showSelectGroupSheet by remember { mutableStateOf(false) }

    // State preserved across bottom bar tab switches
    val saveableStateHolder = rememberSaveableStateHolder()
    val groupsListState = rememberLazyListState()

    var groupsList by remember {
        mutableStateOf(defaultGroupsList())
    }
    var expandedGroupIds by rememberSaveable {
        mutableStateOf(listOf(groupsList.firstOrNull()?.id ?: "1"))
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
                            Toast.makeText(context, "Tworzenie nowej grupy...", Toast.LENGTH_SHORT).show()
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
}
