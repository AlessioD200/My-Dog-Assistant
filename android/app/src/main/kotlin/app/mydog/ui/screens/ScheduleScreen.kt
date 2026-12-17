package app.mydog.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mydog.domain.FeedingAdvisor
import app.mydog.domain.plain
import app.mydog.domain.FeedingVerdict
import app.mydog.model.AppState
import app.mydog.model.MealType
import app.mydog.model.ScheduleItem
import app.mydog.ui.AppViewModel
import app.mydog.ui.components.SectionTitle
import app.mydog.ui.theme.StatusBad
import app.mydog.ui.theme.StatusHealthy
import app.mydog.ui.theme.StatusModerate
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Composable
fun ScheduleScreen(viewModel: AppViewModel, state: AppState, modifier: Modifier) {
  var editing by remember { mutableStateOf<ScheduleItem?>(null) }
  val todayIso = LocalDate.now().toString()

  LazyColumn(
    modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Text("Schema", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Je krijgt op elk moment een melding. Weigert je hond, dan plant de app automatisch een nieuwe poging " +
          "en schuift de volgende maaltijd op als dat nodig is.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    val dog = state.dog
    val assessment = dog?.let { FeedingAdvisor.assess(state, LocalDate.now(), ZoneId.systemDefault()) }
    if (dog != null && assessment != null) {
      item { SectionTitle("Voeding voor ${dog.name}") }
      item {
        Card(
          Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Column(Modifier.weight(1f)) {
                Text("Advies: ± ${assessment.need.grams} g per dag", style = MaterialTheme.typography.titleMedium)
                Text(
                  assessment.plannedGrams?.let { "Nu ingesteld: $it g" } ?: "Nog geen porties ingesteld",
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              assessment.verdict?.let {
                Text(
                  it.label,
                  style = MaterialTheme.typography.labelLarge,
                  color = if (it == FeedingVerdict.GOOD) StatusHealthy else StatusModerate,
                )
              }
            }
            if (assessment.verdict != FeedingVerdict.GOOD) {
              FilledTonalButton(
                onClick = viewModel::distributePortions,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("✨ Porties automatisch verdelen")
              }
            }
            Text(
              "Gebaseerd op ${dog.weightKg.plain()} kg en leeftijd. Pas gewicht en voer aan in Profiel.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
    item { SectionTitle("Momenten") }
    items(state.schedule, key = { it.id }) { item ->
      val override =
        state.overrides.firstOrNull { it.scheduleItemId == item.id && it.date == todayIso }
      Card(
        Modifier.fillMaxWidth().clickable { editing = item },
        colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium,
      ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(
            if (item.type == MealType.FOOD) "🍖" else "💧",
            modifier = Modifier.padding(end = 12.dp),
          )
          Column(Modifier.weight(1f)) {
            Text(item.label, style = MaterialTheme.typography.titleMedium)
            Text(
              "%02d:%02d".format(item.hour, item.minute) +
                if (item.amount.isNotBlank()) " · ${item.amount}" else "",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (override != null) {
              Text(
                "Vandaag verschoven naar %02d:%02d".format(override.hour, override.minute),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelMedium,
              )
            }
          }
          Switch(
            checked = item.enabled,
            onCheckedChange = { viewModel.saveScheduleItem(item.copy(enabled = it)) },
          )
        }
      }
    }
    item {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp),
      ) {
        FilledTonalButton(
          onClick = {
            editing = ScheduleItem(UUID.randomUUID().toString(), MealType.FOOD, 12, 0, "Maaltijd")
          },
          modifier = Modifier.weight(1f),
        ) {
          Text("+ Maaltijd")
        }
        FilledTonalButton(
          onClick = {
            editing = ScheduleItem(UUID.randomUUID().toString(), MealType.WATER, 12, 0, "Water")
          },
          modifier = Modifier.weight(1f),
        ) {
          Text("+ Water")
        }
      }
    }
  }

  editing?.let { item ->
    ScheduleItemDialog(
      item = item,
      isNew = state.schedule.none { it.id == item.id },
      onDismiss = { editing = null },
      onSave = {
        viewModel.saveScheduleItem(it)
        editing = null
      },
      onDelete = {
        viewModel.deleteScheduleItem(item.id)
        editing = null
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleItemDialog(
  item: ScheduleItem,
  isNew: Boolean,
  onDismiss: () -> Unit,
  onSave: (ScheduleItem) -> Unit,
  onDelete: () -> Unit,
) {
  var label by remember { mutableStateOf(item.label) }
  var amount by remember { mutableStateOf(item.amount) }
  var gramsText by remember { mutableStateOf(item.grams?.toString().orEmpty()) }
  var type by remember { mutableStateOf(item.type) }
  val time =
    rememberTimePickerState(initialHour = item.hour, initialMinute = item.minute, is24Hour = true)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isNew) "Nieuw moment" else "Moment aanpassen") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = type == MealType.FOOD,
            onClick = { type = MealType.FOOD },
            label = { Text("Eten") },
          )
          FilterChip(
            selected = type == MealType.WATER,
            onClick = { type = MealType.WATER },
            label = { Text("Water") },
          )
        }
        OutlinedTextField(label, { label = it }, label = { Text("Naam") }, singleLine = true)
        if (type == MealType.FOOD) {
          OutlinedTextField(
            gramsText,
            { gramsText = it.filter(Char::isDigit) },
            label = { Text("Portie in gram (bv. 150)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          )
        }
        OutlinedTextField(
          amount,
          { amount = it },
          label = { Text("Opmerking, bv. \"1 bakje\" (optioneel)") },
          singleLine = true,
        )
        TimePicker(state = time)
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val grams = if (type == MealType.FOOD) gramsText.toIntOrNull()?.takeIf { it > 0 } else null
          // Een opmerking die alleen uit "<gram> g" bestaat volgt het getal.
          val note =
            if (grams != null && (amount.isBlank() || Regex("^\\d+ g$").matches(amount.trim()))) "$grams g"
            else amount.trim()
          onSave(
            item.copy(
              label = label.ifBlank { if (type == MealType.FOOD) "Maaltijd" else "Water" },
              amount = note,
              grams = grams,
              type = type,
              hour = time.hour,
              minute = time.minute,
            )
          )
        }
      ) {
        Text("Bewaren")
      }
    },
    dismissButton = {
      Row {
        if (!isNew) TextButton(onClick = onDelete) { Text("Verwijderen", color = StatusBad) }
        TextButton(onClick = onDismiss) { Text("Annuleren") }
      }
    },
  )
}
