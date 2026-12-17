import Foundation

enum HealthLevel: String {
    case healthy = "Gezond"
    case moderate = "Gematigd"
    case unhealthy = "Ongezond"
    case bad = "Slecht"
}

enum TipKind {
    case good
    case advice
    case warning
}

struct Tip: Identifiable, Equatable {
    var title: String
    var text: String
    var kind: TipKind
    var id: String { title }
}

struct HealthReport {
    var level: HealthLevel
    var score: Int
    var headline: String
    var tips: [Tip]
    var hasData: Bool
}

/// Leidt een status af uit de laatste 48 uur aan maaltijden, drinkbeurten en voedselincidenten.
/// Een hulpmiddel voor de eigenaar, geen diagnose. Dezelfde regels als HealthEvaluator.kt.
enum HealthEvaluator {
    private static let windowHours: Double = 48
    private static let incidentWindowHours: Double = 72

    static func evaluate(_ state: AppState, now: Date) -> HealthReport {
        let windowStart = now.addingTimeInterval(-windowHours * 3600)
        let recent = state.logs.filter { !($0.recordedAt < windowStart) && !(now < $0.recordedAt) }
        let incidents = state.incidents.filter { !($0.at < now.addingTimeInterval(-incidentWindowHours * 3600)) }

        if recent.isEmpty && incidents.isEmpty {
            return HealthReport(
                level: .healthy, score: 100,
                headline: "Nog geen gegevens. Vul na elke maaltijd in hoe het ging.",
                tips: generalTips(state, now: now), hasData: false)
        }

        var score = 100
        var tips: [Tip] = []

        // Per maaltijd telt de laatste poging.
        let grouped = Dictionary(grouping: recent) { "\($0.scheduleItemId)|\(TimeUtils.isoDate($0.plannedAt))" }
        let finals = grouped.values.compactMap { logs in logs.max { $0.attempt < $1.attempt } }

        func count(_ type: MealType, _ outcome: Outcome, lateOnly: Bool = false) -> Int {
            finals.filter { $0.type == type && $0.outcome == outcome && (!lateOnly || $0.attempt > 1) }.count
        }
        let foodRefused = count(.food, .refused)
        let foodPartial = count(.food, .partial)
        let foodLate = count(.food, .eaten, lateOnly: true)
        let waterRefused = count(.water, .refused)
        let waterPartial = count(.water, .partial)

        score -= foodRefused * 18 + foodPartial * 8 + foodLate * 4 + waterRefused * 8 + waterPartial * 3

        if foodRefused + foodPartial + foodLate > 0 {
            tips.append(
                Tip(
                    title: "Eetlust stimuleren",
                    text: "Zet het eten 15 tot 20 minuten neer en neem het daarna weg. Geef tussendoor geen snacks, "
                        + "dan heeft je hond meer honger bij de volgende poging. Een beetje lauw water over de brokken helpt soms.",
                    kind: .advice))
        }
        if foodPartial > 0 {
            tips.append(
                Tip(
                    title: "Kleinere porties",
                    text: "Je hond eet regelmatig maar een deel. Controleer of de portie past bij het gewicht en de activiteit.",
                    kind: .advice))
        }
        if waterRefused + waterPartial > 0 {
            tips.append(
                Tip(
                    title: "Drinken aanmoedigen",
                    text: "Ververs het water, maak de bak schoon of probeer een andere bak. Wat water door het voer mengen helpt ook.",
                    kind: .advice))
        }

        for incident in incidents {
            switch incident.verdict {
            case .dangerous:
                score -= 35
                tips.append(
                    Tip(
                        title: "Mogelijk giftig: \(incident.foodName)",
                        text: "Je gaf aan dat je hond \(incident.foodName.lowercased()) at. Bel je dierenarts, ook als je nog niets merkt.",
                        kind: .warning))
            case .caution:
                score -= 10
                tips.append(
                    Tip(
                        title: "Let op na \(incident.foodName)",
                        text: "Houd je hond de komende uren in de gaten voor braken, diarree of lusteloosheid.",
                        kind: .advice))
            default:
                break
            }
        }

        // Hoe lang heeft de hond al niets gegeten?
        let hasFoodSchedule = state.schedule.contains { $0.type == .food && $0.enabled }
        let lastAte = state.logs.filter { $0.type == .food && $0.outcome != .refused }.map(\.recordedAt).max()
        let trackingSince = state.logs.map(\.recordedAt).min()
        let puppy = state.dog?.ageGroup == .puppy
        let alarmHours = puppy ? 12 : 24
        var forceBad = false

        if hasFoodSchedule, let trackingSince {
            let reference = lastAte ?? trackingSince
            let hoursWithoutFood = Int(now.timeIntervalSince(reference) / 3600)
            if hoursWithoutFood >= alarmHours && (lastAte != nil || foodRefused > 0) {
                forceBad = true
                tips.append(
                    Tip(
                        title: "Al \(hoursWithoutFood) uur niet gegeten",
                        text: puppy
                            ? "Een pup die een halve dag niet eet, moet naar de dierenarts. Bel vandaag nog."
                            : "Eet je hond langer dan een dag niet, neem dan contact op met je dierenarts.",
                        kind: .warning))
            } else if hoursWithoutFood >= alarmHours * 2 / 3 && lastAte != nil {
                score -= 15
            }
        }

        score = min(max(score, 0), 100)
        let level: HealthLevel =
            if forceBad {
                .bad
            } else if score >= 80 {
                .healthy
            } else if score >= 60 {
                .moderate
            } else if score >= 40 {
                .unhealthy
            } else {
                .bad
            }
        if forceBad { score = min(score, 35) }

        if level == .bad && !tips.contains(where: { $0.title.hasPrefix("Al ") }) {
            tips.append(
                Tip(
                    title: "Contacteer je dierenarts",
                    text: "Zie je braken, diarree, lusteloosheid of weigert je hond blijvend eten of water? Bel je dierenarts.",
                    kind: .warning))
        }
        if level == .healthy {
            tips.insert(
                Tip(title: "Goed bezig", text: "Je hond eet en drinkt volgens schema. Houd dit ritme vast.", kind: .good),
                at: 0)
        }

        let headline =
            switch level {
            case .healthy: "Alles ziet er goed uit."
            case .moderate: "Kleine aandachtspunten, houd het in de gaten."
            case .unhealthy: "Je hond eet of drinkt minder dan normaal."
            case .bad: "Je hond heeft nu extra zorg nodig."
            }

        var unique: [Tip] = []
        for tip in tips + generalTips(state, now: now) where !unique.contains(where: { $0.title == tip.title }) {
            unique.append(tip)
        }
        return HealthReport(level: level, score: score, headline: headline, tips: unique, hasData: true)
    }

    private static func nutritionTips(_ state: AppState, now: Date) -> [Tip] {
        guard let dog = state.dog, let assessment = FeedingAdvisor.assess(state, now: now) else { return [] }
        var tips: [Tip] = []
        let need = assessment.need
        switch assessment.verdict {
        case .tooLittle:
            tips.append(
                Tip(
                    title: "Schema geeft te weinig voer",
                    text: "Er staat \(assessment.plannedGrams ?? 0) g per dag gepland, terwijl \(dog.name) bij \(Self.kg(dog.weightKg)) en deze leeftijd ongeveer \(need.grams) g nodig heeft. Pas de porties aan in het tabblad Schema.",
                    kind: .advice))
        case .tooMuch:
            tips.append(
                Tip(
                    title: "Schema geeft te veel voer",
                    text: "Er staat \(assessment.plannedGrams ?? 0) g per dag gepland, terwijl \(dog.name) ongeveer \(need.grams) g nodig heeft. Te veel eten geeft overgewicht; verlaag de porties of tel snacks mee.",
                    kind: .warning))
        default:
            break
        }
        if let ratio = FeedingAdvisor.recentIntakeRatio(state, now: now) {
            if ratio < 0.8 {
                tips.append(
                    Tip(
                        title: "De laatste dagen te weinig gegeten",
                        text: "Gisteren en eergisteren at \(dog.name) gemiddeld \(Int(ratio * 100))% van wat nodig is. Houd het in de gaten en bel je dierenarts als dit aanhoudt.",
                        kind: .warning))
            } else if ratio > 1.2 {
                tips.append(
                    Tip(
                        title: "De laatste dagen te veel gegeten",
                        text: "Gisteren en eergisteren kreeg \(dog.name) gemiddeld \(Int(ratio * 100))% van wat nodig is. Verlaag de porties of tel snacks mee.",
                        kind: .advice))
            }
        }
        if let info = BreedCatalog.shared.find(dog.breed), let status = info.weightStatus(for: dog.weightKg),
            dog.ageGroup != .puppy
        {
            switch status {
            case .below:
                tips.append(
                    Tip(
                        title: "Gewicht onder het gemiddelde voor het ras",
                        text: "\(info.name)s wegen meestal \(info.weightRangeText). Laat je dierenarts de conditie van \(dog.name) beoordelen.",
                        kind: .advice))
            case .above:
                tips.append(
                    Tip(
                        title: "Gewicht boven het gemiddelde voor het ras",
                        text: "\(info.name)s wegen meestal \(info.weightRangeText). Vraag je dierenarts of \(dog.name) wat moet afvallen; dat kan bij grote honden ook gewoon een zwaar gebouwde hond zijn.",
                        kind: .advice))
            case .normal:
                break
            }
        }
        return tips
    }

    private static func kg(_ value: Double) -> String { String(format: "%g kg", value) }

    private static func generalTips(_ state: AppState, now: Date) -> [Tip] {
        guard let dog = state.dog else { return [] }
        let waterMl = Int(dog.weightKg * 50)
        var tips = nutritionTips(state, now: now) + [
            Tip(
                title: "Water",
                text: "\(dog.name) heeft ongeveer \(waterMl) ml water per dag nodig. Zorg dat er altijd vers water staat.",
                kind: .good)
        ]
        switch dog.ageGroup {
        case .puppy:
            tips.append(
                Tip(title: "Pup", text: "Pups eten best drie tot vier kleine maaltijden per dag op vaste tijden.", kind: .good))
        case .senior:
            tips.append(
                Tip(
                    title: "Senior",
                    text: "Oudere honden eten soms minder. Lauw voer ruikt sterker en maakt het aantrekkelijker.",
                    kind: .good))
        case .adult:
            break
        }
        return tips
    }
}
