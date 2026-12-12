package sk.routinemaker.ui.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import sk.routinemaker.R
import sk.routinemaker.data.db.ScheduleType
import sk.routinemaker.data.repository.TodayItem
import sk.routinemaker.domain.DayStatus
import sk.routinemaker.domain.PlaceWeek
import sk.routinemaker.domain.RuleFormatter
import sk.routinemaker.domain.WeekSummary
import sk.routinemaker.ui.components.PermissionBanner
import sk.routinemaker.ui.components.StatusChip
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun OverviewScreen(
    onEditPlace: (placeId: Long) -> Unit = {},
    viewModel: OverviewViewModel = viewModel(factory = OverviewViewModel.Factory),
) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val week by viewModel.week.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }

    // K6.3-a: po návrate z nastavení sa stav povolení načíta znova.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }

    Column(modifier = Modifier.fillMaxSize()) {
        PermissionBanner(permissions, modifier = Modifier.padding(16.dp))
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(stringResource(R.string.overview_tab_today)) },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(stringResource(R.string.overview_tab_week)) },
            )
        }
        if (tab == 0) {
            TodayTab(today, onEditPlace)
        } else {
            WeekTab(
                week = week,
                onPrevious = viewModel::previousWeek,
                onNext = viewModel::nextWeek,
            )
        }
    }
}

@Composable
private fun TodayTab(items: List<TodayItem>, onEditPlace: (Long) -> Unit) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.overview_today_empty),
                modifier = Modifier.padding(32.dp),
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.place.id }) { item ->
            Card(modifier = Modifier.fillMaxWidth().clickable { onEditPlace(item.place.id) }) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.place.name, style = MaterialTheme.typography.titleMedium)
                        Text(RuleFormatter.summary(item.rule), style = MaterialTheme.typography.bodyMedium)
                        if (item.rule.scheduleType == ScheduleType.WEEKLY_COUNT) {
                            Text(
                                text = stringResource(
                                    R.string.overview_progress,
                                    item.qualifiedDaysThisWeek,
                                    item.rule.timesPerWeek ?: 0,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (item.isInside) {
                            Text(
                                text = stringResource(R.string.overview_inside),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    StatusChip(item.evaluation.status)
                }
            }
        }
    }
}

@Composable
private fun WeekTab(week: WeekSummary, onPrevious: () -> Unit, onNext: () -> Unit) {
    // SPEC: slovenský formát dátumu bez ohľadu na jazyk telefónu.
    val formatter = DateTimeFormatter.ofPattern("d. M. yyyy", Locale.forLanguageTag("sk-SK"))
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.overview_week_previous),
                )
            }
            Text(
                text = stringResource(
                    R.string.overview_week_range,
                    week.weekStart.format(formatter),
                    week.weekStart.plusDays(6).format(formatter),
                ),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            IconButton(onClick = onNext) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.overview_week_next),
                )
            }
        }
        Text(
            text = week.totalPercent?.let { stringResource(R.string.overview_week_total, it) }
                ?: stringResource(R.string.overview_week_total_none),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(week.places, key = { it.placeId }) { PlaceWeekRow(it) }
        }
    }
}

@Composable
private fun PlaceWeekRow(place: PlaceWeek) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    place.placeName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = place.percent?.let { stringResource(R.string.overview_week_total, it) }
                        ?: stringResource(R.string.overview_week_total_none),
                )
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val labels = listOf(
                    R.string.day_short_mon, R.string.day_short_tue, R.string.day_short_wed,
                    R.string.day_short_thu, R.string.day_short_fri, R.string.day_short_sat,
                    R.string.day_short_sun,
                )
                place.days.entries.forEachIndexed { index, (_, status) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(labels[index]), style = MaterialTheme.typography.labelSmall)
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(16.dp)
                                .background(dotColor(status), CircleShape),
                        )
                    }
                }
            }
            if (place.required > 0) {
                Text(
                    text = stringResource(R.string.overview_progress, place.fulfilled, place.required),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun dotColor(status: DayStatus): Color = when (status) {
    DayStatus.FULFILLED -> Color(0xFF2E7D32)
    DayStatus.MISSED -> MaterialTheme.colorScheme.error
    DayStatus.PENDING -> MaterialTheme.colorScheme.outline
    DayStatus.NOT_SCHEDULED -> MaterialTheme.colorScheme.surfaceVariant
}
