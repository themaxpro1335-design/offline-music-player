package com.example.offlinemusic.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "albums",
    foreignKeys = [
        ForeignKey(
            entity = ArtistAccountEntity::class,
            parentColumns = ["artistId"],
            childColumns = ["ownerArtistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["ownerArtistId"])]
)
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true)
    val albumId: Long = 0,
    val ownerArtistId: Long,
    val title: String,
    val artistName: String,
    val coverUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
