import Foundation

struct NumRange: Codable, Equatable {
    var min: Double
    var max: Double

    func text(unit: String) -> String {
        let low = Self.format(min)
        let high = Self.format(max)
        return low == high ? "\(low) \(unit)" : "\(low) tot \(high) \(unit)"
    }

    private static func format(_ value: Double) -> String {
        value.rounded() == value ? String(Int(value)) : String(format: "%.1f", value).replacingOccurrences(of: ".", with: ",")
    }
}

enum WeightStatus {
    case below
    case normal
    case above
}

/// Eén ras uit shared/breeds.json.
struct BreedInfo: Codable, Identifiable, Equatable {
    var id: String
    var name: String
    var aliases: [String]
    var group: String
    var size: String
    var weightKg: NumRange
    var heightCm: NumRange
    var lifespanYears: NumRange
    var origin: String
    var temperament: [String]
    var energy: Int
    var exerciseMinutes: Int
    var grooming: Int
    var shedding: Int
    var trainability: Int
    var goodWithKids: Int
    var barking: Int
    var apartmentFriendly: Bool
    var healthNotes: [String]
    var fact: String

    var weightRangeText: String { weightKg.text(unit: "kg") }

    /// Valt het gewicht ruim buiten wat voor dit ras gebruikelijk is? Individuele honden wijken af, dus met marge.
    func weightStatus(for kg: Double) -> WeightStatus? {
        guard group != "Kruising/onbekend" else { return nil }
        if kg < weightKg.min * 0.85 { return .below }
        if kg > weightKg.max * 1.15 { return .above }
        return .normal
    }
}

/// Alle rassen om uit te kiezen en in te zoeken, offline.
final class BreedCatalog {
    static let shared = BreedCatalog()

    let breeds: [BreedInfo]
    private let searchKeys: [(breed: BreedInfo, keys: [String])]

    init(bundle: Bundle = .main) {
        var list: [BreedInfo] = []
        if let url = bundle.url(forResource: "breeds", withExtension: "json"),
            let data = try? Data(contentsOf: url),
            let decoded = try? JSONDecoder().decode([BreedInfo].self, from: data)
        {
            list = decoded
        }
        breeds = list.sorted { $0.name.compare($1.name, locale: Locale(identifier: "nl")) == .orderedAscending }
        searchKeys = breeds.map { ($0, ([$0.name] + $0.aliases).map(FoodKnowledgeBase.normalize)) }
    }

    /// Zoekt het ras dat bij een opgeslagen naam hoort.
    func find(_ name: String) -> BreedInfo? {
        let key = FoodKnowledgeBase.normalize(name)
        guard !key.isEmpty else { return nil }
        return searchKeys.first { $0.keys.contains(key) }?.breed
    }

    /// Zoekt op naam en bijnamen: begin van de naam eerst, dan delen van woorden, dan met typfouten.
    func search(_ query: String) -> [BreedInfo] {
        let q = FoodKnowledgeBase.normalize(query)
        guard !q.isEmpty else { return breeds }

        var scored: [(BreedInfo, Int)] = []
        for (breed, keys) in searchKeys {
            var best: Int?
            for (index, key) in keys.enumerated() {
                let words = key.split(separator: " ").map(String.init)
                var score: Int?
                if key == q {
                    score = 0
                } else if key.hasPrefix(q) {
                    score = 1
                } else if words.contains(where: { $0.hasPrefix(q) }) {
                    score = 2
                } else if key.contains(q) {
                    score = 3
                } else if q.count >= 4 {
                    let allowed = TextMatch.allowedErrors(for: q.count)
                    let close = words.contains { word in
                        word.count >= 4 && abs(word.count - q.count) <= 2 && TextMatch.distance(q, word) <= allowed
                    }
                    if close { score = 4 }
                }
                if let score {
                    let adjusted = score * 2 + (index == 0 ? 0 : 1)
                    best = min(best ?? adjusted, adjusted)
                }
            }
            if let best { scored.append((breed, best)) }
        }
        return scored.sorted { $0.1 < $1.1 }.map(\.0)
    }
}
