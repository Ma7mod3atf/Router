package com.example.data.local

import kotlinx.coroutines.flow.Flow

class RouterRepository(private val dao: RouterDao) {
    val profiles: Flow<List<RouterProfileEntity>> = dao.observeProfiles()
    val recentSnapshots: Flow<List<DslSnapshotEntity>> = dao.observeRecentSnapshots()
    val deviceAliases: Flow<List<DeviceAliasEntity>> = dao.observeDeviceAliases()

    suspend fun saveProfile(profile: RouterProfileEntity) = dao.upsertProfile(profile)
    suspend fun deleteProfile(id: Int) = dao.deleteProfile(id)
    suspend fun recordSnapshot(snapshot: DslSnapshotEntity) = dao.insertSnapshot(snapshot)
    suspend fun clearSnapshots() = dao.clearSnapshots()
    suspend fun saveAlias(mac: String, customName: String, isBlocked: Boolean) {
        dao.upsertAlias(
            DeviceAliasEntity(
                macAddress = mac.uppercase(),
                customName = customName.trim(),
                isBlocked = isBlocked,
                updatedAt = System.currentTimeMillis()
            )
        )
    }
}
