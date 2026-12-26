package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String, // "user" | "ai" | "system"
    val personaKey: String,
    val mood: String,
    val text: String,
    val fromVoice: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // "name" | "preference" | "emotion" | "topic"
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "generated_files")
data class GeneratedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val formatExt: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "evolution_patches")
data class EvolutionPatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val version: String,
    val label: String,
    val promptText: String,
    val patchJson: String,
    val appliedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val category: String,
    val isEnabled: Boolean,
    val isCustom: Boolean = false
)

@Entity(tableName = "emotion_buckets")
data class EmotionBucketEntity(
    @PrimaryKey val bucketId: String,
    val personaKey: String,
    val triggersCsv: String,
    val targetMood: String,
    val responseText: String,
    val followUpText: String
)

@Entity(tableName = "reminders_tasks")
data class ReminderTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val triggerAtMs: Long,
    val isAlarm: Boolean = false,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insert(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY timestamp DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface FileDao {
    @Query("SELECT * FROM generated_files ORDER BY updatedAt DESC")
    fun observeFiles(): Flow<List<GeneratedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(file: GeneratedFileEntity): Long

    @Query("DELETE FROM generated_files WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface EvolveDao {
    @Query("SELECT * FROM evolution_patches ORDER BY appliedAt DESC")
    fun observeHistory(): Flow<List<EvolutionPatchEntity>>

    @Insert
    suspend fun insert(patch: EvolutionPatchEntity)

    @Query("DELETE FROM evolution_patches WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM evolution_patches")
    suspend fun clearAll()
}

@Dao
interface SkillDao {
    @Query("SELECT * FROM skills ORDER BY isCustom ASC, name ASC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(skill: SkillEntity)

    @Query("UPDATE skills SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM skills")
    suspend fun count(): Int
}

@Dao
interface EmotionDao {
    @Query("SELECT * FROM emotion_buckets")
    fun observeBuckets(): Flow<List<EmotionBucketEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<EmotionBucketEntity>)

    @Query("SELECT COUNT(*) FROM emotion_buckets")
    suspend fun count(): Int
}

@Dao
interface ReminderTaskDao {
    @Query("SELECT * FROM reminders_tasks ORDER BY isDone ASC, triggerAtMs ASC")
    fun observeAll(): Flow<List<ReminderTaskEntity>>

    @Insert
    suspend fun insert(item: ReminderTaskEntity): Long

    @Query("UPDATE reminders_tasks SET isDone = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("DELETE FROM reminders_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        ChatMessageEntity::class,
        MemoryEntity::class,
        GeneratedFileEntity::class,
        EvolutionPatchEntity::class,
        SkillEntity::class,
        EmotionBucketEntity::class,
        ReminderTaskEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class OmniDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun memoryDao(): MemoryDao
    abstract fun fileDao(): FileDao
    abstract fun evolveDao(): EvolveDao
    abstract fun skillDao(): SkillDao
    abstract fun emotionDao(): EmotionDao
    abstract fun reminderTaskDao(): ReminderTaskDao

    companion object {
        @Volatile
        private var INSTANCE: OmniDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reminders_tasks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `triggerAtMs` INTEGER NOT NULL,
                        `isAlarm` INTEGER NOT NULL,
                        `isDone` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): OmniDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OmniDatabase::class.java,
                    "omnipersona_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
