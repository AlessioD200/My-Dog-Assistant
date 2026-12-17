package app.mydog

/** Vaste instellingen van de app. */
object AppConfig {
  /** De My DOG-server voor delen met familie (Cloudflare Worker, zie backend/). */
  const val SERVER_URL = "https://my-dog-backend.alessio-depreytere.workers.dev"

  /**
   * De AI-functies (foto's en onbekende voeding) staan voorlopig uit en zijn verborgen. Zet op
   * `true` om ze weer te tonen; ze hebben ook de app-sleutel van de server nodig.
   */
  const val AI_ENABLED = false
}
