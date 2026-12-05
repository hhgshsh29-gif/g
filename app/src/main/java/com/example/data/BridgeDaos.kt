package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ActionHistoryDao {
    @Query("SELECT * FROM action_history ORDER BY timestamp DESC, id DESC LIMIT 250")
    fun observeRecent(): Flow<List<ActionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ActionHistoryEntity): Long

    @Query("DELETE FROM action_history")
    suspend fun clearAll()
}

@Dao
interface AuthorizedFolderDao {
    @Query("SELECT * FROM authorized_folders ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<AuthorizedFolderEntity>>

    @Query("SELECT * FROM authorized_folders ORDER BY addedAt DESC")
    suspend fun getAll(): List<AuthorizedFolderEntity>

    @Query("SELECT * FROM authorized_folders WHERE alias = :alias LIMIT 1")
    suspend fun getByAlias(alias: String): AuthorizedFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: AuthorizedFolderEntity)

    @Query("DELETE FROM authorized_folders WHERE alias = :alias")
    suspend fun deleteByAlias(alias: String)
}
