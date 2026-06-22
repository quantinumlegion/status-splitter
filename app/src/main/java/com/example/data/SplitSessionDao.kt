package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SplitSessionDao {
    @Query("SELECT * FROM split_sessions ORDER BY timestamp DESC")
    fun getAllSessions(): Flow<List<SplitSession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SplitSession)

    @Query("DELETE FROM split_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Int)

    @Query("DELETE FROM split_sessions")
    suspend fun clearAllHistory()
}
