package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "action_history")
data class ActionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val method: String,
    val endpoint: String,
    val category: String,
    val summary: String,
    val status: String,
    val details: String = ""
)

@Entity(tableName = "authorized_folders")
data class AuthorizedFolderEntity(
    @PrimaryKey val alias: String,
    val treeUri: String,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis()
)

object ActionStatus {
    const val EXECUTED = "EXECUTED"
    const val CONFIRMED = "CONFIRMED"
    const val DENIED = "DENIED"
    const val BLOCKED = "BLOCKED"
    const val STOPPED = "STOPPED"
    const val ERROR = "ERROR"
}

object ActionCategory {
    const val SCREEN = "SCREEN"
    const val DEVICE = "DEVICE"
    const val FILES = "FILES"
    const val HARDWARE = "HARDWARE"
    const val SECURITY = "SECURITY"
    const val SYSTEM = "SYSTEM"
}
