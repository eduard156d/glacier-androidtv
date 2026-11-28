package io.github.glacier_jellyfin.androidtv.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import io.github.glacier_jellyfin.androidtv.R
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderMedia
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierIcons
import io.github.glacier_jellyfin.androidtv.core.designsystem.OptionRow
import io.github.glacier_jellyfin.androidtv.core.designsystem.OptionsPanelScope

/** The options of [item]'s card; [confirmDelete] is the question before deleting it. */
data class MediaOptions(
    val item: FolderMedia,
    val confirmDelete: Boolean = false,
    val previewPositionMs: Long? = null,
)

internal enum class MediaAction { OpenPhoto, PlayInPlayer, Slideshow, Details, Delete }

/** The same action order in the folder and viewer. Only a photo card still needs to open the viewer. */
internal fun mediaActions(item: FolderMedia, inViewer: Boolean = false): List<MediaAction> = buildList {
    if (item is FolderMedia.Video) {
        add(MediaAction.PlayInPlayer)
    } else if (!inViewer) {
        add(MediaAction.OpenPhoto)
    }
    add(MediaAction.Slideshow)
    add(MediaAction.Details)
    if (item.canDelete) add(MediaAction.Delete)
}

@Composable
internal fun OptionsPanelScope.MediaOptionRows(
    item: FolderMedia,
    first: FocusRequester,
    inViewer: Boolean = false,
    onAction: (MediaAction) -> Unit,
) {
    mediaActions(item, inViewer).forEachIndexed { index, action ->
        val (title, description, icon) = when (action) {
            MediaAction.OpenPhoto -> Triple(R.string.photo_open, R.string.photo_open_desc, GlacierIcons.Maximize)

            MediaAction.PlayInPlayer ->
                Triple(R.string.photo_play_in_player, R.string.photo_play_desc, GlacierIcons.Play)

            MediaAction.Slideshow ->
                Triple(R.string.photo_slideshow_start_here, R.string.photo_slideshow_desc, GlacierIcons.Play)

            MediaAction.Details -> Triple(R.string.photo_hint_details, R.string.photo_details_desc, GlacierIcons.Info)

            MediaAction.Delete -> Triple(
                R.string.photo_delete,
                if (item is FolderMedia.Video) R.string.video_delete_desc else R.string.photo_delete_desc,
                GlacierIcons.Trash,
            )
        }
        OptionRow(
            stringResource(title),
            stringResource(description),
            { onAction(action) },
            if (index == 0) Modifier.focusRequester(first) else Modifier,
            icon,
        )
    }
}
