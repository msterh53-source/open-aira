package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestampMillis ASC, id ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestampMillis DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessages(limit: Int): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_items ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memory_items ORDER BY updatedAtMillis DESC, id DESC")
    suspend fun getAll(): List<MemoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MemoryItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<MemoryItemEntity>)

    @Update
    suspend fun update(entity: MemoryItemEntity)

    @Query("DELETE FROM memory_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory_items")
    suspend fun clearAll()
}

@Dao
interface SkillDao {
    @Query("SELECT * FROM skills ORDER BY isBuiltIn DESC, updatedAtMillis DESC, id ASC")
    fun observeAll(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY isBuiltIn DESC, updatedAtMillis DESC, id ASC")
    suspend fun getAll(): List<SkillEntity>

    @Query("SELECT COUNT(*) FROM skills")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SkillEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<SkillEntity>)

    @Update
    suspend fun update(entity: SkillEntity)

    @Query("DELETE FROM skills WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY isCompleted ASC, triggerAtMillis ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY isCompleted ASC, triggerAtMillis ASC")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE isCompleted = 0 AND triggerAtMillis > :nowMillis")
    suspend fun getPendingFuture(nowMillis: Long): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ReminderEntity): Long

    @Update
    suspend fun update(entity: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY timestampMillis DESC, id DESC LIMIT 80")
    fun observeRecent(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ActivityLogEntity): Long

    @Query("DELETE FROM activity_logs WHERE id NOT IN (SELECT id FROM activity_logs ORDER BY timestampMillis DESC, id DESC LIMIT 120)")
    suspend fun trimOld()

    @Query("DELETE FROM activity_logs")
    suspend fun clearAll()
}

@Dao
interface SafeFolderDao {
    @Query("SELECT * FROM safe_folders ORDER BY addedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<SafeFolderEntity>>

    @Query("SELECT * FROM safe_folders ORDER BY addedAtMillis DESC, id DESC")
    suspend fun getAll(): List<SafeFolderEntity>

    @Query("SELECT * FROM safe_folders WHERE treeUri = :treeUri LIMIT 1")
    suspend fun getByTreeUri(treeUri: String): SafeFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SafeFolderEntity): Long

    @Query("DELETE FROM safe_folders WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BackgroundTaskDao {
    @Query("SELECT * FROM background_tasks ORDER BY isEnabled DESC, createdAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<BackgroundTaskEntity>>

    @Query("SELECT * FROM background_tasks ORDER BY isEnabled DESC, createdAtMillis DESC, id DESC")
    suspend fun getAll(): List<BackgroundTaskEntity>

    @Query("SELECT * FROM background_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): BackgroundTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BackgroundTaskEntity): Long

    @Update
    suspend fun update(entity: BackgroundTaskEntity)

    @Query("DELETE FROM background_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}
