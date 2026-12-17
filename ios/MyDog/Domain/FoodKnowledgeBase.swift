import Foundation

/// Eén voedingsmiddel uit shared/foods.json.
struct FoodEntry: Codable, Identifiable {
    var id: String
    var names: [String]
    var category: String
    var verdict: Verdict
    var safety: Int
    var quality: Int
    var summary: String
    var reasons: [String]
    var portion: String

    var displayName: String {
        guard let first = names.first else { return id }
        return first.prefix(1).uppercased() + first.dropFirst()
    }

    func toResult() -> FoodResult {
        FoodResult(
            name: displayName, verdict: verdict, safetyScore: safety, qualityScore: quality,
            summary: summary, reasons: reasons, portionAdvice: portion,
            seeVet: verdict == .dangerous, source: .local)
    }
}

/// Lokale kennisbank: werkt zonder internet en is altijd de eerste stap.
/// Dezelfde zoekregels als FoodKnowledgeBase.kt in de Android-app.
struct FoodKnowledgeBase {
    let entries: [FoodEntry]

    private struct Match {
        let entry: FoodEntry
        let start: Int
        let end: Int
        var length: Int { end - start }
    }

    static func load(bundle: Bundle = .main) -> FoodKnowledgeBase {
        guard let url = bundle.url(forResource: "foods", withExtension: "json"),
            let data = try? Data(contentsOf: url),
            let entries = try? JSONDecoder().decode([FoodEntry].self, from: data)
        else { return FoodKnowledgeBase(entries: []) }
        return FoodKnowledgeBase(entries: entries)
    }

    private static let allowed = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyz0123456789")

    /// Kleine letters, zonder accenten en leestekens.
    static func normalize(_ text: String) -> String {
        let folded = text.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "nl"))
            .lowercased()
        let mapped = folded.unicodeScalars.map { scalar -> Character in
            allowed.contains(scalar) ? Character(scalar) : " "
        }
        return String(mapped)
            .split(separator: " ", omittingEmptySubsequences: true)
            .joined(separator: " ")
    }

    /// Alle voedingsmiddelen die in de tekst voorkomen. Kortere treffers binnen een langere vallen weg.
    func findEntries(_ text: String) -> [FoodEntry] {
        // "theelepel" en "theekop" gaan over thee-gerei, niet over thee.
        let query = Self.normalize(text).split(separator: " ")
            .filter { !$0.hasPrefix("theelepel") && !$0.hasPrefix("theekop") && !$0.hasPrefix("theeglas") }
            .joined(separator: " ")
        if query.isEmpty { return [] }
        let padded = " \(query) "

        var matches: [Match] = []
        for entry in entries {
            for rawName in entry.names {
                let name = Self.normalize(rawName)
                if name.isEmpty { continue }
                // Korte namen enkel als los woord, langere aan het begin van een woord.
                let needle = name.count <= 3 ? " \(name) " : " \(name)"
                if let range = padded.range(of: needle) {
                    let start = padded.distance(from: padded.startIndex, to: range.lowerBound)
                    matches.append(Match(entry: entry, start: start, end: start + needle.count))
                }
            }
        }

        let kept = matches.filter { match in
            !matches.contains { other in
                other.entry.id != match.entry.id && other.start <= match.start && other.end >= match.end
                    && other.length > match.length
            }
        }

        var best: [String: Match] = [:]
        for match in kept where (best[match.entry.id]?.length ?? -1) < match.length {
            best[match.entry.id] = match
        }
        return best.values.sorted { $0.start < $1.start }.map(\.entry)
    }

    /// Beoordeelt een vrije vraag of naam. Bij meerdere treffers telt het gevaarlijkste ingrediënt.
    func lookup(_ text: String) -> FoodResult? {
        let found = findEntries(text)
        guard let first = found.first else { return nil }
        if found.count == 1 { return first.toResult() }

        let worst = found.max { a, b in
            (a.verdict.severity * 1000 + (100 - a.safety)) < (b.verdict.severity * 1000 + (100 - b.safety))
        } ?? first
        let allSafe = found.allSatisfy { $0.verdict == .safe }
        return FoodResult(
            name: found.map(\.displayName).joined(separator: " + "),
            verdict: worst.verdict,
            safetyScore: found.map(\.safety).min() ?? worst.safety,
            qualityScore: found.map(\.quality).reduce(0, +) / found.count,
            summary: allSafe ? "Al deze ingrediënten zijn veilig voor je hond." : worst.summary,
            reasons: found.map { "\($0.displayName): \($0.summary)" },
            portionAdvice: worst.portion,
            seeVet: worst.verdict == .dangerous,
            source: .local)
    }

    private static let stopwords: Set<String> = [
        "mag", "mijn", "hond", "honden", "de", "het", "een", "eten", "geven", "kan", "dit", "van", "met", "zonder",
        "stukje", "beetje", "ook", "hij", "zij", "eet", "wel", "niet", "dat", "dan", "voor", "bij", "wat", "wie",
        "kunnen", "mogen", "gezond", "slecht", "veilig", "puppy", "pup", "hondje", "snoepje", "lekker",
    ]

    /// Voedingsmiddelen die lijken op wat er getypt is ("banaat" → banaan), voor "Bedoelde je ...?".
    /// De beste eerst: eerst de minste fouten, dan de langste gelijke beginletters. Alleen zonder exacte treffer.
    func suggestions(_ text: String, limit: Int = 3) -> [FoodEntry] {
        let tokens = Self.normalize(text).split(separator: " ").map(String.init)
            .filter { $0.count >= 4 && !Self.stopwords.contains($0) }
        guard !tokens.isEmpty else { return [] }

        struct Candidate {
            var entry: FoodEntry
            var distance: Int
            var prefix: Int
            var length: Int
        }
        var best: [String: Candidate] = [:]
        for entry in entries {
            for rawName in entry.names {
                let words = Self.normalize(rawName).split(separator: " ").map(String.init)
                for word in words where word.count >= 4 {
                    for token in tokens {
                        // Alleen woorden van ongeveer dezelfde lengte vergelijken.
                        guard abs(token.count - word.count) <= 2 else { continue }
                        let allowed = TextMatch.allowedErrors(for: min(token.count, word.count))
                        let distance = TextMatch.distance(token, word)
                        guard distance > 0, distance <= allowed else { continue }
                        let prefix = zip(token, word).prefix { $0 == $1 }.count
                        let candidate = Candidate(entry: entry, distance: distance, prefix: prefix, length: word.count)
                        if let old = best[entry.id],
                            (old.distance, -old.prefix, old.length) <= (distance, -prefix, word.count)
                        {
                            continue
                        }
                        best[entry.id] = candidate
                    }
                }
            }
        }
        return best.values
            .sorted { ($0.distance, -$0.prefix, $0.length) < ($1.distance, -$1.prefix, $1.length) }
            .prefix(limit)
            .map(\.entry)
    }

    func suggest(_ text: String) -> FoodEntry? { suggestions(text, limit: 1).first }
}
