package com.example.offlinemusic.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "artist_accounts",
    indices = [Index(value = ["nickname"], unique = true)]
)
data class ArtistAccountEntity(
    @PrimaryKey(autoGenerate = true)
    val artistId: Long = 0,
    val performerName: String,
    val nickname: String,
    // Store a salted password hash, never the plain-text password.
    val passwordHash: String,
    val passwordSalt: String,
    val createdAt: Long = System.currentTimeMillis()
)
