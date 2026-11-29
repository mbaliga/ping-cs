package com.asoc.ping.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.asoc.ping.data.db.entities.SourceHealthEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceHealthDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(row: SourceHealthEntity)
    @Query("SELECT * FROM source_health WHERE sourceKey = :key") suspend fun find(key: String): SourceHealthEntity?
    @Query("SELECT * FROM source_health ORDER BY sourceKey") fun observeAll(): Flow<List<SourceHealthEntity>>
    @Query("DELETE FROM source_health WHERE sourceKey = :key") suspend fun delete(key: String)
}
