package com.deepsurvey.ai.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile_entries ORDER BY category ASC, key ASC")
    fun observeAll(): Flow<List<ProfileEntry>>

    @Query("SELECT * FROM profile_entries ORDER BY category ASC, key ASC")
    suspend fun getAll(): List<ProfileEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ProfileEntry): Long

    @Update
    suspend fun update(entry: ProfileEntry)

    @Delete
    suspend fun delete(entry: ProfileEntry)

    @Query("SELECT COUNT(*) FROM profile_entries")
    suspend fun count(): Int
}
