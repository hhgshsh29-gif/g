package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class BridgeRepository(
    private val historyDao: ActionHistoryDao,
    private val folderDao: AuthorizedFolderDao,
    private val preferences: BridgePreferences
) {
    val recentHistory: Flow<List<ActionHistoryEntity>> = historyDao.observeRecent()
    val authorizedFolders: Flow<List<AuthorizedFolderEntity>> = folderDao.observeAll()
    val hardwarePermissions: Flow<HardwarePermissionsState> = preferences.hardwarePermissions

    suspend fun recordAction(
        method: String,
        endpoint: String,
        category: String,
        summary: String,
        status: String,
        details: String = ""
    ) {
        historyDao.insert(
            ActionHistoryEntity(
                method = method,
                endpoint = endpoint,
                category = category,
                summary = summary,
                status = status,
                details = details.take(400)
            )
        )
    }

    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun getFolders(): List<AuthorizedFolderEntity> = folderDao.getAll()

    suspend fun getFolderByAlias(alias: String): AuthorizedFolderEntity? = folderDao.getByAlias(alias)

    suspend fun upsertFolder(folder: AuthorizedFolderEntity) = folderDao.upsert(folder)

    suspend fun removeFolder(alias: String) = folderDao.deleteByAlias(alias)

    suspend fun getCurrentHardwarePermissions(): HardwarePermissionsState =
        preferences.hardwarePermissions.first()

    suspend fun setAllowSensors(enabled: Boolean) = preferences.setAllowSensors(enabled)
    suspend fun setAllowLocation(enabled: Boolean) = preferences.setAllowLocation(enabled)
    suspend fun setAllowTorch(enabled: Boolean) = preferences.setAllowTorch(enabled)
}
