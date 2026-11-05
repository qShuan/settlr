package com.example.settlr.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.fullInviteUrl
import com.example.settlr.data.model.inviteUrl
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.GroupRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.settlr.ui.components.GroupQrCodeDialog
import com.example.settlr.ui.theme.AccentGreen
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AvatarBgDark
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.BtnDark
import com.example.settlr.ui.theme.CardBg
import com.example.settlr.ui.theme.CardInnerBg
import com.example.settlr.ui.theme.DarkBtnText
import com.example.settlr.ui.theme.PillBackground
import com.example.settlr.ui.theme.PillBorder
import com.example.settlr.ui.theme.TextMuted
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.theme.TextWhite

private enum class ParticipantRole {
    FULL,
    VIEW_ONLY
}

private data class QuickContact(
    val id: String,
    val name: String,
    val detail: String,
    val infoTag: String,
    val infoIcon: ImageVector,
    val initials: String,
    val isInfoPositive: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddParticipantScreen(
    group: GroupDashboardState,
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    groupRepository: GroupRepository = remember { GroupRepository() },
    onBackClick: () -> Unit,
    onAddParticipants: (selectedCount: Int) -> Unit = {},
    onRefreshGroup: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(ParticipantRole.FULL) }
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
    var isSearching by remember { mutableStateOf(false) }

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
            delay(300)
            val result = groupRepository.searchUsers(q, limit = 10)
            isSearching = false
            searchResults = result.getOrElse { emptyList() }
        } else {
            isSearching = false
            searchResults = emptyList()
        }
    }

    val recentContacts = remember {
        listOf(
            QuickContact(
                id = "1",
                name = "Michał Wiśniewski",
                detail = "michal.w@gmail.com",
                infoTag = "4 wspólne grupy",
                infoIcon = Icons.Outlined.Group,
                initials = "MW",
                isInfoPositive = true
            ),
            QuickContact(
                id = "2",
                name = "Zuzanna Lewandowska",
                detail = "+48 501 234 567",
                infoTag = "Ostatnio: wczoraj",
                infoIcon = Icons.Outlined.AccessTime,
                initials = "ZL",
                isInfoPositive = false
            ),
            QuickContact(
                id = "3",
                name = "Adam Kaczmarek",
                detail = "Współlokatorzy • Kraków",
                infoTag = "Rozliczony na czysto",
                infoIcon = Icons.Outlined.CheckCircle,
                initials = "AK",
                isInfoPositive = true
            )
        )
    }

    val inviteUrl = group.inviteUrl
    val fullInviteUrl = group.fullInviteUrl

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Dodaj uczestnika",
                        color = TextWhite,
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
                            tint = TextWhite
                        )
                    }
                },
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(AvatarBgDark),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = userInitials,
                            color = AccentGreen,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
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
                        color = TextSecondary,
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
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardBg)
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
                                        tint = AccentGreen,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Zaproś linkiem lub kodem QR",
                                        color = TextWhite,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Każdy z linkiem dołączy do rachunków",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            // QR icon button
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BtnDark)
                                    .clickable { showQrDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCode,
                                    contentDescription = "Pokaż kod QR",
                                    tint = TextWhite,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Link box with Copy button
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CardInnerBg)
                                .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = inviteUrl,
                                    color = AccentGreen,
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
                                        .background(BtnDark)
                                        .clickable {
                                            copyToClipboard(context, fullInviteUrl)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = null,
                                            tint = AccentGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Skopiuj",
                                            color = TextWhite,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // Share link (WhatsApp, SMS) button
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(999.dp))
                                .background(BtnDark)
                                .clickable {
                                    shareInviteLink(context, group.groupName, inviteUrl)
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = null,
                                    tint = AccentGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Udostępnij link (WhatsApp, SMS)",
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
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
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    // Search text field
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardInnerBg)
                            .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                textStyle = TextStyle(color = TextWhite, fontSize = 14.sp),
                                cursorBrush = SolidColor(AccentGreen),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { innerTextField ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Imię, e-mail lub nr telefonu...",
                                            color = TextMuted,
                                            fontSize = 14.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                        }
                    }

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
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSearching) {
                                    CircularProgressIndicator(
                                        color = AccentGreen,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(13.dp)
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
                                        color = AccentGreen,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(CardBg)
                                    .padding(vertical = 4.dp)
                            ) {
                                if (isSearching && searchResults.isEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(
                                            color = AccentGreen,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Wyszukiwanie w bazie...",
                                            color = TextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                } else if (filteredSearchResults.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (searchResults.isNotEmpty()) {
                                                "Wszyscy pasujący użytkownicy należą już do tej grupy"
                                            } else {
                                                "Brak pasujących użytkowników w bazie"
                                            },
                                            color = TextMuted,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        filteredSearchResults.take(5).forEach { user ->
                                            val isAdded = addedDbUserIds.contains(user.id)

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        if (!isAdded) {
                                                            coroutineScope.launch {
                                                                val role = if (selectedRole == ParticipantRole.FULL) "member" else "viewer"
                                                                val res = groupRepository.addMemberToGroup(
                                                                    groupId = group.id,
                                                                    userId = user.id,
                                                                    role = role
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
                                                                .background(AvatarBgDark),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = user.initials,
                                                                color = AccentGreen,
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }

                                                        Spacer(modifier = Modifier.width(12.dp))

                                                        Column {
                                                            Text(
                                                                text = user.bestName,
                                                                color = TextWhite,
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Spacer(modifier = Modifier.height(2.dp))
                                                            Text(
                                                                text = user.detail,
                                                                color = TextSecondary,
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
                                                            .background(if (isAdded) AccentGreenContainer else BtnDark)
                                                            .clickable {
                                                                if (!isAdded) {
                                                                    coroutineScope.launch {
                                                                        val role = if (selectedRole == ParticipantRole.FULL) "member" else "viewer"
                                                                        val res = groupRepository.addMemberToGroup(
                                                                            groupId = group.id,
                                                                            userId = user.id,
                                                                            role = role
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
                                                                tint = if (isAdded) AccentGreen else TextWhite,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = if (isAdded) "Dodano" else "Dodaj",
                                                                color = if (isAdded) AccentGreen else TextWhite,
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

                    // Pick from phone contacts
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardBg)
                            .clickable {
                                Toast.makeText(context, "Dostęp do książki kontaktów w przygotowaniu", Toast.LENGTH_SHORT).show()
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
                                        tint = AccentGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Wybierz z kontaktów telefonu",
                                    color = TextWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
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
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "SZYBKIE DODANIE",
                            color = AccentGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CardBg)
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        recentContacts.forEach { contact ->
                            val isSelected = selectedContactIds.contains(contact.id)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isSelected) {
                                            selectedContactIds.remove(contact.id)
                                        } else {
                                            selectedContactIds.add(contact.id)
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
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
                                        // Avatar with initials
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(AvatarBgDark),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = contact.initials,
                                                color = TextWhite,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column {
                                            Text(
                                                text = contact.name,
                                                color = TextWhite,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = contact.detail,
                                                color = TextSecondary,
                                                fontSize = 12.sp
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = contact.infoIcon,
                                                    contentDescription = null,
                                                    tint = if (contact.isInfoPositive) AccentGreen else TextSecondary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = contact.infoTag,
                                                    color = if (contact.isInfoPositive) AccentGreen else TextSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (contact.isInfoPositive) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    // + Add button / Selected state
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (isSelected) AccentGreenContainer else BtnDark)
                                            .clickable {
                                                if (isSelected) {
                                                    selectedContactIds.remove(contact.id)
                                                } else {
                                                    selectedContactIds.add(contact.id)
                                                    Toast.makeText(context, "Wybrano: ${contact.name}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Default.Check else Icons.Outlined.PersonAdd,
                                                contentDescription = null,
                                                tint = if (isSelected) AccentGreen else TextWhite,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isSelected) "Dodano" else "Dodaj",
                                                color = if (isSelected) AccentGreen else TextWhite,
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

            // Section 4: Group role
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardBg)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Rola w grupie ${group.groupName}",
                                color = TextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Option 1: Full participant
                        val isFullSelected = selectedRole == ParticipantRole.FULL
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isFullSelected) PillBackground else Color.Transparent)
                                .clickable { selectedRole = ParticipantRole.FULL }
                                .padding(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = isFullSelected,
                                onClick = { selectedRole = ParticipantRole.FULL },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = AccentGreen,
                                    unselectedColor = TextMuted
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Pełny uczestnik",
                                        color = TextWhite,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(AccentGreenContainer)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Domyślna",
                                            color = AccentGreen,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Może swobodnie dodawać nowe rachunki, edytować swoje wpisy i zatwierdzać zwroty gotówki.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        // Option 2: View only (Observer)
                        val isViewSelected = selectedRole == ParticipantRole.VIEW_ONLY
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isViewSelected) PillBackground else Color.Transparent)
                                .clickable { selectedRole = ParticipantRole.VIEW_ONLY }
                                .padding(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = isViewSelected,
                                onClick = { selectedRole = ParticipantRole.VIEW_ONLY },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = AccentGreen,
                                    unselectedColor = TextMuted
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "Tylko podgląd (Obserwator)",
                                    color = TextWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Widzi aktualne saldo i podsumowanie kosztów wyprawy, bez możliwości dodawania transakcji.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQrDialog) {
        GroupQrCodeDialog(
            group = group,
            onDismissRequest = {
                showQrDialog = false
                onRefreshGroup()
            }
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Settlr Link", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Skopiowano link do schowka!", Toast.LENGTH_SHORT).show()
}

private fun shareInviteLink(context: Context, groupName: String, link: String) {
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, "Dołącz do mojej grupy rozliczeniowej \"$groupName\" w Settlr: https://$link")
        type = "text/plain"
    }
    val shareIntent = Intent.createChooser(sendIntent, "Zaproś do grupy $groupName")
    context.startActivity(shareIntent)
}

