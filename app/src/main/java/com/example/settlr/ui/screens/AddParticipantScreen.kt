package com.example.settlr.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.core.content.ContextCompat
import com.example.settlr.data.local.BiometricLockController
import com.example.settlr.data.local.readPickedPhoneContact
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.PickedPhoneContact
import com.example.settlr.data.model.SavedFriendRecord
import com.example.settlr.data.model.buildContactSearchQueries
import com.example.settlr.data.model.buildGroupInviteMessage
import com.example.settlr.data.model.buildRecentParticipantCandidates
import com.example.settlr.data.model.collectFriendSharedGroups
import com.example.settlr.data.model.inviteCode
import com.example.settlr.data.model.normalizePhoneForSmsUri
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.ui.components.GroupQrCodeDialog
import com.example.settlr.ui.components.SearchInputField
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.PillBorder
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.MaxFormWidth
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.adaptiveContentWidth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddParticipantScreen(
    group: GroupDashboardState,
    modifier: Modifier = Modifier,
    allGroups: List<GroupDashboardState> = emptyList(),
    savedFriends: List<SavedFriendRecord> = emptyList(),
    groupRepository: GroupRepository = remember { GroupRepository() },
    onBackClick: () -> Unit,
    onAddParticipants: (selectedCount: Int) -> Unit = {},
    onRefreshGroup: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showQrDialog by remember { mutableStateOf(false) }

    // Poll while QR dialog is open so new participants show up automatically
    LaunchedEffect(showQrDialog) {
        if (showQrDialog) {
            while (true) {
                delay(2000)
                onRefreshGroup()
            }
        }
    }

    val currentUserId = SessionManager.currentUserId
    val selectedContactIds = remember { mutableStateListOf<String>() }
    val addedDbUserIds = remember { mutableStateListOf<String>() }

    // Set of user IDs already belonging to this group (including current user and creator)
    var existingMemberIds by remember(group.id) {
        val initial = (group.memberUserIds + listOfNotNull(currentUserId)).toSet()
        mutableStateOf(initial)
    }

    // Refresh member IDs from backend when entering screen or when group ID changes
    LaunchedEffect(group.id) {
        groupRepository.getGroupMemberUserIds(group.id).onSuccess { ids ->
            if (ids.isNotEmpty()) {
                existingMemberIds = (existingMemberIds + ids + listOfNotNull(currentUserId)).toSet()
            }
        }
    }

    var searchResults by remember { mutableStateOf<List<UserSearchResultDto>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var isResolvingPickedContact by remember { mutableStateOf(false) }
    var unmatchedPickedContact by remember { mutableStateOf<PickedPhoneContact?>(null) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { contactUri ->
        if (contactUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isResolvingPickedContact = true
            try {
                val contact = readPickedPhoneContact(context, contactUri)
                if (contact == null || contact.isEmpty) {
                    Toast.makeText(
                        context,
                        "Nie udało się odczytać danych wybranego kontaktu",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val candidateQueries = buildContactSearchQueries(contact)
                var addableQuery: String? = null
                var existingQuery: String? = null

                for (candidate in candidateQueries) {
                    val users = groupRepository.searchUsers(candidate, limit = 10)
                        .getOrElse { emptyList() }
                    val addable = users.filter { user ->
                        user.id !in existingMemberIds &&
                            !addedDbUserIds.contains(user.id) &&
                            user.id != currentUserId
                    }
                    if (addable.isNotEmpty()) {
                        addableQuery = candidate
                        break
                    }
                    if (existingQuery == null && users.any { it.id != currentUserId }) {
                        existingQuery = candidate
                    }
                }

                when {
                    addableQuery != null -> {
                        searchQuery = addableQuery
                        Toast.makeText(
                            context,
                            "Znaleziono kontakt: ${contact.bestLabel}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    existingQuery != null -> {
                        searchQuery = existingQuery
                        Toast.makeText(
                            context,
                            "${contact.bestLabel} należy już do tej grupy",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    else -> {
                        val fallback = contact.primaryEmail
                            ?: contact.displayName.ifBlank { contact.primaryPhone.orEmpty() }
                        if (fallback.isNotBlank()) {
                            searchQuery = fallback
                        }
                        unmatchedPickedContact = contact
                    }
                }
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Nie udało się odczytać danych wybranego kontaktu",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isResolvingPickedContact = false
            }
        }
    }

    val launchContactPicker: () -> Unit = {
        try {
            BiometricLockController.suppressNextBackgroundLock()
            contactPickerLauncher.launch(null)
        } catch (_: ActivityNotFoundException) {
            BiometricLockController.consumeBackgroundLockSuppression()
            Toast.makeText(
                context,
                "Brak aplikacji Kontakty na tym urządzeniu",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            BiometricLockController.consumeBackgroundLockSuppression()
            Log.e("AddParticipantScreen", "Failed to launch contact picker", e)
            Toast.makeText(
                context,
                "Nie udało się otworzyć listy kontaktów (${e.localizedMessage ?: e::class.java.simpleName})",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchContactPicker()
        } else {
            Toast.makeText(
                context,
                "Przyznaj dostęp do kontaktów, aby wybrać osobę z telefonu",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Filter out users who are already members of this group or were added in this session
    val filteredSearchResults = remember(searchResults, existingMemberIds, addedDbUserIds) {
        searchResults.filter { user ->
            user.id !in existingMemberIds && !addedDbUserIds.contains(user.id) && user.id != currentUserId
        }
    }

    // Search users in Supabase public.users on input change (with 300ms debounce)
    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length >= 2) {
            isSearching = true
            searchError = null
            delay(300)
            val result = groupRepository.searchUsers(q, limit = 10)
            isSearching = false
            result.fold(
                onSuccess = { users ->
                    searchResults = users
                    searchError = null
                },
                onFailure = { err ->
                    searchResults = emptyList()
                    searchError = err.localizedMessage ?: "Błąd wyszukiwania w bazie"
                }
            )
        } else {
            isSearching = false
            searchResults = emptyList()
            searchError = null
        }
    }

    var recentProfilesByUserId by remember { mutableStateOf<Map<String, UserSearchResultDto>>(emptyMap()) }
    var isLoadingRecentProfiles by remember { mutableStateOf(true) }
    var addingRecentUserId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(allGroups, savedFriends, currentUserId, existingMemberIds) {
        val sharedIds = collectFriendSharedGroups(allGroups, currentUserId).keys
        val candidateIds = (sharedIds + savedFriends.map { it.userId })
            .filter { it.isNotBlank() && it != currentUserId && it !in existingMemberIds }
            .distinct()
        if (candidateIds.isEmpty()) {
            recentProfilesByUserId = emptyMap()
            isLoadingRecentProfiles = false
        } else {
            isLoadingRecentProfiles = true
            recentProfilesByUserId = groupRepository.getUsersByIdsMap(candidateIds)
            isLoadingRecentProfiles = false
        }
    }

    val recentCandidates = remember(
        existingMemberIds,
        addedDbUserIds.size,
        currentUserId,
        allGroups,
        savedFriends,
        recentProfilesByUserId
    ) {
        buildRecentParticipantCandidates(
            existingMemberIds = existingMemberIds + addedDbUserIds,
            currentUserId = currentUserId,
            allGroups = allGroups,
            savedFriends = savedFriends,
            profilesByUserId = recentProfilesByUserId,
            limit = 3
        )
    }

    val inviteCode = group.inviteCode

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SurfaceBase,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Dodaj uczestnika",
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceBase
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .adaptiveContentWidth(MaxFormWidth)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Subheader: Group info
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = group.emoji.ifBlank { "🏔️" },
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${group.groupName} • ${group.memberCount} członków",
                        color = OnSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Card 1: Invite via link or QR code
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettlrShapes.Card)
                        .background(SurfaceContainer)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Title row + QR icon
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
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(AccentGreenContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Link,
                                        contentDescription = null,
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Zaproś kodem lub QR",
                                        color = OnSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (inviteCode.isNotBlank()) {
                                            "Każdy z kodem dołączy do grupy"
                                        } else {
                                            "Kod zaproszenia został unieważniony"
                                        },
                                        color = OnSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            if (inviteCode.isNotBlank()) {
                                // QR icon button
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceContainerHighest)
                                        .clickable { showQrDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.QrCode,
                                        contentDescription = "Pokaż kod QR",
                                        tint = OnSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (inviteCode.isNotBlank()) {
                            // Invite code box with Copy button
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceContainerHigh)
                                    .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = inviteCode,
                                        color = ElectricEmerald,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SurfaceContainerHighest)
                                            .clickable {
                                                copyToClipboard(context, inviteCode)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = null,
                                                tint = ElectricEmerald,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Skopiuj",
                                                color = OnSurface,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            // Share button
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(SurfaceContainerHighest)
                                    .clickable {
                                        shareInviteCode(context, group.groupName, inviteCode)
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Udostępnij",
                                        color = OnSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceContainerHigh)
                                    .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = "Kod zaproszenia jest obecnie wyłączony. Administrator grupy może wygenerować nowy kod w ustawieniach grupy.",
                                    color = OnSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Find or enter contact details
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
                        placeholder = "Imię, e-mail lub nr telefonu..."
                    )

                    // Live Database Search Results Card (Max 3 most relevant matches)
                    if (searchQuery.isNotBlank()) {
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
                                if (isSearching) {
                                    com.example.settlr.ui.components.SkeletonBox(
                                        modifier = Modifier
                                            .width(64.dp)
                                            .height(14.dp),
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                } else {
                                    val count = filteredSearchResults.take(5).size
                                    val countLabel = when (count) {
                                        1 -> "1 WYNIK"
                                        in 2..4 -> "$count WYNIKI"
                                        else -> "$count WYNIKÓW"
                                    }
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
                                isSearching && searchResults.isEmpty() -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        repeat(2) {
                                            com.example.settlr.ui.components.PersonRowSkeleton()
                                        }
                                    }
                                }
                                filteredSearchResults.isEmpty() -> {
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
                                                text = when {
                                                    searchError != null -> searchError!!
                                                    searchResults.isNotEmpty() -> "Wszyscy pasujący użytkownicy należą już do tej grupy"
                                                    else -> "Brak pasujących użytkowników w bazie"
                                                },
                                                color = if (searchError != null) ExpenseRed else OnSurfaceMuted,
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        filteredSearchResults.take(5).forEach { user ->
                                            val isAdded = addedDbUserIds.contains(user.id)

                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                                            ) {
                                                Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        if (!isAdded) {
                                                            coroutineScope.launch {
                                                                val res = groupRepository.addMemberToGroup(
                                                                    groupId = group.id,
                                                                    userId = user.id,
                                                                    role = "member"
                                                                )
                                                                res.fold(
                                                                    onSuccess = {
                                                                        addedDbUserIds.add(user.id)
                                                                        existingMemberIds = existingMemberIds + user.id
                                                                        onRefreshGroup()
                                                                        Toast.makeText(context, "Dodano ${user.bestName} do grupy!", Toast.LENGTH_SHORT).show()
                                                                    },
                                                                    onFailure = { err ->
                                                                        Toast.makeText(context, err.localizedMessage ?: "Błąd dodawania", Toast.LENGTH_SHORT).show()
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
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

                                                    Spacer(modifier = Modifier.width(8.dp))

                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .background(if (isAdded) AccentGreenContainer else SurfaceContainerHighest)
                                                            .clickable {
                                                                if (!isAdded) {
                                                                    coroutineScope.launch {
                                                                        val res = groupRepository.addMemberToGroup(
                                                                            groupId = group.id,
                                                                            userId = user.id,
                                                                            role = "member"
                                                                        )
                                                                        res.fold(
                                                                            onSuccess = {
                                                                                addedDbUserIds.add(user.id)
                                                                                existingMemberIds = existingMemberIds + user.id
                                                                                onRefreshGroup()
                                                                                Toast.makeText(context, "Dodano ${user.bestName} do grupy!", Toast.LENGTH_SHORT).show()
                                                                            },
                                                                            onFailure = { err ->
                                                                                Toast.makeText(context, err.localizedMessage ?: "Błąd dodawania", Toast.LENGTH_SHORT).show()
                                                                            }
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(
                                                                imageVector = if (isAdded) Icons.Default.Check else Icons.Outlined.PersonAdd,
                                                                contentDescription = null,
                                                                tint = if (isAdded) ElectricEmerald else OnSurface,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = if (isAdded) "Dodano" else "Dodaj",
                                                                color = if (isAdded) ElectricEmerald else OnSurface,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold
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
                        }
                    }

                    // Pick from phone contacts
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceContainer)
                            .clickable(enabled = !isResolvingPickedContact) {
                                val hasPermission = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.READ_CONTACTS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPermission) {
                                    launchContactPicker()
                                } else {
                                    try {
                                        BiometricLockController.suppressNextBackgroundLock()
                                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    } catch (e: Exception) {
                                        BiometricLockController.consumeBackgroundLockSuppression()
                                        Log.e("AddParticipantScreen", "Failed to request READ_CONTACTS, falling back to picker", e)
                                        // System contact picker can still return a single contact URI without READ_CONTACTS
                                        launchContactPicker()
                                    }
                                }
                            }
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AccentGreenContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContactPhone,
                                        contentDescription = null,
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Wybierz z kontaktów telefonu",
                                    color = OnSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (isResolvingPickedContact) {
                                CircularProgressIndicator(
                                    color = ElectricEmerald,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = OnSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Section 3: Recently settled contacts
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ostatnio rozliczani",
                            color = OnSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "SZYBKIE DODANIE",
                            color = ElectricEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    if (isLoadingRecentProfiles && recentProfilesByUserId.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = SettlrShapes.Card,
                            colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                repeat(3) {
                                    com.example.settlr.ui.components.PersonRowSkeleton(showCardBackground = false)
                                }
                            }
                        }
                    } else if (recentCandidates.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = SettlrShapes.Card,
                            colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Nie ma jeszcze nikogo w ostatnio rozliczanych",
                                    color = OnSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Osoby ze wspólnych grup i Twoi znajomi pojawią się tutaj automatycznie.",
                                    color = OnSurfaceMuted,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            recentCandidates.forEach { candidate ->
                                val isAdded = addedDbUserIds.contains(candidate.userId)
                                val isAddingThis = addingRecentUserId == candidate.userId

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = SettlrShapes.Card,
                                    colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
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
                                                    text = candidate.initials,
                                                    color = OnSurface,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(12.dp))

                                            Column {
                                                Text(
                                                    text = candidate.name,
                                                    color = OnSurface,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = candidate.detail,
                                                    color = OnSurfaceVariant,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Group,
                                                        contentDescription = null,
                                                        tint = if (candidate.isFromSharedGroup) ElectricEmerald else OnSurfaceVariant,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = candidate.infoTag,
                                                        color = if (candidate.isFromSharedGroup) ElectricEmerald else OnSurfaceVariant,
                                                        fontSize = 11.sp,
                                                        fontWeight = if (candidate.isFromSharedGroup) FontWeight.SemiBold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (isAdded) AccentGreenContainer else SurfaceContainerHighest)
                                                .clickable(enabled = !isAdded && !isAddingThis) {
                                                    addingRecentUserId = candidate.userId
                                                    coroutineScope.launch {
                                                        val res = groupRepository.addMemberToGroup(
                                                            groupId = group.id,
                                                            userId = candidate.userId,
                                                            role = "member"
                                                        )
                                                        addingRecentUserId = null
                                                        res.fold(
                                                            onSuccess = {
                                                                addedDbUserIds.add(candidate.userId)
                                                                existingMemberIds = existingMemberIds + candidate.userId
                                                                onRefreshGroup()
                                                                Toast.makeText(
                                                                    context,
                                                                    "Dodano ${candidate.name} do grupy!",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            },
                                                            onFailure = { err ->
                                                                Toast.makeText(
                                                                    context,
                                                                    err.localizedMessage ?: "Błąd dodawania",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                        )
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (isAddingThis) {
                                                    CircularProgressIndicator(
                                                        color = ElectricEmerald,
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = if (isAdded) Icons.Default.Check else Icons.Outlined.PersonAdd,
                                                        contentDescription = null,
                                                        tint = if (isAdded) ElectricEmerald else OnSurface,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = if (isAdded) "Dodano" else "Dodaj",
                                                    color = if (isAdded) ElectricEmerald else OnSurface,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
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
        }
    }

    if (showQrDialog && inviteCode.isNotBlank()) {
        GroupQrCodeDialog(
            group = group,
            onDismissRequest = {
                showQrDialog = false
                onRefreshGroup()
            }
        )
    }

    unmatchedPickedContact?.let { contact ->
        AlertDialog(
            onDismissRequest = { unmatchedPickedContact = null },
            containerColor = SurfaceContainer,
            title = {
                Text(
                    text = "Zaproś ${contact.bestLabel}",
                    color = OnSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (contact.detailText.isNotBlank()) {
                        Text(
                            text = contact.detailText,
                            color = OnSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                    Text(
                        text = if (inviteCode.isNotBlank()) {
                            "Nie znaleziono tej osoby w bazie Settlr. Wyślij jej zaproszenie z kodem do grupy."
                        } else {
                            "Nie znaleziono tej osoby w bazie Settlr, a kod zaproszenia grupy został unieważniony."
                        },
                        color = OnSurfaceMuted,
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                if (inviteCode.isNotBlank()) {
                    Button(
                        onClick = {
                            unmatchedPickedContact = null
                            inviteContactViaSmsOrShare(
                                context = context,
                                contact = contact,
                                groupName = group.groupName,
                                inviteCode = inviteCode
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricEmerald,
                            contentColor = DarkButtonText
                        )
                    ) {
                        Text(
                            text = if (contact.primaryPhone != null) "Wyślij SMS" else "Udostępnij",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { unmatchedPickedContact = null }) {
                    Text(text = "Zamknij", color = OnSurfaceVariant)
                }
            }
        )
    }
}

private fun inviteContactViaSmsOrShare(
    context: Context,
    contact: PickedPhoneContact,
    groupName: String,
    inviteCode: String
) {
    val message = buildGroupInviteMessage(groupName = groupName, inviteCode = inviteCode)
    val phone = contact.primaryPhone?.let(::normalizePhoneForSmsUri).orEmpty()
    if (phone.isNotEmpty()) {
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
            putExtra("sms_body", message)
        }
        try {
            BiometricLockController.suppressNextBackgroundLock()
            context.startActivity(smsIntent)
            return
        } catch (_: ActivityNotFoundException) {
            BiometricLockController.consumeBackgroundLockSuppression()
            // Fall back to generic share chooser when no SMS app is available
        }
    }
    shareInviteCode(context, groupName, inviteCode)
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Kod zaproszenia Settlr", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Skopiowano kod zaproszenia do schowka!", Toast.LENGTH_SHORT).show()
}

private fun shareInviteCode(context: Context, groupName: String, code: String) {
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, buildGroupInviteMessage(groupName = groupName, inviteCode = code))
        type = "text/plain"
    }
    BiometricLockController.suppressNextBackgroundLock()
    val shareIntent = Intent.createChooser(sendIntent, "Zaproś do grupy $groupName")
    context.startActivity(shareIntent)
}

