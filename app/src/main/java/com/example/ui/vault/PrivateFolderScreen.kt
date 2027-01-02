package com.example.ui.vault

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.LruCache
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.model.formatDuration
import com.example.data.model.formatFileSize
import com.example.security.PinCheckResult
import com.example.security.PrivateVaultManager
import com.example.security.PublicDeleteOutcome
import com.example.security.VaultImportMode
import com.example.security.VaultImportPhase
import com.example.security.VaultImportProgress
import com.example.security.VaultImportResult
import com.example.security.VaultMediaItem
import com.example.security.VaultRenameResult
import com.example.security.VaultRestoreCoordinator
import com.example.security.VaultRestorePhase
import com.example.security.VaultRestoreProgress
import com.example.ui.components.MultiSelectBottomActionBar
import com.example.ui.components.MultiSelectTopBar
import com.example.ui.components.RenameMediaDialog
import com.example.ui.components.SelectionCheckBadge
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueGlow
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassBorderActiveBrush
import com.example.ui.theme.GlassBorderBrush
import com.example.ui.theme.GlassBorderSubtleBrush
import com.example.ui.theme.MixBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.ui.theme.screen3DEnter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Composable
fun PrivateFolderScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val theme = com.example.ui.theme.LocalThemeColors.current
    val coroutineScope = rememberCoroutineScope()
    val vaultManager = remember { PrivateVaultManager(context) }
    val thumbnailCache = remember { LruCache<String, ImageBitmap>(16) }
    val thumbnailSemaphore = remember { Semaphore(2) }
    val inFlightThumbnails = remember { ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>() }
    val failedThumbnailKeys = remember { ConcurrentHashMap.newKeySet<String>() }

    fun clearTempFilesAsync() {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { vaultManager.clearTempFiles() }
        }
    }

    // Screen Security: Block screenshots & screen recording with FLAG_SECURE
    DisposableEffect(Unit) {
        val activity = context as? Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            thumbnailCache.evictAll()
            failedThumbnailKeys.clear()
            clearTempFilesAsync()
        }
    }

    var isUnlocked by remember { mutableStateOf(false) }
    var isPinConfigured by remember { mutableStateOf(vaultManager.isPinConfigured()) }
    var enteredPin by remember { mutableStateOf("") }
    var firstEnteredPin by remember { mutableStateOf("") }
    var isConfirmingPin by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableIntStateOf(vaultManager.getRemainingLockoutSeconds()) }

    var vaultItems by remember { mutableStateOf<List<VaultMediaItem>>(emptyList()) }
    var selectedFilterTab by remember { mutableIntStateOf(0) } // 0: All, 1: Videos, 2: Audios
    var isImporting by remember { mutableStateOf(false) }
    var isSwitchingVaultVideo by remember { mutableStateOf(false) }
    val restoreState by VaultRestoreCoordinator.state.collectAsState()
    val isRestoring = restoreState.isRestoring
    val restoreProgress = restoreState.progress
    val restoreBatchIndex = restoreState.batchIndex
    val restoreBatchTotal = restoreState.batchTotal
    var isExternalPickerActive by remember { mutableStateOf(false) }
    var selectedImportMode by remember { mutableStateOf(VaultImportMode.MOVE_TO_PRIVATE) }
    var importProgress by remember { mutableStateOf<VaultImportProgress?>(null) }
    var importBatchIndex by remember { mutableIntStateOf(0) }
    var importBatchTotal by remember { mutableIntStateOf(0) }
    var importBatchSucceeded by remember { mutableIntStateOf(0) }
    var importBatchFailures by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingImportQueue by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var activeImportJob by remember { mutableStateOf<Job?>(null) }
    var pendingReadOnlyCopyItem by remember { mutableStateOf<VaultMediaItem?>(null) }
    var pendingReadOnlyReason by remember { mutableStateOf("") }
    var importSummaryMessage by remember { mutableStateOf<String?>(null) }
    var activePlaybackItem by remember { mutableStateOf<VaultMediaItem?>(null) }
    var playbackTempFile by remember { mutableStateOf<File?>(null) }
    var itemPendingDelete by remember { mutableStateOf<VaultMediaItem?>(null) }
    var bulkPendingDelete by remember { mutableStateOf<List<VaultMediaItem>>(emptyList()) }
    var itemPendingInfo by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemPendingRename by remember { mutableStateOf<VaultMediaItem?>(null) }
    var renameError by remember { mutableStateOf<String?>(null) }
    var selectedItemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode by remember { derivedStateOf { selectedItemIds.isNotEmpty() } }
    var pendingConsentTargetUri by remember { mutableStateOf<Uri?>(null) }
    var pendingConsentItemId by remember { mutableStateOf<String?>(null) }
    var publicDeleteWarningMessage by remember { mutableStateOf<String?>(null) }
    var restoreErrorMessage by remember { mutableStateOf<String?>(null) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    // Keep screen awake during long multi-GB encryption or restore streams
    DisposableEffect(isImporting, isRestoring) {
        val activity = context as? Activity
        if (isImporting || isRestoring) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Auto-lock when activity genuinely goes to background (ON_STOP),
    // but NOT while a system picker, folder picker, consent dialog, or active import/restore is running.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val currentRestore = VaultRestoreCoordinator.state.value
            if (event == Lifecycle.Event.ON_STOP &&
                !isExternalPickerActive &&
                !isImporting &&
                !isSwitchingVaultVideo &&
                !currentRestore.isRestoring &&
                currentRestore.pendingPermissionRequest == null &&
                pendingConsentItemId == null
            ) {
                isUnlocked = false
                enteredPin = ""
                errorMessage = null
                activePlaybackItem = null
                playbackTempFile = null
                itemPendingInfo = null
                itemPendingRename = null
                bulkPendingDelete = emptyList()
                selectedItemIds = emptySet()
                thumbnailCache.evictAll()
                failedThumbnailKeys.clear()
                clearTempFilesAsync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Lockout countdown timer
    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            delay(1000L)
            lockoutSeconds = vaultManager.getRemainingLockoutSeconds()
        }
    }

    // Function to reload vault items off the main thread
    fun loadItems() {
        coroutineScope.launch {
            val items = withContext(Dispatchers.IO) { vaultManager.getVaultItems() }
            vaultItems = items
        }
    }

    LaunchedEffect(isUnlocked) {
        if (isUnlocked) {
            loadItems()
        }
    }

    LaunchedEffect(restoreState.completedItemVersion) {
        if (restoreState.completedItemVersion > 0L) {
            restoreState.lastRestoredItemId?.let { restoredId ->
                thumbnailCache.remove(restoredId)
                failedThumbnailKeys.removeIf { it.startsWith("$restoredId:") }
            }
            if (isUnlocked) {
                loadItems()
            }
        }
    }

    LaunchedEffect(restoreState.terminalEvent?.eventId) {
        val event = restoreState.terminalEvent ?: return@LaunchedEffect
        VaultRestoreCoordinator.consumeTerminalEvent(event.eventId)
        selectedItemIds = emptySet()
        if (isUnlocked) {
            loadItems()
        }
        when {
            event.wasCancelled -> {
                val msg = if (event.restoredCount > 0) {
                    "${strings.formatBulkRestored(event.restoredCount, event.totalRequested)} Remaining private files kept safe."
                } else {
                    "Restore cancelled. Private files kept safe."
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            event.failureMessages.isEmpty() && event.restoredCount == 1 && event.lastSuccess != null -> {
                Toast.makeText(
                    context,
                    strings.formatRestoredItemDetails(
                        event.lastSuccess.displayName,
                        formatFileSize(event.lastSuccess.sizeBytes),
                        event.lastSuccess.destinationLabel
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
            event.failureMessages.isEmpty() && event.restoredCount > 0 -> {
                Toast.makeText(
                    context,
                    strings.formatBulkRestored(event.restoredCount, event.totalRequested),
                    Toast.LENGTH_LONG
                ).show()
            }
            event.failureMessages.isNotEmpty() -> {
                restoreErrorMessage = if (event.restoredCount > 0) {
                    "${strings.formatBulkRestored(event.restoredCount, event.totalRequested)}\n\n• " +
                        event.failureMessages.joinToString("\n• ")
                } else {
                    event.failureMessages.joinToString("\n\n• ")
                }
            }
        }
    }

    fun triggerBiometricPrompt() {
        if (!isPinConfigured) {
            Toast.makeText(context, strings.configurePinFirst, Toast.LENGTH_SHORT).show()
            return
        }
        if (lockoutSeconds > 0) {
            Toast.makeText(context, strings.vaultTempLockedWait, Toast.LENGTH_SHORT).show()
            return
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    val biometricManager = context.getSystemService(android.hardware.biometrics.BiometricManager::class.java)
                    val canAuth = biometricManager?.canAuthenticate(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
                    )
                    if (canAuth == android.hardware.biometrics.BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
                        Toast.makeText(context, strings.noFingerprintEnrolled, Toast.LENGTH_SHORT).show()
                        return
                    } else if (canAuth == android.hardware.biometrics.BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE) {
                        Toast.makeText(context, strings.biometricHardwareUnavailable, Toast.LENGTH_SHORT).show()
                        return
                    }
                }

                val cancellationSignal = android.os.CancellationSignal()
                val prompt = android.hardware.biometrics.BiometricPrompt.Builder(context)
                    .setTitle(strings.biometricTitle)
                    .setSubtitle(strings.biometricSubtitle)
                    .setDescription(strings.biometricDescription)
                    .setNegativeButton(strings.usePin, context.mainExecutor) { _, _ ->
                        cancellationSignal.cancel()
                    }
                    .build()

                prompt.authenticate(
                    cancellationSignal,
                    context.mainExecutor,
                    object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                            super.onAuthenticationSucceeded(result)
                            vaultManager.unlockByBiometric()
                            isUnlocked = true
                            errorMessage = null
                            Toast.makeText(context, strings.fingerprintVerified, Toast.LENGTH_SHORT).show()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            super.onAuthenticationError(errorCode, errString)
                            if (errorCode != android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                                errorCode != android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                            ) {
                                errorMessage = errString?.toString() ?: strings.biometricFailed
                                Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
                            }
                        }

                        override fun onAuthenticationFailed() {
                            super.onAuthenticationFailed()
                            errorMessage = strings.fingerprintNotRecognized
                        }
                    }
                )
            } catch (e: Exception) {
                com.example.security.SafeLog.w("PrivateFolderScreen", "Biometric prompt error", e)
                Toast.makeText(context, strings.formatBiometricError(e.message ?: strings.unknown), Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, strings.biometricNotSupportedVersion, Toast.LENGTH_SHORT).show()
        }
    }

    var showImportSourceDialog by remember { mutableStateOf(false) }

    var finishBatchCallback by remember { mutableStateOf<() -> Unit>({}) }
    var processNextInQueueRef by remember { mutableStateOf<(List<Uri>, VaultImportMode) -> Unit>({ _, _ -> }) }

    val finalizeImportBatch: () -> Unit = {
        val succeeded = importBatchSucceeded
        val failures = importBatchFailures
        val total = importBatchTotal
        isImporting = false
        importProgress = null
        activeImportJob = null
        pendingImportQueue = emptyList()
        importBatchIndex = 0
        importBatchTotal = 0
        importBatchSucceeded = 0
        importBatchFailures = emptyList()
        loadItems()

        if (total > 0) {
            when {
                failures.isEmpty() && succeeded > 0 -> {
                    val label = if (selectedImportMode == VaultImportMode.IMPORT_AS_COPY) {
                        if (succeeded == 1) strings.encryptedCopySavedVault
                        else strings.formatEncryptedCopiesSaved(succeeded)
                    } else {
                        if (succeeded == 1) strings.encryptedHiddenFromApps
                        else strings.formatFilesEncryptedHidden(succeeded)
                    }
                    Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
                }
                failures.isNotEmpty() -> {
                    val header = if (succeeded > 0) {
                        strings.formatImportedXofYCouldNot(succeeded, total)
                    } else {
                        strings.importFailedHeader
                    }
                    importSummaryMessage = "$header\n" + failures.joinToString("\n• ", prefix = "• ")
                }
            }
        }
    }
    finishBatchCallback = finalizeImportBatch

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        isExternalPickerActive = false
        val target = pendingConsentTargetUri
        val itemId = pendingConsentItemId
        pendingConsentTargetUri = null
        pendingConsentItemId = null
        val remaining = pendingImportQueue
        pendingImportQueue = emptyList()

        coroutineScope.launch {
            if (activityResult.resultCode == Activity.RESULT_OK && target != null) {
                withContext(Dispatchers.IO) {
                    vaultManager.confirmPublicOriginalRemoved(target, null, itemId)
                }
                importBatchSucceeded += 1
                loadItems()
            } else {
                if (itemId != null) {
                    withContext(Dispatchers.IO) {
                        vaultManager.rollbackUnremovedImport(itemId)
                    }
                    loadItems()
                }
                importBatchFailures = importBatchFailures + strings.systemPermissionDeclined
            }

            if (remaining.isNotEmpty()) {
                processNextInQueueRef(remaining, selectedImportMode)
            } else {
                finishBatchCallback()
            }
        }
    }

    val folderPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        isExternalPickerActive = false
        if (treeUri != null && vaultManager.persistFolderTreeGrant(treeUri)) {
            VaultRestoreCoordinator.resumeAfterFolderPermission(context)
        } else {
            VaultRestoreCoordinator.dismissPermissionRequest(context)
        }
    }

    val performRestoreBulk: (List<VaultMediaItem>) -> Unit = { items ->
        if (items.isNotEmpty()) {
            VaultRestoreCoordinator.startRestore(context, items)
        }
    }

    val performRestoreOriginal: (VaultMediaItem) -> Unit = { item ->
        performRestoreBulk(listOf(item))
    }

    val processImportQueue: (List<Uri>, VaultImportMode) -> Unit = { queue, mode ->
        if (queue.isEmpty()) {
            finishBatchCallback()
        } else {
            isImporting = true
            val job = coroutineScope.launch {
                var idx = 0
                while (idx < queue.size) {
                    val uri = queue[idx]
                    val remainingAfter = if (idx + 1 < queue.size) queue.subList(idx + 1, queue.size) else emptyList()
                    importBatchIndex = (importBatchTotal - remainingAfter.size).coerceAtLeast(1)

                    when (val result = vaultManager.importMedia(
                        uri = uri,
                        importMode = mode,
                        onProgress = { progress ->
                            importProgress = progress
                        }
                    )) {
                        is VaultImportResult.Success -> {
                            when (val del = result.publicDeleteOutcome) {
                                is PublicDeleteOutcome.Deleted,
                                is PublicDeleteOutcome.PreservedAsCopy -> {
                                    importBatchSucceeded += 1
                                    loadItems()
                                }
                                is PublicDeleteOutcome.RequiresUserConsent -> {
                                    pendingConsentTargetUri = del.targetUri
                                    pendingConsentItemId = result.item.id
                                    pendingImportQueue = remainingAfter
                                    isImporting = false
                                    importProgress = null
                                    activeImportJob = null
                                    isExternalPickerActive = true
                                    try {
                                        deleteConsentLauncher.launch(
                                            IntentSenderRequest.Builder(del.intentSender).build()
                                        )
                                    } catch (_: Exception) {
                                        isExternalPickerActive = false
                                        pendingConsentTargetUri = null
                                        pendingConsentItemId = null
                                        withContext(Dispatchers.IO) {
                                            vaultManager.rollbackUnremovedImport(result.item.id)
                                        }
                                        importBatchFailures = importBatchFailures +
                                            strings.formatCouldNotRequestDeletePerm(result.item.title)
                                        if (remainingAfter.isNotEmpty()) {
                                            processNextInQueueRef(remainingAfter, mode)
                                        } else {
                                            finishBatchCallback()
                                        }
                                    }
                                    return@launch
                                }
                                is PublicDeleteOutcome.Failed -> {
                                    pendingReadOnlyCopyItem = result.item
                                    pendingReadOnlyReason = del.reason
                                    pendingImportQueue = remainingAfter
                                    isImporting = false
                                    importProgress = null
                                    activeImportJob = null
                                    return@launch
                                }
                            }
                        }
                        is VaultImportResult.Cancelled -> {
                            isImporting = false
                            importProgress = null
                            activeImportJob = null
                            pendingImportQueue = emptyList()
                            importBatchTotal = 0
                            importBatchIndex = 0
                            importBatchSucceeded = 0
                            importBatchFailures = emptyList()
                            loadItems()
                            Toast.makeText(context, strings.importCancelledRemainingUntouched, Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        is VaultImportResult.Failure -> {
                            importBatchFailures = importBatchFailures + result.errorMessage
                        }
                    }
                    idx++
                }
                finishBatchCallback()
            }
            activeImportJob = job
        }
    }
    processNextInQueueRef = processImportQueue

    val handleImportUris: (List<Uri>) -> Unit = { uris ->
        isExternalPickerActive = false
        val uniqueUris = uris.distinct()
        if (uniqueUris.isNotEmpty()) {
            importBatchTotal = uniqueUris.size
            importBatchIndex = 1
            importBatchSucceeded = 0
            importBatchFailures = emptyList()
            importProgress = null
            processImportQueue(uniqueUris, selectedImportMode)
        }
    }

    // Modern Android Multi-Video Photo Picker launcher (zero-permission)
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(25),
        onResult = handleImportUris
    )

    // Storage Access Framework Multi-Document Picker (Internal Storage, Downloads, WhatsApp, SD Card)
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = handleImportUris
    )

    // System Multi-Content Picker fallback
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
        onResult = handleImportUris
    )

    BackHandler {
        if (isRestoring) {
            Toast.makeText(context, strings.restoreInProgressBackNotice, Toast.LENGTH_SHORT).show()
        } else if (activePlaybackItem != null) {
            activePlaybackItem = null
            playbackTempFile = null
            clearTempFilesAsync()
        } else if (isSelectionMode) {
            selectedItemIds = emptySet()
        } else if (isUnlocked) {
            // Lock and exit
            isUnlocked = false
            thumbnailCache.evictAll()
            failedThumbnailKeys.clear()
            onBack()
        } else {
            onBack()
        }
    }

    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val statusBarTopInset = WindowInsets.statusBarsIgnoringVisibility
        .union(WindowInsets.statusBars)
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)
        .asPaddingValues()
        .calculateTopPadding()
    val safeTopPadding = if (statusBarTopInset > 0.dp) statusBarTopInset else 32.dp
    val horizontalSafeInsets = if (isLandscape) {
        WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(WindowInsetsSides.Horizontal)
    } else {
        WindowInsets(0, 0, 0, 0)
    }

    GlassBackground(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(horizontalSafeInsets)
                .navigationBarsPadding()
                .imePadding()
                .padding(top = safeTopPadding),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (isRestoring) {
                                Toast.makeText(context, strings.restoreInProgressBackNotice, Toast.LENGTH_SHORT).show()
                            } else {
                                if (isUnlocked) {
                                    isUnlocked = false
                                }
                                onBack()
                            }
                        },
                        modifier = Modifier.press3D(style = Press3DStyle.ICON)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .then(
                                    if (theme.isPremiumLight) {
                                        Modifier.shadow(
                                            elevation = 3.dp,
                                            shape = CircleShape,
                                            ambientColor = Color(0x120F1B2D),
                                            spotColor = Color(0x160F1B2D)
                                        )
                                    } else Modifier
                                )
                                .clip(CircleShape)
                                .background(if (theme.isDark) Color(0xFF1E2433) else if (theme.isPremiumLight) Color.White else Color(0xFFF1F5F9))
                                .border(1.dp, theme.border, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back,
                                tint = theme.textPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = strings.privateVault,
                                color = theme.textPrimary,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (isUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                contentDescription = null,
                                tint = if (isUnlocked) {
                                    if (theme.isPremiumLight) theme.primary else NeonCyan
                                } else Color(0xFFFF5252),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = if (isUnlocked) strings.aesEncryptedZeroGallery else strings.hardwareKeystoreProtected,
                            color = if (isUnlocked) {
                                if (theme.isPremiumLight) theme.primary else NeonCyan
                            } else theme.textMuted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isUnlocked) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { showSecurityDialog = true },
                            modifier = Modifier
                                .press3D(style = Press3DStyle.ICON)
                                .testTag("vault_security_settings_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(theme.primary.copy(alpha = 0.14f))
                                    .border(1.dp, theme.primary.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = "Vault Security",
                                    tint = theme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                isUnlocked = false
                                enteredPin = ""
                                itemPendingInfo = null
                                itemPendingRename = null
                                bulkPendingDelete = emptyList()
                                selectedItemIds = emptySet()
                                thumbnailCache.evictAll()
                                failedThumbnailKeys.clear()
                                clearTempFilesAsync()
                                Toast.makeText(context, strings.vaultLocked, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.press3D(style = Press3DStyle.ICON)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x33FF5252))
                                    .border(1.dp, Color(0x66FF5252), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = strings.lock,
                                    tint = Color(0xFFFF5252),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!isUnlocked) {
                // PIN Entry / Setup Screen (responsive & vertically scrollable on all screen heights)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                ) {
                    val isCompactHeight = maxHeight < 580.dp
                    val isVeryCompactHeight = maxHeight < 480.dp
                    val cardVerticalPadding = when {
                        isVeryCompactHeight -> 14.dp
                        isCompactHeight -> 18.dp
                        else -> 24.dp
                    }
                    val cardHorizontalPadding = if (isCompactHeight) 18.dp else 24.dp
                    val shieldSize = when {
                        isVeryCompactHeight -> 48.dp
                        isCompactHeight -> 54.dp
                        else -> 62.dp
                    }
                    val shieldIconSize = when {
                        isVeryCompactHeight -> 24.dp
                        isCompactHeight -> 28.dp
                        else -> 32.dp
                    }
                    val keySize = when {
                        isVeryCompactHeight -> 48.dp
                        isCompactHeight -> 54.dp
                        else -> 60.dp
                    }
                    val keypadRowGap = when {
                        isVeryCompactHeight -> 8.dp
                        isCompactHeight -> 10.dp
                        else -> 12.dp
                    }
                    val keypadColGap = when {
                        isVeryCompactHeight -> 14.dp
                        isCompactHeight -> 16.dp
                        else -> 20.dp
                    }
                    val headerSpacer = if (isCompactHeight) 10.dp else 14.dp
                    val dotsSpacer = when {
                        isVeryCompactHeight -> 12.dp
                        isCompactHeight -> 16.dp
                        else -> 20.dp
                    }
                    val keypadSpacer = when {
                        isVeryCompactHeight -> 14.dp
                        isCompactHeight -> 18.dp
                        else -> 24.dp
                    }
                    val fontScale = LocalDensity.current.fontScale
                    val keyFontSize = if (isVeryCompactHeight) 20.sp else 23.sp
                    val maxCardInnerWidth = (maxWidth.coerceAtMost(420.dp) - cardHorizontalPadding * 2).coerceAtLeast(168.dp)
                    val desiredKeySize = maxOf(
                        keySize,
                        (keyFontSize.value * fontScale * 1.95f).dp
                    ).coerceAtMost(84.dp)
                    val maxFittingKeySize = ((maxCardInnerWidth - 20.dp) / 3f).coerceAtLeast(48.dp)
                    val effectiveKeySize = if (fontScale > 1.05f) desiredKeySize.coerceAtMost(maxFittingKeySize) else keySize.coerceAtMost(maxFittingKeySize)
                    val effectiveKeypadColGap = ((maxCardInnerWidth - effectiveKeySize * 3f) / 2f).coerceIn(6.dp, keypadColGap)
                    val effectiveKeyFontSize = if (fontScale > 1.05f) {
                        minOf(keyFontSize.value, (effectiveKeySize.value * 0.56f) / fontScale.coerceAtLeast(0.1f)).sp
                    } else {
                        keyFontSize
                    }

                    val pinScrollState = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(pinScrollState)
                            .testTag("vault_pin_scroll_container")
                            .padding(vertical = if (isCompactHeight) 8.dp else 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .widthIn(max = 420.dp)
                                .fillMaxWidth()
                                .shadow(
                                    elevation = when {
                                        theme.isDark -> 0.dp
                                        theme.isPremiumLight -> 8.dp
                                        else -> 1.5.dp
                                    },
                                    shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp),
                                    ambientColor = if (theme.isPremiumLight) Color(0x120F1B2D) else Color(0x0D172033),
                                    spotColor = if (theme.isPremiumLight) Color(0x160F1B2D) else Color(0x0D172033)
                                )
                                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                                .background(theme.card)
                                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                                .padding(horizontal = cardHorizontalPadding, vertical = cardVerticalPadding)
                        ) {
                            // Shield Icon
                            Box(
                                modifier = Modifier
                                    .size(shieldSize)
                                    .clip(CircleShape)
                                    .background(if (theme.isPremiumLight) theme.tonalSurface else MixBlue.copy(alpha = 0.2f))
                                    .border(1.5.dp, theme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = if (theme.isPremiumLight) theme.primary else NeonCyan,
                                    modifier = Modifier.size(shieldIconSize)
                                )
                            }

                            Spacer(modifier = Modifier.height(headerSpacer))

                            val headerTitle = when {
                                !isPinConfigured && !isConfirmingPin -> strings.set4DigitVaultPin
                                !isPinConfigured && isConfirmingPin -> strings.confirmYourPin
                                else -> strings.enterVaultPin
                            }

                            Text(
                                text = headerTitle,
                                color = theme.textPrimary,
                                fontSize = if (isVeryCompactHeight) 16.sp else 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            val subtitleText = when {
                                lockoutSeconds > 0 -> strings.formatLockoutWait(lockoutSeconds)
                                !isPinConfigured && !isConfirmingPin -> strings.setupPinSubtitle
                                !isPinConfigured && isConfirmingPin -> strings.confirmPinSubtitle
                                else -> strings.unlockVaultSubtitle
                            }

                            Text(
                                text = subtitleText,
                                color = if (lockoutSeconds > 0) Color(0xFFFF5252) else theme.textSecondary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(dotsSpacer))

                            // PIN Dots Indicator
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(4) { index ->
                                    val isFilled = index < enteredPin.length
                                    val dotColor by animateColorAsState(
                                        targetValue = if (isFilled) theme.primary else theme.tonalSurface,
                                        label = "dot_color"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                            .border(
                                                1.dp,
                                                if (isFilled) theme.primary else theme.border,
                                                CircleShape
                                            )
                                    )
                                }
                            }

                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = errorMessage!!,
                                    color = Color(0xFFFF5252),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(keypadSpacer))

                            // Numeric Keypad
                            val isLockedOut = lockoutSeconds > 0
                            Column(
                                verticalArrangement = Arrangement.spacedBy(keypadRowGap),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val keypadRows = listOf(
                                    listOf("1", "2", "3"),
                                    listOf("4", "5", "6"),
                                    listOf("7", "8", "9"),
                                    listOf("bio", "0", "del")
                                )

                                keypadRows.forEach { row ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(effectiveKeypadColGap),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        row.forEach { key ->
                                            when (key) {
                                                "bio" -> {
                                                    // Real Biometric / Fingerprint authentication button
                                                    Box(
                                                        modifier = Modifier
                                                            .size(effectiveKeySize)
                                                            .press3D(style = Press3DStyle.ICON, enabled = !isLockedOut && isPinConfigured)
                                                            .testTag("vault_pin_key_bio")
                                                            .clip(CircleShape)
                                                            .background(if (theme.isDark) Color(0xFF1E293B) else Color(0xFFEBF5FF))
                                                            .border(1.dp, if (theme.isDark) Color(0xFF334155) else Color(0xFFCCE4FF), CircleShape)
                                                            .clickable(enabled = !isLockedOut && isPinConfigured) {
                                                                triggerBiometricPrompt()
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Fingerprint,
                                                            contentDescription = strings.biometricLabel,
                                                            tint = if (!isLockedOut && isPinConfigured) ElectricBlue else theme.textMuted,
                                                            modifier = Modifier.size(if (isVeryCompactHeight) 24.dp else 28.dp)
                                                        )
                                                    }
                                                }
                                                "del" -> {
                                                    // Backspace button
                                                    Box(
                                                        modifier = Modifier
                                                            .size(effectiveKeySize)
                                                            .press3D(style = Press3DStyle.ICON, enabled = enteredPin.isNotEmpty() && !isLockedOut)
                                                            .testTag("vault_pin_key_del")
                                                            .clip(CircleShape)
                                                            .background(if (theme.isDark) Color(0xFF1E2433) else Color(0xFFF1F5F9))
                                                            .border(1.dp, if (theme.isDark) Color(0xFF2E384D) else Color(0xFFE2E8F0), CircleShape)
                                                            .clickable(enabled = enteredPin.isNotEmpty() && !isLockedOut) {
                                                                if (enteredPin.isNotEmpty()) {
                                                                    enteredPin = enteredPin.dropLast(1)
                                                                    errorMessage = null
                                                                }
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Backspace,
                                                            contentDescription = strings.backspace,
                                                            tint = if (enteredPin.isNotEmpty()) theme.textPrimary else theme.textMuted,
                                                            modifier = Modifier.size(if (isVeryCompactHeight) 20.dp else 22.dp)
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    // Digit button
                                                    Box(
                                                        modifier = Modifier
                                                            .size(effectiveKeySize)
                                                            .press3D(style = Press3DStyle.BUTTON, enabled = !isLockedOut && enteredPin.length < 4)
                                                            .testTag("vault_pin_key_$key")
                                                            .clip(CircleShape)
                                                            .background(if (theme.isDark) Color(0xFF1E2433) else Color(0xFFF8FAFC))
                                                            .border(1.dp, if (theme.isDark) Color(0xFF2E384D) else Color(0xFFE2E8F0), CircleShape)
                                                            .clickable(enabled = !isLockedOut && enteredPin.length < 4) {
                                                                if (enteredPin.length < 4) {
                                                                    val newPin = enteredPin + key
                                                                    enteredPin = newPin
                                                                    errorMessage = null

                                                                    if (newPin.length == 4) {
                                                                        // Process PIN entry
                                                                        if (!isPinConfigured) {
                                                                            if (!isConfirmingPin) {
                                                                                firstEnteredPin = newPin
                                                                                enteredPin = ""
                                                                                isConfirmingPin = true
                                                                            } else {
                                                                                if (newPin == firstEnteredPin) {
                                                                                    coroutineScope.launch(Dispatchers.Main.immediate) {
                                                                                        withContext(Dispatchers.Default) {
                                                                                            vaultManager.setupPin(newPin)
                                                                                        }
                                                                                        isPinConfigured = true
                                                                                        isUnlocked = true
                                                                                        Toast
                                                                                            .makeText(
                                                                                                context,
                                                                                                strings.pinCreatedSuccessfully,
                                                                                                Toast.LENGTH_SHORT
                                                                                            )
                                                                                            .show()
                                                                                    }
                                                                                } else {
                                                                                    errorMessage = strings.pinsDoNotMatch
                                                                                    enteredPin = ""
                                                                                    firstEnteredPin = ""
                                                                                    isConfirmingPin = false
                                                                                }
                                                                            }
                                                                        } else {
                                                                            coroutineScope.launch(Dispatchers.Main.immediate) {
                                                                                val result = withContext(Dispatchers.Default) {
                                                                                    vaultManager.verifyPin(newPin)
                                                                                }
                                                                                when (result) {
                                                                                    is PinCheckResult.Success -> {
                                                                                        isUnlocked = true
                                                                                        enteredPin = ""
                                                                                        errorMessage = null
                                                                                    }
                                                                                    is PinCheckResult.Incorrect -> {
                                                                                        enteredPin = ""
                                                                                        errorMessage = strings.formatIncorrectPinAttempts(result.remainingAttempts)
                                                                                    }
                                                                                    is PinCheckResult.LockedOut -> {
                                                                                        enteredPin = ""
                                                                                        lockoutSeconds = result.remainingSeconds
                                                                                        errorMessage = strings.formatTooManyAttemptsLocked(result.remainingSeconds)
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = key,
                                                            color = if (isLockedOut) theme.textMuted else theme.textPrimary,
                                                            fontSize = effectiveKeyFontSize,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (isPinConfigured) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    TextButton(
                                        onClick = { showRecoveryDialog = true },
                                        modifier = Modifier
                                            .press3D(style = Press3DStyle.BUTTON)
                                            .testTag("vault_forgot_pin_button")
                                    ) {
                                        Text(
                                            text = "Forgot PIN?",
                                            color = theme.primary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // UNLOCKED VAULT CONTENT
                val unlockedFontScale = LocalDensity.current.fontScale
                val useScrollableTabs = unlockedFontScale >= 1.25f
                val videoCount = remember(vaultItems) { vaultItems.count { it.isVideo } }
                val audioCount = remember(vaultItems) { vaultItems.count { !it.isVideo } }
                val tabLabels = remember(vaultItems.size, videoCount, audioCount, strings) {
                    listOf(
                        "${strings.all} (${vaultItems.size})",
                        "${strings.videos} ($videoCount)",
                        "${strings.audio} ($audioCount)"
                    )
                }
                val filteredItems = remember(vaultItems, selectedFilterTab) {
                    when (selectedFilterTab) {
                        1 -> vaultItems.filter { it.isVideo }
                        2 -> vaultItems.filter { !it.isVideo }
                        else -> vaultItems
                    }
                }
                val toggleSelection: (VaultMediaItem) -> Unit = { item ->
                    selectedItemIds = if (item.id in selectedItemIds) {
                        selectedItemIds - item.id
                    } else {
                        selectedItemIds + item.id
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .screen3DEnter(key = "vault_unlocked", direction = 1)
                ) {
                    if (isSelectionMode) {
                        val visibleIds = remember(filteredItems) { filteredItems.map { it.id }.toSet() }
                        val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedItemIds }
                        MultiSelectTopBar(
                            selectedCount = selectedItemIds.size,
                            totalCount = visibleIds.size,
                            onCancel = { selectedItemIds = emptySet() },
                            onToggleSelectAll = {
                                selectedItemIds = if (allSelected) emptySet() else visibleIds
                            }
                        )
                    }
                    // Filter Tabs (All, Videos, Audios)
                    if (useScrollableTabs) {
                        ScrollableTabRow(
                            selectedTabIndex = selectedFilterTab,
                            edgePadding = 12.dp,
                            containerColor = Color.Transparent,
                            contentColor = ElectricBlue,
                            indicator = { tabPositions ->
                                TabRowDefaults.SecondaryIndicator(
                                    Modifier.tabIndicatorOffset(tabPositions[selectedFilterTab]),
                                    color = ElectricBlue
                                )
                            },
                            divider = {},
                            modifier = Modifier.testTag("vault_filter_tabs")
                        ) {
                            tabLabels.forEachIndexed { index, label ->
                                Tab(
                                    selected = selectedFilterTab == index,
                                    onClick = { selectedFilterTab = index },
                                    modifier = Modifier
                                        .press3D(style = Press3DStyle.NAV_TAB)
                                        .testTag("vault_filter_tab_$index"),
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                )
                            }
                        }
                    } else {
                        TabRow(
                            selectedTabIndex = selectedFilterTab,
                            containerColor = Color.Transparent,
                            contentColor = ElectricBlue,
                            indicator = { tabPositions ->
                                TabRowDefaults.SecondaryIndicator(
                                    Modifier.tabIndicatorOffset(tabPositions[selectedFilterTab]),
                                    color = ElectricBlue
                                )
                            },
                            divider = {},
                            modifier = Modifier.testTag("vault_filter_tabs")
                        ) {
                            tabLabels.forEachIndexed { index, label ->
                                Tab(
                                    selected = selectedFilterTab == index,
                                    onClick = { selectedFilterTab = index },
                                    modifier = Modifier
                                        .press3D(style = Press3DStyle.NAV_TAB)
                                        .testTag("vault_filter_tab_$index"),
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        if (filteredItems.isEmpty()) {
                            // Empty Vault State (vertically scrollable with FAB clearance)
                            val emptyBottomPadding = if (unlockedFontScale > 1.3f) 128.dp else 96.dp
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = emptyBottomPadding),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(theme.tonalSurface)
                                        .border(1.dp, theme.border, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = theme.textMuted,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = when (selectedFilterTab) {
                                        1 -> strings.noVaultVideosFound
                                        2 -> strings.noVaultAudioFound
                                        else -> strings.vaultEmptyTitle
                                    },
                                    color = theme.textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.vaultEmptyDesc,
                                    color = theme.textSecondary,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 16.sp
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Button(
                                    onClick = { showImportSourceDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .press3D(style = Press3DStyle.BUTTON)
                                        .heightIn(min = 48.dp)
                                        .testTag("vault_empty_import_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.importVideo, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                }
                            }
                        } else {
                            val loadVaultThumbnail: suspend (VaultMediaItem) -> androidx.compose.ui.graphics.ImageBitmap? =
                                remember(vaultManager, thumbnailCache, failedThumbnailKeys, inFlightThumbnails) {
                                    { target ->
                                        val cached = thumbnailCache.get(target.id)
                                        if (cached != null) {
                                            cached
                                        } else {
                                            val thumbKey = "${target.id}:${target.thumbnailFileName}"
                                            if (target.thumbnailFileName.isBlank() || failedThumbnailKeys.contains(thumbKey)) {
                                                null
                                            } else {
                                                var isOwner = false
                                                val deferred = inFlightThumbnails.computeIfAbsent(thumbKey) {
                                                    isOwner = true
                                                    CompletableDeferred()
                                                }
                                                if (!isOwner) {
                                                    deferred.await()
                                                } else {
                                                    try {
                                                        val loaded = withContext(Dispatchers.IO) {
                                                            thumbnailSemaphore.withPermit {
                                                                thumbnailCache.get(target.id)
                                                                    ?: vaultManager.loadEncryptedThumbnailBitmap(target)?.asImageBitmap()?.also { bmp ->
                                                                        thumbnailCache.put(target.id, bmp)
                                                                    }
                                                            }
                                                        }
                                                        if (loaded == null) {
                                                            failedThumbnailKeys.add(thumbKey)
                                                        }
                                                        deferred.complete(loaded)
                                                        loaded
                                                    } catch (t: Throwable) {
                                                        deferred.complete(null)
                                                        if (t is CancellationException) throw t
                                                        null
                                                    } finally {
                                                        inFlightThumbnails.remove(thumbKey, deferred)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("vault_items_list"),
                                contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(
                                    items = filteredItems,
                                    key = { it.id },
                                    contentType = { if (it.isVideo) "vault_video" else "vault_audio" }
                                ) { item ->
                                    VaultItemRow(
                                        item = item,
                                        cachedThumbnail = if (item.isVideo) thumbnailCache.get(item.id) else null,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = item.id in selectedItemIds,
                                        loadThumbnail = loadVaultThumbnail,
                                        onPlay = {
                                            if (isSelectionMode) {
                                                toggleSelection(item)
                                            } else {
                                                coroutineScope.launch {
                                                    isImporting = true
                                                    try {
                                                        val decryptedFile = vaultManager.getDecryptedPlaybackFile(item)
                                                        isImporting = false
                                                        playbackTempFile = decryptedFile
                                                        activePlaybackItem = item
                                                        if (item.isVideo && (item.thumbnailFileName.isBlank() || item.width <= 0 || item.durationMs <= 0L)) {
                                                            launch(Dispatchers.IO) {
                                                                val updated = runCatching {
                                                                    vaultManager.captureMetadataAndThumbnailFromFile(item, decryptedFile)
                                                                }.getOrNull()
                                                                if (updated != null && updated != item) {
                                                                    withContext(Dispatchers.Main) {
                                                                        thumbnailCache.remove(item.id)
                                                                        failedThumbnailKeys.removeIf { it.startsWith("${item.id}:") }
                                                                        loadItems()
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    } catch (e: Exception) {
                                                        isImporting = false
                                                        Toast.makeText(
                                                            context,
                                                            e.localizedMessage ?: strings.failedDecryptFile,
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                }
                                            }
                                        },
                                        onLongClick = { toggleSelection(item) },
                                        onToggleFavorite = {
                                            coroutineScope.launch {
                                                val updated = withContext(Dispatchers.IO) {
                                                    vaultManager.toggleFavorite(item.id)
                                                }
                                                loadItems()
                                                if (updated != null) {
                                                    val msg = if (updated.isFavorite) {
                                                        strings.addToFavorites
                                                    } else {
                                                        strings.removeFromFavorites
                                                    }
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        onRename = {
                                            renameError = null
                                            itemPendingRename = item
                                        },
                                        onRestore = { performRestoreOriginal(item) },
                                        onShowInfo = { itemPendingInfo = item },
                                        onDelete = { itemPendingDelete = item }
                                    )
                                }
                            }
                        }

                        if (isSelectionMode) {
                            val selectedItems = remember(selectedItemIds, filteredItems, vaultItems) {
                                val source = if (filteredItems.isNotEmpty()) filteredItems else vaultItems
                                source.filter { it.id in selectedItemIds }
                            }
                            MultiSelectBottomActionBar(
                                selectedCount = selectedItems.size,
                                onFavorite = {
                                    val toFavorite = selectedItems.filter { !it.isFavorite }
                                    selectedItemIds = emptySet()
                                    coroutineScope.launch {
                                        withContext(Dispatchers.IO) {
                                            toFavorite.forEach { vaultManager.toggleFavorite(it.id) }
                                        }
                                        loadItems()
                                        Toast.makeText(context, strings.addedToFavoritesBulk, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onShare = null, // Strict privacy: never expose Private Vault media to share targets
                                onRestore = { performRestoreBulk(selectedItems) },
                                onDelete = { bulkPendingDelete = selectedItems },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .widthIn(max = 600.dp)
                                    .padding(bottom = 12.dp)
                            )
                        } else {
                            // Floating Action Button to Import
                            FloatingActionButton(
                                onClick = { showImportSourceDialog = true },
                                containerColor = theme.primary,
                                contentColor = Color.White,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(16.dp)
                                    .press3D(style = Press3DStyle.PRIMARY_FAB)
                                    .widthIn(max = 260.dp)
                                    .testTag("vault_import_fab")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = strings.importAction)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.importAction,
                                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                    }
                }
            }
        }
        }

        // Root-level Progress & Safe Cancel Overlay (always visible during import/restore)
        if (isImporting || isRestoring) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA000000))
                    .clickable(enabled = false) {}
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .panel3DEnter()
                        .clip(RoundedCornerShape(22.dp))
                        .background(theme.dialogBackground)
                        .border(1.dp, theme.border, RoundedCornerShape(22.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val prog = importProgress
                    if (isRestoring) {
                        val rProg = restoreProgress
                        val restorePhaseText = when (rProg?.phase) {
                            VaultRestorePhase.PREPARING -> strings.restorePreparing
                            VaultRestorePhase.DECRYPTING_AND_WRITING -> strings.restoreWriting
                            VaultRestorePhase.VERIFYING -> strings.restoreVerifying
                            VaultRestorePhase.FINALIZING -> strings.restoreFinalizing
                            null -> strings.decryptingVerifyingRestore
                        }
                        val restoreCounterText = if (restoreBatchTotal > 1) {
                            strings.formatFileXofY(restoreBatchIndex.coerceAtLeast(1), restoreBatchTotal)
                        } else null

                        CircularProgressIndicator(color = theme.primary, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = restorePhaseText,
                            color = theme.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (restoreCounterText != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = restoreCounterText,
                                color = theme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!rProg?.fileName.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = rProg.fileName,
                                color = theme.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        val rFraction = if (rProg != null && rProg.totalBytes > 0L) {
                            (rProg.bytesProcessed.toFloat() / rProg.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else null
                        if (rFraction != null && (rProg?.phase == VaultRestorePhase.DECRYPTING_AND_WRITING || rProg?.phase == VaultRestorePhase.VERIFYING)) {
                            LinearProgressIndicator(
                                progress = { rFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = theme.primary,
                                trackColor = theme.tonalSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val pct = (rFraction * 100f).toInt()
                            Text(
                                text = "${formatFileSize(rProg.bytesProcessed)} / ${formatFileSize(rProg.totalBytes)} ($pct%)",
                                color = theme.textMuted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = theme.primary,
                                trackColor = theme.tonalSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(
                            onClick = { VaultRestoreCoordinator.cancelRestore() },
                            modifier = Modifier
                                .press3D(style = Press3DStyle.BUTTON)
                                .testTag("vault_restore_cancel_button")
                        ) {
                            Text(
                                text = strings.cancelRestore,
                                color = com.example.ui.theme.StatusDanger,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        val phaseText = when (prog?.phase) {
                            VaultImportPhase.READING_METADATA -> strings.preparingFile
                            VaultImportPhase.ENCRYPTING -> strings.encryptingAes256
                            VaultImportPhase.VERIFYING -> strings.verifyingIntegrity
                            VaultImportPhase.REMOVING_ORIGINAL -> strings.hidingOriginalCopy
                            null -> strings.startingImport
                        }
                        val counterText = if (importBatchTotal > 1) {
                            strings.formatFileXofY(importBatchIndex, importBatchTotal)
                        } else null

                        CircularProgressIndicator(color = theme.primary, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = phaseText,
                            color = theme.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (counterText != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = counterText,
                                color = theme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!prog?.fileName.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = prog.fileName,
                                color = theme.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        val fraction = if (prog != null && prog.totalBytes > 0L) {
                            (prog.bytesProcessed.toFloat() / prog.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else null
                        if (fraction != null && (prog?.phase == VaultImportPhase.ENCRYPTING || prog?.phase == VaultImportPhase.VERIFYING)) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = theme.primary,
                                trackColor = theme.tonalSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val pct = (fraction * 100f).toInt()
                            Text(
                                text = "${formatFileSize(prog.bytesProcessed)} / ${formatFileSize(prog.totalBytes)} ($pct%)",
                                color = theme.textMuted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = theme.primary,
                                trackColor = theme.tonalSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(
                            onClick = { activeImportJob?.cancel() },
                            modifier = Modifier
                                .press3D(style = Press3DStyle.BUTTON)
                                .testTag("vault_import_cancel_button")
                        ) {
                            Text(
                                text = strings.cancelImport,
                                color = com.example.ui.theme.StatusDanger,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    // In-Vault Video/Audio Player Dialog (FLAG_SECURE active on Activity AND Dialog windows)
    if (activePlaybackItem != null && playbackTempFile != null && playbackTempFile!!.exists()) {
        val currentVaultItem = activePlaybackItem!!
        val vaultVideoPlaylist = remember(vaultItems) { vaultItems.filter { it.isVideo } }
        if (currentVaultItem.isVideo) {
            VaultVideoPlayerDialog(
                item = currentVaultItem,
                file = playbackTempFile!!,
                videoPlaylist = vaultVideoPlaylist,
                isSwitchingVideo = isSwitchingVaultVideo,
                onSelectVideo = { nextItem ->
                    if (!isSwitchingVaultVideo && nextItem.id != currentVaultItem.id) {
                        val previousTempFile = playbackTempFile
                        coroutineScope.launch {
                            isSwitchingVaultVideo = true
                            try {
                                val nextFile = vaultManager.getDecryptedPlaybackFile(nextItem)
                                isSwitchingVaultVideo = false
                                playbackTempFile = nextFile
                                activePlaybackItem = nextItem
                                if (previousTempFile != null && previousTempFile.absolutePath != nextFile.absolutePath) {
                                    launch(Dispatchers.IO) {
                                        runCatching { previousTempFile.delete() }
                                    }
                                }
                                if (nextItem.isVideo && (nextItem.thumbnailFileName.isBlank() || nextItem.width <= 0 || nextItem.durationMs <= 0L)) {
                                    launch(Dispatchers.IO) {
                                        val updated = runCatching {
                                            vaultManager.captureMetadataAndThumbnailFromFile(nextItem, nextFile)
                                        }.getOrNull()
                                        if (updated != null && updated != nextItem) {
                                            withContext(Dispatchers.Main) {
                                                thumbnailCache.remove(nextItem.id)
                                                failedThumbnailKeys.removeIf { it.startsWith("${nextItem.id}:") }
                                                loadItems()
                                            }
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                isSwitchingVaultVideo = false
                                Toast.makeText(
                                    context,
                                    e.localizedMessage ?: strings.failedDecryptFile,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                },
                onDeleteItem = { target ->
                    isSwitchingVaultVideo = false
                    activePlaybackItem = null
                    playbackTempFile = null
                    clearTempFilesAsync()
                    itemPendingDelete = target
                },
                onDismiss = {
                    isSwitchingVaultVideo = false
                    activePlaybackItem = null
                    playbackTempFile = null
                    clearTempFilesAsync()
                }
            )
        } else {
            SecureVaultPlayerDialog(
                item = currentVaultItem,
                file = playbackTempFile!!,
                onDismiss = {
                    activePlaybackItem = null
                    playbackTempFile = null
                    clearTempFilesAsync()
                }
            )
        }
    }

    // Delete Confirmation Dialog
    if (itemPendingDelete != null) {
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text(strings.deleteEncryptedFileTitle, color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        strings.formatDeleteEncryptedMessage(itemPendingDelete!!.title),
                        color = theme.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = itemPendingDelete!!.id
                        itemPendingDelete = null
                        thumbnailCache.remove(id)
                        failedThumbnailKeys.removeIf { it.startsWith("$id:") }
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                vaultManager.deleteItem(id)
                            }
                            loadItems()
                            Toast.makeText(context, strings.itemPermanentlyDeleted, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.delete, color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { itemPendingDelete = null },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.cancel, color = theme.textSecondary)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp)
        )
    }

    // Bulk Delete Confirmation Dialog
    if (bulkPendingDelete.isNotEmpty()) {
        val count = bulkPendingDelete.size
        AlertDialog(
            onDismissRequest = { bulkPendingDelete = emptyList() },
            title = { Text(strings.formatDeleteSelectedQuestion(count), color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        strings.formatDeleteSelectedMessage(count),
                        color = theme.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targets = bulkPendingDelete
                        bulkPendingDelete = emptyList()
                        targets.forEach { target ->
                            thumbnailCache.remove(target.id)
                            failedThumbnailKeys.removeIf { it.startsWith("${target.id}:") }
                        }
                        selectedItemIds = emptySet()
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                targets.forEach { target ->
                                    vaultManager.deleteItem(target.id)
                                }
                            }
                            loadItems()
                            Toast.makeText(
                                context,
                                strings.formatBulkDeleted(targets.size, targets.size),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.delete, color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { bulkPendingDelete = emptyList() },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.cancel, color = theme.textSecondary)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp)
        )
    }

    // Rename Private Vault Item Dialog
    itemPendingRename?.let { targetItem ->
        val existingNamesLower = remember(targetItem, vaultItems) {
            vaultItems
                .filter { it.id != targetItem.id }
                .map { it.title.lowercase(Locale.ROOT) }
                .toSet()
        }
        RenameMediaDialog(
            currentFileName = targetItem.title,
            existingFileNamesLower = existingNamesLower,
            externalError = renameError,
            onConfirm = { newBaseName ->
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        vaultManager.renameVaultItem(targetItem.id, newBaseName)
                    }
                    when (res) {
                        is VaultRenameResult.Success -> {
                            itemPendingRename = null
                            renameError = null
                            loadItems()
                            Toast.makeText(context, strings.fileRenamedSuccess, Toast.LENGTH_SHORT).show()
                        }
                        is VaultRenameResult.Failure -> {
                            renameError = res.errorMessage
                        }
                    }
                }
            },
            onDismiss = {
                itemPendingRename = null
                renameError = null
            }
        )
    }

    // Private Vault Item Information Dialog
    if (itemPendingInfo != null) {
        VaultItemInformationDialog(
            item = itemPendingInfo!!,
            onDismiss = { itemPendingInfo = null }
        )
    }

    restoreState.pendingPermissionRequest?.let { prompt ->
        AlertDialog(
            onDismissRequest = { VaultRestoreCoordinator.dismissPermissionRequest(context) },
            title = {
                Text(
                    text = strings.restorePermissionTitle,
                    color = theme.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = strings.formatRestorePermissionMessage(prompt.destinationLabel),
                        color = theme.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        isExternalPickerActive = true
                        try {
                            folderPermissionLauncher.launch(prompt.initialFolderUri)
                        } catch (_: Exception) {
                            isExternalPickerActive = false
                            VaultRestoreCoordinator.dismissPermissionRequest(context)
                        }
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.BUTTON)
                        .testTag("vault_grant_folder_access_button")
                ) {
                    Text(strings.restoreGrantFolderAccess, color = theme.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { VaultRestoreCoordinator.dismissPermissionRequest(context) },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.cancel, color = theme.textSecondary)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp)
        )
    }

    if (restoreErrorMessage != null) {
        AlertDialog(
            onDismissRequest = { restoreErrorMessage = null },
            title = { Text(strings.restoreFailed, color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        strings.formatRestoreFailedPreserved(restoreErrorMessage!!),
                        color = theme.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { restoreErrorMessage = null },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.ok, color = theme.primary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp)
        )
    }

    if (publicDeleteWarningMessage != null) {
        AlertDialog(
            onDismissRequest = { publicDeleteWarningMessage = null },
            title = { Text(strings.publicCopyWarning, color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(publicDeleteWarningMessage!!, color = theme.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { publicDeleteWarningMessage = null },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.ok, color = theme.primary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp)
        )
    }

    if (importSummaryMessage != null) {
        AlertDialog(
            onDismissRequest = { importSummaryMessage = null },
            title = { Text(strings.importSummary, color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(importSummaryMessage!!, color = theme.textSecondary, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { importSummaryMessage = null },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.ok, color = theme.primary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp)
        )
    }

    if (pendingReadOnlyCopyItem != null) {
        val item = pendingReadOnlyCopyItem!!
        AlertDialog(
            onDismissRequest = {
                val remaining = pendingImportQueue
                pendingReadOnlyCopyItem = null
                pendingImportQueue = emptyList()
                coroutineScope.launch {
                    withContext(Dispatchers.IO) {
                        vaultManager.rollbackUnremovedImport(item.id)
                    }
                    loadItems()
                    importBatchFailures = importBatchFailures + strings.formatKeptOriginalOnly(item.title)
                    if (remaining.isNotEmpty()) {
                        processNextInQueueRef(remaining, selectedImportMode)
                    } else {
                        finishBatchCallback()
                    }
                }
            },
            title = { Text(strings.originalCopyNotRemoved, color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        strings.formatOriginalCopyNotRemovedBody(item.title, pendingReadOnlyReason),
                        color = theme.textSecondary,
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val remaining = pendingImportQueue
                        pendingReadOnlyCopyItem = null
                        pendingImportQueue = emptyList()
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                vaultManager.keepImportAsCopy(item.id)
                            }
                            importBatchSucceeded += 1
                            loadItems()
                            if (remaining.isNotEmpty()) {
                                processNextInQueueRef(remaining, selectedImportMode)
                            } else {
                                finishBatchCallback()
                            }
                        }
                    },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.keepAsCopy, color = theme.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val remaining = pendingImportQueue
                        pendingReadOnlyCopyItem = null
                        pendingImportQueue = emptyList()
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                vaultManager.rollbackUnremovedImport(item.id)
                            }
                            loadItems()
                            importBatchFailures = importBatchFailures + strings.formatCancelledOriginalKept(item.title)
                            if (remaining.isNotEmpty()) {
                                processNextInQueueRef(remaining, selectedImportMode)
                            } else {
                                finishBatchCallback()
                            }
                        }
                    },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.cancel, color = theme.textSecondary)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp)
        )
    }

    // Import Source Picker Dialog (Gallery vs Downloads/All Storage Folders)
    if (showSecurityDialog) {
        VaultSecuritySettingsDialog(
            vaultManager = vaultManager,
            onDismiss = { showSecurityDialog = false }
        )
    }

    if (showRecoveryDialog) {
        VaultPinRecoveryDialog(
            vaultManager = vaultManager,
            onRecovered = {
                showRecoveryDialog = false
                isUnlocked = true
                enteredPin = ""
                errorMessage = null
                lockoutSeconds = 0
            },
            onDismiss = { showRecoveryDialog = false }
        )
    }

    if (showImportSourceDialog) {
        Dialog(
            onDismissRequest = { showImportSourceDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .panel3DEnter()
                    .then(
                        if (theme.isPremiumLight) {
                            Modifier.shadow(
                                elevation = 14.dp,
                                shape = RoundedCornerShape(24.dp),
                                ambientColor = Color(0x140F1B2D),
                                spotColor = Color(0x1800A2FF)
                            )
                        } else Modifier
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(theme.dialogBackground)
                    .border(1.dp, theme.border, RoundedCornerShape(24.dp))
                    .padding(20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.importToPrivateVault,
                        color = theme.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.importToVaultSubtitle,
                        color = theme.textSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // Responsive Move vs Copy selector (stacks vertically on very large font scales)
                    val isMove = selectedImportMode == VaultImportMode.MOVE_TO_PRIVATE
                    val stackImportModeButtons = LocalDensity.current.fontScale >= 1.45f
                    if (stackImportModeButtons) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (theme.isDark) Color(0xFF151C2C) else theme.tonalSurface)
                                .border(1.dp, theme.border, RoundedCornerShape(12.dp))
                                .padding(3.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 44.dp)
                                    .testTag("vault_mode_move")
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (isMove) theme.primary else Color.Transparent)
                                    .clickable { selectedImportMode = VaultImportMode.MOVE_TO_PRIVATE }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.moveToPrivate,
                                    color = if (isMove) Color.White else theme.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 44.dp)
                                    .testTag("vault_mode_copy")
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (!isMove) theme.primary else Color.Transparent)
                                    .clickable { selectedImportMode = VaultImportMode.IMPORT_AS_COPY }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.importAsCopy,
                                    color = if (!isMove) Color.White else theme.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (theme.isDark) Color(0xFF151C2C) else theme.tonalSurface)
                                .border(1.dp, theme.border, RoundedCornerShape(12.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 40.dp)
                                    .testTag("vault_mode_move")
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (isMove) theme.primary else Color.Transparent)
                                    .clickable { selectedImportMode = VaultImportMode.MOVE_TO_PRIVATE }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.moveToPrivate,
                                    color = if (isMove) Color.White else theme.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 40.dp)
                                    .testTag("vault_mode_copy")
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (!isMove) theme.primary else Color.Transparent)
                                    .clickable { selectedImportMode = VaultImportMode.IMPORT_AS_COPY }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.importAsCopy,
                                    color = if (!isMove) Color.White else theme.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Option 1: Gallery / Photo Picker
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.CARD)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (theme.isDark) Color(0xFF1E283D) else if (theme.isPremiumLight) theme.surface else Color(0xFFF1F5F9))
                            .border(1.dp, theme.border, RoundedCornerShape(14.dp))
                            .clickable {
                                showImportSourceDialog = false
                                isExternalPickerActive = true
                                try {
                                    mediaPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                } catch (_: Exception) {
                                    try {
                                        documentPickerLauncher.launch(arrayOf("video/*"))
                                    } catch (_: Exception) {
                                        try {
                                            filePickerLauncher.launch("video/*")
                                        } catch (_: Exception) {
                                            isExternalPickerActive = false
                                            Toast.makeText(context, strings.formatPickerUnavailable(strings.videoPickerLabel), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (theme.isPremiumLight) theme.primary.copy(alpha = 0.12f) else MixBlue.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, tint = if (theme.isPremiumLight) theme.primary else MixBlue)
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.galleryVideos, color = theme.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(strings.galleryVideosSubtitle, color = theme.textSecondary, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Option 2: Audio Files
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.CARD)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (theme.isDark) Color(0xFF1E283D) else if (theme.isPremiumLight) theme.surface else Color(0xFFF1F5F9))
                            .border(1.dp, theme.border, RoundedCornerShape(14.dp))
                            .clickable {
                                showImportSourceDialog = false
                                isExternalPickerActive = true
                                try {
                                    documentPickerLauncher.launch(arrayOf("audio/*"))
                                } catch (_: Exception) {
                                    try {
                                        filePickerLauncher.launch("audio/*")
                                    } catch (_: Exception) {
                                        isExternalPickerActive = false
                                        Toast.makeText(context, strings.formatPickerUnavailable(strings.audioPickerLabel), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (theme.isPremiumLight) theme.primary.copy(alpha = 0.12f) else NeonCyan.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Audiotrack, contentDescription = null, tint = if (theme.isPremiumLight) theme.primary else NeonCyan)
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.audioLibrary, color = theme.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(strings.audioLibrarySubtitle, color = theme.textSecondary, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Option 3: Downloads & Device Storage Folders
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.CARD)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (theme.isDark) Color(0xFF1E283D) else if (theme.isPremiumLight) theme.surface else Color(0xFFF1F5F9))
                            .border(1.dp, theme.border, RoundedCornerShape(14.dp))
                            .clickable {
                                showImportSourceDialog = false
                                isExternalPickerActive = true
                                try {
                                    documentPickerLauncher.launch(arrayOf("video/*", "audio/*", "*/*"))
                                } catch (_: Exception) {
                                    try {
                                        filePickerLauncher.launch("*/*")
                                    } catch (_: Exception) {
                                        isExternalPickerActive = false
                                        Toast.makeText(context, strings.formatPickerUnavailable(strings.filePickerLabel), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (theme.isPremiumLight) theme.primary.copy(alpha = 0.12f) else ElectricBlue.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, tint = if (theme.isPremiumLight) theme.primary else ElectricBlue)
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.downloadsFiles, color = theme.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(strings.downloadsFilesSubtitle, color = theme.textSecondary, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    TextButton(
                        onClick = { showImportSourceDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.BUTTON)
                    ) {
                        Text(strings.cancel, color = theme.textSecondary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VaultItemRow(
    item: VaultMediaItem,
    cachedThumbnail: ImageBitmap? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    loadThumbnail: (suspend (VaultMediaItem) -> ImageBitmap?)? = null,
    onPlay: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit = {},
    onRestore: () -> Unit,
    onShowInfo: () -> Unit,
    onDelete: () -> Unit
) {
    val theme = com.example.ui.theme.LocalThemeColors.current
    val strings = LocalAppStrings.current
    val itemFontScale = LocalDensity.current.fontScale
    var showMenu by remember { mutableStateOf(false) }
    var thumbnailBitmap by remember(item.id, item.thumbnailFileName) {
        mutableStateOf(cachedThumbnail)
    }

    LaunchedEffect(item.id, item.thumbnailFileName, item.isVideo) {
        if (item.isVideo && thumbnailBitmap == null && loadThumbnail != null) {
            thumbnailBitmap = loadThumbnail(item)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .press3D(style = Press3DStyle.CARD)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) theme.primary.copy(alpha = 0.10f) else Color.Transparent)
            .border(
                width = if (isSelected) 1.5.dp else 0.dp,
                color = if (isSelected) theme.primary else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onLongClick
            )
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = if (isSelectionMode) 12.dp else 2.dp)
            .testTag("vault_item_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.isVideo) {
            // Video Thumbnail matching Home / Folder list design (116dp x 68dp, rounded 12dp)
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (theme.isDark) theme.surface else Color(0xFFF1F5F9))
                    .testTag("vault_item_thumb_${item.id}"),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnailBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = item.title,
                        tint = theme.primary.copy(alpha = 0.72f),
                        modifier = Modifier.size(26.dp)
                    )
                }

                if (item.durationMs > 0L) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xC70B1220))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = formatDuration(item.durationMs),
                            color = Color.White,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        } else {
            // Audio item icon box
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(theme.tonalSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Audiotrack,
                    contentDescription = item.title,
                    tint = theme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Title + Resolution + File Size
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = theme.textPrimary,
                fontFamily = com.example.ui.theme.appFontFamilyFor(item.title),
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (itemFontScale > 1.2f) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            val sizeLabel = remember(item.sizeBytes) {
                formatFileSize(item.sizeBytes).replace(' ', '\u00A0')
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (item.isVideo) {
                    Text(
                        text = item.resolutionLabel,
                        color = theme.primary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                Text(
                    text = sizeLabel,
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )

                if (!item.isVideo && item.durationMs > 0L) {
                    Text(
                        text = formatDuration(item.durationMs),
                        color = theme.textMuted,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                if (item.isFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = strings.favorites,
                        tint = com.example.ui.theme.StatusFavorite,
                        modifier = Modifier
                            .size(13.dp)
                            .align(Alignment.CenterVertically)
                    )
                }
            }
        }

        // Selection Badge OR Three-dot menu (full 48dp accessible touch target)
        if (isSelectionMode) {
            SelectionCheckBadge(
                isSelected = isSelected,
                modifier = Modifier.testTag("vault_select_badge_${item.id}")
            )
        } else {
        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier
                    .press3D(style = Press3DStyle.ICON)
                    .testTag("vault_item_menu_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = strings.formatOptionsFor(item.title),
                    tint = theme.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier
                    .panel3DEnter(key = showMenu)
                    .background(theme.dialogBackground)
                    .border(1.dp, theme.border, RoundedCornerShape(16.dp))
                    .testTag("vault_overflow_menu")
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (item.isFavorite) strings.removeFromFavorites else strings.addToFavorites,
                            color = if (item.isFavorite) com.example.ui.theme.StatusFavorite else theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (item.isFavorite) com.example.ui.theme.StatusFavorite else theme.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onToggleFavorite()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("vault_menu_favorite")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.rename,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = theme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onRename()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("vault_menu_rename")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Restore",
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = theme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onRestore()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("vault_menu_restore")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.information,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = theme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onShowInfo()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("vault_menu_info")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.delete,
                            color = com.example.ui.theme.StatusDanger,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = com.example.ui.theme.StatusDanger,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onDelete()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("vault_menu_delete")
                )
            }
        }
        }
    }
}

@Composable
private fun VaultItemInformationDialog(
    item: VaultMediaItem,
    onDismiss: () -> Unit
) {
    val theme = com.example.ui.theme.LocalThemeColors.current
    val strings = LocalAppStrings.current
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()) }
    val formattedDate = remember(item.dateAdded) {
        if (item.dateAdded > 0L) dateFormat.format(Date(item.dateAdded)) else "Not available"
    }
    val resolutionDetail = if (item.width > 0 && item.height > 0) {
        "${item.resolutionLabel} (${item.width} × ${item.height})"
    } else {
        "Not available"
    }
    val originalFolderDisplay = item.originalFolderLabel.ifBlank { "Not available" }
    val sizeDisplay = if (item.sizeBytes > 0L) formatFileSize(item.sizeBytes) else "Not available"
    val durationDisplay = if (item.durationMs > 0L) formatDuration(item.durationMs) else "Not available"
    val formatDisplay = item.mimeType.ifBlank { "Not available" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .panel3DEnter()
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(20.dp)
                .testTag("vault_info_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.information,
                        color = theme.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.press3D(style = Press3DStyle.ICON)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = strings.close,
                            tint = theme.textSecondary
                        )
                    }
                }

                VaultInfoRow(label = "File name", value = item.title.ifBlank { "Not available" })
                VaultInfoRow(label = "Format", value = formatDisplay)
                if (item.isVideo) {
                    VaultInfoRow(label = "Resolution", value = resolutionDetail)
                }
                VaultInfoRow(label = "Duration", value = durationDisplay)
                VaultInfoRow(label = "Size", value = sizeDisplay)
                VaultInfoRow(label = "Original Folder", value = originalFolderDisplay)
                if (item.isVideo) {
                    VaultInfoRow(label = strings.infoFrameRate, value = "Not available")
                    VaultInfoRow(label = strings.infoBitrate, value = "Not available")
                }
                VaultInfoRow(label = "Added", value = formattedDate)
                VaultInfoRow(label = "Protection", value = "AES-256-GCM Encrypted")

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .press3D(style = Press3DStyle.BUTTON)
                        .heightIn(min = 48.dp)
                        .testTag("vault_info_close_button")
                ) {
                    Text(strings.ok, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun VaultInfoRow(
    label: String,
    value: String
) {
    val theme = com.example.ui.theme.LocalThemeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (theme.isDark) Color(0xFF151C2C) else theme.tonalSurface)
            .border(1.dp, theme.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = theme.textMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = theme.textPrimary,
            fontFamily = com.example.ui.theme.appFontFamilyFor(value),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SecureVaultPlayerDialog(
    item: VaultMediaItem,
    file: File,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val fileUriString = remember(file.absolutePath) { Uri.fromFile(file).toString() }
    val fileNameHint = remember(item.title, file.absolutePath) {
        com.example.playback.MediaFormatCatalog.resolveFileNameHint(
            displayName = item.title,
            path = file.absolutePath,
            title = item.title,
            uri = fileUriString
        )
    }
    val engineCoordinator = remember(file.absolutePath) {
        com.example.playback.VideoEngineCoordinator()
    }
    var activeBackend by remember(file.absolutePath) {
        mutableStateOf(
            if (item.isVideo) {
                engineCoordinator.selectInitialBackend(fileNameHint)
            } else {
                com.example.playback.VideoEngineBackend.MEDIA3_EXOPLAYER
            }
        )
    }
    val isUsingLibVlc = item.isVideo && activeBackend != com.example.playback.VideoEngineBackend.MEDIA3_EXOPLAYER
    var vlcController by remember(file.absolutePath) {
        mutableStateOf<com.example.playback.LibVlcVideoPlayerController?>(null)
    }
    var vlcIsPlaying by remember(file.absolutePath) { mutableStateOf(false) }
    var vlcPositionMs by remember(file.absolutePath) { mutableLongStateOf(0L) }
    var vlcDurationMs by remember(file.absolutePath) { mutableLongStateOf(0L) }
    val fallbackController = remember(file.absolutePath) {
        com.example.playback.DecoderFallbackController()
    }
    var activeMode by remember(file.absolutePath) {
        mutableStateOf(com.example.playback.DecoderPlaybackMode.HARDWARE_PREFERRED)
    }
    var rebuildKey by remember(file.absolutePath) { mutableIntStateOf(0) }
    var resumePosMs by remember(file.absolutePath) { mutableLongStateOf(0L) }
    var playbackError by remember(file.absolutePath) {
        mutableStateOf<com.example.playback.PlaybackFailureDiagnosis?>(null)
    }

    val exoPlayer = remember(file.absolutePath, rebuildKey) {
        val player = if (item.isVideo) {
            com.example.playback.MixVideoPlayerEngine.buildVideoPlayer(
                context = context,
                mode = activeMode,
                excludedDecoderNames = fallbackController.excludedDecoderNames
            )
        } else {
            com.example.playback.MixVideoPlayerEngine.buildAudioPlayer(
                context = context,
                mode = activeMode,
                excludedDecoderNames = fallbackController.excludedDecoderNames
            )
        }
        player.apply {
            if (!isUsingLibVlc) {
                val mediaItem = com.example.playback.MixVideoPlayerEngine.createMediaItem(
                    uriString = fileUriString,
                    fileNameHint = fileNameHint
                )
                setMediaItem(mediaItem, resumePosMs.coerceAtLeast(0L))
                prepare()
                playWhenReady = true
            }
        }
    }

    // Real LGPL LibVLC 3.6.5 (FFmpeg + dav1d + libvpx + MediaCodec) for encrypted Vault videos only
    DisposableEffect(file.absolutePath, activeBackend) {
        if (!isUsingLibVlc) {
            onDispose {}
        } else {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            val useSwOnly = activeBackend == com.example.playback.VideoEngineBackend.LIBVLC_SW_FFMPEG
            val controller = com.example.playback.LibVlcVideoPlayerController(
                context = context,
                useSoftwareOnly = useSwOnly,
                callbacks = com.example.playback.LibVlcPlaybackCallbacks(
                    onStateChanged = { playing, _ ->
                        vlcIsPlaying = playing
                        if (playing) {
                            playbackError = null
                            engineCoordinator.markSucceeded(activeBackend)
                        }
                    },
                    onTimeAndLength = { posMs, durMs ->
                        vlcPositionMs = posMs
                        if (durMs > 0L) vlcDurationMs = durMs
                    },
                    onVideoSizeChanged = { _, _ -> },
                    onTracksUpdated = { _, _ -> },
                    onEnded = {
                        vlcIsPlaying = false
                    },
                    onError = { reason, failingCodec, _ ->
                        val next = engineCoordinator.nextFallbackBackendAfterFailure(activeBackend)
                        if (next == com.example.playback.VideoEngineBackend.LIBVLC_SW_FFMPEG) {
                            resumePosMs = vlcPositionMs.coerceAtLeast(0L)
                            activeBackend = next
                        } else {
                            val ext = com.example.playback.MediaFormatCatalog.extractExtension(fileNameHint)
                            val spec = com.example.playback.MediaFormatCatalog.findContainerByExtension(ext)
                            playbackError = com.example.playback.PlaybackFailureDiagnosis(
                                category = com.example.playback.FailureCategory.VIDEO_DECODER_UNSUPPORTED,
                                title = strings.formatCannotPlayVideo(spec?.name ?: ext.uppercase().ifBlank { strings.unknown }),
                                reason = strings.formatDualEngineAttempted(reason),
                                failingMime = failingCodec,
                                containerLabel = spec?.name ?: ext.uppercase().ifBlank { strings.unknown },
                                failedDecoderName = activeBackend.badgeLabel,
                                canTrySoftwareDecoder = false,
                                canContinueWithoutAudio = false
                            )
                        }
                    }
                )
            )
            vlcController = controller
            controller.openAndPlay(
                uriString = fileUriString,
                displayHint = fileNameHint,
                startPositionMs = resumePosMs.coerceAtLeast(0L)
            )
            onDispose {
                if (vlcController === controller) {
                    vlcController = null
                }
                controller.release()
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                if (!item.isVideo || isUsingLibVlc) return
                val unsupportedMime = com.example.playback.MixVideoPlayerEngine.findUnsupportedVideoMime(tracks)
                if (unsupportedMime != null) {
                    val next = engineCoordinator.nextFallbackBackendAfterFailure(
                        com.example.playback.VideoEngineBackend.MEDIA3_EXOPLAYER
                    )
                    if (next != null) {
                        resumePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        activeBackend = next
                    }
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (isUsingLibVlc) return
                val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val errCtx = com.example.playback.MixVideoPlayerEngine.extractErrorDetails(error)
                if (item.isVideo) {
                    val isContainerOrVideoError =
                        errCtx.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                            errCtx.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                            errCtx.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                            errCtx.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                            errCtx.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED ||
                            errCtx.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                            errCtx.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
                    if (isContainerOrVideoError) {
                        val nextEngine = engineCoordinator.nextFallbackBackendAfterFailure(
                            com.example.playback.VideoEngineBackend.MEDIA3_EXOPLAYER
                        )
                        if (nextEngine != null) {
                            resumePosMs = savedPos
                            activeBackend = nextEngine
                            return
                        }
                    }
                }
                val caps = com.example.playback.MediaCodecCapabilityInspector.probeMimeCapability(errCtx.failingMime)
                val action = fallbackController.evaluateFailure(
                    errorCode = errCtx.errorCode,
                    errorCodeName = errCtx.errorCodeName,
                    failingMime = errCtx.failingMime,
                    isVideoTrack = errCtx.isVideoTrack,
                    isAudioTrack = errCtx.isAudioTrack,
                    failedDecoderName = errCtx.failedDecoderName,
                    fileNameOrUri = item.title.ifBlank { file.name },
                    hasSoftwareDecoderForMime = caps.hasSoftwareDecoder,
                    hasAlternateDecoderForMime = (caps.hardwareDecoders.size + caps.softwareDecoders.size) > 1,
                    isVideoOnlyAllowed = item.isVideo,
                    rawMessage = errCtx.rawMessage
                )
                when (action) {
                    is com.example.playback.DecoderFallbackAction.RetryWithMode -> {
                        resumePosMs = savedPos
                        activeMode = action.nextMode
                        rebuildKey++
                    }
                    is com.example.playback.DecoderFallbackAction.ShowFailure -> {
                        playbackError = action.diagnosis
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isUsingLibVlc) return
                if (isPlaying) {
                    playbackError = null
                    fallbackController.recordSuccessfulStart()
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            exoPlayer.release()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack)
        ) {
            if (item.isVideo) {
                if (!isUsingLibVlc) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = true
                                setShowNextButton(false)
                                setShowPreviousButton(false)
                                subtitleView?.visibility = android.view.View.GONE
                            }
                        },
                        update = { pv ->
                            pv.player = exoPlayer
                            pv.subtitleView?.visibility = android.view.View.GONE
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            org.videolan.libvlc.util.VLCVideoLayout(ctx).apply {
                                keepScreenOn = true
                                vlcController?.attachVideoLayout(this)
                            }
                        },
                        update = { layout ->
                            layout.keepScreenOn = vlcIsPlaying
                            vlcController?.attachVideoLayout(layout)
                        },
                        onRelease = {
                            vlcController?.detachVideoLayout()
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Minimal LibVLC transport bar inside Vault video dialog
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0x99000000))
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = { vlcController?.togglePlayPause() },
                            modifier = Modifier
                                .size(48.dp)
                                .press3D(style = Press3DStyle.ICON)
                        ) {
                            Icon(
                                imageVector = if (vlcIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (vlcIsPlaying) strings.pause else strings.play,
                                tint = Color.White
                            )
                        }
                        val safeDur = vlcDurationMs.coerceAtLeast(1L).toFloat()
                        androidx.compose.material3.Slider(
                            value = (vlcPositionMs.toFloat() / safeDur).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                vlcController?.seekTo((frac * safeDur).toLong())
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = activeBackend.badgeLabel,
                            color = NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                // Audio Player Visualizer placeholder (Audio engine intentionally untouched)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(ElectricBlue.copy(alpha = 0.2f))
                            .border(2.dp, ElectricBlue, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Audiotrack,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.size(60.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = item.title,
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(strings.formatPlayingEncryptedVaultAudio(activeMode.badgeLabel), color = NeonCyan, fontSize = 12.sp)
                }
            }

            playbackError?.let { failure ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xEE000000))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .panel3DEnter()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF141416))
                            .border(1.dp, Color(0xFF28282C), RoundedCornerShape(18.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp)
                    ) {
                        Text(
                            text = failure.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = failure.reason,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (item.isVideo && activeBackend != com.example.playback.VideoEngineBackend.LIBVLC_SW_FFMPEG) {
                            androidx.compose.material3.Button(
                                onClick = {
                                    playbackError = null
                                    resumePosMs = if (isUsingLibVlc) vlcPositionMs else exoPlayer.currentPosition.coerceAtLeast(0L)
                                    engineCoordinator.forceBackend(com.example.playback.VideoEngineBackend.LIBVLC_SW_FFMPEG)
                                    activeBackend = com.example.playback.VideoEngineBackend.LIBVLC_SW_FFMPEG
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(strings.switchToFfmpegSoftware, textAlign = TextAlign.Center)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (!isUsingLibVlc && failure.canContinueWithoutAudio && item.isVideo) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    playbackError = null
                                    fallbackController.forceMode(com.example.playback.DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED)
                                    activeMode = com.example.playback.DecoderPlaybackMode.VIDEO_ONLY_AUDIO_MUTED
                                    rebuildKey++
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .press3D(style = Press3DStyle.BUTTON)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(strings.playVideoWithoutAudio, color = Color.White, textAlign = TextAlign.Center)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .press3D(style = Press3DStyle.BUTTON)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(strings.close, color = Color.White, textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            // Close Button (preserves 48dp accessible touch target with 40dp visual circle)
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .press3D(style = Press3DStyle.ICON)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x66000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = strings.close,
                        tint = Color.White
                    )
                }
            }
        }
    }
}
