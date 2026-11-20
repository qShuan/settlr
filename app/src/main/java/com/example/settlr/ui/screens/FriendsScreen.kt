package com.example.settlr.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.FriendItem
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.SavedFriendRecord
import com.example.settlr.data.model.collectFriendSharedGroups
import com.example.settlr.data.model.filterFriendItems
import com.example.settlr.data.model.mergeFriendItems
import com.example.settlr.data.model.toSavedFriendRecord
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.ui.components.CountBadge
import com.example.settlr.ui.components.PersonRowSkeleton
import com.example.settlr.ui.components.SearchInputField
import com.example.settlr.ui.components.SkeletonBox
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import kotlinx.coroutines.delay
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.adaptiveContentWidth

/**
 * Friends directory combining shared-group contacts, manually added friends,
 * and live Settlr user search with quick adding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    groups: List<GroupDashboardState>,
    currentUserId: String?,
    savedFriends: List<SavedFriendRecord> = emptyList(),
    onAddFriend: (SavedFriendRecord) -> Unit = {},
    onRemoveFriend: (String) -> Unit = {},
    onBackClick: () -> Unit,
    onBrowseGroupsClick: () -> Unit = onBackClick,
    modifier: Modifier = Modifier,
    groupRepository: GroupRepository = remember { GroupRepository() }
) {
    val context = LocalContext.current
    val sharedGroupsByUserId = remember(groups, currentUserId) {
        collectFriendSharedGroups(groups, currentUserId)
    }
    val allKnownUserIds = remember(sharedGroupsByUserId, savedFriends, currentUserId) {
        (sharedGroupsByUserId.keys + savedFriends.map { it.userId })
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
    }

    var profilesByUserId by remember { mutableStateOf<Map<String, UserSearchResultDto>>(emptyMap()) }
    var isLoadingProfiles by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<UserSearchResultDto>>(emptyList()) }
    var isSearchingRemote by remember { mutableStateOf(false) }
    var remoteSearchError by remember { mutableStateOf<String?>(null) }
    var selectedFriend by remember { mutableStateOf<FriendItem?>(null) }

    LaunchedEffect(allKnownUserIds) {
        if (allKnownUserIds.isEmpty()) {
            profilesByUserId = emptyMap()
            isLoadingProfiles = false
        } else {
            isLoadingProfiles = true
            profilesByUserId = groupRepository.getUsersByIdsMap(allKnownUserIds)
            isLoadingProfiles = false
        }
    }

    LaunchedEffect(searchQuery, currentUserId) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            remoteResults = emptyList()
            isSearchingRemote = false
            remoteSearchError = null
            return@LaunchedEffect
        }
        isSearchingRemote = true
        remoteSearchError = null
        delay(300)
        val result = groupRepository.searchUsers(trimmed, limit = 5)
        isSearchingRemote = false
        result.fold(
            onSuccess = { users ->
                remoteResults = users.filter { it.id != currentUserId }
            },
            onFailure = { error ->
                remoteResults = emptyList()
                remoteSearchError = error.localizedMessage ?: "Błąd wyszukiwania"
            }
        )
    }

    val allFriends = remember(sharedGroupsByUserId, savedFriends, profilesByUserId, currentUserId) {
        mergeFriendItems(
            sharedGroupsByUserId = sharedGroupsByUserId,
            savedFriends = savedFriends,
            profilesByUserId = profilesByUserId,
            currentUserId = currentUserId
        )
    }
    val friendIds = remember(allFriends) { allFriends.map { it.userId }.toSet() }
    val filteredFriends = remember(allFriends, searchQuery) {
        filterFriendItems(allFriends, searchQuery)
    }
    val showRemoteSearch = searchQuery.isNotBlank()

    Scaffold(
        modifier = modifier,
        containerColor = SurfaceBase,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Znajomi",
                        color = OnSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Wróć",
                            tint = OnSurface
                        )
                    }
                },
                actions = {
                    CountBadge(
                        count = allFriends.size,
                        modifier = Modifier.padding(end = 16.dp),
                        fontSize = 13.sp
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceBase)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .adaptiveContentWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Znajdź lub wpisz dane kontaktu",
                        color = OnSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    SearchInputField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Imię, e-mail lub nick..."
                    )

                    if (showRemoteSearch) {
                        val visibleResults = remoteResults.take(5)
                        val count = visibleResults.size
                        val countLabel = when (count) {
                            1 -> "1 WYNIK"
                            in 2..4 -> "$count WYNIKI"
                            else -> "$count WYNIKÓW"
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Wyniki wyszukiwania",
                                    color = OnSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSearchingRemote) {
                                    SkeletonBox(
                                        modifier = Modifier
                                            .width(64.dp)
                                            .height(14.dp),
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                } else {
                                    Text(
                                        text = countLabel,
                                        color = ElectricEmerald,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }

                            when {
                                isSearchingRemote && visibleResults.isEmpty() -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        repeat(2) {
                                            PersonRowSkeleton()
                                        }
                                    }
                                }
                                remoteSearchError != null -> {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = remoteSearchError!!,
                                                color = OnSurfaceMuted,
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                                visibleResults.isEmpty() -> {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Brak pasujących użytkowników w bazie",
                                                color = OnSurfaceMuted,
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        visibleResults.forEach { user ->
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                                            ) {
                                                SearchUserResultRow(
                                                    user = user,
                                                    isAlreadyFriend = friendIds.contains(user.id),
                                                    onAddClick = {
                                                        onAddFriend(user.toSavedFriendRecord())
                                                        Toast.makeText(
                                                            context,
                                                            "Dodano ${user.bestName} do znajomych",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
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

            if (allFriends.isNotEmpty()) {
                item {
                    Text(
                        text = if (showRemoteSearch) "Twoi znajomi (${filteredFriends.size})" else "Twoi znajomi",
                        color = OnSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            when {
                isLoadingProfiles && allFriends.isNotEmpty() -> {
                    items(3) {
                        PersonRowSkeleton()
                    }
                }
                allFriends.isEmpty() && !showRemoteSearch -> {
                    item {
                        EmptyFriendsCard(onBrowseGroupsClick = onBrowseGroupsClick)
                    }
                }
                allFriends.isNotEmpty() && filteredFriends.isEmpty() && !showRemoteSearch -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SettlrShapes.Card)
                                .background(SurfaceContainer)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Brak znajomych pasujących do „$searchQuery”",
                                color = OnSurfaceVariant,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                filteredFriends.isNotEmpty() -> {
                    items(filteredFriends, key = { it.userId }) { friend ->
                        FriendRowCard(
                            friend = friend,
                            onClick = { selectedFriend = friend }
                        )
                    }
                }
            }
        }
    }

    selectedFriend?.let { friend ->
        AlertDialog(
            onDismissRequest = { selectedFriend = null },
            containerColor = SurfaceContainer,
            title = {
                Text(
                    text = friend.name,
                    color = OnSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (friend.detail.isNotBlank()) {
                        Text(
                            text = friend.detail,
                            color = OnSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                    if (friend.sharedGroups.isEmpty()) {
                        Text(
                            text = "Brak wspólnych grup — dodano do listy znajomych.",
                            color = OnSurfaceMuted,
                            fontSize = 13.sp
                        )
                    } else {
                        Text(
                            text = "Wspólne grupy (${friend.sharedGroups.size}):",
                            color = OnSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            friend.sharedGroups.forEach { group ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceContainerHigh)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = group.emoji.ifBlank { "👥" },
                                            fontSize = 16.sp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = group.groupName,
                                            color = OnSurface,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = group.currency,
                                        color = ElectricEmerald,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedFriend = null }) {
                    Text(text = "Zamknij", color = ElectricEmerald, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = if (friend.isManuallyAdded) {
                {
                    TextButton(
                        onClick = {
                            onRemoveFriend(friend.userId)
                            selectedFriend = null
                            Toast.makeText(
                                context,
                                "Usunięto ${friend.name} ze znajomych",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) {
                        Text(text = "Usuń ze znajomych", color = ExpenseRed)
                    }
                }
            } else {
                null
            }
        )
    }
}

@Composable
private fun SearchUserResultRow(
    user: UserSearchResultDto,
    isAlreadyFriend: Boolean,
    onAddClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isAlreadyFriend, onClick = onAddClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SurfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = user.initials,
                        color = ElectricEmerald,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = user.bestName,
                        color = OnSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (user.detail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = user.detail,
                            color = OnSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isAlreadyFriend) AccentGreenContainer else SurfaceContainerHighest)
                    .clickable(enabled = !isAlreadyFriend, onClick = onAddClick)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isAlreadyFriend) Icons.Default.Check else Icons.Outlined.PersonAdd,
                        contentDescription = null,
                        tint = if (isAlreadyFriend) ElectricEmerald else OnSurface,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isAlreadyFriend) "Dodano" else "Dodaj",
                        color = if (isAlreadyFriend) ElectricEmerald else OnSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FriendRowCard(
    friend: FriendItem,
    onClick: () -> Unit
) {
    val subtitle = remember(friend.sharedGroups) {
        if (friend.sharedGroups.isEmpty()) {
            "Dodany znajomy"
        } else {
            friend.sharedGroups.joinToString(" • ") { "${it.emoji.ifBlank { "👥" }} ${it.groupName}" }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SettlrShapes.Card)
            .background(SurfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(SurfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = friend.initials,
                color = ElectricEmerald,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = friend.name,
                color = OnSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (friend.detail.isNotBlank()) {
                Text(
                    text = friend.detail,
                    color = OnSurfaceMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = subtitle,
                color = OnSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Szczegóły znajomego",
            tint = OnSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun EmptyFriendsCard(
    onBrowseGroupsClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SettlrShapes.Card)
            .background(SurfaceContainer)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AccentGreenContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Group,
                contentDescription = null,
                tint = ElectricEmerald,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = "Brak znajomych",
            color = OnSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Wpisz imię, nick lub e-mail powyżej, aby dodać znajomych, albo dołącz do wspólnej grupy.",
            color = OnSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onBrowseGroupsClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricEmerald,
                contentColor = DarkButtonText
            ),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = "Przejdź do grup",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}
