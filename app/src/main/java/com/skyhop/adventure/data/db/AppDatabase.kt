package com.skyhop.adventure.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Uma partida concluída, exibida no ranking. */
@Entity(tableName = "scores")
data class ScoreEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playerName: String,
    val levelId: Int,
    val score: Int,
    val coins: Int,
    val stars: Int,
    val seconds: Int,
    val city: String?,
    val weather: String,
    val photoPath: String?,
    val createdAt: Long,
)

@Entity(tableName = "progress")
data class LevelProgress(
    @PrimaryKey val levelId: Int,
    val bestScore: Int,
    val stars: Int,
)

@Dao
interface GameDao {
    @Insert
    suspend fun insertScore(entry: ScoreEntry): Long

    @Query("SELECT * FROM scores WHERE (:levelId = 0 OR levelId = :levelId) ORDER BY score DESC, seconds ASC LIMIT 50")
    suspend fun topScores(levelId: Int): List<ScoreEntry>

    @Upsert
    suspend fun saveProgress(progress: LevelProgress)

    @Query("SELECT * FROM progress")
    suspend fun allProgress(): List<LevelProgress>

    @Query("SELECT * FROM progress WHERE levelId = :levelId")
    suspend fun progressOf(levelId: Int): LevelProgress?

    @Query("DELETE FROM scores")
    suspend fun clearScores()

    @Query("DELETE FROM progress")
    suspend fun clearProgress()
}

@Database(entities = [ScoreEntry::class, LevelProgress::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): GameDao

    companion object {
        /** Gravações que precisam terminar mesmo depois que a tela fecha. */
        val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "skyhop.db")
                .build()
                .also { instance = it }
        }
    }
}
