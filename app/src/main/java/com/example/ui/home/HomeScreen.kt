package com.example.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import android.app.Activity
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.model.VideoFolder
import com.example.data.model.VideoItem
import com.example.data.model.formatDuration
import com.example.data.repository.RenameResult
import com.example.security.PrivateVaultManager
import com.example.security.PublicDeleteOutcome
import com.example.security.VaultImportResult
import com.example.speech.MediaSearchMatcher
import com.example.speech.VoiceSearchController
import com.example.ui.components.BulkOperationProgressDialog
import com.example.ui.components.MultiSelectBottomActionBar
import com.example.ui.components.MultiSelectTopBar
import com.example.ui.components.RenameMediaDialog
import com.example.ui.components.VideoCard
import com.example.ui.components.VideoThumbnail
import com.example.ui.components.VoiceSearchDialog
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.heading3DEnter
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.ui.theme.screen3DEnter
import com.example.util.MediaShareHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val FolderCardOverlayBrush = Brush.verticalGradient(
    listOf(
        Color.Black.copy(alpha = 0.25f),
        Color.Transparent,
        Color.Black.copy(alpha = 0.55f)
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onVideoClick: (VideoItem, List<VideoItem>, Long) -> Unit,
    onDeleteVideo: ((VideoItem) -> Unit)? = null,
    onBulkDeleteVideos: ((List<VideoItem>) -> Unit)? = null,
    onRequestRenameConsent: ((RenameResult.RequiresConsent, (RenameResult) -> Unit) -> Unit)? = null,
    isActiveTab: Boolean = true,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val videos by viewModel.displayedVideos.collectAsState()
    val rawVideos by viewModel.rawVideos.collectAsState()
    val videoFolders by viewModel.videoFolders.collectAsState()
    val selectedFolder by viewModel.selectedFolder.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val isGridLayout by viewModel.isGridLayout.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val history by viewModel.history.collectAsState()
    val folderHistory by viewModel.folderHistory.collectAsState()
    val favoriteUriSet by viewModel.favoriteUriSet.collectAsState()
    val pullToRefreshState = rememberPullToRefreshState()

    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val vaultManagerLazy = remember(context) { lazy(LazyThreadSafetyMode.NONE) { PrivateVaultManager(context) } }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var isSortMenuOpen by remember { mutableStateOf(false) }
    var showVoiceSearchDialog by remember { mutableStateOf(false) }

    // Global Rename & Multi-Select state
    var selectedVideoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val isSelectionMode by remember { derivedStateOf { selectedVideoIds.isNotEmpty() } }
    var videoPendingRename by remember { mutableStateOf<VideoItem?>(null) }
    var renameError by remember { mutableStateOf<String?>(null) }

    // Bulk Move-to-Private Folder state
    var isBulkLocking by remember { mutableStateOf(false) }
    var bulkLockIndex by remember { mutableIntStateOf(0) }
    var bulkLockTotal by remember { mutableIntStateOf(0) }
    var bulkLockCurrentName by remember { mutableStateOf("") }
    var bulkLockSucceeded by remember { mutableIntStateOf(0) }
    var bulkLockFailures by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingBulkLockQueue by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var pendingConsentVaultUri by remember { mutableStateOf<Uri?>(null) }
    var pendingConsentVaultItemId by remember { mutableStateOf<String?>(null) }
    var pendingConsentVideoTitle by remember { mutableStateOf("") }
    var activeBulkLockJob by remember { mutableStateOf<Job?>(null) }
    var bulkLockSummaryMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedFolder?.id, selectedCategory) {
        if (selectedVideoIds.isNotEmpty()) {
            selectedVideoIds = emptySet()
        }
    }
    LaunchedEffect(rawVideos) {
        if (selectedVideoIds.isNotEmpty()) {
            val validIds = rawVideos.mapTo(HashSet()) { it.id }
            val pruned = selectedVideoIds.intersect(validIds)
            if (pruned.size != selectedVideoIds.size) {
                selectedVideoIds = pruned
            }
        }
    }

    val toggleSelection: (VideoItem) -> Unit = { video ->
        selectedVideoIds = if (video.id in selectedVideoIds) {
            selectedVideoIds - video.id
        } else {
            selectedVideoIds + video.id
        }
    }

    var finishBulkLockRef by remember { mutableStateOf<() -> Unit>({}) }
    var processBulkLockRef by remember { mutableStateOf<(List<VideoItem>) -> Unit>({}) }

    val finalizeBulkLock: () -> Unit = {
        val succeeded = bulkLockSucceeded
        val failures = bulkLockFailures
        val total = bulkLockTotal
        isBulkLocking = false
        activeBulkLockJob = null
        pendingBulkLockQueue = emptyList()
        bulkLockIndex = 0
        bulkLockTotal = 0
        bulkLockCurrentName = ""
        bulkLockSucceeded = 0
        bulkLockFailures = emptyList()
        selectedVideoIds = emptySet()
        viewModel.loadVideos(forceRefresh = true)
        if (total > 0) {
            if (failures.isEmpty()) {
                Toast.makeText(
                    context,
                    strings.formatBulkMovedPrivate(succeeded, total),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                bulkLockSummaryMessage = strings.formatBulkMovedPrivate(succeeded, total) +
                    "\n\n• " + failures.joinToString("\n• ")
            }
        }
    }
    finishBulkLockRef = finalizeBulkLock

    val bulkPrivateConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val targetUri = pendingConsentVaultUri
        val itemId = pendingConsentVaultItemId
        val failedTitle = pendingConsentVideoTitle
        val remaining = pendingBulkLockQueue
        pendingConsentVaultUri = null
        pendingConsentVaultItemId = null
        pendingConsentVideoTitle = ""
        pendingBulkLockQueue = emptyList()

        if (activityResult.resultCode == Activity.RESULT_OK && targetUri != null) {
            vaultManagerLazy.value.confirmPublicOriginalRemoved(targetUri, null, itemId)
            bulkLockSucceeded += 1
        } else {
            if (itemId != null) {
                vaultManagerLazy.value.rollbackUnremovedImport(itemId)
            }
            bulkLockFailures = bulkLockFailures + "$failedTitle: ${strings.systemPermissionDeclined}"
        }

        if (remaining.isNotEmpty()) {
            processBulkLockRef(remaining)
        } else {
            finishBulkLockRef()
        }
    }

    val processBulkLockQueue: (List<VideoItem>) -> Unit = { queue ->
        if (queue.isEmpty()) {
            finishBulkLockRef()
        } else {
            isBulkLocking = true
            val job = coroutineScope.launch {
                var idx = 0
                while (idx < queue.size) {
                    val video = queue[idx]
                    val remainingAfter = if (idx + 1 < queue.size) queue.subList(idx + 1, queue.size) else emptyList()
                    bulkLockIndex = (bulkLockTotal - remainingAfter.size).coerceAtLeast(1)
                    bulkLockCurrentName = video.displayName.ifBlank { video.title }

                    when (val res = vaultManagerLazy.value.lockAndHideMedia(video)) {
                        is VaultImportResult.Success -> {
                            when (val del = res.publicDeleteOutcome) {
                                is PublicDeleteOutcome.Deleted,
                                is PublicDeleteOutcome.PreservedAsCopy -> {
                                    bulkLockSucceeded += 1
                                }
                                is PublicDeleteOutcome.RequiresUserConsent -> {
                                    pendingConsentVaultUri = del.targetUri
                                    pendingConsentVaultItemId = res.item.id
                                    pendingConsentVideoTitle = bulkLockCurrentName
                                    pendingBulkLockQueue = remainingAfter
                                    isBulkLocking = false
                                    activeBulkLockJob = null
                                    try {
                                        bulkPrivateConsentLauncher.launch(
                                            IntentSenderRequest.Builder(del.intentSender).build()
                                        )
                                    } catch (_: Exception) {
                                        pendingConsentVaultUri = null
                                        pendingConsentVaultItemId = null
                                        pendingConsentVideoTitle = ""
                                        vaultManagerLazy.value.rollbackUnremovedImport(res.item.id)
                                        bulkLockFailures = bulkLockFailures + "$bulkLockCurrentName: ${strings.couldNotPromptDeleteOriginal}"
                                        if (remainingAfter.isNotEmpty()) {
                                            processBulkLockRef(remainingAfter)
                                        } else {
                                            finishBulkLockRef()
                                        }
                                    }
                                    return@launch
                                }
                                is PublicDeleteOutcome.Failed -> {
                                    vaultManagerLazy.value.rollbackUnremovedImport(res.item.id)
                                    bulkLockFailures = bulkLockFailures + "$bulkLockCurrentName: ${del.reason}"
                                }
                            }
                        }
                        is VaultImportResult.Cancelled -> {
                            finishBulkLockRef()
                            Toast.makeText(context, strings.lockCancelledCheckStorage, Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        is VaultImportResult.Failure -> {
                            bulkLockFailures = bulkLockFailures + "$bulkLockCurrentName: ${res.errorMessage}"
                        }
                    }
                    idx++
                }
                finishBulkLockRef()
            }
            activeBulkLockJob = job
        }
    }
    processBulkLockRef = processBulkLockQueue

    val startBulkMoveToPrivate: (List<VideoItem>) -> Unit = { items ->
        if (items.isNotEmpty()) {
            bulkLockTotal = items.size
            bulkLockIndex = 1
            bulkLockSucceeded = 0
            bulkLockFailures = emptyList()
            bulkLockCurrentName = items.first().displayName.ifBlank { items.first().title }
            processBulkLockQueue(items)
        }
    }

    val latestVideos by rememberUpdatedState(rawVideos)
    val latestFolders by rememberUpdatedState(videoFolders)
    val voiceController = remember(context) {
        VoiceSearchController(
            context = context,
            knownVocabularyProvider = {
                buildSet {
                    latestFolders.forEach { folder ->
                        val norm = MediaSearchMatcher.normalizeForMatch(folder.name)
                        if (norm.isNotEmpty()) add(norm)
                    }
                    latestVideos.forEach { video ->
                        val titleNorm = MediaSearchMatcher.normalizeForMatch(video.title)
                        if (titleNorm.isNotEmpty()) add(titleNorm)
                        val displayNorm = MediaSearchMatcher.normalizeForMatch(video.displayName)
                        if (displayNorm.isNotEmpty()) add(displayNorm)
                    }
                }
            },
            onFinalQueryAccepted = { acceptedQuery ->
                isSearchExpanded = true
                viewModel.setSearchQuery(acceptedQuery)
                showVoiceSearchDialog = false
            }
        )
    }
    val voiceState by voiceController.uiState.collectAsState()

    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showVoiceSearchDialog = true
            voiceController.startListening()
        } else {
            Toast.makeText(
                context,
                strings.micPermissionRequired,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val launchVoiceSearch: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showVoiceSearchDialog = true
            voiceController.startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Intercept back button to cancel multi-selection first, then exit folder view
    BackHandler(enabled = isActiveTab && (isSelectionMode || selectedFolder != null)) {
        if (isSelectionMode) {
            selectedVideoIds = emptySet()
        } else {
            viewModel.selectFolder(null)
        }
    }

    GlassBackground(modifier = modifier) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize()
        ) {
            if (isSelectionMode) {
                val visibleIds = remember(videos) { videos.mapTo(HashSet(videos.size)) { it.id } }
                val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedVideoIds }
                MultiSelectTopBar(
                    selectedCount = selectedVideoIds.size,
                    totalCount = visibleIds.size,
                    onCancel = { selectedVideoIds = emptySet() },
                    onToggleSelectAll = {
                        selectedVideoIds = if (allSelected) emptySet() else visibleIds
                    }
                )
            } else if (selectedFolder == null) {
                TopBrandingBar(
                    videoCount = rawVideos.size,
                    folderCount = videoFolders.size,
                    isGridLayout = isGridLayout,
                    onToggleLayout = { viewModel.toggleLayout() },
                    isSearchExpanded = isSearchExpanded,
                    onToggleSearch = {
                        isSearchExpanded = !isSearchExpanded
                        if (!isSearchExpanded) viewModel.setSearchQuery("")
                    },
                    onOpenSortMenu = { isSortMenuOpen = true }
                )
            } else {
                FolderTopBar(
                    folder = selectedFolder!!,
                    videoCount = videos.size,
                    isGridLayout = isGridLayout,
                    onBack = { viewModel.selectFolder(null) },
                    onToggleLayout = { viewModel.toggleLayout() },
                    isSearchExpanded = isSearchExpanded,
                    onToggleSearch = {
                        isSearchExpanded = !isSearchExpanded
                        if (!isSearchExpanded) viewModel.setSearchQuery("")
                    },
                    onOpenSortMenu = { isSortMenuOpen = true }
                )
            }

            // Sort Dropdown
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                DropdownMenu(
                    expanded = isSortMenuOpen,
                    onDismissRequest = { isSortMenuOpen = false },
                    modifier = Modifier
                        .panel3DEnter(key = isSortMenuOpen)
                        .background(theme.dialogBackground)
                        .border(1.dp, theme.border, RoundedCornerShape(16.dp))
                ) {
                    SortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = strings.sortOptionLabel(option),
                                    color = if (option == sortOption) theme.primary else theme.textPrimary,
                                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                    fontWeight = if (option == sortOption) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 14.sp
                                )
                            },
                            onClick = {
                                viewModel.setSortOption(option)
                                isSortMenuOpen = false
                            },
                            modifier = Modifier.press3D(style = Press3DStyle.MENU_ITEM)
                        )
                    }
                }
            }

            // Expandable Search Bar
            AnimatedVisibility(
                visible = isSearchExpanded,
                enter = expandVertically(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)) +
                    fadeIn(animationSpec = tween(durationMillis = 140)),
                exit = shrinkVertically(animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)) +
                    fadeOut(animationSpec = tween(durationMillis = 120))
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = {
                            Text(
                                text = if (selectedFolder == null) strings.searchFoldersAndVideos else strings.formatSearchInFolder(selectedFolder!!.name),
                                color = theme.textMuted,
                                fontFamily = appFontFamilyFor(selectedFolder?.name ?: ""),
                                fontSize = 14.sp
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = theme.primary)
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.setSearchQuery("") },
                                        modifier = Modifier.press3D(style = Press3DStyle.ICON)
                                    ) {
                                        Icon(Icons.Filled.Clear, contentDescription = strings.clear, tint = theme.textMuted)
                                    }
                                }
                                IconButton(
                                    onClick = launchVoiceSearch,
                                    modifier = Modifier
                                        .press3D(style = Press3DStyle.ICON)
                                        .testTag("video_voice_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = strings.voiceSearch,
                                        tint = theme.primary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = theme.primary,
                            unfocusedBorderColor = theme.border,
                            focusedContainerColor = if (theme.isPremiumLight) Color.White else theme.surface,
                            unfocusedContainerColor = if (theme.isPremiumLight) Color.White else theme.surface,
                            focusedTextColor = theme.textPrimary,
                            unfocusedTextColor = theme.textPrimary,
                            cursorColor = theme.primary
                        ),
                        shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_search_input")
                    )
                }
            }

            // Category Filter Chips (Clean transparent background, blue border/text when selected)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(VideoCategory.entries, key = { it.name }) { category ->
                    val isSelected = category == selectedCategory
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setCategory(category) },
                        label = {
                            Text(
                                text = if (selectedFolder == null && category == VideoCategory.ALL) strings.allFolders else strings.videoCategoryLabel(category),
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.Transparent,
                            selectedLabelColor = theme.primary,
                            containerColor = Color.Transparent,
                            labelColor = theme.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = theme.border,
                            selectedBorderColor = theme.primary,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.dp
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshVideos() },
                state = pullToRefreshState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing,
                        containerColor = if (theme.isDark) theme.cardElevated else Color.White,
                        color = theme.primary,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .testTag("home_refresh_indicator")
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("home_pull_to_refresh")
            ) {
            var prevFolderPath by remember { mutableStateOf(selectedFolder?.path) }
            var folderTransitionNonce by remember { mutableStateOf(0) }
            var folderDirection by remember { mutableStateOf(1) }
            val currentFolderPath = selectedFolder?.path
            if (currentFolderPath != prevFolderPath) {
                folderDirection = if (currentFolderPath != null) 1 else -1
                folderTransitionNonce++
                prevFolderPath = currentFolderPath
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (folderTransitionNonce > 0) {
                            Modifier.screen3DEnter(
                                key = (currentFolderPath ?: "root") to folderTransitionNonce,
                                direction = folderDirection
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
            if (isLoading && rawVideos.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = theme.primary, strokeWidth = 3.dp)
                }
            } else if (rawVideos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    EmptyVideoState(
                        onScan = { viewModel.refreshVideos() }
                    )
                }
            } else if (selectedFolder == null && selectedCategory != VideoCategory.ALL) {
                val historyPosByUri = remember(history) {
                    history.associate { it.uri to it.lastPositionMs }
                }
                if (videos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.VideoLibrary,
                                contentDescription = null,
                                tint = theme.textMuted,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.formatNoVideosIn(strings.videoCategoryLabel(selectedCategory)),
                                color = theme.textPrimary,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = when (selectedCategory) {
                                    VideoCategory.FAVORITES -> strings.noFavoritesSubtitle
                                    VideoCategory.RECENT -> strings.noRecentSubtitle
                                    VideoCategory.HDR -> strings.no4kHdrSubtitle
                                    else -> ""
                                },
                                color = theme.textSecondary,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (isGridLayout) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(
                            key = "category_header_grid",
                            contentType = "section_header",
                            span = { GridItemSpan(2) }
                        ) {
                            SectionListHeader(
                                title = "${strings.videoCategoryLabel(selectedCategory)} (${videos.size})",
                                trailing = if (selectedCategory == VideoCategory.RECENT) strings.mostRecent else strings.sortOptionLabel(sortOption)
                            )
                        }

                        items(videos, key = { it.id }, contentType = { "video_card_grid" }) { video ->
                            VideoCard(
                                video = video,
                                isGrid = true,
                                isFavorite = video.uri in favoriteUriSet,
                                isSelectionMode = isSelectionMode,
                                isSelected = video.id in selectedVideoIds,
                                onClick = {
                                    if (isSelectionMode) {
                                        toggleSelection(video)
                                    } else {
                                        val resume = if (selectedCategory == VideoCategory.RECENT) {
                                            historyPosByUri[video.uri] ?: 0L
                                        } else 0L
                                        onVideoClick(video, videos, resume)
                                    }
                                },
                                onLongClick = {
                                    toggleSelection(video)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(video) },
                                onRename = {
                                    renameError = null
                                    videoPendingRename = video
                                },
                                onDelete = { onDeleteVideo?.invoke(video) },
                                onLockSuccess = { viewModel.loadVideos(forceRefresh = true) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "category_header_list", contentType = "section_header") {
                            SectionListHeader(
                                title = "${strings.videoCategoryLabel(selectedCategory)} (${videos.size})",
                                trailing = if (selectedCategory == VideoCategory.RECENT) strings.mostRecent else strings.sortOptionLabel(sortOption)
                            )
                        }

                        items(videos, key = { it.id }, contentType = { "video_card_list" }) { video ->
                            VideoCard(
                                video = video,
                                isGrid = false,
                                isFavorite = video.uri in favoriteUriSet,
                                isSelectionMode = isSelectionMode,
                                isSelected = video.id in selectedVideoIds,
                                onClick = {
                                    if (isSelectionMode) {
                                        toggleSelection(video)
                                    } else {
                                        val resume = if (selectedCategory == VideoCategory.RECENT) {
                                            historyPosByUri[video.uri] ?: 0L
                                        } else 0L
                                        onVideoClick(video, videos, resume)
                                    }
                                },
                                onLongClick = {
                                    toggleSelection(video)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(video) },
                                onRename = {
                                    renameError = null
                                    videoPendingRename = video
                                },
                                onDelete = { onDeleteVideo?.invoke(video) },
                                onLockSuccess = { viewModel.loadVideos(forceRefresh = true) }
                            )
                        }
                    }
                }
            } else if (selectedFolder == null) {
                if (isGridLayout) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (selectedCategory == VideoCategory.ALL && history.isNotEmpty() && searchQuery.isBlank()) {
                            item(
                                key = "recent_section_grid",
                                contentType = "recent_section",
                                span = { GridItemSpan(2) }
                            ) {
                                RecentlyPlayedSection(
                                    historyList = history,
                                    allVideos = rawVideos,
                                    onVideoClick = onVideoClick,
                                    currentFolderVideos = null
                                )
                            }
                        }

                        item(
                            key = "folders_header_grid",
                            contentType = "section_header",
                            span = { GridItemSpan(2) }
                        ) {
                            SectionListHeader(
                                title = "${strings.videoFolders} (${videoFolders.size})",
                                trailing = strings.sortOptionLabel(sortOption)
                            )
                        }

                        items(videoFolders, key = { it.id }, contentType = { "folder_card_grid" }) { folder ->
                            FolderCard(
                                folder = folder,
                                isGrid = true,
                                onClick = { viewModel.selectFolder(folder) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (selectedCategory == VideoCategory.ALL && history.isNotEmpty() && searchQuery.isBlank()) {
                            item(key = "recent_section_list", contentType = "recent_section") {
                                RecentlyPlayedSection(
                                    historyList = history,
                                    allVideos = rawVideos,
                                    onVideoClick = onVideoClick,
                                    currentFolderVideos = null
                                )
                            }
                        }

                        item(key = "folders_header_list", contentType = "section_header") {
                            SectionListHeader(
                                title = "${strings.videoFolders} (${videoFolders.size})",
                                trailing = strings.sortOptionLabel(sortOption)
                            )
                        }

                        items(videoFolders, key = { it.id }, contentType = { "folder_card_list" }) { folder ->
                            FolderCard(
                                folder = folder,
                                isGrid = false,
                                onClick = { viewModel.selectFolder(folder) }
                            )
                        }
                    }
                }
            } else {
                val folder = selectedFolder!!

                if (isGridLayout) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (selectedCategory == VideoCategory.ALL && folderHistory.isNotEmpty() && searchQuery.isBlank()) {
                            item(
                                key = "folder_recent_grid",
                                contentType = "recent_section",
                                span = { GridItemSpan(2) }
                            ) {
                                RecentlyPlayedSection(
                                    historyList = folderHistory,
                                    allVideos = rawVideos,
                                    onVideoClick = onVideoClick,
                                    currentFolderVideos = videos
                                )
                            }
                        }

                        item(
                            key = "folder_header_grid",
                            contentType = "section_header",
                            span = { GridItemSpan(2) }
                        ) {
                            SectionListHeader(
                                title = "${folder.name} (${videos.size})",
                                trailing = strings.sortOptionLabel(sortOption)
                            )
                        }

                        items(videos, key = { it.id }, contentType = { "video_card_grid" }) { video ->
                            VideoCard(
                                video = video,
                                isGrid = true,
                                isFavorite = video.uri in favoriteUriSet,
                                isSelectionMode = isSelectionMode,
                                isSelected = video.id in selectedVideoIds,
                                onClick = {
                                    if (isSelectionMode) toggleSelection(video)
                                    else onVideoClick(video, videos, 0L)
                                },
                                onLongClick = { toggleSelection(video) },
                                onToggleFavorite = { viewModel.toggleFavorite(video) },
                                onRename = {
                                    renameError = null
                                    videoPendingRename = video
                                },
                                onDelete = { onDeleteVideo?.invoke(video) },
                                onLockSuccess = { viewModel.loadVideos(forceRefresh = true) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (selectedCategory == VideoCategory.ALL && folderHistory.isNotEmpty() && searchQuery.isBlank()) {
                            item(key = "folder_recent_list", contentType = "recent_section") {
                                RecentlyPlayedSection(
                                    historyList = folderHistory,
                                    allVideos = rawVideos,
                                    onVideoClick = onVideoClick,
                                    currentFolderVideos = videos
                                )
                            }
                        }

                        item(key = "folder_header_list", contentType = "section_header") {
                            SectionListHeader(
                                title = "${folder.name} (${videos.size})",
                                trailing = strings.sortOptionLabel(sortOption)
                            )
                        }

                        items(videos, key = { it.id }, contentType = { "video_card_list" }) { video ->
                            VideoCard(
                                video = video,
                                isGrid = false,
                                isFavorite = video.uri in favoriteUriSet,
                                isSelectionMode = isSelectionMode,
                                isSelected = video.id in selectedVideoIds,
                                onClick = {
                                    if (isSelectionMode) toggleSelection(video)
                                    else onVideoClick(video, videos, 0L)
                                },
                                onLongClick = { toggleSelection(video) },
                                onToggleFavorite = { viewModel.toggleFavorite(video) },
                                onRename = {
                                    renameError = null
                                    videoPendingRename = video
                                },
                                onDelete = { onDeleteVideo?.invoke(video) },
                                onLockSuccess = { viewModel.loadVideos(forceRefresh = true) }
                            )
                        }
                    }
                }
            }
            }
            }
        }

        if (isSelectionMode) {
            val selectedVideos = remember(selectedVideoIds, videos, rawVideos) {
                val source = if (videos.isNotEmpty()) videos else rawVideos
                source.filter { it.id in selectedVideoIds }
            }
            MultiSelectBottomActionBar(
                selectedCount = selectedVideos.size,
                onFavorite = {
                    viewModel.addFavoritesBulk(selectedVideos)
                    Toast.makeText(context, strings.addedToFavoritesBulk, Toast.LENGTH_SHORT).show()
                    selectedVideoIds = emptySet()
                },
                onShare = {
                    MediaShareHelper.shareVideos(context, selectedVideos, strings)
                },
                onMoveToPrivate = {
                    startBulkMoveToPrivate(selectedVideos)
                },
                onDelete = {
                    onBulkDeleteVideos?.invoke(selectedVideos)
                    selectedVideoIds = emptySet()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 600.dp)
                    .padding(bottom = 86.dp)
            )
        }
        }
    }

    videoPendingRename?.let { targetVideo ->
        val siblingNamesLower = remember(targetVideo, rawVideos) {
            rawVideos
                .filter {
                    it.id != targetVideo.id &&
                        it.bucketName.equals(targetVideo.bucketName, ignoreCase = true)
                }
                .map { (it.displayName.ifBlank { it.title }).lowercase(java.util.Locale.ROOT) }
                .toSet()
        }
        RenameMediaDialog(
            currentFileName = targetVideo.displayName.ifBlank { targetVideo.title },
            existingFileNamesLower = siblingNamesLower,
            externalError = renameError,
            onConfirm = { newBaseName ->
                viewModel.renameVideo(
                    video = targetVideo,
                    newBaseName = newBaseName,
                    onRequiresConsent = { consent ->
                        videoPendingRename = null
                        renameError = null
                        if (onRequestRenameConsent != null) {
                            onRequestRenameConsent(consent) { result ->
                                when (result) {
                                    is RenameResult.Success -> Toast.makeText(
                                        context,
                                        strings.fileRenamedSuccess,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    is RenameResult.Failure -> Toast.makeText(
                                        context,
                                        result.error,
                                        Toast.LENGTH_LONG
                                    ).show()
                                    is RenameResult.RequiresConsent -> Unit
                                }
                            }
                        } else {
                            Toast.makeText(
                                context,
                                strings.systemPermissionDeclined,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onComplete = { result ->
                        when (result) {
                            is RenameResult.Success -> {
                                videoPendingRename = null
                                renameError = null
                                Toast.makeText(context, strings.fileRenamedSuccess, Toast.LENGTH_SHORT).show()
                            }
                            is RenameResult.Failure -> {
                                renameError = result.error
                            }
                            is RenameResult.RequiresConsent -> Unit
                        }
                    }
                )
            },
            onDismiss = {
                videoPendingRename = null
                renameError = null
            }
        )
    }

    if (isBulkLocking) {
        BulkOperationProgressDialog(
            title = strings.encryptingAes256,
            currentIndex = bulkLockIndex,
            totalCount = bulkLockTotal,
            currentFileName = bulkLockCurrentName,
            cancelLabel = strings.cancel,
            onCancel = { activeBulkLockJob?.cancel() }
        )
    }

    bulkLockSummaryMessage?.let { summary ->
        AlertDialog(
            onDismissRequest = { bulkLockSummaryMessage = null },
            title = { Text(strings.importSummary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(summary, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { bulkLockSummaryMessage = null },
                    modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.ok, color = theme.primary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = theme.dialogBackground,
            shape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 18.dp),
            modifier = Modifier.panel3DEnter()
        )
    }

    if (showVoiceSearchDialog) {
        VoiceSearchDialog(
            state = voiceState,
            onSelectLanguageMode = { mode -> voiceController.setLanguageMode(mode) },
            onRetry = { voiceController.startListening() },
            onDoneSpeaking = { voiceController.stopAndFinalizeOrCancel() },
            onDismiss = {
                voiceController.cancelAndReset()
                showVoiceSearchDialog = false
            }
        )
    }
}

@Composable
private fun SectionListHeader(
    title: String,
    trailing: String
) {
    val theme = LocalThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = theme.textPrimary,
            fontFamily = appFontFamilyFor(title),
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = trailing,
            color = theme.primary,
            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun TopBrandingBar(
    videoCount: Int,
    folderCount: Int,
    isGridLayout: Boolean,
    onToggleLayout: () -> Unit,
    isSearchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onOpenSortMenu: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
        ) {
            // Preserved Mix Video Play Icon Logo
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .then(
                        if (theme.isPremiumLight) {
                            Modifier.shadow(
                                elevation = 6.dp,
                                shape = CircleShape,
                                ambientColor = theme.primary.copy(alpha = 0.25f),
                                spotColor = theme.primary.copy(alpha = 0.35f)
                            )
                        } else Modifier
                    )
                    .clip(CircleShape)
                    .background(theme.primary)
                    .testTag("home_logo_icon"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = strings.mixVideoLogo,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.heading3DEnter(key = "home_header")
            ) {
                Text(
                    text = strings.appName,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.formatFoldersAndVideos(folderCount, videoCount),
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            GlassActionButton(
                icon = Icons.Filled.Search,
                contentDescription = strings.search,
                isActive = isSearchExpanded,
                onClick = onToggleSearch,
                modifier = Modifier.testTag("home_search_button")
            )

            GlassActionButton(
                icon = if (isGridLayout) Icons.Filled.ViewList else Icons.Filled.GridView,
                contentDescription = strings.toggleView,
                isActive = false,
                onClick = onToggleLayout,
                modifier = Modifier.testTag("home_layout_toggle_button")
            )

            GlassActionButton(
                icon = Icons.Filled.Sort,
                contentDescription = strings.sort,
                isActive = false,
                onClick = onOpenSortMenu,
                modifier = Modifier.testTag("home_sort_button")
            )
        }
    }
}

@Composable
private fun FolderTopBar(
    folder: VideoFolder,
    videoCount: Int,
    isGridLayout: Boolean,
    onBack: () -> Unit,
    onToggleLayout: () -> Unit,
    isSearchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onOpenSortMenu: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .press3D(style = Press3DStyle.ICON)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = 21.dp),
                        onClick = onBack
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(theme.surface)
                        .border(1.dp, theme.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.backToFolders,
                        tint = theme.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = folder.name,
                    color = theme.textPrimary,
                    fontFamily = appFontFamilyFor(folder.name),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = strings.formatVideosAndSize(videoCount, folder.formattedSize),
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            GlassActionButton(
                icon = Icons.Filled.Search,
                contentDescription = strings.search,
                isActive = isSearchExpanded,
                onClick = onToggleSearch,
                modifier = Modifier.testTag("folder_search_button")
            )

            GlassActionButton(
                icon = if (isGridLayout) Icons.Filled.ViewList else Icons.Filled.GridView,
                contentDescription = strings.toggleView,
                isActive = false,
                onClick = onToggleLayout,
                modifier = Modifier.testTag("folder_layout_toggle_button")
            )

            GlassActionButton(
                icon = Icons.Filled.Sort,
                contentDescription = strings.sort,
                isActive = false,
                onClick = onOpenSortMenu,
                modifier = Modifier.testTag("folder_sort_button")
            )
        }
    }
}

@Composable
fun FolderCard(
    folder: VideoFolder,
    isGrid: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    if (isGrid) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .press3D(style = Press3DStyle.CARD)
                .clickable(onClick = onClick)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (theme.isDark) theme.surface else Color(0xFFF1F5F9))
            ) {
                if (folder.latestVideo != null) {
                    VideoThumbnail(
                        video = folder.latestVideo,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FolderCardOverlayBrush)
                )

                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(theme.primary)
                        .align(Alignment.TopStart),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .align(Alignment.BottomEnd)
                ) {
                    Text(
                        text = "${folder.videoCount}",
                        color = Color.White,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 8.dp)
            ) {
                Text(
                    text = folder.name,
                    color = theme.textPrimary,
                    fontFamily = appFontFamilyFor(folder.name),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.formatVideosAndSize(folder.videoCount, folder.formattedSize),
                    color = theme.primary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .press3D(style = Press3DStyle.CARD)
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (theme.isDark) theme.surface else Color(0xFFF1F5F9))
            ) {
                if (folder.latestVideo != null) {
                    VideoThumbnail(
                        video = folder.latestVideo,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(theme.primary.copy(alpha = 0.92f))
                        .align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    color = theme.textPrimary,
                    fontFamily = appFontFamilyFor(folder.name),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = strings.formatVideosAndSize(folder.videoCount, folder.formattedSize),
                    color = theme.primary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (folder.path.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = folder.path,
                        color = theme.textMuted,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = strings.formatOpenFolder(folder.name),
                tint = theme.textMuted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
fun GlassActionButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    val bgColor = if (theme.isPremiumLight) Color.White else theme.surface
    val tintColor = if (isActive) theme.primary else theme.textPrimary

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .press3D(style = Press3DStyle.ICON)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 21.dp),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(
                    1.dp,
                    if (isActive) theme.primary else theme.border,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tintColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RecentlyPlayedSection(
    historyList: List<PlaybackHistoryEntity>,
    allVideos: List<VideoItem>,
    onVideoClick: (VideoItem, List<VideoItem>, Long) -> Unit,
    currentFolderVideos: List<VideoItem>? = null
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    val videosByUri = remember(allVideos) { allVideos.associateBy { it.uri } }
    val visibleHistory = remember(historyList, videosByUri) {
        historyList.filter { it.uri in videosByUri }.take(6)
    }
    if (visibleHistory.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = strings.recentlyPlayed,
                color = theme.textPrimary,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = visibleHistory,
                key = { it.uri },
                contentType = { "recent_video_card" }
            ) { historyItem ->
                val video = videosByUri[historyItem.uri] ?: return@items

                val progress = if (historyItem.durationMs > 0) {
                    (historyItem.lastPositionMs.toFloat() / historyItem.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Column(
                    modifier = Modifier
                        .width(152.dp)
                        .press3D(style = Press3DStyle.CARD)
                        .clickable {
                            val targetPlaylist = if (currentFolderVideos != null && currentFolderVideos.isNotEmpty()) {
                                currentFolderVideos
                            } else {
                                val folderVideos = allVideos.filter {
                                    it.bucketName == video.bucketName || (it.bucketName.isBlank() && video.bucketName.isBlank())
                                }
                                if (folderVideos.isNotEmpty()) folderVideos else listOf(video)
                            }
                            onVideoClick(video, targetPlaylist, historyItem.lastPositionMs)
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9.5f)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        VideoThumbnail(
                            video = video,
                            modifier = Modifier.fillMaxSize()
                        )

                        LinearProgressIndicator(
                            progress = { progress },
                            color = theme.primary,
                            trackColor = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .align(Alignment.BottomCenter)
                        )
                    }

                    Column(modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)) {
                        Text(
                            text = video.title,
                            color = theme.textPrimary,
                            fontFamily = appFontFamilyFor(video.title),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.formatResume(formatDuration(historyItem.lastPositionMs)),
                            color = theme.primary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyVideoState(
    onScan: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.VideoLibrary,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(44.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = strings.noVideosFound,
                color = theme.textPrimary,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.noVideosFoundDesc,
                color = theme.textSecondary,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            Button(
                onClick = onScan,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(48.dp)
                    .press3D(style = Press3DStyle.BUTTON)
                    .testTag("scan_storage_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.scanStorage,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
