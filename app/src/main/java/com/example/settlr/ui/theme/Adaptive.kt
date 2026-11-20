package com.example.settlr.ui.theme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material window width classes: phones are [Compact], small tablets / foldables / landscape phones [Medium], tablets [Expanded]. */
enum class WindowWidth { Compact, Medium, Expanded }

@Composable
fun currentWindowWidth(): WindowWidth {
    val widthDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return when {
        widthDp < 600.dp -> WindowWidth.Compact
        widthDp < 840.dp -> WindowWidth.Medium
        else -> WindowWidth.Expanded
    }
}

/** Material window height classes: [Compact] covers small phones and phones in landscape. */
enum class WindowHeight { Compact, Medium, Expanded }

@Composable
fun currentWindowHeight(): WindowHeight {
    val heightDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    return when {
        // Material puts the limit at 480dp; small phones (640dp) also need the tighter layout
        heightDp < 700.dp -> WindowHeight.Compact
        heightDp < 900.dp -> WindowHeight.Medium
        else -> WindowHeight.Expanded
    }
}

/** Widest a single column of content gets; past this, lines and cards become hard to scan. */
val MaxContentWidth = 720.dp

/** Forms and detail screens read better a bit narrower than lists. */
val MaxFormWidth = 640.dp

/**
 * Fills the available width on phones and centers the content in a column of at most [maxWidth]
 * on wider windows. Apply it to the scrolling container of a screen.
 */
fun Modifier.adaptiveContentWidth(maxWidth: Dp = MaxContentWidth): Modifier =
    this
        .fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = maxWidth)
