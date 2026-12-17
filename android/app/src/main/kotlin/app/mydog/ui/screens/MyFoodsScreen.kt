package app.mydog.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mydog.model.AppState
import app.mydog.model.CustomFood
import app.mydog.ui.AppViewModel
import app.mydog.ui.components.ScoreRing
import app.mydog.ui.components.VerdictCard
import app.mydog.ui.theme.StatusBad
import app.mydog.ui.theme.color
import app.mydog.ui.theme.label
import app.mydog.ui.theme.scoreColor

/** Zelf toegevoegde voeding, met een veiligheids- en kwaliteitsscore. */
@Composable
fun MyFoodsScreen(viewModel: AppViewModel, state: AppState, modifier: Modifier) {
  var editing by remember { mutableStateOf<CustomFood?>(null) }
  var adding by remember { mutableStateOf(false) }
  var opened by remember { mutableStateOf<CustomFood?>(null) }
  val aiAvailable by viewModel.aiAvailable.collectAsStateWithLifecycle()

  LazyColumn(
    modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Text("Mijn voeding", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Voeg voer, snacks of zelfgemaakte recepten toe. Op basis van de ingrediënten krijg je een " +
          "veiligheidsscore en een kwaliteitsscore.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(12.dp))
      FilledTonalButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
        Text("+ Voeding toevoegen")
      }
    }
    if (state.customFoods.isEmpty()) {
      item {
        Text(
          "Nog niets toegevoegd.",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 12.dp),
        )
      }
    }
    items(state.customFoods.sortedByDescending { it.createdAt }, key = { it.id }) { food ->
      Card(
        Modifier.fillMaxWidth().clickable { opened = food },
        colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.medium,
      ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(food.name, style = MaterialTheme.typography.titleMedium)
            Text(
              food.result.verdict.label(),
              color = food.result.verdict.color(),
              style = MaterialTheme.typography.labelLarge,
            )
            Text(
              food.ingredients.joinToString(", ").ifBlank { "Geen ingrediënten opgegeven" },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
            )
          }
          ScoreRing(
            food.result.safetyScore,
            scoreColor(food.result.safetyScore),
            size = 56.dp,
            stroke = 6.dp,
            caption = "veilig",
          )
          Spacer(Modifier.padding(4.dp))
          ScoreRing(
            food.result.qualityScore,
            scoreColor(food.result.qualityScore),
            size = 56.dp,
            stroke = 6.dp,
            caption = "kwal.",
          )
        }
      }
    }
  }

  if (adding || editing != null) {
    FoodDialog(
      initial = editing,
      aiAvailable = aiAvailable,
      onDismiss = {
        adding = false
        editing = null
      },
      onSave = { name, ingredients, useAi ->
        viewModel.saveCustomFood(name, ingredients, useAi, editing)
        adding = false
        editing = null
      },
    )
  }

  opened?.let { food ->
    AlertDialog(
      onDismissRequest = { opened = null },
      confirmButton = { TextButton(onClick = { opened = null }) { Text("Sluiten") } },
      dismissButton = {
        Row {
          TextButton(
            onClick = {
              viewModel.deleteCustomFood(food.id)
              opened = null
            }
          ) {
            Text("Verwijderen", color = StatusBad)
          }
          TextButton(
            onClick = {
              editing = food
              opened = null
            }
          ) {
            Text("Aanpassen")
          }
        }
      },
      text = { VerdictCard(food.result) },
    )
  }
}

@Composable
private fun FoodDialog(
  initial: CustomFood?,
  aiAvailable: Boolean,
  onDismiss: () -> Unit,
  onSave: (String, List<String>, Boolean) -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var ingredients by remember { mutableStateOf(initial?.ingredients?.joinToString(", ").orEmpty()) }
  var useAi by remember { mutableStateOf(aiAvailable) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Voeding toevoegen" else "Voeding aanpassen") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("Naam") }, singleLine = true)
        OutlinedTextField(
          ingredients,
          { ingredients = it },
          label = { Text("Ingrediënten, gescheiden door komma's") },
          placeholder = { Text("kip, rijst, wortel") },
          minLines = 3,
        )
        if (aiAvailable) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = useAi, onCheckedChange = { useAi = it })
            Text("Ook laten beoordelen door AI")
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = name.isNotBlank(),
        onClick = {
          val list = ingredients.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
          onSave(name.trim(), list, useAi)
        },
      ) {
        Text("Bewaren")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleren") } },
  )
}
