package com.example.ui.audio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlayerManager
import com.example.data.model.AudioItem
import com.example.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

enum class AudioTab {
    ALL_SONGS,
    PLAYLISTS,
    FAVORITES
}

class AudioViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MediaRepository(application)
    private val playerManager = AudioPlayerManager.apply { init(application) }

    private val _rawAudios = MutableStateFlow<List<AudioItem>>(
        com.example.data.repository.AutoMediaScanner.audios.value ?: emptyList()
    )
    val rawAudios: StateFlow<List<AudioItem>> = _rawAudios.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTab = MutableStateFlow(AudioTab.ALL_SONGS)
    val selectedTab: StateFlow<AudioTab> = _selectedTab.asStateFlow()

    val currentAudio: StateFlow<AudioItem?> = playerManager.currentAudio
    val isPlaying: StateFlow<Boolean> = playerManager.isPlaying
    val currentPositionMs: StateFlow<Long> = playerManager.currentPositionMs
    val durationMs: StateFlow<Long> = playerManager.durationMs
    val isShuffle: StateFlow<Boolean> = playerManager.isShuffle
    val isRepeat: StateFlow<Boolean> = playerManager.isRepeat
    val lastPlaybackError: StateFlow<String?> = playerManager.lastPlaybackError
    val activeDecoderMode = playerManager.activeDecoderMode

    fun clearPlaybackError() {
        playerManager.clearPlaybackError()
    }

    private val _isLoading = MutableStateFlow(_rawAudios.value.isEmpty())
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _hasCompletedInitialScan = MutableStateFlow(_rawAudios.value.isNotEmpty())
    val hasCompletedInitialScan: StateFlow<Boolean> = _hasCompletedInitialScan.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val refreshInProgress = AtomicBoolean(false)

    val favoriteUris = repository.favoriteUrisFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val favoriteUriSet: StateFlow<Set<String>> = repository.favoriteUrisFlow
        .map { it.toSet() }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptySet()
        )

    val playlists = repository.playlistsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val displayedAudios: StateFlow<List<AudioItem>> = combine(
        _rawAudios,
        _searchQuery,
        _selectedTab,
        favoriteUriSet
    ) { audios, query, tab, favs ->
        var list = audios
        if (tab == AudioTab.FAVORITES) {
            list = list.filter { it.uri in favs }
        }
        if (query.isNotBlank()) {
            list = list.filter {
                com.example.speech.MediaSearchMatcher.matchesAnyField(
                    query,
                    it.title,
                    it.artist,
                    it.album
                )
            }
        }
        list
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, _rawAudios.value)

    init {
        viewModelScope.launch {
            com.example.data.repository.AutoMediaScanner.audios.collect { updated ->
                if (updated != null && updated !== _rawAudios.value && updated != _rawAudios.value) {
                    _rawAudios.value = updated
                    _hasCompletedInitialScan.value = true
                    if (updated.isNotEmpty() && playerManager.playlist.value.isEmpty()) {
                        playerManager.setPlaylist(updated)
                    }
                }
            }
        }
        loadAudios()
    }

    fun loadAudios(forceRefresh: Boolean = false) {
        if (forceRefresh && !refreshInProgress.compareAndSet(false, true)) return
        viewModelScope.launch {
            val showFullScreenLoading = _rawAudios.value.isEmpty()
            if (showFullScreenLoading) {
                _isLoading.value = true
            }
            try {
                val scanned = repository.scanLocalAudios(forceRefresh)
                _rawAudios.value = scanned
                com.example.data.repository.AutoMediaScanner.publishAudios(scanned)
                playerManager.syncLibraryWithoutInterruptingPlayback(scanned)
            } finally {
                _hasCompletedInitialScan.value = true
                _isLoading.value = false
                if (forceRefresh) {
                    refreshInProgress.set(false)
                }
            }
        }
    }

    fun refreshAudios() {
        if (!refreshInProgress.compareAndSet(false, true)) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                com.example.audio.AudioArtworkLoader.invalidateForRefresh()
                MediaRepository.invalidateAudioCache()
                val scanned = repository.scanLocalAudios(forceRefresh = true)
                _rawAudios.value = scanned
                com.example.data.repository.AutoMediaScanner.publishAudios(scanned)
                playerManager.syncLibraryWithoutInterruptingPlayback(scanned)
            } finally {
                _hasCompletedInitialScan.value = true
                _isRefreshing.value = false
                refreshInProgress.set(false)
            }
        }
    }

    fun playAudio(audio: AudioItem) {
        playerManager.playAudio(audio, displayedAudios.value)
    }

    fun playAudioInQueue(audio: AudioItem, queue: List<AudioItem>) {
        playerManager.playAudio(audio, queue.ifEmpty { listOf(audio) })
    }

    fun play() {
        playerManager.play()
    }

    fun pause() {
        playerManager.pause()
    }

    fun togglePlayPause() {
        playerManager.togglePlayPause()
    }

    fun stopAndClose() {
        playerManager.stop()
    }

    fun seekTo(positionMs: Long) {
        playerManager.seekTo(positionMs)
    }

    fun playNext() {
        playerManager.playNext()
    }

    fun playPrevious() {
        playerManager.playPrevious()
    }

    fun toggleShuffle() {
        playerManager.toggleShuffle()
    }

    fun toggleRepeat() {
        playerManager.toggleRepeat()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedTab(tab: AudioTab) {
        _selectedTab.value = tab
    }

    fun toggleFavorite(audio: AudioItem) {
        viewModelScope.launch {
            repository.toggleFavorite(audio.uri, "audio", audio.title)
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            repository.createPlaylist(name)
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(id)
        }
    }

    fun addToPlaylist(playlistId: Long, audio: AudioItem) {
        viewModelScope.launch {
            repository.addToPlaylist(playlistId, audio)
        }
    }

    fun playPlaylist(playlistId: Long, onEmpty: () -> Unit) {
        viewModelScope.launch {
            val items = repository.getPlaylistItems(playlistId).first()
            val byUri = _rawAudios.value.associateBy { it.uri }
            val matched = items.mapNotNull { byUri[it.uri] }
            if (matched.isNotEmpty()) {
                playerManager.playAudio(matched.first(), matched)
            } else {
                onEmpty()
            }
        }
    }

    fun deleteAudio(
        audio: AudioItem,
        onRequiresConsent: (android.content.IntentSender) -> Unit,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val result = repository.deleteMediaFile(audio.uri, null)) {
                is com.example.data.repository.DeletionResult.Success -> {
                    if (currentAudio.value?.uri == audio.uri) {
                        pause()
                    }
                    loadAudios(forceRefresh = true)
                    onComplete(true)
                }
                is com.example.data.repository.DeletionResult.RequiresConsent -> {
                    onRequiresConsent(result.intentSender)
                }
                is com.example.data.repository.DeletionResult.Failure -> {
                    onComplete(false)
                }
            }
        }
    }

    fun onDeletionConsentGranted(uri: String) {
        viewModelScope.launch {
            if (currentAudio.value?.uri == uri) {
                pause()
            }
            repository.cleanupDbAfterDelete(uri)
            loadAudios(forceRefresh = true)
        }
    }

    fun getPlaylistItemsFlow(playlistId: Long) = repository.getPlaylistItems(playlistId)

    fun addFavoritesBulk(audios: List<AudioItem>) {
        viewModelScope.launch {
            val entries = audios.map { Triple(it.uri, "audio", it.title) }
            repository.addFavoritesBulk(entries)
        }
    }

    fun deleteAudiosBulk(
        audios: List<AudioItem>,
        onRequiresConsent: (android.content.IntentSender, List<String>) -> Unit,
        onComplete: (Int, List<String>) -> Unit
    ) {
        viewModelScope.launch {
            val activeUri = currentAudio.value?.uri
            if (activeUri != null && audios.any { it.uri == activeUri }) {
                pause()
            }
            val entries = audios.map { it.uri to null }
            when (val result = repository.deleteMediaFilesBulk(entries)) {
                is com.example.data.repository.BulkDeletionResult.Success -> {
                    loadAudios(forceRefresh = true)
                    onComplete(result.deletedCount, result.failures)
                }
                is com.example.data.repository.BulkDeletionResult.RequiresConsent -> {
                    onRequiresConsent(result.intentSender, result.targetUris)
                }
            }
        }
    }

    fun onBulkDeletionConsentGranted(uris: List<String>) {
        viewModelScope.launch {
            val activeUri = currentAudio.value?.uri
            if (activeUri != null && activeUri in uris) {
                pause()
            }
            repository.cleanupDbAfterBulkDelete(uris)
            loadAudios(forceRefresh = true)
        }
    }

    private fun applyOptimisticAudioRename(
        oldUri: String,
        result: com.example.data.repository.RenameResult.Success
    ) {
        val currentList = _rawAudios.value
        val updatedList = currentList.map { item ->
            if (item.uri == oldUri) {
                val updatedPath = if (item.path.isNotBlank()) {
                    val parent = java.io.File(item.path).parent
                    if (!parent.isNullOrBlank()) java.io.File(parent, result.newDisplayName).absolutePath else item.path
                } else {
                    item.path
                }
                item.copy(
                    uri = result.newUri,
                    title = result.newTitle,
                    displayName = result.newDisplayName,
                    path = updatedPath
                )
            } else {
                item
            }
        }
        _rawAudios.value = updatedList
        com.example.data.repository.AutoMediaScanner.publishAudios(updatedList)
        val matchedUpdatedPath = updatedList.firstOrNull { it.uri == result.newUri }?.path
        playerManager.notifyTrackRenamed(
            oldUri = oldUri,
            newUri = result.newUri,
            newTitle = result.newTitle,
            newDisplayName = result.newDisplayName,
            newPath = matchedUpdatedPath
        )
    }

    suspend fun resolveAudioFileName(audio: AudioItem): String =
        repository.resolveCurrentFileNameWithExt(
            uriString = audio.uri,
            fallbackTitle = audio.displayName.ifBlank { audio.title },
            path = audio.path.takeIf { it.isNotBlank() }
        )

    fun renameAudio(
        audio: AudioItem,
        newBaseName: String,
        onRequiresConsent: (com.example.data.repository.RenameResult.RequiresConsent) -> Unit,
        onComplete: (com.example.data.repository.RenameResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.renameMediaFile(
                uriString = audio.uri,
                path = audio.path.takeIf { it.isNotBlank() },
                currentFileName = audio.displayName.ifBlank { audio.title },
                newBaseName = newBaseName,
                isVideo = false,
                mediaId = audio.id
            )
            when (result) {
                is com.example.data.repository.RenameResult.Success -> {
                    applyOptimisticAudioRename(audio.uri, result)
                    MediaRepository.invalidateAudioCache()
                    val rescanned = repository.scanLocalAudios(forceRefresh = true)
                    _rawAudios.value = rescanned
                    com.example.data.repository.AutoMediaScanner.publishAudios(rescanned)
                    playerManager.syncLibraryWithoutInterruptingPlayback(rescanned)
                    onComplete(result)
                }
                is com.example.data.repository.RenameResult.RequiresConsent -> {
                    onRequiresConsent(result)
                }
                is com.example.data.repository.RenameResult.Failure -> {
                    onComplete(result)
                }
            }
        }
    }

    fun onRenameConsentGranted(
        pending: com.example.data.repository.RenameResult.RequiresConsent,
        onComplete: (com.example.data.repository.RenameResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.applyRenameAfterConsent(
                uriString = pending.targetUri,
                newDisplayName = pending.newDisplayName,
                newTitle = pending.newTitle
            )
            if (result is com.example.data.repository.RenameResult.Success) {
                applyOptimisticAudioRename(pending.targetUri, result)
                MediaRepository.invalidateAudioCache()
                val rescanned = repository.scanLocalAudios(forceRefresh = true)
                _rawAudios.value = rescanned
                com.example.data.repository.AutoMediaScanner.publishAudios(rescanned)
                playerManager.syncLibraryWithoutInterruptingPlayback(rescanned)
            }
            onComplete(result)
        }
    }
}
