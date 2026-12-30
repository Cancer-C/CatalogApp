package com.example.avcatalog.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    @Query("SELECT * FROM actresses ORDER BY id DESC")
    fun observeActresses(): Flow<List<ActressEntity>>

    @Query("SELECT * FROM video_codes ORDER BY code ASC")
    fun observeCodes(): Flow<List<VideoCodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActresses(items: List<ActressEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCodes(items: List<VideoCodeEntity>)
}

@Database(
    entities = [ActressEntity::class, VideoCodeEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): CatalogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "av_catalog.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
