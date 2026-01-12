package com.securebox.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.securebox.navigation.MainTab
import com.securebox.ui.theme.*

/**
 * Modern bottom navigation bar
 */
@Composable
fun SecureBoxBottomNavigation(
    currentTab: MainTab,
    onTabSelected: (MainTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeepBlack)
    ) {
        // Separator line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(PremiumSeparator)
        )

        // Tab items row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top
        ) {
            MainTab.tabs.forEach { tab ->
                ModernTabItem(
                    tab = tab,
                    selected = currentTab.route == tab.route,
                    onClick = { onTabSelected(tab) }
                )
            }
        }
    }
}

@Composable
private fun ModernTabItem(
    tab: MainTab,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.95f,
        animationSpec = PremiumAnimations.quickSpring,
        label = "tabScale"
    )

    val tabColor = when (tab.route) {
        "crypto" -> VibrantBlue
        "security" -> VibrantPurple
        "media" -> VibrantCyan
        "privacy" -> VibrantPink
        else -> VibrantBlue
    }

    val iconColor by animateColorAsState(
        targetValue = if (selected) tabColor else TextSecondary,
        animationSpec = tween(PremiumAnimations.DURATION_FAST),
        label = "tabIconColor"
    )

    val textColor by animateColorAsState(
        targetValue = if (selected) tabColor else TextTertiary,
        animationSpec = tween(PremiumAnimations.DURATION_FAST),
        label = "tabTextColor"
    )

    Column(
        modifier = Modifier
            .scale(scale)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClick() }
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (selected) tab.filledIcon else tab.outlinedIcon,
            contentDescription = stringResource(tab.titleRes),
            tint = iconColor,
            modifier = Modifier.size(28.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(tab.titleRes),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor
        )
    }
}
