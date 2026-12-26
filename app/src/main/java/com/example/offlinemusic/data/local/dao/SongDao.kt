package com.example.offlinemusic.data.local.dao

import androidx.room.*
import com.example.offlinemusic.data.local.entity.SongEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(song: SongEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertAll(songs: List<SongEntity>): List<Long>
    @Update suspend fun update(song: SongEntity)
    @Query("SELECT * FROM songs ORDER BY createdAt DESC") fun observeAll(): Flow<List<SongEntity>>
    @Query("SELECT * FROM songs WHERE ownerArtistId = :artistId ORDER BY createdAt DESC") fun observeByArtist(artistId: Long): Flow<List<SongEntity>>
    @Query("SELECT * FROM songs WHERE albumId = :albumId ORDER BY createdAt ASC") fun observeByAlbum(albumId: Long): Flow<List<SongEntity>>
    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY createdAt DESC") fun observeFavorites(): Flow<List<SongEntity>>
    @Query("SELECT * FROM songs ORDER BY RANDOM()") fun observeWave(): Flow<List<SongEntity>>
    @Query("SELECT * FROM songs WHERE songId IN (:songIds)") suspend fun findByIds(songIds: List<Long>): List<SongEntity>
    @Query("SELECT * FROM songs WHERE songId = :songId LIMIT 1") suspend fun findById(songId: Long): SongEntity?
    @Query("SELECT * FROM songs WHERE ownerArtistId = :artistId AND title = :title AND artistName = :artist LIMIT 1")
    suspend fun findByTitleAndArtist(artistId: Long, title: String, artist: String): SongEntity?
    @Query("UPDATE songs SET isFavorite = :favorite WHERE songId = :songId") suspend fun setFavorite(songId: Long, favorite: Boolean)
    @Query("DELETE FROM songs WHERE songId = :songId") suspend fun deleteById(songId: Long)
    @Query("SELECT COUNT(*) FROM songs WHERE coverPath = :path AND songId != :exceptSongId") suspend fun countOtherCoverReferences(path: String, exceptSongId: Long): Int
    @Query("SELECT COUNT(*) FROM songs WHERE audioPath = :path AND songId != :exceptSongId") suspend fun countOtherAudioReferences(path: String, exceptSongId: Long): Int
    @Query("SELECT * FROM songs WHERE albumId = :albumId") suspend fun findByAlbumId(albumId: Long): List<SongEntity>
    @Query("DELETE FROM songs WHERE albumId = :albumId") suspend fun deleteByAlbumId(albumId: Long)
}
