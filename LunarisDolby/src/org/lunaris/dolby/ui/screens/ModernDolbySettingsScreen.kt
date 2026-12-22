/*
 * Copyright (C) 2024-2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package org.lunaris.dolby.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import org.lunaris.dolby.R
import org.lunaris.dolby.domain.models.DolbyUiState
import org.lunaris.dolby.domain.models.AudioMode
import org.lunaris.dolby.domain.models.MiSoundScenario
import org.lunaris.dolby.ui.components.AudioModeSelector
import org.lunaris.dolby.ui.components.AppProfileSettingsCard
import org.lunaris.dolby.ui.components.CreditsDialog
import org.lunaris.dolby.ui.components.DolbyMainCard
import org.lunaris.dolby.ui.components.DolbyPageHeading
import org.lunaris.dolby.ui.components.DolbyTopAppBar
import org.lunaris.dolby.ui.components.ExpressiveErrorState
import org.lunaris.dolby.ui.components.ExpressiveLoadingState
import org.lunaris.dolby.ui.components.ModernConfirmDialog
import org.lunaris.dolby.ui.components.ModernIeqSelector
import org.lunaris.dolby.ui.components.ModernProfileSelector
import org.lunaris.dolby.ui.components.MiSoundAdvancedCard
import org.lunaris.dolby.ui.components.MiSoundEqCard
import org.lunaris.dolby.ui.components.MiSoundOptionsCard
import org.lunaris.dolby.ui.components.MiSoundScenarioSelector
import org.lunaris.dolby.ui.components.NotificationListenerPermissionCard
import org.lunaris.dolby.ui.viewmodel.DolbyViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ModernDolbySettingsScreen(
    viewModel: DolbyViewModel,
    navController: NavController,
    bottomPadding: Dp = 0.dp,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val showTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    var showResetDialog by remember { mutableStateOf(false) }
    var showCreditsDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            DolbyTopAppBar(
                title = stringResource(R.string.dolby_title),
                showTitle = showTitle || uiState !is DolbyUiState.Success,
                scrolled = isScrolled,
                actions = {
                    FilledTonalIconButton(
                        onClick = { showCreditsDialog = true },
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.dolby_credits)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { showResetDialog = true },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.padding(end = 8.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = stringResource(R.string.dolby_reset_all)
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (val state = uiState) {
                is DolbyUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                        contentAlignment = Alignment.Center
                    ) {
                        ExpressiveLoadingState(message = stringResource(R.string.loading))
                    }
                }
                is DolbyUiState.Success -> {
                    ModernDolbySettingsContent(
                        state = state,
                        listState = listState,
                        viewModel = viewModel,
                        navController = navController,
                        bottomPadding = bottomPadding,
                        modifier = Modifier.padding(paddingValues)
                    )
                }
                is DolbyUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                        contentAlignment = Alignment.Center
                    ) {
                        ExpressiveErrorState(
                            message = state.message,
                            onRetry = { viewModel.loadSettings() }
                        )
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        ModernConfirmDialog(
            title = stringResource(R.string.dolby_reset_all),
            message = stringResource(R.string.dolby_reset_all_message),
            icon = Icons.Rounded.RestartAlt,
            isDestructive = true,
            onConfirm = {
                viewModel.resetAllProfiles()
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false }
        )
    }

    if (showCreditsDialog) {
        CreditsDialog(
            onDismiss = { showCreditsDialog = false }
        )
    }
}

@Composable
private fun ModernDolbySettingsContent(
    state: DolbyUiState.Success,
    listState: LazyListState,
    viewModel: DolbyViewModel,
    navController: NavController,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val profileEntries = stringArrayResource(R.array.dolby_profile_entries)
    val profileValues = stringArrayResource(R.array.dolby_profile_values)
    val activeProfileIndex = profileValues.indexOfFirst { it.toIntOrNull() == state.settings.currentProfile }
    val activeProfileName = profileEntries.getOrElse(activeProfileIndex.coerceAtLeast(0)) { "" }

    val outputDeviceText = stringResource(
        if (state.isOnSpeaker) R.string.dolby_output_speaker else R.string.dolby_output_headphones
    )
    val outputDeviceIcon = if (state.isOnSpeaker) Icons.Rounded.Speaker else Icons.Rounded.Headphones
    val isDolbyMode = state.settings.audioMode == AudioMode.DOLBY
    val activeEffect = if (isDolbyMode) {
        stringResource(R.string.dolby_audio_mode_dolby)
    } else {
        stringResource(R.string.dolby_audio_mode_misound)
    }
    val activeEnabled = if (isDolbyMode) {
        state.settings.enabled
    } else {
        state.settings.masterEnabled
    }
    val statusText = if (isDolbyMode) {
        if (state.settings.enabled && activeProfileName.isNotEmpty()) {
            stringResource(R.string.dolby_on_with_profile, activeProfileName)
        } else {
            stringResource(if (state.settings.enabled) R.string.dolby_on else R.string.dolby_off)
        }
    } else if (state.settings.masterEnabled) {
        stringResource(R.string.dolby_audio_mode_on, activeEffect)
    } else {
        stringResource(R.string.dolby_audio_mode_off, activeEffect)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = 20.dp,
            top = 8.dp,
            end = 20.dp,
            bottom = 16.dp + bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "heading") {
            DolbyPageHeading(
                title = stringResource(R.string.dolby_title),
                subtitle = stringResource(R.string.dolby_summary),
            )
        }

        item(key = "hero") {
            DolbyMainCard(
                enabled = activeEnabled,
                title = activeEffect,
                onEnabledChange = { viewModel.setMasterEnabled(it) },
                statusText = statusText,
                outputDeviceText = outputDeviceText,
                outputDeviceIcon = outputDeviceIcon,
            )
        }

        item(key = "audio_mode") {
            AudioModeSelector(
                mode = state.settings.audioMode,
                onModeChange = { viewModel.setAudioMode(it) }
            )
        }

        item(key = "misound_scenario") {
            AnimatedVisibility(
                visible = !isDolbyMode,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
            ) {
                MiSoundScenarioSelector(
                    scenario = state.settings.miSoundScenario,
                    onScenarioChange = { viewModel.setMiSoundScenario(it) }
                )
            }
        }

        item(key = "misound_options") {
            AnimatedVisibility(
                visible = !isDolbyMode,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
            ) {
                MiSoundOptionsCard(
                    surround3dEnabled = state.settings.miSound3dSurround,
                    surroundLevel = state.settings.miSoundSurroundLevel,
                    vocalLevel = state.settings.miSoundVocalLevel,
                    onSurround3dChange = { viewModel.setMiSound3dSurround(it) },
                    onSurroundLevelChange = { viewModel.setMiSoundSurroundLevel(it) },
                    onVocalLevelChange = { viewModel.setMiSoundVocalLevel(it) }
                )
            }
        }

        item(key = "misound_eq") {
            AnimatedVisibility(
                visible = !isDolbyMode,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
            ) {
                MiSoundEqCard(
                    gainsTenths = state.settings.miSoundEqGains,
                    onBandGainChange = { index, gain ->
                        viewModel.setMiSoundEqBand(index, gain)
                    }
                )
            }
        }

        item(key = "misound_advanced") {
            AnimatedVisibility(
                visible = !isDolbyMode,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
            ) {
                MiSoundAdvancedCard(
                    hifiEnabled = state.settings.miSoundHifi,
                    headsetType = state.settings.miSoundHeadsetType,
                    earsEnabled = state.settings.miSoundEarsEnabled,
                    earsExample = state.settings.miSoundEarsExample,
                    onHifiChange = { viewModel.setMiSoundHifi(it) },
                    onHeadsetTypeChange = { viewModel.setMiSoundHeadsetType(it) },
                    onEarsEnabledChange = { viewModel.setMiSoundEarsEnabled(it) },
                    onEarsExampleChange = { viewModel.setMiSoundEarsExample(it) }
                )
            }
        }

        item(key = "notification_permission") {
            NotificationListenerPermissionCard()
        }

        item(key = "profile_selector") {
            AnimatedVisibility(
                visible = isDolbyMode && state.settings.enabled,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
            ) {
                ModernProfileSelector(
                    currentProfile = state.settings.currentProfile,
                    onProfileChange = { viewModel.setProfile(it) }
                )
            }
        }

        item(key = "ieq_selector") {
            AnimatedVisibility(
                visible = isDolbyMode && state.settings.enabled && state.settings.currentProfile != 0,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
            ) {
                ModernIeqSelector(
                    currentPreset = state.profileSettings.ieqPreset,
                    onPresetChange = { viewModel.setIeqPreset(it) }
                )
            }
        }

        item(key = "app_profiles") {
            AnimatedVisibility(
                visible = isDolbyMode && state.settings.enabled,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
            ) {
                AppProfileSettingsCard(
                    onManageClick = { navController.navigate(Screen.AppProfiles.route) }
                )
            }
        }
    }
}
