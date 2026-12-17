import Foundation

enum MealType: String, Codable, CaseIterable {
    case food = "FOOD"
    case water = "WATER"
}

enum AgeGroup: String, Codable, CaseIterable, Identifiable {
    case puppy = "PUPPY"
    case adult = "ADULT"
    case senior = "SENIOR"

    var id: String { rawValue }

    var shortLabel: String {
        switch self {
        case .puppy: "pup"
        case .adult: "volwassen"
        case .senior: "senior"
        }
    }

    var label: String {
        switch self {
        case .puppy: "Pup (< 1 jaar)"
        case .adult: "Volwassen"
        case .senior: "Senior (8+)"
        }
    }
}

struct Dog: Codable, Equatable {
    var name: String
    var breed: String = ""
    var weightKg: Double = 10
    var ageGroup: AgeGroup = .adult
    /// Gesteriliseerd of gecastreerd (nil = ja). Zulke honden hebben minder energie nodig.
    var neutered: Bool?
    /// Energie van het voer in kcal per 100 g (nil = droogvoer, 350).
    var foodKcalPer100g: Double?
}

/// Een vast moment in het dagschema, zoals "Ontbijt 07:30".
struct ScheduleItem: Codable, Identifiable, Equatable {
    var id: String
    var type: MealType
    var hour: Int
    var minute: Int
    var label: String
    var amount: String = ""
    var enabled: Bool = true
    /// Gewicht van de portie in gram, voor het voedingsadvies (alleen bij eten).
    var grams: Int?
}

enum Outcome: String, Codable {
    case eaten = "EATEN"
    case partial = "PARTIAL"
    case refused = "REFUSED"
}

/// Wat er gebeurde bij één poging (de geplande maaltijd of een nieuwe poging).
struct FeedingLog: Codable, Identifiable, Equatable {
    var id: String
    var scheduleItemId: String
    var type: MealType
    /// Het oorspronkelijk geplande moment van deze maaltijd.
    var plannedAt: Date
    var recordedAt: Date
    var outcome: Outcome
    /// 1 = de geplande maaltijd, 2 = eerste nieuwe poging, enz.
    var attempt: Int
    /// Wie dit invulde, als de hond met anderen gedeeld wordt.
    var byName: String?
    var byUserId: String?
}

/// Een automatisch berekende nieuwe poging na een geweigerde maaltijd.
struct Retry: Codable, Identifiable, Equatable {
    var id: String
    var scheduleItemId: String
    var type: MealType
    var originalPlannedAt: Date
    var retryAt: Date
    var attempt: Int
}

/// Een eenmalige verschuiving van een schema-item op één dag (ISO-datum "yyyy-MM-dd").
struct TimeOverride: Codable, Equatable {
    var scheduleItemId: String
    var date: String
    var hour: Int
    var minute: Int
    var reason: String
}

enum Verdict: String, Codable {
    case safe
    case caution
    case dangerous
    case unknown

    /// Hoe hoger, hoe gevaarlijker.
    var severity: Int {
        switch self {
        case .safe: 0
        case .unknown: 1
        case .caution: 2
        case .dangerous: 3
        }
    }
}

enum ResultSource: String, Codable {
    case local = "LOCAL"
    case ai = "AI"
}

struct FoodResult: Codable, Equatable {
    var name: String
    var verdict: Verdict
    var safetyScore: Int
    var qualityScore: Int
    var summary: String
    var reasons: [String]
    var portionAdvice: String
    var seeVet: Bool = false
    var source: ResultSource = .local
}

struct CustomFood: Codable, Identifiable, Equatable {
    var id: String
    var name: String
    var ingredients: [String]
    var result: FoodResult
    var createdAt: Date
}

/// De eigenaar gaf aan dat de hond iets at dat niet (helemaal) veilig is.
struct FoodIncident: Codable, Identifiable, Equatable {
    var id: String
    var foodName: String
    var verdict: Verdict
    var at: Date
}

struct AppSettings: Codable, Equatable {
    var backendUrl: String = ""
    var appToken: String = ""
    /// Jouw naam op dit toestel, ook als je niets deelt.
    var userName: String?
    /// De plaats waarvoor het weer getoond wordt (alleen op dit toestel).
    var weatherPlace: WeatherPlace?
}

/// Alles wat bij één hond hoort: gegevens, schema en wat er ingevuld is.
struct DogData: Codable, Identifiable, Equatable {
    var id: String
    var dog: Dog
    var schedule: [ScheduleItem] = []
    var logs: [FeedingLog] = []
    var retries: [Retry] = []
    var overrides: [TimeOverride] = []
    var incidents: [FoodIncident] = []
    var outside: [OutsideLog] = []

    static func newId() -> String { UUID().uuidString.lowercased() }
}

/// De bewaarde status. Er kunnen meerdere honden zijn; `dog`, `schedule`, `logs`, enz. zijn de gegevens
/// van de hond die nu gekozen is, zodat de rest van de app met één hond tegelijk kan rekenen.
struct AppState: Codable, Equatable {
    var dogs: [DogData] = []
    var activeDogId: String?
    var customFoods: [CustomFood] = []
    var settings = AppSettings()

    // Delen met het gezin
    var cloud: CloudLink?
    var members: [HouseholdMember] = []
    var pendingEvents: [SyncEvent] = []
    var eventCursor = 0
    var profileVersion = 0
    var profileDirty = false
    var lastSyncAt: Date?

    init() {}

    /// Wie je bent: de naam in de gedeelde groep, anders de naam die je zelf invulde.
    var displayName: String? {
        if let name = cloud?.userName, !name.isEmpty { return name }
        if let name = settings.userName, !name.isEmpty { return name }
        return nil
    }

    // MARK: De gekozen hond

    var activeIndex: Int? {
        if let id = activeDogId, let index = dogs.firstIndex(where: { $0.id == id }) { return index }
        return dogs.isEmpty ? nil : 0
    }

    var active: DogData? { activeIndex.map { dogs[$0] } }

    var dog: Dog? {
        get { active?.dog }
        set {
            guard let value = newValue else { return }
            if let index = activeIndex {
                dogs[index].dog = value
            } else {
                let created = DogData(id: DogData.newId(), dog: value)
                dogs.append(created)
                activeDogId = created.id
            }
        }
    }

    var schedule: [ScheduleItem] {
        get { active?.schedule ?? [] }
        set { if let index = activeIndex { dogs[index].schedule = newValue } }
    }

    var logs: [FeedingLog] {
        get { active?.logs ?? [] }
        set { if let index = activeIndex { dogs[index].logs = newValue } }
    }

    var retries: [Retry] {
        get { active?.retries ?? [] }
        set { if let index = activeIndex { dogs[index].retries = newValue } }
    }

    var overrides: [TimeOverride] {
        get { active?.overrides ?? [] }
        set { if let index = activeIndex { dogs[index].overrides = newValue } }
    }

    var incidents: [FoodIncident] {
        get { active?.incidents ?? [] }
        set { if let index = activeIndex { dogs[index].incidents = newValue } }
    }

    var outside: [OutsideLog] {
        get { active?.outside ?? [] }
        set { if let index = activeIndex { dogs[index].outside = newValue } }
    }

    /// Dezelfde status, maar met een andere hond als gekozen hond.
    func focused(on id: String) -> AppState {
        var copy = self
        if dogs.contains(where: { $0.id == id }) { copy.activeDogId = id }
        return copy
    }

    // MARK: Bewaren en lezen

    private enum CodingKeys: String, CodingKey {
        case dogs, activeDogId, customFoods, settings, cloud, members, pendingEvents, eventCursor
        case profileVersion, profileDirty, lastSyncAt
        // Het oude formaat met één hond.
        case dog, schedule, logs, retries, overrides, incidents, outside
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        customFoods = try c.decodeIfPresent([CustomFood].self, forKey: .customFoods) ?? []
        settings = try c.decodeIfPresent(AppSettings.self, forKey: .settings) ?? AppSettings()
        cloud = try c.decodeIfPresent(CloudLink.self, forKey: .cloud)
        members = try c.decodeIfPresent([HouseholdMember].self, forKey: .members) ?? []
        pendingEvents = try c.decodeIfPresent([SyncEvent].self, forKey: .pendingEvents) ?? []
        eventCursor = try c.decodeIfPresent(Int.self, forKey: .eventCursor) ?? 0
        profileVersion = try c.decodeIfPresent(Int.self, forKey: .profileVersion) ?? 0
        profileDirty = try c.decodeIfPresent(Bool.self, forKey: .profileDirty) ?? false
        lastSyncAt = try c.decodeIfPresent(Date.self, forKey: .lastSyncAt)
        activeDogId = try c.decodeIfPresent(String.self, forKey: .activeDogId)

        if let list = try c.decodeIfPresent([DogData].self, forKey: .dogs) {
            dogs = list
        } else if let legacyDog = try c.decodeIfPresent(Dog.self, forKey: .dog) {
            // Bestanden van voor het gezin met meerdere honden: één hond met alles wat erbij hoort.
            let id = cloud?.dogId.lowercased() ?? DogData.newId()
            dogs = [
                DogData(
                    id: id, dog: legacyDog,
                    schedule: try c.decodeIfPresent([ScheduleItem].self, forKey: .schedule) ?? [],
                    logs: try c.decodeIfPresent([FeedingLog].self, forKey: .logs) ?? [],
                    retries: try c.decodeIfPresent([Retry].self, forKey: .retries) ?? [],
                    overrides: try c.decodeIfPresent([TimeOverride].self, forKey: .overrides) ?? [],
                    incidents: try c.decodeIfPresent([FoodIncident].self, forKey: .incidents) ?? [],
                    outside: try c.decodeIfPresent([OutsideLog].self, forKey: .outside) ?? [])
            ]
            activeDogId = id
        }
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(dogs, forKey: .dogs)
        try c.encodeIfPresent(activeDogId, forKey: .activeDogId)
        try c.encode(customFoods, forKey: .customFoods)
        try c.encode(settings, forKey: .settings)
        try c.encodeIfPresent(cloud, forKey: .cloud)
        try c.encode(members, forKey: .members)
        try c.encode(pendingEvents, forKey: .pendingEvents)
        try c.encode(eventCursor, forKey: .eventCursor)
        try c.encode(profileVersion, forKey: .profileVersion)
        try c.encode(profileDirty, forKey: .profileDirty)
        try c.encodeIfPresent(lastSyncAt, forKey: .lastSyncAt)
    }

    /// Een redelijk startschema; pups krijgen drie maaltijden per dag.
    static func defaultSchedule(for dog: Dog) -> [ScheduleItem] {
        let portion = FeedingAdvisor.portionGrams(for: dog, meals: dog.ageGroup == .puppy ? 3 : 2)
        let meals: [ScheduleItem] =
            dog.ageGroup == .puppy
            ? [
                ScheduleItem(id: "breakfast", type: .food, hour: 7, minute: 30, label: "Ontbijt", grams: portion),
                ScheduleItem(id: "lunch", type: .food, hour: 12, minute: 30, label: "Middagmaal", grams: portion),
                ScheduleItem(id: "dinner", type: .food, hour: 17, minute: 30, label: "Avondeten", grams: portion),
            ]
            : [
                ScheduleItem(id: "breakfast", type: .food, hour: 7, minute: 30, label: "Ontbijt", grams: portion),
                ScheduleItem(id: "dinner", type: .food, hour: 18, minute: 0, label: "Avondeten", grams: portion),
            ]
        let water = [
            ScheduleItem(id: "water-morning", type: .water, hour: 9, minute: 0, label: "Water verversen"),
            ScheduleItem(id: "water-afternoon", type: .water, hour: 14, minute: 0, label: "Water"),
            ScheduleItem(id: "water-evening", type: .water, hour: 20, minute: 30, label: "Water"),
        ]
        return (meals + water).sorted { $0.hour * 60 + $0.minute < $1.hour * 60 + $1.minute }
    }
}
