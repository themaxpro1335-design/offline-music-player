package com.example.offlinemusic.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    foreignKeys = [
        ForeignKey(
            entity = ArtistAccountEntity::class,
            parentColumns = ["artistId"],
            childColumns = ["ownerArtistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["albumId"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["ownerArtistId"]), Index(value = ["albumId"])]
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true)
    val songId: Long = 0,
    val ownerArtistId: Long,
    val title: String,
    val artistName: String,
    val audioUri: String,
    val lyrics: String? = null,
    // Expected values: AUTHORIAL or REUPLOAD.
    val contentType: String = "AUTHORIAL",
    val originalAuthor: String? = null,
    val coverUri: String? = null,
    val albumId: Long? = null,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
