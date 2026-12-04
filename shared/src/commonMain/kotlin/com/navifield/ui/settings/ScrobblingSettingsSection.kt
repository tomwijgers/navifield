package com.navifield.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.navifield.ui.theme.NavifieldTheme

/**
 * Settings section for Navidrome scrobbling toggle, pending offline scrobble count,
 * and manual Flush Now action.
 */
@Composable
fun ScrobblingSettingsSection(
    scrobblingEnabled: Boolean,
    pendingScrobbleCount: Int,
    isFlushing: Boolean,
    statusText: String?,
    onScrobblingEnabledChange: (Boolean) -> Unit,
    onFlushNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    SettingsSectionCard(
        title = "Scrobbling",
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
            ) {
                Text(
                    text = "Submit plays to Navidrome",
                    style = typography.titleTrack,
                    color = colors.textPrimary,
                )
                Text(
                    text = "Queues completed listens offline and flushes automatically on reconnect.",
                    style = typography.bodySubtitle,
                    color = colors.textSecondary,
                )
            }
            Switch(
                checked = scrobblingEnabled,
                onCheckedChange = onScrobblingEnabledChange,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = colors.surfacePrimary,
                        checkedTrackColor = colors.accentPrimary,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.surfaceInteractive,
                    ),
                modifier =
                    Modifier
                        .sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        )
                        .semantics {
                            contentDescription = "Submit plays to Navidrome"
                        }
                        .testTag("scrobbling_enabled_switch"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
        ) {
            Text(
                text = "Pending offline scrobbles",
                style = typography.bodySubtitle,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = pendingScrobbleCount.toString(),
                style = typography.labelMono,
                color = colors.textPrimary,
                modifier = Modifier.testTag("pending_scrobble_count"),
            )
        }

        if (!statusText.isNullOrBlank()) {
            Text(
                text = statusText,
                style = typography.bodySubtitle,
                color = colors.textSecondary,
            )
        }

        OutlinedButton(
            onClick = onFlushNow,
            enabled = scrobblingEnabled && pendingScrobbleCount > 0 && !isFlushing,
            shape = NavifieldTheme.shapes.pill,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .sizeIn(
                        minWidth = spacing.minTouchTarget,
                        minHeight = spacing.minTouchTarget,
                    )
                    .testTag("flush_scrobbles_button"),
        ) {
            Text(if (isFlushing) "Flushing..." else "Flush Now")
        }
    }
}
