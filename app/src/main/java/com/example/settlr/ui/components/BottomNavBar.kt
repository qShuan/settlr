package com.example.settlr.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.asPaddingValues
import com.example.settlr.R
import com.example.settlr.ui.theme.AppTheme
import com.example.settlr.ui.theme.Mint

enum class NavDestination(val label: String, @DrawableRes val icon: Int) {
    GROUPS("Grupy", R.drawable.ic_nav_groups),
    ACTIVITY("Aktywność", R.drawable.ic_nav_activity),
    SETTLEMENTS("Rozliczenia", R.drawable.ic_nav_settlements),
    PROFILE("Profil", R.drawable.ic_nav_profile)
}

private val NavBackground = Color(0xE61A1C20)
private val NavInactive = Color(0xFFBACBBE)
private val AddIconColor = Color(0xFF00613E)
private val BarHeight = 64.dp
private val FabSize = 56.dp
private val FabOverflow = 20.dp

@Composable
fun BottomNavBar(
    selected: NavDestination,
    onDestinationSelected: (NavDestination) -> Unit,
    onAddExpenseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Outer box is taller than the bar so the raised FAB stays inside the hit-test bounds.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(BarHeight + FabOverflow + bottomInset)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(BarHeight + bottomInset)
                .shadow(elevation = 16.dp, clip = false)
                .background(NavBackground)
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset)
                .fillMaxWidth()
                .height(BarHeight)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(NavDestination.GROUPS, selected, onDestinationSelected)
            NavItem(NavDestination.ACTIVITY, selected, onDestinationSelected)
            Box(modifier = Modifier.weight(1f))
            NavItem(NavDestination.SETTLEMENTS, selected, onDestinationSelected)
            NavItem(NavDestination.PROFILE, selected, onDestinationSelected)
        }

        AddExpenseButton(
            onClick = onAddExpenseClick,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset + BarHeight - (FabSize - FabOverflow))
        )
    }
}

@Composable
private fun RowScope.NavItem(
    destination: NavDestination,
    selected: NavDestination,
    onSelected: (NavDestination) -> Unit
) {
    val isSelected = destination == selected
    val color = if (isSelected) Mint else NavInactive

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = { onSelected(destination) }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(28.dp)
                .background(
                    color = if (isSelected) Mint.copy(alpha = 0.15f) else Color.Transparent,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(destination.icon),
                contentDescription = null,
                tint = color
            )
        }
        Text(
            text = destination.label,
            color = color,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.44.sp,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun AddExpenseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(FabSize)
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = Mint.copy(alpha = 0.35f),
                spotColor = Mint.copy(alpha = 0.35f)
            )
            .background(Mint, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_add),
            contentDescription = "Dodaj wydatek",
            tint = AddIconColor
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0C1015)
@Composable
private fun BottomNavBarPreview() {
    AppTheme {
        var selected by remember { mutableStateOf(NavDestination.GROUPS) }
        BottomNavBar(selected, { selected = it }, {})
    }
}
