package app.mydog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mydog.domain.BreedCatalog
import app.mydog.domain.DailyFact
import app.mydog.domain.MealState
import app.mydog.domain.clock
import app.mydog.domain.toLocalDateTime
import app.mydog.model.AppState
import app.mydog.model.MealType
import app.mydog.model.Outcome
import app.mydog.ui.AppViewModel
import app.mydog.ui.components.DogScene
import app.mydog.ui.components.MealCard
import app.mydog.ui.components.NutritionCard
import app.mydog.ui.components.OutsideSheet
import app.mydog.ui.components.SectionTitle
import app.mydog.ui.components.PlacePickerDialog
import app.mydog.ui.components.StatusCard
import app.mydog.ui.components.WeatherCard
import app.mydog.ui.components.TipCard
import app.mydog.ui.theme.Apricot
import app.mydog.ui.theme.Forest
import app.mydog.ui.theme.Ink
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.StatusBad
import app.mydog.ui.theme.StatusHealthy
import app.mydog.ui.theme.StatusModerate
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class ActivityEntry(
  val id: String,
  val at: Long,
  val byName: String?,
  val icon: String,
  val tint: Color,
  val text: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
  viewModel: AppViewModel,
  state: AppState,
  modifier: Modifier,
  onOpenCheck: () -> Unit,
) {
  val today by viewModel.today.collectAsStateWithLifecycle()
  val syncing by viewModel.syncing.collectAsStateWithLifecycle()
  val syncError by viewModel.syncError.collectAsStateWithLifecycle()
  val weather by viewModel.weather.collectAsStateWithLifecycle()
  var askOutside by remember { mutableStateOf(false) }
  var pickPlace by remember { mutableStateOf(false) }
  val ui = today ?: return
  val dog = state.dog
  val dogName = dog?.name ?: "je hond"
  val zone = ZoneId.systemDefault()
  val now = LocalDate.now()
  val date = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("nl-BE")))
  val todayOutside =
    state.outside.filter { it.at.toLocalDateTime(zone).toLocalDate() == now }.sortedByDescending { it.at }
  val fact = DailyFact.item(now, dog?.let { BreedCatalog.find(it.breed) })
  val feed = activityFeed(state, now, zone)

  PullToRefreshBox(isRefreshing = syncing, onRefresh = { viewModel.sync() }, modifier = modifier) {
    LazyColumn(
      Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            date.replaceFirstChar { it.uppercase() },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
          if (state.cloud != null) {
            val ok = syncError == null
            val tint = if (ok) Forest else StatusBad
            Text(
              if (ok) "👥 ${maxOf(state.members.size, 1)} personen" else "⚠ Offline",
              color = tint,
              style = MaterialTheme.typography.labelLarge,
              modifier =
                Modifier.clip(CircleShape).background(tint.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
        Text("Hoi $dogName 👋", style = MaterialTheme.typography.headlineMedium)
      }
      item { DogScene(ui.mood) }
      item { Overview(ui, todayOutside) }
      item {
        WeatherCard(
          place = state.settings.weatherPlace,
          weather = weather,
          dog = dog,
          breed = dog?.let { BreedCatalog.find(it.breed) },
          onPickPlace = { pickPlace = true },
        )
      }
      if (fact != null) {
        item {
          Column(
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(20.dp))
              .background(StatusModerate.copy(alpha = 0.13f))
              .padding(14.dp)
          ) {
            Text("💡 ${fact.title}", color = StatusModerate, style = MaterialTheme.typography.labelLarge)
            Text(fact.text, color = Ink, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
      item { StatusCard(dogName, ui.health) }
      if (dog != null && ui.feeding != null) {
        item { NutritionCard(dog, ui.feeding, onDistribute = viewModel::distributePortions) }
      }
      item { SectionTitle("Vandaag") }
      if (ui.meals.isEmpty()) {
        item { Text("Nog niets gepland. Voeg momenten toe in het tabblad Schema.") }
      }
      items(ui.meals, key = { it.item.id }) { meal ->
        MealCard(meal, onRecord = { viewModel.record(meal, it) })
      }
      item {
        Button(
          onClick = { askOutside = true },
          colors = ButtonDefaults.buttonColors(containerColor = Apricot, contentColor = Ink),
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
          Text("🌳  Buiten geweest")
        }
      }
      if (feed.isNotEmpty()) {
        item { SectionTitle("Activiteit") }
        item {
          Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = MaterialTheme.shapes.medium,
          ) {
            feed.forEachIndexed { index, entry ->
              if (index > 0) HorizontalDivider()
              ActivityRow(entry, zone)
            }
          }
        }
      }
      item {
        FilledTonalButton(
          onClick = onOpenCheck,
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
          Text("🔍  Mag mijn hond dit eten?")
        }
      }
      item { SectionTitle("Tips") }
      items(ui.health.tips, key = { it.title }) { TipCard(it) }
    }
  }

  if (pickPlace) {
    PlacePickerDialog(
      onPick = {
        viewModel.saveWeatherPlace(it)
        pickPlace = false
      },
      onDismiss = { pickPlace = false },
    )
  }

  if (askOutside) {
    OutsideSheet(
      dogName = dogName,
      onDismiss = { askOutside = false },
      onSave = { activities, at ->
        viewModel.recordOutside(activities, at)
        askOutside = false
      },
    )
  }
}

/** Eten, water en buiten in één oogopslag. */
@Composable
private fun Overview(ui: app.mydog.ui.TodayUi, outside: List<app.mydog.model.OutsideLog>) {
  val food = ui.meals.filter { it.item.type == MealType.FOOD }
  val water = ui.meals.filter { it.item.type == MealType.WATER }
  val last = outside.firstOrNull()
  val zone = ZoneId.systemDefault()
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Tile("🍖", "${food.count { it.state == MealState.DONE }}/${food.size}", "Eten", Modifier.weight(1f))
    Tile("💧", "${water.count { it.state == MealState.DONE }}/${water.size}", "Water", Modifier.weight(1f))
    Tile(
      "🌳",
      last?.let { it.at.toLocalDateTime(zone).clock() } ?: "–",
      last?.let { "Buiten" + (it.byName?.let { n -> " · $n" } ?: "") } ?: "Nog niet buiten",
      Modifier.weight(1f),
    )
  }
}

@Composable
private fun Tile(icon: String, value: String, caption: String, modifier: Modifier) {
  Card(
    modifier,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(
      Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(icon, fontSize = 18.sp)
      Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Ink)
      Text(caption, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
    }
  }
}

@Composable
private fun ActivityRow(entry: ActivityEntry, zone: ZoneId) {
  Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(
      Modifier.size(34.dp).background(entry.tint.copy(alpha = 0.15f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Text(entry.icon, fontSize = 16.sp)
    }
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
      Text(entry.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
      entry.byName?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Muted) }
    }
    Text(entry.at.toLocalDateTime(zone).clock(), color = Muted)
  }
  Spacer(Modifier.height(0.dp))
}

private fun mealText(label: String, type: MealType, outcome: Outcome): String =
  when (type) {
    MealType.FOOD ->
      when (outcome) {
        Outcome.EATEN -> "$label gegeten"
        Outcome.PARTIAL -> "$label deels gegeten"
        Outcome.REFUSED -> "$label niet gegeten"
      }
    MealType.WATER ->
      when (outcome) {
        Outcome.EATEN -> "$label gedronken"
        Outcome.PARTIAL -> "$label een beetje gedronken"
        Outcome.REFUSED -> "$label niet gedronken"
      }
  }

/** Wat er vandaag gebeurd is, met wie het deed, nieuwste eerst. */
private fun activityFeed(state: AppState, day: LocalDate, zone: ZoneId): List<ActivityEntry> {
  val meals =
    state.logs
      .filter { it.recordedAt.toLocalDateTime(zone).toLocalDate() == day }
      .map { log ->
        val label =
          state.schedule.firstOrNull { it.id == log.scheduleItemId }?.label
            ?: if (log.type == MealType.FOOD) "Maaltijd" else "Water"
        ActivityEntry(
          log.id,
          log.recordedAt,
          log.byName,
          if (log.type == MealType.FOOD) "🍖" else "💧",
          if (log.type == MealType.FOOD) Apricot else Forest,
          mealText(label, log.type, log.outcome),
        )
      }
  val outside =
    state.outside
      .filter { it.at.toLocalDateTime(zone).toLocalDate() == day }
      .map {
        ActivityEntry(it.id, it.at, it.byName, "🌳", StatusHealthy, "Buiten geweest · ${it.summary.lowercase()}" + (it.weather?.let { w -> " · ${w.short}" } ?: ""))
      }
  return (meals + outside).sortedByDescending { it.at }.take(8)
}
