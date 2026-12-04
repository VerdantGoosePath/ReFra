package com.dot.gallery.feature.viewer
import com.dot.gallery.domain.trash.TrashDialogAction

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import com.dot.gallery.core.ui.generated.resources.Res as UiRes
import com.dot.gallery.core.ui.generated.resources.viewer_enable_shuffle
import com.dot.gallery.core.ui.generated.resources.viewer_disable_shuffle
import com.dot.gallery.core.ui.generated.resources.viewer_enable_orientation
import com.dot.gallery.core.ui.generated.resources.viewer_disable_orientation
import org.jetbrains.compose.resources.stringResource
import com.dot.gallery.core.LocalEventHandler
import com.dot.gallery.core.setFollowTheme
import com.dot.gallery.core.ui.mediaview.ViewerActionPlacement
import com.dot.gallery.core.ui.mediaview.ViewerQuickAction
import com.dot.gallery.core.ui.mediaview.VisualSearchTarget
import com.dot.gallery.core.ui.mediaview.icon
import com.dot.gallery.core.ui.mediaview.rememberViewerActionBarConfig
import com.dot.gallery.core.ui.mediaview.tintIcon
import com.dot.gallery.core.ui.util.AppBottomSheetState
import com.dot.gallery.core.ui.util.rememberedDerivedState
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.domain.model.Media
import com.dot.gallery.domain.model.Vault
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.domain.util.canMakeActions
import com.dot.gallery.domain.util.isCloud
import com.dot.gallery.domain.util.isEncrypted
import com.dot.gallery.domain.util.isTrashed
import com.dot.gallery.domain.util.isVideo
import com.dot.gallery.domain.util.readUriOnly
import com.dot.gallery.ui.theme.isDarkTheme


/**
 * Pill row of quick actions under the viewer. Every app-side seam (trash/restore
 * dialogs, vault flows, share/edit/download intents) is a callback or slot —
 * capability inputs are resolved by the caller.
 */
@Composable
fun <T : Media> MediaViewQuickBottomBar(
    currentMedia: T?,
    enabled: Boolean,
    // Capability inputs resolved app-side (provider account settings, SDK gates).
    cloudReadOnly: Boolean = false,
    providerSupportsFavorite: Boolean = false,
    providerSupportsTrash: Boolean = false,
    platformSupportsFavorite: Boolean = false,
    // showDeleteButton keeps its call-site meaning: the source allows deletes at all.
    showDeleteButton: Boolean,
    isPrivateFolderItem: Boolean = false,
    // Vault flows; the buttons render only when these are non-null.
    restoreMedia: ((Vault, T, () -> Unit) -> Unit)? = null,
    deleteMedia: ((Vault, T, () -> Unit) -> Unit)? = null,
    currentVault: Vault? = null,
    isImageDark: Boolean = false,
    autoContrast: Boolean = false,
    // Visual-search slot: non-null target when the feature is enabled, resolved, and placed here.
    visualSearchTarget: VisualSearchTarget? = null,
    visualSearchTitle: String = "",
    onVisualSearch: (T) -> Unit = {},
    // Action seams — fired on the app side where handlers/intents live.
    isFavorite: Boolean = false,
    onToggleFavorite: (T, Boolean) -> Unit = { _, _ -> },
    onShare: (T) -> Unit = {},
    onCopyToClipboard: (T) -> Unit = {},
    onDownload: (T) -> Unit = {},
    onEdit: (T) -> Unit = {},
    onRename: (T, String) -> Unit = { _, _ -> },
    onOpenAs: (T) -> Unit = {},
    // Platform trash support (SdkCompat on Android) and cloud provider trash support.
    trashSupported: Boolean = false,
    cloudSupportsTrash: Boolean = false,
    // Confirmation dialogs rendered by the app (TrashDialog / SAF private-folder delete).
    trashDialog: @Composable (state: AppBottomSheetState, action: TrashDialogAction) -> Unit =
        { _, _ -> },
    privateFolderDeleteDialog: @Composable (state: AppBottomSheetState) -> Unit = {},
    // The whole trashed-state action cluster (restore + delete-forever buttons and their
    // dialogs) is app-side: it needs the media handler, distributor and activity results.
    trashedActions: @Composable (media: T, followTheme: Boolean) -> Unit = { _, _ -> },
    // Which chrome this instance feeds. BOTTOM is the quick-actions pill and reports the
    // computed follow-theme to the event handler; the TOP_* placements render the single
    // configured slot action inside the app bar and borrow its follow-theme instead.
    placement: ViewerActionPlacement = ViewerActionPlacement.BOTTOM,
    // Cast slot: the app-side CastButton, rendered when CAST is the configured action.
    castButton: (@Composable (followTheme: Boolean) -> Unit)? = null,
    // Rotate slot: null when rotation does not apply to the current item, which hides the action.
    onRotate: (() -> Unit)? = null,
    followThemeOverride: Boolean? = null,
    shuffleActive: Boolean = false,
    orientationGroupingActive: Boolean = false,
    orientationReady: Boolean = true,
    onToggleShuffle: (() -> Unit)? = null,
    onToggleOrientation: (() -> Unit)? = null,
) {
    val visualPolicy = LocalMediaViewerVisualPolicy.current
    val isVideo by rememberedDerivedState(currentMedia) {
        currentMedia?.isVideo ?: false
    }
    val isDarkTheme = isDarkTheme()
    val computedFollowTheme = remember(visualPolicy, isVideo, isDarkTheme, autoContrast, isImageDark) {
        if (autoContrast) !isImageDark
        else !visualPolicy.usesDarkBackground(isDarkTheme) && !isVideo
    }
    val followTheme = followThemeOverride ?: computedFollowTheme
    val contentColor by animateColorAsState(
        targetValue = when {
            autoContrast -> if (isImageDark) Color.White else Color.Black
            followTheme -> MaterialTheme.colorScheme.onSurface
            else -> Color.White
        },
        // "Animate media items" off — chrome colour shifts snap.
        animationSpec = if (visualPolicy.animationsEnabled) spring() else snap(),
        label = "BottomBarContentColor"
    )
    val eventHandler = LocalEventHandler.current
    // Only the bottom pill owns the reported follow-theme; top-bar slots borrow the
    // app bar's value through followThemeOverride and must not fight over it.
    if (placement == ViewerActionPlacement.BOTTOM) {
        LaunchedEffect(followTheme) {
            eventHandler.setFollowTheme(followTheme)
        }
    }
    // User-arranged quick actions; each one is still gated by the item's capabilities.
    val actionBarConfig by rememberViewerActionBarConfig()
    val quickActions = remember(actionBarConfig, placement) {
        actionBarConfig.sanitized().actionsFor(placement)
    }
    val trashEnabled by rememberPreference(SettingsKeys.trashEnabled)
    CompositionLocalProvider(LocalContentColor provides contentColor) {
    if (currentMedia != null) {
        val capabilities = currentMedia.viewerActionCapabilities(
            cloudReadOnly = cloudReadOnly,
            providerSupportsFavorite = providerSupportsFavorite,
            providerSupportsTrash = providerSupportsTrash,
            platformSupportsFavorite = platformSupportsFavorite,
            sourceAllowsDelete = showDeleteButton &&
                (currentMedia.canMakeActions || currentMedia.isCloud || isPrivateFolderItem ||
                    currentMedia.isEncrypted),
            vaultRestoreAvailable = currentVault != null && restoreMedia != null,
            vaultDeleteAvailable = currentVault != null && deleteMedia != null,
        )
        if (currentMedia.isTrashed) {
            // Order actions do not mutate media, so they also work for the trash viewer.
            quickActions.forEach { action ->
                when (action) {
                    ViewerQuickAction.TOGGLE_SHUFFLE -> if (onToggleShuffle != null) {
                        ViewerOrderButton(currentMedia, action, shuffleActive, enabled, followTheme, onToggleShuffle)
                    }
                    ViewerQuickAction.GROUP_ORIENTATION -> if (onToggleOrientation != null) {
                        ViewerOrderButton(currentMedia, action, orientationGroupingActive, enabled && orientationReady, followTheme, onToggleOrientation)
                    }
                    else -> Unit
                }
            }
            if (placement == ViewerActionPlacement.BOTTOM) {
                if (capabilities.trash) {
                    trashedActions(currentMedia, followTheme)
                }
            } else if (ViewerQuickAction.CAST in quickActions) {
                // Top slots never show the trashed cluster — cast stays available.
                castButton?.invoke(followTheme)
            }
        } else {
            quickActions.forEach { action ->
                key(action) {
                    when (action) {
                        ViewerQuickAction.TOGGLE_SHUFFLE -> if (onToggleShuffle != null) {
                            ViewerOrderButton(currentMedia, action, shuffleActive, enabled, followTheme, onToggleShuffle)
                        }
                        ViewerQuickAction.GROUP_ORIENTATION -> if (onToggleOrientation != null) {
                            ViewerOrderButton(currentMedia, action, orientationGroupingActive, enabled && orientationReady, followTheme, onToggleOrientation)
                        }
                        ViewerQuickAction.SHARE -> if (capabilities.share) {
                            ShareButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                onShare = onShare
                            )
                        }
                        ViewerQuickAction.VISUAL_SEARCH -> if (
                            capabilities.visualSearch && visualSearchTarget != null
                        ) {
                            VisualSearchButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                icon = visualSearchTarget.icon,
                                tintIcon = visualSearchTarget.tintIcon,
                                title = visualSearchTitle,
                                onItemClick = onVisualSearch,
                            )
                        }
                        ViewerQuickAction.CAST -> castButton?.invoke(followTheme)
                        ViewerQuickAction.ROTATE -> if (onRotate != null) {
                            RotateButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                onRotate = onRotate
                            )
                        }
                        ViewerQuickAction.COPY_TO_CLIPBOARD -> if (capabilities.copyToClipboard) {
                            CopyToClipboardButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                onCopyToClipboard = onCopyToClipboard
                            )
                        }
                        ViewerQuickAction.FAVORITE -> if (capabilities.favorite) {
                            FavoriteButton(
                                media = currentMedia,
                                isFavorite = isFavorite,
                                enabled = enabled,
                                followTheme = followTheme,
                                onToggleFavorite = onToggleFavorite
                            )
                        }
                        ViewerQuickAction.OPEN_AS -> if (
                            currentMedia.readUriOnly && capabilities.openExternally
                        ) {
                            OpenAsButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                onOpenAs = onOpenAs
                            )
                        }
                        ViewerQuickAction.RESTORE -> if (
                            capabilities.restoreFromVault && restoreMedia != null &&
                            currentVault != null
                        ) {
                            RestoreButton(
                                media = currentMedia,
                                currentVault = currentVault,
                                restoreMedia = restoreMedia,
                                followTheme = followTheme
                            )
                        }
                        ViewerQuickAction.DOWNLOAD -> if (capabilities.download) {
                            DownloadButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                onDownload = onDownload
                            )
                        }
                        ViewerQuickAction.RENAME -> if (capabilities.rename) {
                            RenameButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                onRename = onRename
                            )
                        }
                        ViewerQuickAction.EDIT -> if (capabilities.edit) {
                            EditButton(
                                media = currentMedia,
                                enabled = enabled,
                                followTheme = followTheme,
                                onEdit = onEdit
                            )
                        }
                        ViewerQuickAction.TRASH -> if (capabilities.trash) {
                            // Private-folder items are SAF documents; deleting them via a
                            // MediaStore request crashes. Route them through a
                            // SAF-only delete instead of the regular TrashButton.
                            if (isPrivateFolderItem) {
                                PrivateFolderDeleteButton(
                                    media = currentMedia,
                                    enabled = enabled,
                                    followTheme = followTheme,
                                    dialog = privateFolderDeleteDialog
                                )
                            } else {
                                TrashButton(
                                    media = currentMedia,
                                    enabled = enabled,
                                    followTheme = followTheme,
                                    trashEnabled = trashEnabled,
                                    trashSupported = trashSupported,
                                    cloudSupportsTrash = cloudSupportsTrash,
                                    dialog = trashDialog
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}


/** The active mode displays a struck-through icon: tapping it restores the ordinary order. */
@Composable
private fun <T : Media> ViewerOrderButton(
    media: T,
    action: ViewerQuickAction,
    active: Boolean,
    enabled: Boolean,
    followTheme: Boolean,
    onToggle: () -> Unit,
) {
    val title = stringResource(
        if (action == ViewerQuickAction.TOGGLE_SHUFFLE) {
            if (active) UiRes.string.viewer_disable_shuffle else UiRes.string.viewer_enable_shuffle
        } else {
            if (active) UiRes.string.viewer_disable_orientation else UiRes.string.viewer_enable_orientation
        }
    )
    val color = if (followTheme) LocalContentColor.current else Color.White
    MediaViewButton(
        currentMedia = media,
        imageVector = action.icon,
        title = title,
        enabled = enabled,
        followTheme = followTheme,
        iconModifier = if (active) Modifier.drawWithContent {
            drawContent()
            drawLine(
                color = color.copy(alpha = if (enabled) 1f else 0.5f),
                start = Offset(size.width * 0.12f, size.height * 0.12f),
                end = Offset(size.width * 0.88f, size.height * 0.88f),
                strokeWidth = size.width * 0.09f,
                cap = StrokeCap.Round,
            )
        } else Modifier,
        onItemClick = { onToggle() },
    )
}
