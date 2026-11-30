package com.example.settlr.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.local.BiometricAvailability
import com.example.settlr.data.local.BiometricLockController
import com.example.settlr.data.local.NotificationHelper
import com.example.settlr.data.local.NotificationSyncScheduler
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.data.local.authenticateWithBiometrics
import com.example.settlr.data.local.biometricUnavailableMessage
import com.example.settlr.data.local.checkBiometricAvailability
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.repository.ProfileRepository
import kotlinx.coroutines.launch
import java.io.File
import com.example.settlr.ui.components.ChangePasswordBottomSheet
import com.example.settlr.ui.components.DeleteAccountBottomSheet
import com.example.settlr.ui.components.CountBadge
import com.example.settlr.ui.components.DefaultCurrencyBottomSheet
import com.example.settlr.ui.components.EditAccountEmailBottomSheet
import com.example.settlr.ui.components.EditAccountNameBottomSheet
import com.example.settlr.ui.components.EditIbanBottomSheet
import com.example.settlr.ui.components.EditPhoneBottomSheet
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.SurfaceContainerHighest
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.DangerBorder
import com.example.settlr.ui.theme.DangerCardBg
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.PillBorder
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.components.mintGlow
import com.example.settlr.ui.theme.MaxFormWidth
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.adaptiveContentWidth

@Composable
fun ProfileScreen(
    currentUser: SupabaseUser?,
    modifier: Modifier = Modifier,
    groupsCount: Int = 4,
    friendsCount: Int = 0,
    profileSettings: UserProfileSettings? = null,
    onProfileSettingsChanged: (UserProfileSettings) -> Unit = {},
    onUpdateAccountProfile: (String, String, (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onUpdateEmail: (String, String, (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onUpdatePassword: (String, String, String, (Result<String>) -> Unit) -> Unit = { _, _, _, _ -> },
    onLogout: () -> Unit = {},
    onDeleteAccount: (String, (Result<String>) -> Unit) -> Unit = { _, _ -> },
    onManageGroupsClick: () -> Unit = {},
    onFriendsClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val userId = currentUser?.id
    val coroutineScope = rememberCoroutineScope()
    val profileRepository = remember { ProfileRepository() }

    var internalSettings by remember(userId) {
        mutableStateOf(UserProfilePreferences.load(context, userId))
    }
    val effectiveSettings = profileSettings ?: internalSettings
    val updateSettings: (UserProfileSettings) -> Unit = { updated ->
        internalSettings = updated
        onProfileSettingsChanged(updated)
    }

    var isUploadingAvatar by remember { mutableStateOf(false) }
    val avatarBitmap = remember(effectiveSettings.avatarPath, effectiveSettings.avatarVersion) {
        UserProfilePreferences.loadAvatarBitmap(effectiveSettings.avatarPath)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedPath = UserProfilePreferences.saveAvatarFromUri(context, userId, uri)
            if (savedPath != null) {
                val updatedLocal = effectiveSettings.copy(
                    avatarPath = savedPath,
                    avatarVersion = effectiveSettings.avatarVersion + 1
                )
                updateSettings(updatedLocal)

                if (!userId.isNullOrBlank()) {
                    coroutineScope.launch {
                        isUploadingAvatar = true
                        val result = profileRepository.uploadAndSaveAvatar(
                            localFile = File(savedPath),
                            userId = userId
                        )
                        isUploadingAvatar = false
                        result.fold(
                            onSuccess = { remoteUrl ->
                                UserProfilePreferences.saveAvatarUrl(context, userId, remoteUrl)
                                updateSettings(updatedLocal.copy(avatarUrl = remoteUrl))
                                Toast.makeText(context, "Zaktualizowano zdjęcie profilowe", Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { error ->
                                Toast.makeText(
                                    context,
                                    "Zapisano lokalnie, błąd chmury: ${error.localizedMessage ?: "spróbuj ponownie"}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                    }
                } else {
                    Toast.makeText(context, "Zaktualizowano zdjęcie profilowe", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "Nie udało się wczytać wybranego zdjęcia", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val notificationsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        UserProfilePreferences.savePushNotifications(context, userId, granted)
        updateSettings(effectiveSettings.copy(pushNotificationsEnabled = granted))
        if (granted) {
            NotificationSyncScheduler.schedule(context)
            Toast.makeText(context, "Włączono powiadomienia", Toast.LENGTH_SHORT).show()
        } else {
            NotificationSyncScheduler.cancel(context)
            Toast.makeText(context, "Brak zgody na powiadomienia systemowe", Toast.LENGTH_SHORT).show()
        }
    }

    val launchAvatarPicker = {
        if (!isUploadingAvatar) {
            BiometricLockController.suppressNextBackgroundLock()
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    // Phone number and IBAN are shown to people settling debts with this user, so they live in Supabase too
    val savePaymentDetailsToCloud: (String, String, String) -> Unit = { phone, iban, successMessage ->
        // Marked as unsynced until Supabase confirms, so the next sync uploads it instead of overwriting it
        UserProfilePreferences.setPaymentDetailsSyncPending(context, userId, true)
        coroutineScope.launch {
            profileRepository.savePaymentDetails(phone, iban).fold(
                onSuccess = {
                    UserProfilePreferences.setPaymentDetailsSyncPending(context, userId, false)
                    Toast.makeText(context, successMessage, Toast.LENGTH_SHORT).show()
                },
                onFailure = { error ->
                    Toast.makeText(
                        context,
                        "Zapisano lokalnie, błąd chmury: ${error.localizedMessage ?: "spróbuj ponownie"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
    }

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showIbanSheet by remember { mutableStateOf(false) }
    var showPhoneSheet by remember { mutableStateOf(false) }
    var showCurrencySheet by remember { mutableStateOf(false) }
    var showEditNameSheet by remember { mutableStateOf(false) }
    var showEditEmailSheet by remember { mutableStateOf(false) }
    var showChangePasswordSheet by remember { mutableStateOf(false) }
    var showDeleteAccountSheet by remember { mutableStateOf(false) }

    val displayName = currentUser?.username
        ?: currentUser?.email?.substringBefore("@")
        ?: "Jan Kowalski"
    val emailText = currentUser?.email ?: "jan.kowalski@email.com"
    val initials = currentUser?.initials ?: "JK"
    val phoneDisplay = effectiveSettings.phoneNumber.ifBlank { "Dodaj numer telefonu" }
    val blikPhoneDisplay = effectiveSettings.phoneNumber.ifBlank { "Nie ustawiono" }
    val ibanDisplay = UserProfilePreferences.formatIbanForDisplay(effectiveSettings.iban)
    val currencyDisplay = UserProfilePreferences.currencyDisplayName(effectiveSettings.defaultCurrency)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceBase)
            .adaptiveContentWidth(MaxFormWidth)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Section 1: User Header Card (Centered hero layout with soft halo and quick contact strip, no border)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SettlrShapes.Card)
                    .background(SurfaceContainer)
                    .mintGlow()
                    .padding(horizontal = 18.dp, vertical = 20.dp)
            ) {
                // Quick "Edytuj" pill in top-right corner
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceContainerHigh)
                        .clickable { showEditNameSheet = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edytuj nazwę",
                        tint = ElectricEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Edytuj",
                        color = OnSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Avatar + camera badge
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clickable(onClick = launchAvatarPicker),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(86.dp)
                                .clip(CircleShape)
                                .background(SurfaceContainerHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarBitmap != null) {
                                Image(
                                    bitmap = avatarBitmap,
                                    contentDescription = "Avatar użytkownika",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = initials,
                                    color = ElectricEmerald,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Camera badge (shows upload spinner while syncing to Supabase)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(ElectricEmerald),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isUploadingAvatar) {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = "Zmień avatar",
                                    tint = Color.Black,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Display name + verified checkmark
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = displayName,
                            color = OnSurface,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Zweryfikowany",
                            tint = ElectricEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Verified status pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(AccentGreenContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ElectricEmerald)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "KONTO ZWERYFIKOWANE",
                                color = ElectricEmerald,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Contact info strip (Email + Phone)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showEditEmailSheet = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Email,
                                contentDescription = null,
                                tint = ElectricEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = emailText,
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .width(1.dp)
                                .height(18.dp)
                                .background(PillBorder)
                        )

                        Row(
                            modifier = Modifier
                                .weight(0.85f)
                                .clickable { showPhoneSheet = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Phone,
                                contentDescription = null,
                                tint = if (effectiveSettings.phoneNumber.isBlank()) OnSurfaceMuted else ElectricEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = phoneDisplay,
                                color = if (effectiveSettings.phoneNumber.isBlank()) OnSurfaceMuted else OnSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Payments and Settlements (no default text, no border)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Płatności i Rozliczenia",
                    color = OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettlrShapes.Card)
                        .background(SurfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Item 1: IBAN
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showIbanSheet = true }
                                .padding(vertical = 4.dp),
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
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AccountBalance,
                                        contentDescription = null,
                                        tint = OnSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Numer konta do zwrotów (IBAN)",
                                        color = OnSurfaceMuted,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(1.5.dp))
                                    Text(
                                        text = ibanDisplay,
                                        color = if (effectiveSettings.iban.isBlank()) OnSurfaceVariant else OnSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Zmień numer konta",
                                tint = OnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Divider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(PillBorder)
                        )

                        // Item 2: BLIK
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showPhoneSheet = true }
                                .padding(vertical = 4.dp),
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
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Smartphone,
                                        contentDescription = null,
                                        tint = OnSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Przelewy na telefon BLIK",
                                        color = OnSurfaceMuted,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(1.5.dp))
                                    Text(
                                        text = blikPhoneDisplay,
                                        color = if (effectiveSettings.phoneNumber.isBlank()) OnSurfaceVariant else OnSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Zmień numer telefonu BLIK",
                                tint = OnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Divider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(PillBorder)
                        )

                        // Item 3: Default currency
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showCurrencySheet = true }
                                .padding(vertical = 4.dp),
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
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Paid,
                                        contentDescription = null,
                                        tint = OnSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Domyślna waluta aplikacji",
                                        color = OnSurfaceMuted,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(1.5.dp))
                                    Text(
                                        text = currencyDisplay,
                                        color = OnSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Zmień domyślną walutę",
                                tint = OnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Groups and Friends
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Grupy i Znajomi",
                    color = OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                ProfileDirectoryCard(
                    icon = Icons.Outlined.Groups,
                    title = "Moje grupy",
                    subtitle = "Wszystkie aktywne rozliczenia",
                    count = groupsCount,
                    onClick = onManageGroupsClick
                )

                ProfileDirectoryCard(
                    icon = Icons.Outlined.Person,
                    title = "Znajomi",
                    subtitle = "Osoby ze wspólnych grup",
                    count = friendsCount,
                    onClick = onFriendsClick
                )
            }
        }

        // Section 4: App Preferences (matched typography with Groups/Payments cards, no border)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Preferencje Aplikacji",
                    color = OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettlrShapes.Card)
                        .background(SurfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PreferenceSwitchRow(
                            icon = Icons.Outlined.Notifications,
                            title = "Powiadomienia push",
                            subtitle = "Nowe wydatki i przypomnienia",
                            checked = effectiveSettings.pushNotificationsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.hasSystemPermission(context)) {
                                    try {
                                        notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } catch (_: Exception) {
                                        UserProfilePreferences.savePushNotifications(context, userId, false)
                                        updateSettings(effectiveSettings.copy(pushNotificationsEnabled = false))
                                        Toast.makeText(context, "Brak zgody na powiadomienia systemowe", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    UserProfilePreferences.savePushNotifications(context, userId, enabled)
                                    updateSettings(effectiveSettings.copy(pushNotificationsEnabled = enabled))
                                    if (enabled) {
                                        NotificationSyncScheduler.schedule(context)
                                    } else {
                                        NotificationSyncScheduler.cancel(context)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (enabled) "Włączono powiadomienia" else "Wyłączono powiadomienia",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )

                        // Divider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(PillBorder)
                        )

                        PreferenceSwitchRow(
                            icon = Icons.Outlined.Fingerprint,
                            title = "Zabezpieczenie aplikacji",
                            subtitle = "Odblokowanie odciskiem palca",
                            checked = effectiveSettings.biometricsEnabled,
                            onCheckedChange = { targetEnabled ->
                                val availability = checkBiometricAvailability(context)
                                if (targetEnabled) {
                                    if (availability != BiometricAvailability.Available) {
                                        Toast.makeText(
                                            context,
                                            biometricUnavailableMessage(availability),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        authenticateWithBiometrics(
                                            context = context,
                                            title = "Włącz zabezpieczenie",
                                            subtitle = "Potwierdź odciskiem palca, aby włączyć blokadę aplikacji",
                                            onSuccess = {
                                                UserProfilePreferences.saveBiometrics(context, userId, true)
                                                updateSettings(effectiveSettings.copy(biometricsEnabled = true))
                                                Toast.makeText(
                                                    context,
                                                    "Włączono zabezpieczenie odciskiem palca",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onError = { message ->
                                                if (!message.isNullOrBlank()) {
                                                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    }
                                } else {
                                    if (availability == BiometricAvailability.Available) {
                                        authenticateWithBiometrics(
                                            context = context,
                                            title = "Wyłącz zabezpieczenie",
                                            subtitle = "Potwierdź odciskiem palca, aby wyłączyć blokadę aplikacji",
                                            onSuccess = {
                                                UserProfilePreferences.saveBiometrics(context, userId, false)
                                                updateSettings(effectiveSettings.copy(biometricsEnabled = false))
                                                Toast.makeText(
                                                    context,
                                                    "Wyłączono zabezpieczenie odciskiem palca",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onError = { message ->
                                                if (!message.isNullOrBlank()) {
                                                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    } else {
                                        UserProfilePreferences.saveBiometrics(context, userId, false)
                                        updateSettings(effectiveSettings.copy(biometricsEnabled = false))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // Section 4b: Account & Security (username, email, password, no border)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Konto i bezpieczeństwo",
                    color = OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SettlrShapes.Card)
                        .background(SurfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccountActionRow(
                            icon = Icons.Outlined.Person,
                            title = "Nazwa użytkownika",
                            subtitle = displayName,
                            onClick = { showEditNameSheet = true }
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(PillBorder)
                        )

                        AccountActionRow(
                            icon = Icons.Outlined.Email,
                            title = "Adres e-mail",
                            subtitle = emailText,
                            onClick = { showEditEmailSheet = true }
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(PillBorder)
                        )

                        AccountActionRow(
                            icon = Icons.Outlined.Lock,
                            title = "Zmień hasło",
                            subtitle = "Ustaw nowe hasło logowania",
                            onClick = { showChangePasswordSheet = true }
                        )
                    }
                }
            }
        }

        // Section 5: Log out of account
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(DangerCardBg)
                    .border(1.dp, DangerBorder, RoundedCornerShape(999.dp))
                    .clickable { showLogoutDialog = true }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = null,
                        tint = ExpenseRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wyloguj się z konta",
                        color = ExpenseRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            TextButton(
                onClick = { showDeleteAccountSheet = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "Usuń konto", color = OnSurfaceVariant, fontSize = 13.sp)
            }
        }
    }

    // Logout confirmation dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = {
                Text(
                    text = "Wylogowanie",
                    color = OnSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Czy na pewno chcesz wylogować się z aplikacji Settlr?",
                    color = OnSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed)
                ) {
                    Text(text = "Wyloguj", color = OnSurface, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(text = "Anuluj", color = OnSurfaceVariant)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    if (showIbanSheet) {
        EditIbanBottomSheet(
            currentIban = effectiveSettings.iban,
            onDismissRequest = { showIbanSheet = false },
            onSaveIban = { normalizedIban ->
                UserProfilePreferences.saveIban(context, userId, normalizedIban)
                updateSettings(effectiveSettings.copy(iban = normalizedIban))
                showIbanSheet = false
                savePaymentDetailsToCloud(effectiveSettings.phoneNumber, normalizedIban, "Zapisano numer konta")
            },
            onClearIban = {
                UserProfilePreferences.saveIban(context, userId, "")
                updateSettings(effectiveSettings.copy(iban = ""))
                showIbanSheet = false
                savePaymentDetailsToCloud(effectiveSettings.phoneNumber, "", "Usunięto numer konta")
            }
        )
    }

    if (showPhoneSheet) {
        EditPhoneBottomSheet(
            currentPhone = effectiveSettings.phoneNumber,
            onDismissRequest = { showPhoneSheet = false },
            onSavePhone = { formattedPhone ->
                UserProfilePreferences.savePhoneNumber(context, userId, formattedPhone)
                updateSettings(effectiveSettings.copy(phoneNumber = formattedPhone))
                showPhoneSheet = false
                savePaymentDetailsToCloud(formattedPhone, effectiveSettings.iban, "Zapisano numer telefonu")
            },
            onClearPhone = {
                UserProfilePreferences.savePhoneNumber(context, userId, "")
                updateSettings(effectiveSettings.copy(phoneNumber = ""))
                showPhoneSheet = false
                savePaymentDetailsToCloud("", effectiveSettings.iban, "Usunięto numer telefonu")
            }
        )
    }

    if (showCurrencySheet) {
        DefaultCurrencyBottomSheet(
            selectedCurrency = effectiveSettings.defaultCurrency,
            onDismissRequest = { showCurrencySheet = false },
            onSelectCurrency = { code ->
                UserProfilePreferences.saveDefaultCurrency(context, userId, code)
                updateSettings(effectiveSettings.copy(defaultCurrency = code))
                showCurrencySheet = false
                Toast.makeText(context, "Domyślna waluta: $code", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showEditNameSheet) {
        EditAccountNameBottomSheet(
            currentName = displayName,
            onDismiss = { showEditNameSheet = false },
            onSave = { newName, currentPassword, onResult ->
                onUpdateAccountProfile(newName, currentPassword) { result ->
                    onResult(result)
                    result.onSuccess { message ->
                        showEditNameSheet = false
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showEditEmailSheet) {
        EditAccountEmailBottomSheet(
            currentEmail = emailText,
            onDismiss = { showEditEmailSheet = false },
            onSave = { newEmail, currentPassword, onResult ->
                onUpdateEmail(newEmail, currentPassword) { result ->
                    onResult(result)
                    result.onSuccess { message ->
                        showEditEmailSheet = false
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showDeleteAccountSheet) {
        DeleteAccountBottomSheet(
            onDismiss = { showDeleteAccountSheet = false },
            onDelete = { currentPassword, onResult ->
                onDeleteAccount(currentPassword) { result ->
                    onResult(result)
                    result.onSuccess { message ->
                        showDeleteAccountSheet = false
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showChangePasswordSheet) {
        ChangePasswordBottomSheet(
            onDismiss = { showChangePasswordSheet = false },
            onSave = { currentPassword, newPassword, confirmPassword, onResult ->
                onUpdatePassword(currentPassword, newPassword, confirmPassword) { result ->
                    onResult(result)
                    result.onSuccess { message ->
                        showChangePasswordSheet = false
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun AccountActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = OnSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    color = OnSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(1.5.dp))
                Text(
                    text = subtitle,
                    color = OnSurfaceMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = title,
            tint = OnSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ProfileDirectoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    count: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SettlrShapes.Card)
            .background(SurfaceContainer)
            .clickable(onClick = onClick)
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
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = OnSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    color = OnSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(1.5.dp))
                Text(
                    text = subtitle,
                    color = OnSurfaceMuted,
                    fontSize = 11.sp
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            CountBadge(count = count)
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = title,
                tint = OnSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = OnSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    color = OnSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(1.5.dp))
                Text(
                    text = subtitle,
                    color = OnSurfaceMuted,
                    fontSize = 11.sp
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnSurface,
                checkedTrackColor = ElectricEmerald,
                uncheckedThumbColor = OnSurfaceVariant,
                uncheckedTrackColor = SurfaceContainerHighest,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

