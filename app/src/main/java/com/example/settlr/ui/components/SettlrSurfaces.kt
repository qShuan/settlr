package com.example.settlr.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.ui.theme.DarkButtonText
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.MintGlowSecondary
import com.example.settlr.ui.theme.MintText
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SettlrShapes
import com.example.settlr.ui.theme.SurfaceContainer

/**
 * Soft mint glows in the top-end and bottom-start corners: the signature of the hero cards.
 * Drawn as radial gradients rather than a blur, which would need API 31.
 */
fun Modifier.mintGlow(): Modifier = drawBehind {
    val topRadius = 80.dp.toPx()
    val bottomRadius = 70.dp.toPx()
    val topCenter = Offset(size.width - 32.dp.toPx(), 32.dp.toPx())
    val bottomCenter = Offset(30.dp.toPx(), size.height - 30.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(listOf(MintText.copy(alpha = 0.12f), Color.Transparent), topCenter, topRadius),
        radius = topRadius,
        center = topCenter
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(MintGlowSecondary.copy(alpha = 0.12f), Color.Transparent), bottomCenter, bottomRadius),
        radius = bottomRadius,
        center = bottomCenter
    )
}

/** The most important card of a screen (amounts, balances, summaries), highlighted with [mintGlow]. */
@Composable
fun GlowCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SettlrShapes.Card)
            .background(SurfaceContainer)
            .mintGlow()
            .padding(contentPadding),
        horizontalAlignment = horizontalAlignment,
        content = content
    )
}

/** Regular content section: a rounded container with consistent padding and spacing. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    verticalSpacing: Dp = 12.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SettlrShapes.Card)
            .background(SurfaceContainer)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        content = content
    )
}

/** Icon + title heading used at the top of a [SectionCard]. */
@Composable
fun SectionHeader(icon: ImageVector, title: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MintText, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = OnSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Small uppercase caption above a field or value. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = OnSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.55.sp,
        modifier = modifier.padding(start = 4.dp)
    )
}

/** Primary buttons stay tappable while a form is incomplete (tapping explains what is missing), just dimmed. */
fun primaryButtonColor(enabled: Boolean): Color =
    if (enabled) ElectricEmerald else ElectricEmerald.copy(alpha = 0.55f)

/** Full-width mint pill, the main call to action of a screen. */
@Composable
fun PrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(SettlrShapes.Pill)
            .background(primaryButtonColor(enabled || isLoading))
            .clickable(enabled = !isLoading, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = DarkButtonText, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = DarkButtonText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text,
            color = DarkButtonText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
