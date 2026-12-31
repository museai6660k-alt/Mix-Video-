package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    // Playback History
    @Query("SELECT * FROM playback_history ORDER BY lastPlayedTimestamp DESC")
    fun getAllHistory(): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM playback_history ORDER BY lastPlayedTimestamp DESC")
    suspend fun getAllHistoryOnce(): List<PlaybackHistoryEntity>

    @Query("SELECT * FROM playback_history WHERE uri = :uri LIMIT 1")
    suspend fun getHistoryItem(uri: String): PlaybackHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateHistory(item: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history WHERE uri = :uri")
    suspend fun deleteHistoryItem(uri: String)

    @Query("UPDATE playback_history SET title = :newTitle WHERE uri = :uri")
    suspend fun updateHistoryTitle(uri: String, newTitle: String)

    @Query("UPDATE playback_history SET uri = :newUri, title = :newTitle WHERE uri = :oldUri")
    suspend fun updateHistoryUriAndTitle(oldUri: String, newUri: String, newTitle: String)

    @Query("DELETE FROM playback_history")
    suspend fun clearAllHistory()

    // Favorites
    @Query("SELECT * FROM favorites WHERE mediaType = :type ORDER BY addedTimestamp DESC")
    fun getFavorites(type: String): Flow<List<FavoriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE uri = :uri)")
    suspend fun isFavorite(uri: String): Boolean

    @Query("SELECT uri FROM favorites")
    fun getAllFavoriteUris(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(fav: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorites(favorites: List<FavoriteEntity>)

    @Query("UPDATE favorites SET title = :newTitle WHERE uri = :uri")
    suspend fun updateFavoriteTitle(uri: String, newTitle: String)

    @Query("UPDATE favorites SET uri = :newUri, title = :newTitle WHERE uri = :oldUri")
    suspend fun updateFavoriteUriAndTitle(oldUri: String, newUri: String, newTitle: String)

    @Query("DELETE FROM favorites WHERE uri = :uri")
    suspend fun removeFavorite(uri: String)

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY createdTimestamp DESC")
    fun getAllPlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId")
    fun getPlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPlaylistItem(item: PlaylistItemEntity)

    @Delete
    suspend fun removePlaylistItem(item: PlaylistItemEntity)

    @Query("UPDATE playlist_items SET title = :newTitle WHERE uri = :uri")
    suspend fun updatePlaylistItemTitle(uri: String, newTitle: String)

    @Query("UPDATE playlist_items SET uri = :newUri, title = :newTitle WHERE uri = :oldUri")
    suspend fun updatePlaylistItemUriAndTitle(oldUri: String, newUri: String, newTitle: String)

    @Query("DELETE FROM playlist_items WHERE uri = :uri")
    suspend fun removePlaylistItemsByUri(uri: String)
}
