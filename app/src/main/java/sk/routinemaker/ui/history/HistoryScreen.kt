package sk.routinemaker.ui.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import sk.routinemaker.R
import sk.routinemaker.RoutineMakerApp
import sk.routinemaker.data.db.VisitWithPlace
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// SPEC: slovenčina a 24-hodinový čas bez ohľadu na jazyk telefónu.
private val SLOVAK: Locale = Locale.forLanguageTag("sk-SK")
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm", SLOVAK)
private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d. MMMM yyyy", SLOVAK)

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory),
) {
    val days by viewModel.days.collectAsStateWithLifecycle()
    val zone = (LocalContext.current.applicationContext as RoutineMakerApp).container.clock.zone

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (days.isEmpty()) {
            item {
                Box(modifier = Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.history_empty),
                        modifier = Modifier.padding(32.dp),
                    )
                }
            }
        }
        days.forEach { (date, visits) ->
            item(key = "day-$date") {
                Text(
                    text = date.format(dateFormatter),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
                )
            }
            items(visits, key = { it.visit.id }) { item ->
                VisitRow(item, zone)
                HorizontalDivider()
            }
        }
        item {
            TextButton(
                onClick = viewModel::loadOlder,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
            ) {
                Text(stringResource(R.string.history_load_older))
            }
        }
    }
}

@Composable
private fun VisitRow(item: VisitWithPlace, zone: ZoneId) {
    val entered = item.visit.enteredAt.atZone(zone).toLocalTime().format(timeFormatter)
    val exited = item.visit.exitedAt
    val text = if (exited == null) {
        stringResource(R.string.history_visit_ongoing, entered)
    } else {
        val minutes = Duration.between(item.visit.enteredAt, exited).toMinutes()
        stringResource(
            R.string.history_visit_closed,
            entered,
            exited.atZone(zone).toLocalTime().format(timeFormatter),
            stringResource(R.string.history_duration, minutes / 60, minutes % 60),
        )
    }
    ListItem(
        headlineContent = { Text(item.placeName) },
        supportingContent = { Text(text) },
    )
}
