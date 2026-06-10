package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY addedAt DESC")
    fun getFavoriteSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY lastPlayedAt DESC LIMIT 30")
    fun getRecentSongs(): Flow<List<SongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSong(song: SongEntity)

    @Query("UPDATE songs SET isFavorite = :isFavorite WHERE videoId = :videoId")
    suspend fun updateFavoriteStatus(videoId: String, isFavorite: Boolean)

    @Query("SELECT * FROM songs WHERE videoId = :videoId LIMIT 1")
    suspend fun getSongByVideoId(videoId: String): SongEntity?

    @Delete
    suspend fun deleteSong(song: SongEntity)

    @Query("DELETE FROM songs WHERE videoId = :videoId")
    suspend fun deleteSongByVideoId(videoId: String)

    @Query("UPDATE songs SET lastPlayedAt = :timestamp WHERE videoId = :videoId")
    suspend fun updateLastPlayed(videoId: String, timestamp: Long)

    @Query("DELETE FROM songs WHERE isFavorite = 0")
    suspend fun clearHistoryOnly()
}
