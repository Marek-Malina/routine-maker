package sk.routinemaker.ui.components

import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import sk.routinemaker.R
import sk.routinemaker.domain.DayStatus

/** R8: textový štítok stavu pravidla v daný deň. */
@Composable
fun StatusChip(status: DayStatus, modifier: Modifier = Modifier) {
    val label = when (status) {
        DayStatus.FULFILLED -> R.string.status_fulfilled
        DayStatus.PENDING -> R.string.status_pending
        DayStatus.MISSED -> R.string.status_missed
        DayStatus.NOT_SCHEDULED -> R.string.status_not_scheduled
    }
    AssistChip(onClick = {}, label = { Text(stringResource(label)) }, modifier = modifier)
}
