package sk.routinemaker.ui.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import sk.routinemaker.R

@Composable
fun PlacesScreen(
    onEditPlace: (placeId: Long) -> Unit,
    onAddPlace: () -> Unit,
    viewModel: PlacesViewModel = viewModel(factory = PlacesViewModel.Factory),
) {
    val places by viewModel.places.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        if (places.isEmpty()) {
            Text(
                text = stringResource(R.string.places_empty),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(places, key = { it.first.place.id }) { (item, summary) ->
                    ListItem(
                        headlineContent = { Text(item.place.name) },
                        supportingContent = { Text(summary) },
                        modifier = Modifier.clickable { onEditPlace(item.place.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
        FloatingActionButton(
            onClick = onAddPlace,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.places_add))
        }
    }
}
