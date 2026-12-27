package com.example.offlinemusic.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.offlinemusic.data.local.dao.*
import com.example.offlinemusic.data.local.entity.*

@Database(
    entities = [ArtistAccountEntity::class, SongEntity::class, AlbumEntity::class, PlaylistEntity::class, PlaylistSongCrossRef::class],
    version = 3,
    exportSchema = false
)
abstract class TrackBoxDatabase : RoomDatabase() {
    abstract fun artistAccountDao(): ArtistAccountDao
    abstract fun songDao(): SongDao
    abstract fun albumDao(): AlbumDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playlistSongDao(): PlaylistSongDao

    companion object {
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN genre TEXT NOT NULL DEFAULT 'Другое'")
            }
        }

        @Volatile private var INSTANCE: TrackBoxDatabase? = null

        fun getInstance(context: Context): TrackBoxDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(context.applicationContext, TrackBoxDatabase::class.java, "trackbox_database")
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
            }
    }
}
