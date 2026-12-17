import Foundation
import Observation

/// Eén plek waar alle wijzigingen gebeuren. De status wordt als JSON-bestand bewaard en na elke
/// wijziging worden de meldingen opnieuw gepland.
@MainActor
@Observable
final class AppStore {
    static let shared = AppStore()

    private(set) var state: AppState
    /// Staat van het synchroniseren met familie, voor in het scherm (niet bewaard).
    var isSyncing = false
    var syncError: String?
    /// Een uitnodiging die via een link binnenkwam en nog afgehandeld moet worden.
    var pendingJoin: JoinInvite?
    var syncPending = false
    /// De melding die nu bovenaan getoond wordt als iemand anders iets invult.
    var banner: LiveBanner?
    /// Het weer nu voor de gekozen plaats (niet bewaard, 15 minuten geldig).
    var weatherNow: CurrentWeather?
    let knowledgeBase = FoodKnowledgeBase.load()
    let api = FoodCheckAPI()

    private let fileURL: URL = {
        let folder = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        return folder.appendingPathComponent("my_dog_state.json")
    }()

    private static let encoder: JSONEncoder = {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .millisecondsSince1970
        return encoder
    }()

    private static let decoder: JSONDecoder = {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .millisecondsSince1970
        return decoder
    }()

    private init() {
        if let data = try? Data(contentsOf: fileURL),
            let saved = try? Self.decoder.decode(AppState.self, from: data)
        {
            state = saved
        } else {
            state = AppState()
        }
    }

    /// Past de status aan voor één bepaalde hond, ook als die niet de gekozen hond is.
    func update(dogId: String, _ transform: (inout AppState) -> Void) {
        update { state in
            let previous = state.activeDogId
            if state.dogs.contains(where: { $0.id == dogId }) { state.activeDogId = dogId }
            transform(&state)
            state.activeDogId = previous
        }
    }

    func update(_ transform: (inout AppState) -> Void) {
        var copy = state
        transform(&copy)
        state = copy.pruned()
        if let data = try? Self.encoder.encode(state) {
            try? data.write(to: fileURL, options: [.atomic, .completeFileProtection])
        }
        NotificationScheduler.reschedule(state)
    }

    func rescheduleNotifications() {
        NotificationScheduler.reschedule(state)
    }

    // MARK: Hond en schema

    /// Bewaart de gegevens van de gekozen hond (of maakt de eerste hond aan).
    func saveDog(_ dog: Dog) {
        update { state in
            state.dog = dog
            if state.schedule.isEmpty { state.schedule = AppState.defaultSchedule(for: dog) }
            if state.cloud != nil { state.profileDirty = true }
        }
        requestSync()
    }

    /// Voegt een extra hond toe en kiest die meteen.
    func addDog(_ dog: Dog) {
        update { state in
            let created = DogData(id: DogData.newId(), dog: dog, schedule: AppState.defaultSchedule(for: dog))
            state.dogs.append(created)
            state.activeDogId = created.id
            if state.cloud != nil { state.profileDirty = true }
        }
        requestSync()
    }

    func switchDog(_ id: String) {
        guard state.dogs.contains(where: { $0.id == id }), state.activeDogId != id else { return }
        update { state in state.activeDogId = id }
    }

    /// Verwijdert een hond met alles wat erbij hoort. De laatste hond blijft altijd staan.
    func deleteDog(_ id: String) {
        guard state.dogs.count > 1 else { return }
        update { state in
            state.dogs.removeAll { $0.id == id }
            if state.activeDogId == id { state.activeDogId = state.dogs.first?.id }
            if state.cloud != nil { state.profileDirty = true }
        }
        requestSync()
    }

    func saveScheduleItem(_ item: ScheduleItem) {
        update { state in
            if let index = state.schedule.firstIndex(where: { $0.id == item.id }) {
                state.schedule[index] = item
            } else {
                state.schedule.append(item)
            }
            state.schedule.sort { $0.hour * 60 + $0.minute < $1.hour * 60 + $1.minute }
            // Een aangepast tijdstip maakt eerdere verschuivingen voor dit item ongeldig.
            state.overrides.removeAll { $0.scheduleItemId == item.id }
            if state.cloud != nil { state.profileDirty = true }
        }
        requestSync()
    }

    /// Zet het dagadvies voor voer als gram per maaltijd in het schema.
    func distributePortions() {
        guard let dog = state.dog else { return }
        update { state in
            state.schedule = FeedingAdvisor.distribute(state.schedule, for: dog)
            if state.cloud != nil { state.profileDirty = true }
        }
        requestSync()
    }

    func deleteScheduleItem(id: String) {
        update { state in
            state.schedule.removeAll { $0.id == id }
            state.retries.removeAll { $0.scheduleItemId == id }
            state.overrides.removeAll { $0.scheduleItemId == id }
            if state.cloud != nil { state.profileDirty = true }
        }
        requestSync()
    }

    // MARK: Maaltijden

    /// Registreert hoe een maaltijd of drinkbeurt verliep, plant zo nodig een nieuwe poging en past
    /// het schema aan.
    @discardableResult
    func recordOutcome(
        dogId: String? = nil, itemId: String, plannedAt: Date, outcome: Outcome, attempt: Int
    ) -> RetryDecision? {
        // Een melding kan over een andere hond gaan dan die nu gekozen is.
        let focused = dogId.map { state.focused(on: $0) } ?? state
        guard let item = focused.schedule.first(where: { $0.id == itemId }), let targetId = focused.active?.id
        else { return nil }
        let now = Date()
        let decision = RetryPlanner.plan(
            state: focused, item: item, plannedAt: plannedAt, outcome: outcome, attempt: attempt, now: now)
        let logId = UUID().uuidString.lowercased()
        update(dogId: targetId) { state in
            state.logs.append(
                FeedingLog(
                    id: logId, scheduleItemId: item.id, type: item.type, plannedAt: plannedAt,
                    recordedAt: now, outcome: outcome, attempt: attempt, byName: state.displayName,
                    byUserId: state.cloud?.userId))
            state.retries.removeAll { $0.scheduleItemId == item.id && $0.originalPlannedAt == plannedAt }
            if let retry = decision.retry { state.retries.append(retry) }
            if let override = decision.override {
                state.overrides.removeAll { $0.scheduleItemId == override.scheduleItemId && $0.date == override.date }
                state.overrides.append(override)
            }
            if state.cloud != nil {
                let payload = MealEventPayload(
                    dogId: targetId, logId: logId, scheduleItemId: item.id, mealType: item.type, itemLabel: item.label,
                    plannedAt: plannedAt, attempt: attempt, outcome: outcome, retry: decision.retry,
                    override: decision.override)
                if let json = try? JSONValue(encoding: payload) {
                    state.pendingEvents.append(SyncEvent(id: logId, kind: "meal", at: now, payload: json))
                }
            }
        }
        requestSync()
        return decision
    }

    /// Noteert dat de hond buiten is geweest.
    func recordOutside(_ activities: [OutsideActivity], at date: Date = Date()) {
        let id = UUID().uuidString.lowercased()
        let list = activities.isEmpty ? [OutsideActivity.other] : activities
        let weather = weatherNow?.snapshot
        update { state in
            let dogId = state.active?.id
            state.outside.append(
                OutsideLog(
                    id: id, at: date, activities: list, byName: state.displayName, byUserId: state.cloud?.userId,
                    weather: weather))
            if state.cloud != nil,
                let json = try? JSONValue(
                    encoding: OutsideEventPayload(dogId: dogId, logId: id, activities: list, weather: weather))
            {
                state.pendingEvents.append(SyncEvent(id: id, kind: "outside", at: date, payload: json))
            }
        }
        requestSync()
    }

    func saveWeatherPlace(_ place: WeatherPlace?) {
        update { state in state.settings.weatherPlace = place }
        weatherNow = nil
        Task { await refreshWeather(force: true) }
    }

    /// Haalt het weer op (hoogstens elke 15 minuten), voor de plaats die je instelde.
    func refreshWeather(force: Bool = false) async {
        guard let place = state.settings.weatherPlace else {
            weatherNow = nil
            return
        }
        if !force, let current = weatherNow, Date().timeIntervalSince(current.fetchedAt) < 15 * 60 { return }
        if let fresh = try? await WeatherAPI().current(at: place) { weatherNow = fresh }
    }

    /// Zijn de AI-functies beschikbaar (aan en de app-sleutel ingevuld)?
    var aiAvailable: Bool {
        AppConfig.aiEnabled && !state.settings.appToken.isEmpty
    }

    /// De naam waarmee je op dit toestel wordt getoond, ook als je niets deelt.
    var myName: String { state.displayName ?? "" }

    func saveMyName(_ name: String) {
        let value = name.trimmingCharacters(in: .whitespaces)
        update { state in state.settings.userName = value.isEmpty ? nil : value }
    }

    func record(_ meal: MealStatus, outcome: Outcome) -> RetryDecision? {
        recordOutcome(itemId: meal.item.id, plannedAt: meal.plannedAt, outcome: outcome, attempt: meal.nextAttempt)
    }

    // MARK: Voeding

    func addIncident(_ result: FoodResult) {
        update { state in
            state.incidents.append(
                FoodIncident(id: UUID().uuidString, foodName: result.name, verdict: result.verdict, at: Date()))
        }
    }

    func saveCustomFood(id: String, name: String, ingredients: [String], result: FoodResult) {
        update { state in
            let food = CustomFood(id: id, name: name, ingredients: ingredients, result: result, createdAt: Date())
            state.customFoods.removeAll { $0.id == id }
            state.customFoods.append(food)
        }
    }

    func deleteCustomFood(id: String) {
        update { state in state.customFoods.removeAll { $0.id == id } }
    }

    func saveSettings(_ settings: AppSettings) {
        update { state in state.settings = settings }
    }
}

extension AppState {
    /// Houdt het bestand klein: oude logs, verlopen pogingen en verschuivingen vallen weg.
    fileprivate func pruned() -> AppState {
        var copy = self
        let now = Date()
        let keepFrom = now.addingTimeInterval(-30 * 24 * 3600)
        let today = TimeUtils.isoDate(now)
        for index in copy.dogs.indices {
            copy.dogs[index].logs.removeAll { $0.recordedAt < keepFrom }
            copy.dogs[index].incidents.removeAll { $0.at < keepFrom }
            copy.dogs[index].outside.removeAll { $0.at < keepFrom }
            copy.dogs[index].retries.removeAll { $0.retryAt < now.addingTimeInterval(-6 * 3600) }
            copy.dogs[index].overrides.removeAll { $0.date < today }
        }
        return copy
    }
}
