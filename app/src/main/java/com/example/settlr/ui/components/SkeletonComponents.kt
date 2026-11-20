package com.example.settlr.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.example.settlr.ui.theme.SurfaceContainer
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SettlrShapes

@Composable
fun rememberShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val base = SurfaceContainerHigh
    val highlight = Color(0xFF2E333E)
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(translateAnim - 300f, 0f),
        end = Offset(translateAnim, 220f)
    )
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    brush: Brush = rememberShimmerBrush()
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

/**
 * Skeleton placeholder matching a user/participant card row.
 */
@Composable
fun PersonRowSkeleton(
    modifier: Modifier = Modifier,
    showCardBackground: Boolean = true,
    brush: Brush = rememberShimmerBrush()
) {
    val containerModifier = if (showCardBackground) {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceContainer)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    } else {
        modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    }

    Row(
        modifier = containerModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkeletonBox(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                brush = brush
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBox(
                    modifier = Modifier
                        .width(128.dp)
                        .height(13.dp),
                    shape = RoundedCornerShape(6.dp),
                    brush = brush
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(86.dp)
                        .height(10.dp),
                    shape = RoundedCornerShape(5.dp),
                    brush = brush
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        SkeletonBox(
            modifier = Modifier
                .width(64.dp)
                .height(28.dp),
            shape = RoundedCornerShape(999.dp),
            brush = brush
        )
    }
}

/**
 * Skeleton placeholder matching a group card on the dashboard.
 */
@Composable
fun GroupCardSkeleton(
    modifier: Modifier = Modifier,
    brush: Brush = rememberShimmerBrush()
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(SettlrShapes.Card)
            .background(SurfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    brush = brush
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(
                        modifier = Modifier
                            .width(140.dp)
                            .height(15.dp),
                        shape = RoundedCornerShape(6.dp),
                        brush = brush
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .width(90.dp)
                            .height(11.dp),
                        shape = RoundedCornerShape(5.dp),
                        brush = brush
                    )
                }
            }
            SkeletonBox(
                modifier = Modifier
                    .width(74.dp)
                    .height(26.dp),
                shape = RoundedCornerShape(999.dp),
                brush = brush
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                brush = brush
            )
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                brush = brush
            )
        }
    }
}

