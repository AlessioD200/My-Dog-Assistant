import SwiftUI

/// Het weer nu met wandeladvies voor de hond.
struct WeatherCard: View {
    @Environment(AppStore.self) private var store
    @State private var expanded = false
    @State private var showPicker = false

    var body: some View {
        Group {
            if let place = store.state.settings.weatherPlace {
                if let weather = store.weatherNow {
                    content(place: place, weather: weather)
                } else {
                    HStack { ProgressView(); Text("Weer in \(place.name) ophalen…").foregroundStyle(Theme.muted) }
                        .card()
                }
            } else {
                Button { showPicker = true } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "cloud.sun.fill").font(.title2).foregroundStyle(Theme.apricot)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Stel je plaats in voor het weer").font(.headline).foregroundStyle(Theme.ink)
                            Text("Met wandeladvies voor je hond").font(.subheadline).foregroundStyle(Theme.muted)
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundStyle(Theme.muted)
                    }
                    .card()
                }
                .buttonStyle(.plain)
            }
        }
        .task(id: store.state.settings.weatherPlace) { await store.refreshWeather() }
        .sheet(isPresented: $showPicker) { PlacePicker() }
    }

    private func content(place: WeatherPlace, weather: CurrentWeather) -> some View {
        let dog = store.state.dog
        let breed = dog.flatMap { BreedCatalog.shared.find($0.breed) }
        let lines = WeatherAdvice.lines(for: weather, dog: dog, breed: breed)
        return Button {
            withAnimation(.snappy) { expanded.toggle() }
        } label: {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 12) {
                    Text(weather.snapshot.emoji).font(.system(size: 38))
                    VStack(alignment: .leading, spacing: 2) {
                        Text("\(Int(weather.tempC.rounded()))° · \(weather.snapshot.text)")
                            .font(.headline).foregroundStyle(Theme.ink)
                        Text("\(place.name) · voelt als \(Int(weather.apparentC.rounded()))°")
                            .font(.subheadline).foregroundStyle(Theme.muted)
                    }
                    Spacer()
                    Image(systemName: expanded ? "chevron.up" : "chevron.down").foregroundStyle(Theme.muted)
                }
                ForEach(expanded ? lines : Array(lines.prefix(1)), id: \.self) { line in
                    Text(line).font(.subheadline).foregroundStyle(Theme.ink).multilineTextAlignment(.leading)
                }
            }
            .card()
        }
        .buttonStyle(.plain)
        .accessibilityHint("Tik voor meer advies")
    }
}

/// Zoek een plaats voor het weer.
struct PlacePicker: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""
    @State private var results: [WeatherAPI.SearchResult] = []
    @State private var searching = false

    var body: some View {
        NavigationStack {
            List {
                if searching { ProgressView() }
                ForEach(results) { result in
                    Button {
                        store.saveWeatherPlace(result.place)
                        dismiss()
                    } label: {
                        VStack(alignment: .leading) {
                            Text(result.name).foregroundStyle(Theme.ink)
                            Text(result.subtitle).font(.footnote).foregroundStyle(Theme.muted)
                        }
                    }
                }
                if results.isEmpty && !searching && query.count >= 2 {
                    Text("Geen plaats gevonden.").foregroundStyle(Theme.muted)
                }
            }
            .screenBackground()
            .navigationTitle("Plaats voor het weer")
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Zoek je plaats")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Sluiten") { dismiss() } } }
            .task(id: query) {
                let text = query.trimmingCharacters(in: .whitespaces)
                guard text.count >= 2 else { results = []; return }
                try? await Task.sleep(for: .milliseconds(350))
                guard !Task.isCancelled else { return }
                searching = true
                results = (try? await WeatherAPI().search(text)) ?? []
                searching = false
            }
        }
    }
}
