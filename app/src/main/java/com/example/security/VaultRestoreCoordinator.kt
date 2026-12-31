package com.example.security

import android.content.Context
import android.net.Uri
import android.os.PowerManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VaultRestorePermissionPrompt(
    val itemTitle: String,
    val destinationLabel: String,
    val relativeFolder: String,
    val initialFolderUri: Uri?,
    val message: String
)

data class VaultRestoreTerminalEvent(
    val eventId: Long,
    val totalRequested: Int,
    val restoredCount: Int,
    val wasCancelled: Boolean,
    val lastSuccess: VaultRestoreResult.Success?,
    val failureMessages: List<String>
)

data class VaultRestoreUiState(
    val isRestoring: Boolean = false,
    val batchIndex: Int = 0,
    val batchTotal: Int = 0,
    val progress: VaultRestoreProgress? = null,
    val pendingPermissionRequest: VaultRestorePermissionPrompt? = null,
    val terminalEvent: VaultRestoreTerminalEvent? = null,
    val completedItemVersion: Long = 0L,
    val lastRestoredItemId: String? = null
)

/**
 * Application-scoped coordinator for Private Folder large-file restores.
 *
 * Keeps multi-GB streaming decryption and verification running safely in the background
 * across UI navigation, recomposition, configuration changes, and temporary app switches,
 * holding a partial wake lock only while active I/O is executing.
 */
object VaultRestoreCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(VaultRestoreUiState())
    val state: StateFlow<VaultRestoreUiState> = _state.asStateFlow()

    private val lock = Any()
    private var activeJob: Job? = null

    private var batchTotalCount: Int = 0
    private var restoredCountSoFar: Int = 0
    private var failureMessagesSoFar: MutableList<String> = mutableListOf()
    private var lastSuccessSoFar: VaultRestoreResult.Success? = null
    private var remainingQueueAfterPermission: List<VaultMediaItem> = emptyList()
    private var eventSeq: Long = 0L

    fun startRestore(
        context: Context,
        items: List<VaultMediaItem>,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ) {
        if (items.isEmpty()) return
        val appContext = context.applicationContext
        synchronized(lock) {
            if (_state.value.isRestoring || _state.value.pendingPermissionRequest != null) {
                return
            }
            batchTotalCount = items.size
            restoredCountSoFar = 0
            failureMessagesSoFar = mutableListOf()
            lastSuccessSoFar = null
            remainingQueueAfterPermission = emptyList()

            _state.update {
                it.copy(
                    isRestoring = true,
                    batchIndex = 1,
                    batchTotal = items.size,
                    progress = VaultRestoreProgress(
                        phase = VaultRestorePhase.PREPARING,
                        bytesProcessed = 0L,
                        totalBytes = items.first().sizeBytes,
                        fileName = items.first().title
                    ),
                    pendingPermissionRequest = null,
                    terminalEvent = null
                )
            }
            launchBatchLocked(appContext, items, dispatcher)
        }
    }

    fun resumeAfterFolderPermission(
        context: Context,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val queue = remainingQueueAfterPermission
            remainingQueueAfterPermission = emptyList()
            _state.update {
                it.copy(pendingPermissionRequest = null)
            }
            if (queue.isEmpty()) {
                emitTerminalLocked(wasCancelled = false)
                return
            }
            _state.update {
                it.copy(
                    isRestoring = true,
                    batchIndex = (batchTotalCount - queue.size + 1).coerceAtLeast(1),
                    batchTotal = batchTotalCount,
                    progress = VaultRestoreProgress(
                        phase = VaultRestorePhase.PREPARING,
                        bytesProcessed = 0L,
                        totalBytes = queue.first().sizeBytes,
                        fileName = queue.first().title
                    )
                )
            }
            launchBatchLocked(appContext, queue, dispatcher)
        }
    }

    fun dismissPermissionRequest(
        context: Context,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val prompt = _state.value.pendingPermissionRequest
            val queue = remainingQueueAfterPermission
            remainingQueueAfterPermission = emptyList()
            _state.update { it.copy(pendingPermissionRequest = null) }

            if (queue.isEmpty()) {
                if (prompt != null) {
                    failureMessagesSoFar.add("${prompt.itemTitle}: ${prompt.message}")
                }
                emitTerminalLocked(wasCancelled = false)
                return
            }

            val skippedItem = queue.first()
            failureMessagesSoFar.add(
                "${skippedItem.title}: ${prompt?.message ?: "Folder permission was not granted. Private copy was kept safe."}"
            )
            val tail = queue.drop(1)
            if (tail.isEmpty()) {
                emitTerminalLocked(wasCancelled = false)
            } else {
                _state.update {
                    it.copy(
                        isRestoring = true,
                        batchIndex = (batchTotalCount - tail.size + 1).coerceAtLeast(1),
                        batchTotal = batchTotalCount,
                        progress = VaultRestoreProgress(
                            phase = VaultRestorePhase.PREPARING,
                            bytesProcessed = 0L,
                            totalBytes = tail.first().sizeBytes,
                            fileName = tail.first().title
                        )
                    )
                }
                launchBatchLocked(appContext, tail, dispatcher)
            }
        }
    }

    fun cancelRestore() {
        synchronized(lock) {
            activeJob?.cancel()
            if (_state.value.pendingPermissionRequest != null && activeJob == null) {
                remainingQueueAfterPermission = emptyList()
                _state.update { it.copy(pendingPermissionRequest = null) }
                emitTerminalLocked(wasCancelled = true)
            }
        }
    }

    fun consumeTerminalEvent(eventId: Long) {
        _state.update { current ->
            if (current.terminalEvent?.eventId == eventId) {
                current.copy(terminalEvent = null)
            } else {
                current
            }
        }
    }

    private fun launchBatchLocked(
        appContext: Context,
        queue: List<VaultMediaItem>,
        dispatcher: CoroutineDispatcher
    ) {
        val vaultManager = PrivateVaultManager(appContext)
        activeJob = scope.launch(dispatcher) {
            var wakeLock: PowerManager.WakeLock? = null
            var pausedForPermission = false
            var wasCancelled = false

            try {
                wakeLock = runCatching {
                    val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MixVideo:VaultRestoreWakeLock")?.apply {
                        setReferenceCounted(false)
                        acquire(30L * 60L * 1000L)
                    }
                }.getOrNull()

                val completedBefore = (batchTotalCount - queue.size).coerceAtLeast(0)
                for ((idx, item) in queue.withIndex()) {
                    val currentStep = (completedBefore + idx + 1).coerceAtLeast(1)
                    _state.update {
                        it.copy(
                            batchIndex = currentStep,
                            batchTotal = batchTotalCount,
                            progress = VaultRestoreProgress(
                                phase = VaultRestorePhase.PREPARING,
                                bytesProcessed = 0L,
                                totalBytes = item.sizeBytes,
                                fileName = item.title
                            )
                        )
                    }

                    val outcome = vaultManager.restoreToOriginalFolder(
                        item = item,
                        onProgress = { progress ->
                            _state.update { cur -> cur.copy(progress = progress) }
                        }
                    )

                    when (outcome) {
                        is VaultRestoreResult.Success -> {
                            synchronized(lock) {
                                restoredCountSoFar++
                                lastSuccessSoFar = outcome
                            }
                            _state.update { cur ->
                                cur.copy(
                                    completedItemVersion = cur.completedItemVersion + 1L,
                                    lastRestoredItemId = item.id
                                )
                            }
                        }
                        is VaultRestoreResult.Cancelled -> {
                            wasCancelled = true
                            break
                        }
                        is VaultRestoreResult.NeedsFolderPermission -> {
                            synchronized(lock) {
                                remainingQueueAfterPermission = queue.subList(idx, queue.size)
                            }
                            pausedForPermission = true
                            _state.update { cur ->
                                cur.copy(
                                    isRestoring = false,
                                    progress = null,
                                    pendingPermissionRequest = VaultRestorePermissionPrompt(
                                        itemTitle = item.title,
                                        destinationLabel = outcome.destinationLabel,
                                        relativeFolder = outcome.relativeFolder,
                                        initialFolderUri = outcome.initialFolderUri,
                                        message = outcome.errorMessage
                                    )
                                )
                            }
                            break
                        }
                        is VaultRestoreResult.Failure -> {
                            synchronized(lock) {
                                failureMessagesSoFar.add("${item.title}: ${outcome.errorMessage}")
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                wasCancelled = true
            } catch (e: Exception) {
                synchronized(lock) {
                    failureMessagesSoFar.add(
                        e.localizedMessage ?: "Unexpected restore error. Private copy was kept safe."
                    )
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) {
                        wakeLock.release()
                    }
                }
                synchronized(lock) {
                    activeJob = null
                    if (!pausedForPermission) {
                        emitTerminalLocked(wasCancelled = wasCancelled)
                    }
                }
            }
        }
    }

    private fun emitTerminalLocked(wasCancelled: Boolean) {
        val total = batchTotalCount
        val restored = restoredCountSoFar
        val failures = failureMessagesSoFar.toList()
        val lastSuccess = lastSuccessSoFar

        batchTotalCount = 0
        restoredCountSoFar = 0
        failureMessagesSoFar = mutableListOf()
        lastSuccessSoFar = null
        remainingQueueAfterPermission = emptyList()

        eventSeq += 1L
        val event = if (total > 0 || failures.isNotEmpty() || wasCancelled) {
            VaultRestoreTerminalEvent(
                eventId = eventSeq,
                totalRequested = total,
                restoredCount = restored,
                wasCancelled = wasCancelled,
                lastSuccess = lastSuccess,
                failureMessages = failures
            )
        } else {
            null
        }

        _state.update {
            it.copy(
                isRestoring = false,
                batchIndex = 0,
                batchTotal = 0,
                progress = null,
                pendingPermissionRequest = null,
                terminalEvent = event
            )
        }
    }
}
