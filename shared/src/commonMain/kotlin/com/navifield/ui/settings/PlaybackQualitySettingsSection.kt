package com.navifield.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.ui.theme.NavifieldTheme

private val TRANSCODE_CODECS = listOf(AudioCodec.OPUS, AudioCodec.MP3, AudioCodec.AAC)
private val TRANSCODE_BITRATES_KBPS = listOf(128, 192, 256, 320)

/**
 * Settings section for independent Wi-Fi and Cellular streaming quality presets.
 */
@Composable
fun PlaybackQualitySettingsSection(
    wifiQuality: StreamQualityConfig,
    cellularQuality: StreamQualityConfig,
    onWifiQualityUpdate: ((StreamQualityConfig) -> StreamQualityConfig) -> Unit,
    onCellularQualityUpdate: ((StreamQualityConfig) -> StreamQualityConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsSectionCard(
        title = "Playback & Quality",
        modifier = modifier,
    ) {
        TransportQualitySelector(
            label = "Wi-Fi Streaming",
            tagPrefix = "wifi",
            config = wifiQuality,
            onQualityUpdate = onWifiQualityUpdate,
        )
        TransportQualitySelector(
            label = "Cellular Streaming",
            tagPrefix = "cellular",
            config = cellularQuality,
            onQualityUpdate = onCellularQualityUpdate,
        )
    }
}

@Composable
private fun TransportQualitySelector(
    label: String,
    tagPrefix: String,
    config: StreamQualityConfig,
    onQualityUpdate: ((StreamQualityConfig) -> StreamQualityConfig) -> Unit,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Text(
        text = label,
        style = typography.bodySubtitle,
        color = colors.textSecondary,
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
        verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
    ) {
        StreamQualityConfig.Mode.entries.forEach { mode ->
            val modeLabel =
                when (mode) {
                    StreamQualityConfig.Mode.ORIGINAL_RAW -> "Original / Raw"
                    StreamQualityConfig.Mode.TRANSCODED -> "Transcoded"
                }
            QualityFilterChip(
                sectionLabel = label,
                selected = config.mode == mode,
                label = modeLabel,
                onClick = { onQualityUpdate { current -> current.copy(mode = mode) } },
                modifier = Modifier.testTag("${tagPrefix}_mode_${mode.name}"),
            )
        }
    }

    if (config.mode == StreamQualityConfig.Mode.TRANSCODED) {
        Text(
            text = "Codec",
            style = typography.labelMono,
            color = colors.textSecondary,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
        ) {
            TRANSCODE_CODECS.forEach { codec ->
                QualityFilterChip(
                    sectionLabel = label,
                    selected = config.codec == codec,
                    label = codec.name,
                    onClick = { onQualityUpdate { current -> current.copy(codec = codec) } },
                    modifier = Modifier.testTag("${tagPrefix}_codec_${codec.name}"),
                )
            }
        }

        Text(
            text = "Max Bitrate",
            style = typography.labelMono,
            color = colors.textSecondary,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
        ) {
            TRANSCODE_BITRATES_KBPS.forEach { kbps ->
                QualityFilterChip(
                    sectionLabel = label,
                    selected = config.maxBitrateKbps == kbps,
                    label = "$kbps kbps",
                    onClick = { onQualityUpdate { current -> current.copy(maxBitrateKbps = kbps) } },
                    modifier = Modifier.testTag("${tagPrefix}_bitrate_$kbps"),
                )
            }
        }
    }
}

@Composable
private fun QualityFilterChip(
    sectionLabel: String,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    FilterChip(
        selected = selected,
        onClick = onClick,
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
            modifier
                .semantics { contentDescription = "$sectionLabel: $label" }
                .sizeIn(
                    minWidth = spacing.minTouchTarget,
                    minHeight = spacing.minTouchTarget,
                ),
    )
}
