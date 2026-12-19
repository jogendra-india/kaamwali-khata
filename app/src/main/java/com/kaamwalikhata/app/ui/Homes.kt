package com.kaamwalikhata.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.HouseholdEntity
import com.kaamwalikhata.app.data.Snapshot
import kotlinx.coroutines.launch

/** A home's name, or "Home 2" when it has none. */
@Composable
fun homeName(snap: Snapshot, h: HouseholdEntity): String =
    h.name ?: stringResource(R.string.home_n, snap.homes.indexOfFirst { it.id == h.id } + 1)

/** One chip per home; a tap shows that home everywhere (Today, Month, reminders, widget). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeChips(snap: Snapshot, modifier: Modifier = Modifier) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        snap.homes.forEach { h ->
            FilterChip(
                selected = h.id == snap.household?.id,
                onClick = { scope.launch { c.repo.showHousehold(h.id) } },
                label = { Text(homeName(snap, h), maxLines = 1) },
            )
        }
    }
}

/** Settings section: switch homes, add one (US-20), or remove an empty one. */
@Composable
fun HomesSection(snap: Snapshot) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    val active = snap.household
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.homes_title))
        if (snap.homes.size >= 2) {
            HomeChips(snap)
            Text(stringResource(R.string.homes_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.homes_add))
        }
        if (active != null && snap.homes.size >= 2 && snap.all.isEmpty()) {
            TextButton(onClick = { scope.launch { c.repo.removeHousehold(active.id) } }) {
                Text(stringResource(R.string.homes_remove, homeName(snap, active)))
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.homes_add)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.homes_add_body))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text(stringResource(R.string.homes_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    adding = false
                    scope.launch { c.repo.addHousehold(name) }
                }) { Text(stringResource(R.string.homes_add_button)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
