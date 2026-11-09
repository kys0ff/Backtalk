package off.kys.backtalk.presentation.screen.viewmode.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.plugin.model.Marker

/**
 * The state chips of a document row. A plugin asks for a state by name and this decides whether the
 * message is actually in it, reading the same columns the chat bubble reads — so a script can highlight
 * a pinned post, but can never claim a pin that isn't there.
 */
internal fun Marker.isRealFor(message: MessageEntity): Boolean = when (this) {
    Marker.PINNED -> message.isPinned
    Marker.REMINDER -> message.isReminder
    Marker.EDITED -> message.editedText != null
    Marker.SCHEDULED -> message.scheduledTimestamp != null
}

@Composable
internal fun MarkerRow(markers: List<Marker>, message: MessageEntity?, contentColor: Color) {
    if (markers.isEmpty() || message == null) return
    val shown = markers.filter { it.isRealFor(message) }
    if (shown.isEmpty()) return

    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        shown.forEach { MarkerTag(it, contentColor) }
    }
}

@Composable
private fun MarkerTag(marker: Marker, contentColor: Color) {
    Surface(
        color = contentColor.copy(alpha = 0.15f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(markerIcon(marker)),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = contentColor
            )
            Text(
                text = stringResource(markerLabel(marker)),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

private fun markerIcon(marker: Marker) = when (marker) {
    Marker.PINNED -> R.drawable.round_push_pin_24
    Marker.REMINDER -> R.drawable.round_access_alarm_24
    Marker.EDITED -> R.drawable.round_edit_24
    Marker.SCHEDULED -> R.drawable.round_calendar_clock_24
}

@StringRes
private fun markerLabel(marker: Marker) = when (marker) {
    Marker.PINNED -> R.string.chat_pinned_tag
    Marker.REMINDER -> R.string.chat_reminder_tag
    Marker.EDITED -> R.string.chat_status_edited
    Marker.SCHEDULED -> R.string.chat_scheduled_tag
}
