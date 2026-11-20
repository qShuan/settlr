package com.example.settlr.ui.theme

import androidx.compose.ui.graphics.Color

// The whole app follows the "Dodaj Wydatek" (Figma) palette: a near-black base, layered
// containers that get lighter the deeper they nest, and mint accents. Older screens use the
// legacy names further down, which are aliases of these tokens so every screen stays in sync.

// Primary brand colors & positive balance (Electric Emerald)
val ElectricEmerald = Color(0xFF00E599)
val Mint = ElectricEmerald
val MintPressed = Color(0xFF00C782)
val MintGlow = Color(0x3300E599)
val MintText = Color(0xFF6DFFBA)
val MintGlowSecondary = Color(0xFF51E1A5)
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

// Surface layers, from the screen background up to inputs nested inside cards
val SurfaceBase = Color(0xFF111317)
val SurfaceContainer = Color(0xFF1A1C20)
val SurfaceContainerHigh = Color(0xFF1E2024)
val SurfaceContainerHighest = Color(0xFF282A2E)

// Text
val OnSurface = Color(0xFFE2E2E8)
val OnSurfaceVariant = Color(0xFFBACBBE)
val OnSurfaceMuted = Color(0xFF849588)
val DarkButtonText = Color(0xFF003822)

// Member Avatar Backgrounds
val MemberAvatarYou = Color(0xFF0F3B2E)
val MemberAvatarNegative = Color(0xFF3E1B24)
val MemberAvatarNeutral = Color(0xFF232B38)

val Border = Color(0xFF2B2F38)
val BorderFocused = ElectricEmerald

// ---- Legacy aliases (kept so older screens follow the shared palette) ----
val SurfaceLowest = SurfaceBase
val Background = SurfaceBase
val CardSheet = SurfaceContainer
val CardBackgroundElevated = SurfaceContainer
val CardBackground = SurfaceContainer
val CardBg = SurfaceContainer
val CardSurface = SurfaceContainer
val CardInnerBg = SurfaceContainerHigh
val InputBackground = SurfaceContainerHigh
val BtnDark = SurfaceContainerHighest
val AvatarBgDark = SurfaceContainerHighest
val PillBackground = SurfaceContainerHigh
val PillBorder = Color(0xFF2A2D33)
val ChipUnselected = SurfaceContainerHigh
val ChipBorder = Color(0xFF30333A)
val DividerDark = Color(0xFF26292E)
val TabContainer = SurfaceContainerHigh
val TabSelected = SurfaceContainerHighest
val TextWhite = OnSurface
val TextSecondary = OnSurfaceVariant
val TextMuted = OnSurfaceMuted
val DarkBtnText = DarkButtonText

// Settlements theme colors
val BadgeGreenBg = Color(0xFF162520)
val BadgeRedBg = Color(0xFF2D1619)
