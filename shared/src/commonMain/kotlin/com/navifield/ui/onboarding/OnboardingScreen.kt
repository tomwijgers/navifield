package com.navifield.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.ui.components.toUserMessage
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Onboarding / Edit Server route composable wired to [OnboardingViewModel].
 */
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    onConnected: () -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val currentOnConnected by rememberUpdatedState(onConnected)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                OnboardingEvent.Connected -> currentOnConnected()
            }
        }
    }

    OnboardingScreenContent(
        state = state,
        onServerUrlChanged = viewModel::onServerUrlChanged,
        onUsernameChanged = viewModel::onUsernameChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onTogglePasswordVisibility = viewModel::onTogglePasswordVisibility,
        onTestConnection = viewModel::onTestConnection,
        onSaveAndSync = viewModel::onSaveAndSync,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

/**
 * Stateless Onboarding UI rendered using [NavifieldTheme] tokens and accessible 48.dp+ controls.
 */
@Composable
fun OnboardingScreenContent(
    state: OnboardingUiState,
    onServerUrlChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onTestConnection: () -> Unit,
    onSaveAndSync: () -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val isBusy = state.isTestingConnection || state.isSaving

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
            verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            ) {
                if (state.isEditMode && onNavigateBack != null) {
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
                }
                Text(
                    text = if (state.isEditMode) "Edit Navidrome Server" else "Connect to Navidrome",
                    style = typography.displayHeader,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = "Enter your self-hosted Navidrome URL (HTTPS or LAN/Tailscale HTTP) and account credentials.",
                style = typography.bodySubtitle,
                color = colors.textSecondary,
            )

            OutlinedTextField(
                value = state.serverUrl,
                onValueChange = onServerUrlChanged,
                label = { Text("Server URL") },
                placeholder = { Text("https://music.example.com or http://192.168.1.10:4533") },
                singleLine = true,
                isError = state.urlValidationError != null,
                supportingText =
                    state.urlValidationError?.let { hint ->
                        {
                            Text(
                                text = hint,
                                color = colors.statusError,
                                style = typography.bodySubtitle,
                            )
                        }
                    },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.username,
                onValueChange = onUsernameChanged,
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.password,
                onValueChange = onPasswordChanged,
                label = { Text("Password") },
                singleLine = true,
                visualTransformation =
                    if (state.isPasswordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(
                        onClick = onTogglePasswordVisibility,
                        modifier =
                            Modifier.sizeIn(
                                minWidth = spacing.minTouchTarget,
                                minHeight = spacing.minTouchTarget,
                            ),
                    ) {
                        Icon(
                            imageVector =
                                if (state.isPasswordVisible) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                            contentDescription = if (state.isPasswordVisible) "Hide password" else "Show password",
                            tint = colors.textSecondary,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.testResult != null) {
                val config = state.testResult.config
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
                    shape = NavifieldTheme.shapes.coverArt,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.spaceMD),
                        verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Connection succeeded",
                                tint = colors.accentPrimary,
                            )
                            Text(
                                text = "Connected (${state.testResult.latencyMs} ms)",
                                style = typography.labelMono,
                                color = colors.accentPrimary,
                            )
                        }
                        val identity =
                            buildString {
                                append(config.serverType ?: "Subsonic")
                                if (!config.serverVersion.isNullOrBlank()) {
                                    append(" ")
                                    append(config.serverVersion)
                                }
                                if (config.openSubsonic) {
                                    append(" • OpenSubsonic")
                                }
                            }
                        Text(
                            text = identity,
                            style = typography.bodySubtitle,
                            color = colors.textPrimary,
                        )
                    }
                }
            }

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
                            contentDescription = "Connection error",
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

            Spacer(modifier = Modifier.height(spacing.spaceXS))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            ) {
                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = !isBusy,
                    shape = NavifieldTheme.shapes.pill,
                    modifier =
                        Modifier
                            .weight(1f)
                            .sizeIn(
                                minWidth = spacing.minTouchTarget,
                                minHeight = spacing.minTouchTarget,
                            ),
                ) {
                    if (state.isTestingConnection) {
                        CircularProgressIndicator(modifier = Modifier.sizeIn(maxWidth = spacing.spaceLG, maxHeight = spacing.spaceLG))
                    } else {
                        Text("Test Connection")
                    }
                }

                Button(
                    onClick = onSaveAndSync,
                    enabled = !isBusy,
                    shape = NavifieldTheme.shapes.pill,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colors.accentPrimary,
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
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            color = colors.surfacePrimary,
                            modifier = Modifier.sizeIn(maxWidth = spacing.spaceLG, maxHeight = spacing.spaceLG),
                        )
                    } else {
                        Text("Save & Sync")
                    }
                }
            }
        }
    }
}
