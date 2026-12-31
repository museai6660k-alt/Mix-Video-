package com.example.ui.components

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.VideoItem
import com.example.security.PrivateVaultManager
import com.example.security.PublicDeleteOutcome
import com.example.security.VaultImportResult
import com.example.util.MediaShareHelper
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusFavorite
import com.example.ui.theme.StatusHdr
import com.example.ui.theme.appFontFamilyFor
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import kotlinx.coroutines.launch

private val VideoThumbShape = RoundedCornerShape(12.dp)

@Composable
fun VideoCard(
    video: VideoItem,
    isGrid: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onLockSuccess: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (isGrid) {
        VideoGridCard(
            video = video,
            isFavorite = isFavorite,
            onClick = onClick,
            onToggleFavorite = onToggleFavorite,
            onDelete = onDelete,
            onRename = onRename,
            onLockSuccess = onLockSuccess,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            onLongClick = onLongClick,
            modifier = modifier
        )
    } else {
        VideoListCard(
            video = video,
            isFavorite = isFavorite,
            onClick = onClick,
            onToggleFavorite = onToggleFavorite,
            onDelete = onDelete,
            onRename = onRename,
            onLockSuccess = onLockSuccess,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            onLongClick = onLongClick,
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoGridCard(
    video: VideoItem,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onLockSuccess: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showInfoDialog by remember { mutableStateOf(false) }
    var triggerVaultLock by remember { mutableStateOf(false) }

    if (triggerVaultLock) {
        VideoVaultLockHost(
            video = video,
            onLockSuccess = onLockSuccess,
            onFinished = { triggerVaultLock = false }
        )
    }

    if (showInfoDialog) {
        VideoInformationDialog(
            video = video,
            onDismiss = { showInfoDialog = false }
        )
    }

    val theme = LocalThemeColors.current

    Column(
        modifier = modifier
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
            .padding(if (isSelected) 4.dp else 0.dp)
            .testTag("video_card_${video.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(VideoThumbShape)
                .background(if (theme.isDark) theme.surface else Color(0xFFF1F5F9))
        ) {
            VideoThumbnail(
                video = video,
                modifier = Modifier.fillMaxSize()
            )

            if (isSelectionMode) {
                SelectionCheckBadge(
                    isSelected = isSelected,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .testTag("video_select_badge_${video.id}")
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xC20B1220))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = video.formattedDuration,
                    color = Color.White,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Column(
            modifier = Modifier.padding(start = 2.dp, end = 0.dp, top = 8.dp, bottom = 6.dp)
        ) {
            Text(
                text = video.title,
                color = theme.textPrimary,
                fontFamily = appFontFamilyFor(video.title),
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
            )

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = video.resolution,
                        color = theme.primary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (video.isHdr) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "HDR",
                            color = StatusHdr,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    val metaText = remember(video.sizeBytes) {
                        video.formattedSize.replace(' ', '\u00A0')
                    }
                    Text(
                        text = metaText,
                        color = theme.textSecondary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isSelectionMode) {
                    VideoOverflowMenu(
                        video = video,
                        isFavorite = isFavorite,
                        onToggleFavorite = onToggleFavorite,
                        onShowInfo = { showInfoDialog = true },
                        onRename = onRename,
                        onDelete = onDelete,
                        onLockSuccess = onLockSuccess,
                        lockAction = { triggerVaultLock = true }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoListCard(
    video: VideoItem,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onLockSuccess: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showInfoDialog by remember { mutableStateOf(false) }
    var triggerVaultLock by remember { mutableStateOf(false) }

    if (triggerVaultLock) {
        VideoVaultLockHost(
            video = video,
            onLockSuccess = onLockSuccess,
            onFinished = { triggerVaultLock = false }
        )
    }

    if (showInfoDialog) {
        VideoInformationDialog(
            video = video,
            onDismiss = { showInfoDialog = false }
        )
    }

    val theme = LocalThemeColors.current

    Row(
        modifier = modifier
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
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = if (isSelectionMode) 12.dp else 2.dp)
            .testTag("video_card_${video.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(68.dp)
                .clip(VideoThumbShape)
                .background(if (theme.isDark) theme.surface else Color(0xFFF1F5F9))
        ) {
            VideoThumbnail(
                video = video,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xC70B1220))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = video.formattedDuration,
                    color = Color.White,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = theme.textPrimary,
                fontFamily = appFontFamilyFor(video.title),
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = video.resolution,
                    color = theme.primary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )

                if (video.isHdr) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "HDR",
                        color = StatusHdr,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                val sizeLabel = remember(video.sizeBytes) { video.formattedSize.replace(' ', '\u00A0') }
                Text(
                    text = sizeLabel,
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

        if (isSelectionMode) {
            SelectionCheckBadge(
                isSelected = isSelected,
                modifier = Modifier.testTag("video_select_badge_${video.id}")
            )
        } else {
            VideoOverflowMenu(
                video = video,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onShowInfo = { showInfoDialog = true },
                onRename = onRename,
                onDelete = onDelete,
                onLockSuccess = onLockSuccess,
                lockAction = { triggerVaultLock = true }
            )
        }
    }
}

@Composable
private fun VideoVaultLockHost(
    video: VideoItem,
    onLockSuccess: (() -> Unit)?,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val strings = com.example.ui.language.LocalAppStrings.current
    val coroutineScope = rememberCoroutineScope()
    val vaultManager = remember(context) { PrivateVaultManager(context) }
    var pendingConsentUri by remember { mutableStateOf<Uri?>(null) }
    var pendingConsentPath by remember { mutableStateOf<String?>(null) }
    var pendingConsentItemId by remember { mutableStateOf<String?>(null) }
    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val uri = pendingConsentUri
        val path = pendingConsentPath
        val itemId = pendingConsentItemId
        pendingConsentUri = null
        pendingConsentPath = null
        pendingConsentItemId = null
        if (activityResult.resultCode == Activity.RESULT_OK && uri != null) {
            vaultManager.confirmPublicOriginalRemoved(uri, path, itemId)
            Toast.makeText(context, strings.encryptedHiddenFromApps, Toast.LENGTH_SHORT).show()
            onLockSuccess?.invoke()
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

    LaunchedEffect(video.id) {
        var awaitingConsent = false
        when (val result = vaultManager.lockAndHideMedia(video)) {
            is VaultImportResult.Success -> {
                when (val del = result.publicDeleteOutcome) {
                    is PublicDeleteOutcome.Deleted -> {
                        Toast.makeText(context, strings.encryptedHiddenFromApps, Toast.LENGTH_SHORT).show()
                        onLockSuccess?.invoke()
                    }
                    is PublicDeleteOutcome.PreservedAsCopy -> {
                        Toast.makeText(context, strings.encryptedCopySavedVault, Toast.LENGTH_SHORT).show()
                    }
                    is PublicDeleteOutcome.RequiresUserConsent -> {
                        pendingConsentUri = del.targetUri
                        pendingConsentPath = video.path
                        pendingConsentItemId = result.item.id
                        try {
                            deleteConsentLauncher.launch(
                                IntentSenderRequest.Builder(del.intentSender).build()
                            )
                            awaitingConsent = true
                        } catch (_: Exception) {
                            pendingConsentUri = null
                            pendingConsentPath = null
                            pendingConsentItemId = null
                            vaultManager.rollbackUnremovedImport(result.item.id)
                            Toast.makeText(
                                context,
                                strings.couldNotPromptDeleteOriginal,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    is PublicDeleteOutcome.Failed -> {
                        vaultManager.rollbackUnremovedImport(result.item.id)
                        Toast.makeText(
                            context,
                            "${strings.moveFailedTryAgain} (${del.reason})",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            is VaultImportResult.Cancelled -> {
                Toast.makeText(context, strings.lockCancelledCheckStorage, Toast.LENGTH_SHORT).show()
            }
            is VaultImportResult.Failure -> {
                Toast.makeText(context, strings.formatLockFailed(result.errorMessage), Toast.LENGTH_SHORT).show()
            }
        }
        if (!awaitingConsent) {
            onFinished()
        }
    }
}

@Composable
private fun VideoOverflowMenu(
    video: VideoItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onShowInfo: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onLockSuccess: (() -> Unit)?,
    lockAction: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalThemeColors.current
    val strings = com.example.ui.language.LocalAppStrings.current
    var showMenu by remember { mutableStateOf(false) }

    Box {
        // Unsized IconButton preserves full 48dp accessible touch target
        IconButton(
            onClick = { showMenu = true },
            modifier = Modifier
                .press3D(style = Press3DStyle.ICON)
                .testTag("video_menu_button_${video.id}")
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = strings.formatOptionsFor(video.title),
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
                .testTag("video_overflow_menu")
        ) {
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
                    showMenu = false
                    onToggleFavorite()
                },
                modifier = Modifier
                    .press3D(style = Press3DStyle.MENU_ITEM)
                    .testTag("video_menu_favorite")
            )

            DropdownMenuItem(
                text = {
                    Text(
                        strings.lockInPrivateVault,
                        color = theme.textPrimary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    showMenu = false
                    lockAction()
                },
                modifier = Modifier
                    .press3D(style = Press3DStyle.MENU_ITEM)
                    .testTag("video_menu_vault")
            )

            DropdownMenuItem(
                text = {
                    Text(
                        strings.information,
                        color = theme.textPrimary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Info,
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
                    .testTag("video_menu_info")
            )

            DropdownMenuItem(
                text = {
                    Text(
                        strings.share,
                        color = theme.textPrimary,
                        fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Share,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    showMenu = false
                    MediaShareHelper.shareVideo(context, video, strings)
                },
                modifier = Modifier
                    .press3D(style = Press3DStyle.MENU_ITEM)
                    .testTag("video_menu_share")
            )

            if (onRename != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            strings.rename,
                            color = theme.textPrimary,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Edit,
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
                        .testTag("video_menu_rename")
                )
            }

            if (onDelete != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            strings.delete,
                            color = StatusDanger,
                            fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = StatusDanger,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onDelete()
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.MENU_ITEM)
                        .testTag("video_menu_delete")
                )
            }
        }
    }
}

@Composable
private fun VideoPrivacyDialog(
    video: VideoItem,
    onDismiss: () -> Unit
) {
    val theme = LocalThemeColors.current
    val strings = com.example.ui.language.LocalAppStrings.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.PrivacyTip,
                    contentDescription = null,
                    tint = theme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.mediaPrivacyAndStorage,
                    color = theme.textPrimary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.formatFileLabel(video.title),
                    color = theme.textPrimary,
                    fontFamily = appFontFamilyFor(video.title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.mediaPrivacyBody,
                    color = theme.textSecondary,
                    fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.press3D(style = Press3DStyle.BUTTON)
            ) {
                Text(strings.gotIt, color = theme.primary, fontFamily = com.example.ui.theme.LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold)
            }
        },
        containerColor = theme.dialogBackground,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.panel3DEnter()
    )
}
