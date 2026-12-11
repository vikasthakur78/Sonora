package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.auth.authStateFlow
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.auth.switchGoogleAccount
import com.example.data.AppPreferencesRepository
import com.example.data.ExternalPlaylistImporter
import com.example.data.PlaylistSyncRepository
import com.example.data.YouTubeApiService
import com.example.data.YouTubeMusicAccountStore
import com.example.model.ImportedTrack
import com.example.model.UiState
import com.example.player.SonoraPlayerManager
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.AmbientGlassBackdrop
import com.example.ui.components.CreateOrEditPlaylistDialog
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidEdgeFrostOverlay
import com.example.ui.components.LiquidGlassBottomBar
import com.example.ui.components.LiquidGlassCollapsedNavOrb
import com.example.ui.components.LiquidNavItem
import com.example.ui.components.LocalSonoraBackdropState
import com.example.ui.components.LocalSonoraForegroundScrollBackdrop
import com.example.ui.components.TrackOptionsBottomSheet
import com.example.ui.components.recordRealGlassBackdrop
import com.example.ui.components.rememberLiquidScrollCollapseConnection
import com.example.ui.components.rememberRealGlassBackdropState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BrowseOverlayHost
import com.example.ui.screens.EqualiserScreen
import com.example.ui.screens.GlassMiniPlayer
import com.example.ui.screens.LibraryFolderDetailScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ListenNowScreen
import com.example.ui.screens.NowPlayingFullScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.YouTubeMusicSignInDialog
import com.example.ui.screens.YtmProfilePickerDialog
import com.example.ui.theme.LocalSonoraReduceMotion
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet
import com.example.viewmodel.LibraryFolderTarget
import com.example.viewmodel.SonoraViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable
data object MainTabsRoute

@Serializable
data class PlaylistDetailRoute(val playlistId: String)

@Serializable
data object LibraryFolderRoute

private data class TopDestination(
    val tabIndex: Int,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AppNavigation(
    preferencesRepository: AppPreferencesRepository,
    auth: FirebaseAuth = Firebase.auth,
    incomingAudioUri: Uri? = null,
    onConsumeIncomingAudioUri: () -> Unit = {}
) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val autoSignInSuppressed by preferencesRepository.autoSignInSuppressed
        .collectAsStateWithLifecycle(initialValue = false)
    val context = LocalContext.current
    val navScope = rememberCoroutineScope()
    var browseLocalMode by remember { mutableStateOf(false) }

    val user = currentUser
    if (user == null && !browseLocalMode) {
        AuthScreen(
            suppressAutoSignIn = autoSignInSuppressed,
            onAuthSuccess = {
                browseLocalMode = false
                navScope.launch { preferencesRepository.setAutoSignInSuppressed(false) }
            },
            onContinueLocal = { browseLocalMode = true }
        )
    } else {
        val vmKey = user?.uid ?: "local_guest"
        key(vmKey) {
            val viewModel: SonoraViewModel = viewModel(
                key = vmKey,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val syncRepo = PlaylistSyncRepository(db, auth)
                        val ytApi = YouTubeApiService()
                        val playerManager = SonoraPlayerManager(context = app)
                        SonoraViewModel(
                            application = app,
                            syncRepository = syncRepo,
                            playerManager = playerManager,
                            preferencesRepository = preferencesRepository,
                            youTubeApiService = ytApi,
                            externalImporter = ExternalPlaylistImporter(youTubeApiService = ytApi),
                            youTubeMusicAccountStore = YouTubeMusicAccountStore(app),
                            currentUserId = user?.uid ?: "",
                            userDisplayName = user?.displayName ?: "Sonora Listener",
                            userPhotoUrl = user?.photoUrl?.toString(),
                            userEmail = user?.email ?: ""
                        )
                    }
                }
            )
            SonoraMainShell(
                viewModel = viewModel,
                preferencesRepository = preferencesRepository,
                userEmail = user?.email ?: "",
                incomingAudioUri = incomingAudioUri,
                onConsumeIncomingAudioUri = onConsumeIncomingAudioUri,
                onSignedOut = { browseLocalMode = false }
            )
        }
    }
}

@Composable
private fun SonoraMainShell(
    viewModel: SonoraViewModel,
    preferencesRepository: AppPreferencesRepository,
    userEmail: String,
    incomingAudioUri: Uri?,
    onConsumeIncomingAudioUri: () -> Unit,
    onSignedOut: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val playlistsState by viewModel.playlistsState.collectAsStateWithLifecycle()
    val importedTracksMap by viewModel.importedTracksState.collectAsStateWithLifecycle()
    val discoverFeedState by viewModel.discoverFeedState.collectAsStateWithLifecycle()
    val youtubeSearchState by viewModel.youtubeSearchState.collectAsStateWithLifecycle()
    val likedTracksState by viewModel.likedTracksState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val vmSnackbar by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val youTubeMusicServerStatus by viewModel.youTubeMusicServerStatus.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val profileAnalytics by viewModel.profileAnalytics.collectAsStateWithLifecycle()
    val recentlyPlayedTracks by viewModel.recentlyPlayedTracks.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val homeResponse by viewModel.homeResponse.collectAsStateWithLifecycle()
    val isLoadingHome by viewModel.isLoadingHome.collectAsStateWithLifecycle()
    val selectedHomeChipParams by viewModel.selectedHomeChipParams.collectAsStateWithLifecycle()
    val explorePageStack by viewModel.explorePageStack.collectAsStateWithLifecycle()
    val detailPageStack by viewModel.detailPageStack.collectAsStateWithLifecycle()
    val isLoadingBrowseOverlay by viewModel.isLoadingBrowseOverlay.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val showSuggestions by viewModel.showSuggestions.collectAsStateWithLifecycle()
    val effectiveDisplayName by viewModel.effectiveUserDisplayName.collectAsStateWithLifecycle()
    val effectivePhotoUrl by viewModel.effectiveUserPhotoUrl.collectAsStateWithLifecycle()
    val ytmAccountSession by viewModel.ytmAccountSession.collectAsStateWithLifecycle()
    val isSyncingYtmAccount by viewModel.isSyncingYtmAccount.collectAsStateWithLifecycle()
    val ytmSyncedPlaylists by viewModel.ytmSyncedPlaylists.collectAsStateWithLifecycle()
    val ytmSyncedLikedTracks by viewModel.ytmSyncedLikedTracks.collectAsStateWithLifecycle()
    val activeLibraryFolder by viewModel.activeLibraryFolder.collectAsStateWithLifecycle()
    val ytmPlaylistFolderState by viewModel.ytmPlaylistFolderState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showFullPlayer by remember { mutableStateOf(false) }
    var showUnifiedSettings by remember { mutableStateOf(false) }
    var showEqualiserScreen by remember { mutableStateOf(false) }
    var isSettingsAuthInProgress by remember { mutableStateOf(false) }
    var settingsAuthError by remember { mutableStateOf<String?>(null) }
    var showYtmWebSignInDialog by remember { mutableStateOf(false) }
    var ytmWebResetCookies by remember { mutableStateOf(false) }
    var showYtmProfilePickerDialog by remember { mutableStateOf(false) }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var pendingTrackForNewPlaylist by remember { mutableStateOf<ImportedTrack?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<ImportedTrack?>(null) }
    var trackOptionsContext by remember { mutableStateOf<Pair<ImportedTrack, List<ImportedTrack>>?>(null) }

    val activeTrack = playbackState.currentTrack
    val hasActiveTrack = playbackState.hasActiveTrack
    val ambientPrimary = if (activeTrack?.sourcePlatform == "SPOTIFY") {
        Color(0xFF1DB954)
    } else {
        SonoraCrimson
    }
    val ambientSecondary = SonoraViolet

    val playlistsSuccess = (playlistsState as? UiState.Success)?.data
    val playlists = playlistsSuccess?.playlists ?: emptyList()
    val likedTracks = (likedTracksState as? UiState.Success)?.data ?: emptyList()
    val likedIds = remember(likedTracks) { likedTracks.map { it.trackId }.toSet() }

    val activeNotice = playbackState.playbackNotice ?: vmSnackbar
    LaunchedEffect(activeNotice) {
        if (activeNotice != null) {
            snackbarHostState.showSnackbar(activeNotice)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(incomingAudioUri) {
        if (incomingAudioUri != null) {
            viewModel.playExternalAudioUri(incomingAudioUri)
            showFullPlayer = true
            onConsumeIncomingAudioUri()
        }
    }

    var askedNotificationPermission by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }
    LaunchedEffect(hasActiveTrack) {
        if (hasActiveTrack &&
            !askedNotificationPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            askedNotificationPermission = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val openExternalUrl: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            viewModel.showNotice("No browser or streaming app available to open link.")
        }
    }

    val shareTrack: (ImportedTrack) -> Unit = { track ->
        val shareBody = buildString {
            append("${track.title} — ${track.artist}")
            if (track.externalUrl.startsWith("http")) {
                append("\n${track.externalUrl}")
            }
        }
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, track.title)
                putExtra(Intent.EXTRA_TEXT, shareBody)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${track.title}"))
        }.onFailure {
            viewModel.showNotice("Unable to open share sheet.")
        }
    }

    val topDestinations = remember {
        listOf(
            TopDestination(
                tabIndex = 0,
                labelRes = R.string.nav_listen_now,
                selectedIcon = Icons.Rounded.Headphones,
                unselectedIcon = Icons.Outlined.Headphones,
                testTag = "nav_listen_now"
            ),
            TopDestination(
                tabIndex = 1,
                labelRes = R.string.nav_search,
                selectedIcon = Icons.Rounded.Explore,
                unselectedIcon = Icons.Outlined.Explore,
                testTag = "nav_search"
            ),
            TopDestination(
                tabIndex = 2,
                labelRes = R.string.nav_library,
                selectedIcon = Icons.Rounded.LibraryMusic,
                unselectedIcon = Icons.Outlined.LibraryMusic,
                testTag = "nav_library"
            ),
            TopDestination(
                tabIndex = 3,
                labelRes = R.string.nav_profile,
                selectedIcon = Icons.Rounded.Person,
                unselectedIcon = Icons.Outlined.Person,
                testTag = "nav_profile"
            )
        )
    }

    val reduceMotion = LocalSonoraReduceMotion.current
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    var navCollapsed by remember { mutableStateOf(false) }
    val scrollCollapseConnection = rememberLiquidScrollCollapseConnection { collapsed ->
        navCollapsed = if (reduceMotion || !glass.isLiquid || isImeVisible) false else collapsed
    }
    LaunchedEffect(reduceMotion, glass.isLiquid, isImeVisible) {
        if (reduceMotion || !glass.isLiquid || isImeVisible) navCollapsed = false
    }
    LaunchedEffect(pagerState.currentPage) {
        navCollapsed = false
    }

    val isPlaylistDetailActive = currentDestination?.hasRoute<PlaylistDetailRoute>() == true ||
        currentDestination?.hasRoute<LibraryFolderRoute>() == true
    val selectedTabIndex = if (isPlaylistDetailActive) 2 else pagerState.currentPage
    val continuousTabPosition = if (isPlaylistDetailActive) {
        2f
    } else {
        (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 3f)
    }

    val selectTab: (Int) -> Unit = { targetIndex ->
        val idx = targetIndex.coerceIn(0, 3)
        navCollapsed = false
        viewModel.clearBrowseOverlays()
        if (isPlaylistDetailActive) {
            viewModel.closeLibraryFolder()
            navController.popBackStack()
        } else if (pagerState.currentPage == 1 && idx == 1 && searchQuery.isNotBlank()) {
            viewModel.updateSearchQuery("")
        }
        scope.launch {
            if (reduceMotion) {
                pagerState.scrollToPage(idx)
            } else {
                pagerState.animateScrollToPage(
                    page = idx,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f)
                )
            }
        }
    }

    val triggerGoogleSignIn: () -> Unit = {
        settingsAuthError = null
        isSettingsAuthInProgress = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                isSettingsAuthInProgress = false
                showUnifiedSettings = false
                scope.launch { preferencesRepository.setAutoSignInSuppressed(false) }
            },
            onAuthError = { msg ->
                isSettingsAuthInProgress = false
                settingsAuthError = msg
            },
            onAuthCancelled = {
                isSettingsAuthInProgress = false
            }
        )
    }

    val triggerSwitchGoogleAccount: () -> Unit = {
        settingsAuthError = null
        isSettingsAuthInProgress = true
        switchGoogleAccount(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                isSettingsAuthInProgress = false
                showUnifiedSettings = false
                scope.launch { preferencesRepository.setAutoSignInSuppressed(false) }
            },
            onAuthError = { msg ->
                isSettingsAuthInProgress = false
                settingsAuthError = msg
            },
            onAuthCancelled = {
                isSettingsAuthInProgress = false
            }
        )
    }

    val openYtmProfileOrSignIn: (Boolean) -> Unit = { preferPicker ->
        val session = ytmAccountSession
        if (preferPicker && session != null && session.isSignedIn && session.availableProfiles.size > 1) {
            showYtmProfilePickerDialog = true
        } else {
            ytmWebResetCookies = session?.isSignedIn == true
            showYtmWebSignInDialog = true
        }
    }


    val pageBackdropState = rememberRealGlassBackdropState()
    val navContentBackdropState = rememberRealGlassBackdropState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .recordRealGlassBackdrop(pageBackdropState)
        ) {
            CompositionLocalProvider(LocalSonoraBackdropState provides pageBackdropState) {
                AmbientGlassBackdrop(
                    primaryColor = ambientPrimary,
                    secondaryColor = ambientSecondary
                )
            }
        }
        LiquidEdgeFrostOverlay()

        val liquidNavItems = topDestinations.map { dest ->
            LiquidNavItem(
                label = stringResource(dest.labelRes),
                selectedIcon = dest.selectedIcon,
                unselectedIcon = dest.unselectedIcon,
                testTag = dest.testTag
            )
        }

        CompositionLocalProvider(LocalSonoraBackdropState provides pageBackdropState) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = glass.elevated,
                            contentColor = glass.textPrimary,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                }
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWideScreen) {
                        CompositionLocalProvider(LocalSonoraForegroundScrollBackdrop provides navContentBackdropState) {
                            GlassSurface(
                                shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                                tintAlpha = 0.20f,
                                borderHighlight = true,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                            ) {
                                NavigationRail(
                                    containerColor = Color.Transparent,
                                    modifier = Modifier.padding(vertical = 16.dp)
                                ) {
                                    topDestinations.forEach { dest ->
                                        val selected = selectedTabIndex == dest.tabIndex
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { selectTab(dest.tabIndex) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = stringResource(dest.labelRes)
                                                )
                                            },
                                            label = { Text(stringResource(dest.labelRes)) },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = if (glass.isLiquid) glass.textPrimary else SonoraCrimson,
                                                selectedTextColor = if (glass.isLiquid) glass.textPrimary else SonoraCrimson,
                                                indicatorColor = if (glass.isLiquid) glass.liquidThumbFill else glass.navIndicator,
                                                unselectedIconColor = glass.textPrimary.copy(alpha = 0.84f),
                                                unselectedTextColor = glass.textPrimary.copy(alpha = 0.84f)
                                            ),
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .nestedScroll(scrollCollapseConnection),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        // Fixed bottom padding independent of dock collapse state prevents scroll-time LazyColumn relayout
                        val stableBottomInset = innerPadding.calculateBottomPadding()
                        val contentBottomPadding = PaddingValues(
                            bottom = stableBottomInset + when {
                                isWideScreen && hasActiveTrack -> 96.dp
                                isWideScreen -> 16.dp
                                hasActiveTrack -> 152.dp
                                else -> 88.dp
                            }
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .recordRealGlassBackdrop(navContentBackdropState),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = MainTabsRoute,
                                enterTransition = {
                                    if (reduceMotion) {
                                        fadeIn(tween(0))
                                    } else {
                                        slideInHorizontally(
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                                        ) { width -> (width * 0.24f).toInt() } + fadeIn(tween(220))
                                    }
                                },
                                exitTransition = {
                                    if (reduceMotion) {
                                        fadeOut(tween(0))
                                    } else {
                                        slideOutHorizontally(
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                                        ) { width -> (-width * 0.16f).toInt() } + fadeOut(tween(180))
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = innerPadding.calculateTopPadding())
                                    .widthIn(max = 880.dp)
                            ) {
                        composable<MainTabsRoute> {
                            BackHandler(
                                enabled = pagerState.currentPage != 0 &&
                                    !(pagerState.currentPage == 1 && searchQuery.isNotBlank())
                            ) {
                                selectTab(0)
                            }
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 1,
                                modifier = Modifier.fillMaxSize()
                            ) { page ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            if (!reduceMotion) {
                                                val pageOffset = ((pagerState.currentPage - page) +
                                                    pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                                val absOff = abs(pageOffset)
                                                val s = 1f - 0.04f * absOff
                                                scaleX = s
                                                scaleY = s
                                                alpha = 1f - 0.16f * absOff
                                            }
                                        }
                                ) {
                                    when (page) {
                                        0 -> ListenNowScreen(
                                            selectedGenre = selectedGenre,
                                            discoverFeedState = discoverFeedState,
                                            playbackState = playbackState,
                                            recentlyPlayedTracks = recentlyPlayedTracks,
                                            localTracksCount = localTracks.size,
                                            totalPlaysCount = profileAnalytics.totalPlays,
                                            likedTrackIds = likedIds,
                                            bottomContentPadding = contentBottomPadding,
                                            onSelectGenre = viewModel::selectGenre,
                                            onRefreshFeed = {
                                                viewModel.refreshDiscoverFeed()
                                                viewModel.loadYouTubeMusicHome()
                                            },
                                            onOpenLocalMusic = {
                                                viewModel.openLocalMusicFolder()
                                                navController.navigate(LibraryFolderRoute)
                                            },
                                            onPlayTrack = { track, queue ->
                                                navCollapsed = false
                                                viewModel.playTrack(track, queue)
                                            },
                                            onOpenYouTubeFolder = { station ->
                                                navCollapsed = false
                                                viewModel.openYtmPlaylistFolder(station)
                                                navController.navigate(LibraryFolderRoute)
                                            },
                                            onSeeAllStations = { title, stations ->
                                                viewModel.openStationsCollectionPage(title, stations)
                                            },
                                            onTrackLongPress = { track, queue ->
                                                trackOptionsContext = track to queue
                                            },
                                            onToggleLike = viewModel::toggleLikeTrack,
                                            onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                            onOpenMenu = { showUnifiedSettings = true },
                                            homeResponse = homeResponse,
                                            isLoadingHome = isLoadingHome,
                                            selectedHomeChipParams = selectedHomeChipParams,
                                            onSelectHomeChip = viewModel::selectHomeChip,
                                            onOpenBrowseCard = { card, queue ->
                                                viewModel.openBrowseCard(card, queue)
                                            },
                                            onExploreSection = { browseId, params ->
                                                viewModel.openExploreSection(browseId, params)
                                            }
                                        )

                                        1 -> SearchScreen(
                                            query = searchQuery,
                                            youtubeSearchState = youtubeSearchState,
                                            discoverFeedState = discoverFeedState,
                                            recentSearches = recentSearches,
                                            playlists = playlists,
                                            likedTrackIds = likedIds,
                                            playbackState = playbackState,
                                            bottomContentPadding = contentBottomPadding,
                                            onQueryChange = viewModel::updateSearchQuery,
                                            onSubmitSearch = viewModel::submitSearch,
                                            onRemoveRecentSearch = viewModel::removeRecentSearch,
                                            onPlayTrack = { track, queue ->
                                                navCollapsed = false
                                                viewModel.playTrack(track, queue)
                                                showFullPlayer = true
                                            },
                                            onOpenYouTubePlaylistFolder = { preview ->
                                                navCollapsed = false
                                                viewModel.openYtmPlaylistFolder(preview)
                                                navController.navigate(LibraryFolderRoute)
                                            },
                                            onTrackLongPress = { track, queue ->
                                                trackOptionsContext = track to queue
                                            },
                                            onToggleLike = viewModel::toggleLikeTrack,
                                            onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                            onOpenPlaylist = { playlist ->
                                                navController.navigate(PlaylistDetailRoute(playlist.id))
                                            },
                                            onOpenMenu = { showUnifiedSettings = true },
                                            searchSuggestions = searchSuggestions,
                                            showSuggestions = showSuggestions,
                                            onOpenExploreSection = { browseId, params ->
                                                viewModel.openExploreSection(browseId, params)
                                            },
                                            onOpenBrowseCard = { card, queue ->
                                                viewModel.openBrowseCard(card, queue)
                                            }
                                        )

                                        2 -> LibraryScreen(
                                            playlistsState = playlistsState,
                                            likedTracksState = likedTracksState,
                                            importedTracksMap = importedTracksMap,
                                            localTracks = localTracks,
                                            ytmSyncedPlaylists = ytmSyncedPlaylists,
                                            ytmSyncedLikedTracks = ytmSyncedLikedTracks,
                                            isYtmSynced = ytmAccountSession?.isSignedIn == true,
                                            isSyncingYtmAccount = isSyncingYtmAccount,
                                            playbackState = playbackState,
                                            bottomContentPadding = contentBottomPadding,
                                            onCreatePlaylist = {
                                                pendingTrackForNewPlaylist = null
                                                showCreatePlaylistDialog = true
                                            },
                                            onOpenPlaylist = { playlist ->
                                                navController.navigate(PlaylistDetailRoute(playlist.id))
                                            },
                                            onOpenLikedSongsFolder = {
                                                viewModel.openLikedSongsFolder()
                                                navController.navigate(LibraryFolderRoute)
                                            },
                                            onOpenYtmLikedMusicFolder = {
                                                viewModel.openYtmLikedMusicFolder()
                                                navController.navigate(LibraryFolderRoute)
                                            },
                                            onOpenYtmPlaylistFolder = { preview ->
                                                viewModel.openYtmPlaylistFolder(preview)
                                                navController.navigate(LibraryFolderRoute)
                                            },
                                            onPlayTrack = { track, queue ->
                                                navCollapsed = false
                                                viewModel.playTrack(track, queue)
                                            },
                                            onTrackLongPress = { track, queue ->
                                                trackOptionsContext = track to queue
                                            },
                                            onToggleLike = viewModel::toggleLikeTrack,
                                            onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                            onChooseLocalFolders = { showUnifiedSettings = true },
                                            onOpenMenu = { showUnifiedSettings = true }
                                        )

                                        3 -> ProfileScreen(
                                            analytics = profileAnalytics,
                                            userDisplayName = effectiveDisplayName,
                                            userPhotoUrl = effectivePhotoUrl,
                                            userEmail = ytmAccountSession?.activeProfile?.email?.ifBlank { userEmail } ?: userEmail,
                                            ytmSession = ytmAccountSession,
                                            isSyncingYtmAccount = isSyncingYtmAccount,
                                            playbackState = playbackState,
                                            likedTrackIds = likedIds,
                                            bottomContentPadding = contentBottomPadding,
                                            onPlayTrack = { track, queue ->
                                                navCollapsed = false
                                                viewModel.playTrack(track, queue)
                                            },
                                            onTrackLongPress = { track, queue ->
                                                trackOptionsContext = track to queue
                                            },
                                            onToggleLike = viewModel::toggleLikeTrack,
                                            onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                            onOpenDiscover = { selectTab(1) },
                                            onOpenYouTubeMusicSignIn = { openYtmProfileOrSignIn(false) },
                                            onSwitchYtmProfile = { openYtmProfileOrSignIn(true) },
                                            onSyncYtmNow = viewModel::syncYouTubeMusicNow,
                                            onOpenMenu = { showUnifiedSettings = true }
                                        )
                                    }
                                }
                            }
                        }

                        composable<PlaylistDetailRoute> { backStackEntry ->
                            val args = backStackEntry.toRoute<PlaylistDetailRoute>()
                            val playlist = playlists.firstOrNull { it.id == args.playlistId }
                            if (playlist != null) {
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    importedTracksMap = importedTracksMap,
                                    likedTracks = likedTracks,
                                    playbackState = playbackState,
                                    bottomContentPadding = contentBottomPadding,
                                    onBack = { navController.popBackStack() },
                                    onPlayPlaylist = viewModel::playPlaylist,
                                    onTrackLongPress = { track, queue ->
                                        trackOptionsContext = track to queue
                                    },
                                    onWatchYouTubeInApp = { track, queue ->
                                        viewModel.playTrack(track, queue)
                                        showFullPlayer = true
                                    },
                                    onOpenExternalUrl = openExternalUrl,
                                    onRenamePlaylist = viewModel::renamePlaylist,
                                    onMoveTrackUp = viewModel::moveTrackUpInPlaylist,
                                    onRemoveTrack = viewModel::removeTrackFromPlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                    onOpenMenu = { showUnifiedSettings = true }
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Button(onClick = { navController.popBackStack() }) {
                                        Text("Return to Library")
                                    }
                                }
                            }
                        }

                        composable<LibraryFolderRoute> {
                            when (val folder = activeLibraryFolder) {
                                is LibraryFolderTarget.LikedSongs -> {
                                    val resolvedLiked = remember(likedTracks, importedTracksMap) {
                                        likedTracks.map { liked ->
                                            importedTracksMap[liked.trackId] ?: liked.toImportedTrack()
                                        }
                                    }
                                    LibraryFolderDetailScreen(
                                        title = "Liked Songs",
                                        subtitle = "Sonora Favorites",
                                        badgeLabel = "SONORA FAVORITES",
                                        artworkUrl = resolvedLiked.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl,
                                        fallbackCoverKey = "crimson_vinyl",
                                        tracks = resolvedLiked,
                                        isLoading = false,
                                        errorMessage = "Tap the heart icon on any song to keep your favorites here.",
                                        likedTrackIds = likedIds,
                                        playbackState = playbackState,
                                        bottomContentPadding = contentBottomPadding,
                                        onBack = {
                                            viewModel.closeLibraryFolder()
                                            navController.popBackStack()
                                        },
                                        onPlayTrack = { track, queue ->
                                            navCollapsed = false
                                            viewModel.playTrack(track, queue)
                                        },
                                        onTrackLongPress = { track, queue ->
                                            trackOptionsContext = track to queue
                                        },
                                        onToggleLike = viewModel::toggleLikeTrack,
                                        onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                        onOpenMenu = { showUnifiedSettings = true }
                                    )
                                }
                                is LibraryFolderTarget.LocalMusic -> {
                                    LibraryFolderDetailScreen(
                                        title = "On This Phone",
                                        subtitle = "Local Device Folders",
                                        badgeLabel = "OFFLINE • ON THIS PHONE",
                                        artworkUrl = localTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl,
                                        fallbackCoverKey = "obsidian_wave",
                                        tracks = localTracks,
                                        isLoading = false,
                                        errorMessage = "No local audio files found yet. Link music folders from your phone to play offline.",
                                        likedTrackIds = likedIds,
                                        playbackState = playbackState,
                                        bottomContentPadding = contentBottomPadding,
                                        onBack = {
                                            viewModel.closeLibraryFolder()
                                            navController.popBackStack()
                                        },
                                        emptyActionLabel = "CHOOSE FOLDERS",
                                        onEmptyAction = { showUnifiedSettings = true },
                                        onPlayTrack = { track, queue ->
                                            navCollapsed = false
                                            viewModel.playTrack(track, queue)
                                        },
                                        onTrackLongPress = { track, queue ->
                                            trackOptionsContext = track to queue
                                        },
                                        onToggleLike = viewModel::toggleLikeTrack,
                                        onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                        onOpenMenu = { showUnifiedSettings = true }
                                    )
                                }
                                is LibraryFolderTarget.YtmLikedMusic -> {
                                    LibraryFolderDetailScreen(
                                        title = "Liked Music",
                                        subtitle = ytmAccountSession?.activeProfile?.name?.let { "$it • Auto Playlist" }
                                            ?: "YouTube Music Auto Playlist",
                                        badgeLabel = "YOUTUBE MUSIC • LIKED MUSIC",
                                        artworkUrl = ytmSyncedLikedTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl,
                                        fallbackCoverKey = "violet_pulse",
                                        tracks = ytmSyncedLikedTracks,
                                        isLoading = isSyncingYtmAccount && ytmSyncedLikedTracks.isEmpty(),
                                        errorMessage = "No liked songs synced from YouTube Music yet. Tap refresh to sync.",
                                        likedTrackIds = likedIds,
                                        playbackState = playbackState,
                                        bottomContentPadding = contentBottomPadding,
                                        onBack = {
                                            viewModel.closeLibraryFolder()
                                            navController.popBackStack()
                                        },
                                        onRefresh = viewModel::syncYouTubeMusicNow,
                                        onPlayTrack = { track, queue ->
                                            navCollapsed = false
                                            viewModel.playTrack(track, queue)
                                        },
                                        onTrackLongPress = { track, queue ->
                                            trackOptionsContext = track to queue
                                        },
                                        onToggleLike = viewModel::toggleLikeTrack,
                                        onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                        onOpenMenu = { showUnifiedSettings = true }
                                    )
                                }
                                is LibraryFolderTarget.YtmPlaylist -> {
                                    val state = ytmPlaylistFolderState
                                    val preview = state?.preview ?: folder.preview
                                    LibraryFolderDetailScreen(
                                        title = preview.title,
                                        subtitle = preview.channelTitle.ifBlank { "YouTube Music" },
                                        badgeLabel = "YOUTUBE MUSIC PLAYLIST",
                                        artworkUrl = preview.artworkUrl,
                                        fallbackCoverKey = "indigo_echo",
                                        tracks = state?.tracks.orEmpty(),
                                        isLoading = state?.isLoading ?: true,
                                        errorMessage = state?.errorMessage,
                                        likedTrackIds = likedIds,
                                        playbackState = playbackState,
                                        bottomContentPadding = contentBottomPadding,
                                        onBack = {
                                            viewModel.closeLibraryFolder()
                                            navController.popBackStack()
                                        },
                                        onRefresh = { viewModel.openYtmPlaylistFolder(preview, forceRefresh = true) },
                                        onPlayTrack = { track, queue ->
                                            navCollapsed = false
                                            viewModel.playTrack(track, queue)
                                        },
                                        onTrackLongPress = { track, queue ->
                                            trackOptionsContext = track to queue
                                        },
                                        onToggleLike = viewModel::toggleLikeTrack,
                                        onAddToPlaylistClick = { trackForPlaylistSheet = it },
                                        onOpenMenu = { showUnifiedSettings = true }
                                    )
                                }
                                null -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Button(onClick = { navController.popBackStack() }) {
                                            Text("Return to Library")
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }

                    CompositionLocalProvider(LocalSonoraForegroundScrollBackdrop provides navContentBackdropState) {
                        if (isWideScreen && hasActiveTrack) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(16.dp)
                                    .widthIn(max = 560.dp)
                            ) {
                                GlassMiniPlayer(
                                    playbackState = playbackState,
                                    onExpand = { showFullPlayer = true },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onSkipNext = viewModel::skipNext
                                )
                            }
                        }

                        if (!isWideScreen && !isImeVisible) {
                            val isCompactCollapsed = navCollapsed && glass.isLiquid && !reduceMotion
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .zIndex(2f)
                            ) {
                                AnimatedContent(
                                    targetState = isCompactCollapsed,
                                    transitionSpec = {
                                        (fadeIn(tween(220)) + scaleIn(
                                            initialScale = 0.94f,
                                            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                                        )) togetherWith (fadeOut(tween(170)) + scaleOut(targetScale = 0.94f))
                                    },
                                    label = "liquidDockCollapseMorph"
                                ) { compact ->
                                    if (compact) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            LiquidGlassCollapsedNavOrb(
                                                item = liquidNavItems[selectedTabIndex],
                                                onClick = { navCollapsed = false }
                                            )
                                            if (hasActiveTrack) {
                                                GlassMiniPlayer(
                                                    playbackState = playbackState,
                                                    onExpand = { showFullPlayer = true },
                                                    onTogglePlayPause = { viewModel.togglePlayPause() },
                                                    onSkipNext = { viewModel.skipNext() },
                                                    compactMode = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            AnimatedVisibility(
                                                visible = hasActiveTrack,
                                                enter = slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                                                exit = slideOutVertically { it } + fadeOut()
                                            ) {
                                                GlassMiniPlayer(
                                                    playbackState = playbackState,
                                                    onExpand = { showFullPlayer = true },
                                                    onTogglePlayPause = { viewModel.togglePlayPause() },
                                                    onSkipNext = { viewModel.skipNext() }
                                                )
                                            }

                                            LiquidGlassBottomBar(
                                                items = liquidNavItems,
                                                selectedIndex = selectedTabIndex,
                                                continuousPosition = continuousTabPosition,
                                                onSelect = selectTab,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // In-App Explore / Charts / Moods / Artist / Album Detail Overlay
        val topExplore = explorePageStack.lastOrNull()
        val topDetail = detailPageStack.lastOrNull()
        AnimatedVisibility(
            visible = topExplore != null || topDetail != null || isLoadingBrowseOverlay,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
            ) { it } + fadeIn(),
            exit = slideOutHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) { it } + fadeOut(),
            modifier = Modifier.zIndex(2.5f)
        ) {
            val overlayBottomPadding = PaddingValues(
                bottom = if (hasActiveTrack) 144.dp else 72.dp
            )
            BrowseOverlayHost(
                explorePage = topExplore,
                detailPage = topDetail,
                isLoading = isLoadingBrowseOverlay,
                playbackState = playbackState,
                bottomContentPadding = overlayBottomPadding,
                onBack = { viewModel.popBrowseOverlay() },
                onSelectChartsCountry = viewModel::selectChartsCountry,
                onOpenCard = { card, queue -> viewModel.openBrowseCard(card, queue) },
                onPlayTrack = { track, queue ->
                    viewModel.playTrack(track, queue)
                },
                onTrackLongPress = { track, queue ->
                    trackOptionsContext = track to queue
                },
                onPlayRadio = { radioId, title ->
                    viewModel.playYouTubePlaylist(radioId, "$title Radio")
                    showFullPlayer = true
                },
                onAddToPlaylistClick = { trackForPlaylistSheet = it }
            )
        }

        // Fluid Full-Screen Now Playing Sheet
        AnimatedVisibility(
            visible = showFullPlayer && hasActiveTrack,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { it } + fadeIn(),
            exit = slideOutVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) { it } + fadeOut(),
            modifier = Modifier.zIndex(3f)
        ) {
            val activeId = activeTrack?.trackId
            NowPlayingFullScreen(
                playbackState = playbackState,
                isLiked = activeId != null && likedIds.contains(activeId),
                settings = settings,
                lyricsState = lyricsState,
                onCollapse = { showFullPlayer = false },
                onTogglePlayPause = viewModel::togglePlayPause,
                onSeekTo = viewModel::seekTo,
                onSkipPrevious = viewModel::skipPrevious,
                onSkipNext = viewModel::skipNext,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onCycleSpeed = viewModel::cyclePlaybackSpeed,
                onToggleLike = viewModel::toggleLikeTrack,
                onAddToPlaylistClick = { trackForPlaylistSheet = it },
                onOpenExternalUrl = openExternalUrl,
                onToggleWordsInLatinLetters = viewModel::setWordsInLatinLetters,
                onToggleSongVideo = viewModel::setSongVideoEnabled,
                onSelectCoverEffectMode = viewModel::setCoverEffectMode,
                onBindVideoTextureView = viewModel::bindVideoTextureView,
                onRetryPlay = { track -> viewModel.retryTrack(track) },
                onPlayQueuedTrack = viewModel::playFromQueue,
                onMoveQueuedTrackUp = viewModel::moveUpNextTrackUp,
                onRemoveQueuedTrack = viewModel::removeFromQueue,
                onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
                onSetSleepTimerAfterSong = viewModel::setSleepTimerAfterSong,
                onCancelSleepTimer = viewModel::cancelSleepTimer
            )
        }

        // Single Unified Studio Settings Overlay (opened with 1 click from top-right three-line menu icon)
        AnimatedVisibility(
            visible = showUnifiedSettings,
            enter = slideInHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { it } + fadeIn(),
            exit = slideOutHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) { it } + fadeOut(),
            modifier = Modifier.zIndex(5f)
        ) {
            SettingsScreen(
                themeMode = themeMode,
                settings = settings,
                youTubeMusicServerStatus = youTubeMusicServerStatus,
                equalizerState = equalizerState,
                localTracksCount = localTracks.size,
                isSignedIn = viewModel.isSignedIn,
                userDisplayName = effectiveDisplayName,
                userEmail = userEmail,
                isAuthInProgress = isSettingsAuthInProgress,
                authErrorMessage = settingsAuthError,
                onBack = { showUnifiedSettings = false },
                onSelectThemeMode = viewModel::setThemeMode,
                onSignInClick = triggerGoogleSignIn,
                onSwitchAccountClick = triggerSwitchGoogleAccount,
                onSignOutClick = {
                    showUnifiedSettings = false
                    scope.launch { preferencesRepository.setAutoSignInSuppressed(true) }
                    onSignedOut()
                    signOutUser(credentialManager, scope)
                },
                onCheckYouTubeMusicServer = viewModel::checkYouTubeMusicServer,
                onAddMusicFolder = viewModel::addMusicFolder,
                onRemoveMusicFolder = viewModel::removeMusicFolder,
                onSetLyricsFolder = viewModel::setLyricsFolder,
                onSetDataSaver = viewModel::setDataSaver,
                onSetCrossfadeSeconds = viewModel::setCrossfadeSeconds,
                onSetAutomix = viewModel::setAutomix,
                onOpenEqualizer = { showEqualiserScreen = true },
                onSetHaptics = viewModel::setHaptics,
                onSetReduceMotion = viewModel::setReduceMotion,
                onSetFullScreenMode = viewModel::setFullScreenMode,
                onSetGlassStyle = viewModel::setGlassStyle,
                onSetAppFontStyle = viewModel::setAppFontStyle,
                onSetTimedLyricsEnabled = viewModel::setTimedLyricsEnabled,
                onSetAllowPlainLyricsFallback = viewModel::setAllowPlainLyricsFallback,
                onEnableAllLyricsProviders = viewModel::enableAllLyricsProviders,
                onToggleLyricsProvider = viewModel::toggleLyricsProvider,
                onSetWordsInLatinLetters = viewModel::setWordsInLatinLetters,
                onSetSongVideoEnabled = viewModel::setSongVideoEnabled,
                onSetCoverEffectMode = viewModel::setCoverEffectMode,
                onSetArtistAndAlbumArtEnabled = viewModel::setArtistAndAlbumArtEnabled,
                onSetWordsOnCoverEnabled = viewModel::setWordsOnCoverEnabled,
                onSetAmbientLightEnabled = viewModel::setAmbientLightEnabled,
                onExportPlaylistsFile = viewModel::exportPlaylistsToUri,
                onClearListeningHistory = viewModel::clearListeningHistory
            )
        }

        // Dedicated Calibrated Studio Equaliser Screen (opened from Settings -> EQUALISER -> OPEN)
        AnimatedVisibility(
            visible = showEqualiserScreen,
            enter = slideInHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { it } + fadeIn(),
            exit = slideOutHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) { it } + fadeOut(),
            modifier = Modifier.zIndex(6f)
        ) {
            EqualiserScreen(
                state = equalizerState,
                onBack = { showEqualiserScreen = false },
                onToggleEnabled = viewModel::setEqualizerEnabled,
                onSelectPreset = viewModel::selectEqualizerPreset,
                onUpdateBand = viewModel::updateEqualizerBand
            )
        }
    }

    if (showCreatePlaylistDialog) {
        CreateOrEditPlaylistDialog(
            onDismiss = {
                showCreatePlaylistDialog = false
                pendingTrackForNewPlaylist = null
            },
            onConfirm = { title, desc, coverKey ->
                viewModel.createPlaylist(
                    title = title,
                    description = desc,
                    coverKey = coverKey,
                    initialTrack = pendingTrackForNewPlaylist
                )
                showCreatePlaylistDialog = false
                pendingTrackForNewPlaylist = null
            }
        )
    }

    trackForPlaylistSheet?.let { track ->
        AddToPlaylistSheet(
            track = track,
            playlists = playlists,
            onDismiss = { trackForPlaylistSheet = null },
            onSelectPlaylist = { playlist ->
                viewModel.addTrackToPlaylist(playlist, track)
            },
            onCreateNewPlaylistWithTrack = {
                pendingTrackForNewPlaylist = track
                showCreatePlaylistDialog = true
            }
        )
    }

    trackOptionsContext?.let { (track, queue) ->
        TrackOptionsBottomSheet(
            track = track,
            isLiked = likedIds.contains(track.trackId),
            onDismiss = { trackOptionsContext = null },
            onPlayNext = { viewModel.playNextInQueue(track) },
            onAddToQueue = { viewModel.addToQueue(track) },
            onPlayNow = {
                navCollapsed = false
                viewModel.playTrack(track, queue)
            },
            onStartRadio = {
                navCollapsed = false
                viewModel.startTrackRadio(track)
            },
            onAddToPlaylist = { trackForPlaylistSheet = track },
            onToggleLike = { viewModel.toggleLikeTrack(track) },
            onShare = if (track.externalUrl.startsWith("http")) {
                { shareTrack(track) }
            } else null,
            onOpenInYouTubeMusic = if (track.externalUrl.startsWith("http")) {
                { openExternalUrl(track.externalUrl) }
            } else null
        )
    }

    if (showYtmWebSignInDialog) {
        YouTubeMusicSignInDialog(
            resetCookiesBeforeStart = ytmWebResetCookies,
            onDismiss = { showYtmWebSignInDialog = false },
            onCookiesCaptured = { cookieHeader, sapisid ->
                showYtmWebSignInDialog = false
                viewModel.onYouTubeMusicWebCookiesCaptured(cookieHeader, sapisid)
            }
        )
    }

    if (showYtmProfilePickerDialog) {
        ytmAccountSession?.let { session ->
            YtmProfilePickerDialog(
                session = session,
                onDismiss = { showYtmProfilePickerDialog = false },
                onSelectProfile = { profile ->
                    viewModel.selectYouTubeMusicProfile(profile)
                },
                onSignInAnotherAccount = {
                    ytmWebResetCookies = true
                    showYtmWebSignInDialog = true
                }
            )
        }
    }
}
