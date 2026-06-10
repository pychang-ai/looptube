package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val addedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val lastPlayedAt: Long = System.currentTimeMillis()
)
