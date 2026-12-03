package com.geosnap.app.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.geosnap.app.core.model.Trip
import java.util.UUID

@Composable
fun TripPicker(trips: List<Trip>, active: String?, title: String, dismiss: () -> Unit, choose: (Trip?) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TextButton(onClick = { choose(null) }) { Text("Unfiled") }
            trips.forEach { trip ->
                TextButton(onClick = { choose(trip) }) { Text(if (trip.id == active) "✓ ${trip.title}" else trip.title) }
            }
            OutlinedTextField(name, { name = it.take(100) }, singleLine = true, label = { Text("New trip name") })
        }
    }, confirmButton = {
        TextButton(enabled = name.isNotBlank(), onClick = {
            choose(trips.find { it.title.equals(name.trim(), ignoreCase = true) } ?: Trip(UUID.randomUUID().toString(), name.trim()))
        }) { Text("Use trip") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
