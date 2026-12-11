package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LocalMediaScanner
import com.example.data.YouTubeMusicServerAvailability
import com.example.data.YouTubeMusicServerStatus
import com.example.model.AppFontStyle
import com.example.model.CoverEffectMode
import com.example.model.GlassStyle
import com.example.model.LyricsProvider
import com.example.model.SonoraSettings
import com.example.player.EqualizerUiState
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidPillButton
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.RealGlassBackdropContainer
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet

@OptIn(ExperimentalLayoutApi::class)

@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    settings: SonoraSettings,
    youTubeMusicServerStatus: YouTubeMusicServerStatus = YouTubeMusicServerStatus(),
    equalizerState: EqualizerUiState,
    localTracksCount: Int,
    isSignedIn: Boolean,
    userDisplayName: String,
    userEmail: String = "",
    isAuthInProgress: Boolean = false,
    authErrorMessage: String? = null,
    onBack: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSignInClick: () -> Unit,
    onSwitchAccountClick: () -> Unit = onSignInClick,
    onSignOutClick: () -> Unit,
    onCheckYouTubeMusicServer: () -> Unit = {},
    onAddMusicFolder: (String) -> Unit,
    onRemoveMusicFolder: (String) -> Unit,
    onSetLyricsFolder: (String?) -> Unit,
    onSetDataSaver: (Boolean) -> Unit,
    onSetCrossfadeSeconds: (Int) -> Unit,
    onSetAutomix: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onSetFullScreenMode: (Boolean) -> Unit,
    onSetGlassStyle: (GlassStyle) -> Unit,
    onSetAppFontStyle: (AppFontStyle) -> Unit = {},
    onSetTimedLyricsEnabled: (Boolean) -> Unit,
    onSetAllowPlainLyricsFallback: (Boolean) -> Unit = {},
    onEnableAllLyricsProviders: () -> Unit = {},
    onToggleLyricsProvider: (String, Boolean) -> Unit,
    onSetWordsInLatinLetters: (Boolean) -> Unit,
    onSetSongVideoEnabled: (Boolean) -> Unit,
    onSetCoverEffectMode: (CoverEffectMode) -> Unit,
    onSetArtistAndAlbumArtEnabled: (Boolean) -> Unit,
    onSetWordsOnCoverEnabled: (Boolean) -> Unit = {},
    onSetAmbientLightEnabled: (Boolean) -> Unit = {},
    onExportPlaylistsFile: (Uri) -> Unit = {},
    onClearListeningHistory: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val glass = SonoraTheme.glassColors
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val exportPlaylistsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportPlaylistsFile(uri)
        }
    }

    val musicFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onAddMusicFolder(uri.toString())
        }
    }

    val lyricsFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onSetLyricsFolder(uri.toString())
        }
    }

    RealGlassBackdropContainer(
        primaryColor = SonoraCrimson,
        secondaryColor = SonoraViolet
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter)
                    .testTag("studio_settings_screen"),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 74.dp,
                    bottom = 48.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier.padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Settings",
                            fontFamily = SonoraTheme.fonts.display,
                            fontWeight = FontWeight.Normal,
                            fontSize = 52.sp,
                            lineHeight = 56.sp,
                            color = glass.textPrimary
                        )
                        Text(
                            text = "How Sonora sounds, how it moves, and what it keeps.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = glass.textSecondary
                        )
                    }
                }

                // SECTION I — ACCOUNT
                item {
                    RomanSectionHeader(roman = "I", title = "ACCOUNT")
                }

                item {
                    SettingsSectionCard {
                        SettingInlineRow(
                            title = "SONORA ACCOUNT",
                            subtitle = if (isSignedIn) {
                                val emailNote = if (userEmail.isNotBlank()) " ($userEmail)" else ""
                                "Signed in as $userDisplayName$emailNote."
                            } else {
                                "Sign in with Google to keep your playlists and liked tracks saved to your account."
                            },
                            trailing = {
                                if (isAuthInProgress) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = SonoraCrimson,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    LiquidPillButton(
                                        text = if (isSignedIn) "SIGN OUT" else "SIGN IN",
                                        onClick = { if (isSignedIn) onSignOutClick() else onSignInClick() },
                                        modifier = Modifier.testTag("settings_account_button")
                                    )
                                }
                            }
                        )
                        if (isSignedIn && !isAuthInProgress) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidPillButton(
                                    text = "SWITCH GOOGLE ACCOUNT",
                                    leadingIcon = Icons.Rounded.Refresh,
                                    onClick = onSwitchAccountClick,
                                    modifier = Modifier.testTag("settings_switch_google_account_button")
                                )
                            }
                        }
                        if (!authErrorMessage.isNullOrBlank()) {
                            Text(
                                text = authErrorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = SonoraCrimson
                            )
                        }
                    }
                }

                // SECTION II — SOURCES
                item {
                    RomanSectionHeader(roman = "II", title = "SOURCES")
                }

                item {
                    val statusColor = when (youTubeMusicServerStatus.availability) {
                        YouTubeMusicServerAvailability.AVAILABLE -> Color(0xFF22C55E)
                        YouTubeMusicServerAvailability.LIMITED,
                        YouTubeMusicServerAvailability.CHECKING -> Color(0xFFF59E0B)
                        YouTubeMusicServerAvailability.UNAVAILABLE -> SonoraCrimson
                    }
                    val statusLabel = when (youTubeMusicServerStatus.availability) {
                        YouTubeMusicServerAvailability.AVAILABLE -> "ONLINE"
                        YouTubeMusicServerAvailability.LIMITED ->
                            if (youTubeMusicServerStatus.activeServerName.contains("Bot Check", ignoreCase = true)) {
                                "BOT CHECK"
                            } else {
                                "LIMITED"
                            }
                        YouTubeMusicServerAvailability.CHECKING -> "CHECKING"
                        YouTubeMusicServerAvailability.UNAVAILABLE -> "OFFLINE"
                    }
                    SettingsSectionCard {
                        SettingInlineRow(
                            title = "YOUTUBE MUSIC SERVER",
                            subtitle = buildString {
                                append(youTubeMusicServerStatus.detail)
                                youTubeMusicServerStatus.lastLatencyMs?.let { append(" • ${it}ms") }
                            },
                            trailing = {
                                LiquidPillButton(
                                    text = if (youTubeMusicServerStatus.availability == YouTubeMusicServerAvailability.CHECKING) {
                                        "CHECKING"
                                    } else {
                                        "CHECK"
                                    },
                                    onClick = onCheckYouTubeMusicServer,
                                    modifier = Modifier.testTag("check_youtube_music_server_button")
                                )
                            }
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = "$statusLabel • ${youTubeMusicServerStatus.activeServerName.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                        }
                    }
                }

                // SECTION III — MUSIC ON THIS PHONE
                item {
                    RomanSectionHeader(roman = "III", title = "MUSIC ON THIS PHONE")
                }

                item {
                    SettingsSectionCard {
                        SettingInlineRow(
                            title = "MUSIC FOLDERS",
                            subtitle = if (settings.musicFolderUris.isEmpty()) {
                                "Choose which of the phone's folders Sonora reads. They appear in Library under On This Phone."
                            } else {
                                "${settings.musicFolderUris.size} folder(s) linked • $localTracksCount audio tracks scanned."
                            },
                            trailing = {
                                LiquidPillButton(
                                    text = "CHOOSE",
                                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    onClick = { musicFolderLauncher.launch(null) },
                                    modifier = Modifier.testTag("choose_music_folder_button")
                                )
                            }
                        )

                        if (settings.musicFolderUris.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                settings.musicFolderUris.forEach { rawUri ->
                                    Surface(
                                        shape = CircleShape,
                                        color = glass.chipFill,
                                        border = BorderStroke(1.dp, glass.glassBorderSoft)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FolderOpen,
                                                contentDescription = null,
                                                tint = SonoraCrimson,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = LocalMediaScanner.readableFolderLabel(rawUri),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = glass.textPrimary
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove folder",
                                                tint = glass.textSecondary,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onRemoveMusicFolder(rawUri) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "LYRICS FILES",
                            subtitle = if (settings.lyricsFolderUri.isNullOrBlank()) {
                                "To read .lrc files beside your songs (Song.lrc for Song.flac), let Sonora read the folder they're in."
                            } else {
                                "Reading .lrc files from: ${LocalMediaScanner.readableFolderLabel(settings.lyricsFolderUri)}"
                            },
                            trailing = {
                                LiquidPillButton(
                                    text = "CHOOSE",
                                    onClick = { lyricsFolderLauncher.launch(null) },
                                    modifier = Modifier.testTag("choose_lyrics_folder_button")
                                )
                            }
                        )
                        if (!settings.lyricsFolderUri.isNullOrBlank()) {
                            TextButton(onClick = { onSetLyricsFolder(null) }) {
                                Text("Clear Lyrics Folder", color = glass.textSecondary)
                            }
                        }
                    }
                }

                // SECTION IV — SOUND
                item {
                    RomanSectionHeader(roman = "IV", title = "SOUND")
                }

                item {
                    SettingsSectionCard {
                        SettingInlineRow(
                            title = "DATA SAVER",
                            subtitle = "Lower-bitrate streams for metered networks. Off plays the best quality available.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.dataSaverEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetDataSaver,
                                    itemTestTagPrefix = "data_saver",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "CROSSFADE",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                            Text(
                                text = "The end of one song and the start of the next blend together for this many seconds, one fading out as the next rises.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                            LiquidSegmentedControl(
                                options = SonoraSettings.CROSSFADE_OPTIONS,
                                selected = settings.crossfadeSeconds,
                                labelOf = { if (it == 0) "OFF" else "$it" },
                                onSelect = onSetCrossfadeSeconds,
                                itemTestTagPrefix = "crossfade",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "AUTOMIX",
                            subtitle = "Smooth beat-and-gain handoff between queued tracks. When Crossfade is off, Automix gently blends across six seconds.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.automixEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetAutomix,
                                    itemTestTagPrefix = "automix",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "EQUALISER",
                            subtitle = if (equalizerState.enabled) {
                                "${equalizerState.selectedPreset} active • ${equalizerState.selectedDescription}."
                            } else {
                                "Off. Tunings for different sound, or shape the bands yourself."
                            },
                            trailing = {
                                LiquidPillButton(
                                    text = "OPEN",
                                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    onClick = onOpenEqualizer,
                                    modifier = Modifier.testTag("settings_open_equalizer")
                                )
                            }
                        )
                    }
                }

                // SECTION V — VISUAL
                item {
                    RomanSectionHeader(roman = "V", title = "VISUAL")
                }

                item {
                    SettingsSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "APPEARANCE THEME",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                            Text(
                                text = "Switch between Dark, Light, or follow your phone's System appearance.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                            LiquidSegmentedControl(
                                options = AppThemeMode.entries,
                                selected = themeMode,
                                labelOf = { it.label.uppercase() },
                                onSelect = onSelectThemeMode,
                                itemTestTagPrefix = "theme_mode",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(color = glass.divider)

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "GLASS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                            Text(
                                text = "Simple is Sonora's frosted glass, lit subtly at the rim. Liquid bends light with specular rims and frosts the screen's edges live.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                            LiquidSegmentedControl(
                                options = GlassStyle.entries,
                                selected = settings.glassStyle,
                                labelOf = { it.label },
                                onSelect = onSetGlassStyle,
                                itemTestTagPrefix = "glass_style",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(color = glass.divider)

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "APP FONT",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                            Text(
                                text = "${settings.appFontStyle.subtitle} Keep Sonora's default editorial font or switch to Normal, Robotics, or Modern.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                            LiquidSegmentedControl(
                                options = AppFontStyle.entries,
                                selected = settings.appFontStyle,
                                labelOf = { it.label },
                                onSelect = onSetAppFontStyle,
                                itemTestTagPrefix = "app_font",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "HAPTICS",
                            subtitle = "A light touch you can feel on the controls and toggles that matter.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.hapticsEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetHaptics,
                                    itemTestTagPrefix = "haptics",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "REDUCE MOTION",
                            subtitle = "No stretch, spring bounce or ambient orb drifting. Also follows your phone's animator setting.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.reduceMotion,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetReduceMotion,
                                    itemTestTagPrefix = "reduce_motion",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "FULL SCREEN",
                            subtitle = "Android's bars hidden — status clock above and navigation keys below — so the page has the whole screen. Swipe from the edge to reveal.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.fullScreenMode,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetFullScreenMode,
                                    itemTestTagPrefix = "full_screen",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )
                    }
                }

                // SECTION VI — NOW PLAYING
                item {
                    RomanSectionHeader(roman = "VI", title = "NOW PLAYING")
                }

                item {
                    SettingsSectionCard {
                        SettingInlineRow(
                            title = "TIMED LYRICS",
                            subtitle = "Words in time with the song from local .lrc files and active lyrics libraries below.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.timedLyricsEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetTimedLyricsEnabled,
                                    itemTestTagPrefix = "timed_lyrics",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "PLAIN LYRICS FALLBACK",
                            subtitle = "Show full unsynced lyrics whenever timed verses aren't available for a song.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.allowPlainLyricsFallback,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetAllowPlainLyricsFallback,
                                    itemTestTagPrefix = "plain_lyrics_fallback",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LIBRARIES",
                                    style = MaterialTheme.typography.labelMedium,
                                    letterSpacing = 1.6.sp,
                                    color = glass.textTertiary
                                )
                                if (settings.enabledLyricsProviderIds.size < LyricsProvider.entries.size) {
                                    LiquidPillButton(
                                        text = "ENABLE ALL",
                                        onClick = onEnableAllLyricsProviders,
                                        modifier = Modifier.testTag("enable_all_lyrics_libraries_button")
                                    )
                                }
                            }
                            LyricsProvider.entries.forEachIndexed { pIdx, provider ->
                                if (pIdx > 0) {
                                    HorizontalDivider(color = glass.divider.copy(alpha = 0.45f))
                                }
                                SettingInlineRow(
                                    title = provider.displayName,
                                    subtitle = provider.description,
                                    trailing = {
                                        LiquidSegmentedControl(
                                            options = listOf(false, true),
                                            selected = settings.isProviderEnabled(provider),
                                            labelOf = { if (it) "ON" else "OFF" },
                                            onSelect = { enabled -> onToggleLyricsProvider(provider.id, enabled) },
                                            itemTestTagPrefix = "lib_${provider.id}",
                                            modifier = Modifier.width(128.dp)
                                        )
                                    }
                                )
                            }
                        }

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "WORDS IN LATIN LETTERS",
                            subtitle = "Lyrics in another script are given in Latin letters too: Korean as it's said, Chinese in pinyin, Japanese where it's in kana, and the rest. Worked out on the phone; nothing is sent. The Latin key on the lyrics turns it off and on.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.wordsInLatinLetters,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetWordsInLatinLetters,
                                    itemTestTagPrefix = "words_in_latin",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "SONG VIDEO",
                            subtitle = "When a song has an official music video on YouTube Music, it plays in the cover frame once loaded. The video key on Now Playing switches it too. Disabled on Data Saver.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.songVideoEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetSongVideoEnabled,
                                    itemTestTagPrefix = "song_video",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "THE COVER",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                            Text(
                                text = "How the print is shown on Now Playing. A song that has a music video plays it in the cover's place when you press the video key there.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                            LiquidSegmentedControl(
                                options = CoverEffectMode.entries,
                                selected = settings.coverEffectMode,
                                labelOf = { it.label },
                                onSelect = onSetCoverEffectMode,
                                itemTestTagPrefix = "cover_effect",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "WORDS ON THE COVER",
                            subtitle = "Show live editorial track markings and streaming quality stamp over the cover frame on Now Playing.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.wordsOnCoverEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetWordsOnCoverEnabled,
                                    itemTestTagPrefix = "words_on_cover",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "LIGHT FROM THE COVER",
                            subtitle = "Cast a soft ambient mesh glow behind Now Playing blended from the active song's palette.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.ambientLightEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetAmbientLightEnabled,
                                    itemTestTagPrefix = "ambient_light",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )
                    }
                }

                // SECTION VII — ARTISTS AND ALBUMS
                item {
                    RomanSectionHeader(roman = "VII", title = "ARTISTS AND ALBUMS")
                }

                item {
                    SettingsSectionCard {
                        SettingInlineRow(
                            title = "ARTIST AND ALBUM ART",
                            subtitle = "Portraits, artist banners, and album moving covers across your library and discovery shelves. Off gives clean typographic cards.",
                            trailing = {
                                LiquidSegmentedControl(
                                    options = listOf(false, true),
                                    selected = settings.artistAndAlbumArtEnabled,
                                    labelOf = { if (it) "ON" else "OFF" },
                                    onSelect = onSetArtistAndAlbumArtEnabled,
                                    itemTestTagPrefix = "artist_album_art",
                                    modifier = Modifier.width(128.dp)
                                )
                            }
                        )
                    }
                }

                // SECTION VIII — YOUR DATA
                item {
                    RomanSectionHeader(roman = "VIII", title = "YOUR DATA")
                }

                item {
                    SettingsSectionCard {
                        SettingInlineRow(
                            title = "YOUR PLAYLISTS",
                            subtitle = "Take your library anywhere as a portable JSON file.",
                            trailing = {
                                LiquidPillButton(
                                    text = "EXPORT",
                                    leadingIcon = Icons.Rounded.Upload,
                                    onClick = {
                                        exportPlaylistsLauncher.launch("sonora-playlists-backup.json")
                                    },
                                    modifier = Modifier.testTag("settings_export_playlists_button")
                                )
                            }
                        )

                        HorizontalDivider(color = glass.divider)

                        SettingInlineRow(
                            title = "LISTENING HISTORY",
                            subtitle = "Everything you've played, gone from this phone.",
                            trailing = {
                                LiquidPillButton(
                                    text = "CLEAR",
                                    leadingIcon = Icons.Rounded.DeleteOutline,
                                    onClick = { showClearHistoryDialog = true },
                                    modifier = Modifier.testTag("settings_clear_history_button")
                                )
                            }
                        )
                    }
                }

                // SECTION IX — ABOUT
                item {
                    RomanSectionHeader(
                        roman = "IX",
                        title = stringResource(R.string.settings_section_about)
                    )
                }

                item {
                    val instagramUrl = stringResource(R.string.about_instagram_url)
                    val instagramDescription = stringResource(R.string.about_instagram_content_description)
                    val openInstagramProfile = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(instagramUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                        Unit
                    }

                    SettingsSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.about_app_version_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.about_credits_description),
                                fontFamily = SonoraTheme.fonts.headline,
                                fontWeight = FontWeight.Normal,
                                fontSize = 15.5.sp,
                                lineHeight = 22.sp,
                                color = glass.textSecondary
                            )
                        }

                        HorizontalDivider(color = glass.divider)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = openInstagramProfile)
                                .padding(vertical = 4.dp)
                                .testTag("about_instagram_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color(0xFFF58529),
                                                Color(0xFFDD2A7B),
                                                Color(0xFF8134AF),
                                                Color(0xFF515BD4)
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_instagram),
                                    contentDescription = instagramDescription,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.about_instagram_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    color = glass.textPrimary
                                )
                                Text(
                                    text = stringResource(R.string.about_instagram_handle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = glass.textTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontFamily = SonoraTheme.fonts.display,
                            fontWeight = FontWeight.Normal,
                            fontSize = 36.sp,
                            color = glass.textSecondary.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Sleek Scrimmed Top Header with Liquid Glass '<' Back Button aligned cleanly with content column
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to glass.canvas.copy(alpha = 0.88f),
                            0.72f to glass.canvas.copy(alpha = 0.45f),
                            1.0f to Color.Transparent
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    GlassSurface(
                        shape = CircleShape,
                        tintAlpha = 0.22f,
                        borderHighlight = true,
                        elevation = 8.dp,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onBack)
                            .testTag("settings_back_button")
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = glass.textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = glass.elevated,
            titleContentColor = glass.textPrimary,
            textContentColor = glass.textSecondary,
            title = { Text("Clear Listening History?") },
            text = {
                Text("This permanently erases your on-device plays, hours clock, streaks, and recent searches from this phone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearListeningHistory()
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraCrimson, contentColor = Color.White),
                    shape = CircleShape,
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel", color = glass.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    content: @Composable () -> Unit
) {
    GlassSurface(
        shape = RoundedCornerShape(22.dp),
        tintAlpha = 0.08f,
        borderHighlight = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun RomanSectionHeader(
    roman: String,
    title: String
) {
    val glass = SonoraTheme.glassColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = roman,
            style = MaterialTheme.typography.labelLarge,
            fontStyle = FontStyle.Italic,
            color = glass.textTertiary
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.8.sp,
            color = glass.textSecondary
        )
    }
}

@Composable
private fun SettingInlineRow(
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit
) {
    val glass = SonoraTheme.glassColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = glass.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )
        }
        Box(modifier = Modifier.padding(top = 2.dp)) {
            trailing()
        }
    }
}
