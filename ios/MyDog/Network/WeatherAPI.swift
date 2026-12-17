import Foundation

/// Haalt het weer op bij Open-Meteo (gratis, zonder sleutel).
struct WeatherAPI {
    struct SearchResult: Decodable, Identifiable {
        var name: String
        var admin1: String?
        var country: String?
        var latitude: Double
        var longitude: Double
        var id: String { "\(latitude),\(longitude)" }

        var place: WeatherPlace { WeatherPlace(name: name, latitude: latitude, longitude: longitude) }
        var subtitle: String { [admin1, country].compactMap { $0 }.joined(separator: ", ") }
    }

    private struct SearchResponse: Decodable { var results: [SearchResult]? }

    private struct ForecastResponse: Decodable {
        struct Current: Decodable {
            var temperature_2m: Double
            var apparent_temperature: Double
            var weather_code: Int
            var wind_speed_10m: Double
        }
        var current: Current
    }

    func search(_ query: String) async throws -> [SearchResult] {
        var components = URLComponents(string: "https://geocoding-api.open-meteo.com/v1/search")!
        components.queryItems = [
            .init(name: "name", value: query), .init(name: "count", value: "6"),
            .init(name: "language", value: "nl"), .init(name: "format", value: "json"),
        ]
        let (data, _) = try await URLSession.shared.data(from: components.url!)
        return try JSONDecoder().decode(SearchResponse.self, from: data).results ?? []
    }

    func current(at place: WeatherPlace) async throws -> CurrentWeather {
        var components = URLComponents(string: "https://api.open-meteo.com/v1/forecast")!
        components.queryItems = [
            .init(name: "latitude", value: String(place.latitude)),
            .init(name: "longitude", value: String(place.longitude)),
            .init(name: "current", value: "temperature_2m,apparent_temperature,weather_code,wind_speed_10m"),
            .init(name: "timezone", value: "auto"),
        ]
        let (data, _) = try await URLSession.shared.data(from: components.url!)
        let current = try JSONDecoder().decode(ForecastResponse.self, from: data).current
        return CurrentWeather(
            tempC: current.temperature_2m, apparentC: current.apparent_temperature, code: current.weather_code,
            windKmh: current.wind_speed_10m, fetchedAt: Date())
    }
}
