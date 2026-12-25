package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "router_profiles")
data class RouterProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val label: String,
    val host: String,
    val username: String,
    val ispCode: String,
    val protocolName: String,
    val preferHttps: Boolean,
    val modelName: String,
    val lastSoftwareVersion: String,
    val lastConnectedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "dsl_snapshots")
data class DslSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val routerHost: String,
    val routerModel: String,
    val downstreamKbps: Int,
    val upstreamKbps: Int,
    val maxDownKbps: Int,
    val snrDownDb: Double,
    val attenuationDownDb: Double,
    val crcErrorsDown: Int,
    val stabilityScore: Int,
    val isDemo: Boolean = false,
    val recordedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "device_aliases")
data class DeviceAliasEntity(
    @PrimaryKey val macAddress: String,
    val customName: String,
    val isBlocked: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
