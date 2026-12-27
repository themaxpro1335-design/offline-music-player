package com.example.offlinemusic.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    foreignKeys = [
        ForeignKey(entity = ArtistAccountEntity::class, parentColumns = ["artistId"], childColumns = ["ownerArtistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AlbumEntity::class, parentColumns = ["albumId"], childColumns = ["albumId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["ownerArtistId"]), Index(value = ["albumId"])]
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val songId: Long = 0,
    val ownerArtistId: Long,
    val title: String,
    val artistName: String,
    val audioPath: String,
    val isCoverOrReupload: Boolean = false,
    val originalAuthorName: String? = null,
    val lyrics: String? = null,
    val coverPath: String? = null,
    val albumId: Long? = null,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'Другое'") val genre: String = "Другое"
)
