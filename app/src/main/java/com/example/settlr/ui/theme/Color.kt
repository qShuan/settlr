package com.example.settlr.ui.theme

import androidx.compose.ui.graphics.Color

// Primary brand colors & positive balance (Electric Emerald)
val ElectricEmerald = Color(0xFF00E599)
val EmeraldDark = Color(0xFF008C784)
val Mint = ElectricEmerald
val MintPressed = Color(0xFF00C782)
val MintGlow = Color(0x3300E599)
val AccentGreen = ElectricEmerald
val AccentGreenContainer = Color(0xFF0F261E)

// Statuses & Debts
val CoralRose = Color(0xFFF43F5E) // Debt / Negative balance
val SkyAccent = Color(0xFF38BDF8) // Category / Info
val ExpenseRed = Color(0xFFFF5252)
val AmberAccent = Color(0xFFFBBF24) // Warning / Reminder

// Danger / Destruction colors
val DangerRedBtn = Color(0xFFA6131F)
val DangerCardBg = Color(0xFF201014)
val DangerBorder = Color(0xFF4A1E24)

// Surface Layers (Surfaces Dark Mode)
val SurfaceLowest = Color(0xFF0C0E12)
val SurfaceBase = Color(0xFF111317)
val CardSheet = Color(0xFF22252C)
val CardBackgroundElevated = Color(0xFF1A1C22)
val CardInnerBg = Color(0xFF131418)
val CardBg = CardBackgroundElevated

// Buttons, Badges & Containers
val BtnDark = Color(0xFF262930)
val AvatarBgDark = Color(0xFF2C323B)
val PillBackground = Color(0xFF181B21)
val PillBorder = Color(0xFF252A34)
val ChipUnselected = Color(0xFF22262E)
val ChipBorder = Color(0xFF2F3540)

// Member Avatar Backgrounds
val MemberAvatarYou = Color(0xFF0F3B2E)
val MemberAvatarNegative = Color(0xFF3E1B24)
val MemberAvatarNeutral = Color(0xFF232B38)

// Legacy alias mapping for theme consistency
val Background = SurfaceLowest
val CardBackground = CardSheet
val InputBackground = SurfaceBase
val Border = Color(0xFF2B2F38)
val BorderFocused = ElectricEmerald

// Segmented pill colors
val TabContainer = SurfaceBase
val TabSelected = CardSheet

// Add expense screen (Figma "Dodaj Wydatek")
val SurfaceContainer = Color(0xFF1A1C20)
val SurfaceContainerHigh = Color(0xFF1E2024)
val SurfaceContainerHighest = Color(0xFF282A2E)
val OnSurface = Color(0xFFE2E2E8)
val OnSurfaceVariant = Color(0xFFBACBBE)
val MintText = Color(0xFF6DFFBA)

// Text colors
val TextWhite = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)
val DarkButtonText = Color(0xFF003822)
val DarkBtnText = DarkButtonText

// Backward compatibility
val Purple80 = Mint
val PurpleGrey80 = TextSecondary
val Pink80 = CardBackground
val Purple40 = Mint
val PurpleGrey40 = TextSecondary
val Pink40 = CardBackground

// Settlements theme colors
val BadgeGreenBg = Color(0xFF162520)
val BadgeRedBg = Color(0xFF2D1619)
val DividerDark = Color(0xFF252932)
val CardSurface = Color(0xFF1B1D22)
