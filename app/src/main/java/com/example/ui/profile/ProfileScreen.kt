package com.example.ui.profile

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.audio.EqualizerManager
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.model.formatDuration
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.FontPreferences
import com.example.data.repository.MediaRepository
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.heading3DEnter
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.ui.theme.switch3DToggle
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    onNavigateToHistory: () -> Unit,
    onOpenPrivateFolder: () -> Unit = {},
    preloadedHistory: List<PlaybackHistoryEntity>? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lazyRepository = remember(context) { lazy(LazyThreadSafetyMode.NONE) { MediaRepository(context) } }
    val history = if (preloadedHistory != null) {
        preloadedHistory
    } else {
        lazyRepository.value.historyFlow.collectAsState(initial = emptyList()).value
    }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showVideoSettingsDialog by remember { mutableStateOf(false) }
    var showAudioSettingsDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val selectedTheme by AppPreferences.theme.collectAsState()
    val selectedLanguage by AppPreferences.language.collectAsState()
    val selectedFontWeight by FontPreferences.fontWeight.collectAsState()
    val selectedFontSize by FontPreferences.fontSize.collectAsState()
    val seekDuration by AppPreferences.seekDuration.collectAsState()
    val backgroundPlayEnabled by AppPreferences.backgroundAudio.collectAsState()
    val equalizerPreset by AppPreferences.equalizerPreset.collectAsState()
    val strings = LocalAppStrings.current
    val theme = LocalThemeColors.current

    GlassBackground(modifier = modifier) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.meAndSettings,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    modifier = Modifier.heading3DEnter(key = "me_header")
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Clean Brand Header preserving Mix Video logo without outer card border
                item(key = "profile_brand_header", contentType = "brand_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(theme.primary)
                                .testTag("profile_logo_icon"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = strings.mixVideoLogo,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column {
                            Text(
                                text = strings.appName,
                                color = theme.textPrimary,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = strings.themeLabel(selectedTheme),
                                color = theme.primary,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Playback Section
                item(key = "header_playback", contentType = "section_header") {
                    SectionHeader(strings.playbackAndMedia)
                }

                item(key = "group_playback", contentType = "settings_group") {
                    GlassSettingsGroup {
                        SettingsItem(
                            icon = Icons.Filled.History,
                            title = strings.playbackHistory,
                            subtitle = "${history.size} ${strings.videosRecorded}",
                            onClick = { showHistoryDialog = true }
                        )
                        SettingsItem(
                            icon = Icons.Filled.VideoSettings,
                            title = strings.videoPlayerSettings,
                            subtitle = "${strings.seekStep}: ${strings.seekOptionLabel(seekDuration)}",
                            onClick = { showVideoSettingsDialog = true }
                        )
                        SettingsItem(
                            icon = Icons.Filled.Audiotrack,
                            title = strings.audioAndEqualizer,
                            subtitle = "${strings.preset}: ${strings.equalizerPresetLabel(equalizerPreset)}",
                            onClick = { showAudioSettingsDialog = true }
                        )
                    }
                }

                // Appearance Section
                item(key = "header_appearance", contentType = "section_header") {
                    SectionHeader(strings.appearanceAndSystem)
                }

                item(key = "group_appearance", contentType = "settings_group") {
                    GlassSettingsGroup {
                        SettingsItem(
                            icon = Icons.Filled.Palette,
                            title = strings.themeSettings,
                            subtitle = strings.themeLabel(selectedTheme),
                            onClick = { showThemeDialog = true }
                        )

                        SettingsItem(
                            icon = Icons.Filled.Language,
                            title = strings.languageSettings,
                            subtitle = selectedLanguage,
                            onClick = { showLanguageDialog = true }
                        )

                        SettingsItem(
                            icon = Icons.Filled.TextFields,
                            title = strings.fontStyleAndWeight,
                            subtitle = "${strings.fontWeightBadge(selectedFontWeight)} • ${strings.fontSizeSummaryLabel(selectedFontSize)}",
                            onClick = { showFontDialog = true }
                        )

                        // Background Audio Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Headphones,
                                    contentDescription = null,
                                    tint = theme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = strings.backgroundAudio,
                                        color = theme.textPrimary,
                                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = strings.continueAudioMinimized,
                                        color = theme.textSecondary,
                                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Switch(
                                checked = backgroundPlayEnabled,
                                onCheckedChange = { AppPreferences.setBackgroundAudio(context, it) },
                                modifier = Modifier
                                    .press3D(style = Press3DStyle.ICON)
                                    .switch3DToggle(checked = backgroundPlayEnabled)
                                    .testTag("background_audio_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = theme.primary,
                                    uncheckedThumbColor = theme.textSecondary,
                                    uncheckedTrackColor = Color.Transparent,
                                    uncheckedBorderColor = theme.border
                                )
                            )
                        }
                    }
                }

                // App Info & Security Section
                item(key = "header_security", contentType = "section_header") {
                    SectionHeader(strings.aboutAndSecurity)
                }

                item(key = "group_security", contentType = "settings_group") {
                    GlassSettingsGroup {
                        SettingsItem(
                            icon = Icons.Filled.Lock,
                            title = strings.privateFolder,
                            subtitle = strings.aesVault,
                            onClick = onOpenPrivateFolder
                        )
                        SettingsItem(
                            icon = Icons.Filled.PrivacyTip,
                            title = strings.privacyPolicy,
                            subtitle = strings.deviceLocalZeroTracking,
                            onClick = { showPrivacyDialog = true }
                        )
                        SettingsItem(
                            icon = Icons.Filled.Info,
                            title = strings.aboutMixVideo,
                            subtitle = strings.versionInfo,
                            onClick = { showAboutDialog = true }
                        )
                    }
                }

                item(key = "profile_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(120.dp))
                }
            }
        }
        }

        // Dialogs
        if (showThemeDialog) {
            ThemeSelectionDialog(
                title = strings.themeSettings,
                options = AppPreferences.THEME_OPTIONS,
                selected = selectedTheme,
                onSelect = {
                    AppPreferences.setTheme(context, it)
                    showThemeDialog = false
                },
                onDismiss = { showThemeDialog = false }
            )
        }

        if (showLanguageDialog) {
            GlassSingleChoiceDialog(
                title = strings.languageSettings,
                options = AppPreferences.LANGUAGE_OPTIONS,
                selected = selectedLanguage,
                onSelect = {
                    AppPreferences.setLanguage(context, it)
                    showLanguageDialog = false
                },
                onDismiss = { showLanguageDialog = false }
            )
        }

        if (showFontDialog) {
            FontStyleWeightDialog(
                initialWeight = selectedFontWeight,
                initialSize = selectedFontSize,
                onApply = { weight, size ->
                    FontPreferences.applyPreferences(context, weight, size)
                    showFontDialog = false
                    Toast.makeText(
                        context,
                        strings.formatFontUpdated(weight, size),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onDismiss = { showFontDialog = false }
            )
        }

        if (showVideoSettingsDialog) {
            GlassSingleChoiceDialog(
                title = strings.doubleTapSeekInterval,
                options = AppPreferences.SEEK_OPTIONS,
                selected = seekDuration,
                labelProvider = { strings.seekOptionLabel(it) },
                onSelect = {
                    AppPreferences.setSeekDuration(context, it)
                    showVideoSettingsDialog = false
                },
                onDismiss = { showVideoSettingsDialog = false }
            )
        }

        if (showAudioSettingsDialog) {
            GlassSingleChoiceDialog(
                title = strings.audioEqualizerPreset,
                options = AppPreferences.EQUALIZER_PRESETS,
                selected = equalizerPreset,
                labelProvider = { strings.equalizerPresetLabel(it) },
                onSelect = {
                    AppPreferences.setEqualizerPreset(context, it)
                    showAudioSettingsDialog = false
                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                        EqualizerManager.applyPreset(it)
                    }
                },
                onDismiss = { showAudioSettingsDialog = false }
            )
        }

        if (showHistoryDialog) {
            GlassHistoryDialog(
                history = history,
                onClearAll = {
                    coroutineScope.launch {
                        lazyRepository.value.clearHistory()
                        showHistoryDialog = false
                        Toast.makeText(context, strings.historyCleared, Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showHistoryDialog = false }
            )
        }

        if (showPrivacyDialog) {
            GlassPrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
        }

        if (showAboutDialog) {
            GlassAboutDialog(onDismiss = { showAboutDialog = false })
        }
    }
}

private fun themeDisplayLabel(themeKey: String): String = when (themeKey) {
    AppPreferences.THEME_SYSTEM_DEFAULT -> "System Default"
    AppPreferences.THEME_MIDNIGHT_NAVY, AppPreferences.THEME_PURE_DARK -> "Dark Mode"
    AppPreferences.THEME_WHITE_BLUE -> "Light Mode"
    else -> themeKey
}

private fun themeSwatchColors(themeKey: String): Pair<Color, Color> = when (themeKey) {
    AppPreferences.THEME_SYSTEM_DEFAULT -> Pair(Color(0xFFFFFFFF), Color(0xFF0F1B2D))
    AppPreferences.THEME_WHITE_BLUE -> Pair(Color(0xFFFFFFFF), Color(0xFF00A2FF))
    AppPreferences.THEME_MIDNIGHT_NAVY -> Pair(Color(0xFF0B1220), Color(0xFF38B6FF))
    AppPreferences.THEME_PURE_DARK -> Pair(Color(0xFF000000), Color(0xFF38B6FF))
    else -> Pair(Color(0xFFFFFFFF), Color(0xFF00A2FF))
}

@Composable
private fun SectionHeader(title: String) {
    val theme = LocalThemeColors.current
    Text(
        text = title.uppercase(),
        color = theme.primary,
        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.7.sp,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun GlassSettingsGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        content()
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val theme = LocalThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .press3D(style = Press3DStyle.CARD)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = theme.textMuted,
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun ThemeSelectionDialog(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .panel3DEnter()
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1800A2FF)
                        )
                    } else Modifier
                )
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(20.dp)
        ) {
            Column {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(14.dp))

                options.forEach { option ->
                    val isChecked = option == selected
                    val (bgSwatch, accentSwatch) = themeSwatchColors(option)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.MENU_ITEM)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(option) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isChecked,
                            onClick = { onSelect(option) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = theme.primary,
                                unselectedColor = theme.textMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        // Minimal dual-tone theme swatch preview
                        Row(
                            modifier = Modifier
                                .size(width = 28.dp, height = 18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .border(1.dp, theme.border, RoundedCornerShape(5.dp))
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxSize().background(bgSwatch))
                            Box(modifier = Modifier.weight(1f).fillMaxSize().background(accentSwatch))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.themeLabel(option),
                            color = if (isChecked) theme.primary else theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(48.dp)
                        .press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.cancel, color = theme.textSecondary, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun GlassSingleChoiceDialog(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    labelProvider: (String) -> String = { it }
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .panel3DEnter()
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1800A2FF)
                        )
                    } else Modifier
                )
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(20.dp)
        ) {
            Column {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(12.dp))

                options.forEach { option ->
                    val isChecked = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.MENU_ITEM)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(option) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isChecked,
                            onClick = { onSelect(option) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = theme.primary,
                                unselectedColor = theme.textMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = labelProvider(option),
                            color = if (isChecked) theme.primary else theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 14.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(48.dp)
                        .press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.cancel, color = theme.textSecondary, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun GlassHistoryDialog(
    history: List<PlaybackHistoryEntity>,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .panel3DEnter()
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1800A2FF)
                        )
                    } else Modifier
                )
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(20.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.playbackHistory,
                        color = theme.textPrimary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (history.isNotEmpty()) {
                        IconButton(
                            onClick = onClearAll,
                            modifier = Modifier.press3D(style = Press3DStyle.ICON)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.clearHistory, tint = StatusDanger, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (history.isEmpty()) {
                    Text(
                        text = strings.noWatchHistoryYet,
                        color = theme.textSecondary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 13.5.sp
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(
                            items = history,
                            key = { it.uri },
                            contentType = { "history_item" }
                        ) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    color = theme.textPrimary,
                                    fontFamily = appFontFamilyFor(item.title),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = strings.formatLastAt(formatDuration(item.lastPositionMs), formatDuration(item.durationMs)),
                                    color = theme.primary,
                                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(48.dp)
                        .press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.close, color = theme.textSecondary, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun GlassPrivacyPolicyDialog(onDismiss: () -> Unit) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .panel3DEnter()
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1800A2FF)
                        )
                    } else Modifier
                )
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(22.dp)
        ) {
            Column {
                Text(
                    text = strings.privacyPolicy,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = strings.privacyPolicyBody,
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.understood, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun GlassAboutDialog(onDismiss: () -> Unit) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .panel3DEnter()
                .then(
                    if (theme.isPremiumLight) {
                        Modifier.shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color(0x140F1B2D),
                            spotColor = Color(0x1800A2FF)
                        )
                    } else Modifier
                )
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = strings.mixVideoLogo, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = strings.appName,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.formatVersionLabel(),
                    color = theme.primary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = strings.aboutMixVideoBody,
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.close, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
