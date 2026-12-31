package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.LocalAppFontFamily
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusFavorite
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D

/**
 * Clean circular checkbox badge rendered in multi-select mode without distorting list geometry.
 */
@Composable
fun SelectionCheckBadge(
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (isSelected) theme.primary else Color.White.copy(alpha = 0.85f))
            .border(
                width = 2.dp,
                color = if (isSelected) theme.primary else theme.border,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

/**
 * Contextual top selection header showing Cancel, Selected count badge, and Select All / Clear All.
 */
@Composable
fun MultiSelectTopBar(
    selectedCount: Int,
    totalCount: Int,
    onCancel: () -> Unit,
    onToggleSelectAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val allSelected = totalCount > 0 && selectedCount >= totalCount

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (theme.isDark) theme.surface else Color(0xFFF0F7FF))
            .border(width = 0.5.dp, color = theme.border)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("multi_select_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .press3D(style = Press3DStyle.ICON)
                    .testTag("multi_select_cancel_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = strings.cancelSelection,
                    tint = theme.textPrimary
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.primary.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = strings.formatSelectedCount(selectedCount),
                    color = theme.primary,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.testTag("multi_select_count_text")
                )
            }
        }

        TextButton(
            onClick = onToggleSelectAll,
            modifier = Modifier
                .press3D(style = Press3DStyle.BUTTON)
                .testTag("multi_select_all_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (allSelected) strings.deselectAll else strings.selectAll,
                color = theme.primary,
                fontFamily = LocalAppFontFamily.current,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/**
 * Bulk actions toolbar displayed when 1 or more items are selected.
 */
@Composable
fun MultiSelectBottomActionBar(
    selectedCount: Int,
    onDelete: () -> Unit,
    onFavorite: () -> Unit,
    onShare: (() -> Unit)? = null,
    onMoveToPrivate: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current
    val enabled = selectedCount > 0

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .panel3DEnter()
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = Color(0x1F0F1B2D),
                spotColor = Color(0x2400A2FF)
            )
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, theme.border, RoundedCornerShape(20.dp))
            .testTag("multi_select_action_bar"),
        color = if (theme.isDark) theme.cardElevated else Color.White,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BulkActionItem(
                icon = Icons.Outlined.FavoriteBorder,
                label = strings.favorite,
                tint = StatusFavorite,
                enabled = enabled,
                onClick = onFavorite,
                tag = "bulk_action_favorite",
                modifier = Modifier.weight(1f)
            )

            if (onShare != null) {
                BulkActionItem(
                    icon = Icons.Outlined.Share,
                    label = strings.share,
                    tint = theme.primary,
                    enabled = enabled,
                    onClick = onShare,
                    tag = "bulk_action_share",
                    modifier = Modifier.weight(1f)
                )
            }

            if (onMoveToPrivate != null) {
                BulkActionItem(
                    icon = Icons.Outlined.Lock,
                    label = strings.privateFolderAction,
                    tint = theme.primary,
                    enabled = enabled,
                    onClick = onMoveToPrivate,
                    tag = "bulk_action_private",
                    modifier = Modifier.weight(1f)
                )
            }

            if (onRestore != null) {
                BulkActionItem(
                    icon = Icons.Filled.LockOpen,
                    label = strings.restore,
                    tint = theme.primary,
                    enabled = enabled,
                    onClick = onRestore,
                    tag = "bulk_action_restore",
                    modifier = Modifier.weight(1f)
                )
            }

            BulkActionItem(
                icon = Icons.Outlined.Delete,
                label = strings.delete,
                tint = StatusDanger,
                enabled = enabled,
                onClick = onDelete,
                tag = "bulk_action_delete",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BulkActionItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val effectiveTint = if (enabled) tint else tint.copy(alpha = 0.35f)
    Column(
        modifier = modifier
            .press3D(style = Press3DStyle.BUTTON, enabled = enabled)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = effectiveTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = effectiveTint,
            fontFamily = LocalAppFontFamily.current,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun BulkOperationProgressDialog(
    title: String,
    currentIndex: Int,
    totalCount: Int,
    currentFileName: String,
    progressFraction: Float? = null,
    detailText: String? = null,
    cancelLabel: String? = null,
    onCancel: (() -> Unit)? = null
) {
    val theme = LocalThemeColors.current
    val strings = LocalAppStrings.current

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .panel3DEnter()
                .clip(RoundedCornerShape(22.dp))
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, RoundedCornerShape(22.dp))
                .padding(22.dp)
                .testTag("bulk_progress_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = theme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                color = theme.textPrimary,
                fontFamily = LocalAppFontFamily.current,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (totalCount > 1) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.formatFileXofY(currentIndex.coerceAtLeast(1), totalCount),
                    color = theme.primary,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (currentFileName.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = currentFileName,
                    color = theme.textSecondary,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            if (progressFraction != null) {
                LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = theme.primary,
                    trackColor = theme.tonalSurface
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
            if (!detailText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = detailText,
                    color = theme.textMuted,
                    fontFamily = LocalAppFontFamily.current,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center
                )
            }
            if (onCancel != null) {
                Spacer(modifier = Modifier.height(10.dp))
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .press3D(style = Press3DStyle.BUTTON)
                        .testTag("bulk_progress_cancel_button")
                ) {
                    Text(
                        text = cancelLabel ?: strings.cancel,
                        color = StatusDanger,
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
