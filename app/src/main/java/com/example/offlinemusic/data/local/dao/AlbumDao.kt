package com.example.offlinemusic.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.offlinemusic.data.local.entity.AlbumEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlbumDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(album: AlbumEntity): Long

    @Update
    suspend fun update(album: AlbumEntity)

    @Query("SELECT * FROM albums ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE ownerArtistId = :artistId ORDER BY createdAt DESC")
    fun observeByArtist(artistId: Long): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE albumId = :albumId LIMIT 1")
    suspend fun findById(albumId: Long): AlbumEntity?

    @Query("DELETE FROM albums WHERE albumId = :albumId")
    suspend fun deleteById(albumId: Long)

    @Query("SELECT COUNT(*) FROM albums WHERE coverPath = :path AND albumId != :exceptAlbumId")
    suspend fun countOtherCoverReferences(path: String, exceptAlbumId: Long): Int
}
