package com.example.settlr.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Paid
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.repository.ProfileRepository
import kotlinx.coroutines.launch
import java.io.File
import com.example.settlr.ui.components.DefaultCurrencyBottomSheet
import com.example.settlr.ui.components.EditIbanBottomSheet
import com.example.settlr.ui.components.EditPhoneBottomSheet
import com.example.settlr.ui.theme.AccentGreen
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AvatarBgDark
import com.example.settlr.ui.theme.Background
import com.example.settlr.ui.theme.BtnDark
import com.example.settlr.ui.theme.CardBg
import com.example.settlr.ui.theme.CardInnerBg
import com.example.settlr.ui.theme.DangerBorder
import com.example.settlr.ui.theme.DangerCardBg
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.PillBorder
import com.example.settlr.ui.theme.TextMuted
import com.example.settlr.ui.theme.TextSecondary
import com.example.settlr.ui.theme.TextWhite

@Composable
fun ProfileScreen(
    currentUser: SupabaseUser?,
    modifier: Modifier = Modifier,
    groupsCount: Int = 4,
    profileSettings: UserProfileSettings? = null,
    onProfileSettingsChanged: (UserProfileSettings) -> Unit = {},
    onLogout: () -> Unit = {},
    onManageGroupsClick: () -> Unit = {}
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
    val launchAvatarPicker = {
        if (!isUploadingAvatar) {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showIbanSheet by remember { mutableStateOf(false) }
    var showPhoneSheet by remember { mutableStateOf(false) }
    var showCurrencySheet by remember { mutableStateOf(false) }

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
            .background(Background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Section 1: User Header Card (Avatar on the left, details on the right, no border)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardBg)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Avatar circle with camera edit badge on the left
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clickable(onClick = launchAvatarPicker),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(AvatarBgDark),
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
                                    color = AccentGreen,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Camera badge (shows upload spinner while syncing to Supabase)
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(AccentGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isUploadingAvatar) {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(13.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = "Zmień avatar",
                                    tint = Color.Black,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    // User details on the right with tight vertical spacing
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        // Name + verified checkmark
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = displayName,
                                color = TextWhite,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Zweryfikowany",
                                tint = AccentGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Account verified tag
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(AccentGreenContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(AccentGreen)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "KONTO ZWERYFIKOWANE",
                                    color = AccentGreen,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // Email row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Email,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = emailText,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Phone row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showPhoneSheet = true }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Phone,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = phoneDisplay,
                                color = if (effectiveSettings.phoneNumber.isBlank()) TextMuted else TextSecondary,
                                fontSize = 12.sp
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
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardBg)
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
                                        .background(CardInnerBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AccountBalance,
                                        contentDescription = null,
                                        tint = TextWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Numer konta do zwrotów (IBAN)",
                                        color = TextMuted,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(1.5.dp))
                                    Text(
                                        text = ibanDisplay,
                                        color = if (effectiveSettings.iban.isBlank()) TextSecondary else TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Zmień numer konta",
                                tint = TextSecondary,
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
                                        .background(CardInnerBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Smartphone,
                                        contentDescription = null,
                                        tint = TextWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Przelewy na telefon BLIK",
                                        color = TextMuted,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(1.5.dp))
                                    Text(
                                        text = blikPhoneDisplay,
                                        color = if (effectiveSettings.phoneNumber.isBlank()) TextSecondary else TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Zmień numer telefonu BLIK",
                                tint = TextSecondary,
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
                                        .background(CardInnerBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Paid,
                                        contentDescription = null,
                                        tint = TextWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Domyślna waluta aplikacji",
                                        color = TextMuted,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(1.5.dp))
                                    Text(
                                        text = currencyDisplay,
                                        color = TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Zmień domyślną walutę",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Groups and Contacts (no border, no avatars, no manage button)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Grupy i Kontakty",
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardBg)
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Tile 1: My groups
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CardInnerBg)
                                .clickable { onManageGroupsClick() }
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(AccentGreenContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Group,
                                            contentDescription = null,
                                            tint = AccentGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = "$groupsCount",
                                        color = TextWhite,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Moje grupy",
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 16.sp
                                )
                                Text(
                                    text = "Wszystkie aktywne",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }

                        // Tile 2: Friends
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CardInnerBg)
                                .clickable {
                                    Toast.makeText(context, "Lista kontaktów w przygotowaniu", Toast.LENGTH_SHORT).show()
                                }
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(AccentGreenContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Smartphone,
                                            contentDescription = null,
                                            tint = AccentGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = "18",
                                        color = TextWhite,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Znajomi",
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 16.sp
                                )
                                Text(
                                    text = "Zapisane kontakty",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 4: App Preferences (no strike-through options, no border)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Preferencje Aplikacji",
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardBg)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Push notifications switch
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
                                        .background(CardInnerBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = null,
                                        tint = TextWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Powiadomienia push",
                                        color = TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 16.sp
                                    )
                                    Text(
                                        text = "Nowe wydatki i przypomnienia",
                                        color = TextMuted,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp
                                    )
                                }
                            }

                            Switch(
                                checked = effectiveSettings.pushNotificationsEnabled,
                                onCheckedChange = { enabled ->
                                    UserProfilePreferences.savePushNotifications(context, userId, enabled)
                                    updateSettings(effectiveSettings.copy(pushNotificationsEnabled = enabled))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TextWhite,
                                    checkedTrackColor = AccentGreen,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = BtnDark,
                                    uncheckedBorderColor = Color.Transparent
                                )
                            )
                        }

                        // Divider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(PillBorder)
                        )

                        // Biometrics / security switch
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
                                        .background(CardInnerBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Fingerprint,
                                        contentDescription = null,
                                        tint = TextWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Zabezpieczenia",
                                        color = TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 16.sp
                                    )
                                    Text(
                                        text = "Biometria (Face ID / Odcisk)",
                                        color = TextMuted,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp
                                    )
                                }
                            }

                            Switch(
                                checked = effectiveSettings.biometricsEnabled,
                                onCheckedChange = { enabled ->
                                    UserProfilePreferences.saveBiometrics(context, userId, enabled)
                                    updateSettings(effectiveSettings.copy(biometricsEnabled = enabled))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TextWhite,
                                    checkedTrackColor = AccentGreen,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = BtnDark,
                                    uncheckedBorderColor = Color.Transparent
                                )
                            )
                        }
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
    }

    // Logout confirmation dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = {
                Text(
                    text = "Wylogowanie",
                    color = TextWhite,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Czy na pewno chcesz wylogować się z aplikacji Settlr?",
                    color = TextSecondary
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
                    Text(text = "Wyloguj", color = TextWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(text = "Anuluj", color = TextSecondary)
                }
            },
            containerColor = CardBg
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
                Toast.makeText(context, "Zapisano numer konta", Toast.LENGTH_SHORT).show()
            },
            onClearIban = {
                UserProfilePreferences.saveIban(context, userId, "")
                updateSettings(effectiveSettings.copy(iban = ""))
                showIbanSheet = false
                Toast.makeText(context, "Usunięto numer konta", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(context, "Zapisano numer telefonu", Toast.LENGTH_SHORT).show()
            },
            onClearPhone = {
                UserProfilePreferences.savePhoneNumber(context, userId, "")
                updateSettings(effectiveSettings.copy(phoneNumber = ""))
                showPhoneSheet = false
                Toast.makeText(context, "Usunięto numer telefonu", Toast.LENGTH_SHORT).show()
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
}

