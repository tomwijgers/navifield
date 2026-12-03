package com.navifield.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.domain.model.ThemeMode
import com.navifield.ui.components.toUserMessage
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Settings screen wired to [SettingsViewModel] with extension slots for later milestones.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onEditServer: () -> Unit,
    onDisconnected: () -> Unit,
    syncStatusText: String? = null,
    isSyncing: Boolean = false,
    onSyncNow: (() -> Unit)? = null,
    playbackQualitySlot: (@Composable () -> Unit)? = null,
    scrobblingSlot: (@Composable () -> Unit)? = null,
    storageSlot: (@Composable () -> Unit)? = null,
    geminiAiSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val currentOnDisconnected by rememberUpdatedState(onDisconnected)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.Disconnected -> currentOnDisconnected()
            }
        }
    }

    SettingsScreenContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onEditServer = onEditServer,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onRequestDisconnect = viewModel::onRequestDisconnect,
        onDismissDisconnectDialog = viewModel::onDismissDisconnectDialog,
        onClearAllSecretsToggled = viewModel::onClearAllSecretsToggled,
        onConfirmDisconnect = viewModel::onConfirmDisconnect,
        syncStatusText = syncStatusText ?: state.syncStatusText,
        isSyncing = isSyncing || state.isSyncing,
        onSyncNow = onSyncNow ?: viewModel::onSyncNow,
        playbackQualitySlot =
            playbackQualitySlot ?: {
                PlaybackQualitySettingsSection(
                    wifiQuality = state.wifiStreamQuality,
                    cellularQuality = state.cellularStreamQuality,
                    onWifiQualityUpdate = viewModel::onWifiStreamQualityUpdated,
                    onCellularQualityUpdate = viewModel::onCellularStreamQualityUpdated,
                )
            },
        scrobblingSlot =
            scrobblingSlot ?: {
                ScrobblingSettingsSection(
                    scrobblingEnabled = state.scrobblingEnabled,
                    pendingScrobbleCount = state.pendingScrobbleCount,
                    isFlushing = state.isFlushingScrobbles,
                    statusText = state.scrobbleStatusText,
                    onScrobblingEnabledChange = viewModel::onScrobblingEnabledChanged,
                    onFlushNow = viewModel::onFlushScrobblesNow,
                )
            },
        storageSlot = storageSlot,
        geminiAiSlot = geminiAiSlot,
        modifier = modifier,
    )
}

/**
 * Stateless Settings layout following the Navifield Design System section anatomy.
 */
@Composable
fun SettingsScreenContent(
    state: SettingsUiState,
    onNavigateBack: () -> Unit,
    onEditServer: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onRequestDisconnect: () -> Unit,
    onDismissDisconnectDialog: () -> Unit,
    onClearAllSecretsToggled: (Boolean) -> Unit,
    onConfirmDisconnect: () -> Unit,
    syncStatusText: String? = null,
    isSyncing: Boolean = false,
    onSyncNow: (() -> Unit)? = null,
    playbackQualitySlot: (@Composable () -> Unit)? = null,
    scrobblingSlot: (@Composable () -> Unit)? = null,
    storageSlot: (@Composable () -> Unit)? = null,
    geminiAiSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surfacePrimary,
        contentColor = colors.textPrimary,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.spaceLG),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceLG),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = "Settings",
                    style = typography.displayHeader,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            // Server & Sync
            if (state.error != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
                    shape = NavifieldTheme.shapes.coverArt,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(spacing.spaceMD),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = "Settings error",
                            tint = colors.statusError,
                        )
                        Text(
                            text = state.error.toUserMessage(),
                            style = typography.bodySubtitle,
                            color = colors.statusError,
                        )
                    }
                }
            }

            SettingsSectionCard(title = "Server & Sync") {
                val config = state.serverConfig
                if (config != null) {
                    Text(
                        text = config.baseUrl,
                        style = typography.titleTrack,
                        color = colors.textPrimary,
                    )
                    Text(
                        text =
                            buildString {
                                append("User: ${config.username}")
                                if (!config.serverVersion.isNullOrBlank()) {
                                    append(" • ${config.serverType ?: "Server"} ${config.serverVersion}")
                                }
                            },
                        style = typography.bodySubtitle,
                        color = colors.textSecondary,
                    )
                } else {
                    Text(
                        text = "No active Navidrome server configured",
                        style = typography.bodySubtitle,
                        color = colors.textSecondary,
                    )
                }

                if (!syncStatusText.isNullOrBlank()) {
                    Text(
                        text = syncStatusText,
                        style = typography.bodySubtitle,
                        color = colors.textSecondary,
                    )
                }

                if (onSyncNow != null) {
                    OutlinedButton(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        shape = NavifieldTheme.shapes.pill,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .sizeIn(
                                    minWidth = spacing.minTouchTarget,
                                    minHeight = spacing.minTouchTarget,
                                ),
                    ) {
                        Text(if (isSyncing) "Syncing..." else "Sync Now")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                ) {
                    OutlinedButton(
                        onClick = onEditServer,
                        shape = NavifieldTheme.shapes.pill,
                        modifier =
                            Modifier
                                .weight(1f)
                                .sizeIn(
                                    minWidth = spacing.minTouchTarget,
                                    minHeight = spacing.minTouchTarget,
                                ),
                    ) {
                        Text("Edit Server")
                    }

                    Button(
                        onClick = onRequestDisconnect,
                        enabled = !state.isDisconnecting,
                        shape = NavifieldTheme.shapes.pill,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = colors.statusError,
                                contentColor = colors.surfacePrimary,
                            ),
                        modifier =
                            Modifier
                                .weight(1f)
                                .sizeIn(
                                    minWidth = spacing.minTouchTarget,
                                    minHeight = spacing.minTouchTarget,
                                ),
                    ) {
                        Text("Disconnect")
                    }
                }
            }

            // Appearance
            SettingsSectionCard(title = "Appearance") {
                Text(
                    text = "Theme",
                    style = typography.bodySubtitle,
                    color = colors.textSecondary,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                    verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val label =
                            when (mode) {
                                ThemeMode.DARK -> "Dark"
                                ThemeMode.LIGHT -> "Light"
                                ThemeMode.SYSTEM -> "System"
                            }
                        FilterChip(
                            selected = state.themeMode == mode,
                            onClick = { onThemeModeSelected(mode) },
                            label = { Text(label) },
                            shape = NavifieldTheme.shapes.pill,
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentPrimary,
                                    selectedLabelColor = colors.surfacePrimary,
                                    containerColor = colors.surfaceInteractive,
                                    labelColor = colors.textPrimary,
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

            // Extension slots for Milestones 2–5
            playbackQualitySlot?.invoke()
            scrobblingSlot?.invoke()
            storageSlot?.invoke()
            geminiAiSlot?.invoke()
        }
    }

    if (state.showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = onDismissDisconnectDialog,
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Disconnect Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.spaceSM)) {
                    Text(
                        text = "This removes your Navidrome server credentials and clears locally cached library metadata and media files.",
                        style = typography.bodySubtitle,
                    )
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = spacing.minTouchTarget)
                                .testTag("disconnect_clear_all_checkbox")
                                .toggleable(
                                    value = state.clearAllSecretsChecked,
                                    role = Role.Checkbox,
                                    onValueChange = onClearAllSecretsToggled,
                                ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                    ) {
                        Checkbox(
                            checked = state.clearAllSecretsChecked,
                            onCheckedChange = null,
                        )
                        Text(
                            text = "Also clear Gemini API key and all saved secrets",
                            style = typography.bodySubtitle,
                            color = colors.textPrimary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDisconnect,
                    shape = NavifieldTheme.shapes.pill,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colors.statusError,
                            contentColor = colors.surfacePrimary,
                        ),
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    Text("Confirm Disconnect")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDisconnectDialog,
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    Text("Cancel", color = colors.textPrimary)
                }
            },
        )
    }
}

@Composable
internal fun SettingsSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
        shape = NavifieldTheme.shapes.coverArt,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.spaceLG),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        ) {
            Text(
                text = title,
                style = NavifieldTheme.typography.titleSection,
                color = colors.textPrimary,
            )
            content()
        }
    }
}
