package com.example.bridge.service

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

sealed class PendingPrompt {
    abstract val id: String

    data class FileConfirmation(
        override val id: String,
        val actionType: String, // "WRITE" or "DELETE"
        val folderAlias: String,
        val path: String,
        val preview: String,
        val deferred: CompletableDeferred<Boolean>
    ) : PendingPrompt()

    data class ThreeOptionDialog(
        override val id: String,
        val title: String,
        val message: String,
        val options: List<String>,
        val deferred: CompletableDeferred<DialogResult>
    ) : PendingPrompt()
}

data class DialogResult(
    val selectedIndex: Int? = null,
    val selectedOption: String? = null,
    val cancelled: Boolean = false,
    val timedOut: Boolean = false
)

enum class FileConfirmationOutcome {
    APPROVED,
    DENIED,
    TIMED_OUT
}

class PendingPromptManager {
    private val mutex = Mutex()
    private val _activePrompt = MutableStateFlow<PendingPrompt?>(null)
    val activePrompt: StateFlow<PendingPrompt?> = _activePrompt.asStateFlow()

    suspend fun requestFileConfirmation(
        actionType: String,
        folderAlias: String,
        path: String,
        preview: String,
        onShowNotification: (PendingPrompt.FileConfirmation) -> Unit,
        onClearNotification: (String) -> Unit,
        timeoutMs: Long = 60_000L
    ): FileConfirmationOutcome {
        return mutex.withLock {
            val id = UUID.randomUUID().toString()
            val deferred = CompletableDeferred<Boolean>()
            val prompt = PendingPrompt.FileConfirmation(
                id = id,
                actionType = actionType,
                folderAlias = folderAlias,
                path = path,
                preview = preview.take(280),
                deferred = deferred
            )
            _activePrompt.value = prompt
            onShowNotification(prompt)
            try {
                val result = withTimeoutOrNull(timeoutMs) { deferred.await() }
                when (result) {
                    true -> FileConfirmationOutcome.APPROVED
                    false -> FileConfirmationOutcome.DENIED
                    null -> FileConfirmationOutcome.TIMED_OUT
                }
            } finally {
                if (_activePrompt.value?.id == id) {
                    _activePrompt.value = null
                }
                onClearNotification(id)
            }
        }
    }

    suspend fun requestThreeOptionDialog(
        title: String,
        message: String,
        options: List<String>,
        onShowNotification: (PendingPrompt.ThreeOptionDialog) -> Unit,
        onClearNotification: (String) -> Unit,
        timeoutMs: Long = 60_000L
    ): DialogResult {
        return mutex.withLock {
            val id = UUID.randomUUID().toString()
            val deferred = CompletableDeferred<DialogResult>()
            val normalizedOptions = options.take(3)
            val prompt = PendingPrompt.ThreeOptionDialog(
                id = id,
                title = title,
                message = message,
                options = normalizedOptions,
                deferred = deferred
            )
            _activePrompt.value = prompt
            onShowNotification(prompt)
            try {
                withTimeoutOrNull(timeoutMs) { deferred.await() }
                    ?: DialogResult(cancelled = true, timedOut = true)
            } finally {
                if (_activePrompt.value?.id == id) {
                    _activePrompt.value = null
                }
                onClearNotification(id)
            }
        }
    }

    fun resolveFileConfirmation(promptId: String?, approved: Boolean) {
        val current = _activePrompt.value as? PendingPrompt.FileConfirmation ?: return
        if (promptId == null || current.id == promptId) {
            current.deferred.complete(approved)
        }
    }

    fun resolveThreeOptionDialog(promptId: String?, selectedIndex: Int?) {
        val current = _activePrompt.value as? PendingPrompt.ThreeOptionDialog ?: return
        if (promptId == null || current.id == promptId) {
            if (selectedIndex == null || selectedIndex !in current.options.indices) {
                current.deferred.complete(DialogResult(cancelled = true))
            } else {
                current.deferred.complete(
                    DialogResult(
                        selectedIndex = selectedIndex,
                        selectedOption = current.options[selectedIndex],
                        cancelled = false
                    )
                )
            }
        }
    }

    fun cancelAll() {
        when (val current = _activePrompt.value) {
            is PendingPrompt.FileConfirmation -> current.deferred.complete(false)
            is PendingPrompt.ThreeOptionDialog -> current.deferred.complete(DialogResult(cancelled = true))
            null -> Unit
        }
        _activePrompt.value = null
    }
}
