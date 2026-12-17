import Foundation

struct DogFact: Codable, Identifiable {
    var id: String
    var text: String
    var topic: String
}

/// Het weetje van de dag: elke dag een ander, af en toe over het ras van je hond.
enum DailyFact {
    private static let facts: [DogFact] = {
        guard let url = Bundle.main.url(forResource: "facts", withExtension: "json"),
            let data = try? Data(contentsOf: url),
            let list = try? JSONDecoder().decode([DogFact].self, from: data)
        else { return [] }
        return list
    }()

    struct Item {
        var title: String
        var text: String
    }

    static func item(for date: Date, breed: BreedInfo?) -> Item? {
        let day = Int(TimeUtils.startOfDay(date).timeIntervalSince1970 / 86400)
        // Elke derde dag een weetje over het ras, de andere dagen een algemeen weetje.
        if let breed, !breed.fact.isEmpty, day % 3 == 0 {
            return Item(title: "Weetje over de \(breed.name)", text: breed.fact)
        }
        guard !facts.isEmpty else { return nil }
        // Een vaste volgorde per dag, die niet herhaalt voordat de lijst op is.
        let index = ((day * 7919) % facts.count + facts.count) % facts.count
        return Item(title: "Weetje van de dag", text: facts[index].text)
    }
}
