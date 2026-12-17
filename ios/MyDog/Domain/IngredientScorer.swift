import Foundation

/// Berekent een veiligheidsscore en een kwaliteitsscore voor zelf toegevoegde voeding op basis van
/// de ingrediëntenlijst. Werkt volledig offline. Dezelfde regels als IngredientScorer.kt.
enum IngredientScorer {
    private static let proteinWords = [
        "vlees", "gevogelte", "vis", "zalm", "kip", "rund", "lam", "eend", "kalkoen", "hert", "konijn", "meat",
        "poultry", "fish",
    ]

    private static let fillerWords = [
        "suiker", "zout", "kleurstof", "aroma", "conserveermiddel", "bijproduct", "bijproducten", "tarwe", "soja",
        "glucose", "melasse", "sugar", "salt", "by product", "wheat", "soy",
    ]

    static func score(name: String, ingredients: [String], knowledgeBase kb: FoodKnowledgeBase) -> FoodResult {
        let cleaned = ingredients.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        let all = cleaned.isEmpty ? [name] : cleaned

        var reasons: [String] = []
        var safety = 100
        var quality = 50
        var worst = Verdict.safe
        var unknownCount = 0
        var proteinCount = 0
        var vegetableCount = 0
        var fillerCount = 0

        for (index, ingredient) in all.enumerated() {
            let normalized = " " + FoodKnowledgeBase.normalize(ingredient)
            let entries = kb.findEntries(ingredient)
            let isProtein =
                entries.contains { $0.category == "protein" } || proteinWords.contains { normalized.contains(" \($0)") }
            let isFiller = fillerWords.contains { normalized.contains(" \($0)") }

            if entries.isEmpty && !isProtein && !isFiller { unknownCount += 1 }

            for entry in entries {
                switch entry.verdict {
                case .dangerous:
                    safety = min(safety, 10)
                    reasons.append("Bevat \(entry.displayName.lowercased()): \(entry.summary)")
                case .caution:
                    safety -= 15
                    reasons.append("Let op \(entry.displayName.lowercased()): \(entry.summary)")
                default:
                    break
                }
                if entry.verdict.severity > worst.severity { worst = entry.verdict }
                if entry.category == "vegetable" || entry.category == "fruit" { vegetableCount += 1 }
            }

            if isProtein {
                proteinCount += 1
                if index == 0 { quality += 20 }
            }
            if isFiller { fillerCount += 1 }
        }

        safety -= min(unknownCount * 3, 15)
        quality += min(max(proteinCount - 1, 0) * 5, 15)
        quality += min(vegetableCount * 3, 9)
        quality -= fillerCount * 8
        if worst == .dangerous { quality = min(quality, 10) }

        safety = min(max(safety, 0), 100)
        quality = min(max(quality, 0), 100)

        let verdict: Verdict =
            if worst == .dangerous || safety < 40 {
                .dangerous
            } else if safety < 75 {
                .caution
            } else {
                .safe
            }

        if proteinCount > 0 && quality >= 60 { reasons.append("Goede eiwitbron als hoofdingrediënt.") }
        if fillerCount > 0 {
            reasons.append("Bevat \(fillerCount) vulstof(fen) of toevoeging(en) zonder voedingswaarde.")
        }
        if unknownCount > 0 {
            reasons.append("\(unknownCount) ingrediënt(en) niet herkend; controleer het etiket zelf.")
        }

        let summary =
            switch verdict {
            case .dangerous: "Niet geven: dit bevat iets wat gevaarlijk is voor honden."
            case .caution: "Met mate geven: let op de genoemde ingrediënten."
            default: "Veilig voor je hond."
            }
        let portion =
            switch verdict {
            case .dangerous: "Niet geven."
            case .caution: "Alleen af en toe en in kleine hoeveelheden."
            default: "Houd snacks onder 10% van de dagelijkse voeding."
            }

        var unique: [String] = []
        for reason in reasons where !unique.contains(reason) { unique.append(reason) }

        return FoodResult(
            name: name.trimmingCharacters(in: .whitespaces), verdict: verdict, safetyScore: safety,
            qualityScore: quality, summary: summary, reasons: unique, portionAdvice: portion,
            seeVet: verdict == .dangerous, source: .local)
    }
}
