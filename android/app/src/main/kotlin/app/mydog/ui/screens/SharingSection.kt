package app.mydog.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mydog.AppConfig
import app.mydog.data.InviteDto
import app.mydog.model.AppState
import app.mydog.model.HouseholdMember
import app.mydog.model.JoinInvite
import app.mydog.ui.AppViewModel
import app.mydog.ui.theme.CardWhite
import app.mydog.ui.theme.Forest
import app.mydog.ui.theme.Muted
import app.mydog.ui.theme.StatusBad
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

/** "Delen met familie" in het profiel. De dialogen staan buiten de if/else op `state.cloud`, zodat ze blijven staan als delen start. */
@Composable
fun SharingSection(viewModel: AppViewModel, state: AppState, modifier: Modifier = Modifier) {
  var showStart by rememberSaveable { mutableStateOf(false) }
  var showJoin by rememberSaveable { mutableStateOf(false) }
  var showInvite by rememberSaveable { mutableStateOf(false) }

  Column(modifier.fillMaxWidth()) {
    if (state.cloud == null) {
      NotSharing(state, onStart = { showStart = true }, onJoin = { showJoin = true })
    } else {
      Sharing(viewModel, state, onInvite = { showInvite = true })
    }
  }

  if (showStart) {
    StartSharingDialog(viewModel, state, onDismiss = { showStart = false })
  }
  if (showInvite) {
    InviteDialog(viewModel, state.dog?.name ?: "mijn hond", onDismiss = { showInvite = false })
  }
  if (showJoin) {
    JoinHouseholdDialog(viewModel, onDismiss = { showJoin = false })
  }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
  Card(
    Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = CardWhite),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
  }
}

@Composable
private fun NotSharing(state: AppState, onStart: () -> Unit, onJoin: () -> Unit) {
  val dogName = state.dog?.name ?: "je hond"
  SectionCard {
    Text("Delen met familie", style = MaterialTheme.typography.titleMedium)
    Text(
      "Deel $dogName met familie of vrienden. Iedereen kan invullen of hij gegeten heeft of buiten is geweest, en jullie krijgen een melding als iemand iets invult.",
      style = MaterialTheme.typography.bodyMedium,
    )
    Button(onStart, Modifier.fillMaxWidth()) { Text("👪  Delen met familie starten") }
    OutlinedButton(onJoin, Modifier.fillMaxWidth()) { Text("🔗  Hond van iemand anders volgen") }
  }
}

@Composable
private fun Sharing(viewModel: AppViewModel, state: AppState, onInvite: () -> Unit) {
  val cloud = state.cloud ?: return
  val syncing by viewModel.syncing.collectAsStateWithLifecycle()
  val syncError by viewModel.syncError.collectAsStateWithLifecycle()
  val dogName = state.dog?.name ?: "je hond"
  var name by rememberSaveable(cloud.userName) { mutableStateOf(cloud.userName) }
  var actionError by rememberSaveable { mutableStateOf<String?>(null) }
  var confirmStop by rememberSaveable { mutableStateOf(false) }
  var memberToRemove by remember { mutableStateOf<HouseholdMember?>(null) }
  val isOwner = cloud.role == "owner"

  fun saveName() {
    val value = name.trim()
    if (value.isEmpty()) return
    viewModel.renameMe(value) { actionError = it }
  }

  val status =
    when {
      syncError != null -> syncError!!
      syncing -> "Bezig met synchroniseren…"
      state.lastSyncAt != null ->
        "Laatst gesynchroniseerd om ${
          clockFormat.format(Instant.ofEpochMilli(state.lastSyncAt!!).atZone(ZoneId.systemDefault()))
        }."
      else -> "Nog niet gesynchroniseerd."
    }

  SectionCard {
    Text("Gedeeld met familie", style = MaterialTheme.typography.titleMedium)
    state.members.forEach { member ->
      val me = member.userId == cloud.userId
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (me) "👤" else "🙂", fontSize = 20.sp)
        Spacer(Modifier.size(10.dp))
        Text(member.name, style = MaterialTheme.typography.bodyLarge)
        if (me) {
          Spacer(Modifier.size(6.dp))
          Text("(jij)", color = Muted, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.weight(1f))
        if (member.role == "owner") {
          Text("Eigenaar", color = Muted, style = MaterialTheme.typography.bodySmall)
        } else if (isOwner && !me) {
          TextButton(
            { memberToRemove = member },
            colors = ButtonDefaults.textButtonColors(contentColor = StatusBad),
          ) {
            Text("Verwijder")
          }
        }
      }
    }
    OutlinedButton(onInvite, Modifier.fillMaxWidth()) { Text("➕  Iemand uitnodigen") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        name,
        { name = it },
        label = { Text("Jouw naam") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      if (name != cloud.userName && name.isNotBlank()) {
        Button(::saveName) { Text("Bewaar") }
      }
    }
    Text(status, style = MaterialTheme.typography.bodySmall, color = Muted)
    actionError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = StatusBad) }
    OutlinedButton({ viewModel.sync() }, Modifier.fillMaxWidth(), enabled = !syncing) {
      Text("🔄  Nu synchroniseren")
    }
    OutlinedButton(
      { confirmStop = true },
      Modifier.fillMaxWidth(),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusBad),
    ) {
      Text("Stop met delen")
    }
  }

  memberToRemove?.let { member ->
    AlertDialog(
      onDismissRequest = { memberToRemove = null },
      title = { Text("${member.name} verwijderen?") },
      confirmButton = {
        TextButton(
          {
            memberToRemove = null
            viewModel.removeMember(member) { actionError = it }
          },
          colors = ButtonDefaults.textButtonColors(contentColor = StatusBad),
        ) {
          Text("Verwijder")
        }
      },
      dismissButton = { TextButton({ memberToRemove = null }) { Text("Annuleren") } },
    )
  }

  if (confirmStop) {
    AlertDialog(
      onDismissRequest = { confirmStop = false },
      title = { Text("Stoppen met delen?") },
      text = {
        Text(
          "$dogName blijft op dit toestel staan, maar je ziet de anderen niet meer en zij zien jou niet meer."
        )
      },
      confirmButton = {
        TextButton(
          {
            confirmStop = false
            viewModel.stopSharing { actionError = it }
          },
          colors = ButtonDefaults.textButtonColors(contentColor = StatusBad),
        ) {
          Text("Stop met delen")
        }
      },
      dismissButton = { TextButton({ confirmStop = false }) { Text("Annuleren") } },
    )
  }
}

@Composable
private fun ErrorText(message: String) {
  Text("⚠️ $message", color = StatusBad, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun BusyButton(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
  Button(onClick, Modifier.fillMaxWidth(), enabled = enabled && !busy) {
    if (busy) {
      CircularProgressIndicator(
        Modifier.size(18.dp),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.onPrimary,
      )
      Spacer(Modifier.size(8.dp))
    }
    Text(text)
  }
}

/** Eerste keer delen: naam invullen, daarna meteen een uitnodiging tonen. */
@Composable
private fun StartSharingDialog(viewModel: AppViewModel, state: AppState, onDismiss: () -> Unit) {
  var name by rememberSaveable { mutableStateOf(state.displayName.orEmpty()) }
  var busy by rememberSaveable { mutableStateOf(false) }
  var error by rememberSaveable { mutableStateOf<String?>(null) }
  var started by rememberSaveable { mutableStateOf(false) }

  if (started) {
    InviteDialog(viewModel, state.dog?.name ?: "mijn hond", onDismiss)
    return
  }
  AlertDialog(
    onDismissRequest = { if (!busy) onDismiss() },
    title = { Text("Delen met familie") },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          "Je hond komt online te staan op de My DOG-server. Je hebt geen e-mail of wachtwoord nodig, alleen een naam zodat de anderen zien dat jij het was.",
          color = Muted,
        )
        OutlinedTextField(
          name,
          { name = it },
          label = { Text("Jouw naam (bv. Mama)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        error?.let { ErrorText(it) }
        BusyButton("Start delen", busy, name.isNotBlank()) {
          busy = true
          error = null
          viewModel.startSharing(name) { result ->
            busy = false
            error = result
            if (result == null) started = true
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onDismiss, enabled = !busy) { Text("Annuleren") } },
  )
}

/** Maakt een uitnodiging en laat code en deelknop zien. */
@Composable
private fun InviteDialog(viewModel: AppViewModel, dogName: String, onDismiss: () -> Unit) {
  val context = LocalContext.current
  var invite by remember { mutableStateOf<InviteDto?>(null) }
  var error by remember { mutableStateOf<String?>(null) }
  var attempt by remember { mutableStateOf(0) }

  androidx.compose.runtime.LaunchedEffect(attempt) {
    error = null
    viewModel.createInvite { result, message ->
      invite = result
      error = message
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nodig iemand uit") },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          "Stuur de link of de code naar familie of vrienden. Zij openen My DOG en kiezen \"Hond van iemand anders\".",
          color = Muted,
        )
        val current = invite
        when {
          current != null -> {
            val display = JoinInvite(JoinInvite.normalizeCode(current.code)).display
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
              Text("Uitnodigingscode", style = MaterialTheme.typography.bodyMedium, color = Muted)
              Text(
                display,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Forest,
              )
              Text(
                "Geldig tot ${
                  DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(Locale("nl", "NL"))
                    .format(Instant.ofEpochMilli(current.expiresAt).atZone(ZoneId.systemDefault()))
                }",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
              )
            }
            Button(
              {
                val text =
                  "Volg $dogName in My DOG! Open deze link: ${current.link}\nOf vul de code $display in de app in."
                val send =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                  }
                context.startActivity(Intent.createChooser(send, "Deel uitnodiging"))
              },
              Modifier.fillMaxWidth(),
            ) {
              Text("📤  Deel uitnodiging")
            }
          }
          error != null -> {
            ErrorText(error!!)
            OutlinedButton({ attempt++ }) { Text("Opnieuw proberen") }
          }
          else -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
      }
    },
    confirmButton = { TextButton(onDismiss) { Text("Klaar") } },
  )
}

/** "Hond van iemand anders" vanuit het profiel. */
@Composable
private fun JoinHouseholdDialog(viewModel: AppViewModel, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Hond van iemand anders") },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text("ℹ️ Je eigen gegevens op dit toestel worden vervangen.", color = Muted, style = MaterialTheme.typography.bodySmall)
        JoinForm(viewModel, invite = null, onJoined = onDismiss)
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onDismiss) { Text("Annuleren") } },
  )
}

/** Formulier om je aan te sluiten bij de hond van iemand anders, met een uitnodigingscode of -link. */
@Composable
fun JoinForm(
  viewModel: AppViewModel,
  invite: JoinInvite?,
  modifier: Modifier = Modifier,
  onJoined: () -> Unit,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  var name by rememberSaveable { mutableStateOf(state?.displayName.orEmpty()) }
  var codeText by rememberSaveable(invite) { mutableStateOf(invite?.display.orEmpty()) }
  var busy by rememberSaveable { mutableStateOf(false) }
  var error by rememberSaveable { mutableStateOf<String?>(null) }
  val parsed = JoinInvite.parse(codeText)

  Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    OutlinedTextField(
      name,
      { name = it },
      label = { Text("Jouw naam (bv. Wendy)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      codeText,
      { codeText = it },
      label = { Text("Uitnodigingscode of link") },
      singleLine = true,
      keyboardOptions =
        KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
      modifier = Modifier.fillMaxWidth(),
    )
    error?.let { ErrorText(it) }
    Spacer(Modifier.height(4.dp))
    BusyButton("Toevoegen", busy, name.isNotBlank() && parsed != null) {
      val target = parsed ?: return@BusyButton
      busy = true
      error = null
      val server = target.serverUrl ?: invite?.serverUrl ?: AppConfig.SERVER_URL
      viewModel.joinHousehold(target.code, name, server) { result ->
        busy = false
        error = result
        if (result == null) onJoined()
      }
    }
  }
}

/** Dezelfde uitnodiging in een sheet, voor een link die de app opent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinInviteSheet(viewModel: AppViewModel, invite: JoinInvite, onDismiss: () -> Unit) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(
      Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Je bent uitgenodigd", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
      Text(
        "Vul je naam in om de hond te volgen. Je ziet dan wie hem eten en water geeft en wanneer hij buiten is geweest.",
        color = Muted,
      )
      if (state?.dog != null) {
        Text("ℹ️ Je eigen gegevens op dit toestel worden vervangen.", color = Muted, style = MaterialTheme.typography.bodySmall)
      }
      JoinForm(viewModel, invite, onJoined = onDismiss)
      TextButton(onDismiss, Modifier.align(Alignment.CenterHorizontally)) { Text("Annuleren") }
    }
  }
}
