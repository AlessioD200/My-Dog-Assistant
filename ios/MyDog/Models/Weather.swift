import Foundation

/// De plaats waarvoor we het weer ophalen.
struct WeatherPlace: Codable, Equatable {
    var name: String
    var latitude: Double
    var longitude: Double
}

/// Het weer op één moment, zoals bewaard bij "buiten geweest".
struct WeatherSnapshot: Codable, Equatable {
    var tempC: Double
    var code: Int

    var emoji: String { WeatherCodes.emoji(code) }
    var text: String { WeatherCodes.text(code) }
    /// "🌤️ 12°"
    var short: String { "\(emoji) \(Int(tempC.rounded()))°" }
}

/// Het weer nu, met wat we nodig hebben voor het advies.
struct CurrentWeather: Equatable {
    var tempC: Double
    var apparentC: Double
    var code: Int
    var windKmh: Double
    var fetchedAt: Date

    var snapshot: WeatherSnapshot { WeatherSnapshot(tempC: tempC, code: code) }
}

/// WMO-weercodes (zoals Open-Meteo ze geeft) in het Nederlands.
enum WeatherCodes {
    static func text(_ code: Int) -> String {
        switch code {
        case 0: "Helder"
        case 1: "Overwegend helder"
        case 2: "Half bewolkt"
        case 3: "Bewolkt"
        case 45, 48: "Mist"
        case 51...57: "Motregen"
        case 61...67: "Regen"
        case 71...77: "Sneeuw"
        case 80...82: "Regenbuien"
        case 85, 86: "Sneeuwbuien"
        case 95...99: "Onweer"
        default: "Wisselend"
        }
    }

    static func emoji(_ code: Int) -> String {
        switch code {
        case 0: "☀️"
        case 1: "🌤️"
        case 2: "⛅"
        case 3: "☁️"
        case 45, 48: "🌫️"
        case 51...57: "🌦️"
        case 61...67: "🌧️"
        case 71...77: "🌨️"
        case 80...82: "🌧️"
        case 85, 86: "🌨️"
        case 95...99: "⛈️"
        default: "🌡️"
        }
    }
}
