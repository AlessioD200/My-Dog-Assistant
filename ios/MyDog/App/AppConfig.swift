import Foundation

/// Vaste instellingen van de app.
enum AppConfig {
    /// De My DOG-server voor delen met familie (Cloudflare Worker, zie backend/).
    static let serverURL = "https://my-dog-backend.alessio-depreytere.workers.dev"

    /// De AI-functies (foto's en onbekende voeding) staan voorlopig uit en zijn verborgen.
    /// Zet op `true` om ze weer te tonen; ze hebben ook de app-sleutel van de server nodig.
    static let aiEnabled = false
}
