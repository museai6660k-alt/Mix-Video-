package com.example.data.repository

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.data.local.AppDatabase
import com.example.data.local.FavoriteEntity
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.model.AudioItem
import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class MediaSyncResult<T>(
    val items: List<T>,
    val changed: Boolean
)

class MediaRepository(private val context: Context) {
    private val mediaDao = AppDatabase.getDatabase(context).mediaDao()
    private val renamePrefs by lazy {
        context.applicationContext.getSharedPreferences(RENAMED_PREFS_NAME, Context.MODE_PRIVATE)
    }

    companion object {
        private const val RENAMED_PREFS_NAME = "mix_renamed_media_titles"
        private const val SQLITE_BATCH_SIZE = 400
        private const val INCREMENTAL_OVERLAP_SEC = 2L

        private val videoMutex = Mutex()
        private val audioMutex = Mutex()

        @Volatile
        private var cachedVideos: List<VideoItem>? = null
        private var cachedVideosById: LinkedHashMap<Long, VideoItem> = linkedMapOf()
        @Volatile
        private var lastVideoScanTime: Long = 0L
        private var lastVideoSyncSec: Long = 0L
        private var lastVideoStoreVersion: String? = null
        private var lastVideoGeneration: Long = -1L
        private var lastVideoLockedUris: Set<String> = emptySet()
        private var lastVideoVaultCount: Int = -1

        @Volatile
        private var cachedAudios: List<AudioItem>? = null
        private var cachedAudiosById: LinkedHashMap<Long, AudioItem> = linkedMapOf()
        @Volatile
        private var lastAudioScanTime: Long = 0L
        private var lastAudioSyncSec: Long = 0L
        private var lastAudioStoreVersion: String? = null
        private var lastAudioGeneration: Long = -1L
        private var lastAudioLockedUris: Set<String> = emptySet()

        fun invalidateCache() {
            cachedVideos = null
            cachedVideosById = linkedMapOf()
            lastVideoScanTime = 0L
            lastVideoSyncSec = 0L
            lastVideoStoreVersion = null
            lastVideoGeneration = -1L
            lastVideoLockedUris = emptySet()
            lastVideoVaultCount = -1

            cachedAudios = null
            cachedAudiosById = linkedMapOf()
            lastAudioScanTime = 0L
            lastAudioSyncSec = 0L
            lastAudioStoreVersion = null
            lastAudioGeneration = -1L
            lastAudioLockedUris = emptySet()
        }

        fun invalidateAudioCache() {
            cachedAudios = null
            cachedAudiosById = linkedMapOf()
            lastAudioScanTime = 0L
            lastAudioSyncSec = 0L
            lastAudioStoreVersion = null
            lastAudioGeneration = -1L
            lastAudioLockedUris = emptySet()
        }

        fun isVideoCacheInvalid(): Boolean = cachedVideos == null

        fun isAudioCacheInvalid(): Boolean = cachedAudios == null
    }

    val historyFlow: Flow<List<PlaybackHistoryEntity>> = mediaDao.getAllHistory()
    val favoriteUrisFlow: Flow<List<String>> = mediaDao.getAllFavoriteUris()
    val playlistsFlow: Flow<List<PlaylistEntity>> = mediaDao.getAllPlaylists()

    private fun readMediaStoreVersion(): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.getVersion(context) }.getOrNull()
        } else {
            null
        }
    }

    private fun readMediaStoreGeneration(): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL) }.getOrDefault(-1L)
        } else {
            -1L
        }
    }

    private fun videoBaseSelection(): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "(${MediaStore.Video.Media.IS_PENDING} = 0 OR ${MediaStore.Video.Media.IS_PENDING} IS NULL)"
        } else {
            null
        }
    }

    private fun audioBaseSelection(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND (${MediaStore.Audio.Media.IS_PENDING} = 0 OR ${MediaStore.Audio.Media.IS_PENDING} IS NULL)"
        } else {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        }
    }

    private fun combineSelection(base: String?, extra: String?): String? {
        return when {
            base.isNullOrBlank() && extra.isNullOrBlank() -> null
            base.isNullOrBlank() -> extra
            extra.isNullOrBlank() -> base
            else -> "($base) AND ($extra)"
        }
    }

    private fun queryLiveIds(uri: Uri, selection: String?): Set<Long>? {
        val ids = HashSet<Long>()
        return try {
            val cursor = context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                null,
                null
            ) ?: return null
            cursor.use {
                val idCol = it.getColumnIndex(MediaStore.MediaColumns._ID)
                if (idCol < 0) return null
                while (it.moveToNext()) {
                    ids.add(it.getLong(idCol))
                }
            }
            ids
        } catch (_: Exception) {
            null
        }
    }

    private fun isExcludedVideo(
        contentUri: String,
        displayName: String,
        size: Long,
        duration: Long,
        path: String,
        lockedUris: Set<String>,
        vaultItemsByTitle: Map<String, List<com.example.security.VaultMediaItem>>
    ): Boolean {
        if (size < 0L || (size == 0L && duration == 0L)) return true
        val matchingVaultItems = vaultItemsByTitle[displayName.lowercase()]
        return path.contains("private_vault", ignoreCase = true) ||
            path.contains("PrivateVault", ignoreCase = true) ||
            path.contains(".nomedia", ignoreCase = true) ||
            lockedUris.contains(contentUri) ||
            (matchingVaultItems != null && matchingVaultItems.any { it.sizeBytes == size || Math.abs(it.sizeBytes - size) < 4096 })
    }

    private fun parseVideoCursor(
        cursor: Cursor,
        lockedUris: Set<String>,
        vaultItemsByTitle: Map<String, List<com.example.security.VaultMediaItem>>,
        renameSnapshot: Map<String, *>,
        outById: MutableMap<Long, VideoItem>,
        seenUris: MutableSet<String>
    ) {
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
        val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
        val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
        val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
        val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
        val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
        val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
        val bucketNameCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id).toString()
            val displayName = cursor.getString(nameCol) ?: "Video"
            val duration = cursor.getLong(durCol)
            val size = cursor.getLong(sizeCol)
            val width = cursor.getInt(wCol)
            val height = cursor.getInt(hCol)
            val dateAdded = cursor.getLong(dateCol)
            val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""

            if (isExcludedVideo(contentUri, displayName, size, duration, path, lockedUris, vaultItemsByTitle)) {
                outById.remove(id)
                continue
            }

            // Guard against duplicate URIs
            if (!seenUris.add(contentUri)) continue

            var bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) ?: "" else ""
            var bucketName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) ?: "" else ""

            if (bucketName.isBlank() && path.isNotBlank()) {
                val parent = java.io.File(path).parentFile
                if (parent != null) {
                    bucketName = parent.name
                    if (bucketId.isBlank()) {
                        bucketId = parent.absolutePath.hashCode().toString()
                    }
                }
            }
            if (bucketName.isBlank()) {
                bucketName = "Internal Storage"
            }

            val rawTitle = cursor.getString(titleCol).orEmpty()
            val overrideTitle = resolveRenamedTitleOverride(contentUri, displayName, renameSnapshot)
            val resolvedTitle = when {
                !overrideTitle.isNullOrBlank() -> overrideTitle
                rawTitle.isNotBlank() -> rawTitle
                else -> displayName
            }

            outById[id] = VideoItem(
                id = id,
                uri = contentUri,
                title = resolvedTitle,
                displayName = displayName,
                durationMs = duration,
                sizeBytes = size,
                width = width,
                height = height,
                dateAdded = dateAdded,
                path = path,
                bucketId = bucketId,
                bucketName = bucketName,
                isSample = false
            )
        }
    }

    private fun parseAudioCursor(
        cursor: Cursor,
        lockedUris: Set<String>,
        renameSnapshot: Map<String, *>,
        outById: MutableMap<Long, AudioItem>,
        seenUris: MutableSet<String>
    ) {
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
        val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
        val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
        val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
            if (lockedUris.contains(contentUri)) {
                outById.remove(id)
                continue
            }

            val size = cursor.getLong(sizeCol)
            val duration = cursor.getLong(durCol)
            if (size < 0L || (size == 0L && duration == 0L)) {
                outById.remove(id)
                continue
            }

            if (!seenUris.add(contentUri)) continue

            val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
            val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
            val rawTitle = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
            val overrideTitle = resolveRenamedTitleOverride(contentUri, displayName, renameSnapshot)
            val title = when {
                !overrideTitle.isNullOrBlank() -> overrideTitle
                rawTitle != null -> rawTitle
                displayName.isNotBlank() -> com.example.util.MediaFileNameValidator.splitBaseAndExtension(displayName).baseName.ifBlank { displayName }
                else -> "Audio Track"
            }
            val artist = com.example.audio.AudioArtworkLoader.normalizeArtist(cursor.getString(artistCol))
            val album = com.example.audio.AudioArtworkLoader.normalizeAlbum(cursor.getString(albumCol))
            val dateAdded = cursor.getLong(dateCol)
            val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L

            val albumArtUri = if (albumId != -1L) {
                ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    albumId
                ).toString()
            } else null

            outById[id] = AudioItem(
                id = id,
                uri = contentUri,
                title = title,
                artist = artist,
                album = album,
                durationMs = duration,
                sizeBytes = size,
                dateAdded = dateAdded,
                albumArtUri = albumArtUri,
                isSample = false,
                displayName = displayName,
                path = path
            )
        }
    }

    suspend fun scanLocalVideos(forceRefresh: Boolean = false): List<VideoItem> {
        return syncVideosIncremental(forceRefresh).items
    }

    /**
     * Incrementally synchronizes the local video library with MediaStore.
     * - Returns immediately when MediaStore version/generation and vault state are unchanged.
     * - Reconciles deleted IDs, newly copied/transferred IDs (even with older timestamps),
     *   and recently modified/incomplete metadata rows without full-storage rescans.
     */
    suspend fun syncVideosIncremental(forceRefresh: Boolean = false): MediaSyncResult<VideoItem> =
        withContext(Dispatchers.IO) {
            videoMutex.withLock {
                val vaultManager = com.example.security.PrivateVaultManager(context)
                val lockedUris = vaultManager.getLockedUris()
                val vaultItems = vaultManager.getVaultItems()
                val vaultCount = vaultItems.size
                val currentVersion = readMediaStoreVersion()
                val currentGeneration = readMediaStoreGeneration()

                val previousList = cachedVideos
                val vaultUnchanged = lockedUris == lastVideoLockedUris && vaultCount == lastVideoVaultCount
                if (!forceRefresh &&
                    previousList != null &&
                    vaultUnchanged &&
                    currentGeneration > 0L &&
                    lastVideoGeneration > 0L &&
                    currentVersion == lastVideoStoreVersion &&
                    currentGeneration == lastVideoGeneration
                ) {
                    return@withLock MediaSyncResult(previousList, changed = false)
                }

                val projection = arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.TITLE,
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.WIDTH,
                    MediaStore.Video.Media.HEIGHT,
                    MediaStore.Video.Media.DATE_ADDED,
                    MediaStore.Video.Media.DATA,
                    MediaStore.Video.Media.BUCKET_ID,
                    MediaStore.Video.Media.BUCKET_DISPLAY_NAME
                )
                val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
                val baseSel = videoBaseSelection()
                val vaultItemsByTitle = vaultItems.groupBy { it.title.lowercase() }
                val renameSnapshot = renamePrefs.all
                val syncStartSec = System.currentTimeMillis() / 1000L

                val canRunIncremental = !forceRefresh &&
                    previousList != null &&
                    vaultUnchanged &&
                    lastVideoSyncSec > 0L

                val updatedMap = LinkedHashMap<Long, VideoItem>()
                var incrementalSucceeded = false

                if (canRunIncremental) {
                    val liveIds = queryLiveIds(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, baseSel)
                    if (liveIds != null) {
                        updatedMap.putAll(cachedVideosById)
                        // Remove videos deleted or moved out of accessible storage
                        val removedIds = updatedMap.keys.filter { it !in liveIds }
                        for (rid in removedIds) {
                            updatedMap.remove(rid)
                        }

                        // Fetch full metadata for newly appearing IDs (handles copied/transferred files with old timestamps)
                        // and incomplete rows whose duration/size may have just finished indexing
                        val idsToFetch = HashSet<Long>()
                        for (id in liveIds) {
                            val existing = updatedMap[id]
                            if (existing == null || existing.durationMs <= 0L || existing.sizeBytes <= 0L) {
                                idsToFetch.add(id)
                            }
                        }

                        try {
                            if (idsToFetch.isNotEmpty()) {
                                val chunks = idsToFetch.chunked(SQLITE_BATCH_SIZE)
                                for (chunk in chunks) {
                                    val idClause = "${MediaStore.Video.Media._ID} IN (${chunk.joinToString(",")})"
                                    val sel = combineSelection(baseSel, idClause)
                                    val seen = HashSet<String>(updatedMap.size)
                                    context.contentResolver.query(
                                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                        projection,
                                        sel,
                                        null,
                                        sortOrder
                                    )?.use { cursor ->
                                        parseVideoCursor(cursor, lockedUris, vaultItemsByTitle, renameSnapshot, updatedMap, seen)
                                    }
                                }
                            }

                            // Also pick up in-place metadata updates since the last sync window
                            val threshold = (lastVideoSyncSec - INCREMENTAL_OVERLAP_SEC).coerceAtLeast(0L)
                            val deltaClause = "${MediaStore.Video.Media.DATE_MODIFIED} >= ? OR ${MediaStore.Video.Media.DATE_ADDED} >= ?"
                            val deltaSel = combineSelection(baseSel, deltaClause)
                            val seenDelta = HashSet<String>()
                            context.contentResolver.query(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                projection,
                                deltaSel,
                                arrayOf(threshold.toString(), threshold.toString()),
                                sortOrder
                            )?.use { cursor ->
                                parseVideoCursor(cursor, lockedUris, vaultItemsByTitle, renameSnapshot, updatedMap, seenDelta)
                            }

                            incrementalSucceeded = true
                        } catch (e: Exception) {
                            com.example.security.SafeLog.w("MediaRepository", "Incremental video scan failed", e)
                        }
                    }
                }

                if (!incrementalSucceeded) {
                    updatedMap.clear()
                    val seenUris = HashSet<String>()
                    try {
                        context.contentResolver.query(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            projection,
                            baseSel,
                            null,
                            sortOrder
                        )?.use { cursor ->
                            parseVideoCursor(cursor, lockedUris, vaultItemsByTitle, renameSnapshot, updatedMap, seenUris)
                        }
                    } catch (e: Exception) {
                        com.example.security.SafeLog.w("MediaRepository", "Full video scan failed", e)
                    }
                }

                // Final deduplication by URI and consistent newest-first ordering
                val dedupedList = updatedMap.values
                    .distinctBy { it.uri }
                    .sortedByDescending { it.dateAdded }

                val changed = previousList == null || dedupedList != previousList
                cachedVideosById = LinkedHashMap<Long, VideoItem>(dedupedList.size).apply {
                    for (item in dedupedList) put(item.id, item)
                }
                cachedVideos = dedupedList
                lastVideoScanTime = System.currentTimeMillis()
                lastVideoSyncSec = syncStartSec
                lastVideoStoreVersion = currentVersion
                lastVideoGeneration = currentGeneration
                lastVideoLockedUris = lockedUris
                lastVideoVaultCount = vaultCount

                MediaSyncResult(dedupedList, changed = changed)
            }
        }

    suspend fun scanLocalAudios(forceRefresh: Boolean = false): List<AudioItem> {
        return syncAudiosIncremental(forceRefresh).items
    }

    /**
     * Incrementally synchronizes the local audio library with MediaStore.
     * Detects newly downloaded/transferred audio files, updates changed metadata
     * (title, artist, album, duration, size), removes deleted tracks, and prevents duplicates.
     */
    suspend fun syncAudiosIncremental(forceRefresh: Boolean = false): MediaSyncResult<AudioItem> =
        withContext(Dispatchers.IO) {
            audioMutex.withLock {
                val vaultManager = com.example.security.PrivateVaultManager(context)
                val lockedUris = vaultManager.getLockedUris()
                val currentVersion = readMediaStoreVersion()
                val currentGeneration = readMediaStoreGeneration()

                val previousList = cachedAudios
                val vaultUnchanged = lockedUris == lastAudioLockedUris
                if (!forceRefresh &&
                    previousList != null &&
                    vaultUnchanged &&
                    currentGeneration > 0L &&
                    lastAudioGeneration > 0L &&
                    currentVersion == lastAudioStoreVersion &&
                    currentGeneration == lastAudioGeneration
                ) {
                    return@withLock MediaSyncResult(previousList, changed = false)
                }

                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.DATE_ADDED,
                    MediaStore.Audio.Media.ALBUM_ID
                )
                val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
                val baseSel = audioBaseSelection()
                val renameSnapshot = renamePrefs.all
                val syncStartSec = System.currentTimeMillis() / 1000L

                val canRunIncremental = !forceRefresh &&
                    previousList != null &&
                    vaultUnchanged &&
                    lastAudioSyncSec > 0L

                val updatedMap = LinkedHashMap<Long, AudioItem>()
                var incrementalSucceeded = false

                if (canRunIncremental) {
                    val liveIds = queryLiveIds(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, baseSel)
                    if (liveIds != null) {
                        updatedMap.putAll(cachedAudiosById)
                        val removedIds = updatedMap.keys.filter { it !in liveIds }
                        for (rid in removedIds) {
                            updatedMap.remove(rid)
                        }

                        val idsToFetch = HashSet<Long>()
                        for (id in liveIds) {
                            val existing = updatedMap[id]
                            if (existing == null || existing.durationMs <= 0L || existing.sizeBytes <= 0L) {
                                idsToFetch.add(id)
                            }
                        }

                        try {
                            if (idsToFetch.isNotEmpty()) {
                                val chunks = idsToFetch.chunked(SQLITE_BATCH_SIZE)
                                for (chunk in chunks) {
                                    val idClause = "${MediaStore.Audio.Media._ID} IN (${chunk.joinToString(",")})"
                                    val sel = combineSelection(baseSel, idClause)
                                    val seen = HashSet<String>(updatedMap.size)
                                    context.contentResolver.query(
                                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                        projection,
                                        sel,
                                        null,
                                        sortOrder
                                    )?.use { cursor ->
                                        parseAudioCursor(cursor, lockedUris, renameSnapshot, updatedMap, seen)
                                    }
                                }
                            }

                            val threshold = (lastAudioSyncSec - INCREMENTAL_OVERLAP_SEC).coerceAtLeast(0L)
                            val deltaClause = "${MediaStore.Audio.Media.DATE_MODIFIED} >= ? OR ${MediaStore.Audio.Media.DATE_ADDED} >= ?"
                            val deltaSel = combineSelection(baseSel, deltaClause)
                            val seenDelta = HashSet<String>()
                            context.contentResolver.query(
                                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                projection,
                                deltaSel,
                                arrayOf(threshold.toString(), threshold.toString()),
                                sortOrder
                            )?.use { cursor ->
                                parseAudioCursor(cursor, lockedUris, renameSnapshot, updatedMap, seenDelta)
                            }

                            incrementalSucceeded = true
                        } catch (e: Exception) {
                            com.example.security.SafeLog.w("MediaRepository", "Incremental audio scan failed", e)
                        }
                    }
                }

                if (!incrementalSucceeded) {
                    updatedMap.clear()
                    val seenUris = HashSet<String>()
                    try {
                        context.contentResolver.query(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            projection,
                            baseSel,
                            null,
                            sortOrder
                        )?.use { cursor ->
                            parseAudioCursor(cursor, lockedUris, renameSnapshot, updatedMap, seenUris)
                        }
                    } catch (e: Exception) {
                        com.example.security.SafeLog.w("MediaRepository", "Full audio scan failed", e)
                    }
                }

                val dedupedList = updatedMap.values
                    .distinctBy { it.uri }
                    .sortedByDescending { it.dateAdded }

                val changed = previousList == null || dedupedList != previousList
                cachedAudiosById = LinkedHashMap<Long, AudioItem>(dedupedList.size).apply {
                    for (item in dedupedList) put(item.id, item)
                }
                cachedAudios = dedupedList
                lastAudioScanTime = System.currentTimeMillis()
                lastAudioSyncSec = syncStartSec
                lastAudioStoreVersion = currentVersion
                lastAudioGeneration = currentGeneration
                lastAudioLockedUris = lockedUris

                MediaSyncResult(dedupedList, changed = changed)
            }
        }

    suspend fun savePlaybackHistory(video: VideoItem, positionMs: Long) = withContext(Dispatchers.IO) {
        val duration = video.durationMs
        // If position is near the end (within last 2 seconds) or 0, reset resume position to 0
        val effectivePosition = if (duration > 2000L && positionMs >= duration - 2000L) {
            0L
        } else {
            positionMs.coerceAtLeast(0L)
        }

        mediaDao.insertOrUpdateHistory(
            PlaybackHistoryEntity(
                uri = video.uri,
                title = video.title,
                durationMs = duration,
                lastPositionMs = effectivePosition,
                lastPlayedTimestamp = System.currentTimeMillis(),
                resolution = video.resolution,
                sizeBytes = video.sizeBytes
            )
        )
    }

    suspend fun getSavedPosition(uri: String): Long = withContext(Dispatchers.IO) {
        mediaDao.getHistoryItem(uri)?.lastPositionMs ?: 0L
    }

    suspend fun reconcileHistoryMetadata(videos: List<VideoItem>) = withContext(Dispatchers.IO) {
        if (videos.isEmpty()) return@withContext
        val byUri = videos.associateBy { it.uri }
        val existingHistory = mediaDao.getAllHistoryOnce()
        for (entry in existingHistory) {
            val latest = byUri[entry.uri] ?: continue
            if (entry.title != latest.title ||
                entry.durationMs != latest.durationMs ||
                entry.resolution != latest.resolution ||
                entry.sizeBytes != latest.sizeBytes
            ) {
                mediaDao.insertOrUpdateHistory(
                    entry.copy(
                        title = latest.title,
                        durationMs = latest.durationMs,
                        resolution = latest.resolution,
                        sizeBytes = latest.sizeBytes
                    )
                )
            }
        }
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        mediaDao.clearAllHistory()
    }

    suspend fun toggleFavorite(uri: String, type: String, title: String) = withContext(Dispatchers.IO) {
        if (mediaDao.isFavorite(uri)) {
            mediaDao.removeFavorite(uri)
        } else {
            mediaDao.addFavorite(
                FavoriteEntity(
                    uri = uri,
                    mediaType = type,
                    title = title,
                    addedTimestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        mediaDao.createPlaylist(
            PlaylistEntity(
                name = name,
                createdTimestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        mediaDao.deletePlaylist(playlistId)
    }

    suspend fun addToPlaylist(playlistId: Long, audio: AudioItem) = withContext(Dispatchers.IO) {
        mediaDao.addPlaylistItem(
            PlaylistItemEntity(
                playlistId = playlistId,
                uri = audio.uri,
                title = audio.title,
                artist = audio.artist,
                durationMs = audio.durationMs,
                mediaType = "audio"
            )
        )
    }

    fun getPlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>> {
        return mediaDao.getPlaylistItems(playlistId)
    }

    suspend fun deleteMediaFile(uriString: String, path: String? = null): DeletionResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)

        // Android 11+ (API 30+) Scoped Storage standard delete request
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                if (uriString.startsWith("content://")) {
                    val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                    return@withContext DeletionResult.RequiresConsent(pendingIntent.intentSender, uriString)
                }
            } catch (e: Exception) {
                com.example.security.SafeLog.w("MediaRepository", "MediaStore delete request failed", e)
            }
        }

        // Try direct contentResolver.delete (Android <= 29 or files with write permission)
        try {
            if (uriString.startsWith("content://")) {
                val rows = context.contentResolver.delete(uri, null, null)
                if (rows > 0) {
                    cleanupDbAfterDelete(uriString)
                    return@withContext DeletionResult.Success
                }
            }
        } catch (secEx: SecurityException) {
            // Android 10 (Q) RecoverableSecurityException
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && secEx is android.app.RecoverableSecurityException) {
                val intentSender = secEx.userAction.actionIntent.intentSender
                return@withContext DeletionResult.RequiresConsent(intentSender, uriString)
            }
        } catch (e: Exception) {
            com.example.security.SafeLog.w("MediaRepository", "Direct media delete failed", e)
        }

        // Direct File deletion fallback (for file:// or absolute path)
        val fileToDelete = when {
            !path.isNullOrBlank() -> java.io.File(path)
            uriString.startsWith("file://") -> java.io.File(uri.path ?: "")
            else -> null
        }

        if (fileToDelete != null && fileToDelete.exists()) {
            if (fileToDelete.delete()) {
                cleanupDbAfterDelete(uriString)
                return@withContext DeletionResult.Success
            }
        }

        cleanupDbAfterDelete(uriString)
        DeletionResult.Success
    }

    suspend fun cleanupDbAfterDelete(uriString: String) = withContext(Dispatchers.IO) {
        mediaDao.deleteHistoryItem(uriString)
        mediaDao.removeFavorite(uriString)
        mediaDao.removePlaylistItemsByUri(uriString)
        invalidateCache()
    }

    suspend fun addFavoritesBulk(items: List<Triple<String, String, String>>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { index, (uri, type, title) ->
            FavoriteEntity(
                uri = uri,
                mediaType = type,
                title = title,
                addedTimestamp = now - index
            )
        }
        mediaDao.addFavorites(entities)
    }

    suspend fun deleteMediaFilesBulk(
        items: List<Pair<String, String?>> // (uriString, optionalFilePath)
    ): BulkDeletionResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext BulkDeletionResult.Success(0)

        val contentEntries = items.filter { it.first.startsWith("content://") }
        val fileEntries = items.filterNot { it.first.startsWith("content://") }

        // Android 11+ (API 30+): Batch ALL content:// URIs into a single OS confirmation sheet
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && contentEntries.isNotEmpty()) {
            try {
                val uris = contentEntries.map { Uri.parse(it.first) }
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
                // Clean up any plain file:// items only after user consents or right away? Wait to preserve consistency until consent returns.
                return@withContext BulkDeletionResult.RequiresConsent(
                    intentSender = pendingIntent.intentSender,
                    targetUris = contentEntries.map { it.first }
                )
            } catch (e: Exception) {
                com.example.security.SafeLog.w("MediaRepository", "Batch MediaStore delete request failed", e)
            }
        }

        var succeeded = 0
        val failed = mutableListOf<String>()
        for ((uriStr, path) in items) {
            when (val res = deleteMediaFile(uriStr, path)) {
                is DeletionResult.Success -> succeeded++
                is DeletionResult.RequiresConsent -> {
                    return@withContext BulkDeletionResult.RequiresConsent(
                        intentSender = res.intentSender,
                        targetUris = listOf(uriStr)
                    )
                }
                is DeletionResult.Failure -> failed.add(res.error)
            }
        }
        if (succeeded > 0 || fileEntries.isNotEmpty()) {
            invalidateCache()
        }
        BulkDeletionResult.Success(succeeded, failed)
    }

    suspend fun cleanupDbAfterBulkDelete(uriStrings: List<String>) = withContext(Dispatchers.IO) {
        for (uriStr in uriStrings) {
            mediaDao.deleteHistoryItem(uriStr)
            mediaDao.removeFavorite(uriStr)
            mediaDao.removePlaylistItemsByUri(uriStr)
        }
        invalidateCache()
    }

    private fun querySiblingFileNamesLower(
        contentUri: Uri,
        filePath: String?,
        isVideo: Boolean,
        excludeId: Long?
    ): Set<String> {
        val names = HashSet<String>()
        if (!filePath.isNullOrBlank()) {
            val parent = java.io.File(filePath).parentFile
            if (parent != null && parent.exists() && parent.isDirectory) {
                parent.listFiles()?.forEach { f ->
                    if (f.name != java.io.File(filePath).name) {
                        names.add(f.name.lowercase(java.util.Locale.ROOT))
                    }
                }
            }
        }

        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        runCatching {
            val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.query(
                    contentUri,
                    arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),
                    null,
                    null,
                    null
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            } else null

            val parentFromData = if (relPath.isNullOrBlank() && !filePath.isNullOrBlank()) {
                java.io.File(filePath).parent
            } else null

            if (!relPath.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                    arrayOf(relPath),
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val rowId = c.getLong(0)
                        val rowName = c.getString(1)
                        if ((excludeId == null || rowId != excludeId) && !rowName.isNullOrBlank()) {
                            names.add(rowName.lowercase(java.util.Locale.ROOT))
                        }
                    }
                }
            } else if (!parentFromData.isNullOrBlank()) {
                context.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATA),
                    "${MediaStore.MediaColumns.DATA} LIKE ?",
                    arrayOf("$parentFromData/%"),
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val rowId = c.getLong(0)
                        val rowName = c.getString(1)
                        val rowData = c.getString(2).orEmpty()
                        if ((excludeId == null || rowId != excludeId) &&
                            !rowName.isNullOrBlank() &&
                            java.io.File(rowData).parent == parentFromData
                        ) {
                            names.add(rowName.lowercase(java.util.Locale.ROOT))
                        }
                    }
                }
            }
        }
        return names
    }

    /**
     * Queries the actual current DISPLAY_NAME (with extension) from MediaStore or file path.
     */
    suspend fun resolveCurrentFileNameWithExt(
        uriString: String,
        fallbackTitle: String,
        path: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (!path.isNullOrBlank()) {
            val f = java.io.File(path)
            if (f.name.isNotBlank()) return@withContext f.name
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (uri != null && uriString.startsWith("content://")) {
            val queried = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()
            if (!queried.isNullOrBlank()) return@withContext queried
        }
        if (uri != null && uriString.startsWith("file://")) {
            val fName = uri.path?.let { java.io.File(it).name }
            if (!fName.isNullOrBlank()) return@withContext fName
        }
        fallbackTitle
    }

    private fun recordRenamedMediaOverride(
        oldUriString: String,
        newUriString: String,
        finalDisplayName: String,
        finalTitle: String
    ) {
        val editor = renamePrefs.edit()
        if (oldUriString != newUriString) {
            editor.remove(oldUriString)
        }
        editor.putString(newUriString, "$finalDisplayName\n$finalTitle")
        editor.apply()
    }

    private fun resolveRenamedTitleOverride(
        uriString: String,
        cursorDisplayName: String,
        renameSnapshot: Map<String, *> = renamePrefs.all
    ): String? {
        val packed = renameSnapshot[uriString] as? String ?: return null
        val sep = packed.indexOf('\n')
        if (sep < 0) return null
        val expectedDisplayName = packed.substring(0, sep)
        val storedTitle = packed.substring(sep + 1)
        if (cursorDisplayName.isBlank() || cursorDisplayName.equals(expectedDisplayName, ignoreCase = false)) {
            return storedTitle.ifBlank { null }
        }
        return null
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    private fun scanMediaPathFromUri(uri: Uri, fallbackPath: String? = null) {
        val resolvedPath = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull().takeUnless { it.isNullOrBlank() } ?: fallbackPath
        if (!resolvedPath.isNullOrBlank()) {
            android.media.MediaScannerConnection.scanFile(
                context,
                arrayOf(resolvedPath),
                null,
                null
            )
        }
    }

    private suspend fun completeContentUriRename(
        uri: Uri,
        uriString: String,
        finalDisplayName: String,
        finalTitle: String,
        fallbackPath: String? = null
    ): RenameResult.Success {
        // Best-effort TITLE sync for providers that permit it; ignore failures cleanly since DISPLAY_NAME succeeded
        runCatching {
            val titleValues = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.TITLE, finalTitle)
            }
            context.contentResolver.update(uri, titleValues, null, null)
        }
        recordRenamedMediaOverride(uriString, uriString, finalDisplayName, finalTitle)
        scanMediaPathFromUri(uri, fallbackPath)
        finalizeRenameInDb(uriString, uriString, finalTitle)
        return RenameResult.Success(uriString, finalDisplayName, finalTitle)
    }

    private fun buildConsentResultIfNeeded(
        uri: Uri,
        uriString: String,
        finalDisplayName: String,
        finalTitle: String,
        isVideo: Boolean,
        path: String?,
        secEx: SecurityException? = null
    ): RenameResult.RequiresConsent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = runCatching {
                MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
            }.getOrNull()
            if (pendingIntent != null) {
                return RenameResult.RequiresConsent(
                    intentSender = pendingIntent.intentSender,
                    targetUri = uriString,
                    newDisplayName = finalDisplayName,
                    newTitle = finalTitle,
                    isVideo = isVideo,
                    path = path
                )
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            secEx is android.app.RecoverableSecurityException
        ) {
            return RenameResult.RequiresConsent(
                intentSender = secEx.userAction.actionIntent.intentSender,
                targetUri = uriString,
                newDisplayName = finalDisplayName,
                newTitle = finalTitle,
                isVideo = isVideo,
                path = path
            )
        }
        return null
    }

    suspend fun renameMediaFile(
        uriString: String,
        path: String? = null,
        currentFileName: String,
        newBaseName: String,
        isVideo: Boolean,
        mediaId: Long? = null
    ): RenameResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val actualFileName = resolveCurrentFileNameWithExt(uriString, currentFileName, path)
        val parts = com.example.util.MediaFileNameValidator.splitBaseAndExtension(actualFileName)
        val siblings = querySiblingFileNamesLower(uri, path, isVideo, mediaId)

        val validationError = com.example.util.MediaFileNameValidator.validateNewBaseName(
            rawBaseName = newBaseName,
            originalExtensionWithDot = parts.extensionWithDot,
            existingFileNamesLower = siblings
        )
        if (validationError != null) {
            return@withContext RenameResult.Failure(validationError)
        }

        val finalDisplayName = com.example.util.MediaFileNameValidator.buildFinalFileName(
            newBaseName = newBaseName,
            originalExtensionWithDot = parts.extensionWithDot
        )
        val finalTitle = com.example.util.MediaFileNameValidator.splitBaseAndExtension(finalDisplayName).baseName
            .ifBlank { finalDisplayName }

        // If unchanged, succeed cleanly
        if (finalDisplayName == actualFileName) {
            return@withContext RenameResult.Success(uriString, finalDisplayName, finalTitle)
        }

        // Direct MediaStore / SAF document update for content:// URIs
        if (uriString.startsWith("content://")) {
            val displayOnlyValues = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalDisplayName)
            }
            try {
                val rows = context.contentResolver.update(uri, displayOnlyValues, null, null)
                if (rows > 0 || queryDisplayName(uri) == finalDisplayName) {
                    return@withContext completeContentUriRename(
                        uri = uri,
                        uriString = uriString,
                        finalDisplayName = finalDisplayName,
                        finalTitle = finalTitle,
                        fallbackPath = path
                    )
                }
                // Some OEM providers return 0 rows without throwing SecurityException when user write consent is needed
                buildConsentResultIfNeeded(
                    uri = uri,
                    uriString = uriString,
                    finalDisplayName = finalDisplayName,
                    finalTitle = finalTitle,
                    isVideo = isVideo,
                    path = path
                )?.let { return@withContext it }

                if (android.provider.DocumentsContract.isDocumentUri(context, uri)) {
                    val docUri = runCatching {
                        android.provider.DocumentsContract.renameDocument(context.contentResolver, uri, finalDisplayName)
                    }.getOrNull()
                    if (docUri != null) {
                        val docUriStr = docUri.toString()
                        recordRenamedMediaOverride(uriString, docUriStr, finalDisplayName, finalTitle)
                        finalizeRenameInDb(uriString, docUriStr, finalTitle)
                        return@withContext RenameResult.Success(docUriStr, finalDisplayName, finalTitle)
                    }
                }

                // On Android 10+ Scoped Storage, never overwrite MediaStore content:// URIs with raw file:// URIs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    return@withContext RenameResult.Failure("System declined renaming \"$actualFileName\".")
                }
            } catch (secEx: SecurityException) {
                buildConsentResultIfNeeded(
                    uri = uri,
                    uriString = uriString,
                    finalDisplayName = finalDisplayName,
                    finalTitle = finalTitle,
                    isVideo = isVideo,
                    path = path,
                    secEx = secEx
                )?.let { return@withContext it }
                return@withContext RenameResult.Failure(
                    "Permission denied while renaming \"$actualFileName\"."
                )
            } catch (iae: IllegalArgumentException) {
                buildConsentResultIfNeeded(
                    uri = uri,
                    uriString = uriString,
                    finalDisplayName = finalDisplayName,
                    finalTitle = finalTitle,
                    isVideo = isVideo,
                    path = path
                )?.let { return@withContext it }
                return@withContext RenameResult.Failure(
                    iae.localizedMessage ?: "Could not rename \"$actualFileName\"."
                )
            } catch (e: Exception) {
                return@withContext RenameResult.Failure(
                    e.localizedMessage ?: "Could not rename \"$actualFileName\"."
                )
            }
        }

        // Direct filesystem path rename for file:// URIs (and pre-Android 10 legacy paths)
        val targetFile = when {
            uriString.startsWith("file://") && !uri.path.isNullOrBlank() -> java.io.File(uri.path!!)
            !path.isNullOrBlank() -> java.io.File(path)
            else -> null
        }
        if (targetFile != null && targetFile.exists() && targetFile.parentFile != null) {
            val parentDir = targetFile.parentFile!!
            val destFile = java.io.File(parentDir, finalDisplayName)
            val isSameCaseOnlyTarget = targetFile.name.equals(finalDisplayName, ignoreCase = true) &&
                targetFile.name != finalDisplayName &&
                destFile.exists() &&
                runCatching { targetFile.canonicalPath.equals(destFile.canonicalPath, ignoreCase = true) }.getOrDefault(false)

            if (destFile.exists() && !isSameCaseOnlyTarget) {
                return@withContext RenameResult.Failure("A file named \"$finalDisplayName\" already exists in this folder.")
            }

            val renamed = if (isSameCaseOnlyTarget) {
                val staging = java.io.File(parentDir, ".rename_tmp_${System.currentTimeMillis()}_${finalDisplayName}")
                targetFile.renameTo(staging) && staging.renameTo(destFile).also { ok ->
                    if (!ok && staging.exists()) staging.renameTo(targetFile)
                }
            } else {
                targetFile.renameTo(destFile)
            }

            if (renamed) {
                val newUriStr = if (uriString.startsWith("content://")) uriString else Uri.fromFile(destFile).toString()
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(targetFile.absolutePath, destFile.absolutePath),
                    null,
                    null
                )
                recordRenamedMediaOverride(uriString, newUriStr, finalDisplayName, finalTitle)
                finalizeRenameInDb(uriString, newUriStr, finalTitle)
                return@withContext RenameResult.Success(newUriStr, finalDisplayName, finalTitle)
            }
            return@withContext RenameResult.Failure("Could not rename \"$actualFileName\" on storage.")
        }

        RenameResult.Failure("Unable to access \"$actualFileName\" for renaming.")
    }

    suspend fun applyRenameAfterConsent(
        uriString: String,
        newDisplayName: String,
        newTitle: String
    ): RenameResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val displayOnlyValues = android.content.ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
        }
        return@withContext try {
            val rows = context.contentResolver.update(uri, displayOnlyValues, null, null)
            if (rows > 0 || queryDisplayName(uri) == newDisplayName) {
                completeContentUriRename(
                    uri = uri,
                    uriString = uriString,
                    finalDisplayName = newDisplayName,
                    finalTitle = newTitle
                )
            } else {
                val fullValues = android.content.ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                    put(MediaStore.MediaColumns.TITLE, newTitle)
                }
                val retryRows = runCatching {
                    context.contentResolver.update(uri, fullValues, null, null)
                }.getOrDefault(0)
                if (retryRows > 0 || queryDisplayName(uri) == newDisplayName) {
                    completeContentUriRename(
                        uri = uri,
                        uriString = uriString,
                        finalDisplayName = newDisplayName,
                        finalTitle = newTitle
                    )
                } else {
                    RenameResult.Failure("System declined renaming to \"$newDisplayName\".")
                }
            }
        } catch (e: Exception) {
            RenameResult.Failure(e.localizedMessage ?: "Failed to rename to \"$newDisplayName\".")
        }
    }

    /**
     * Migrates playback history, favorites, and playlist entries to the renamed URI/title
     * while preserving resume positions, timestamps, favorite flags, and playlist order.
     */
    suspend fun finalizeRenameInDb(oldUri: String, newUri: String, newTitle: String) = withContext(Dispatchers.IO) {
        if (oldUri == newUri) {
            mediaDao.updateHistoryTitle(oldUri, newTitle)
            mediaDao.updateFavoriteTitle(oldUri, newTitle)
            mediaDao.updatePlaylistItemTitle(oldUri, newTitle)
        } else {
            mediaDao.updateHistoryUriAndTitle(oldUri, newUri, newTitle)
            mediaDao.updateFavoriteUriAndTitle(oldUri, newUri, newTitle)
            mediaDao.updatePlaylistItemUriAndTitle(oldUri, newUri, newTitle)
        }
        invalidateCache()
    }
}

sealed class DeletionResult {
    object Success : DeletionResult()
    data class RequiresConsent(val intentSender: android.content.IntentSender, val targetUri: String) : DeletionResult()
    data class Failure(val error: String) : DeletionResult()
}

sealed class BulkDeletionResult {
    data class Success(val deletedCount: Int, val failures: List<String> = emptyList()) : BulkDeletionResult()
    data class RequiresConsent(val intentSender: android.content.IntentSender, val targetUris: List<String>) : BulkDeletionResult()
}

sealed class RenameResult {
    data class Success(val newUri: String, val newDisplayName: String, val newTitle: String) : RenameResult()
    data class RequiresConsent(
        val intentSender: android.content.IntentSender,
        val targetUri: String,
        val newDisplayName: String,
        val newTitle: String,
        val isVideo: Boolean,
        val path: String?
    ) : RenameResult()
    data class Failure(val error: String) : RenameResult()
}

