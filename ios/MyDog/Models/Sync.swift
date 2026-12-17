import Foundation

/// Los JSON-waarde, voor de profiel- en gebeurtenisgegevens die we met de server uitwisselen.
enum JSONValue: Codable, Equatable {
    case string(String)
    case number(Double)
    case bool(Bool)
    case object([String: JSONValue])
    case array([JSONValue])
    case null

    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() {
            self = .null
        } else if let value = try? c.decode(Bool.self) {
            self = .bool(value)
        } else if let value = try? c.decode(Double.self) {
            self = .number(value)
        } else if let value = try? c.decode(String.self) {
            self = .string(value)
        } else if let value = try? c.decode([JSONValue].self) {
            self = .array(value)
        } else {
            self = .object(try c.decode([String: JSONValue].self))
        }
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self {
        case .string(let value): try c.encode(value)
        case .number(let value): try c.encode(value)
        case .bool(let value): try c.encode(value)
        case .object(let value): try c.encode(value)
        case .array(let value): try c.encode(value)
        case .null: try c.encodeNil()
        }
    }

    subscript(key: String) -> JSONValue? {
        if case .object(let dict) = self { return dict[key] }
        return nil
    }

    var stringValue: String? {
        if case .string(let value) = self { return value }
        return nil
    }

    /// Zet een Codable-waarde om naar JSON (datums als milliseconden, zoals het opslagbestand).
    init<T: Encodable>(encoding value: T) throws {
        let data = try SyncCoding.encoder.encode(value)
        self = try SyncCoding.decoder.decode(JSONValue.self, from: data)
    }

    func decoded<T: Decodable>(_ type: T.Type = T.self) throws -> T {
        try SyncCoding.decoder.decode(type, from: SyncCoding.encoder.encode(self))
    }
}

enum SyncCoding {
    static let encoder: JSONEncoder = {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .custom { date, encoder in
            var container = encoder.singleValueContainer()
            try container.encode(Int64((date.timeIntervalSince1970 * 1000).rounded()))
        }
        return encoder
    }()

    static let decoder: JSONDecoder = {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .millisecondsSince1970
        return decoder
    }()
}

enum OutsideActivity: String, Codable, CaseIterable, Identifiable {
    case walk
    case pee
    case poop
    case other

    var id: String { rawValue }

    var label: String {
        switch self {
        case .walk: "Wandeling"
        case .pee: "Klein toilet"
        case .poop: "Groot toilet"
        case .other: "Even buiten"
        }
    }

    var symbol: String {
        switch self {
        case .walk: "figure.walk"
        case .pee: "drop.fill"
        case .poop: "leaf.fill"
        case .other: "tree.fill"
        }
    }

    /// Oudere versies kenden één waarde, ook "pee_poop".
    static func fromLegacy(_ value: String) -> [OutsideActivity] {
        switch value {
        case "pee_poop": [.pee, .poop]
        default: OutsideActivity(rawValue: value).map { [$0] } ?? [.other]
        }
    }

    /// "Wandeling, klein en groot toilet"; klein en groot toilet staan samen.
    static func summary(_ activities: [OutsideActivity]) -> String {
        let set = Set(activities)
        var parts: [String] = []
        if set.contains(.walk) { parts.append("wandeling") }
        if set.contains(.pee) && set.contains(.poop) {
            parts.append("klein en groot toilet")
        } else if set.contains(.pee) {
            parts.append("klein toilet")
        } else if set.contains(.poop) {
            parts.append("groot toilet")
        }
        if parts.isEmpty { return "Even buiten" }
        // Een toilet-samenstelling ("klein en groot") leest met een komma het prettigst.
        let combined = set.contains(.pee) && set.contains(.poop)
        let text = parts.count > 1 ? parts.joined(separator: combined ? ", " : " en ") : parts[0]
        return text.prefix(1).uppercased() + text.dropFirst()
    }

    /// De waarde voor oudere servers en apps die maar één soort kennen.
    static func legacyValue(_ activities: [OutsideActivity]) -> String {
        let set = Set(activities)
        if set.contains(.walk) { return "walk" }
        if set.contains(.pee) && set.contains(.poop) { return "pee_poop" }
        if set.contains(.pee) { return "pee" }
        if set.contains(.poop) { return "poop" }
        return "other"
    }
}

/// Een keer buiten geweest: wandeling, plas en/of poep, ook samen.
struct OutsideLog: Codable, Identifiable, Equatable {
    var id: String
    var at: Date
    var activities: [OutsideActivity]
    var byName: String?
    var byUserId: String?
    var weather: WeatherSnapshot?

    var summary: String { OutsideActivity.summary(activities) }
    var symbol: String { activities.first(where: { $0 != .other })?.symbol ?? OutsideActivity.other.symbol }

    init(
        id: String, at: Date, activities: [OutsideActivity], byName: String? = nil, byUserId: String? = nil,
        weather: WeatherSnapshot? = nil
    ) {
        self.id = id
        self.at = at
        self.activities = activities
        self.byName = byName
        self.byUserId = byUserId
        self.weather = weather
    }

    private enum CodingKeys: String, CodingKey { case id, at, activities, activity, byName, byUserId, weather }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        at = try c.decode(Date.self, forKey: .at)
        if let list = try c.decodeIfPresent([OutsideActivity].self, forKey: .activities) {
            activities = list
        } else {
            activities = OutsideActivity.fromLegacy(try c.decodeIfPresent(String.self, forKey: .activity) ?? "other")
        }
        byName = try c.decodeIfPresent(String.self, forKey: .byName)
        byUserId = try c.decodeIfPresent(String.self, forKey: .byUserId)
        weather = try c.decodeIfPresent(WeatherSnapshot.self, forKey: .weather)
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        try c.encode(at, forKey: .at)
        try c.encode(activities, forKey: .activities)
        try c.encodeIfPresent(byName, forKey: .byName)
        try c.encodeIfPresent(byUserId, forKey: .byUserId)
        try c.encodeIfPresent(weather, forKey: .weather)
    }
}

/// Verbinding met een gedeelde hond op de server. De geheime sleutel staat in de Keychain.
struct CloudLink: Codable, Equatable {
    var serverURL: String
    var userId: String
    var userName: String
    var dogId: String
    var role: String
    var pushToken: String?
}

struct HouseholdMember: Codable, Identifiable, Equatable {
    var userId: String
    var name: String
    var role: String
    var id: String { userId }
}

/// Een nog niet verstuurde gebeurtenis (maaltijd of buiten geweest).
struct SyncEvent: Codable, Identifiable, Equatable {
    var id: String
    var kind: String
    var at: Date
    var payload: JSONValue
}

/// Een gebeurtenis zoals de server die teruggeeft, inclusief wie het deed.
struct RemoteEvent: Decodable {
    var seq: Int
    var id: String
    var kind: String
    var at: Date
    var payload: JSONValue
    var userId: String
    var userName: String
}

/// De uitkomst van een maaltijd, met het nieuwe schema dat daaruit volgt, zodat andere toestellen
/// exact hetzelfde schema krijgen.
struct MealEventPayload: Codable {
    var dogId: String?
    var logId: String
    var scheduleItemId: String
    var mealType: MealType
    var itemLabel: String
    var plannedAt: Date
    var attempt: Int
    var outcome: Outcome
    var retry: Retry?
    var override: TimeOverride?
}

struct OutsideEventPayload: Codable {
    var dogId: String?
    var logId: String
    var activities: [OutsideActivity]
    /// Voor oudere servers en apps.
    var activity: String
    var weather: WeatherSnapshot?

    init(dogId: String?, logId: String, activities: [OutsideActivity], weather: WeatherSnapshot?) {
        self.dogId = dogId
        self.logId = logId
        self.activities = activities
        self.activity = OutsideActivity.legacyValue(activities)
        self.weather = weather
    }

    private enum CodingKeys: String, CodingKey { case dogId, logId, activities, activity, weather }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        dogId = try c.decodeIfPresent(String.self, forKey: .dogId)
        logId = try c.decode(String.self, forKey: .logId)
        let legacy = try c.decodeIfPresent(String.self, forKey: .activity) ?? "other"
        if let raw = try c.decodeIfPresent([String].self, forKey: .activities) {
            let list = raw.compactMap { OutsideActivity(rawValue: $0) }
            activities = list.isEmpty ? OutsideActivity.fromLegacy(legacy) : list
        } else {
            activities = OutsideActivity.fromLegacy(legacy)
        }
        activity = legacy
        weather = try c.decodeIfPresent(WeatherSnapshot.self, forKey: .weather)
    }
}

/// Eén hond in het gedeelde profiel van het gezin.
struct SharedDog: Codable, Equatable {
    var id: String
    var dog: Dog
    var schedule: [ScheduleItem]
}

/// Wat er in de gedeelde profiel-JSON staat: alle honden van het gezin met hun schema.
struct SharedProfile: Codable {
    var dogs: [SharedDog]

    init(dogs: [SharedDog]) { self.dogs = dogs }

    init(state: AppState) {
        dogs = state.dogs.map { SharedDog(id: $0.id, dog: $0.dog, schedule: $0.schedule) }
    }

    /// `fallbackId` is de oude gedeelde-hond-id, voor profielen van vóór het gezin met meerdere honden.
    static func decode(_ json: JSONValue, fallbackId: String) -> SharedProfile? {
        if let profile = try? json.decoded(SharedProfile.self), json["dogs"] != nil { return profile }
        struct Legacy: Decodable { var dog: Dog; var schedule: [ScheduleItem] }
        guard let legacy = try? json.decoded(Legacy.self) else { return nil }
        return SharedProfile(dogs: [SharedDog(id: fallbackId.lowercased(), dog: legacy.dog, schedule: legacy.schedule)])
    }
}

/// Een uitnodiging die via een link of code binnenkomt.
struct JoinInvite: Equatable, Identifiable {
    var code: String
    var serverURL: String?
    var id: String { code }
}
