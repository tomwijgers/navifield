package com.navifield.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavDestination
import com.navifield.ui.navigation.TopLevelDestination
import com.navifield.ui.navigation.matches
import com.navifield.ui.theme.NavifieldTheme

/**
 * Root scaffold providing the global offline/sync chrome, reserved mini-player slot, and 3-tab bottom bar.
 */
@Composable
fun NavifieldScaffoldChrome(
    currentDestination: NavDestination?,
    showBottomBar: Boolean,
    isOffline: Boolean,
    isSyncing: Boolean,
    syncProgress: Float?,
    onSelectTab: (TopLevelDestination) -> Unit,
    miniPlayerSlot: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = NavifieldTheme.colors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.surfacePrimary,
        contentColor = colors.textPrimary,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = snackbarHost,
        bottomBar = {
            if (showBottomBar) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (miniPlayerSlot != null) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = NavifieldTheme.spacing.spaceSM,
                                        vertical = NavifieldTheme.spacing.spaceXS,
                                    ),
                        ) {
                            miniPlayerSlot()
                        }
                    }
                    NavifieldBottomBar(
                        currentDestination = currentDestination,
                        onSelectTab = onSelectTab,
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
        ) {
            OfflineBanner(isOffline = isOffline)
            SyncProgressBar(isSyncing = isSyncing, progress = syncProgress)
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun NavifieldBottomBar(
    currentDestination: NavDestination?,
    onSelectTab: (TopLevelDestination) -> Unit,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    NavigationBar(
        containerColor = colors.surfaceElevated,
        contentColor = colors.textPrimary,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = destination.matches(currentDestination)
            val icon =
                when (destination) {
                    TopLevelDestination.HOME -> Icons.Filled.Home
                    TopLevelDestination.SEARCH -> Icons.Filled.Search
                    TopLevelDestination.LIBRARY -> Icons.Filled.LibraryMusic
                }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(destination) },
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors =
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.accentPrimary,
                        selectedTextColor = colors.accentPrimary,
                        indicatorColor = colors.surfaceInteractive,
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary,
                    ),
                modifier =
                    Modifier.sizeIn(
                        minWidth = spacing.minTouchTarget,
                        minHeight = spacing.minTouchTarget,
                    ),
            )
        }
    }
}
