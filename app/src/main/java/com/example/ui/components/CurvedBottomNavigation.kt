package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppFontFamily
import com.example.ui.theme.LocalAppFontWeight
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.icon3DSelect
import com.example.ui.theme.press3D

enum class NavigationTab(
    val title: String,
    val filledIcon: ImageVector,
    val outlinedIcon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_home"),
    AUDIO("Audio", Icons.Filled.Headphones, Icons.Outlined.Headphones, "nav_tab_audio"),
    ME("Me", Icons.Filled.Person, Icons.Outlined.Person, "nav_tab_me")
}

private val NavPillShape = RoundedCornerShape(22.dp)
private val NavRippleColor = MixBlue.copy(alpha = 0.16f)
private val NavZeroInsets = WindowInsets(0, 0, 0, 0)
private val DarkInactiveNavColor = Color(0xFFCBD5E1)
private val DarkBarBackground = Color(0xFF0B0E14)
private val DarkBarBorder = Color(0xFF1E2633)

/**
 * Unified edge-to-edge bottom navigation bar anchored flush with the bottom edge,
 * keeping system navigation and landscape cutout insets inside the bar surface,
 * with instant zero-latency switching and global font weight/size support.
 */
@Composable
fun CurvedBottomNavigation(
    selectedTab: NavigationTab,
    onTabSelected: (NavigationTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    val strings = com.example.ui.language.LocalAppStrings.current
    val activeFontFamily = LocalAppFontFamily.current
    val activeFontWeight = LocalAppFontWeight.current
    val tabs = NavigationTab.entries
    val isLandscape = LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val landscapeSafeInsets = if (isLandscape) {
        WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(WindowInsetsSides.Horizontal)
    } else {
        NavZeroInsets
    }
    val bottomNavInsets = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)

    val latestSelectedTab by rememberUpdatedState(selectedTab)
    val latestOnTabSelected by rememberUpdatedState(onTabSelected)

    val selectedColor = MixBlue
    val inactiveColor = if (theme.isDark) DarkInactiveNavColor else theme.textSecondary
    val barBackground = if (theme.isDark) DarkBarBackground else theme.navBackground
    val barBorderColor = if (theme.isDark) DarkBarBorder else theme.border
    val rippleIndication = remember { ripple(bounded = true, color = NavRippleColor) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBackground)
            .testTag("bottom_navigation_container")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(barBorderColor)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(landscapeSafeInsets)
                .windowInsetsPadding(bottomNavInsets)
                .height(60.dp)
                .testTag("bottom_navigation_bar")
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val activeOrInactiveColor = if (isSelected) selectedColor else inactiveColor
                val tabTitle = when (tab) {
                    NavigationTab.HOME -> strings.home
                    NavigationTab.AUDIO -> strings.audio
                    NavigationTab.ME -> strings.me
                }
                val interactionSource = remember(tab) { MutableInteractionSource() }
                val onClickTab = remember(tab) {
                    {
                        if (tab != latestSelectedTab) {
                            latestOnTabSelected(tab)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .press3D(style = Press3DStyle.NAV_TAB)
                        .clip(NavPillShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = rippleIndication,
                            onClick = onClickTab
                        )
                        .padding(horizontal = 10.dp)
                        .testTag(tab.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) tab.filledIcon else tab.outlinedIcon,
                            contentDescription = tabTitle,
                            tint = activeOrInactiveColor,
                            modifier = Modifier
                                .size(20.dp)
                                .icon3DSelect(selected = isSelected)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tabTitle,
                            color = activeOrInactiveColor,
                            fontFamily = activeFontFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = activeFontWeight.composeWeight,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
