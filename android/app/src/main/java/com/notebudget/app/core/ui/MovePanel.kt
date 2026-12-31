package com.notebudget.app.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.notebudget.app.R
import com.notebudget.app.core.ui.tip.Icon
import com.notebudget.app.core.ui.tip.IconButton
import com.notebudget.app.core.ui.tip.stringResource

/**
 * The move panel of a card or a row (D374, moved to the leading edge by D375): its first row — an arrow
 * to the very start, the drag grip, an arrow to the very end — standing at the start of the card, not in
 * its centre. The arrows throw the item to the edge of its list in one
 * tap, no dragging needed; [grip] is the drag modifier of the surface for the handle between them.
 * [enabled] is false where the order is not manual or there is nothing to move: the whole panel stays
 * visible but grey and still. [canUp] / [canDown] grey the single arrow whose edge the item already
 * sits on. [horizontal] swaps the arrows for the first / last ones of a row that runs sideways.
 * [helpTopic] is the section of the help a pressed hint opens (D332); `null` — the section of the
 * screen around. [itemLabel] adds the item's name to what the grip announces, so a screen reader
 * knows which card it takes.
 */
@Composable
fun MovePanel(
    enabled: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    horizontal: Boolean = false,
    grip: Modifier,
    onThrowTop: () -> Unit,
    onThrowBottom: () -> Unit,
    modifier: Modifier = Modifier,
    helpTopic: String? = null,
    itemLabel: String? = null,
) {
    val topText = stringResource(R.string.move_top)
    val bottomText = stringResource(R.string.move_bottom)
    val dragText = stringResource(R.string.cd_drag_handle) + (itemLabel?.let { " $it" } ?: "")
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onThrowTop, enabled = enabled && canUp, modifier = Modifier.size(36.dp), helpTopic = helpTopic) {
            Icon(
                if (horizontal) AppIcons.FirstPage else AppIcons.VerticalAlignTop,
                contentDescription = topText,
                modifier = Modifier.size(20.dp),
            )
        }
        Box(
            Modifier
                .size(36.dp)
                .then(if (enabled) grip else Modifier)
                // The handle is announced only while it can be taken: a greyed panel does not pretend to drag.
                .then(if (enabled) Modifier.semantics { contentDescription = dragText } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            MoveHandleIcon(
                tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                else IconButtonDefaults.iconButtonColors().disabledContentColor,
            )
        }
        IconButton(onClick = onThrowBottom, enabled = enabled && canDown, modifier = Modifier.size(36.dp), helpTopic = helpTopic) {
            Icon(
                if (horizontal) AppIcons.LastPage else AppIcons.VerticalAlignBottom,
                contentDescription = bottomText,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
