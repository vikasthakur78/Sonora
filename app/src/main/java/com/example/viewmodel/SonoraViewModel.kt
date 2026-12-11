package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import android.view.TextureView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferencesRepository
import com.example.data.ExternalPlaylistImporter
import com.example.data.ListeningEvent
import com.example.data.ListeningHistoryRepository
import com.example.data.LocalMediaScanner
import com.example.data.LyricsRepository
import com.example.data.LyricsUiState
import com.example.data.PlaylistSyncRepository
import com.example.data.ProfileAnalyticsSnapshot
import com.example.data.YouTubeApiService
import com.example.data.YouTubeBrowseParser
import com.example.data.YouTubeMusicAccountStore
import com.example.data.YouTubeMusicServerStatus
import com.example.data.YtmAccountProfile
import com.example.data.YtmAccountSession
import com.example.data.YtmBrowseCard
import com.example.data.YtmCardKind
import com.example.data.YtmDetailPage
import com.example.data.YtmExplorePage
import com.example.data.YtmHomeChip
import com.example.data.YtmHomeResponse
import com.example.data.YtmShelf
import com.example.model.AppFontStyle
import com.example.model.CoverEffectMode
import com.example.model.ExternalPlatform
import com.example.model.FetchedExternalPlaylist
import com.example.model.GlassStyle
import com.example.model.ImportedTrack
import com.example.model.LikedTrack
import com.example.model.LyricsRenderMode
import com.example.model.SonoraSettings
import com.example.model.SyncStatus
import com.example.model.SyncedPlaylist
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.YouTubePlaylistPreview
import com.example.player.EqPreset
import com.example.player.EqualizerUiState
import com.example.player.PlaybackUiState
import com.example.player.SonoraEqualizerEngine
import com.example.player.SonoraPlayerManager
import com.example.ui.theme.AppThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlaylistsSnapshotState(
    val playlists: List<SyncedPlaylist> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.LIVE_SYNCED
)

data class YouTubeDiscoverFeed(
    val genre: String,
    val tracks: List<ImportedTrack>,
    val stations: List<YouTubePlaylistPreview>,
    val sourceNotice: String? = null
)

sealed interface YouTubeSearchUiState {
    data object Idle : YouTubeSearchUiState
    data object Loading : YouTubeSearchUiState
    data class Success(
        val tracks: List<ImportedTrack>,
        val playlists: List<YouTubePlaylistPreview>,
        val videos: List<ImportedTrack> = emptyList(),
        val albums: List<YtmBrowseCard> = emptyList(),
        val artists: List<YtmBrowseCard> = emptyList()
    ) : YouTubeSearchUiState
    data class Error(
        val message: String
    ) : YouTubeSearchUiState
}

sealed interface ImportPlaylistUiState {
    data object Idle : ImportPlaylistUiState
    data object Loading : ImportPlaylistUiState
    data class Preview(val fetched: FetchedExternalPlaylist) : ImportPlaylistUiState
    data class Error(val message: String) : ImportPlaylistUiState
}

sealed interface LibraryFolderTarget {
    data object LikedSongs : LibraryFolderTarget
    data object YtmLikedMusic : LibraryFolderTarget
    data object LocalMusic : LibraryFolderTarget
    data class YtmPlaylist(val preview: YouTubePlaylistPreview) : LibraryFolderTarget
}

data class YtmPlaylistFolderUiState(
    val preview: YouTubePlaylistPreview,
    val tracks: List<ImportedTrack> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class SonoraViewModel(
    application: Application,
    private val syncRepository: PlaylistSyncRepository,
    private val playerManager: SonoraPlayerManager,
    private val preferencesRepository: AppPreferencesRepository,
    private val youTubeApiService: YouTubeApiService = YouTubeApiService(),
    private val externalImporter: ExternalPlaylistImporter = ExternalPlaylistImporter(
        youTubeApiService = youTubeApiService
    ),
    private val lyricsRepository: LyricsRepository = LyricsRepository(),
    private val listeningHistoryRepository: ListeningHistoryRepository = ListeningHistoryRepository(application),
    private val youTubeMusicAccountStore: YouTubeMusicAccountStore = YouTubeMusicAccountStore(application),
    val currentUserId: String,
    val userDisplayName: String,
    val userPhotoUrl: String?,
    val userEmail: String = ""
) : ViewModel() {

    private val appContext = application.applicationContext
    val isSignedIn: Boolean = currentUserId.isNotBlank()

    val playbackState: StateFlow<PlaybackUiState> = playerManager.state
    val youTubeMusicServerStatus: StateFlow<YouTubeMusicServerStatus> = playerManager.youTubeMusicServerStatus
    val equalizerState: StateFlow<EqualizerUiState> = SonoraEqualizerEngine.state

    val listeningHistory: StateFlow<List<ListeningEvent>> = listeningHistoryRepository.events

    val profileAnalytics: StateFlow<ProfileAnalyticsSnapshot> = listeningHistoryRepository.events
        .map { ListeningHistoryRepository.computeAnalytics(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ListeningHistoryRepository.computeAnalytics(listeningHistoryRepository.events.value)
        )

    val recentlyPlayedTracks: StateFlow<List<ImportedTrack>> = listeningHistoryRepository.events
        .map { events ->
            events.distinctBy { it.trackId }.take(16).map { it.toImportedTrack() }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val recentSearches: StateFlow<List<String>> = preferencesRepository.recentSearches
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val themeMode: StateFlow<AppThemeMode> = preferencesRepository.themeMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppThemeMode.DARK
        )

    val settings: StateFlow<SonoraSettings> = preferencesRepository.settings
        .onEach { playerManager.updateSettings(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = SonoraSettings()
        )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        if (!isSignedIn) {
            flowOf(
                UiState.Success(
                    UserProfile(
                        id = "",
                        userId = "",
                        displayName = userDisplayName,
                        photoUrl = null
                    )
                )
            )
        } else {
            syncRepository.observeUserProfile(currentUserId)
                .map<UserProfile?, UiState<UserProfile?>> { profile ->
                    UiState.Success(profile)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing profile", root)
                    emit(UiState.Error(root.message ?: "Failed to load profile"))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _ytmAccountSession = MutableStateFlow<YtmAccountSession?>(null)
    val ytmAccountSession: StateFlow<YtmAccountSession?> = _ytmAccountSession.asStateFlow()

    private val _isSyncingYtmAccount = MutableStateFlow(false)
    val isSyncingYtmAccount: StateFlow<Boolean> = _isSyncingYtmAccount.asStateFlow()

    private val _ytmSyncedPlaylists = MutableStateFlow<List<YouTubePlaylistPreview>>(emptyList())
    val ytmSyncedPlaylists: StateFlow<List<YouTubePlaylistPreview>> = _ytmSyncedPlaylists.asStateFlow()

    private val _ytmSyncedLikedTracks = MutableStateFlow<List<ImportedTrack>>(emptyList())
    val ytmSyncedLikedTracks: StateFlow<List<ImportedTrack>> = _ytmSyncedLikedTracks.asStateFlow()

    val effectiveUserDisplayName: StateFlow<String> = combine(
        _ytmAccountSession,
        userProfileState
    ) { ytmSession, firestoreState ->
        val ytmName = ytmSession?.activeProfile?.name?.trim()?.takeIf { it.isNotEmpty() }
        val firestoreName = (firestoreState as? UiState.Success)?.data?.displayName?.trim()?.takeIf { it.isNotEmpty() }
        ytmName ?: firestoreName ?: userDisplayName
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = userDisplayName
    )

    val effectiveUserPhotoUrl: StateFlow<String?> = combine(
        _ytmAccountSession,
        userProfileState
    ) { ytmSession, firestoreState ->
        val ytmPhoto = ytmSession?.activeProfile?.avatarUrl?.trim()?.takeIf { it.isNotEmpty() }
        val firestorePhoto = (firestoreState as? UiState.Success)?.data?.photoUrl?.trim()?.takeIf { it.isNotEmpty() }
        ytmPhoto ?: firestorePhoto ?: userPhotoUrl
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = userPhotoUrl
    )

    val playlistsState: StateFlow<UiState<PlaylistsSnapshotState>> =
        if (!isSignedIn) {
            flowOf(UiState.Success(PlaylistsSnapshotState(emptyList(), SyncStatus.OFFLINE_CACHE)))
        } else {
            syncRepository.observePlaylistsWithSyncState(currentUserId)
                .map<Pair<List<SyncedPlaylist>, SyncStatus>, UiState<PlaylistsSnapshotState>> { (list, status) ->
                    UiState.Success(PlaylistsSnapshotState(list, status))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing playlists", root)
                    emit(UiState.Error(root.message ?: "Failed to sync playlists"))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val importedTracksState: StateFlow<Map<String, ImportedTrack>> =
        if (!isSignedIn) {
            flowOf(emptyMap())
        } else {
            syncRepository.observeImportedTracks(currentUserId)
                .onEach { playerManager.updateTrackLookup(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing imported tracks", root)
                    emit(emptyMap())
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyMap()
        )

    val likedTracksState: StateFlow<UiState<List<LikedTrack>>> =
        if (!isSignedIn) {
            flowOf(UiState.Success(emptyList()))
        } else {
            syncRepository.observeLikedTracks(currentUserId)
                .map<List<LikedTrack>, UiState<List<LikedTrack>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing liked tracks", root)
                    emit(UiState.Error(root.message ?: "Failed to sync liked songs"))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedGenre = MutableStateFlow(DISCOVER_GENRES.first())
    val selectedGenre: StateFlow<String> = _selectedGenre.asStateFlow()

    private val _discoverFeedState = MutableStateFlow<UiState<YouTubeDiscoverFeed>>(UiState.Loading)
    val discoverFeedState: StateFlow<UiState<YouTubeDiscoverFeed>> = _discoverFeedState.asStateFlow()

    private val _youtubeSearchState = MutableStateFlow<YouTubeSearchUiState>(YouTubeSearchUiState.Idle)
    val youtubeSearchState: StateFlow<YouTubeSearchUiState> = _youtubeSearchState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _importPlaylistState = MutableStateFlow<ImportPlaylistUiState>(ImportPlaylistUiState.Idle)
    val importPlaylistState: StateFlow<ImportPlaylistUiState> = _importPlaylistState.asStateFlow()

    private val _localTracks = MutableStateFlow<List<ImportedTrack>>(emptyList())
    val localTracks: StateFlow<List<ImportedTrack>> = _localTracks.asStateFlow()

    private val _lyricsState = MutableStateFlow<LyricsUiState>(LyricsUiState.Empty("Play a song to view timed lyrics."))
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _homeResponse = MutableStateFlow(YtmHomeResponse())
    val homeResponse: StateFlow<YtmHomeResponse> = _homeResponse.asStateFlow()

    private val _isLoadingHome = MutableStateFlow(false)
    val isLoadingHome: StateFlow<Boolean> = _isLoadingHome.asStateFlow()

    private val _selectedHomeChipParams = MutableStateFlow<String?>(null)
    val selectedHomeChipParams: StateFlow<String?> = _selectedHomeChipParams.asStateFlow()

    private val _explorePageStack = MutableStateFlow<List<YtmExplorePage>>(emptyList())
    val explorePageStack: StateFlow<List<YtmExplorePage>> = _explorePageStack.asStateFlow()

    private val _detailPageStack = MutableStateFlow<List<YtmDetailPage>>(emptyList())
    val detailPageStack: StateFlow<List<YtmDetailPage>> = _detailPageStack.asStateFlow()

    private val _isLoadingBrowseOverlay = MutableStateFlow(false)
    val isLoadingBrowseOverlay: StateFlow<Boolean> = _isLoadingBrowseOverlay.asStateFlow()

    private val _searchSuggestions = MutableStateFlow(YouTubeBrowseParser.SearchSuggestionsResult())
    val searchSuggestions: StateFlow<YouTubeBrowseParser.SearchSuggestionsResult> = _searchSuggestions.asStateFlow()

    private val _showSuggestions = MutableStateFlow(false)
    val showSuggestions: StateFlow<Boolean> = _showSuggestions.asStateFlow()

    private val _activeLibraryFolder = MutableStateFlow<LibraryFolderTarget?>(null)
    val activeLibraryFolder: StateFlow<LibraryFolderTarget?> = _activeLibraryFolder.asStateFlow()

    private val _ytmPlaylistFolderState = MutableStateFlow<YtmPlaylistFolderUiState?>(null)
    val ytmPlaylistFolderState: StateFlow<YtmPlaylistFolderUiState?> = _ytmPlaylistFolderState.asStateFlow()

    private val genreFeedCache = mutableMapOf<String, YouTubeDiscoverFeed>()
    private val homeChipCache = mutableMapOf<String, YtmHomeResponse>()
    private val ytmPlaylistFolderCache = mutableMapOf<String, List<ImportedTrack>>()
    private var discoverJob: Job? = null
    private var homeJob: Job? = null
    private var searchJob: Job? = null
    private var suggestionsJob: Job? = null
    private var browseOverlayJob: Job? = null
    private var libraryFolderJob: Job? = null

    init {
        playerManager.onTrackPlaybackStarted = { track ->
            viewModelScope.launch {
                listeningHistoryRepository.recordPlay(
                    track = track,
                    genreHint = _selectedGenre.value
                )
            }
        }
        playerManager.connect()
        viewModelScope.launch {
            runCatching {
                val eqConfig = preferencesRepository.equalizerConfig.first()
                SonoraEqualizerEngine.restoreConfig(eqConfig)
            }
            val restoredYtm = runCatching {
                youTubeMusicAccountStore.loadPreferredSession(
                    firebaseUid = currentUserId,
                    firebaseEmail = userEmail
                )
            }.getOrNull()
            if (restoredYtm != null && restoredYtm.isSignedIn) {
                youTubeApiService.activeAccountSession = restoredYtm
                _ytmAccountSession.value = restoredYtm
            }
            val initialName = restoredYtm?.activeProfile?.name?.takeIf { it.isNotBlank() } ?: userDisplayName
            val initialPhoto = restoredYtm?.activeProfile?.avatarUrl?.takeIf { it.isNotBlank() } ?: userPhotoUrl
            if (isSignedIn) {
                syncRepository.ensureUserProfile(
                    userId = currentUserId,
                    displayName = initialName,
                    photoUrl = initialPhoto
                )
            }
            if (restoredYtm != null && restoredYtm.isSignedIn) {
                syncYouTubeMusicAccountSession(
                    baseSession = restoredYtm,
                    showSuccessNotice = false
                )
            }
        }
        viewModelScope.launch {
            settings
                .map { it.musicFolderUris }
                .distinctUntilChanged()
                .collectLatest { folders ->
                    val scanned = LocalMediaScanner.scanFolders(appContext, folders)
                    _localTracks.value = scanned
                    if (scanned.isNotEmpty()) {
                        playerManager.updateTrackLookup(scanned.associateBy { it.trackId })
                    }
                }
        }
        viewModelScope.launch {
            combine(
                playbackState.map { it.currentTrack }.distinctUntilChanged(),
                settings.map {
                    LyricsPrefTuple(
                        enabled = it.timedLyricsEnabled,
                        allowPlainFallback = it.allowPlainLyricsFallback,
                        providers = it.enabledLyricsProviderIds,
                        lyricsFolder = it.lyricsFolderUri
                    )
                }.distinctUntilChanged()
            ) { track, prefs ->
                QuadrupleLyricsRequest(
                    track = track,
                    enabled = prefs.enabled,
                    allowPlainFallback = prefs.allowPlainFallback,
                    providers = prefs.providers,
                    lyricsFolder = prefs.lyricsFolder
                )
            }.collectLatest { req ->
                val activeTrack = req.track
                if (!req.enabled) {
                    _lyricsState.value = LyricsUiState.Disabled
                    return@collectLatest
                }
                if (activeTrack == null) {
                    _lyricsState.value = LyricsUiState.Empty("Play a track to fetch timed lyrics.")
                    return@collectLatest
                }
                if (req.providers.isEmpty() && req.lyricsFolder.isNullOrBlank()) {
                    _lyricsState.value = LyricsUiState.Empty("Enable a lyrics library or choose a local .lrc folder in Settings.")
                    return@collectLatest
                }
                _lyricsState.value = LyricsUiState.Loading
                val doc = lyricsRepository.loadLyricsForTrack(
                    context = appContext,
                    track = activeTrack,
                    enabledProviders = req.providers,
                    lyricsFolderUri = req.lyricsFolder,
                    allowPlainLyricsFallback = req.allowPlainFallback
                )
                _lyricsState.value = if (doc != null) {
                    LyricsUiState.Loaded(doc)
                } else {
                    LyricsUiState.Empty("No lyrics matched \"${activeTrack.title}\". Enable more Libraries or Plain Lyrics Fallback in Settings.")
                }
            }
        }
        loadDiscoverFeed(DISCOVER_GENRES.first(), forceRefresh = false)
        loadYouTubeMusicHome(chipParams = null, forceRefresh = false)
    }

    private data class LyricsPrefTuple(
        val enabled: Boolean,
        val allowPlainFallback: Boolean,
        val providers: Set<String>,
        val lyricsFolder: String?
    )

    private data class QuadrupleLyricsRequest(
        val track: ImportedTrack?,
        val enabled: Boolean,
        val allowPlainFallback: Boolean,
        val providers: Set<String>,
        val lyricsFolder: String?
    )

    fun selectGenre(genre: String) {
        _selectedGenre.value = genre
        val matchingChip = _homeResponse.value.chips.firstOrNull {
            it.title.equals(genre, ignoreCase = true)
        }
        if (matchingChip != null) {
            _selectedHomeChipParams.value = matchingChip.params
            loadYouTubeMusicHome(chipParams = matchingChip.params, forceRefresh = false)
        } else if (genre == DISCOVER_GENRES.first() && _selectedHomeChipParams.value != null) {
            _selectedHomeChipParams.value = null
            loadYouTubeMusicHome(chipParams = null, forceRefresh = false)
        }
        loadDiscoverFeed(genre, forceRefresh = false)
    }

    fun refreshDiscoverFeed() {
        loadDiscoverFeed(_selectedGenre.value, forceRefresh = true)
    }

    private fun loadDiscoverFeed(genre: String, forceRefresh: Boolean) {
        if (!forceRefresh) {
            genreFeedCache[genre]?.let { cached ->
                _discoverFeedState.value = UiState.Success(cached)
                return
            }
        }
        discoverJob?.cancel()
        discoverJob = viewModelScope.launch {
            _discoverFeedState.value = UiState.Loading

            val stationQuery = when {
                genre.equals("Trending", ignoreCase = true) -> "top music hits playlist"
                genre.equals("Podcasts", ignoreCase = true) -> "popular podcast shows"
                else -> "$genre music playlist mix"
            }

            try {
                val ytmFeed = coroutineScope {
                    val tracksDeferred = async {
                        youTubeApiService.fetchYouTubeMusicDiscover(genre, maxResults = 24)
                    }
                    val stationsDeferred = async {
                        runCatching {
                            youTubeApiService.searchYouTubeMusicPlaylists(stationQuery, maxResults = 8)
                        }.getOrDefault(emptyList())
                    }
                    val tracks = tracksDeferred.await().distinctBy { it.trackId }
                    val stations = stationsDeferred.await().distinctBy { it.playlistId }
                    YouTubeDiscoverFeed(
                        genre = genre,
                        tracks = tracks,
                        stations = stations
                    )
                }
                if (ytmFeed.tracks.isNotEmpty()) {
                    playerManager.updateTrackLookup(ytmFeed.tracks.associateBy { it.trackId })
                    genreFeedCache[genre] = ytmFeed
                    _discoverFeedState.value = UiState.Success(ytmFeed)
                } else {
                    _discoverFeedState.value = UiState.Error(
                        "YouTube Music server returned no tracks for $genre right now."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "YouTube Music discover feed error", e)
                _discoverFeedState.value = UiState.Error(
                    e.localizedMessage ?: "Could not reach YouTube Music server right now."
                )
            }
        }
    }

    fun onYouTubeMusicWebCookiesCaptured(cookieHeader: String, sapisid: String) {
        viewModelScope.launch {
            val existing = _ytmAccountSession.value
                ?: youTubeMusicAccountStore.loadPreferredSession(currentUserId, userEmail)
            val candidate = YtmAccountSession(
                cookieHeader = cookieHeader,
                sapisid = sapisid,
                pageId = existing?.pageId,
                authUser = existing?.authUser ?: "0",
                activeProfile = existing?.activeProfile,
                availableProfiles = existing?.availableProfiles.orEmpty(),
                linkedFirebaseUid = currentUserId,
                updatedAtMs = System.currentTimeMillis()
            )
            syncYouTubeMusicAccountSession(baseSession = candidate, showSuccessNotice = true)
        }
    }

    fun selectYouTubeMusicProfile(profile: YtmAccountProfile) {
        val current = _ytmAccountSession.value ?: return
        val updatedProfiles = current.availableProfiles.map { candidate ->
            val matched = if (!profile.pageId.isNullOrBlank()) {
                candidate.pageId == profile.pageId
            } else {
                candidate.name == profile.name && candidate.handle == profile.handle
            }
            candidate.copy(isSelected = matched)
        }
        val updatedSession = current.copy(
            pageId = profile.pageId,
            authUser = profile.authUser.ifBlank { current.authUser },
            activeProfile = profile.copy(isSelected = true),
            availableProfiles = updatedProfiles,
            linkedFirebaseUid = currentUserId,
            updatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            youTubeApiService.activeAccountSession = updatedSession
            _ytmAccountSession.value = updatedSession
            youTubeMusicAccountStore.saveSession(updatedSession, currentUserId)
            if (isSignedIn) {
                syncRepository.updateUserProfile(
                    userId = currentUserId,
                    displayName = profile.name,
                    photoUrl = profile.avatarUrl.ifBlank { userPhotoUrl }
                )
            }
            homeChipCache.clear()
            loadYouTubeMusicHome(chipParams = _selectedHomeChipParams.value, forceRefresh = true)
            refreshYouTubeMusicLibraryAndLikes(updatedSession)
            _snackbarMessage.value = "Switched YouTube Music profile to ${profile.name}"
        }
    }

    fun syncYouTubeMusicNow() {
        viewModelScope.launch {
            val current = _ytmAccountSession.value
                ?: youTubeMusicAccountStore.loadPreferredSession(currentUserId, userEmail)
            if (current == null || !current.isSignedIn) {
                _snackbarMessage.value = "Sign in to YouTube Music to sync your profile."
                return@launch
            }
            syncYouTubeMusicAccountSession(baseSession = current, showSuccessNotice = true)
        }
    }

    fun disconnectYouTubeMusic(clearWebCookies: Boolean = true) {
        viewModelScope.launch {
            libraryFolderJob?.cancel()
            youTubeApiService.activeAccountSession = null
            _ytmAccountSession.value = null
            _ytmSyncedPlaylists.value = emptyList()
            _ytmSyncedLikedTracks.value = emptyList()
            ytmPlaylistFolderCache.clear()
            _ytmPlaylistFolderState.value = null
            if (_activeLibraryFolder.value !is LibraryFolderTarget.LikedSongs) {
                _activeLibraryFolder.value = null
            }
            youTubeMusicAccountStore.clearSession(currentUserId, clearWebCookies = clearWebCookies)
            homeChipCache.clear()
            loadYouTubeMusicHome(chipParams = _selectedHomeChipParams.value, forceRefresh = true)
            _snackbarMessage.value = "Disconnected YouTube Music profile."
        }
    }

    private suspend fun syncYouTubeMusicAccountSession(
        baseSession: YtmAccountSession,
        showSuccessNotice: Boolean
    ) {
        _isSyncingYtmAccount.value = true
        try {
            youTubeApiService.activeAccountSession = baseSession
            val (parsedActive, parsedList) = youTubeApiService.fetchAccountMenu(baseSession)

            // Match the previously used YouTube Music profile by pageId, handle, or name if present
            val preferredPrev = baseSession.activeProfile
            val matchedProfile = when {
                !baseSession.pageId.isNullOrBlank() ->
                    parsedList.firstOrNull { it.pageId == baseSession.pageId }
                preferredPrev != null ->
                    parsedList.firstOrNull {
                        (!it.handle.isBlank() && it.handle.equals(preferredPrev.handle, ignoreCase = true)) ||
                            it.name.equals(preferredPrev.name, ignoreCase = true)
                    }
                else -> null
            } ?: parsedActive ?: preferredPrev

            val mergedProfiles = if (parsedList.isNotEmpty()) {
                parsedList.map { p ->
                    val isMatch = matchedProfile != null &&
                        ((p.pageId != null && p.pageId == matchedProfile.pageId) ||
                            (p.pageId == null && p.name == matchedProfile.name && p.handle == matchedProfile.handle))
                    p.copy(isSelected = isMatch)
                }
            } else {
                baseSession.availableProfiles
            }

            val finalSession = baseSession.copy(
                pageId = matchedProfile?.pageId ?: baseSession.pageId,
                authUser = matchedProfile?.authUser?.ifBlank { baseSession.authUser } ?: baseSession.authUser,
                activeProfile = matchedProfile?.copy(isSelected = true),
                availableProfiles = mergedProfiles,
                linkedFirebaseUid = currentUserId,
                updatedAtMs = System.currentTimeMillis()
            )

            youTubeApiService.activeAccountSession = finalSession
            _ytmAccountSession.value = finalSession
            youTubeMusicAccountStore.saveSession(finalSession, currentUserId)

            val syncedName = finalSession.activeProfile?.name?.takeIf { it.isNotBlank() }
            if (isSignedIn && syncedName != null) {
                syncRepository.updateUserProfile(
                    userId = currentUserId,
                    displayName = syncedName,
                    photoUrl = finalSession.activeProfile.avatarUrl.ifBlank { userPhotoUrl }
                )
            }

            homeChipCache.clear()
            loadYouTubeMusicHome(chipParams = _selectedHomeChipParams.value, forceRefresh = true)
            refreshYouTubeMusicLibraryAndLikes(finalSession)

            if (showSuccessNotice) {
                val label = syncedName ?: "YouTube Music"
                _snackbarMessage.value = "Synced YouTube Music profile: $label"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "YouTube Music account sync warning", e)
            if (showSuccessNotice) {
                _snackbarMessage.value = e.localizedMessage ?: "Could not sync YouTube Music profile."
            }
        } finally {
            _isSyncingYtmAccount.value = false
        }
    }

    private suspend fun refreshYouTubeMusicLibraryAndLikes(session: YtmAccountSession) {
        coroutineScope {
            val playlistsDeferred = async {
                runCatching {
                    youTubeApiService.fetchUserLibraryPlaylists(session, maxResults = 200)
                }.getOrDefault(emptyList())
            }
            val likesDeferred = async {
                runCatching {
                    youTubeApiService.fetchUserLikedSongs(session, maxResults = 2500)
                }.getOrDefault(emptyList())
            }
            val syncedPlaylists = playlistsDeferred.await()
            val syncedLikes = likesDeferred.await()
            _ytmSyncedPlaylists.value = syncedPlaylists
            _ytmSyncedLikedTracks.value = syncedLikes
            if (syncedLikes.isNotEmpty()) {
                playerManager.updateTrackLookup(syncedLikes.associateBy { it.trackId })
            }
        }
    }

    fun openLikedSongsFolder() {
        libraryFolderJob?.cancel()
        _activeLibraryFolder.value = LibraryFolderTarget.LikedSongs
    }

    fun openLocalMusicFolder() {
        libraryFolderJob?.cancel()
        _activeLibraryFolder.value = LibraryFolderTarget.LocalMusic
    }

    fun openYtmLikedMusicFolder() {
        libraryFolderJob?.cancel()
        _activeLibraryFolder.value = LibraryFolderTarget.YtmLikedMusic
        val session = _ytmAccountSession.value
        if (_ytmSyncedLikedTracks.value.isEmpty() && session != null && session.isSignedIn && !_isSyncingYtmAccount.value) {
            libraryFolderJob = viewModelScope.launch {
                _isSyncingYtmAccount.value = true
                try {
                    refreshYouTubeMusicLibraryAndLikes(session)
                } finally {
                    _isSyncingYtmAccount.value = false
                }
            }
        }
    }

    fun openYtmPlaylistFolder(preview: YouTubePlaylistPreview, forceRefresh: Boolean = false) {
        _activeLibraryFolder.value = LibraryFolderTarget.YtmPlaylist(preview)
        val cached = if (!forceRefresh) ytmPlaylistFolderCache[preview.playlistId] else null
        if (!cached.isNullOrEmpty()) {
            _ytmPlaylistFolderState.value = YtmPlaylistFolderUiState(
                preview = preview,
                tracks = cached,
                isLoading = false
            )
            return
        }
        libraryFolderJob?.cancel()
        libraryFolderJob = viewModelScope.launch {
            _ytmPlaylistFolderState.value = YtmPlaylistFolderUiState(
                preview = preview,
                tracks = emptyList(),
                isLoading = true
            )
            val ytmResult = runCatching {
                youTubeApiService.fetchYouTubeMusicPlaylist(preview.playlistId, maxResults = 500)
            }
            val finalResult = if (ytmResult.isSuccess && ytmResult.getOrThrow().tracks.isNotEmpty()) {
                ytmResult
            } else {
                externalImporter.importFromInput(
                    "https://music.youtube.com/playlist?list=${preview.playlistId}",
                    ExternalPlatform.YOUTUBE
                )
            }
            if (finalResult.isSuccess) {
                val tracks = finalResult.getOrThrow().tracks
                if (tracks.isNotEmpty()) {
                    ytmPlaylistFolderCache[preview.playlistId] = tracks
                    playerManager.updateTrackLookup(tracks.associateBy { it.trackId })
                }
                _ytmPlaylistFolderState.value = YtmPlaylistFolderUiState(
                    preview = preview,
                    tracks = tracks,
                    isLoading = false,
                    errorMessage = if (tracks.isEmpty()) "No playable tracks found in this playlist." else null
                )
            } else {
                _ytmPlaylistFolderState.value = YtmPlaylistFolderUiState(
                    preview = preview,
                    tracks = emptyList(),
                    isLoading = false,
                    errorMessage = finalResult.exceptionOrNull()?.localizedMessage
                        ?: "Could not load playlist songs."
                )
            }
        }
    }

    fun closeLibraryFolder() {
        libraryFolderJob?.cancel()
        _activeLibraryFolder.value = null
    }

    fun selectHomeChip(chip: YtmHomeChip) {
        val isDeselecting = _selectedHomeChipParams.value == chip.params
        val nextParams = if (isDeselecting) null else chip.params
        val nextGenre = if (isDeselecting) DISCOVER_GENRES.first() else chip.title
        _selectedHomeChipParams.value = nextParams
        _selectedGenre.value = nextGenre
        loadYouTubeMusicHome(chipParams = nextParams, forceRefresh = false)
        loadDiscoverFeed(nextGenre, forceRefresh = false)
    }

    fun openStationsCollectionPage(title: String, stations: List<YouTubePlaylistPreview>) {
        if (stations.isEmpty()) return
        val cards = stations.distinctBy { it.playlistId }.map { station ->
            val browseId = if (
                station.playlistId.startsWith("VL") ||
                station.playlistId.startsWith("MPRE") ||
                station.playlistId.startsWith("OLAK")
            ) {
                station.playlistId
            } else {
                "VL${station.playlistId}"
            }
            YtmBrowseCard(
                id = "station_${station.playlistId}",
                title = station.title,
                subtitle = station.channelTitle.ifBlank { "YouTube Music Playlist" },
                artworkUrl = station.artworkUrl,
                browseId = browseId,
                kind = YtmCardKind.PLAYLIST
            )
        }
        val page = YtmExplorePage(
            title = title,
            browseId = "SONORA_STATIONS_${title.uppercase().replace(' ', '_')}",
            shelves = listOf(
                YtmShelf(
                    title = "Curated Folders & Playlists",
                    strapline = "${cards.size} COLLECTIONS",
                    cards = cards
                )
            )
        )
        _explorePageStack.value = _explorePageStack.value + page
    }

    fun loadYouTubeMusicHome(chipParams: String? = _selectedHomeChipParams.value, forceRefresh: Boolean = true) {
        val cacheKey = chipParams ?: "__HOME__"
        if (!forceRefresh) {
            homeChipCache[cacheKey]?.let { cached ->
                _homeResponse.value = cached
                return
            }
        }
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _isLoadingHome.value = true
            try {
                val home = youTubeApiService.fetchYouTubeMusicHome(chipParams)
                val allHomeTracks = buildList {
                    addAll(home.tracks)
                    home.shelves.forEach { addAll(it.tracks) }
                }.distinctBy { it.trackId }
                if (allHomeTracks.isNotEmpty()) {
                    playerManager.updateTrackLookup(allHomeTracks.associateBy { it.trackId })
                }
                if (home.shelves.isNotEmpty() || home.chips.isNotEmpty()) {
                    homeChipCache[cacheKey] = home
                }
                _homeResponse.value = home
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "YouTube Music home browse error", e)
            } finally {
                _isLoadingHome.value = false
            }
        }
    }

    fun openExploreSection(browseId: String, params: String? = null, countryCode: String? = null) {
        browseOverlayJob?.cancel()
        browseOverlayJob = viewModelScope.launch {
            _isLoadingBrowseOverlay.value = true
            try {
                val page = youTubeApiService.browseExploreSection(
                    browseId = browseId,
                    params = params,
                    countryCode = countryCode
                )
                val tracks = page.shelves.flatMap { it.tracks }.distinctBy { it.trackId }
                if (tracks.isNotEmpty()) {
                    playerManager.updateTrackLookup(tracks.associateBy { it.trackId })
                }
                if (countryCode != null && _explorePageStack.value.lastOrNull()?.browseId == browseId) {
                    _explorePageStack.value = _explorePageStack.value.dropLast(1) + page
                } else {
                    _explorePageStack.value = _explorePageStack.value + page
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessage.value = e.localizedMessage ?: "Could not load YouTube Music browse section."
            } finally {
                _isLoadingBrowseOverlay.value = false
            }
        }
    }

    fun selectChartsCountry(countryCode: String) {
        openExploreSection(browseId = "FEmusic_charts", countryCode = countryCode)
    }

    fun openDetailPage(browseId: String) {
        browseOverlayJob?.cancel()
        browseOverlayJob = viewModelScope.launch {
            _isLoadingBrowseOverlay.value = true
            try {
                val detail = youTubeApiService.browseDetailPage(browseId)
                val tracks = (detail.tracks + detail.shelves.flatMap { it.tracks }).distinctBy { it.trackId }
                if (tracks.isNotEmpty()) {
                    playerManager.updateTrackLookup(tracks.associateBy { it.trackId })
                }
                _detailPageStack.value = _detailPageStack.value + detail
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessage.value = e.localizedMessage ?: "Could not load details from YouTube Music."
            } finally {
                _isLoadingBrowseOverlay.value = false
            }
        }
    }

    fun openBrowseCard(card: YtmBrowseCard, siblingQueue: List<ImportedTrack> = emptyList()) {
        val track = card.toImportedTrackOrNull()
        when {
            card.kind == YtmCardKind.MOOD_CATEGORY && !card.browseId.isNullOrBlank() -> {
                openExploreSection(browseId = card.browseId, params = card.browseParams)
            }
            !card.browseId.isNullOrBlank() && card.browseId.startsWith("FEmusic_") -> {
                openExploreSection(browseId = card.browseId, params = card.browseParams)
            }
            !card.browseId.isNullOrBlank() -> {
                openDetailPage(card.browseId)
            }
            track != null -> {
                val queue = (listOf(track) + siblingQueue).distinctBy { it.trackId }
                playerManager.updateTrackLookup(queue.associateBy { it.trackId })
                playerManager.playTrack(track, queue)
            }
        }
    }

    fun popBrowseOverlay(): Boolean {
        return when {
            _detailPageStack.value.isNotEmpty() -> {
                _detailPageStack.value = _detailPageStack.value.dropLast(1)
                true
            }
            _explorePageStack.value.isNotEmpty() -> {
                _explorePageStack.value = _explorePageStack.value.dropLast(1)
                true
            }
            else -> false
        }
    }

    fun clearBrowseOverlays() {
        _detailPageStack.value = emptyList()
        _explorePageStack.value = emptyList()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        suggestionsJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _youtubeSearchState.value = YouTubeSearchUiState.Idle
            _searchSuggestions.value = YouTubeBrowseParser.SearchSuggestionsResult()
            _showSuggestions.value = false
            return
        }
        if (trimmed.length >= 2) {
            _showSuggestions.value = true
            suggestionsJob = viewModelScope.launch {
                delay(180L)
                val suggestions = runCatching {
                    youTubeApiService.fetchSearchSuggestions(trimmed)
                }.getOrDefault(YouTubeBrowseParser.SearchSuggestionsResult())
                _searchSuggestions.value = suggestions
            }
        } else {
            _showSuggestions.value = false
        }
        searchJob = viewModelScope.launch {
            delay(360L)
            executeYouTubeSearch(trimmed)
        }
    }

    fun submitSearch(query: String = _searchQuery.value) {
        _searchQuery.value = query
        searchJob?.cancel()
        suggestionsJob?.cancel()
        _showSuggestions.value = false
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _youtubeSearchState.value = YouTubeSearchUiState.Idle
            return
        }
        viewModelScope.launch {
            preferencesRepository.addRecentSearch(trimmed)
        }
        searchJob = viewModelScope.launch {
            executeYouTubeSearch(trimmed)
        }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { preferencesRepository.removeRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { preferencesRepository.clearRecentSearches() }
    }

    private suspend fun executeYouTubeSearch(query: String) {
        _youtubeSearchState.value = YouTubeSearchUiState.Loading
        try {
            val result = coroutineScope {
                val s = async {
                    runCatching {
                        youTubeApiService.searchYouTubeMusicSongs(query, maxResults = 20)
                    }.getOrDefault(emptyList())
                }
                val v = async {
                    runCatching {
                        youTubeApiService.searchYouTubeMusicVideos(query, maxResults = 15)
                    }.getOrDefault(emptyList())
                }
                val p = async {
                    runCatching {
                        youTubeApiService.searchYouTubeMusicPlaylists(query, maxResults = 6)
                    }.getOrDefault(emptyList())
                }
                val al = async {
                    runCatching {
                        youTubeApiService.searchYouTubeMusicAlbums(query, maxResults = 10)
                    }.getOrDefault(emptyList())
                }
                val ar = async {
                    runCatching {
                        youTubeApiService.searchYouTubeMusicArtists(query, maxResults = 10)
                    }.getOrDefault(emptyList())
                }
                YouTubeSearchUiState.Success(
                    tracks = s.await().distinctBy { it.trackId },
                    playlists = p.await().distinctBy { it.playlistId },
                    videos = v.await().distinctBy { it.trackId },
                    albums = al.await().distinctBy { it.id },
                    artists = ar.await().distinctBy { it.id }
                )
            }
            val combinedTracks = (result.tracks + result.videos).distinctBy { it.trackId }
            if (combinedTracks.isNotEmpty() || result.playlists.isNotEmpty() || result.albums.isNotEmpty() || result.artists.isNotEmpty()) {
                playerManager.updateTrackLookup(combinedTracks.associateBy { it.trackId })
            }
            _youtubeSearchState.value = result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _youtubeSearchState.value = YouTubeSearchUiState.Error(
                message = e.localizedMessage ?: "Search failed on YouTube Music server. Tap Try Again."
            )
        }
    }

    fun playYouTubePlaylist(playlistId: String, playlistTitle: String) {
        viewModelScope.launch {
            _snackbarMessage.value = "Loading \"$playlistTitle\"…"
            val ytmResult = runCatching {
                youTubeApiService.fetchYouTubeMusicPlaylist(playlistId, maxResults = 500)
            }
            val result = if (ytmResult.isSuccess && ytmResult.getOrThrow().tracks.isNotEmpty()) {
                ytmResult
            } else {
                externalImporter.importFromInput(
                    "https://music.youtube.com/playlist?list=$playlistId",
                    ExternalPlatform.YOUTUBE
                )
            }
            if (result.isSuccess) {
                val fetched = result.getOrThrow()
                if (fetched.tracks.isNotEmpty()) {
                    playerManager.updateTrackLookup(fetched.tracks.associateBy { it.trackId })
                    playerManager.playTrack(fetched.tracks.first(), fetched.tracks)
                    _snackbarMessage.value = "Playing \"${fetched.title}\" (${fetched.tracks.size} tracks)"
                } else {
                    _snackbarMessage.value = "No playable tracks found in \"$playlistTitle\"."
                }
            } else {
                _snackbarMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Could not load playlist \"$playlistTitle\"."
            }
        }
    }

    fun importYouTubePlaylistPreview(
        preview: YouTubePlaylistPreview,
        onImported: (String) -> Unit = {}
    ) {
        if (!isSignedIn) {
            _snackbarMessage.value = "Sign in with Google from the menu to save YouTube Music playlists."
            return
        }
        viewModelScope.launch {
            _snackbarMessage.value = "Importing \"${preview.title}\"…"
            val ytmResult = runCatching {
                youTubeApiService.fetchYouTubeMusicPlaylist(preview.playlistId)
            }
            val fetchedResult = if (ytmResult.isSuccess && ytmResult.getOrThrow().tracks.isNotEmpty()) {
                ytmResult
            } else {
                externalImporter.importFromInput(
                    "https://music.youtube.com/playlist?list=${preview.playlistId}",
                    ExternalPlatform.YOUTUBE
                )
            }
            if (fetchedResult.isFailure) {
                _snackbarMessage.value = fetchedResult.exceptionOrNull()?.localizedMessage
                    ?: "Could not fetch YouTube Music playlist"
                return@launch
            }
            val fetched = fetchedResult.getOrThrow()
            val saved = syncRepository.importExternalPlaylist(currentUserId, fetched)
            if (saved.isSuccess) {
                playerManager.updateTrackLookup(fetched.tracks.associateBy { it.trackId })
                _snackbarMessage.value = "Saved \"${fetched.title}\" (${fetched.tracks.size} tracks)"
                onImported(saved.getOrThrow())
            } else {
                _snackbarMessage.value = saved.exceptionOrNull()?.localizedMessage
                    ?: "Failed to save playlist"
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
        playerManager.clearNotice()
    }

    fun showNotice(message: String) {
        _snackbarMessage.value = message
    }

    fun resetImportState() {
        _importPlaylistState.value = ImportPlaylistUiState.Idle
    }

    fun fetchExternalPlaylist(input: String, platform: ExternalPlatform) {
        _importPlaylistState.value = ImportPlaylistUiState.Loading
        viewModelScope.launch {
            val result = externalImporter.importFromInput(input, platform)
            _importPlaylistState.value = result.fold(
                onSuccess = { fetched -> ImportPlaylistUiState.Preview(fetched) },
                onFailure = { error ->
                    ImportPlaylistUiState.Error(
                        error.localizedMessage
                            ?: "Unable to fetch playlist. Confirm the link is valid and public."
                    )
                }
            )
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setGlassStyle(style: GlassStyle) {
        viewModelScope.launch { preferencesRepository.setGlassStyle(style) }
    }

    fun setAppFontStyle(style: AppFontStyle) {
        viewModelScope.launch { preferencesRepository.setAppFontStyle(style) }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDataSaver(enabled) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setCrossfadeSeconds(seconds) }
    }

    fun setAutomix(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutomix(enabled) }
    }

    fun setHaptics(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHaptics(enabled) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReduceMotion(enabled) }
    }

    fun setFullScreenMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setFullScreenMode(enabled) }
    }

    fun setTimedLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setTimedLyricsEnabled(enabled) }
    }

    fun setAllowPlainLyricsFallback(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAllowPlainLyricsFallback(enabled) }
    }

    fun enableAllLyricsProviders() {
        viewModelScope.launch { preferencesRepository.enableAllLyricsProviders() }
    }

    fun setLyricsRenderMode(mode: LyricsRenderMode) {
        viewModelScope.launch { preferencesRepository.setLyricsRenderMode(mode) }
    }

    fun setWordsInLatinLetters(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setWordsInLatinLetters(enabled) }
    }

    fun setSongVideoEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSongVideoEnabled(enabled) }
    }

    fun setCoverEffectMode(mode: CoverEffectMode) {
        viewModelScope.launch { preferencesRepository.setCoverEffectMode(mode) }
    }

    fun setArtistAndAlbumArtEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setArtistAndAlbumArtEnabled(enabled) }
    }

    fun setWordsOnCoverEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setWordsOnCoverEnabled(enabled) }
    }

    fun setAmbientLightEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAmbientLightEnabled(enabled) }
    }

    fun toggleLyricsProvider(providerId: String, enabled: Boolean) {
        val updated = settings.value.enabledLyricsProviderIds.toMutableSet()
        if (enabled) updated.add(providerId) else updated.remove(providerId)
        viewModelScope.launch { preferencesRepository.setLyricsProviders(updated) }
    }

    fun checkYouTubeMusicServer() {
        viewModelScope.launch {
            val status = playerManager.checkYouTubeMusicServer()
            _snackbarMessage.value = status.detail
        }
    }

    fun addMusicFolder(uri: String) {
        val updated = (settings.value.musicFolderUris + uri).distinct()
        viewModelScope.launch {
            preferencesRepository.setMusicFolderUris(updated)
            _snackbarMessage.value = "Scanning selected folder…"
        }
    }

    fun removeMusicFolder(uri: String) {
        val updated = settings.value.musicFolderUris.filterNot { it == uri }
        viewModelScope.launch { preferencesRepository.setMusicFolderUris(updated) }
    }

    fun setLyricsFolder(uri: String?) {
        viewModelScope.launch {
            preferencesRepository.setLyricsFolderUri(uri)
            if (!uri.isNullOrBlank()) {
                _snackbarMessage.value = "Linked local .lrc lyrics folder"
            }
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val saved = SonoraEqualizerEngine.setEnabled(enabled)
        viewModelScope.launch { preferencesRepository.saveEqualizerConfig(saved) }
    }

    fun selectEqualizerPreset(preset: EqPreset) {
        val saved = SonoraEqualizerEngine.selectPreset(preset)
        viewModelScope.launch { preferencesRepository.saveEqualizerConfig(saved) }
    }

    fun updateEqualizerBand(bandIndex: Int, levelDb: Float) {
        val saved = SonoraEqualizerEngine.updateBand(bandIndex, levelDb)
        viewModelScope.launch { preferencesRepository.saveEqualizerConfig(saved) }
    }

    fun clearListeningHistory() {
        viewModelScope.launch {
            listeningHistoryRepository.clearHistory()
            preferencesRepository.clearRecentSearches()
            _snackbarMessage.value = "Listening history cleared from this phone."
        }
    }

    fun exportPlaylistsToUri(uri: Uri) {
        viewModelScope.launch {
            val playlists = (playlistsState.value as? UiState.Success)?.data?.playlists ?: emptyList()
            val likedTracks = (likedTracksState.value as? UiState.Success)?.data ?: emptyList()
            val json = ListeningHistoryRepository.buildPlaylistExportJson(
                playlists = playlists,
                likedTracks = likedTracks,
                importedTracksMap = importedTracksState.value
            )
            runCatching {
                appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot open destination file.")
            }.onSuccess {
                _snackbarMessage.value = "Exported ${playlists.size} playlist(s) to JSON."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to export playlists."
            }
        }
    }

    fun importPlaylistsFromUri(uri: Uri) {
        if (!isSignedIn) {
            _snackbarMessage.value = "Sign in with Google from Account settings to import playlists."
            return
        }
        viewModelScope.launch {
            val parsed = runCatching {
                val raw = appContext.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: ""
                ListeningHistoryRepository.parseImportedPlaylistJson(raw)
            }
            if (parsed.isFailure) {
                _snackbarMessage.value = "Could not read Sonora playlist export JSON."
                return@launch
            }
            val items = parsed.getOrThrow()
            if (items.isEmpty()) {
                _snackbarMessage.value = "No playlists found in selected file."
                return@launch
            }
            var savedCount = 0
            items.forEach { fetched ->
                val res = syncRepository.importExternalPlaylist(currentUserId, fetched)
                if (res.isSuccess) {
                    savedCount++
                    playerManager.updateTrackLookup(fetched.tracks.associateBy { it.trackId })
                }
            }
            _snackbarMessage.value = if (savedCount > 0) {
                "Imported $savedCount playlist(s) from backup."
            } else {
                "Could not import playlists from file."
            }
        }
    }

    fun confirmImportPlaylist(playImmediately: Boolean = false, onImported: (String) -> Unit = {}) {
        if (!isSignedIn) {
            _importPlaylistState.value = ImportPlaylistUiState.Error(
                "Sign in from the top-right Settings menu to save imported playlists."
            )
            return
        }
        val preview = (_importPlaylistState.value as? ImportPlaylistUiState.Preview)?.fetched ?: return
        _importPlaylistState.value = ImportPlaylistUiState.Loading
        viewModelScope.launch {
            val result = syncRepository.importExternalPlaylist(currentUserId, preview)
            if (result.isSuccess) {
                val playlistId = result.getOrThrow()
                playerManager.updateTrackLookup(preview.tracks.associateBy { it.trackId })
                _importPlaylistState.value = ImportPlaylistUiState.Idle
                _snackbarMessage.value =
                    "Imported \"${preview.title}\" (${preview.tracks.size} tracks)"
                onImported(playlistId)
                if (playImmediately && preview.tracks.isNotEmpty()) {
                    playTrack(preview.tracks.first(), preview.tracks)
                }
            } else {
                _importPlaylistState.value = ImportPlaylistUiState.Error(
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to save imported playlist"
                )
            }
        }
    }

    fun playTrack(track: ImportedTrack, queue: List<ImportedTrack>) {
        playerManager.playTrack(track, queue)
    }

    fun retryTrack(track: ImportedTrack) {
        playerManager.retryTrack(track)
    }

    fun playPlaylist(playlist: SyncedPlaylist, startTrack: ImportedTrack? = null) {
        val importedMap = importedTracksState.value
        val tracks = playlist.trackIds.mapNotNull { id ->
            importedMap[id]
        }
        if (tracks.isEmpty()) {
            _snackbarMessage.value = "Add YouTube Music tracks to \"${playlist.title}\" to start listening."
            return
        }
        val initial = startTrack ?: tracks.first()
        playTrack(initial, tracks)
    }

    fun togglePlayPause() = playerManager.togglePlayPause()
    fun seekTo(positionMs: Long) = playerManager.seekTo(positionMs)
    fun skipNext() = playerManager.skipNext()
    fun skipPrevious() = playerManager.skipPrevious()
    fun toggleShuffle() = playerManager.toggleShuffle()
    fun cycleRepeatMode() = playerManager.cycleRepeatMode()
    fun cyclePlaybackSpeed() = playerManager.cyclePlaybackSpeed()
    fun playFromQueue(track: ImportedTrack) = playerManager.playFromQueue(track)
    fun playNextInQueue(track: ImportedTrack) {
        playerManager.playNextInQueue(track)
        _snackbarMessage.value = "Playing \"${track.title}\" next"
    }
    fun addToQueue(track: ImportedTrack) {
        playerManager.addToQueue(track)
        _snackbarMessage.value = "Added \"${track.title}\" to queue"
    }
    fun startTrackRadio(track: ImportedTrack) {
        val videoId = track.trackId.removePrefix("yt_").takeIf { it.length == 11 }
        if (videoId == null) {
            playTrack(track, listOf(track))
            _snackbarMessage.value = "Playing \"${track.title}\""
            return
        }
        viewModelScope.launch {
            _snackbarMessage.value = "Starting radio for \"${track.title}\"…"
            val radioTracks = runCatching {
                youTubeApiService.fetchUpNextRadio(videoId, maxResults = 40)
            }.getOrDefault(emptyList())
            val queue = (listOf(track) + radioTracks).distinctBy { it.trackId }
            playerManager.updateTrackLookup(queue.associateBy { it.trackId })
            playerManager.playTrack(track, queue)
        }
    }
    fun moveUpNextTrackUp(trackId: String) = playerManager.moveUpNextTrackUp(trackId)
    fun removeFromQueue(trackId: String) = playerManager.removeFromQueue(trackId)
    fun bindVideoTextureView(textureView: TextureView?) = playerManager.bindVideoTextureView(textureView)
    fun setSleepTimerMinutes(minutes: Int) = playerManager.setSleepTimerMinutes(minutes)
    fun setSleepTimerAfterSong() = playerManager.setSleepTimerAfterSong()
    fun cancelSleepTimer() = playerManager.cancelSleepTimer()

    fun createPlaylist(
        title: String,
        description: String,
        coverKey: String,
        initialTrack: ImportedTrack? = null
    ) {
        if (!isSignedIn) {
            _snackbarMessage.value = "Sign in with Google from Settings to create playlists."
            return
        }
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            _snackbarMessage.value = "Please enter a playlist name."
            return
        }
        viewModelScope.launch {
            val result = syncRepository.createPlaylist(
                userId = currentUserId,
                title = trimmedTitle,
                description = description.trim(),
                coverKey = coverKey,
                initialTrack = initialTrack
            )
            _snackbarMessage.value = if (result.isSuccess) {
                "Created \"$trimmedTitle\""
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to create playlist"
            }
        }
    }

    fun renamePlaylist(playlistId: String, newTitle: String, newDescription: String) {
        val trimmedTitle = newTitle.trim()
        if (trimmedTitle.isEmpty()) {
            _snackbarMessage.value = "Playlist name cannot be empty."
            return
        }
        viewModelScope.launch {
            val result = syncRepository.renamePlaylist(
                userId = currentUserId,
                playlistId = playlistId,
                title = trimmedTitle,
                description = newDescription.trim()
            )
            _snackbarMessage.value = if (result.isSuccess) {
                "Updated playlist details"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update playlist"
            }
        }
    }

    fun addTrackToPlaylist(playlist: SyncedPlaylist, track: ImportedTrack) {
        if (!isSignedIn) {
            _snackbarMessage.value = "Sign in with Google from the menu to add tracks to playlists."
            return
        }
        if (playlist.trackIds.contains(track.trackId)) {
            _snackbarMessage.value = "\"${track.title}\" is already in ${playlist.title}"
            return
        }
        if (playlist.trackIds.size >= 100) {
            _snackbarMessage.value = "Playlist reached the 100-track limit"
            return
        }
        val updated = playlist.trackIds + track.trackId
        viewModelScope.launch {
            val result = syncRepository.addTrackToPlaylist(currentUserId, playlist.id, updated, track)
            _snackbarMessage.value = if (result.isSuccess) {
                playerManager.updateTrackLookup(mapOf(track.trackId to track))
                "Added \"${track.title}\" to ${playlist.title}"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to add track"
            }
        }
    }

    fun removeTrackFromPlaylist(playlist: SyncedPlaylist, trackId: String) {
        val updated = playlist.trackIds.filterNot { it == trackId }
        viewModelScope.launch {
            val result = syncRepository.updatePlaylistTracks(currentUserId, playlist.id, updated)
            if (result.isFailure) {
                _snackbarMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to remove track"
            }
        }
    }

    fun moveTrackUpInPlaylist(playlist: SyncedPlaylist, index: Int) {
        if (index <= 0 || index >= playlist.trackIds.size) return
        val mutable = playlist.trackIds.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(index - 1, item)
        viewModelScope.launch {
            syncRepository.updatePlaylistTracks(currentUserId, playlist.id, mutable)
        }
    }

    fun deletePlaylist(playlist: SyncedPlaylist) {
        viewModelScope.launch {
            val result = syncRepository.deletePlaylist(currentUserId, playlist.id)
            _snackbarMessage.value = if (result.isSuccess) {
                "Deleted \"${playlist.title}\""
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to delete playlist"
            }
        }
    }

    fun toggleLikeTrack(track: ImportedTrack) {
        if (!isSignedIn) {
            _snackbarMessage.value = "Sign in with Google from Settings to save favorites."
            return
        }
        val currentLikes = (likedTracksState.value as? UiState.Success)?.data ?: emptyList()
        val isLiked = currentLikes.any { it.trackId == track.trackId }
        viewModelScope.launch {
            val result = syncRepository.toggleLikeTrack(currentUserId, track, isLiked)
            if (result.isFailure) {
                _snackbarMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to update favorite"
            }
        }
    }

    fun playExternalAudioUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                LocalMediaScanner.resolveSingleAudioTrack(appContext, uri)
            }.onSuccess { track ->
                playerManager.playTrack(track, listOf(track))
            }.onFailure {
                _snackbarMessage.value = "Could not open audio file."
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerManager.release()
    }

    companion object {
        val DISCOVER_GENRES = listOf(
            "Trending",
            "Electronic",
            "Pop",
            "Lo-Fi",
            "Hip-Hop",
            "Indie",
            "Rock",
            "Ambient"
        )
        private const val TAG = "SonoraViewModel"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
