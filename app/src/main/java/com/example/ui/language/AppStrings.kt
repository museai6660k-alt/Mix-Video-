package com.example.ui.language

import androidx.compose.runtime.compositionLocalOf
import com.example.BuildConfig
import com.example.data.preferences.AppFontSizeOption
import com.example.data.preferences.AppFontWeightOption
import com.example.data.preferences.AppPreferences
import com.example.ui.home.SortOption
import com.example.ui.home.VideoCategory
import com.example.ui.player.ResizeModeOption

interface AppStrings {
    // Common
    val appName: String
    val mediaPlayerSubtitle: String
    val cancel: String
    val close: String
    val closeCaps: String
    val done: String
    val reset: String
    val select: String
    val selected: String
    val delete: String
    val clear: String
    val back: String
    val create: String
    val apply: String
    val preview: String
    val view: String
    val more: String
    val collapse: String
    val expand: String
    val gotIt: String
    val understood: String
    val unknown: String
    val unknownArtist: String
    val swipeAgainToExit: String
    val optionsForFmt: String
    val fileDeletedFromDevice: String
    val videoPermanentlyDeleted: String
    val audioPermanentlyDeleted: String
    val deleteVideoQuestion: String
    val deleteAudioQuestion: String
    val deleteVideoMessageFmt: String
    val deleteAudioMessageFmt: String
    val deleteEncryptedMessageFmt: String
    val copyActionFailedFmt: String

    // Bottom Navigation
    val home: String
    val audio: String
    val me: String

    // Profile & Settings
    val meAndSettings: String
    val mixVideoLogo: String
    val videosRecorded: String
    val whiteAndBlueEdition: String
    val playbackAndMedia: String
    val playbackHistory: String
    val videoPlayerSettings: String
    val seekStep: String
    val audioAndEqualizer: String
    val preset: String
    val appearanceAndSystem: String
    val themeSettings: String
    val languageSettings: String
    val fontStyleAndWeight: String
    val backgroundAudio: String
    val continueAudioMinimized: String
    val aboutAndSecurity: String
    val privateFolder: String
    val aesVault: String
    val privacyPolicy: String
    val deviceLocalZeroTracking: String
    val aboutMixVideo: String
    val versionInfo: String
    val versionLabelFmt: String
    val doubleTapSeekInterval: String
    val audioEqualizerPreset: String
    val clearHistory: String
    val clearHistoryConfirm: String
    val historyCleared: String
    val noWatchHistoryYet: String
    val lastAtFmt: String
    val privacyPolicyBody: String
    val aboutMixVideoBody: String
    val fontUpdatedFmt: String

    // Font Settings Dialog
    val fontDialogSubtitle: String
    val fontWeightHeading: String
    val fontSizeHeading: String
    val fontWeightLight: String
    val fontWeightRegular: String
    val fontWeightMedium: String
    val fontWeightSemiBold: String
    val fontWeightBold: String
    val fontWeightExtraBold: String
    val fontSizeSmall: String
    val fontSizeNormal: String
    val fontSizeLarge: String
    val fontSizeXLarge: String
    val fontSizeExtraLargeLabel: String

    // Theme, Equalizer & Seek labels
    val themeSystemDefault: String
    val themeDarkMode: String
    val themeLightMode: String
    val eqFlatNeutral: String
    val eqNormalSound: String
    val eqBassBoost: String
    val eqVocalClarity: String
    val eqRockMetal: String
    val eqElectronicPop: String
    val seek5Seconds: String
    val seek10Seconds: String
    val seek15Seconds: String
    val seek30Seconds: String

    // Home Screen
    val allVideos: String
    val hdrVideos: String
    val favorites: String
    val recentlyPlayed: String
    val library: String
    val newestFirst: String
    val oldestFirst: String
    val nameAtoZ: String
    val longest: String
    val largest: String
    val allFolders: String
    val searchFoldersAndVideos: String
    val searchInFolderFmt: String
    val searchPlaceholder: String
    val voiceSearch: String
    val micPermissionRequired: String
    val noVideosInFmt: String
    val no4kHdrSubtitle: String
    val noFavoritesSubtitle: String
    val noRecentSubtitle: String
    val noVideosInCategorySubtitle: String
    val mostRecent: String
    val videoFolders: String
    val foldersAndVideosFmt: String
    val videosAndSizeFmt: String
    val videoCountFmt: String
    val resumeFmt: String
    val resumeAt: String
    val noVideosFound: String
    val noVideosFoundDesc: String
    val scanStorage: String
    val scanDevice: String
    val search: String
    val toggleView: String
    val sort: String
    val backToFolders: String
    val openFolderFmt: String

    // Video Card, Privacy & Info Dialogs
    val removeFromFavorites: String
    val addToFavorites: String
    val lockInPrivateVault: String
    val information: String
    val encryptedHiddenFromApps: String
    val moveCancelledOriginalKept: String
    val encryptedCopySavedVault: String
    val couldNotPromptDeleteOriginal: String
    val moveFailedTryAgain: String
    val lockCancelledCheckStorage: String
    val lockFailedFmt: String
    val mediaPrivacyAndStorage: String
    val fileLabelFmt: String
    val mediaPrivacyBody: String
    val infoTitle: String
    val infoResolution: String
    val infoSize: String
    val infoFormat: String
    val infoPath: String
    val infoDuration: String
    val infoColorRange: String
    val infoDecoder: String
    val infoDate: String
    val infoType: String
    val infoCodec: String
    val infoProfile: String
    val infoFrameRate: String
    val infoBitDepth: String
    val infoDynamicRange: String
    val infoColorSpace: String
    val infoLanguage: String
    val infoBitrate: String
    val infoChannels: String
    val infoSampleRate: String
    val infoCapability: String

    // Voice Search Dialog
    val voiceOnline: String
    val voiceOfflineModel: String
    val voiceOfflineCheck: String
    val voiceUnavailable: String
    val voiceCheckingEngine: String
    val voiceListening: String
    val voiceSpeakNow: String
    val voiceFinalizing: String
    val voiceCouldNotHear: String
    val voiceReady: String
    val voiceSpeakAgain: String

    // Audio Screen & MiniPlayer
    val audioMusic: String
    val tracksAvailableFmt: String
    val searchSongsArtists: String
    val allSongs: String
    val playlists: String
    val noPlayableSongsInFmt: String
    val noFavoriteAudio: String
    val noAudioFound: String
    val noFavoriteAudioDesc: String
    val noAudioFoundDesc: String
    val addToPlaylist: String
    val moreOptions: String
    val createNewPlaylist: String
    val noPlaylistsYet: String
    val tapAboveCreatePlaylist: String
    val customPlaylist: String
    val deletePlaylist: String
    val createPlaylist: String
    val playlistNameHint: String
    val noPlaylistsFoundCreateOne: String
    val scanAudio: String
    val previous: String
    val next: String
    val play: String
    val pause: String
    val stop: String
    val closeMiniPlayer: String
    val nowPlaying: String
    val favorite: String
    val shuffle: String
    val repeat: String
    val songCountFmt: String

    // Video Player, Controls, Dialogs, Trimmer, PiP & Diagnostics
    val unlockControls: String
    val playlist: String
    val trim: String
    val popupPlayer: String
    val lock: String
    val backgroundPlayOn: String
    val backgroundPlayOff: String
    val backgroundPlayToastOn: String
    val backgroundPlayToastOff: String
    val previousVideo: String
    val nextVideo: String
    val mute: String
    val rotation: String
    val fullscreen: String
    val resizeFitScreen: String
    val resizeFill: String
    val resizeZoom169: String
    val playbackSpeed: String
    val playerSettings: String
    val aspectRatio: String
    val loopPlayback: String
    val audioTrack: String
    val subtitles: String get() = "Subtitle"
    val subtitleEnable: String get() = "Show Subtitles"
    val loadSubtitleFile: String get() = "Load Subtitle File"
    val subtitleTrack: String get() = "Subtitle Track"
    val subtitleOff: String get() = "Off"
    val subtitleFontSize: String get() = "Font Size"
    val subtitleTextColor: String get() = "Text Color"
    val subtitlePosition: String get() = "Vertical Position"
    val subtitleTimingSync: String get() = "Timing Sync"
    val subtitleLoadedFmt: String get() = "Loaded %s"
    val subtitleLoadError: String get() = "Could not load subtitle file"
    val noSubtitlesFound: String get() = "No embedded subtitles found"
    val sleepTimer: String get() = "Sleep Timer"
    val sleepTimerOff: String get() = "Off"
    val customTime: String get() = "Custom time"
    val enterMinutes: String get() = "Minutes (1–360)"
    val minutesShort: String get() = "min"
    val cancelTimer: String get() = "Cancel Timer"
    val sleepTimerSetFmt: String get() = "Sleep timer set for %d min"
    val sleepTimerExpired: String get() = "Sleep timer finished — playback paused"
    val activeTimer: String get() = "Active timer"
    val startTimer: String get() = "Set Timer"
    val deleteVideo: String
    val audioTracks: String
    val noAudioTrackAvailable: String
    val defaultStereoSoundOnly: String
    val videoPlaylistCountFmt: String
    val trimVideo: String
    val startTime: String
    val endTime: String
    val videoTrimmedFmt: String
    val resetZoom: String
    val resetZoomDescFmt: String
    val pipNotSupported: String
    val nextVideoInFmt: String
    val replay: String
    val playNow: String
    val endOfPlaylist: String
    val endOfPlaylistDesc: String
    val replayAll: String
    val switchToFfmpegSoftware: String
    val playVideoWithoutAudio: String
    val switchingCodecFfmpegFmt: String
    val switchingFfmpegNoVideo: String
    val retryingFfmpegSoftware: String
    val switchingFfmpegDecoder: String
    val cannotPlayVideoFmt: String
    val dualEngineAttemptedFmt: String
    val containerLabelFmt: String
    val trackNumberFmt: String
    val audioTrackNumberFmt: String
    val mono: String
    val stereo: String
    val surround51: String
    val surround71: String
    val channelsCountFmt: String

    // Private Folder & Vault Dialogs
    val privateVault: String
    val aesEncryptedZeroGallery: String
    val hardwareKeystoreProtected: String
    val vaultLocked: String
    val set4DigitVaultPin: String
    val confirmYourPin: String
    val enterVaultPin: String
    val setupPinSubtitle: String
    val confirmPinSubtitle: String
    val unlockVaultSubtitle: String
    val lockoutWaitFmt: String
    val pinCreatedSuccessfully: String
    val pinsDoNotMatch: String
    val incorrectPinAttemptsFmt: String
    val tooManyAttemptsLockedFmt: String
    val biometricTitle: String
    val biometricSubtitle: String
    val biometricDescription: String
    val usePin: String
    val biometricTooManyAttempts: String
    val biometricFailed: String
    val biometricNotAvailable: String
    val all: String
    val videos: String
    val vaultEmptyTitle: String
    val vaultEmptyDesc: String
    val importVideo: String
    val importAction: String
    val preparingFile: String
    val encryptingAes256: String
    val verifyingIntegrity: String
    val hidingOriginalCopy: String
    val startingImport: String
    val decryptingVerifyingRestore: String
    val fileXofYFmt: String
    val cancelImport: String
    val deleteEncryptedFileTitle: String
    val restoreToFolderTitle: String
    val restoreToGallery: String
    val restoreFailed: String
    val publicCopyWarning: String
    val importSummary: String
    val originalCopyNotRemoved: String
    val keepAsCopy: String
    val importToPrivateVault: String
    val moveToPrivate: String
    val importAsCopy: String
    val galleryVideos: String
    val audioLibrary: String
    val downloadsFiles: String
    val pickerUnavailableFmt: String
    val itemPermanentlyDeleted: String
    val privateAudioModeActive: String
    val audioMode: String
    val noVaultVideosFound: String
    val noVaultAudioFound: String
    val vaultItemRestoredFmt: String
    val ok: String
    val biometricLabel: String
    val backspace: String
    val configurePinFirst: String
    val vaultTempLockedWait: String
    val noFingerprintEnrolled: String
    val biometricHardwareUnavailable: String
    val fingerprintVerified: String
    val fingerprintNotRecognized: String
    val biometricErrorFmt: String
    val biometricNotSupportedVersion: String
    val importCancelledRemainingUntouched: String
    val systemPermissionDeclined: String
    val couldNotRequestDeletePermFmt: String
    val keptOriginalOnlyFmt: String
    val cancelledOriginalKeptFmt: String
    val importedXofYCouldNotFmt: String
    val importFailedHeader: String
    val encryptedCopiesSavedFmt: String
    val filesEncryptedHiddenFmt: String
    val failedDecryptFile: String
    val restoreSubtitle: String
    val visibleInGalleryMusic: String
    val easyAccessFilesDownloads: String
    val chooseCustomFolder: String
    val pickAnyInternalSd: String
    val restoreFailedPreservedFmt: String
    val originalCopyNotRemovedBodyFmt: String
    val importToVaultSubtitle: String
    val galleryVideosSubtitle: String
    val audioLibrarySubtitle: String
    val downloadsFilesSubtitle: String
    val playingEncryptedVaultAudioFmt: String
    val restoredItemDetailsFmt: String
    val videoPickerLabel: String
    val audioPickerLabel: String
    val filePickerLabel: String
    val folderPickerLabel: String
    val brightnessPctFmt: String
    val volumePctFmt: String
    val rewindSecFmt: String
    val forwardSecFmt: String
    val speed2x: String
    val voiceRecognitionIssue: String
    val listeningMicrophone: String

    // Notifications
    val musicPlaybackChannelName: String
    val musicPlaybackChannelDesc: String
    val share: String
    val shareVia: String
    val unableToShareFile: String
    val cannotSharePrivateFile: String
    val audioInformation: String
    val infoArtist: String
    val infoAlbum: String

    // Rename, Multi-Select & Bulk Actions (defaults preserve all locale implementations)
    val rename: String get() = "Rename"
    val renameFileTitle: String get() = "Rename File"
    val currentFileNameLabel: String get() = "Current name"
    val newFileNameLabel: String get() = "New file name"
    val extensionPreservedHint: String get() = "Original file extension is preserved automatically."
    val fileRenamedSuccess: String get() = "File renamed successfully."
    val selectAll: String get() = "Select All"
    val deselectAll: String get() = "Clear All"
    val cancelSelection: String get() = "Cancel Selection"
    val privateFolderAction: String get() = "Private"
    val restore: String get() = "Restore"
    val cancelRestore: String get() = "Cancel Restore"
    val restorePreparing: String get() = "Preparing restore..."
    val restoreWriting: String get() = "Decrypting & restoring..."
    val restoreVerifying: String get() = "Verifying file integrity..."
    val restoreFinalizing: String get() = "Finalizing in original folder..."
    val restorePermissionTitle: String get() = "Folder Access Required"
    val restoreGrantFolderAccess: String get() = "Select Folder"
    val restoreInProgressBackNotice: String get() = "Restore in progress. Tap Cancel Restore to stop."
    fun formatRestorePermissionMessage(folderLabel: String): String =
        "Android Scoped Storage requires your permission to restore files back into \"$folderLabel\". Please select that exact folder in the next screen."
    val addedToFavoritesBulk: String get() = "Added selected items to Favorites."
    val noTracksInPlaylist: String get() = "No tracks in this playlist yet."
    val playlistTracksLabel: String get() = "Playlist Tracks"
    val playAll: String get() = "Play All"
    fun formatSelectedCount(count: Int): String = "$count selected"
    fun formatDeleteSelectedQuestion(count: Int): String =
        if (count == 1) "Delete 1 item?" else "Delete $count items?"
    fun formatDeleteSelectedMessage(count: Int): String =
        if (count == 1) {
            "Are you sure you want to permanently delete the selected item from your device? This action cannot be undone."
        } else {
            "Are you sure you want to permanently delete $count selected items from your device? This action cannot be undone."
        }
    fun formatBulkMovedPrivate(succeeded: Int, total: Int): String =
        if (succeeded == total) "$succeeded item(s) moved to Private Folder."
        else "Moved $succeeded of $total item(s) to Private Folder."
    fun formatBulkRestored(succeeded: Int, total: Int): String =
        if (succeeded == total) "$succeeded item(s) restored to original folder."
        else "Restored $succeeded of $total item(s)."
    fun formatBulkDeleted(succeeded: Int, total: Int): String =
        if (succeeded == total) "$succeeded item(s) deleted."
        else "Deleted $succeeded of $total item(s)."

    fun themeLabel(key: String): String = when (key) {
        AppPreferences.THEME_SYSTEM_DEFAULT -> themeSystemDefault
        AppPreferences.THEME_MIDNIGHT_NAVY, AppPreferences.THEME_PURE_DARK -> themeDarkMode
        AppPreferences.THEME_WHITE_BLUE -> themeLightMode
        else -> themeSystemDefault
    }

    fun equalizerPresetLabel(key: String): String = when (key) {
        "Flat / Neutral" -> eqFlatNeutral
        "Normal Sound" -> eqNormalSound
        "Bass Boost" -> eqBassBoost
        "Vocal Clarity" -> eqVocalClarity
        "Rock & Metal" -> eqRockMetal
        "Electronic / Pop" -> eqElectronicPop
        else -> key
    }

    fun seekOptionLabel(key: String): String = when (key) {
        "5 seconds" -> seek5Seconds
        "10 seconds" -> seek10Seconds
        "15 seconds" -> seek15Seconds
        "30 seconds" -> seek30Seconds
        else -> seek10Seconds
    }

    fun fontWeightLabel(option: AppFontWeightOption): String = when (option) {
        AppFontWeightOption.LIGHT -> fontWeightLight
        AppFontWeightOption.REGULAR -> fontWeightRegular
        AppFontWeightOption.MEDIUM -> fontWeightMedium
        AppFontWeightOption.SEMI_BOLD -> fontWeightSemiBold
        AppFontWeightOption.BOLD -> fontWeightBold
        AppFontWeightOption.EXTRA_BOLD -> fontWeightExtraBold
    }

    fun fontWeightBadge(option: AppFontWeightOption): String =
        "${fontWeightLabel(option)} (${option.weightValue})"

    fun fontSizeLabel(option: AppFontSizeOption): String = when (option) {
        AppFontSizeOption.SMALL -> fontSizeSmall
        AppFontSizeOption.NORMAL -> fontSizeNormal
        AppFontSizeOption.LARGE -> fontSizeLarge
        AppFontSizeOption.EXTRA_LARGE -> fontSizeXLarge
    }

    fun fontSizeSummaryLabel(option: AppFontSizeOption): String = when (option) {
        AppFontSizeOption.SMALL -> fontSizeSmall
        AppFontSizeOption.NORMAL -> fontSizeNormal
        AppFontSizeOption.LARGE -> fontSizeLarge
        AppFontSizeOption.EXTRA_LARGE -> fontSizeExtraLargeLabel
    }

    fun sortOptionLabel(option: SortOption): String = when (option) {
        SortOption.DATE_DESC -> newestFirst
        SortOption.DATE_ASC -> oldestFirst
        SortOption.NAME_ASC -> nameAtoZ
        SortOption.DURATION_DESC -> longest
        SortOption.SIZE_DESC -> largest
    }

    fun videoCategoryLabel(category: VideoCategory): String = when (category) {
        VideoCategory.ALL -> allVideos
        VideoCategory.HDR -> hdrVideos
        VideoCategory.FAVORITES -> favorites
        VideoCategory.RECENT -> recentlyPlayed
    }

    fun resizeModeLabel(mode: ResizeModeOption): String = when (mode) {
        ResizeModeOption.FIT -> resizeFitScreen
        ResizeModeOption.FILL -> resizeFill
        ResizeModeOption.ZOOM -> resizeZoom169
    }

    fun channelCountLabel(channels: Int): String = when (channels) {
        1 -> mono
        2 -> stereo
        6 -> surround51
        8 -> surround71
        else -> if (channels > 0) channelsCountFmt.format(channels) else ""
    }

    fun formatVersionLabel(): String = versionLabelFmt.format(BuildConfig.VERSION_NAME)
    fun formatFoldersAndVideos(folders: Int, videos: Int): String = foldersAndVideosFmt.format(folders, videos)
    fun formatVideosAndSize(videos: Int, size: String): String = videosAndSizeFmt.format(videos, size)
    fun formatVideoCount(count: Int): String = videoCountFmt.format(count)
    fun formatSongCount(count: Int): String = songCountFmt.format(count)
    fun formatTracksAvailable(count: Int): String = tracksAvailableFmt.format(count)
    fun formatSearchInFolder(folder: String): String = searchInFolderFmt.format(folder)
    fun formatNoVideosIn(label: String): String = noVideosInFmt.format(label)
    fun formatResume(title: String): String = resumeFmt.format(title)
    fun formatOpenFolder(name: String): String = openFolderFmt.format(name)
    fun formatOptionsFor(title: String): String = optionsForFmt.format(title)
    fun formatFileLabel(name: String): String = fileLabelFmt.format(name)
    fun formatLastAt(pos: String, total: String): String = lastAtFmt.format(pos, total)
    fun formatFontUpdated(weight: AppFontWeightOption, size: AppFontSizeOption): String =
        fontUpdatedFmt.format(fontWeightLabel(weight), weight.weightValue, fontSizeSummaryLabel(size))
    fun formatNoPlayableSongsIn(tab: String): String = noPlayableSongsInFmt.format(tab)
    fun formatVideoPlaylistCount(count: Int): String = videoPlaylistCountFmt.format(count)
    fun formatVideoTrimmed(start: String, end: String): String = videoTrimmedFmt.format(start, end)
    fun formatResetZoomDesc(zoomText: String): String = resetZoomDescFmt.format(zoomText)
    fun formatNextVideoIn(seconds: Int): String = nextVideoInFmt.format(seconds)
    fun formatSwitchingCodecFfmpeg(codec: String): String = switchingCodecFfmpegFmt.format(codec)
    fun formatCannotPlayVideo(container: String): String = cannotPlayVideoFmt.format(container)
    fun formatDualEngineAttempted(reason: String): String = dualEngineAttemptedFmt.format(reason)
    fun formatContainerLabel(name: String): String = containerLabelFmt.format(name)
    fun formatTrackNumber(n: Int): String = trackNumberFmt.format(n)
    fun formatAudioTrackNumber(n: Int): String = audioTrackNumberFmt.format(n)
    fun formatDeleteVideoMessage(title: String): String = deleteVideoMessageFmt.format(title)
    fun formatDeleteAudioMessage(title: String): String = deleteAudioMessageFmt.format(title)
    fun formatDeleteEncryptedMessage(title: String): String = deleteEncryptedMessageFmt.format(title)
    fun formatLockFailed(reason: String): String = lockFailedFmt.format(reason)
    fun formatLockoutWait(seconds: Int): String = lockoutWaitFmt.format(seconds)
    fun formatIncorrectPinAttempts(remaining: Int): String = incorrectPinAttemptsFmt.format(remaining)
    fun formatTooManyAttemptsLocked(seconds: Int): String = tooManyAttemptsLockedFmt.format(seconds)
    fun formatFileXofY(current: Int, total: Int): String = fileXofYFmt.format(current, total)
    fun formatPickerUnavailable(label: String): String = pickerUnavailableFmt.format(label)
    fun formatVaultItemRestored(folder: String): String = vaultItemRestoredFmt.format(folder)
    fun formatCopyActionFailed(detail: String): String = copyActionFailedFmt.format(detail)
    fun formatBiometricError(msg: String): String = biometricErrorFmt.format(msg)
    fun formatCouldNotRequestDeletePerm(title: String): String = couldNotRequestDeletePermFmt.format(title)
    fun formatKeptOriginalOnly(title: String): String = keptOriginalOnlyFmt.format(title)
    fun formatCancelledOriginalKept(title: String): String = cancelledOriginalKeptFmt.format(title)
    fun formatImportedXofYCouldNot(succeeded: Int, total: Int): String = importedXofYCouldNotFmt.format(succeeded, total)
    fun formatEncryptedCopiesSaved(count: Int): String = encryptedCopiesSavedFmt.format(count)
    fun formatFilesEncryptedHidden(count: Int): String = filesEncryptedHiddenFmt.format(count)
    fun formatRestoreFailedPreserved(err: String): String = restoreFailedPreservedFmt.format(err)
    fun formatOriginalCopyNotRemovedBody(title: String, reason: String): String = originalCopyNotRemovedBodyFmt.format(title, reason)
    fun formatPlayingEncryptedVaultAudio(mode: String): String = playingEncryptedVaultAudioFmt.format(mode)
    fun formatRestoredItemDetails(name: String, size: String, destination: String): String = restoredItemDetailsFmt.format(name, size, destination)
    fun formatBrightnessPct(pct: Int): String = brightnessPctFmt.format(pct)
    fun formatVolumePct(pct: Int): String = volumePctFmt.format(pct)
    fun formatVolumeStep(current: Int, max: Int): String {
        val prefix = volumePctFmt.substringBefore("%d").trim()
        return if (prefix.isNotEmpty()) "$prefix $current/$max" else "$current/$max"
    }
    fun formatRewindSec(sec: Int): String = rewindSecFmt.format(sec)
    fun formatForwardSec(sec: Int): String = forwardSecFmt.format(sec)
}

object EnglishStrings : AppStrings {
    override val appName: String = "Mix Video"
    override val mediaPlayerSubtitle: String = "Video & Audio Players"
    override val cancel: String = "Cancel"
    override val close: String = "Close"
    override val closeCaps: String = "CLOSE"
    override val done: String = "Done"
    override val reset: String = "Reset"
    override val select: String = "Select"
    override val selected: String = "Selected"
    override val delete: String = "Delete"
    override val clear: String = "Clear"
    override val back: String = "Back"
    override val create: String = "Create"
    override val apply: String = "Apply"
    override val preview: String = "Preview"
    override val view: String = "View"
    override val more: String = "More"
    override val collapse: String = "Collapse"
    override val expand: String = "Expand"
    override val gotIt: String = "Got It"
    override val understood: String = "Understood"
    override val unknown: String = "Unknown"
    override val unknownArtist: String = "Unknown Artist"
    override val swipeAgainToExit: String = "Swipe again to exit"
    override val optionsForFmt: String = "Options for %s"
    override val fileDeletedFromDevice: String = "File permanently deleted from device"
    override val videoPermanentlyDeleted: String = "Video permanently deleted"
    override val audioPermanentlyDeleted: String = "Audio permanently deleted"
    override val deleteVideoQuestion: String = "Delete Video?"
    override val deleteAudioQuestion: String = "Delete Audio?"
    override val deleteVideoMessageFmt: String = "Are you sure you want to permanently delete \"%s\" from your phone storage? This action cannot be undone."
    override val deleteAudioMessageFmt: String = "Are you sure you want to permanently delete \"%s\" from your phone storage? This action cannot be undone."
    override val deleteEncryptedMessageFmt: String = "This will permanently erase the encrypted copy of \"%s\". This cannot be undone."
    override val copyActionFailedFmt: String = "Failed: %s"

    override val home: String = "Home"
    override val audio: String = "Audio"
    override val me: String = "Me"

    override val meAndSettings: String = "Me & Settings"
    override val mixVideoLogo: String = "Mix Video logo"
    override val videosRecorded: String = "videos recorded"
    override val whiteAndBlueEdition: String = "Premium White & Blue Edition"
    override val playbackAndMedia: String = "Playback & Media"
    override val playbackHistory: String = "Playback History"
    override val videoPlayerSettings: String = "Video Player Settings"
    override val seekStep: String = "Seek step"
    override val audioAndEqualizer: String = "Audio & Equalizer"
    override val preset: String = "Preset"
    override val appearanceAndSystem: String = "Appearance & System"
    override val themeSettings: String = "Theme Settings"
    override val languageSettings: String = "Language Settings"
    override val fontStyleAndWeight: String = "Font Style & Weight"
    override val backgroundAudio: String = "Background Audio"
    override val continueAudioMinimized: String = "Continue audio when app is minimized"
    override val aboutAndSecurity: String = "About & Security"
    override val privateFolder: String = "Private Folder"
    override val aesVault: String = "AES-256 encrypted hidden vault"
    override val privacyPolicy: String = "Privacy Policy"
    override val deviceLocalZeroTracking: String = "Device-local data, zero tracking"
    override val aboutMixVideo: String = "About Mix Video"
    override val versionInfo: String = "Version ${BuildConfig.VERSION_NAME} White & Blue Edition"
    override val versionLabelFmt: String = "Version %s"
    override val doubleTapSeekInterval: String = "Double-Tap Seek Interval"
    override val audioEqualizerPreset: String = "Audio Equalizer Preset"
    override val clearHistory: String = "Clear history"
    override val clearHistoryConfirm: String = "Clear all playback history?"
    override val historyCleared: String = "History cleared"
    override val noWatchHistoryYet: String = "No watch history yet."
    override val lastAtFmt: String = "Last at %s / %s"
    override val privacyPolicyBody: String = "Mix Video is designed with zero-tracking privacy in mind. All your media indexing, playback resumes, playlists, and settings remain 100% device-local in encrypted SQLite storage. No remote analytics or media streams are transmitted."
    override val aboutMixVideoBody: String = "A clean, fast Android media player built with Kotlin, Jetpack Compose, and Media3 ExoPlayer. Features folder-based playback, audio equalizer presets, gesture controls, background audio playback, and a hardware-encrypted Private Vault."
    override val fontUpdatedFmt: String = "Font updated: %s (%d) • %s"

    override val fontDialogSubtitle: String = "Customize app text weight and size"
    override val fontWeightHeading: String = "FONT WEIGHT"
    override val fontSizeHeading: String = "FONT SIZE"
    override val fontWeightLight: String = "Light"
    override val fontWeightRegular: String = "Regular"
    override val fontWeightMedium: String = "Medium"
    override val fontWeightSemiBold: String = "Semi Bold"
    override val fontWeightBold: String = "Bold"
    override val fontWeightExtraBold: String = "Extra Bold"
    override val fontSizeSmall: String = "Small"
    override val fontSizeNormal: String = "Normal"
    override val fontSizeLarge: String = "Large"
    override val fontSizeXLarge: String = "X-Large"
    override val fontSizeExtraLargeLabel: String = "Extra Large"

    override val themeSystemDefault: String = "System Default"
    override val themeDarkMode: String = "Dark Mode"
    override val themeLightMode: String = "Light Mode"
    override val eqFlatNeutral: String = "Flat / Neutral"
    override val eqNormalSound: String = "Normal Sound"
    override val eqBassBoost: String = "Bass Boost"
    override val eqVocalClarity: String = "Vocal Clarity"
    override val eqRockMetal: String = "Rock & Metal"
    override val eqElectronicPop: String = "Electronic / Pop"
    override val seek5Seconds: String = "5 seconds"
    override val seek10Seconds: String = "10 seconds"
    override val seek15Seconds: String = "15 seconds"
    override val seek30Seconds: String = "30 seconds"

    override val allVideos: String = "All Videos"
    override val hdrVideos: String = "4K & HDR"
    override val favorites: String = "Favorites"
    override val recentlyPlayed: String = "Recently Played"
    override val library: String = "Library"
    override val newestFirst: String = "Newest First"
    override val oldestFirst: String = "Oldest First"
    override val nameAtoZ: String = "Name (A to Z)"
    override val longest: String = "Longest"
    override val largest: String = "Largest"
    override val allFolders: String = "All Folders"
    override val searchFoldersAndVideos: String = "Search folders & videos..."
    override val searchInFolderFmt: String = "Search in %s..."
    override val searchPlaceholder: String = "Search videos..."
    override val voiceSearch: String = "Voice Search"
    override val micPermissionRequired: String = "Microphone permission is required for Voice Search"
    override val noVideosInFmt: String = "No videos in %s"
    override val no4kHdrSubtitle: String = "No 4K or HDR videos detected on your device yet."
    override val noFavoritesSubtitle: String = "Tap the menu on any video to add it to Favorites."
    override val noRecentSubtitle: String = "Videos you play will appear here."
    override val noVideosInCategorySubtitle: String = "This category is currently empty."
    override val mostRecent: String = "Most Recent"
    override val videoFolders: String = "Video Folders"
    override val foldersAndVideosFmt: String = "%d folders • %d videos"
    override val videosAndSizeFmt: String = "%d videos • %s"
    override val videoCountFmt: String = "%d videos"
    override val resumeFmt: String = "Resume %s"
    override val resumeAt: String = "Resume at"
    override val noVideosFound: String = "No Videos Found"
    override val noVideosFoundDesc: String = "Grant storage access and scan your device to load your local video library."
    override val scanStorage: String = "Scan Storage"
    override val scanDevice: String = "Scan media"
    override val search: String = "Search"
    override val toggleView: String = "Toggle View"
    override val sort: String = "Sort"
    override val backToFolders: String = "Back to Folders"
    override val openFolderFmt: String = "Open folder %s"

    override val removeFromFavorites: String = "Remove from Favorites"
    override val addToFavorites: String = "Add to Favorites"
    override val lockInPrivateVault: String = "Lock in Private Vault"
    override val information: String = "Information"
    override val encryptedHiddenFromApps: String = "Encrypted & hidden from all apps"
    override val moveCancelledOriginalKept: String = "Move cancelled — original file kept untouched."
    override val encryptedCopySavedVault: String = "Encrypted copy saved in Private Vault"
    override val couldNotPromptDeleteOriginal: String = "Could not prompt to delete original. Encrypted copy saved safely in Private Vault."
    override val moveFailedTryAgain: String = "Move failed — original file kept untouched. Please try again."
    override val lockCancelledCheckStorage: String = "Lock cancelled. Check storage space and try again."
    override val lockFailedFmt: String = "Lock failed: %s"
    override val mediaPrivacyAndStorage: String = "Media Privacy & Storage"
    override val fileLabelFmt: String = "File: %s"
    override val mediaPrivacyBody: String = "This video is stored locally on your device. Mix Video does not upload, track, or share your files. Locking a video encrypts it inside your Private Vault with AES-256."
    override val infoTitle: String = "Title"
    override val infoResolution: String = "Resolution"
    override val infoSize: String = "Size"
    override val infoFormat: String = "Format"
    override val infoPath: String = "Path"
    override val infoDuration: String = "Duration"
    override val infoColorRange: String = "Color / Range"
    override val infoDecoder: String = "Decoder"
    override val infoDate: String = "Date"
    override val infoType: String = "Type"
    override val infoCodec: String = "Codec"
    override val infoProfile: String = "Profile"
    override val infoFrameRate: String = "Frame rate"
    override val infoBitDepth: String = "Bit depth"
    override val infoDynamicRange: String = "Dynamic range"
    override val infoColorSpace: String = "Color space"
    override val infoLanguage: String = "Language"
    override val infoBitrate: String = "Bitrate"
    override val infoChannels: String = "Channels"
    override val infoSampleRate: String = "Sample rate"
    override val infoCapability: String = "Capability"

    override val voiceOnline: String = "Online"
    override val voiceOfflineModel: String = "Offline Model"
    override val voiceOfflineCheck: String = "Offline Check"
    override val voiceUnavailable: String = "Unavailable"
    override val voiceCheckingEngine: String = "Checking microphone & speech engine..."
    override val voiceListening: String = "Listening..."
    override val voiceSpeakNow: String = "Speak now..."
    override val voiceFinalizing: String = "Finalizing speech..."
    override val voiceCouldNotHear: String = "Couldn't hear clearly. Please try again."
    override val voiceReady: String = "Ready"
    override val voiceSpeakAgain: String = "Speak Again"

    override val audioMusic: String = "Audio Music"
    override val tracksAvailableFmt: String = "%d tracks available"
    override val searchSongsArtists: String = "Search songs, artists..."
    override val allSongs: String = "All Songs"
    override val playlists: String = "Playlists"
    override val noPlayableSongsInFmt: String = "No playable songs in \"%s\" yet"
    override val noFavoriteAudio: String = "No Favorite Audio"
    override val noAudioFound: String = "No Audio Found"
    override val noFavoriteAudioDesc: String = "Tap the heart icon on any song to save it to your favorites."
    override val noAudioFoundDesc: String = "Tap Scan Audio below to index music files stored on your device."
    override val addToPlaylist: String = "Add to Playlist"
    override val moreOptions: String = "More options"
    override val createNewPlaylist: String = "Create New Playlist"
    override val noPlaylistsYet: String = "No Playlists Yet"
    override val tapAboveCreatePlaylist: String = "Tap above to create your first music playlist"
    override val customPlaylist: String = "Custom Playlist"
    override val deletePlaylist: String = "Delete playlist"
    override val createPlaylist: String = "Create Playlist"
    override val playlistNameHint: String = "Playlist name..."
    override val noPlaylistsFoundCreateOne: String = "No playlists found. Create one first!"
    override val scanAudio: String = "Scan Audio"
    override val previous: String = "Previous"
    override val next: String = "Next"
    override val play: String = "Play"
    override val pause: String = "Pause"
    override val stop: String = "Stop"
    override val closeMiniPlayer: String = "Close mini music player"
    override val nowPlaying: String = "Now Playing"
    override val favorite: String = "Favorite"
    override val shuffle: String = "Shuffle"
    override val repeat: String = "Repeat"
    override val songCountFmt: String = "%d songs"

    override val unlockControls: String = "Unlock Controls"
    override val playlist: String = "Playlist"
    override val trim: String = "Trim"
    override val popupPlayer: String = "Popup Player"
    override val lock: String = "Lock"
    override val backgroundPlayOn: String = "Background Play ON"
    override val backgroundPlayOff: String = "Background Play OFF"
    override val backgroundPlayToastOn: String = "Background Play: ON"
    override val backgroundPlayToastOff: String = "Background Play: OFF"
    override val previousVideo: String = "Previous Video"
    override val nextVideo: String = "Next Video"
    override val mute: String = "Mute"
    override val rotation: String = "Rotation"
    override val fullscreen: String = "Fullscreen"
    override val resizeFitScreen: String = "Fit Screen"
    override val resizeFill: String = "Fill"
    override val resizeZoom169: String = "Zoom 16:9"
    override val playbackSpeed: String = "Playback Speed"
    override val playerSettings: String = "Player Settings"
    override val aspectRatio: String = "Aspect Ratio"
    override val loopPlayback: String = "Loop Playback"
    override val audioTrack: String = "Audio Track"
    override val deleteVideo: String = "Delete Video"
    override val audioTracks: String = "Audio Tracks"
    override val noAudioTrackAvailable: String = "No Audio Track Available"
    override val defaultStereoSoundOnly: String = "This media only contains default stereo sound."
    override val videoPlaylistCountFmt: String = "Video Playlist (%d)"
    override val trimVideo: String = "Trim Video"
    override val startTime: String = "Start Time"
    override val endTime: String = "End Time"
    override val videoTrimmedFmt: String = "Video trimmed (%s - %s)"
    override val resetZoom: String = "Reset Zoom"
    override val resetZoomDescFmt: String = "%s • Reset"
    override val pipNotSupported: String = "Picture-in-Picture is not supported on this device"
    override val nextVideoInFmt: String = "Next Video in %d seconds"
    override val replay: String = "Replay"
    override val playNow: String = "Play Now"
    override val endOfPlaylist: String = "End of Playlist"
    override val endOfPlaylistDesc: String = "You've reached the end of the video playlist."
    override val replayAll: String = "Replay All"
    override val switchToFfmpegSoftware: String = "Switch to FFmpeg Software"
    override val playVideoWithoutAudio: String = "Play Video Without Audio"
    override val switchingCodecFfmpegFmt: String = "Switching %s to universal FFmpeg engine…"
    override val switchingFfmpegNoVideo: String = "Switching to pure FFmpeg software decoder (preventing black screen)…"
    override val retryingFfmpegSoftware: String = "Retrying with pure FFmpeg software decoder…"
    override val switchingFfmpegDecoder: String = "Switching to FFmpeg software decoder…"
    override val cannotPlayVideoFmt: String = "Cannot Play Video (%s)"
    override val dualEngineAttemptedFmt: String = "%s Media3 ExoPlayer and LibVLC FFmpeg both attempted playback."
    override val containerLabelFmt: String = "Container: %s"
    override val trackNumberFmt: String = "Track %d"
    override val audioTrackNumberFmt: String = "Audio Track %d"
    override val mono: String = "Mono"
    override val stereo: String = "Stereo"
    override val surround51: String = "5.1 Surround"
    override val surround71: String = "7.1 Surround"
    override val channelsCountFmt: String = "%d Channels"

    override val privateVault: String = "Private Vault"
    override val aesEncryptedZeroGallery: String = "AES-256 Encrypted • Zero Gallery Leak"
    override val hardwareKeystoreProtected: String = "Hardware Keystore Protected"
    override val vaultLocked: String = "Vault Locked"
    override val set4DigitVaultPin: String = "Set 4-Digit Vault PIN"
    override val confirmYourPin: String = "Confirm Your PIN"
    override val enterVaultPin: String = "Enter Vault PIN"
    override val setupPinSubtitle: String = "Create a 4-digit PIN to encrypt and protect your private videos and audio."
    override val confirmPinSubtitle: String = "Re-enter your 4-digit PIN to confirm."
    override val unlockVaultSubtitle: String = "Enter your PIN to decrypt your AES-256 Private Vault."
    override val lockoutWaitFmt: String = "Locked out. Try again in %ds."
    override val pinCreatedSuccessfully: String = "PIN Created Successfully"
    override val pinsDoNotMatch: String = "PINs do not match. Try again."
    override val incorrectPinAttemptsFmt: String = "Incorrect PIN. %d attempts remaining."
    override val tooManyAttemptsLockedFmt: String = "Too many failed attempts. Locked out for %ds."
    override val biometricTitle: String = "Unlock Private Vault"
    override val biometricSubtitle: String = "Authenticate with biometrics"
    override val biometricDescription: String = "Use your fingerprint or face to decrypt your private media."
    override val usePin: String = "Use PIN"
    override val biometricTooManyAttempts: String = "Too many biometric attempts. Use your PIN."
    override val biometricFailed: String = "Biometric authentication failed."
    override val biometricNotAvailable: String = "Biometric authentication is not available."
    override val all: String = "All"
    override val videos: String = "Videos"
    override val vaultEmptyTitle: String = "Your Private Vault is Empty"
    override val vaultEmptyDesc: String = "Import videos or audio files to encrypt them with AES-256 and hide them from other apps."
    override val importVideo: String = "Import Video"
    override val importAction: String = "Import"
    override val preparingFile: String = "Preparing file..."
    override val encryptingAes256: String = "Encrypting with AES-256..."
    override val verifyingIntegrity: String = "Verifying integrity..."
    override val hidingOriginalCopy: String = "Hiding original copy..."
    override val startingImport: String = "Starting import..."
    override val decryptingVerifyingRestore: String = "Decrypting & Verifying Restore..."
    override val fileXofYFmt: String = "File %d of %d"
    override val cancelImport: String = "Cancel Import"
    override val deleteEncryptedFileTitle: String = "Delete Encrypted File?"
    override val restoreToFolderTitle: String = "Restore to Folder"
    override val restoreToGallery: String = "Restore to Gallery"
    override val restoreFailed: String = "Restore Failed"
    override val publicCopyWarning: String = "Public Copy Warning"
    override val importSummary: String = "Import Summary"
    override val originalCopyNotRemoved: String = "Original Copy Could Not Be Removed"
    override val keepAsCopy: String = "Keep as Copy"
    override val importToPrivateVault: String = "Import to Private Vault"
    override val moveToPrivate: String = "Move to Private"
    override val importAsCopy: String = "Import as Copy"
    override val galleryVideos: String = "Gallery Videos"
    override val audioLibrary: String = "Audio Library"
    override val downloadsFiles: String = "Downloads / Files"
    override val pickerUnavailableFmt: String = "%s picker unavailable"
    override val itemPermanentlyDeleted: String = "Item permanently deleted"
    override val privateAudioModeActive: String = "Private Audio Mode Active"
    override val audioMode: String = "Audio Mode"
    override val noVaultVideosFound: String = "No encrypted videos in vault"
    override val noVaultAudioFound: String = "No encrypted audio in vault"
    override val vaultItemRestoredFmt: String = "Restored to %s"
    override val ok: String = "OK"
    override val biometricLabel: String = "Biometric"
    override val backspace: String = "Backspace"
    override val configurePinFirst: String = "Please configure your 4-digit PIN first."
    override val vaultTempLockedWait: String = "Vault is temporarily locked. Please wait."
    override val noFingerprintEnrolled: String = "No fingerprint enrolled on this device. Please unlock with your PIN."
    override val biometricHardwareUnavailable: String = "Biometric hardware unavailable. Please unlock with your PIN."
    override val fingerprintVerified: String = "Fingerprint Verified"
    override val fingerprintNotRecognized: String = "Fingerprint not recognized. Try again."
    override val biometricErrorFmt: String = "Biometric error: %s. Please use PIN."
    override val biometricNotSupportedVersion: String = "Biometric authentication not supported on this Android version. Use PIN."
    override val importCancelledRemainingUntouched: String = "Import cancelled. Remaining files untouched."
    override val systemPermissionDeclined: String = "System permission declined — original file kept untouched."
    override val couldNotRequestDeletePermFmt: String = "\"%s\": Could not request delete permission."
    override val keptOriginalOnlyFmt: String = "\"%s\": Kept original only."
    override val cancelledOriginalKeptFmt: String = "\"%s\": Cancelled — original kept untouched."
    override val importedXofYCouldNotFmt: String = "Imported %d of %d file(s).\n\nCould not import:"
    override val importFailedHeader: String = "Import failed:"
    override val encryptedCopiesSavedFmt: String = "%d encrypted copies saved in Private Vault"
    override val filesEncryptedHiddenFmt: String = "%d files encrypted & hidden from all apps"
    override val failedDecryptFile: String = "Failed to decrypt file cleanly"
    override val restoreSubtitle: String = "Select a destination folder. File size and integrity are verified before removing from Private Vault."
    override val visibleInGalleryMusic: String = "Visible immediately in Gallery & Music apps"
    override val easyAccessFilesDownloads: String = "Easy access in Files & Download Manager"
    override val chooseCustomFolder: String = "Choose Custom Folder..."
    override val pickAnyInternalSd: String = "Pick any internal or SD card directory"
    override val restoreFailedPreservedFmt: String = "%s\n\nYour original encrypted file in Private Vault was safely preserved."
    override val originalCopyNotRemovedBodyFmt: String = "\"%s\" was encrypted and verified safely, but Android did not allow removing the original file from this source.\n\n%s\n\nKeep the encrypted copy in Private Vault, or cancel and remove the duplicate?"
    override val importToVaultSubtitle: String = "Select one or multiple files to encrypt with AES-256"
    override val galleryVideosSubtitle: String = "Recorded videos and gallery media"
    override val audioLibrarySubtitle: String = "MP3, WAV, M4A, AAC and recordings"
    override val downloadsFilesSubtitle: String = "Downloads, SD Card, WhatsApp, Movies"
    override val playingEncryptedVaultAudioFmt: String = "Playing Encrypted Vault Audio • %s"
    override val restoredItemDetailsFmt: String = "Restored %s (%s) to %s"
    override val videoPickerLabel: String = "Video"
    override val audioPickerLabel: String = "Audio"
    override val filePickerLabel: String = "File"
    override val folderPickerLabel: String = "Folder"
    override val brightnessPctFmt: String = "Brightness %d%%"
    override val volumePctFmt: String = "Volume %d%%"
    override val rewindSecFmt: String = "Rewind %ds"
    override val forwardSecFmt: String = "Forward %ds"
    override val speed2x: String = "2x Speed"
    override val voiceRecognitionIssue: String = "Voice recognition issue"
    override val listeningMicrophone: String = "Listening microphone"

    override val musicPlaybackChannelName: String = "Mix Video Music Playback"
    override val musicPlaybackChannelDesc: String = "Background music playback controls and album art notifications"
    override val share: String = "Share"
    override val shareVia: String = "Share via"
    override val unableToShareFile: String = "Unable to share this media file."
    override val cannotSharePrivateFile: String = "Private Vault files cannot be shared directly. Unlock it from Private Vault first."
    override val audioInformation: String = "Audio Information"
    override val infoArtist: String = "Artist"
    override val infoAlbum: String = "Album"
}

fun getAppStrings(language: String): AppStrings {
    return when (language) {
        "Español" -> SpanishStrings
        "Français" -> FrenchStrings
        "Deutsch" -> GermanStrings
        "日本語" -> JapaneseStrings
        "Hindi" -> HindiStrings
        else -> EnglishStrings
    }
}

val LocalAppStrings = compositionLocalOf<AppStrings> { EnglishStrings }
