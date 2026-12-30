package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val uuidOffline: String,
    val avatarUri: String? = null,
    val accountType: String = "local_offline",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "instances")
data class InstanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val minecraftVersion: String,
    val loaderType: String, // VANILLA, FABRIC, FORGE, NEOFORGE, OPTIFINE
    val loaderVersion: String = "",
    val rendererId: String,
    val javaRuntimeId: String,
    val allocatedRamMb: Int,
    val resolutionScalePercent: Int = 75,
    val customJvmArgs: String = "",
    val folderName: String,
    val lastPlayedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)
