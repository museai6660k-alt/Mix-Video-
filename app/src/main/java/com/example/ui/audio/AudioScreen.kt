package com.example.ui.audio

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import com.example.ui.components.AudioSleepTimerDialog
import com.example.util.MediaShareHelper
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.data.local.PlaylistEntity
import com.example.data.model.AudioItem
import com.example.data.repository.RenameResult
import com.example.security.PrivateVaultManager
import com.example.security.PublicDeleteOutcome
import com.example.security.VaultImportResult
import com.example.speech.MediaSearchMatcher
import com.example.speech.VoiceSearchController
import com.example.ui.components.MultiSelectBottomActionBar
import com.example.ui.components.MultiSelectTopBar
import com.example.ui.components.RenameMediaDialog
import com.example.ui.components.SelectionCheckBadge
import com.example.ui.components.VoiceSearchDialog
import com.example.ui.home.GlassActionButton
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusFavorite
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.heading3DEnter
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.ui.theme.screen3DEnter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioScreen(
    viewModel: AudioViewModel,
    onOpenFullPlayer: () -> Unit,
    onDeleteAudio: ((AudioItem) -> Unit)? = null,
    onBulkDeleteAudios: ((List<AudioItem>) -> Unit)? = null,
    onRequestRenameConsent: ((RenameResult.RequiresConsent, (RenameResult) -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val audios by viewModel.displayedAudios.collectAsState()
    val rawAudios by viewModel.rawAudios.collectAsState()
    val currentAudio by viewModel.currentAudio.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val favoriteUriSet by viewModel.favoriteUriSet.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val hasCompletedInitialScan by viewModel.hasCompletedInitialScan.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val lastPlaybackError by viewModel.lastPlaybackError.collectAsState()
    val pullToRefreshState = rememberPullToRefreshState()

    val effectiveAudios = if (audios.isNotEmpty() || selectedTab != AudioTab.ALL_SONGS || searchQuery.isNotBlank()) {
        audios
    } else {
        rawAudios
    }

    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(lastPlaybackError) {
        val msg = lastPlaybackError
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearPlaybackError()
        }
    }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var audioToAddToPlaylist by remember { mutableStateOf<AudioItem?>(null) }
    var showAudioSleepTimerDialog by remember { mutableStateOf(false) }
    var showVoiceSearchDialog by remember { mutableStateOf(false) }
    var pendingVaultLockAudio by remember { mutableStateOf<AudioItem?>(null) }
    var audioForInfo by remember { mutableStateOf<AudioItem?>(null) }

    // Global Rename, Multi-Select & Browsable Playlist state
    var selectedAudioIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val isSelectionMode by remember { derivedStateOf { selectedAudioIds.isNotEmpty() } }
    var audioPendingRename by remember { mutableStateOf<AudioItem?>(null) }
    var resolvedRenameFileName by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }
    var openedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }

    LaunchedEffect(selectedTab) {
        selectedAudioIds = emptySet()
        if (selectedTab != AudioTab.PLAYLISTS) {
            openedPlaylist = null
        }
    }
    LaunchedEffect(openedPlaylist?.id) {
        selectedAudioIds = emptySet()
    }
    LaunchedEffect(playlists) {
        val currentOpen = openedPlaylist
        if (currentOpen != null && playlists.none { it.id == currentOpen.id }) {
            openedPlaylist = null
        }
    }
    LaunchedEffect(rawAudios) {
        if (selectedAudioIds.isNotEmpty()) {
            val validIds = rawAudios.mapTo(HashSet()) { it.id }
            val pruned = selectedAudioIds.intersect(validIds)
            if (pruned.size != selectedAudioIds.size) {
                selectedAudioIds = pruned
            }
        }
    }
    LaunchedEffect(audioPendingRename?.id) {
        val target = audioPendingRename
        resolvedRenameFileName = if (target != null) {
            viewModel.resolveAudioFileName(target)
        } else {
            ""
        }
    }

    val playlistItemsFlow = remember(openedPlaylist?.id) {
        openedPlaylist?.let { viewModel.getPlaylistItemsFlow(it.id) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }
    val openedPlaylistEntries by playlistItemsFlow.collectAsState(initial = emptyList())
    val openedPlaylistAudios = remember(openedPlaylistEntries, rawAudios, searchQuery) {
        if (openedPlaylistEntries.isEmpty()) {
            emptyList()
        } else {
            val byUri = rawAudios.associateBy { it.uri }
            val mapped = openedPlaylistEntries.mapNotNull { byUri[it.uri] }
            if (searchQuery.isBlank()) {
                mapped
            } else {
                mapped.filter {
                    MediaSearchMatcher.matchesAnyField(searchQuery, it.title, it.artist, it.album)
                }
            }
        }
    }
    val currentListAudios = if (selectedTab == AudioTab.PLAYLISTS && openedPlaylist != null) {
        openedPlaylistAudios
    } else {
        effectiveAudios
    }
    val toggleSelection: (AudioItem) -> Unit = { audio ->
        selectedAudioIds = if (audio.id in selectedAudioIds) {
            selectedAudioIds - audio.id
        } else {
            selectedAudioIds + audio.id
        }
    }

    pendingVaultLockAudio?.let { lockTarget ->
        AudioVaultLockHost(
            audio = lockTarget,
            onLockSuccess = { viewModel.loadAudios(forceRefresh = true) },
            onFinished = { pendingVaultLockAudio = null }
        )
    }

    audioForInfo?.let { infoTarget ->
        AudioInformationDialog(
            audio = infoTarget,
            onDismiss = { audioForInfo = null }
        )
    }

    val latestAudios by rememberUpdatedState(rawAudios)
    val voiceController = remember(context) {
        VoiceSearchController(
            context = context,
            knownVocabularyProvider = {
                buildSet {
                    latestAudios.forEach { audio ->
                        val t = MediaSearchMatcher.normalizeForMatch(audio.title)
                        if (t.isNotEmpty()) add(t)
                        val a = MediaSearchMatcher.normalizeForMatch(audio.artist)
                        if (a.isNotEmpty()) add(a)
                        val al = MediaSearchMatcher.normalizeForMatch(audio.album)
                        if (al.isNotEmpty()) add(al)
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

    BackHandler(enabled = isSelectionMode || (selectedTab == AudioTab.PLAYLISTS && openedPlaylist != null)) {
        if (isSelectionMode) {
            selectedAudioIds = emptySet()
        } else {
            openedPlaylist = null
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
                val visibleIds = remember(currentListAudios) { currentListAudios.mapTo(HashSet(currentListAudios.size)) { it.id } }
                val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedAudioIds }
                MultiSelectTopBar(
                    selectedCount = selectedAudioIds.size,
                    totalCount = visibleIds.size,
                    onCancel = { selectedAudioIds = emptySet() },
                    onToggleSelectAll = {
                        selectedAudioIds = if (allSelected) emptySet() else visibleIds
                    }
                )
            } else {
            // Top Branding Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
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
                            .testTag("audio_logo_icon"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = strings.audioMusic,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        modifier = Modifier.heading3DEnter(key = "audio_header")
                    ) {
                        Text(
                            text = strings.audioMusic,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.formatTracksAvailable(rawAudios.size),
                            color = theme.textSecondary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    GlassActionButton(
                        icon = Icons.Filled.Search,
                        contentDescription = strings.search,
                        isActive = isSearchExpanded,
                        onClick = {
                            isSearchExpanded = !isSearchExpanded
                            if (!isSearchExpanded) viewModel.setSearchQuery("")
                        }
                    )
                }
            }
            }

            // Expandable Search Field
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
                                text = strings.searchSongsArtists,
                                color = theme.textMuted,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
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
                                        .testTag("audio_voice_search_button")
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
                            .testTag("audio_search_input")
                    )
                }
            }

            // Clean Tab Strip (No underline, no divider, no background color behind text)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val audioTabLabels = listOf(strings.allSongs, strings.playlists, strings.favorites)
                itemsIndexed(audioTabLabels, key = { index, _ -> index }) { index, title ->
                    val isSelected = selectedTab.ordinal == index
                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setSelectedTab(AudioTab.entries[index]) },
                        label = {
                            Text(
                                text = title,
                                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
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
                onRefresh = { viewModel.refreshAudios() },
                state = pullToRefreshState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing,
                        containerColor = if (theme.isDark) theme.cardElevated else Color.White,
                        color = theme.primary,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .testTag("audio_refresh_indicator")
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("audio_pull_to_refresh")
            ) {
            if (selectedTab == AudioTab.PLAYLISTS) {
                val activePlaylist = openedPlaylist
                if (activePlaylist != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .screen3DEnter(key = "playlist_${activePlaylist.id}", direction = 1)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = { openedPlaylist = null },
                                    modifier = Modifier
                                        .press3D(style = Press3DStyle.ICON)
                                        .testTag("playlist_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = strings.back,
                                        tint = theme.textPrimary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activePlaylist.name,
                                        color = theme.textPrimary,
                                        fontFamily = appFontFamilyFor(activePlaylist.name),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${strings.playlistTracksLabel} • ${openedPlaylistAudios.size}",
                                        color = theme.textSecondary,
                                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                        fontSize = 11.5.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (openedPlaylistAudios.isNotEmpty() && !isSelectionMode) {
                                Button(
                                    onClick = {
                                        viewModel.playAudioInQueue(openedPlaylistAudios.first(), openedPlaylistAudios)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = theme.primary,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .press3D(style = Press3DStyle.BUTTON)
                                        .testTag("playlist_play_all_button")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = strings.playAll,
                                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (openedPlaylistAudios.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                EmptyAudioState(
                                    title = strings.noTracksInPlaylist,
                                    subtitle = strings.tapAboveCreatePlaylist,
                                    showScanButton = false
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(
                                    items = openedPlaylistAudios,
                                    key = { _, item -> item.id },
                                    contentType = { _, _ -> "song_list_item" }
                                ) { index, audio ->
                                    val isCurrent = currentAudio?.uri == audio.uri
                                    SongListItem(
                                        audio = audio,
                                        index = index + 1,
                                        isPlaying = isCurrent && isPlaying,
                                        isCurrent = isCurrent,
                                        isFavorite = audio.uri in favoriteUriSet,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = audio.id in selectedAudioIds,
                                        onClick = {
                                            if (isSelectionMode) {
                                                toggleSelection(audio)
                                            } else {
                                                viewModel.playAudioInQueue(audio, openedPlaylistAudios)
                                            }
                                        },
                                        onLongClick = { toggleSelection(audio) },
                                        onToggleFavorite = { viewModel.toggleFavorite(audio) },
                                        onAddToPlaylist = { audioToAddToPlaylist = audio },
                                        onLockInVault = {
                                            if (isCurrent) {
                                                viewModel.stopAndClose()
                                            }
                                            pendingVaultLockAudio = audio
                                        },
                                        onShowInfo = { audioForInfo = audio },
                                        onRename = {
                                            renameError = null
                                            resolvedRenameFileName = audio.displayName.ifBlank { audio.title }
                                            audioPendingRename = audio
                                        },
                                        onShare = { MediaShareHelper.shareAudio(context, audio, strings) },
                                        onSleepTimer = { showAudioSleepTimerDialog = true },
                                        onDelete = { onDeleteAudio?.invoke(audio) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    PlaylistsContent(
                        playlists = playlists,
                        onCreatePlaylist = { showCreatePlaylistDialog = true },
                        onDeletePlaylist = { viewModel.deletePlaylist(it) },
                        onSelectPlaylist = { playlist ->
                            openedPlaylist = playlist
                        }
                    )
                }
            } else if (effectiveAudios.isEmpty() && rawAudios.isEmpty() && (isLoading || isRefreshing || !hasCompletedInitialScan)) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = theme.primary, strokeWidth = 3.dp)
                }
            } else if (effectiveAudios.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    EmptyAudioState(
                        title = when (selectedTab) {
                            AudioTab.FAVORITES -> strings.noFavoriteAudio
                            else -> strings.noAudioFound
                        },
                        subtitle = when {
                            selectedTab == AudioTab.FAVORITES -> strings.noFavoriteAudioDesc
                            searchQuery.isNotBlank() -> strings.formatNoPlayableSongsIn(searchQuery)
                            else -> strings.noAudioFoundDesc
                        },
                        showScanButton = selectedTab == AudioTab.ALL_SONGS && searchQuery.isBlank(),
                        onScan = { viewModel.refreshAudios() }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = effectiveAudios,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "song_list_item" }
                    ) { index, audio ->
                        val isCurrent = currentAudio?.uri == audio.uri
                        SongListItem(
                            audio = audio,
                            index = index + 1,
                            isPlaying = isCurrent && isPlaying,
                            isCurrent = isCurrent,
                            isFavorite = audio.uri in favoriteUriSet,
                            isSelectionMode = isSelectionMode,
                            isSelected = audio.id in selectedAudioIds,
                            onClick = {
                                if (isSelectionMode) {
                                    toggleSelection(audio)
                                } else {
                                    viewModel.playAudio(audio)
                                }
                            },
                            onLongClick = { toggleSelection(audio) },
                            onToggleFavorite = { viewModel.toggleFavorite(audio) },
                            onAddToPlaylist = { audioToAddToPlaylist = audio },
                            onLockInVault = {
                                if (isCurrent) {
                                    viewModel.stopAndClose()
                                }
                                pendingVaultLockAudio = audio
                            },
                            onShowInfo = { audioForInfo = audio },
                            onRename = {
                                renameError = null
                                resolvedRenameFileName = audio.displayName.ifBlank { audio.title }
                                audioPendingRename = audio
                            },
                            onShare = { MediaShareHelper.shareAudio(context, audio, strings) },
                            onSleepTimer = { showAudioSleepTimerDialog = true },
                            onDelete = { onDeleteAudio?.invoke(audio) }
                        )
                    }
                }
            }
            }

            if (showCreatePlaylistDialog) {
                CreatePlaylistDialog(
                    onConfirm = { name ->
                        viewModel.createPlaylist(name)
                        showCreatePlaylistDialog = false
                    },
                    onDismiss = { showCreatePlaylistDialog = false }
                )
            }

            audioToAddToPlaylist?.let { audio ->
                AddToPlaylistDialog(
                    playlists = playlists,
                    onSelectPlaylist = { playlistId ->
                        viewModel.addToPlaylist(playlistId, audio)
                        audioToAddToPlaylist = null
                    },
                    onDismiss = { audioToAddToPlaylist = null }
                )
            }

            if (showAudioSleepTimerDialog) {
                AudioSleepTimerDialog(
                    onTimerStarted = { mins ->
                        Toast.makeText(context, strings.sleepTimerSetFmt.format(mins), Toast.LENGTH_SHORT).show()
                    },
                    onDismiss = { showAudioSleepTimerDialog = false }
                )
            }
        }

        if (isSelectionMode) {
            val selectedAudios = remember(selectedAudioIds, currentListAudios, rawAudios) {
                val source = if (currentListAudios.isNotEmpty()) currentListAudios else rawAudios
                source.filter { it.id in selectedAudioIds }
            }
            MultiSelectBottomActionBar(
                selectedCount = selectedAudios.size,
                onFavorite = {
                    viewModel.addFavoritesBulk(selectedAudios)
                    Toast.makeText(context, strings.addedToFavoritesBulk, Toast.LENGTH_SHORT).show()
                    selectedAudioIds = emptySet()
                },
                onShare = {
                    MediaShareHelper.shareAudios(context, selectedAudios, strings)
                },
                onDelete = {
                    onBulkDeleteAudios?.invoke(selectedAudios)
                    selectedAudioIds = emptySet()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 600.dp)
                    .padding(bottom = 86.dp)
            )
        }
        }
    }

    audioPendingRename?.let { targetAudio ->
        LaunchedEffect(targetAudio.id) {
            if (resolvedRenameFileName.isBlank() || !resolvedRenameFileName.contains('.')) {
                val resolved = viewModel.resolveAudioFileName(targetAudio)
                if (resolved.isNotBlank()) {
                    resolvedRenameFileName = resolved
                }
            }
        }
        val existingNamesLower = remember(targetAudio, rawAudios) {
            val targetParent = targetAudio.path.takeIf { it.isNotBlank() }?.substringBeforeLast('/', "")?.ifBlank { null }
            rawAudios
                .filter {
                    it.id != targetAudio.id &&
                        (targetParent == null || it.path.isBlank() || it.path.substringBeforeLast('/', "") == targetParent)
                }
                .map { (it.displayName.ifBlank { it.title }).lowercase(Locale.ROOT) }
                .toSet()
        }
        RenameMediaDialog(
            currentFileName = resolvedRenameFileName.ifBlank { targetAudio.displayName.ifBlank { targetAudio.title } },
            existingFileNamesLower = existingNamesLower,
            externalError = renameError,
            onConfirm = { newBaseName ->
                viewModel.renameAudio(
                    audio = targetAudio,
                    newBaseName = newBaseName,
                    onRequiresConsent = { consent ->
                        audioPendingRename = null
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
                                audioPendingRename = null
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
                audioPendingRename = null
                renameError = null
            }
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
private fun AudioVaultLockHost(
    audio: AudioItem,
    onLockSuccess: () -> Unit,
    onFinished: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val strings = LocalAppStrings.current
    val coroutineScope = rememberCoroutineScope()
    val vaultManager = remember(context) { PrivateVaultManager(context) }
    var pendingVaultDeleteUri by remember { mutableStateOf<Uri?>(null) }
    var pendingVaultItemId by remember { mutableStateOf<String?>(null) }

    val vaultDeleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val uri = pendingVaultDeleteUri
        val itemId = pendingVaultItemId
        pendingVaultDeleteUri = null
        pendingVaultItemId = null
        if (activityResult.resultCode == Activity.RESULT_OK && uri != null) {
            vaultManager.confirmPublicOriginalRemoved(uri, null, itemId)
            Toast.makeText(context, strings.encryptedHiddenFromApps, Toast.LENGTH_SHORT).show()
            onLockSuccess()
            onFinished()
        } else {
            if (itemId != null) {
                coroutineScope.launch {
                    vaultManager.rollbackUnremovedImport(itemId)
                    onFinished()
                }
            } else {
                onFinished()
            }
            Toast.makeText(
                context,
                strings.moveCancelledOriginalKept,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(audio.id) {
        var awaitingConsent = false
        when (val res = vaultManager.lockAndHideAudio(audio)) {
            is VaultImportResult.Success -> {
                when (val del = res.publicDeleteOutcome) {
                    is PublicDeleteOutcome.Deleted -> {
                        Toast.makeText(
                            context,
                            strings.encryptedHiddenFromApps,
                            Toast.LENGTH_SHORT
                        ).show()
                        onLockSuccess()
                    }
                    is PublicDeleteOutcome.PreservedAsCopy -> {
                        Toast.makeText(
                            context,
                            strings.encryptedCopySavedVault,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    is PublicDeleteOutcome.RequiresUserConsent -> {
                        pendingVaultDeleteUri = del.targetUri
                        pendingVaultItemId = res.item.id
                        try {
                            vaultDeleteConsentLauncher.launch(
                                IntentSenderRequest.Builder(del.intentSender).build()
                            )
                            awaitingConsent = true
                        } catch (_: Exception) {
                            pendingVaultDeleteUri = null
                            pendingVaultItemId = null
                            vaultManager.rollbackUnremovedImport(res.item.id)
                            Toast.makeText(
                                context,
                                strings.couldNotPromptDeleteOriginal,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    is PublicDeleteOutcome.Failed -> {
                        vaultManager.rollbackUnremovedImport(res.item.id)
                        Toast.makeText(
                            context,
                            strings.moveFailedTryAgain,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            is VaultImportResult.Cancelled -> {
                Toast.makeText(
                    context,
                    strings.lockCancelledCheckStorage,
                    Toast.LENGTH_SHORT
                ).show()
            }
            is VaultImportResult.Failure -> {
                Toast.makeText(
                    context,
                    strings.formatLockFailed(res.errorMessage),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        if (!awaitingConsent) {
            onFinished()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongListItem(
    audio: AudioItem,
    index: Int,
    isPlaying: Boolean,
    isCurrent: Boolean,
    isFavorite: Boolean,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onLockInVault: () -> Unit = {},
    onShowInfo: () -> Unit = {},
    onRename: () -> Unit = {},
    onShare: () -> Unit = {},
    onSleepTimer: () -> Unit = {},
    onDelete: () -> Unit
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val displayArtist = if (audio.formattedArtist == "Unknown Artist") strings.unknownArtist else audio.formattedArtist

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
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 6.dp, end = if (isSelectionMode) 12.dp else 0.dp, top = 8.dp, bottom = 8.dp)
            .testTag("audio_song_item_${audio.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isCurrent) theme.primary else theme.surface)
                .then(
                    if (!isCurrent) {
                        Modifier.border(1.dp, theme.border, RoundedCornerShape(12.dp))
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.PlayArrow else Icons.Filled.MusicNote,
                contentDescription = null,
                tint = if (isCurrent) Color.White else theme.primary,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = audio.title,
                color = if (isCurrent) theme.primary else theme.textPrimary,
                fontFamily = appFontFamilyFor(audio.title),
                fontSize = 14.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$displayArtist • ${audio.formattedDuration}",
                color = theme.textSecondary,
                fontFamily = appFontFamilyFor(displayArtist),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelectionMode) {
            SelectionCheckBadge(
                isSelected = isSelected,
                modifier = Modifier.testTag("audio_select_badge_${audio.id}")
            )
        } else {
        Box {
            IconButton(
                onClick = { isMenuOpen = true },
                modifier = Modifier
                    .press3D(style = Press3DStyle.ICON)
                    .testTag("audio_menu_button_${audio.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = strings.moreOptions,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = isMenuOpen,
                onDismissRequest = { isMenuOpen = false },
                modifier = Modifier
                    .panel3DEnter(key = isMenuOpen)
                    .background(theme.dialogBackground)
                    .border(1.dp, theme.border, RoundedCornerShape(16.dp))
                    .testTag("audio_overflow_menu")
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.addToPlaylist,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.PlaylistAdd, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        isMenuOpen = false
                        onAddToPlaylist()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_playlist")
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isFavorite) strings.removeFromFavorites else strings.addToFavorites,
                            color = if (isFavorite) StatusFavorite else theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFavorite) StatusFavorite else theme.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        isMenuOpen = false
                        onToggleFavorite()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_favorite")
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.lockInPrivateVault,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        isMenuOpen = false
                        onLockInVault()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_vault")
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
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        isMenuOpen = false
                        onShowInfo()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_info")
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.share,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        isMenuOpen = false
                        onShare()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_share")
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
                        Icon(Icons.Outlined.Edit, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        isMenuOpen = false
                        onRename()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_rename")
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.sleepTimer,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Bedtime, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        isMenuOpen = false
                        onSleepTimer()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_sleep_timer")
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = strings.delete,
                            color = StatusDanger,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = StatusDanger, modifier = Modifier.size(20.dp))
                    },
                    onClick = {
                        isMenuOpen = false
                        onDelete()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("audio_menu_delete")
                )
            }
        }
        }
    }
}

@Composable
private fun PlaylistsContent(
    playlists: List<PlaylistEntity>,
    onCreatePlaylist: () -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onSelectPlaylist: (PlaylistEntity) -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Button(
            onClick = onCreatePlaylist,
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .press3D(style = Press3DStyle.BUTTON)
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.createNewPlaylist,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (playlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.QueueMusic,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = strings.noPlaylistsYet,
                        color = theme.textPrimary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.tapAboveCreatePlaylist,
                        color = theme.textSecondary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 12.5.sp
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 132.dp)
            ) {
                items(
                    items = playlists,
                    key = { it.id },
                    contentType = { "playlist_card" }
                ) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .press3D(style = Press3DStyle.CARD)
                            .clickable { onSelectPlaylist(playlist) }
                            .padding(start = 6.dp, end = 0.dp, top = 8.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(theme.surface)
                                    .border(1.dp, theme.border, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.QueueMusic, contentDescription = null, tint = theme.primary, modifier = Modifier.size(22.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = playlist.name,
                                    color = theme.textPrimary,
                                    fontFamily = appFontFamilyFor(playlist.name),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strings.customPlaylist,
                                    color = theme.textSecondary,
                                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        IconButton(
                            onClick = { onDeletePlaylist(playlist.id) },
                            modifier = Modifier.press3D(style = Press3DStyle.ICON)
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = strings.deletePlaylist,
                                tint = theme.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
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
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(22.dp)
        ) {
            Column {
                Text(
                    text = strings.createPlaylist,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = {
                        Text(
                            text = strings.playlistNameHint,
                            color = theme.textMuted,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.primary,
                        unfocusedBorderColor = theme.border,
                        focusedContainerColor = theme.surface,
                        unfocusedContainerColor = theme.surface,
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        cursorColor = theme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .height(48.dp)
                            .press3D(style = Press3DStyle.BUTTON)
                    ) {
                        Text(strings.cancel, color = theme.textSecondary, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .press3D(style = Press3DStyle.BUTTON)
                    ) {
                        Text(strings.create, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistEntity>,
    onSelectPlaylist: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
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
                .clip(RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 20.dp))
                .padding(22.dp)
        ) {
            Column {
                Text(
                    text = strings.addToPlaylist,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (playlists.isEmpty()) {
                    Text(
                        text = strings.noPlaylistsFoundCreateOne,
                        color = theme.textSecondary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 13.5.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(210.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = playlists,
                            key = { it.id },
                            contentType = { "playlist_picker_item" }
                        ) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .press3D(style = Press3DStyle.CARD)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(theme.surface)
                                    .border(1.dp, theme.border, RoundedCornerShape(12.dp))
                                    .clickable { onSelectPlaylist(pl.id) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.QueueMusic, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = pl.name,
                                    color = theme.textPrimary,
                                    fontFamily = appFontFamilyFor(pl.name),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(48.dp)
                        .press3D(style = Press3DStyle.BUTTON)
                ) {
                    Text(strings.close, color = theme.textSecondary, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun EmptyAudioState(
    title: String,
    subtitle: String,
    showScanButton: Boolean = true,
    onScan: () -> Unit = {}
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
                imageVector = Icons.Filled.Headphones,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(44.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = title,
                color = theme.textPrimary,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = subtitle,
                color = theme.textSecondary,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            if (showScanButton) {
                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onScan,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(48.dp)
                        .press3D(style = Press3DStyle.BUTTON)
                        .testTag("scan_audio_storage_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.scanAudio,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}
