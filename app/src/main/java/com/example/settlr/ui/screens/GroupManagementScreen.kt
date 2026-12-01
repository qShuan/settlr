package com.example.settlr.ui.screens

import com.example.settlr.data.model.isCurrencyLocked
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Tune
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.BalanceState
import com.example.settlr.data.model.balanceState
import com.example.settlr.data.model.formatSignedBalance
import com.example.settlr.data.model.GROUP_EMOJI_OPTIONS
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.MemberBalanceItem
import com.example.settlr.data.model.SUPPORTED_CURRENCIES
import com.example.settlr.data.model.canAddParticipants
import com.example.settlr.data.model.canManageGroup
import com.example.settlr.data.model.formatCurrencySymbol
import com.example.settlr.data.model.inviteCode
import com.example.settlr.data.model.isSimplificationActive
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.ui.components.GroupQrCodeDialog
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AmberAccent
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.ChipBorder
import com.example.settlr.ui.theme.DangerBorder
import com.example.settlr.ui.theme.DangerCardBg
import com.example.settlr.ui.theme.DangerRedBtn
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.MemberAvatarNegative
import com.example.settlr.ui.theme.MemberAvatarNeutral
import com.example.settlr.ui.theme.MemberAvatarYou
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.MaxFormWidth
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.adaptiveContentWidth

private data class MockParticipant(
    val name: String,
    val role: String,
    val amount: String,
    val status: String,
    val isPositive: Boolean?,
    val isYou: Boolean = false,
    val isLocked: Boolean = false
)

private val MOCK_PARTICIPANTS = listOf(
    MockParticipant("Jan Kowalski", "Administrator", "+184,20 zł", "odzyskuje", true, isYou = true, isLocked = true),
    MockParticipant("Kasia Nowak", "Członek", "-185,50 zł", "do spłaty", false),
    MockParticipant("Tomek Kowal", "Członek", "+155,00 zł", "odzyskuje", true),
    MockParticipant("Piotr W.", "Członek", "0,00 zł", "rozliczony", null),
    MockParticipant("Marta L.", "Członek", "0,00 zł", "rozliczony", null)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupManagementScreen(
    group: GroupDashboardState,
    modifier: Modifier = Modifier,
    userInitials: String = "WZ",
    isSaving: Boolean = false,
    isDeleting: Boolean = false,
    isLeaving: Boolean = false,
    groupRepository: GroupRepository = remember { GroupRepository() },
    onBackClick: () -> Unit,
    onSaveGroup: (name: String, description: String, emoji: String, currency: String, simplifyDebts: Boolean) -> Unit,
    onDeleteGroup: (groupId: String) -> Unit,
    onLeaveGroup: (groupId: String) -> Unit = {},
    onAddParticipantClick: () -> Unit = {},
    onEditParticipantClick: (GroupMemberItem) -> Unit = {},
    onRefreshGroup: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var groupName by rememberSaveable(group.groupName) { mutableStateOf(group.groupName) }
    var groupDescription by rememberSaveable(group.description) { mutableStateOf(group.description) }
    var selectedEmoji by rememberSaveable(group.emoji) { mutableStateOf(group.emoji.ifBlank { "🏔️" }) }
    var currentInviteCode by remember(group.inviteCode) { mutableStateOf(group.inviteCode) }
    var isUpdatingInviteCode by remember { mutableStateOf(false) }
    var selectedCurrency by rememberSaveable(group.currency) { mutableStateOf(group.currency.ifBlank { "PLN" }) }
    var simplifyDebts by rememberSaveable(group.id, group.simplifyDebts) { mutableStateOf(group.simplifyDebts) }

    var showEmojiDialog by remember { mutableStateOf(false) }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showLeaveConfirmDialog by remember { mutableStateOf(false) }
    var showDisableSimplifyConfirmDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }

    var membersList by remember { mutableStateOf<List<GroupMemberItem>>(emptyList()) }
    var isLoadingMembers by remember { mutableStateOf(true) }
    var memberToRemove by remember { mutableStateOf<GroupMemberItem?>(null) }
    var isRemovingMember by remember { mutableStateOf(false) }

    fun loadMembers() {
        coroutineScope.launch {
            val res = groupRepository.getGroupMembersDetailed(group.id)
            res.fold(
                onSuccess = { list ->
                    membersList = list
                    isLoadingMembers = false
                },
                onFailure = {
                    isLoadingMembers = false
                }
            )
        }
    }

    LaunchedEffect(group.id) {
        loadMembers()
    }

    // Poll while QR dialog is open so new participants show up automatically
    LaunchedEffect(showQrDialog) {
        if (showQrDialog) {
            while (true) {
                delay(2000)
                onRefreshGroup()
                loadMembers()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = SurfaceBase,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Edytuj grupę",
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
                    if (group.canManageGroup) {
                        Box(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(ElectricEmerald)
                                .clickable(enabled = !isSaving) {
                                    if (groupName.trim().isBlank()) {
                                        Toast.makeText(context, "Nazwa grupy nie może być pusta", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onSaveGroup(
                                            groupName.trim(),
                                            groupDescription.trim(),
                                            selectedEmoji,
                                            selectedCurrency,
                                            simplifyDebts
                                        )
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        color = DarkButtonText,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = DarkButtonText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Zapisz",
                                    color = DarkButtonText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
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
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!group.canManageGroup) {
                item {
                    val roleInfoText = if (group.currentUserRole.equals("viewer", ignoreCase = true)) {
                        "Twoja rola: Obserwator — możesz przeglądać salda i wydatki oraz spłacać swoje długi. Edycja ustawień, dodawanie wydatków i zapraszanie osób są zablokowane."
                    } else {
                        "Twoja rola: Pełny uczestnik — możesz dodawać wydatki i zapraszać osoby. Edycja ustawień, zmiana ról i usunięcie grupy wymagają roli Administratora."
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceContainer)
                            .border(BorderStroke(1.dp, ChipBorder), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = ElectricEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = roleInfoText,
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            //Card: Group emoji, name and description
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SettlrShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // Emoji + Group Name
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Emoji button with edit badge
                            Box(
                                modifier = Modifier.size(68.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(SurfaceContainerHigh)
                                        .border(BorderStroke(1.dp, ChipBorder), RoundedCornerShape(18.dp))
                                        .clickable { showEmojiDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = selectedEmoji,
                                        fontSize = 30.sp
                                    )
                                }

                                // edit badge
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(ElectricEmerald)
                                        .border(BorderStroke(2.dp, SurfaceContainer), CircleShape)
                                        .clickable { showEmojiDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Zmień ikonę",
                                        tint = DarkButtonText,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            // Name
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "NAZWA GRUPY",
                                    color = OnSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                BasicTextField(
                                    value = groupName,
                                    onValueChange = { groupName = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = OnSurface,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    cursorBrush = SolidColor(ElectricEmerald),
                                    decorationBox = { innerTextField ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(SurfaceContainerHigh)
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            if (groupName.isEmpty()) {
                                                Text(
                                                    text = "Wpisz nazwę grupy...",
                                                    color = OnSurfaceMuted,
                                                    fontSize = 15.sp
                                                )
                                            }
                                            innerTextField()
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Description
                        Text(
                            text = "OPIS GRUPY (OPCJONALNIE)",
                            color = OnSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        BasicTextField(
                            value = groupDescription,
                            onValueChange = { groupDescription = it },
                            textStyle = TextStyle(
                                color = OnSurface,
                                fontSize = 14.sp
                            ),
                            cursorBrush = SolidColor(ElectricEmerald),
                            maxLines = 3,
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceContainerHigh)
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    if (groupDescription.isEmpty()) {
                                        Text(
                                            text = "np. Wspólne wydatki z wyjazdu, rachunki za mieszkanie...",
                                            color = OnSurfaceMuted,
                                            fontSize = 13.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                }
            }

            // 2. Invitation Link Card (separate card under group description)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SettlrShapes.Card,
                    colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = ElectricEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Link i kod QR zaproszenia",
                                color = OnSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SurfaceContainerHigh)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (currentInviteCode.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(AccentGreenContainer)
                                            .clickable { showQrDialog = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.QrCode,
                                            contentDescription = "Pokaż kod QR",
                                            tint = ElectricEmerald,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Kod zaproszenia",
                                        color = OnSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = currentInviteCode.ifBlank { "Kod unieważniony" },
                                        color = if (currentInviteCode.isBlank()) OnSurfaceMuted else OnSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                if (currentInviteCode.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(SurfaceContainerHigh)
                                            .clickable {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                val clip = ClipData.newPlainText("Kod zaproszenia", currentInviteCode)
                                                clipboard.setPrimaryClip(clip)
                                                Toast.makeText(context, "Skopiowano kod zaproszenia do schowka", Toast.LENGTH_SHORT).show()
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
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Kopiuj",
                                                color = ElectricEmerald,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (group.canManageGroup) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceContainerHigh)
                                    .clickable(enabled = !isUpdatingInviteCode) {
                                        isUpdatingInviteCode = true
                                        coroutineScope.launch {
                                            groupRepository.regenerateInviteCode(group.id).fold(
                                                onSuccess = { newCode ->
                                                    currentInviteCode = newCode
                                                    onRefreshGroup()
                                                    Toast.makeText(context, "Wygenerowano nowy kod zaproszenia", Toast.LENGTH_SHORT).show()
                                                },
                                                onFailure = { err ->
                                                    Toast.makeText(context, err.localizedMessage ?: "Błąd zmiany kodu", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                            isUpdatingInviteCode = false
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (currentInviteCode.isBlank()) "Wygeneruj kod" else "Zmień kod",
                                    color = ElectricEmerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (currentInviteCode.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceContainerHigh)
                                        .clickable(enabled = !isUpdatingInviteCode) {
                                            isUpdatingInviteCode = true
                                            coroutineScope.launch {
                                                groupRepository.revokeInviteCode(group.id).fold(
                                                    onSuccess = {
                                                        currentInviteCode = ""
                                                        onRefreshGroup()
                                                        Toast.makeText(context, "Kod zaproszenia został unieważniony", Toast.LENGTH_SHORT).show()
                                                    },
                                                    onFailure = { err ->
                                                        Toast.makeText(context, err.localizedMessage ?: "Błąd unieważniania kodu", Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                                isUpdatingInviteCode = false
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Unieważnij",
                                        color = OnSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }

            //Financial Settings
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = ElectricEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Ustawienia Finansowe",
                            color = OnSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = SettlrShapes.Card,
                        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Currency
                            val currentSymbol = formatCurrencySymbol(selectedCurrency)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = currentSymbol,
                                        color = ElectricEmerald,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Waluta główna",
                                        color = OnSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (group.isCurrencyLocked) {
                                            "Zablokowana – w grupie są już wydatki lub spłaty"
                                        } else {
                                            "Wszystkie kwoty w grupie są w tej walucie"
                                        },
                                        color = OnSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                }

                                // Currency picker
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(SurfaceContainerHigh)
                                        .border(BorderStroke(1.dp, ChipBorder), RoundedCornerShape(999.dp))
                                        .clickable(enabled = group.canManageGroup && !group.isCurrencyLocked) { showCurrencyDialog = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "$selectedCurrency ($currentSymbol)",
                                            color = ElectricEmerald,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = if (group.isCurrencyLocked || !group.canManageGroup) Icons.Default.Lock else Icons.Default.KeyboardArrowDown,
                                            contentDescription = if (group.isCurrencyLocked || !group.canManageGroup) "Waluta zablokowana" else null,
                                            tint = ElectricEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Debt Simplification
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.AltRoute,
                                        contentDescription = null,
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Upraszczanie długów",
                                        color = OnSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Algorytm automatycznie minimalizuje łączną liczbę przelewów między członkami zespołu.",
                                        color = OnSurfaceVariant,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                    if (group.simplificationPausedForFormerMembers) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Tymczasowo wstrzymane (widok par) — były członek grupy ma nierozliczone saldo.",
                                            color = AmberAccent,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                val disablingChangesDebts = group.isSimplificationActive && (
                                    group.simplificationChangesTransfers ||
                                        group.rawTransfersCount > group.simplifiedTransfers.size ||
                                        group.settlements.isNotEmpty()
                                    )
                                Switch(
                                    checked = simplifyDebts,
                                    onCheckedChange = { checked ->
                                        if (!checked && disablingChangesDebts) {
                                            showDisableSimplifyConfirmDialog = true
                                        } else {
                                            simplifyDebts = checked
                                        }
                                    },
                                    enabled = group.canManageGroup,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = ElectricEmerald,
                                        uncheckedThumbColor = OnSurfaceMuted,
                                        uncheckedTrackColor = SurfaceContainerHigh
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 4. Members
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Uczestnicy",
                                color = OnSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val displayCount = membersList.size.coerceAtLeast(group.memberCount)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(SurfaceContainerHigh)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$displayCount",
                                    color = OnSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (group.canAddParticipants) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onAddParticipantClick()
                                    }
                                    .padding(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonAdd,
                                    contentDescription = null,
                                    tint = ElectricEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Dodaj osobę",
                                    color = ElectricEmerald,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Card with members list
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = SettlrShapes.Card,
                        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (isLoadingMembers && membersList.isEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    repeat(3) {
                                        com.example.settlr.ui.components.PersonRowSkeleton(showCardBackground = false)
                                    }
                                }
                            } else if (membersList.isEmpty()) {
                                Text(
                                    text = "Brak uczestników w grupie",
                                    color = OnSurfaceMuted,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                membersList.forEach { memberItem ->
                                    GroupMemberRow(
                                        item = memberItem,
                                        onEditClick = { onEditParticipantClick(memberItem) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Group management buttons
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.AdminPanelSettings,
                            contentDescription = null,
                            tint = ExpenseRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Zarządzanie statusem grupy",
                            color = OnSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = SettlrShapes.Card,
                        colors = CardDefaults.cardColors(containerColor = SurfaceContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Leave group
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Opuść grupę",
                                        color = OnSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Wymaga wyzerowanego salda własnego",
                                        color = OnSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceContainerHighest)
                                        .clickable(enabled = !isLeaving) {
                                            if (balanceState(group.userBalance) != BalanceState.SETTLED) {
                                                Toast.makeText(context, "Aby opuścić grupę, wyzeruj najpierw swoje saldo", Toast.LENGTH_SHORT).show()
                                            } else {
                                                showLeaveConfirmDialog = true
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    if (isLeaving) {
                                        CircularProgressIndicator(
                                            color = ElectricEmerald,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "Opuść",
                                            color = OnSurfaceVariant,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Current balance info
                            val formattedBalance = "${formatSignedBalance(group.userBalance)} ${group.currency}"
                            val balanceColor = when (balanceState(group.userBalance)) {
                                BalanceState.POSITIVE -> ElectricEmerald
                                BalanceState.NEGATIVE -> ExpenseRed
                                BalanceState.SETTLED -> OnSurface
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceContainerHigh)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = buildAnnotatedString {
                                            append("Twój obecny bilans: ")
                                            withStyle(
                                                SpanStyle(
                                                    color = balanceColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            ) {
                                                append(formattedBalance)
                                            }
                                            if (balanceState(group.userBalance) != BalanceState.SETTLED) {
                                                append(" (rozlicz najpierw)")
                                            }
                                        },
                                        color = OnSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            if (group.canManageGroup) {
                                Spacer(modifier = Modifier.height(18.dp))

                                // Delete group
                                Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(DangerCardBg)
                                    .border(BorderStroke(1.dp, DangerBorder), RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteForever,
                                            contentDescription = null,
                                            tint = ExpenseRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Usuń grupę trwale",
                                            color = OnSurface,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = "Ta operacja bezpowrotnie wyczyści rejestry wydatków, paragony oraz zniweczy relacje dłużne. Dostępna tylko, gdy wszystkie salda są uregulowane (0,00 zł).",
                                        color = OnSurfaceVariant,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )

                                    Spacer(modifier = Modifier.height(16.dp))

                                    Button(
                                        onClick = { showDeleteConfirmDialog = true },
                                        enabled = !isDeleting,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = DangerRedBtn
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        if (isDeleting) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Usuń tę grupę",
                                                color = Color.White,
                                                fontSize = 14.sp,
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

    // Emoji selection dialog
    if (showEmojiDialog) {
        AlertDialog(
            onDismissRequest = { showEmojiDialog = false },
            title = {
                Text(
                    text = "Wybierz ikonę grupy",
                    color = OnSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GROUP_EMOJI_OPTIONS.forEach { emoji ->
                        val isSelected = emoji == selectedEmoji
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) AccentGreenContainer else SurfaceContainerHigh)
                                .then(
                                    if (isSelected) Modifier.border(
                                        1.5.dp,
                                        ElectricEmerald,
                                        RoundedCornerShape(14.dp)
                                    )
                                    else Modifier
                                )
                                .clickable {
                                    selectedEmoji = emoji
                                    showEmojiDialog = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEmojiDialog = false }) {
                    Text(text = "Zamknij", color = ElectricEmerald)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Currency selection dialog
    if (showCurrencyDialog) {
        AlertDialog(
            onDismissRequest = { showCurrencyDialog = false },
            title = {
                Text(
                    text = "Wybierz walutę główną",
                    color = OnSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SUPPORTED_CURRENCIES.forEach { currency ->
                        val isSelected = currency.code == selectedCurrency
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) AccentGreenContainer else SurfaceContainer)
                                .border(
                                    BorderStroke(1.dp, if (isSelected) ElectricEmerald else Color.Transparent),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    selectedCurrency = currency.code
                                    showCurrencyDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${currency.code} (${currency.symbol})",
                                    color = if (isSelected) ElectricEmerald else OnSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = ElectricEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrencyDialog = false }) {
                    Text(text = "Zamknij", color = ElectricEmerald)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Warning dialog when disabling Simplify Debts in a group with existing settlements or loops
    if (showDisableSimplifyConfirmDialog) {
        val hasSettledOrLoop = group.settlements.isNotEmpty() ||
            (group.rawTransfersCount > 0 && group.simplifiedTransfers.isEmpty())
        val warningText = when {
            hasSettledOrLoop ->
                "W tej grupie wykonano już rozliczenia lub istnieją wzajemne pętle zadłużeń. Wyłączenie upraszczania długów przywróci widok bezpośrednich długów 1-na-1 między parami — osoby, których saldo zostało wcześniej wyrównane uproszczonym przelewem, mogą ponownie zobaczyć wzajemne kwoty.\n\nZawsze możesz ponownie włączyć tę opcję w ustawieniach grupy."
            group.rawTransfersCount > group.simplifiedTransfers.size ->
                "Wyłączenie tej opcji przywróci widok bezpośrednich długów 1-na-1 między parami (liczba przelewów wzrośnie z ${group.simplifiedTransfers.size} do ${group.rawTransfersCount}).\n\nZawsze możesz ponownie włączyć tę opcję w ustawieniach grupy."
            else ->
                "Wyłączenie tej opcji przywróci widok bezpośrednich długów 1-na-1 między parami — zmienią się odbiorcy i kwoty przelewów w grupie.\n\nZawsze możesz ponownie włączyć tę opcję w ustawieniach grupy."
        }
        AlertDialog(
            onDismissRequest = { showDisableSimplifyConfirmDialog = false },
            title = {
                Text(
                    text = "Wyłączyć upraszczanie długów?",
                    color = OnSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = warningText,
                    color = OnSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showDisableSimplifyConfirmDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricEmerald),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = "Zostaw włączone",
                            color = DarkButtonText,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = {
                            simplifyDebts = false
                            showDisableSimplifyConfirmDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceContainerHighest),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = "Wyłącz mimo to",
                            color = OnSurface,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Permanent Delete Confirmation Dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = {
                Text(
                    text = "Usunąć grupę trwale?",
                    color = ExpenseRed,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Czy na pewno chcesz bezpowrotnie usunąć grupę \"$groupName\"? Ta operacja wyczyści rejestry wydatków, salda i historię rozliczeń. Tej operacji nie można cofnąć.",
                    color = OnSurface,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteGroup(group.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRedBtn)
                ) {
                    Text(text = "Usuń grupę", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(text = "Anuluj", color = OnSurfaceVariant)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Leave Group Confirmation Dialog
    if (showLeaveConfirmDialog) {
        val isSoleMember = group.memberCount <= 1
        AlertDialog(
            onDismissRequest = { showLeaveConfirmDialog = false },
            title = {
                Text(
                    text = if (isSoleMember) "Opuścić i usunąć grupę?" else "Opuścić grupę?",
                    color = if (isSoleMember) ExpenseRed else OnSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isSoleMember) {
                        "Jesteś jedynym członkiem grupy \"$groupName\". Twoje opuszczenie spowoduje całkowite usunięcie grupy."
                    } else {
                        "Czy na pewno chcesz opuścić grupę \"$groupName\"?"
                    },
                    color = OnSurface,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirmDialog = false
                        onLeaveGroup(group.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSoleMember) DangerRedBtn else SurfaceContainerHighest
                    )
                ) {
                    Text(
                        text = if (isSoleMember) "Opuść i usuń grupę" else "Opuść grupę",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirmDialog = false }) {
                    Text(text = "Anuluj", color = OnSurfaceVariant)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Remove Member Confirmation Dialog
    if (memberToRemove != null) {
        val member = memberToRemove!!
        AlertDialog(
            onDismissRequest = { if (!isRemovingMember) memberToRemove = null },
            title = {
                Text(
                    text = "Usunąć z grupy?",
                    color = OnSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Czy na pewno chcesz usunąć użytkownika \"${member.name}\" z tej grupy? Ta osoba straci dostęp do grupy i jej rozliczeń.",
                    color = OnSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            isRemovingMember = true
                            val res = groupRepository.removeMemberFromGroup(group.id, member.userId)
                            isRemovingMember = false
                            res.fold(
                                onSuccess = {
                                    val name = member.name
                                    memberToRemove = null
                                    Toast.makeText(context, "Usunięto $name z grupy", Toast.LENGTH_SHORT).show()
                                    loadMembers()
                                    onRefreshGroup()
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Błąd usuwania", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    },
                    enabled = !isRemovingMember,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRedBtn),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    if (isRemovingMember) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(text = "Usuń z grupy", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { memberToRemove = null },
                    enabled = !isRemovingMember
                ) {
                    Text(text = "Anuluj", color = OnSurfaceVariant)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // QR Code Presentation Dialog
    if (showQrDialog && currentInviteCode.isNotBlank()) {
        GroupQrCodeDialog(
            group = group,
            onDismissRequest = {
                showQrDialog = false
                onRefreshGroup()
                loadMembers()
            }
        )
    }
}

@Composable
private fun GroupMemberRow(
    item: GroupMemberItem,
    onEditClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onEditClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (item.isCurrentUser) MemberAvatarYou else MemberAvatarNeutral),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.initials,
                    color = if (item.isCurrentUser) ElectricEmerald else OnSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        color = OnSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.role == "owner") {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentGreenContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Administrator",
                                color = ElectricEmerald,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else if (item.role == "viewer") {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(SurfaceContainerHigh)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Obserwator",
                                color = OnSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.detail,
                    color = OnSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceContainerHigh)
                .clickable(onClick = onEditClick)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edytuj uczestnika",
                    tint = ElectricEmerald,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Edytuj",
                    color = OnSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OwnerParticipantRow(
    userInitials: String,
    userBalance: Double,
    currency: String
) {
    val isPositive = userBalance > 0
    val isNegative = userBalance < 0
    val amountColor = when {
        isPositive -> ElectricEmerald
        isNegative -> ExpenseRed
        else -> OnSurface
    }
    val currencySymbol = formatCurrencySymbol(currency)
    val formattedAmount = when {
        isPositive -> "+${String.format(java.util.Locale.GERMANY, "%.2f", userBalance)} $currencySymbol"
        isNegative -> "${String.format(java.util.Locale.GERMANY, "%.2f", userBalance)} $currencySymbol"
        else -> "0,00 $currencySymbol"
    }
    val statusText = when {
        isPositive -> "odzyskuje"
        isNegative -> "do spłaty"
        else -> "rozliczony"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Avatar circle
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(MemberAvatarYou),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = userInitials,
                color = ElectricEmerald,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Name and role
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Ty",
                    color = OnSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(AccentGreenContainer)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "Administrator",
                        color = ElectricEmerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = "Administrator",
                color = OnSurfaceVariant,
                fontSize = 12.sp
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formattedAmount,
                color = amountColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = statusText,
                color = OnSurfaceVariant,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = "Właściciel",
            tint = OnSurfaceMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun MemberBalanceRow(item: MemberBalanceItem) {
    val isPositive = !item.amountText.startsWith("-") && item.amountText != "0,00 zł" && !item.isSettled
    val isNegative = item.amountText.startsWith("-")
    val avatarBg = when {
        isPositive -> MemberAvatarNeutral
        isNegative -> MemberAvatarNegative
        else -> MemberAvatarNeutral
    }
    val avatarTextColor = when {
        isPositive -> ElectricEmerald
        isNegative -> ExpenseRed
        else -> OnSurface
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = item.initial.ifBlank { item.name.take(2).uppercase() },
                color = avatarTextColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = OnSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = item.description.ifBlank { "Uczestnik" },
                color = OnSurfaceVariant,
                fontSize = 12.sp
            )
        }

        val amountColor = when {
            isPositive -> ElectricEmerald
            isNegative -> ExpenseRed
            else -> OnSurface
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = item.amountText,
                color = amountColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = item.statusText,
                color = OnSurfaceVariant,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = null,
            tint = OnSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ParticipantRow(participant: MockParticipant) {
    val avatarBg = when {
        participant.isYou -> MemberAvatarYou
        participant.isPositive == false -> MemberAvatarNegative
        else -> MemberAvatarNeutral
    }
    val avatarTextColor = when {
        participant.isYou -> ElectricEmerald
        participant.isPositive == false -> ExpenseRed
        else -> OnSurface
    }
    val initials = participant.name
        .split(" ")
        .mapNotNull { it.firstOrNull()?.toString() }
        .take(2)
        .joinToString("")

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Avatar circle
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = avatarTextColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Name and role
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = participant.name,
                    color = OnSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (participant.isYou) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(AccentGreenContainer)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "Ty",
                            color = ElectricEmerald,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                text = participant.role,
                color = OnSurfaceVariant,
                fontSize = 12.sp
            )
        }

        // Amount & status
        val amountColor = when (participant.isPositive) {
            true -> ElectricEmerald
            false -> ExpenseRed
            null -> OnSurface
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = participant.amount,
                color = amountColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = participant.status,
                color = OnSurfaceVariant,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Lock or 3-dots icon
        if (participant.isLocked) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = OnSurfaceMuted,
                modifier = Modifier.size(16.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = null,
                tint = OnSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}