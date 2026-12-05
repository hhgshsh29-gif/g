package com.example.bridge.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.bridge.device.DeviceHardwareController
import com.example.bridge.files.SafFileManager
import com.example.bridge.http.BridgeRequestRouter
import com.example.bridge.http.LocalHttpServer
import com.example.bridge.security.BridgeSecurityPolicy
import com.example.data.ActionCategory
import com.example.data.ActionStatus
import com.example.data.BridgeDatabase
import com.example.data.BridgePreferences
import com.example.data.BridgeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BridgeRuntimeState(
    val isRunning: Boolean = false,
    val sessionToken: String? = null,
    val isTokenRevealed: Boolean = false,
    val sessionActionCount: Int = 0,
    val lastError: String? = null
)

class BridgeRuntime(private val context: Context) {
    private val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database = BridgeDatabase.getInstance(context)
    private val preferences = BridgePreferences(context)
    val repository = BridgeRepository(
        historyDao = database.actionHistoryDao(),
        folderDao = database.authorizedFolderDao(),
        preferences = preferences
    )
    val safFileManager = SafFileManager(context, repository)
    val hardware = DeviceHardwareController(context)
    val promptManager = PendingPromptManager()

    private val _state = MutableStateFlow(BridgeRuntimeState())
    val state: StateFlow<BridgeRuntimeState> = _state.asStateFlow()

    private val router = BridgeRequestRouter(
        context = context,
        repository = repository,
        safFileManager = safFileManager,
        hardware = hardware,
        promptManager = promptManager,
        activeTokenProvider = { _state.value.sessionToken },
        isTokenRevealedProvider = { _state.value.isTokenRevealed },
        onMutatingActionRecorded = {
            val nextCount = _state.value.sessionActionCount + 1
            _state.value = _state.value.copy(sessionActionCount = nextCount)
            if (_state.value.isRunning) {
                BridgeForegroundService.refreshNotification(context, nextCount)
            }
        }
    )

    private val server = LocalHttpServer(
        port = LocalHttpServer.DEFAULT_PORT,
        handler = { req -> router.handle(req) }
    )

    fun startBridge() {
        if (_state.value.isRunning) return
        val newToken = BridgeSecurityPolicy.generateToken()
        try {
            server.start()
            _state.value = BridgeRuntimeState(
                isRunning = true,
                sessionToken = newToken,
                isTokenRevealed = false,
                sessionActionCount = 0,
                lastError = null
            )
            val intent = Intent(context, BridgeForegroundService::class.java).apply {
                action = BridgeForegroundService.ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
            runtimeScope.launch {
                repository.recordAction(
                    method = "SYS",
                    endpoint = "127.0.0.1:3090",
                    category = ActionCategory.SYSTEM,
                    summary = "Ponte iniciada em 127.0.0.1:3090",
                    status = ActionStatus.EXECUTED,
                    details = "Novo token aleatório gerado para esta sessão."
                )
            }
        } catch (e: Exception) {
            server.stop()
            _state.value = _state.value.copy(
                isRunning = false,
                sessionToken = null,
                lastError = "Falha ao iniciar servidor em 127.0.0.1:3090: ${e.message}"
            )
        }
    }

    fun rotateToken() {
        if (!_state.value.isRunning) return
        val rotated = BridgeSecurityPolicy.generateToken()
        _state.value = _state.value.copy(
            sessionToken = rotated,
            isTokenRevealed = false
        )
        runtimeScope.launch {
            repository.recordAction(
                method = "SYS",
                endpoint = "/auth/token",
                category = ActionCategory.SECURITY,
                summary = "Token da sessão rotacionado",
                status = ActionStatus.EXECUTED,
                details = "O token anterior foi invalidado imediatamente."
            )
        }
    }

    fun setTokenRevealed(revealed: Boolean) {
        _state.value = _state.value.copy(isTokenRevealed = revealed)
    }

    fun stopAll(reason: String = "Ponte encerrada pelo usuário") {
        val wasRunning = _state.value.isRunning
        promptManager.cancelAll()
        hardware.forceTorchOff()
        server.stop()
        BridgeNotifications.clearPromptNotification(context)

        _state.value = BridgeRuntimeState(
            isRunning = false,
            sessionToken = null,
            isTokenRevealed = false,
            sessionActionCount = 0,
            lastError = null
        )

        context.stopService(Intent(context, BridgeForegroundService::class.java))

        if (wasRunning) {
            runtimeScope.launch {
                repository.recordAction(
                    method = "SYS",
                    endpoint = "STOP_ALL",
                    category = ActionCategory.SYSTEM,
                    summary = "Parar tudo acionado",
                    status = ActionStatus.STOPPED,
                    details = reason
                )
            }
        }
    }
}
