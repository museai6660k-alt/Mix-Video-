package com.example

import android.Manifest
import android.content.pm.ActivityInfo
import android.os.Build
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AudioItem
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.FontPreferences
import com.example.ui.audio.AudioMiniPlayer
import com.example.ui.audio.AudioScreen
import com.example.ui.audio.AudioViewModel
import com.example.ui.audio.FullAudioPlayerSheet
import com.example.ui.components.CurvedBottomNavigation
import com.example.ui.components.DeleteConfirmationDialog
import com.example.ui.components.NavigationTab
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.language.LocalAppStrings
import com.example.ui.language.getAppStrings
import com.example.ui.player.PlayerBrightnessHelper
import com.example.ui.player.VideoPlayerScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.splash.SplashScreen
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.MixVideoTheme
import com.example.ui.theme.getThemeColors
import com.example.ui.theme.screen3DEnter
import com.example.ui.vault.PrivateFolderScreen
import kotlinx.coroutines.flow.StateFlow

/**
 * Isolated Compose/Media host loaded only AFTER [MainActivity] renders Frame 0 of the native
 * splash overlay so cold-start class verification touches zero Compose, Material3, Room, or
 * media player classes.
 */
object ComposeAppHost {
    fun mount(
        activity: MainActivity,
        rootFrame: FrameLayout,
        useExternalSplash: Boolean,
        incomingVideoFlow: StateFlow<VideoItem?>,
        isInPipModeFlow: StateFlow<Boolean>,
        isSystemDarkModeFlow: StateFlow<Boolean>,
        externalSplashVisibleFlow: StateFlow<Boolean>,
        onFirstFrameReady: () -> Unit,
        onMainContentMounted: () -> Unit
    ) {
        FontPreferences.init(activity)
        val composeView = ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        // Insert beneath the native splash overlay at index 0
        rootFrame.addView(
            composeView,
            0,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        composeView.setContent {
            val currentTheme by AppPreferences.theme.collectAsState()
            val currentLanguage by AppPreferences.language.collectAsState()
            val currentFontWeight by FontPreferences.fontWeight.collectAsState()
            val currentFontSize by FontPreferences.fontSize.collectAsState()
            val isSystemDark by isSystemDarkModeFlow.collectAsState()
            val latestIncomingVideo by incomingVideoFlow.collectAsState()
            val isInPipMode by isInPipModeFlow.collectAsState()
            val isNativeSplashVisible by externalSplashVisibleFlow.collectAsState()

            val themeColors = remember(currentTheme, isSystemDark) {
                getThemeColors(currentTheme, isSystemDark)
            }
            val isDark = themeColors.isDark

            LaunchedEffect(isDark, isNativeSplashVisible) {
                val effectiveDarkBars = if (isNativeSplashVisible) false else isDark
                val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                controller.isAppearanceLightStatusBars = !effectiveDarkBars
                controller.isAppearanceLightNavigationBars = !effectiveDarkBars
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    activity.window.isNavigationBarContrastEnforced = false
                }
            }

            MixVideoTheme(
                themeName = currentTheme,
                isSystemDark = isSystemDark,
                fontWeightOption = currentFontWeight,
                fontSizeOption = currentFontSize
            ) {
                CompositionLocalProvider(
                    LocalAppStrings provides getAppStrings(currentLanguage)
                ) {
                    MixVideoApp(
                        initialVideo = latestIncomingVideo,
                        isInPipMode = isInPipMode,
                        useExternalSplash = useExternalSplash,
                        externalSplashVisible = isNativeSplashVisible,
                        onFirstFrameReady = onFirstFrameReady,
                        onMainContentMounted = {
                            FontPreferences.reconcileAsync(activity)
                            onMainContentMounted()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MixVideoApp(
    initialVideo: VideoItem? = null,
    isInPipMode: Boolean = false,
    homeViewModel: HomeViewModel? = null,
    audioViewModel: AudioViewModel? = null,
    useExternalSplash: Boolean = false,
    externalSplashVisible: Boolean = false,
    onFirstFrameReady: () -> Unit = {},
    onMainContentMounted: () -> Unit = {}
) {
    var isSplashVisible by rememberSaveable { mutableStateOf(!useExternalSplash && initialVideo == null) }
    var isMainContentReady by rememberSaveable { mutableStateOf(useExternalSplash || initialVideo != null) }

    LaunchedEffect(initialVideo) {
        if (initialVideo != null) {
            isSplashVisible = false
            isMainContentReady = true
            onFirstFrameReady()
        }
    }

    LaunchedEffect(Unit) {
        if (!isMainContentReady) {
            // Let Frame 0 of SplashScreen render and finish its 160ms entrance scale before
            // constructing ViewModels, Room DB, and HomeScreen beneath the splash overlay.
            withFrameNanos {}
            kotlinx.coroutines.delay(180L)
            isMainContentReady = true
        }
    }

    val anySplashVisible = isSplashVisible || externalSplashVisible
    BackHandler(enabled = anySplashVisible && !isMainContentReady) {
        // Keep the initial splash animation uninterrupted during frame-0 mount
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isMainContentReady) {
            MainAppContent(
                initialVideo = initialVideo,
                isInPipMode = isInPipMode,
                isSplashVisible = anySplashVisible,
                providedHomeViewModel = homeViewModel,
                providedAudioViewModel = audioViewModel,
                onMounted = onMainContentMounted
            )
        }

        AnimatedVisibility(
            visible = isSplashVisible,
            enter = EnterTransition.None,
            exit = fadeOut(
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        ) {
            SplashScreen(
                onFinishSplash = { isSplashVisible = false },
                isHomeContentReady = isMainContentReady,
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { onFirstFrameReady() }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }
    }
}

@Composable
private fun MainAppContent(
    initialVideo: VideoItem?,
    isInPipMode: Boolean,
    isSplashVisible: Boolean,
    providedHomeViewModel: HomeViewModel?,
    providedAudioViewModel: AudioViewModel?,
    onMounted: () -> Unit,
    homeViewModel: HomeViewModel = providedHomeViewModel ?: viewModel(),
    audioViewModel: AudioViewModel = providedAudioViewModel ?: viewModel()
) {
    var selectedTab by remember { mutableStateOf(NavigationTab.HOME) }
    var tabSwitchNonce by remember { mutableStateOf(0) }
    var tabDirection by remember { mutableStateOf(1) }
    var activeVideo by remember { mutableStateOf(initialVideo) }
    var activePlaylist by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var activeResumePosition by remember { mutableLongStateOf(0L) }
    var showFullAudioPlayer by remember { mutableStateOf(false) }
    var showPrivateFolder by remember { mutableStateOf(false) }

    LaunchedEffect(initialVideo) {
        if (initialVideo != null) {
            activeVideo = initialVideo
            activePlaylist = listOf(initialVideo)
            activeResumePosition = 0L
        }
    }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        onMounted()
        com.example.data.repository.AutoMediaScanner.start(context)
    }
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    var visitedTabs by remember { mutableStateOf(setOf(NavigationTab.HOME)) }
    val selectedFolder by homeViewModel.selectedFolder.collectAsState()
    val currentAudio by audioViewModel.currentAudio.collectAsState()
    val isAudioPlaying by audioViewModel.isPlaying.collectAsState()

    var videoPendingDelete by remember { mutableStateOf<VideoItem?>(null) }
    var audioPendingDelete by remember { mutableStateOf<AudioItem?>(null) }
    var videosPendingBulkDelete by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var audiosPendingBulkDelete by remember { mutableStateOf<List<AudioItem>>(emptyList()) }
    var pendingConsentUri by remember { mutableStateOf<String?>(null) }
    var pendingBulkConsentUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var isPendingAudioDelete by remember { mutableStateOf(false) }
    var pendingRenameConsent by remember { mutableStateOf<com.example.data.repository.RenameResult.RequiresConsent?>(null) }
    var pendingRenameCompleteCallback by remember { mutableStateOf<((com.example.data.repository.RenameResult) -> Unit)?>(null) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    // Close Full Audio Player Sheet on back
    BackHandler(enabled = showFullAudioPlayer) {
        showFullAudioPlayer = false
    }

    // Return to Home tab from Audio or Me tab on back
    BackHandler(enabled = selectedTab != NavigationTab.HOME && activeVideo == null && !showPrivateFolder && !showFullAudioPlayer && !isSplashVisible) {
        selectedTab = NavigationTab.HOME
    }

    // Double Back Swipe/Press to Exit at root home screen
    val isAtRoot = activeVideo == null && !showPrivateFolder && !showFullAudioPlayer && selectedFolder == null && selectedTab == NavigationTab.HOME && !isSplashVisible
    BackHandler(enabled = isAtRoot) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastBackPressTime < 2000L) {
            (context as? android.app.Activity)?.finish()
        } else {
            lastBackPressTime = currentTime
            Toast.makeText(context, strings.swipeAgainToExit, Toast.LENGTH_SHORT).show()
        }
    }

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val bulkUris = pendingBulkConsentUris
            if (bulkUris.isNotEmpty()) {
                if (isPendingAudioDelete) {
                    audioViewModel.onBulkDeletionConsentGranted(bulkUris)
                } else {
                    homeViewModel.onBulkDeletionConsentGranted(bulkUris)
                }
                Toast.makeText(context, strings.formatBulkDeleted(bulkUris.size, bulkUris.size), Toast.LENGTH_SHORT).show()
            } else {
                pendingConsentUri?.let { uri ->
                    if (isPendingAudioDelete) {
                        audioViewModel.onDeletionConsentGranted(uri)
                    } else {
                        homeViewModel.onDeletionConsentGranted(uri)
                    }
                    Toast.makeText(context, strings.fileDeletedFromDevice, Toast.LENGTH_SHORT).show()
                }
            }
        }
        pendingConsentUri = null
        pendingBulkConsentUris = emptyList()
        isPendingAudioDelete = false
    }

    val writeConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingRenameConsent
        val callback = pendingRenameCompleteCallback
        pendingRenameConsent = null
        pendingRenameCompleteCallback = null
        if (result.resultCode == android.app.Activity.RESULT_OK && pending != null) {
            if (pending.isVideo) {
                homeViewModel.onRenameConsentGranted(pending) { res ->
                    callback?.invoke(res)
                }
            } else {
                audioViewModel.onRenameConsentGranted(pending) { res ->
                    callback?.invoke(res)
                }
            }
        } else if (pending != null) {
            callback?.invoke(com.example.data.repository.RenameResult.Failure("Rename permission was declined."))
        }
    }

    val performDeleteVideo = { video: VideoItem ->
        homeViewModel.deleteVideo(
            video = video,
            onRequiresConsent = { intentSender ->
                pendingConsentUri = video.uri
                pendingBulkConsentUris = emptyList()
                isPendingAudioDelete = false
                deleteConsentLauncher.launch(
                    IntentSenderRequest.Builder(intentSender).build()
                )
            },
            onComplete = { success ->
                if (success) {
                    Toast.makeText(context, strings.videoPermanentlyDeleted, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    val performDeleteAudio = { audio: AudioItem ->
        audioViewModel.deleteAudio(
            audio = audio,
            onRequiresConsent = { intentSender ->
                pendingConsentUri = audio.uri
                pendingBulkConsentUris = emptyList()
                isPendingAudioDelete = true
                deleteConsentLauncher.launch(
                    IntentSenderRequest.Builder(intentSender).build()
                )
            },
            onComplete = { success ->
                if (success) {
                    Toast.makeText(context, strings.audioPermanentlyDeleted, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    val performBulkDeleteVideos = { videos: List<VideoItem> ->
        homeViewModel.deleteVideosBulk(
            videos = videos,
            onRequiresConsent = { intentSender, uris ->
                pendingConsentUri = null
                pendingBulkConsentUris = uris
                isPendingAudioDelete = false
                deleteConsentLauncher.launch(
                    IntentSenderRequest.Builder(intentSender).build()
                )
            },
            onComplete = { count, failures ->
                val msg = if (failures.isEmpty()) {
                    strings.formatBulkDeleted(count, videos.size)
                } else {
                    "${strings.formatBulkDeleted(count, videos.size)} (${failures.size} failed)"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    val performBulkDeleteAudios = { audios: List<AudioItem> ->
        audioViewModel.deleteAudiosBulk(
            audios = audios,
            onRequiresConsent = { intentSender, uris ->
                pendingConsentUri = null
                pendingBulkConsentUris = uris
                isPendingAudioDelete = true
                deleteConsentLauncher.launch(
                    IntentSenderRequest.Builder(intentSender).build()
                )
            },
            onComplete = { count, failures ->
                val msg = if (failures.isEmpty()) {
                    strings.formatBulkDeleted(count, audios.size)
                } else {
                    "${strings.formatBulkDeleted(count, audios.size)} (${failures.size} failed)"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            com.example.data.repository.AutoMediaScanner.start(context)
            homeViewModel.loadVideos()
            audioViewModel.loadAudios()
        }
    }

    var hasCheckedStartupPermissions by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isSplashVisible) {
        if (isSplashVisible || hasCheckedStartupPermissions) return@LaunchedEffect
        hasCheckedStartupPermissions = true
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val missing = permissions.filter { perm ->
            androidx.core.content.ContextCompat.checkSelfPermission(context, perm) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionsLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(activeVideo) {
        if (activeVideo != null && isAudioPlaying) {
            audioViewModel.pause()
        }
        if (activeVideo == null) {
            (context as? android.app.Activity)?.let { act ->
                PlayerBrightnessHelper.restoreSystemBrightness(act.window)
                if (!showPrivateFolder && act.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                val insetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                insetsController.show(WindowInsetsCompat.Type.statusBars())
                insetsController.show(WindowInsetsCompat.Type.navigationBars())
                val isDarkTheme = theme.isDark
                insetsController.isAppearanceLightStatusBars = !isDarkTheme
                insetsController.isAppearanceLightNavigationBars = !isDarkTheme
                ViewCompat.requestApplyInsets(act.window.decorView)
            }
        }
    }

    LaunchedEffect(showPrivateFolder) {
        if (activeVideo == null) {
            (context as? android.app.Activity)?.let { act ->
                if (act.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
        }
    }

    // Pre-warm Audio and Me tab compositions right after frame 0 (while the opening
    // splash overlay is still visible) so all 3 tabs are ready before the very first tap
    // without blocking startup rendering or decoding offscreen media thumbnails.
    val isMainShellActive = activeVideo == null && !showPrivateFolder
    LaunchedEffect(isMainShellActive) {
        if (isMainShellActive && (NavigationTab.AUDIO !in visitedTabs || NavigationTab.ME !in visitedTabs)) {
            repeat(4) { withFrameNanos {} }
            if (NavigationTab.AUDIO !in visitedTabs) {
                visitedTabs = visitedTabs + NavigationTab.AUDIO
            }
            repeat(4) { withFrameNanos {} }
            if (NavigationTab.ME !in visitedTabs) {
                visitedTabs = visitedTabs + NavigationTab.ME
            }
        }
    }

    if (showPrivateFolder) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .screen3DEnter(key = "private_vault", direction = 1)
        ) {
            PrivateFolderScreen(
                onBack = {
                    showPrivateFolder = false
                    if (com.example.data.repository.MediaRepository.isVideoCacheInvalid()) {
                        homeViewModel.loadVideos(forceRefresh = true)
                    }
                    if (com.example.data.repository.MediaRepository.isAudioCacheInvalid()) {
                        audioViewModel.loadAudios(forceRefresh = true)
                    }
                }
            )
        }
    } else if (activeVideo != null) {
        VideoPlayerScreen(
            video = activeVideo!!,
            playlist = activePlaylist.ifEmpty { listOf(activeVideo!!) },
            initialPositionMs = activeResumePosition,
            isInPipMode = isInPipMode,
            onVideoChange = {
                activeVideo = it
                activeResumePosition = 0L
            },
            onBack = { activeVideo = null },
            onDeleteVideo = { video ->
                videoPendingDelete = video
            }
        )
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            val tabSemanticsModifier = if (isSplashVisible) {
                Modifier.clearAndSetSemantics {}
            } else {
                Modifier
            }
            GlassBackground(
                modifier = Modifier
                    .fillMaxSize()
                    .then(tabSemanticsModifier)
            ) {
                @OptIn(ExperimentalLayoutApi::class)
                val systemTopInsets = WindowInsets.statusBarsIgnoringVisibility
                    .union(WindowInsets.statusBars)
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top)
                val view = LocalView.current
                val orientation = LocalConfiguration.current.orientation
                val isLandscape = orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                val isMultiWindow = (context as? android.app.Activity)?.isInMultiWindowMode == true
                val fallbackStatusBarPx = remember(view, orientation) {
                    val resId = view.resources.getIdentifier("status_bar_height", "dimen", "android")
                    if (resId > 0) view.resources.getDimensionPixelSize(resId) else 0
                }
                val horizontalSafeInsets = if (isLandscape) {
                    WindowInsets.displayCutout
                        .union(WindowInsets.navigationBars)
                        .only(WindowInsetsSides.Horizontal)
                } else {
                    remember { WindowInsets(0, 0, 0, 0) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(horizontalSafeInsets)
                        .layout { measurable, constraints ->
                            val insetTopPx = systemTopInsets.getTop(this)
                            val resolvedTopPx = when {
                                insetTopPx > 0 -> insetTopPx
                                !isMultiWindow -> fallbackStatusBarPx
                                else -> 0
                            }
                            val availableHeight = (constraints.maxHeight - resolvedTopPx).coerceAtLeast(0)
                            val placeable = measurable.measure(
                                constraints.copy(minHeight = 0, maxHeight = availableHeight)
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.placeRelative(0, resolvedTopPx)
                            }
                        }
                ) {
                    val handleVideoClick: (VideoItem, List<VideoItem>, Long) -> Unit = remember {
                        { video, folderQueue, resumePos ->
                            activeVideo = video
                            activePlaylist = folderQueue
                            activeResumePosition = resumePos
                        }
                    }
                    val handleDeleteVideo: (VideoItem) -> Unit = remember {
                        { video -> videoPendingDelete = video }
                    }
                    val handleBulkDeleteVideos: (List<VideoItem>) -> Unit = remember {
                        { videos -> videosPendingBulkDelete = videos }
                    }
                    val handleRequestRenameConsent: (com.example.data.repository.RenameResult.RequiresConsent, (com.example.data.repository.RenameResult) -> Unit) -> Unit = remember {
                        { consent, callback ->
                            pendingRenameConsent = consent
                            pendingRenameCompleteCallback = callback
                            writeConsentLauncher.launch(
                                IntentSenderRequest.Builder(consent.intentSender).build()
                            )
                        }
                    }
                    val handleOpenFullPlayer: () -> Unit = remember {
                        { showFullAudioPlayer = true }
                    }
                    val handleDeleteAudio: (AudioItem) -> Unit = remember {
                        { audio -> audioPendingDelete = audio }
                    }
                    val handleBulkDeleteAudios: (List<AudioItem>) -> Unit = remember {
                        { audios -> audiosPendingBulkDelete = audios }
                    }
                    val handleNavigateToHistory: () -> Unit = remember { {} }
                    val handleOpenPrivateFolder: () -> Unit = remember {
                        { showPrivateFolder = true }
                    }

                    visitedTabs.forEach { tab ->
                        key(tab) {
                            val isActive = tab == selectedTab
                            val tabAnimModifier = if (isActive && tabSwitchNonce > 0) {
                                Modifier.screen3DEnter(
                                    key = tab to tabSwitchNonce,
                                    direction = tabDirection
                                )
                            } else {
                                Modifier
                            }
                            InstantTabPane(
                                isActive = isActive,
                                modifier = tabAnimModifier
                            ) {
                                when (tab) {
                                    NavigationTab.HOME -> {
                                        HomeScreen(
                                            viewModel = homeViewModel,
                                            isActiveTab = isActive,
                                            onVideoClick = handleVideoClick,
                                            onDeleteVideo = handleDeleteVideo,
                                            onBulkDeleteVideos = handleBulkDeleteVideos,
                                            onRequestRenameConsent = handleRequestRenameConsent
                                        )
                                    }
                                    NavigationTab.AUDIO -> {
                                        AudioScreen(
                                            viewModel = audioViewModel,
                                            onOpenFullPlayer = handleOpenFullPlayer,
                                            onDeleteAudio = handleDeleteAudio,
                                            onBulkDeleteAudios = handleBulkDeleteAudios,
                                            onRequestRenameConsent = handleRequestRenameConsent
                                        )
                                    }
                                    NavigationTab.ME -> {
                                        val sharedHistory by homeViewModel.history.collectAsState()
                                        ProfileScreen(
                                            onNavigateToHistory = handleNavigateToHistory,
                                            onOpenPrivateFolder = handleOpenPrivateFolder,
                                            preloadedHistory = sharedHistory
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    AnimatedVisibility(
                        visible = currentAudio != null,
                        enter = slideInVertically(
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                            initialOffsetY = { it }
                        ) + fadeIn(animationSpec = tween(durationMillis = 140)),
                        exit = slideOutVertically(
                            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                            targetOffsetY = { it }
                        ) + fadeOut(animationSpec = tween(durationMillis = 120))
                    ) {
                        val audio = currentAudio
                        if (audio != null) {
                            AudioMiniPlayer(
                                audio = audio,
                                isPlaying = isAudioPlaying,
                                positionFlow = audioViewModel.currentPositionMs,
                                durationFlow = audioViewModel.durationMs,
                                onPlayPause = { audioViewModel.togglePlayPause() },
                                onPrevious = { audioViewModel.playPrevious() },
                                onNext = { audioViewModel.playNext() },
                                onClose = {
                                    showFullAudioPlayer = false
                                    audioViewModel.stopAndClose()
                                },
                                onClick = { showFullAudioPlayer = true },
                                modifier = Modifier.windowInsetsPadding(horizontalSafeInsets)
                            )
                        }
                    }

                    val handleTabSelected: (NavigationTab) -> Unit = remember {
                        { tab ->
                            if (tab != selectedTab) {
                                tabDirection = if (tab.ordinal > selectedTab.ordinal) 1 else -1
                                tabSwitchNonce++
                                if (tab !in visitedTabs) {
                                    visitedTabs = visitedTabs + tab
                                }
                                selectedTab = tab
                            }
                        }
                    }
                    CurvedBottomNavigation(
                        selectedTab = selectedTab,
                        onTabSelected = handleTabSelected
                    )
                }

                var showAudioSleepTimerDialog by remember { mutableStateOf(false) }

                if (showFullAudioPlayer && currentAudio != null) {
                    val audio = currentAudio!!
                    val isShuffle by audioViewModel.isShuffle.collectAsState()
                    val isRepeat by audioViewModel.isRepeat.collectAsState()
                    val favoriteUris by audioViewModel.favoriteUris.collectAsState()
                    val isFav = remember(favoriteUris, audio.uri) { favoriteUris.contains(audio.uri) }
                    FullAudioPlayerSheet(
                        audio = audio,
                        isPlaying = isAudioPlaying,
                        positionFlow = audioViewModel.currentPositionMs,
                        durationFlow = audioViewModel.durationMs,
                        isShuffle = isShuffle,
                        isRepeat = isRepeat,
                        isFavorite = isFav,
                        onPlayPause = { audioViewModel.togglePlayPause() },
                        onSeekTo = { audioViewModel.seekTo(it) },
                        onPrevious = { audioViewModel.playPrevious() },
                        onNext = { audioViewModel.playNext() },
                        onToggleShuffle = { audioViewModel.toggleShuffle() },
                        onToggleRepeat = { audioViewModel.toggleRepeat() },
                        onToggleFavorite = { audioViewModel.toggleFavorite(audio) },
                        onOpenSleepTimer = { showAudioSleepTimerDialog = true },
                        onDismiss = { showFullAudioPlayer = false }
                    )
                }

                if (showAudioSleepTimerDialog) {
                    com.example.ui.components.AudioSleepTimerDialog(
                        onTimerStarted = { mins ->
                            android.widget.Toast.makeText(
                                context,
                                strings.sleepTimerSetFmt.format(mins),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        onDismiss = { showAudioSleepTimerDialog = false }
                    )
                }

                if (videoPendingDelete != null) {
                    DeleteConfirmationDialog(
                        title = strings.deleteVideoQuestion,
                        message = strings.formatDeleteVideoMessage(videoPendingDelete!!.title),
                        onConfirm = {
                            val video = videoPendingDelete!!
                            videoPendingDelete = null
                            if (activeVideo?.uri == video.uri) {
                                activeVideo = null
                            }
                            performDeleteVideo(video)
                        },
                        onDismiss = { videoPendingDelete = null }
                    )
                }

                if (audioPendingDelete != null) {
                    DeleteConfirmationDialog(
                        title = strings.deleteAudioQuestion,
                        message = strings.formatDeleteAudioMessage(audioPendingDelete!!.title),
                        onConfirm = {
                            val audio = audioPendingDelete!!
                            audioPendingDelete = null
                            performDeleteAudio(audio)
                        },
                        onDismiss = { audioPendingDelete = null }
                    )
                }

                if (videosPendingBulkDelete.isNotEmpty()) {
                    val count = videosPendingBulkDelete.size
                    DeleteConfirmationDialog(
                        title = strings.formatDeleteSelectedQuestion(count),
                        message = strings.formatDeleteSelectedMessage(count),
                        onConfirm = {
                            val targets = videosPendingBulkDelete
                            videosPendingBulkDelete = emptyList()
                            if (activeVideo != null && targets.any { it.uri == activeVideo?.uri }) {
                                activeVideo = null
                            }
                            performBulkDeleteVideos(targets)
                        },
                        onDismiss = { videosPendingBulkDelete = emptyList() }
                    )
                }

                if (audiosPendingBulkDelete.isNotEmpty()) {
                    val count = audiosPendingBulkDelete.size
                    DeleteConfirmationDialog(
                        title = strings.formatDeleteSelectedQuestion(count),
                        message = strings.formatDeleteSelectedMessage(count),
                        onConfirm = {
                            val targets = audiosPendingBulkDelete
                            audiosPendingBulkDelete = emptyList()
                            performBulkDeleteAudios(targets)
                        },
                        onDismiss = { audiosPendingBulkDelete = emptyList() }
                    )
                }
            }
        }
    }
}

@Composable
private fun InstantTabPane(
    isActive: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val semanticsModifier = if (isActive) Modifier else Modifier.clearAndSetSemantics {}
    Layout(
        content = content,
        modifier = modifier
            .fillMaxSize()
            .then(semanticsModifier)
    ) { measurables, constraints ->
        if (!isActive) {
            return@Layout layout(0, 0) {}
        }
        val placeables = measurables.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEach { it.placeRelative(0, 0) }
        }
    }
}
