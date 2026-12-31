package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playback_history")
data class PlaybackHistoryEntity(
    @PrimaryKey
    val uri: String,
    val title: String,
    val durationMs: Long,
    val lastPositionMs: Long,
    val lastPlayedTimestamp: Long,
    val resolution: String,
    val sizeBytes: Long
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey
    val uri: String,
    val mediaType: String, // "video" or "audio"
    val title: String,
    val addedTimestamp: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val createdTimestamp: Long
)

@Entity(tableName = "playlist_items")
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playlistId: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val mediaType: String
)
