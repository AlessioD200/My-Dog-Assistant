package app.mydog.ui.screens

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.mydog.AppConfig
import app.mydog.domain.BreedCatalog
import app.mydog.model.AppState
import app.mydog.ui.components.BreedDetailDialog
import app.mydog.model.Settings
import app.mydog.notifications.NotificationHelper
import app.mydog.ui.AppViewModel
import app.mydog.ui.components.DogForm
import app.mydog.ui.components.SectionTitle

@Composable
fun ProfileScreen(viewModel: AppViewModel, state: AppState, modifier: Modifier) {
  val context = LocalContext.current
  var url by rememberSaveable { mutableStateOf(state.settings.backendUrl) }
  var token by rememberSaveable { mutableStateOf(state.settings.appToken) }
  val alarmManager = context.getSystemService(AlarmManager::class.java)
  var myName by rememberSaveable { mutableStateOf(state.displayName.orEmpty()) }
  var showBreed by rememberSaveable { mutableStateOf(false) }
  val breed = state.dog?.let { BreedCatalog.find(it.breed) }

  Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
    Text("Profiel", style = MaterialTheme.typography.headlineMedium)

    SectionTitle("Je hond")
    DogForm(initial = state.dog, buttonText = "Bewaren", onSave = viewModel::saveDog)

    if (breed != null) {
      OutlinedButton(onClick = { showBreed = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("📖  Over de ${breed.name}")
      }
      if (showBreed) {
        BreedDetailDialog(breed, state.dog?.weightKg, onDismiss = { showBreed = false })
      }
    }

    if (state.cloud == null) {
      SectionTitle("Jij")
      OutlinedTextField(
        myName,
        { myName = it },
        label = { Text("Jouw naam") },
        supportingText = { Text("Je naam staat bij alles wat je invult, zoals \"Buiten geweest\".") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      if (myName.trim() != state.displayName.orEmpty()) {
        Button(onClick = { viewModel.saveMyName(myName) }, modifier = Modifier.fillMaxWidth()) {
          Text("Bewaar naam")
        }
      }
    }

    SharingSection(viewModel, state, Modifier.padding(top = 8.dp))

    SectionTitle("Meldingen")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (!NotificationHelper.canNotify(context)) {
        Text("Meldingen staan uit. Zet ze aan om herinneringen te krijgen.")
        OutlinedButton(
          onClick = {
            context.startActivity(
              Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
            )
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Meldingen aanzetten")
        }
      } else {
        Text("Meldingen staan aan.")
      }
      if (!alarmManager.canScheduleExactAlarms()) {
        Text(
          "Sta exacte alarmen toe zodat herinneringen precies op tijd komen.",
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
          onClick = {
            context.startActivity(
              Intent(
                AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}"),
              )
            )
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Exacte alarmen toestaan")
        }
      }
    }

    if (AppConfig.AI_ENABLED) {
      SectionTitle("AI-server")
      Text(
        "Nodig voor foto's en voor voeding die niet in de ingebouwde lijst staat. Zie backend/README in het project.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp),
      ) {
        OutlinedTextField(
          url,
          { url = it },
          label = { Text("Server-URL") },
          placeholder = { Text("https://my-dog-backend.jouwnaam.workers.dev") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          token,
          { token = it },
          label = { Text("App-sleutel") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth(),
        )
        Button(
          onClick = { viewModel.saveSettings(state.settings.copy(backendUrl = url.trim(), appToken = token.trim())) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Bewaren")
        }
      }
    }
  }
}
