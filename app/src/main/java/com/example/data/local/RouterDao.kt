package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterDao {

    @Query("SELECT * FROM router_profiles ORDER BY lastConnectedAt DESC")
    fun observeProfiles(): Flow<List<RouterProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: RouterProfileEntity)

    @Query("DELETE FROM router_profiles WHERE id = :id")
    suspend fun deleteProfile(id: Int)

    @Query("SELECT * FROM dsl_snapshots ORDER BY recordedAt DESC LIMIT 30")
    fun observeRecentSnapshots(): Flow<List<DslSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: DslSnapshotEntity)

    @Query("DELETE FROM dsl_snapshots")
    suspend fun clearSnapshots()

    @Query("SELECT * FROM device_aliases")
    fun observeDeviceAliases(): Flow<List<DeviceAliasEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlias(alias: DeviceAliasEntity)
}
