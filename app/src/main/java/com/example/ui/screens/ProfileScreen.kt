package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.MixSlice
import com.example.data.ProfileAnalyticsSnapshot
import com.example.data.TopArtistStat
import com.example.data.TopSongStat
import com.example.data.YtmAccountSession
import com.example.model.ImportedTrack
import com.example.player.PlaybackUiState
import com.example.ui.components.ArtworkReadabilityScrim
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidPillButton
import com.example.ui.components.TopRightMenuButton
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatDuration
import com.example.ui.components.liquidPressScale
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.LocalSonoraReduceMotion
import com.example.ui.theme.OfflineTeal
import com.example.ui.theme.SonoraCoral
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraCyan
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ProfileScreen(
    analytics: ProfileAnalyticsSnapshot,
    userDisplayName: String,
    userPhotoUrl: String?,
    userEmail: String = "",
    ytmSession: YtmAccountSession? = null,
    isSyncingYtmAccount: Boolean = false,
    playbackState: PlaybackUiState,
    likedTrackIds: Set<String>,
    bottomContentPadding: PaddingValues,
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit = { _, _ -> },
    onToggleLike: (ImportedTrack) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenYouTubeMusicSignIn: () -> Unit = {},
    onSwitchYtmProfile: () -> Unit = onOpenYouTubeMusicSignIn,
    onSyncYtmNow: () -> Unit = {},
    onOpenMenu: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val context = LocalContext.current
    val topSongQueue = remember(analytics.topSongs) {
        analytics.topSongs.map { it.sampleTrack }
    }

    val shareProfileCard: () -> Unit = {
        val summary = buildProfileShareText(userDisplayName, analytics)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$userDisplayName's Sonora Listening Card")
            putExtra(Intent.EXTRA_TEXT, summary)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "Export Listening Card"))
        }
    }

    val profileListState = rememberLazyListState()
    val reduceMotion = LocalSonoraReduceMotion.current

    LazyColumn(
        state = profileListState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Editorial Profile Header with Scroll-Linked Avatar/Title Collapse
        item(key = "profile_header", contentType = "profile_header") {
            Column(
                modifier = Modifier.graphicsLayer {
                    val headerCollapse = if (reduceMotion) 0f
                    else if (profileListState.firstVisibleItemIndex > 0) 1f
                    else (profileListState.firstVisibleItemScrollOffset / 180f).coerceIn(0f, 1f)
                    val s = 1f - headerCollapse * 0.08f
                    scaleX = s
                    scaleY = s
                    alpha = 1f - headerCollapse * 0.25f
                },
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        ProfileAvatar(
                            displayName = userDisplayName,
                            photoUrl = userPhotoUrl
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userDisplayName.ifBlank { "Sonora Listener" },
                                fontFamily = SonoraTheme.fonts.display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 36.sp,
                                lineHeight = 40.sp,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${analytics.listenerPersonaTag} • Listening since ${analytics.listeningSinceLabel}",
                                fontFamily = SonoraTheme.fonts.mono,
                                fontSize = 11.sp,
                                letterSpacing = 0.8.sp,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TopRightMenuButton(onClick = onOpenMenu)
                }

                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    tintAlpha = 0.09f,
                    borderHighlight = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val ytmProfile = ytmSession?.activeProfile
                    val isYtmSynced = ytmSession?.isSignedIn == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isYtmSynced) {
                                    "YOUTUBE MUSIC PROFILE SYNCED"
                                } else {
                                    "YOUTUBE MUSIC PROFILE"
                                },
                                fontFamily = SonoraTheme.fonts.mono,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                color = if (isYtmSynced) OfflineTeal else glass.textTertiary
                            )
                            Text(
                                text = when {
                                    isYtmSynced && ytmProfile != null -> {
                                        val handleOrEmail = ytmProfile.handle
                                            .ifBlank { ytmProfile.email }
                                            .ifBlank { userEmail }
                                        if (handleOrEmail.isNotBlank()) {
                                            "${ytmProfile.name} ($handleOrEmail)"
                                        } else {
                                            ytmProfile.name
                                        }
                                    }
                                    isYtmSynced -> "Synced with YouTube Music"
                                    else -> "Not synced — tap Sync to use your YT Music profile"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isYtmSynced) {
                                LiquidPillButton(
                                    text = if (isSyncingYtmAccount) "SYNCING" else "SWITCH",
                                    leadingIcon = Icons.Rounded.Sync,
                                    onClick = onSwitchYtmProfile,
                                    modifier = Modifier.testTag("profile_switch_ytm_button")
                                )
                            } else {
                                LiquidPillButton(
                                    text = if (isSyncingYtmAccount) "SYNCING" else "SYNC",
                                    leadingIcon = Icons.Rounded.Sync,
                                    onClick = onOpenYouTubeMusicSignIn,
                                    modifier = Modifier.testTag("profile_sync_ytm_button")
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PROFILE ANALYTICS",
                        fontFamily = SonoraTheme.fonts.mono,
                        fontSize = 11.sp,
                        letterSpacing = 1.6.sp,
                        color = glass.textTertiary
                    )
                    LiquidPillButton(
                        text = "EXPORT CARD",
                        leadingIcon = Icons.Rounded.Share,
                        onClick = shareProfileCard,
                        modifier = Modifier.testTag("export_profile_card_button")
                    )
                }
            }
        }

        // Empty State or Swipeable 3D Stacked Insight Deck + Hero "Most played" Card
        if (analytics.totalPlays == 0) {
            item {
                ProfileEmptyStateCard(onExploreClick = onOpenDiscover)
            }
        } else {
            item {
                ListeningInsightDeck(
                    analytics = analytics,
                    onPlayTrack = { track ->
                        onPlayTrack(track, topSongQueue.ifEmpty { listOf(track) })
                    }
                )
            }

            val topArtist = analytics.topArtist
            if (topArtist != null) {
                item {
                    MostPlayedHeroCard(
                        topArtist = topArtist,
                        topTrack = analytics.topSongs.firstOrNull()?.sampleTrack,
                        onPlayTop = { track ->
                            onPlayTrack(track, topSongQueue.ifEmpty { listOf(track) })
                        }
                    )
                }
            }

            // "What it adds up to" — 2x2 Stats Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorialProfileSectionTitle(
                        eyebrow = "TOTALS",
                        title = "What it adds up to"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HoursSparklineCard(
                            hoursLabel = analytics.totalHoursFormatted,
                            curve = analytics.cumulativeGrowthCurve,
                            modifier = Modifier.weight(1f)
                        )
                        PlaysHistogramCard(
                            totalPlays = analytics.totalPlays,
                            bars = analytics.last30DaysBars,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SimpleStatGlassCard(
                            label = "ARTISTS",
                            value = analytics.uniqueArtistsCount.toString(),
                            caption = "Distinct voices heard",
                            accentColor = SonoraViolet,
                            modifier = Modifier.weight(1f)
                        )
                        SimpleStatGlassCard(
                            label = "STREAK",
                            value = "${analytics.dayStreak} DAYS",
                            caption = "Consecutive daily rhythm",
                            accentColor = SonoraCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // "How you listen" — 2x2 Circular Gauges
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorialProfileSectionTitle(
                        eyebrow = "HABITS",
                        title = "How you listen"
                    )
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintAlpha = 0.08f,
                        borderHighlight = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                CircularHabitGauge(
                                    label = "ON REPEAT",
                                    percent = analytics.onRepeatPercent,
                                    color = SonoraCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                                CircularHabitGauge(
                                    label = "LOYALTY",
                                    percent = analytics.loyaltyPercent,
                                    color = SonoraViolet,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                CircularHabitGauge(
                                    label = "AFTER DARK",
                                    percent = analytics.afterDarkPercent,
                                    color = SonoraCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                CircularHabitGauge(
                                    label = "DISCOVERY",
                                    percent = analytics.discoveryPercent,
                                    color = SonoraCoral,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // "Your hours" — 24-spoke radial clock + 7-day weekday distribution
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorialProfileSectionTitle(
                        eyebrow = "RHYTHM",
                        title = "Your hours"
                    )
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintAlpha = 0.08f,
                        borderHighlight = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            RadialHoursClockChart(
                                hourly = analytics.hourlyDistribution,
                                peakHourLabel = analytics.peakHourLabel
                            )
                            WeekdayDistributionBars(
                                weekdays = analytics.weekdayDistribution
                            )
                        }
                    }
                }
            }

            // "What you listen to" — Genre breakdown + Song types + 3-col metrics
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorialProfileSectionTitle(
                        eyebrow = "PALETTE",
                        title = "What you listen to"
                    )
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintAlpha = 0.08f,
                        borderHighlight = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            analytics.genreMix.forEachIndexed { index, slice ->
                                val barColor = when (index) {
                                    0 -> SonoraCrimson
                                    1 -> SonoraViolet
                                    2 -> SonoraCyan
                                    else -> SonoraCoral
                                }
                                MixProgressRow(slice = slice, barColor = barColor)
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorialProfileSectionTitle(
                        eyebrow = "VERSIONS",
                        title = "What kind of songs"
                    )
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintAlpha = 0.08f,
                        borderHighlight = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            analytics.songTypeMix.forEachIndexed { index, slice ->
                                val color = when (index) {
                                    0 -> glass.textPrimary
                                    1 -> SonoraCrimson
                                    2 -> SonoraViolet
                                    else -> SonoraCyan
                                }
                                MixProgressRow(slice = slice, barColor = color)
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                BottomMetricPill(
                                    label = "AVERAGE SONG",
                                    value = formatDuration(analytics.averageDurationMs),
                                    modifier = Modifier.weight(1f)
                                )
                                BottomMetricPill(
                                    label = "COLLABS",
                                    value = "${analytics.collaborationPercent}%",
                                    modifier = Modifier.weight(1f)
                                )
                                BottomMetricPill(
                                    label = "EXPLICIT",
                                    value = "${analytics.explicitPercent}%",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // "Played the most" — Top Songs
            if (analytics.topSongs.isNotEmpty()) {
                item {
                    EditorialProfileSectionTitle(
                        eyebrow = "MOST PLAYED",
                        title = "Played the most"
                    )
                }

                itemsIndexed(
                    items = analytics.topSongs,
                    key = { _, stat -> stat.trackId }
                ) { index, stat ->
                    val track = stat.sampleTrack
                    val isCurrent = playbackState.currentTrack?.trackId == track.trackId
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "N° ${index + 1}",
                                fontFamily = SonoraTheme.fonts.mono,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                color = glass.textTertiary
                            )
                            Text(
                                text = "${stat.playCount} ${if (stat.playCount == 1) "PLAY" else "PLAYS"}",
                                fontFamily = SonoraTheme.fonts.mono,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                color = if (index == 0) SonoraCrimson else glass.textTertiary
                            )
                        }
                        TrackRowItem(
                            track = track,
                            isCurrentTrack = isCurrent,
                            isPlaying = isCurrent && playbackState.isPlaying,
                            isLiked = likedTrackIds.contains(track.trackId),
                            onPlayClick = { onPlayTrack(track, topSongQueue) },
                            onLongClick = { onTrackLongPress(track, topSongQueue) },
                            onToggleLike = { onToggleLike(track) },
                            onAddToPlaylistClick = { onAddToPlaylistClick(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileAvatar(
    displayName: String,
    photoUrl: String?
) {
    val glass = SonoraTheme.glassColors
    val initials = remember(displayName) {
        displayName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "S" }
    }
    val showArt = LocalSonoraArtistAlbumArtEnabled.current

    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(SonoraCrimson.copy(alpha = 0.72f), SonoraViolet.copy(alpha = 0.72f))
                )
            )
            .border(1.2.dp, glass.glassBorderBright, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (showArt && !photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = "$displayName avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ProfileEmptyStateCard(
    onExploreClick: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    GlassSurface(
        shape = RoundedCornerShape(26.dp),
        tintAlpha = 0.10f,
        borderHighlight = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = SonoraCrimson,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "LISTENING JOURNAL",
                    fontFamily = SonoraTheme.fonts.mono,
                    fontSize = 11.sp,
                    letterSpacing = 1.6.sp,
                    color = SonoraCrimson
                )
            }
            Text(
                text = "Your sound unfolds on play one",
                fontFamily = SonoraTheme.fonts.display,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                color = glass.textPrimary
            )
            Text(
                text = "Every song you play across Listen, Discover, or On This Phone shapes your hours clock, habit gauges, and most-played artists here on device.",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            LiquidPillButton(
                text = "EXPLORE DISCOVER",
                leadingIcon = Icons.Rounded.Explore,
                onClick = onExploreClick,
                modifier = Modifier.testTag("profile_explore_button")
            )
        }
    }
}

@Composable
private fun MostPlayedHeroCard(
    topArtist: TopArtistStat,
    topTrack: ImportedTrack?,
    onPlayTop: (ImportedTrack) -> Unit
) {
    val glass = SonoraTheme.glassColors
    val showArt = LocalSonoraArtistAlbumArtEnabled.current
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.18f) })
    }
    val totalMinutes = (topArtist.totalDurationMs / 60_000L).coerceAtLeast(1L)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    GlassSurface(
        shape = RoundedCornerShape(28.dp),
        tintAlpha = 0.12f,
        borderHighlight = true,
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .liquidPressScale(pressed)
            .clip(RoundedCornerShape(28.dp))
            .then(
                if (topTrack != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current
                    ) { onPlayTop(topTrack) }
                } else {
                    Modifier
                }
            )
            .testTag("profile_most_played_hero")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (showArt && topArtist.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = topArtist.artworkUrl,
                    contentDescription = topArtist.artist,
                    contentScale = ContentScale.Crop,
                    colorFilter = grayscaleFilter,
                    modifier = Modifier.fillMaxSize()
                )
                ArtworkReadabilityScrim(
                    topAlpha = 0.25f,
                    midAlpha = 0.55f,
                    bottomAlpha = 0.94f
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    SonoraCrimson.copy(alpha = 0.22f),
                                    SonoraViolet.copy(alpha = 0.20f),
                                    Color(0xFF0A0A12)
                                )
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = glass.artworkBadgeBackdrop,
                        border = BorderStroke(1.dp, glass.glassBorderSoft)
                    ) {
                        Text(
                            text = "N° 1 • MOST PLAYED",
                            fontFamily = SonoraTheme.fonts.mono,
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    if (topTrack != null) {
                        Surface(
                            shape = CircleShape,
                            color = SonoraCrimson,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play most played",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = topArtist.artist,
                        fontFamily = SonoraTheme.fonts.display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 40.sp,
                        lineHeight = 42.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${topArtist.playCount} plays • $totalMinutes min",
                        fontFamily = SonoraTheme.fonts.mono,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        text = "On repeat: ${topArtist.favoriteTrackTitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorialProfileSectionTitle(
    eyebrow: String,
    title: String
) {
    val glass = SonoraTheme.glassColors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = eyebrow,
            fontFamily = SonoraTheme.fonts.mono,
            fontSize = 10.sp,
            letterSpacing = 1.8.sp,
            color = glass.textTertiary
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = glass.textPrimary
        )
    }
}

@Composable
private fun HoursSparklineCard(
    hoursLabel: String,
    curve: List<Float>,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    GlassSurface(
        shape = RoundedCornerShape(20.dp),
        tintAlpha = 0.09f,
        borderHighlight = true,
        modifier = modifier.height(142.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "HOURS",
                    fontFamily = SonoraTheme.fonts.mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = glass.textTertiary
                )
                Text(
                    text = hoursLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                val points = if (curve.size >= 2) curve else listOf(0.1f, 0.4f, 1f)
                val stepX = size.width / (points.size - 1).coerceAtLeast(1)
                val strokePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, value ->
                    val x = idx * stepX
                    val y = size.height * (1f - value.coerceIn(0f, 1f) * 0.85f) - 2f
                    if (idx == 0) {
                        strokePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        val prevX = (idx - 1) * stepX
                        val prevY = size.height * (1f - points[idx - 1].coerceIn(0f, 1f) * 0.85f) - 2f
                        val midX = (prevX + x) * 0.5f
                        strokePath.cubicTo(midX, prevY, midX, y, x, y)
                        fillPath.cubicTo(midX, prevY, midX, y, x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(SonoraCrimson.copy(alpha = 0.34f), Color.Transparent)
                    )
                )
                drawPath(
                    path = strokePath,
                    color = SonoraCrimson,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
private fun PlaysHistogramCard(
    totalPlays: Int,
    bars: List<Float>,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    GlassSurface(
        shape = RoundedCornerShape(20.dp),
        tintAlpha = 0.09f,
        borderHighlight = true,
        modifier = modifier.height(142.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "PLAYS",
                    fontFamily = SonoraTheme.fonts.mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = glass.textTertiary
                )
                Text(
                    text = totalPlays.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                val safeBars = if (bars.isNotEmpty()) bars else List(30) { 0f }
                val slotW = size.width / safeBars.size
                val barW = (slotW * 0.58f).coerceAtLeast(1.5.dp.toPx())
                safeBars.forEachIndexed { idx, frac ->
                    val barH = (size.height * frac.coerceIn(0f, 1f)).coerceAtLeast(3.dp.toPx())
                    val x = idx * slotW + (slotW - barW) * 0.5f
                    val y = size.height - barH
                    drawRoundRect(
                        color = if (frac > 0.05f) SonoraViolet else glass.divider,
                        topLeft = Offset(x, y),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun SimpleStatGlassCard(
    label: String,
    value: String,
    caption: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    GlassSurface(
        shape = RoundedCornerShape(20.dp),
        tintAlpha = 0.08f,
        borderHighlight = true,
        modifier = modifier.height(114.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = label,
                    fontFamily = SonoraTheme.fonts.mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = glass.textTertiary
                )
            }
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary
                )
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CircularHabitGauge(
    label: String,
    percent: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    val targetFraction = (percent.coerceIn(0, 100) / 100f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (reduceMotion) tween(0) else tween(750, easing = FastOutSlowInEasing),
        label = "habitGauge_$label"
    )

    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(92.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = glass.divider,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke
                )
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedFraction,
                    useCenter = false,
                    style = stroke
                )
            }
            Text(
                text = "$percent%",
                fontFamily = SonoraTheme.fonts.mono,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = glass.textPrimary
            )
        }
        Text(
            text = label,
            fontFamily = SonoraTheme.fonts.mono,
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            color = glass.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RadialHoursClockChart(
    hourly: List<Int>,
    peakHourLabel: String
) {
    val glass = SonoraTheme.glassColors
    val maxCount = (hourly.maxOrNull() ?: 1).coerceAtLeast(1)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "MIDNIGHT",
            fontFamily = SonoraTheme.fonts.mono,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            color = glass.textTertiary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "6 PM",
                fontFamily = SonoraTheme.fonts.mono,
                fontSize = 10.sp,
                color = glass.textTertiary,
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.End
            )

            Box(
                modifier = Modifier
                    .size(204.dp)
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val innerRadius = size.minDimension * 0.27f
                    val maxRay = size.minDimension * 0.21f

                    drawCircle(
                        color = glass.divider,
                        radius = innerRadius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = glass.divider.copy(alpha = 0.5f),
                        radius = innerRadius + maxRay * 0.55f,
                        center = center,
                        style = Stroke(width = 0.8.dp.toPx())
                    )

                    val safeHourly = if (hourly.size == 24) hourly else List(24) { 0 }
                    safeHourly.forEachIndexed { hour, count ->
                        val angleRad = (-90.0 + hour * 15.0) * PI / 180.0
                        val frac = count.toFloat() / maxCount.toFloat()
                        val rayLength = 6.dp.toPx() + maxRay * frac
                        val start = Offset(
                            x = center.x + (innerRadius * cos(angleRad)).toFloat(),
                            y = center.y + (innerRadius * sin(angleRad)).toFloat()
                        )
                        val end = Offset(
                            x = center.x + ((innerRadius + rayLength) * cos(angleRad)).toFloat(),
                            y = center.y + ((innerRadius + rayLength) * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = if (frac >= 0.7f) SonoraCrimson else if (count > 0) glass.textPrimary else glass.divider,
                            start = start,
                            end = end,
                            strokeWidth = if (frac >= 0.7f) 3.6.dp.toPx() else 2.4.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Most of all",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textTertiary
                    )
                    Text(
                        text = peakHourLabel,
                        fontFamily = SonoraTheme.fonts.mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = glass.textPrimary
                    )
                }
            }

            Text(
                text = "6 AM",
                fontFamily = SonoraTheme.fonts.mono,
                fontSize = 10.sp,
                color = glass.textTertiary,
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.Start
            )
        }

        Text(
            text = "NOON",
            fontFamily = SonoraTheme.fonts.mono,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            color = glass.textTertiary
        )
    }
}

@Composable
private fun WeekdayDistributionBars(
    weekdays: List<Int>
) {
    val glass = SonoraTheme.glassColors
    val labels = listOf("M", "T", "W", "T", "F", "S", "S")
    val safeDays = if (weekdays.size == 7) weekdays else List(7) { 0 }
    val maxDay = (safeDays.maxOrNull() ?: 1).coerceAtLeast(1)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "BY DAY OF WEEK",
            fontFamily = SonoraTheme.fonts.mono,
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            color = glass.textTertiary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            safeDays.forEachIndexed { idx, count ->
                val frac = count.toFloat() / maxDay.toFloat()
                val isPeak = count > 0 && count == safeDays.maxOrNull()
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height((40f * frac).dp.coerceAtLeast(6.dp))
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isPeak) SonoraCrimson else if (count > 0) glass.textSecondary else glass.divider)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = labels[idx],
                        fontFamily = SonoraTheme.fonts.mono,
                        fontSize = 10.sp,
                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                        color = if (isPeak) SonoraCrimson else glass.textTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun MixProgressRow(
    slice: MixSlice,
    barColor: Color
) {
    val glass = SonoraTheme.glassColors
    val pct = (slice.fraction * 100f).toInt().coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = slice.label,
                fontFamily = SonoraTheme.fonts.mono,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp,
                color = glass.textPrimary
            )
            Text(
                text = "$pct%",
                fontFamily = SonoraTheme.fonts.mono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = glass.textSecondary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape)
                .background(glass.divider)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(slice.fraction.coerceIn(0.03f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun BottomMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontFamily = SonoraTheme.fonts.mono,
            fontSize = 9.sp,
            letterSpacing = 1.1.sp,
            color = glass.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = SonoraTheme.fonts.mono,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = glass.textPrimary
        )
    }
}

private fun buildProfileShareText(
    displayName: String,
    analytics: ProfileAnalyticsSnapshot
): String {
    val topArtistLine = analytics.topArtist?.let {
        "Most played artist: ${it.artist} (${it.playCount} plays)\n"
    } ?: ""
    val topSongLine = analytics.topSongs.firstOrNull()?.let {
        "On repeat: ${it.title} — ${it.artist}\n"
    } ?: ""
    return buildString {
        appendLine("Sonora Listening Card — $displayName")
        appendLine("${analytics.listenerPersonaTag} • Since ${analytics.listeningSinceLabel}")
        appendLine()
        appendLine("Hours listened: ${analytics.totalHoursFormatted}")
        appendLine("Total plays: ${analytics.totalPlays}")
        appendLine("Artists heard: ${analytics.uniqueArtistsCount}")
        appendLine("Day streak: ${analytics.dayStreak} days")
        append(topArtistLine)
        append(topSongLine)
        appendLine("Peak hour: ${analytics.peakHourLabel}")
    }.trim()
}

@Immutable
private data class InsightDeckCard(
    val eyebrow: String,
    val headline: String,
    val metric: String,
    val detail: String,
    val accent: Color,
    val artworkUrl: String = "",
    val playableTrack: ImportedTrack? = null
)

@Composable
private fun ListeningInsightDeck(
    analytics: ProfileAnalyticsSnapshot,
    onPlayTrack: (ImportedTrack) -> Unit
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    val showArt = LocalSonoraArtistAlbumArtEnabled.current
    val scope = rememberCoroutineScope()
    val grayscaleContrast = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.12f) })
    }

    val cards = remember(analytics) {
        val topSongs = analytics.topSongs
        val topArtUrl = analytics.topArtist?.artworkUrl ?: topSongs.firstOrNull()?.artworkUrl.orEmpty()
        listOf(
            InsightDeckCard(
                eyebrow = "TIME IN SOUND",
                headline = analytics.totalHoursFormatted,
                metric = "${analytics.totalPlays} TOTAL PLAYS",
                detail = "Spanning ${analytics.uniqueArtistsCount} distinct artists since ${analytics.listeningSinceLabel}.",
                accent = SonoraCrimson,
                artworkUrl = topSongs.getOrNull(0)?.artworkUrl ?: topArtUrl,
                playableTrack = topSongs.getOrNull(0)?.sampleTrack
            ),
            InsightDeckCard(
                eyebrow = "OBSESSION",
                headline = analytics.topArtist?.artist ?: "Discovery Mode",
                metric = "${analytics.topArtist?.playCount ?: analytics.totalPlays} PLAYS",
                detail = analytics.topArtist?.let { "On repeat: ${it.favoriteTrackTitle}" }
                    ?: "Rotating fresh tracks each session.",
                accent = SonoraViolet,
                artworkUrl = topArtUrl,
                playableTrack = topSongs.firstOrNull()?.sampleTrack
            ),
            InsightDeckCard(
                eyebrow = "DAILY CADENCE",
                headline = "${analytics.dayStreak} Days",
                metric = "CURRENT STREAK",
                detail = "Consistent listening across your ${analytics.listenerPersonaTag.lowercase()} sessions.",
                accent = SonoraCyan,
                artworkUrl = topSongs.getOrNull(1)?.artworkUrl ?: topArtUrl,
                playableTrack = topSongs.getOrNull(1)?.sampleTrack
            ),
            InsightDeckCard(
                eyebrow = "PEAK HOUR",
                headline = analytics.peakHourLabel,
                metric = "${analytics.afterDarkPercent}% AFTER DARK",
                detail = "Your listening intensity rises most reliably around ${analytics.peakHourLabel}.",
                accent = SonoraCoral,
                artworkUrl = topSongs.getOrNull(2)?.artworkUrl ?: topArtUrl,
                playableTrack = topSongs.getOrNull(2)?.sampleTrack
            ),
            InsightDeckCard(
                eyebrow = "TASTE PROFILE",
                headline = analytics.listenerPersonaTag,
                metric = "${analytics.loyaltyPercent}% LOYALTY",
                detail = "Balancing ${analytics.onRepeatPercent}% repeat favorites with ${analytics.discoveryPercent}% new voices.",
                accent = SonoraCrimson,
                artworkUrl = topSongs.getOrNull(3)?.artworkUrl ?: topArtUrl,
                playableTrack = topSongs.getOrNull(3)?.sampleTrack
            ),
            InsightDeckCard(
                eyebrow = "SESSION SHAPE",
                headline = formatDuration(analytics.averageDurationMs),
                metric = "AVERAGE TRACK LENGTH",
                detail = "${analytics.collaborationPercent}% collaborations across your active queue history.",
                accent = SonoraViolet,
                artworkUrl = topSongs.getOrNull(4)?.artworkUrl ?: topArtUrl,
                playableTrack = topSongs.getOrNull(4)?.sampleTrack
            )
        )
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    val dragX = remember { Animatable(0f) }

    fun throwCardAside(directionSign: Float = 1f) {
        if (reduceMotion) {
            currentIndex = (currentIndex + 1) % cards.size
            return
        }
        scope.launch {
            dragX.animateTo(
                targetValue = directionSign * 980f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
            currentIndex = (currentIndex + 1) % cards.size
            dragX.snapTo(0f)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "N° ${currentIndex + 1} OF ${cards.size}",
                fontFamily = SonoraTheme.fonts.mono,
                fontSize = 11.sp,
                letterSpacing = 1.6.sp,
                color = glass.textTertiary
            )
            LiquidPillButton(
                text = "THROW ONE ASIDE",
                trailingIcon = Icons.Rounded.SwipeRight,
                onClick = { throwCardAside(1f) }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(228.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            // Render up to 3 stacked Liquid Glass cards matching ThrowAsideDeck depth steps
            for (depth in 2 downTo 0) {
                val card = cards[(currentIndex + depth) % cards.size]
                val isTop = depth == 0
                val dragProgress = if (isTop) (abs(dragX.value) / 480f).coerceIn(0f, 1f) else 0f
                val revealShift = if (!isTop) (abs(dragX.value) / 480f).coerceIn(0f, 1f) else 0f
                val cardScale = when (depth) {
                    0 -> 1f + dragProgress * 0.02f
                    1 -> 0.945f + revealShift * 0.055f
                    else -> 0.89f + revealShift * 0.055f
                }
                val offsetYDp = when (depth) {
                    0 -> 0f
                    1 -> -11f * (1f - revealShift)
                    else -> -22f + revealShift * 11f
                }
                val baseRotDeg = when (depth) {
                    0 -> (dragX.value * 0.042f).coerceIn(-18f, 18f)
                    1 -> -1.5f * (1f - revealShift)
                    else -> 2.0f * (1f - revealShift * 0.5f)
                }
                val cardAlpha = if (isTop) {
                    (1f - dragProgress * 0.35f)
                } else {
                    (1f - depth * 0.28f + revealShift * 0.28f).coerceIn(0.32f, 1f)
                }

                GlassSurface(
                    shape = RoundedCornerShape(26.dp),
                    tintAlpha = if (isTop) 0.16f else 0.10f,
                    borderHighlight = isTop,
                    elevation = if (isTop) 12.dp else 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .graphicsLayer {
                            translationX = if (isTop) dragX.value else 0f
                            translationY = offsetYDp * density
                            rotationZ = baseRotDeg
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = cardAlpha
                        }
                        .then(
                            if (isTop) {
                                Modifier
                                    .clip(RoundedCornerShape(26.dp))
                                    .clickable(enabled = card.playableTrack != null) {
                                        card.playableTrack?.let(onPlayTrack)
                                    }
                                    .pointerInput(currentIndex, reduceMotion) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                if (abs(dragX.value) > 190f) {
                                                    throwCardAside(if (dragX.value >= 0f) 1f else -1f)
                                                } else {
                                                    scope.launch {
                                                        dragX.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.72f,
                                                                stiffness = 340f
                                                            )
                                                        )
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch { dragX.animateTo(0f) }
                                            }
                                        ) { change, dragAmount ->
                                            change.consume()
                                            if (!reduceMotion) {
                                                scope.launch { dragX.snapTo(dragX.value + dragAmount) }
                                            }
                                        }
                                    }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (showArt && card.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = card.artworkUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                colorFilter = grayscaleContrast,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = if (glass.isDark) 0.42f else 0.20f }
                            )
                            ArtworkReadabilityScrim(
                                topAlpha = 0.16f,
                                midAlpha = 0.48f,
                                bottomAlpha = 0.92f
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                card.accent.copy(alpha = if (glass.isDark) 0.24f else 0.14f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = card.eyebrow,
                                    fontFamily = SonoraTheme.fonts.mono,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.6.sp,
                                    color = card.accent
                                )
                                Text(
                                    text = card.metric,
                                    fontFamily = SonoraTheme.fonts.mono,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.2.sp,
                                    color = if (showArt && card.artworkUrl.isNotBlank()) Color.White.copy(alpha = 0.80f) else glass.textTertiary
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = card.headline,
                                    fontFamily = SonoraTheme.fonts.display,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 40.sp,
                                    lineHeight = 42.sp,
                                    color = if (showArt && card.artworkUrl.isNotBlank()) Color.White else glass.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = card.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = FontStyle.Italic,
                                    color = if (showArt && card.artworkUrl.isNotBlank()) Color.White.copy(alpha = 0.78f) else glass.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

