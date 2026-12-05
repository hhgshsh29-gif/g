package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BridgeApp
import com.example.bridge.accessibility.BridgeAccessibilityService
import com.example.bridge.docs.AgentsDocGenerator
import com.example.bridge.files.SafOperationResult
import com.example.bridge.service.BridgeRuntimeState
import com.example.bridge.service.PendingPrompt
import com.example.data.ActionHistoryEntity
import com.example.data.AuthorizedFolderEntity
import com.example.data.HardwarePermissionsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OsPermissionsSnapshot(
    val notificationsGranted: Boolean = false,
    val locationGranted: Boolean = false,
    val cameraGranted: Boolean = false
)

enum class BridgeTab {
    DASHBOARD,
    PERMISSIONS,
    AGENTS,
    HISTORY
}

class BridgeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BridgeApp
    private val runtime = app.runtime

    val runtimeState: StateFlow<BridgeRuntimeState> = runtime.state

    val accessibilityConnected: StateFlow<Boolean> = BridgeAccessibilityService.instance
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val authorizedFolders: StateFlow<List<AuthorizedFolderEntity>> = runtime.repository.authorizedFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val historyEntries: StateFlow<List<ActionHistoryEntity>> = runtime.repository.recentHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hardwarePermissions: StateFlow<HardwarePermissionsState> = runtime.repository.hardwarePermissions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HardwarePermissionsState())

    val activePrompt: StateFlow<PendingPrompt?> = runtime.promptManager.activePrompt

    val isTorchOn: StateFlow<Boolean> = runtime.hardware.isTorchOn

    val agentsMarkdown: StateFlow<String> = authorizedFolders
        .map { folders -> AgentsDocGenerator.generate(folders) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AgentsDocGenerator.generate(emptyList()))

    private val _osPermissions = MutableStateFlow(readOsPermissions())
    val osPermissions: StateFlow<OsPermissionsSnapshot> = _osPermissions.asStateFlow()

    private val _selectedTab = MutableStateFlow(BridgeTab.DASHBOARD)
    val selectedTab: StateFlow<BridgeTab> = _selectedTab.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val securityBlockedCount: StateFlow<Int> = historyEntries
        .map { list -> list.count { it.status == "BLOCKED" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val activeModuleCount: StateFlow<Int> = combine(
        accessibilityConnected,
        authorizedFolders,
        hardwarePermissions,
        osPermissions
    ) { acc, folders, hw, os ->
        var count = 0
        if (acc) count++
        if (folders.isNotEmpty()) count++
        if (hw.allowSensors) count++
        if (hw.allowLocation && os.locationGranted) count++
        if (hw.allowTorch && os.cameraGranted) count++
        count
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun selectTab(tab: BridgeTab) {
        _selectedTab.value = tab
    }

    fun refreshOsPermissions() {
        _osPermissions.value = readOsPermissions()
    }

    private fun readOsPermissions(): OsPermissionsSnapshot = OsPermissionsSnapshot(
        notificationsGranted = runtime.hardware.hasNotificationRuntimePermission(),
        locationGranted = runtime.hardware.hasLocationRuntimePermission(),
        cameraGranted = runtime.hardware.hasCameraRuntimePermission()
    )

    fun toggleBridge(enable: Boolean) {
        if (enable) {
            runtime.startBridge()
            runtime.state.value.lastError?.let { showMessage(it) }
        } else {
            runtime.stopAll("Ponte desligada pelo usuário")
            showMessage("Ponte desligada e token invalidado.")
        }
    }

    fun stopAllEmergency() {
        runtime.stopAll("Botão Parar tudo acionado no aplicativo")
        showMessage("Tudo parado: servidor encerrado, confirmações canceladas e lanterna desligada.")
    }

    fun rotateToken() {
        runtime.rotateToken()
        showMessage("Novo token aleatório gerado. O anterior foi revogado.")
    }

    fun setTokenRevealed(revealed: Boolean) {
        runtime.setTokenRevealed(revealed)
    }

    fun copySessionToken() {
        val token = runtime.state.value.sessionToken ?: return
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText("Token Ponte Local", token)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)
        showMessage("Token copiado como dado sensível (bloqueado para leitura via ponte).")
    }

    fun copyAgentsMarkdown() {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText("AGENTS.md", agentsMarkdown.value)
        clipboard.setPrimaryClip(clip)
        showMessage("AGENTS.md copiado para a área de transferência.")
    }

    fun exportAgentsMarkdown(uri: Uri) {
        viewModelScope.launch {
            try {
                app.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(agentsMarkdown.value.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                showMessage("Arquivo AGENTS.md salvo com sucesso.")
            } catch (e: Exception) {
                showMessage("Erro ao salvar AGENTS.md: ${e.message}")
            }
        }
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            when (val res = runtime.safFileManager.authorizeTreeUri(treeUri)) {
                is SafOperationResult.Success -> {
                    showMessage("Pasta autorizada como '${res.value.alias}'.")
                }
                is SafOperationResult.Error -> {
                    showMessage(res.message)
                }
            }
        }
    }

    fun revokeSafFolder(folder: AuthorizedFolderEntity) {
        viewModelScope.launch {
            runtime.safFileManager.revokeFolder(folder)
            showMessage("Permissão da pasta '${folder.alias}' revogada.")
        }
    }

    fun setAllowSensors(enabled: Boolean) {
        viewModelScope.launch {
            runtime.repository.setAllowSensors(enabled)
        }
    }

    fun setAllowLocation(enabled: Boolean) {
        viewModelScope.launch {
            runtime.repository.setAllowLocation(enabled)
        }
    }

    fun setAllowTorch(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                runtime.hardware.forceTorchOff()
            }
            runtime.repository.setAllowTorch(enabled)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            runtime.repository.clearHistory()
            showMessage("Histórico limpo.")
        }
    }

    fun approveActiveFileConfirmation(approved: Boolean) {
        val prompt = activePrompt.value as? PendingPrompt.FileConfirmation ?: return
        runtime.promptManager.resolveFileConfirmation(prompt.id, approved)
    }

    fun selectActiveDialogOption(index: Int?) {
        val prompt = activePrompt.value as? PendingPrompt.ThreeOptionDialog ?: return
        runtime.promptManager.resolveThreeOptionDialog(prompt.id, index)
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeMessage() {
        _snackbarMessage.value = null
    }
}
