package app.mydog.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mydog.model.OutsideActivity
import app.mydog.ui.theme.Forest
import app.mydog.ui.theme.Ink
import app.mydog.ui.theme.Muted
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private val OPTIONS = listOf(OutsideActivity.WALK, OutsideActivity.PEE, OutsideActivity.POOP)

private fun OutsideActivity.emoji(): String =
  when (this) {
    OutsideActivity.WALK -> "🚶"
    OutsideActivity.PEE -> "💧"
    OutsideActivity.POOP -> "💩"
    OutsideActivity.OTHER -> "🌳"
  }

/** Kies wat de hond buiten deed. Klein en groot toilet (en een wandeling) kun je samen aanvinken. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutsideSheet(
  dogName: String,
  onDismiss: () -> Unit,
  onSave: (List<OutsideActivity>, Long) -> Unit,
) {
  val zone = ZoneId.systemDefault()
  val now = LocalTime.now()
  var selected by remember { mutableStateOf(emptyList<OutsideActivity>()) }
  var hour by rememberSaveable { mutableIntStateOf(now.hour) }
  var minute by rememberSaveable { mutableIntStateOf(now.minute) }
  var picking by rememberSaveable { mutableStateOf(false) }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(
      Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text("Wat deed $dogName buiten?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
      Text("Tik alles aan wat van toepassing is.", color = Muted)

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OPTIONS.forEach { option ->
          val on = option in selected
          Tile(option, on, Modifier.weight(1f)) {
            selected = if (on) selected - option else selected + option
          }
        }
      }

      OutlinedButton(
        onClick = { selected = listOf(OutsideActivity.PEE, OutsideActivity.POOP) },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("✓  Klein en groot toilet")
      }

      Row(
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(MaterialTheme.colorScheme.surfaceContainer)
          .clickable { picking = true }
          .padding(horizontal = 14.dp)
          .height(50.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Wanneer", modifier = Modifier.weight(1f))
        Text("%02d:%02d".format(hour, minute), color = Forest, fontWeight = FontWeight.SemiBold)
      }

      Button(
        onClick = {
          // Een tijd in de toekomst telt als nu.
          val picked = LocalDateTime.of(LocalDate.now(zone), LocalTime.of(hour, minute))
          val millis = minOf(picked.atZone(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
          onSave(selected, millis)
        },
        modifier = Modifier.fillMaxWidth().height(52.dp),
      ) {
        Text(if (selected.isEmpty()) "Alleen even buiten" else "Opslaan: " + OutsideActivity.summary(selected))
      }
      Spacer(Modifier.height(4.dp))
    }
  }

  if (picking) {
    val state = rememberTimePickerState(hour, minute, is24Hour = true)
    AlertDialog(
      onDismissRequest = { picking = false },
      confirmButton = {
        TextButton({
          hour = state.hour
          minute = state.minute
          picking = false
        }) { Text("Klaar") }
      },
      dismissButton = { TextButton({ picking = false }) { Text("Annuleren") } },
      title = { Text("Wanneer") },
      text = { TimePicker(state) },
    )
  }
}

@Composable
private fun Tile(option: OutsideActivity, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Column(
    modifier
      .clip(shape)
      .background(if (on) Forest else MaterialTheme.colorScheme.surfaceContainer)
      .border(BorderStroke(1.dp, if (on) Color.Transparent else Ink.copy(alpha = 0.1f)), shape)
      .clickable(onClick = onClick)
      .semantics {
        role = Role.Checkbox
        this.selected = on
      }
      .padding(vertical = 18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(option.emoji(), fontSize = 26.sp)
    Text(option.label, color = if (on) Color.White else Ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
  }
}

@Preview(showBackground = true)
@Composable
private fun OutsideSheetPreview() {
  OutsideSheet("Fenna", onDismiss = {}, onSave = { _, _ -> })
}
