package app.mydog.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mydog.MyDogApp
import app.mydog.domain.BreedInfo
import app.mydog.domain.WeatherAdvice
import app.mydog.model.CurrentWeather
import app.mydog.model.Dog
import app.mydog.model.WeatherCodes
import app.mydog.model.WeatherPlace
import app.mydog.network.PlaceResult
import app.mydog.ui.theme.Ink
import app.mydog.ui.theme.Muted
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext

/** Het weer nu met wandeladvies voor de hond. Zonder plaats vraagt de kaart om er een te kiezen. */
@Composable
fun WeatherCard(
  place: WeatherPlace?,
  weather: CurrentWeather?,
  dog: Dog?,
  breed: BreedInfo?,
  onPickPlace: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

  if (place == null) {
    Card(modifier.fillMaxWidth().clickable(onClick = onPickPlace), colors = colors, shape = MaterialTheme.shapes.large) {
      Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🌤️", fontSize = 30.sp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
          Text("Stel je plaats in voor het weer", style = MaterialTheme.typography.titleMedium, color = Ink)
          Text("Met wandeladvies voor je hond", style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        Text("›", fontSize = 22.sp, color = Muted)
      }
    }
    return
  }

  if (weather == null) {
    Card(modifier.fillMaxWidth(), colors = colors, shape = MaterialTheme.shapes.large) {
      Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("Weer in ${place.name} ophalen…", color = Muted, modifier = Modifier.padding(start = 12.dp))
      }
    }
    return
  }

  val lines = WeatherAdvice.lines(weather, dog, breed)
  Card(
    modifier.fillMaxWidth().clickable { expanded = !expanded },
    colors = colors,
    shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(WeatherCodes.emoji(weather.code), fontSize = 38.sp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
          Text(
            "${weather.tempC.roundToInt()}° · ${WeatherCodes.text(weather.code)}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
          )
          Text(
            "${place.name} · voelt als ${weather.apparentC.roundToInt()}°",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
          )
        }
        Text(if (expanded) "⌃" else "⌄", fontSize = 18.sp, color = Muted)
      }
      (if (expanded) lines else lines.take(1)).forEach { line ->
        Text(line, style = MaterialTheme.typography.bodyMedium, color = Ink)
      }
    }
  }
}

/** Zoek een plaats voor het weer. */
@Composable
fun PlacePickerDialog(onPick: (WeatherPlace) -> Unit, onDismiss: () -> Unit) {
  val api = (LocalContext.current.applicationContext as MyDogApp).weatherApi
  var query by remember { mutableStateOf("") }
  var results by remember { mutableStateOf(emptyList<PlaceResult>()) }
  var searching by remember { mutableStateOf(false) }
  var failed by remember { mutableStateOf(false) }
  val text = query.trim()

  LaunchedEffect(text) {
    failed = false
    if (text.length < 2) {
      results = emptyList()
      return@LaunchedEffect
    }
    delay(350)
    searching = true
    try {
      results = api.search(text)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      results = emptyList()
      failed = true
    }
    searching = false
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Plaats voor het weer") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          query,
          { query = it },
          label = { Text("Zoek je plaats") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        if (failed) Text("Zoeken lukte niet. Controleer je verbinding.", color = Muted)
        if (results.isEmpty() && !searching && !failed && text.length >= 2) {
          Text("Geen plaats gevonden.", color = Muted)
        }
        LazyColumn {
          items(results, key = { "${it.latitude},${it.longitude}" }) { result ->
            Column(Modifier.fillMaxWidth().clickable { onPick(result.place) }.padding(vertical = 10.dp)) {
              Text(result.name, color = Ink)
              if (result.subtitle.isNotEmpty()) {
                Text(result.subtitle, style = MaterialTheme.typography.labelMedium, color = Muted)
              }
            }
            HorizontalDivider()
          }
        }
      }
    },
    confirmButton = { TextButton(onDismiss) { Text("Sluiten") } },
  )
}
