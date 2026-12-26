package com.example.offlinemusic.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.offlinemusic.data.local.entity.ArtistAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ArtistAccountDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: ArtistAccountEntity): Long

    @Query("SELECT * FROM artist_accounts WHERE nickname = :nickname LIMIT 1")
    suspend fun findByNickname(nickname: String): ArtistAccountEntity?

    @Query("SELECT * FROM artist_accounts WHERE artistId = :artistId LIMIT 1")
    suspend fun findById(artistId: Long): ArtistAccountEntity?

    @Query("SELECT * FROM artist_accounts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ArtistAccountEntity>>

    @Query("DELETE FROM artist_accounts WHERE artistId = :artistId")
    suspend fun deleteById(artistId: Long)
}
