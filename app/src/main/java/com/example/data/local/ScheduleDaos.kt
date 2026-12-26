package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM cached_schedules WHERE cacheKey = :cacheKey LIMIT 1")
    fun observeSchedule(cacheKey: String): Flow<CachedScheduleEntity?>

    @Query("SELECT * FROM cached_schedules WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getSchedule(cacheKey: String): CachedScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(entity: CachedScheduleEntity)

    @Query("DELETE FROM cached_schedules WHERE cacheKey = :cacheKey")
    suspend fun deleteSchedule(cacheKey: String)
}

@Dao
interface OutageHistoryDao {
    @Query(
        """
        SELECT * FROM outage_history
        WHERE regionId = :regionId
        ORDER BY startTimestampMillis DESC
        """
    )
    fun observeHistoryForRegion(regionId: String): Flow<List<OutageHistoryEntity>>

    @Query(
        """
        SELECT * FROM outage_history
        WHERE regionId = :regionId
        ORDER BY startTimestampMillis DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentHistoryForRegion(regionId: String, limit: Int = 5): List<OutageHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(records: List<OutageHistoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertManual(record: OutageHistoryEntity): Long

    @Query("DELETE FROM outage_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM outage_history WHERE regionId = :regionId")
    suspend fun clearForRegion(regionId: String)
}
