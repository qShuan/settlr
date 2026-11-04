package com.example.settlr.ui.theme

import androidx.compose.ui.graphics.Color

// Primary brand colors & positive balance (Electric Emerald)
val ElectricEmerald = Color(0xFF00E599)
val EmeraldDark = Color(0xFF008C784)
val Mint = ElectricEmerald
val MintPressed = Color(0xFF00C782)
val MintGlow = Color(0x3300E599)

// Statuses & Debts
val CoralRose = Color(0xFFF43F5E) // Debt / Negative balance
val SkyAccent = Color(0xFF38BDF8) // Category / Info

// Surface Layers (Surfaces Dark Mode)
val SurfaceLowest = Color(0xFF0C0E12)
val SurfaceBase = Color(0xFF111317)
val CardSheet = Color(0xFF22252C)
val CardBackgroundElevated = Color(0xFF1A1C22)

// Legacy alias mapping for theme consistency
val Background = SurfaceLowest
val CardBackground = CardSheet
val InputBackground = SurfaceBase
val Border = Color(0xFF2B2F38)
val BorderFocused = ElectricEmerald

// Segmented pill colors
val TabContainer = SurfaceBase
val TabSelected = CardSheet

// Text colors
val TextWhite = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)
val DarkButtonText = Color(0xFF042F2E)

// Backward compatibility
val Purple80 = Mint
val PurpleGrey80 = TextSecondary
val Pink80 = CardBackground
val Purple40 = Mint
val PurpleGrey40 = TextSecondary
val Pink40 = CardBackground
