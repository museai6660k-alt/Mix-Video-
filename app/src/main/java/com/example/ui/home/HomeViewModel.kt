package com.example.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.model.VideoItem
import com.example.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

import com.example.data.model.VideoFolder

enum class SortOption(val label: String) {
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    NAME_ASC("Name (A to Z)"),
    DURATION_DESC("Longest"),
    SIZE_DESC("Largest")
}

enum class VideoCategory(val label: String) {
    ALL("All Videos"),
    HDR("4K & HDR"),
    FAVORITES("Favorites"),
    RECENT("Recently Played")
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MediaRepository(application)
    private val prefs = application.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)

    private val _rawVideos = MutableStateFlow<List<VideoItem>>(
        com.example.data.repository.AutoMediaScanner.videos.value ?: emptyList()
    )
    val rawVideos: StateFlow<List<VideoItem>> = _rawVideos.asStateFlow()

    private val _selectedFolder = MutableStateFlow<VideoFolder?>(null)
    val selectedFolder: StateFlow<VideoFolder?> = _selectedFolder.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.DATE_DESC)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _selectedCategory = MutableStateFlow(VideoCategory.ALL)
    val selectedCategory: StateFlow<VideoCategory> = _selectedCategory.asStateFlow()

    // List View by default (false = List View, true = Grid View); loads persisted user preference
    private val _isGridLayout = MutableStateFlow(prefs.getBoolean(KEY_IS_GRID_LAYOUT, false))
    val isGridLayout: StateFlow<Boolean> = _isGridLayout.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val refreshInProgress = AtomicBoolean(false)

    val history: StateFlow<List<PlaybackHistoryEntity>> = repository.historyFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val favoriteUris: StateFlow<List<String>> = repository.favoriteUrisFlow.stateIn(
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

    // Dynamic video folders computed from scanned device videos
    val videoFolders: StateFlow<List<VideoFolder>> = combine(_rawVideos, _searchQuery) { videos, query ->
        val folderMap = linkedMapOf<String, MutableList<VideoItem>>()
        for (v in videos) {
            val name = if (v.bucketName.isNotBlank()) v.bucketName else "Internal Storage"
            folderMap.getOrPut(name) { mutableListOf() }.add(v)
        }

        val folders = folderMap.map { (name, vList) ->
            val latest = vList.maxByOrNull { it.dateAdded }
            val totalSize = vList.sumOf { it.sizeBytes }
            val rawPath = latest?.path.orEmpty()
            val slashIdx = rawPath.lastIndexOf('/')
            val parentPath = if (slashIdx > 0) rawPath.substring(0, slashIdx) else ""
            VideoFolder(
                id = latest?.bucketId?.ifBlank { name } ?: name,
                name = name,
                path = parentPath,
                videoCount = vList.size,
                totalSizeBytes = totalSize,
                latestVideo = latest
            )
        }.sortedByDescending { it.videoCount }

        if (query.isNotBlank()) {
            folders.filter { folder ->
                com.example.speech.MediaSearchMatcher.matchesQuery(folder.name, query) ||
                    folder.latestVideo?.let {
                        com.example.speech.MediaSearchMatcher.matchesAnyField(query, it.title, it.displayName)
                    } == true
            }
        } else {
            folders
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // History items isolated for the currently selected folder
    val folderHistory: StateFlow<List<PlaybackHistoryEntity>> = combine(history, _rawVideos, _selectedFolder) { hist, videos, folder ->
        if (folder == null) {
            hist
        } else {
            val folderUris = videos.filter { it.bucketName == folder.name || (it.bucketName.isBlank() && folder.name == "Internal Storage") }
                .map { it.uri }
                .toSet()
            hist.filter { folderUris.contains(it.uri) }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Scoped to selected folder when browsing inside a folder
    private val _folderFilteredVideos = combine(_rawVideos, _selectedFolder) { videos, folder ->
        if (folder != null) {
            videos.filter { it.bucketName == folder.name || (it.bucketName.isBlank() && folder.name == "Internal Storage") }
        } else {
            videos
        }
    }

    // Filtered & sorted videos stream
    val displayedVideos: StateFlow<List<VideoItem>> = combine(
        combine(_folderFilteredVideos, _searchQuery, _sortOption, _selectedCategory) { videos, query, sort, category ->
            arrayOf(videos, query, sort, category)
        },
        favoriteUriSet,
        history
    ) { base, favorites, hist ->
        @Suppress("UNCHECKED_CAST")
        val videos = base[0] as List<VideoItem>
        val query = base[1] as String
        val sort = base[2] as SortOption
        val category = base[3] as VideoCategory

        var list = when (category) {
            VideoCategory.ALL -> videos
            VideoCategory.HDR -> videos.filter { it.isHdr }
            VideoCategory.FAVORITES -> videos.filter { it.uri in favorites }
            VideoCategory.RECENT -> {
                val historyOrder = HashMap<String, Int>(hist.size)
                for (i in hist.indices) {
                    historyOrder[hist[i].uri] = i
                }
                videos
                    .filter { it.uri in historyOrder }
                    .sortedBy { historyOrder[it.uri] ?: Int.MAX_VALUE }
            }
        }

        // Search query filter (supports Bangla Unicode NFC, English, and _, -, . separators)
        if (query.isNotBlank()) {
            list = list.filter {
                com.example.speech.MediaSearchMatcher.matchesAnyField(
                    query,
                    it.title,
                    it.displayName,
                    it.bucketName
                )
            }
        }

        // Sorting (preserve most-recent-first order for Recently Played)
        if (category == VideoCategory.RECENT) {
            list
        } else {
            when (sort) {
                SortOption.DATE_DESC -> list.sortedByDescending { it.dateAdded }
                SortOption.DATE_ASC -> list.sortedBy { it.dateAdded }
                SortOption.NAME_ASC -> list.sortedBy { it.title.lowercase() }
                SortOption.DURATION_DESC -> list.sortedByDescending { it.durationMs }
                SortOption.SIZE_DESC -> list.sortedByDescending { it.sizeBytes }
            }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectFolder(folder: VideoFolder?) {
        _selectedFolder.value = folder
    }

    init {
        viewModelScope.launch {
            com.example.data.repository.AutoMediaScanner.videos.collect { updated ->
                if (updated != null && updated !== _rawVideos.value && updated != _rawVideos.value) {
                    _rawVideos.value = updated
                    syncSelectedFolder(updated)
                }
            }
        }
        loadVideos()
    }

    private suspend fun syncSelectedFolder(videos: List<VideoItem>) {
        val current = _selectedFolder.value ?: return
        val updated = withContext(Dispatchers.Default) {
            val matchingVideos = videos.filter {
                it.bucketName == current.name || (it.bucketName.isBlank() && current.name == "Internal Storage")
            }
            val sorted = matchingVideos.sortedByDescending { it.dateAdded }
            val latest = sorted.firstOrNull()
            val totalSize = matchingVideos.sumOf { it.sizeBytes }
            val parentPath = latest?.path?.let { java.io.File(it).parent ?: "" } ?: current.path
            current.copy(
                path = parentPath,
                videoCount = matchingVideos.size,
                totalSizeBytes = totalSize,
                latestVideo = latest
            )
        }
        if (_selectedFolder.value?.name == current.name) {
            _selectedFolder.value = updated
        }
    }

    fun loadVideos(forceRefresh: Boolean = false) {
        if (forceRefresh && !refreshInProgress.compareAndSet(false, true)) return
        viewModelScope.launch {
            val showFullScreenLoading = _rawVideos.value.isEmpty()
            if (showFullScreenLoading) {
                _isLoading.value = true
            }
            try {
                val scanned = repository.scanLocalVideos(forceRefresh)
                if (forceRefresh) {
                    repository.reconcileHistoryMetadata(scanned)
                }
                _rawVideos.value = scanned
                syncSelectedFolder(scanned)
                com.example.data.repository.AutoMediaScanner.publishVideos(scanned)
            } finally {
                _isLoading.value = false
                if (forceRefresh) {
                    refreshInProgress.set(false)
                }
            }
        }
    }

    fun refreshVideos() {
        if (!refreshInProgress.compareAndSet(false, true)) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                com.example.util.ThumbnailManager.invalidateForRefresh()
                MediaRepository.invalidateCache()
                val scanned = repository.scanLocalVideos(forceRefresh = true)
                repository.reconcileHistoryMetadata(scanned)
                _rawVideos.value = scanned
                syncSelectedFolder(scanned)
                com.example.data.repository.AutoMediaScanner.publishVideos(scanned)
            } finally {
                _isRefreshing.value = false
                refreshInProgress.set(false)
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun setCategory(category: VideoCategory) {
        _selectedCategory.value = category
    }

    fun toggleLayout() {
        val next = !_isGridLayout.value
        _isGridLayout.value = next
        prefs.edit().putBoolean(KEY_IS_GRID_LAYOUT, next).apply()
    }

    fun setLayoutPreference(isGrid: Boolean) {
        _isGridLayout.value = isGrid
        prefs.edit().putBoolean(KEY_IS_GRID_LAYOUT, isGrid).apply()
    }

    fun toggleFavorite(video: VideoItem) {
        viewModelScope.launch {
            repository.toggleFavorite(video.uri, "video", video.title)
        }
    }

    fun deleteVideo(
        video: VideoItem,
        onRequiresConsent: (android.content.IntentSender) -> Unit,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val result = repository.deleteMediaFile(video.uri, video.path)) {
                is com.example.data.repository.DeletionResult.Success -> {
                    loadVideos(forceRefresh = true)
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
            repository.cleanupDbAfterDelete(uri)
            loadVideos(forceRefresh = true)
        }
    }

    fun addFavoritesBulk(videos: List<VideoItem>) {
        viewModelScope.launch {
            val entries = videos.map { Triple(it.uri, "video", it.title) }
            repository.addFavoritesBulk(entries)
        }
    }

    fun deleteVideosBulk(
        videos: List<VideoItem>,
        onRequiresConsent: (android.content.IntentSender, List<String>) -> Unit,
        onComplete: (Int, List<String>) -> Unit
    ) {
        viewModelScope.launch {
            val entries = videos.map { it.uri to it.path.takeIf { p -> p.isNotBlank() } }
            when (val result = repository.deleteMediaFilesBulk(entries)) {
                is com.example.data.repository.BulkDeletionResult.Success -> {
                    loadVideos(forceRefresh = true)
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
            repository.cleanupDbAfterBulkDelete(uris)
            loadVideos(forceRefresh = true)
        }
    }

    private suspend fun applyOptimisticVideoRename(
        oldUri: String,
        result: com.example.data.repository.RenameResult.Success
    ) {
        val updatedList = _rawVideos.value.map { item ->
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
        _rawVideos.value = updatedList
        syncSelectedFolder(updatedList)
        com.example.data.repository.AutoMediaScanner.publishVideos(updatedList)
    }

    fun renameVideo(
        video: VideoItem,
        newBaseName: String,
        onRequiresConsent: (com.example.data.repository.RenameResult.RequiresConsent) -> Unit,
        onComplete: (com.example.data.repository.RenameResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.renameMediaFile(
                uriString = video.uri,
                path = video.path.takeIf { it.isNotBlank() },
                currentFileName = video.displayName.ifBlank { video.title },
                newBaseName = newBaseName,
                isVideo = true,
                mediaId = video.id
            )
            when (result) {
                is com.example.data.repository.RenameResult.Success -> {
                    applyOptimisticVideoRename(video.uri, result)
                    MediaRepository.invalidateCache()
                    val scanned = repository.scanLocalVideos(forceRefresh = true)
                    repository.reconcileHistoryMetadata(scanned)
                    _rawVideos.value = scanned
                    syncSelectedFolder(scanned)
                    com.example.data.repository.AutoMediaScanner.publishVideos(scanned)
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
                applyOptimisticVideoRename(pending.targetUri, result)
                MediaRepository.invalidateCache()
                val scanned = repository.scanLocalVideos(forceRefresh = true)
                repository.reconcileHistoryMetadata(scanned)
                _rawVideos.value = scanned
                syncSelectedFolder(scanned)
                com.example.data.repository.AutoMediaScanner.publishVideos(scanned)
            }
            onComplete(result)
        }
    }

    companion object {
        const val PREFS_NAME = "mix_player_prefs"
        const val KEY_IS_GRID_LAYOUT = "key_home_is_grid_layout"
    }
}
