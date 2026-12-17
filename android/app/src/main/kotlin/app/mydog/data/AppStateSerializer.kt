package app.mydog.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import app.mydog.model.AppState
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Bewaart de volledige app-status als JSON-bestand via DataStore. */
object AppStateSerializer : Serializer<AppState> {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  override val defaultValue: AppState = AppState()

  override suspend fun readFrom(input: InputStream): AppState =
    try {
      json.decodeFromString(AppState.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
      throw CorruptionException("Kon de opgeslagen gegevens niet lezen.", e)
    }

  override suspend fun writeTo(t: AppState, output: OutputStream) {
    output.write(json.encodeToString(AppState.serializer(), t).encodeToByteArray())
  }
}
