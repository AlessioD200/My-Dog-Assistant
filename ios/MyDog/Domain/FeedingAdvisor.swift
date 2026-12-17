import Foundation

enum FeedingVerdict {
    case tooLittle
    case good
    case tooMuch

    var label: String {
        switch self {
        case .tooLittle: "Te weinig"
        case .good: "Goed"
        case .tooMuch: "Te veel"
        }
    }
}

struct DailyNeed {
    var kcal: Int
    /// Gram voer per dag bij de energiedichtheid van het voer.
    var grams: Int
    var gramsLow: Int
    var gramsHigh: Int
}

struct FeedingAssessment {
    var need: DailyNeed
    /// Wat er in het schema staat, in gram per dag (nil als er geen hoeveelheden zijn ingesteld).
    var plannedGrams: Int?
    var plannedRatio: Double?
    var verdict: FeedingVerdict?
    /// Wat vandaag al gegeten is, in gram.
    var eatenTodayGrams: Int
}

/// Rekent uit hoeveel voer een hond per dag nodig heeft en of het schema daarbij past.
/// Basis: rustenergie (70 × kg^0,75) maal een factor voor leeftijd en sterilisatie, zoals gangbaar bij
/// diëtisten (NRC/FEDIAF). Een richtlijn, geen voorschrift: activiteit, ras en conditie tellen ook mee.
enum FeedingAdvisor {
    static let defaultKcalPer100g = 350.0
    /// Binnen 15% van het advies noemen we goed.
    static let tolerance = 0.15

    static func energyFactor(for dog: Dog) -> Double {
        switch dog.ageGroup {
        case .puppy: 2.0
        case .adult: (dog.neutered ?? true) ? 1.6 : 1.8
        case .senior: (dog.neutered ?? true) ? 1.4 : 1.6
        }
    }

    static func dailyNeed(for dog: Dog) -> DailyNeed {
        let rer = 70 * pow(max(dog.weightKg, 0.5), 0.75)
        let kcal = rer * energyFactor(for: dog)
        let density = max(dog.foodKcalPer100g ?? defaultKcalPer100g, 30) / 100
        let grams = kcal / density
        return DailyNeed(
            kcal: Int(kcal.rounded()), grams: Int(grams.rounded()),
            gramsLow: Int((grams * (1 - tolerance)).rounded()), gramsHigh: Int((grams * (1 + tolerance)).rounded()))
    }

    /// Gram per maaltijd, afgerond op 5.
    static func portionGrams(for dog: Dog, meals: Int) -> Int {
        let each = Double(dailyNeed(for: dog).grams) / Double(max(meals, 1))
        return Int((each / 5).rounded()) * 5
    }

    static func assess(_ state: AppState, now: Date) -> FeedingAssessment? {
        guard let dog = state.dog else { return nil }
        let need = dailyNeed(for: dog)
        let foods = state.schedule.filter { $0.enabled && $0.type == .food }
        let withGrams = foods.compactMap(\.grams)
        let planned = withGrams.isEmpty ? nil : withGrams.reduce(0, +)
        let ratio = planned.map { Double($0) / Double(max(need.grams, 1)) }
        let verdict = ratio.map { ratio -> FeedingVerdict in
            ratio < 1 - tolerance ? .tooLittle : (ratio > 1 + tolerance ? .tooMuch : .good)
        }
        return FeedingAssessment(
            need: need, plannedGrams: planned, plannedRatio: ratio, verdict: verdict,
            eatenTodayGrams: eatenGrams(state, day: now))
    }

    /// Wat er op één dag gegeten is: een hele maaltijd telt voor 100%, een deel voor 50%.
    static func eatenGrams(_ state: AppState, day: Date) -> Int {
        var total = 0.0
        for item in state.schedule where item.type == .food {
            guard let grams = item.grams else { continue }
            guard let last = SchedulePlanner.logs(for: item, on: day, in: state).last else { continue }
            switch last.outcome {
            case .eaten: total += Double(grams)
            case .partial: total += Double(grams) / 2
            case .refused: break
            }
        }
        return Int(total.rounded())
    }

    /// Verdeelt het dagadvies over de eetmomenten (afgerond op 5 g).
    static func distribute(_ schedule: [ScheduleItem], for dog: Dog) -> [ScheduleItem] {
        let count = schedule.filter { $0.enabled && $0.type == .food }.count
        guard count > 0 else { return schedule }
        let portion = portionGrams(for: dog, meals: count)
        return schedule.map { item in
            guard item.enabled, item.type == .food else { return item }
            var copy = item
            copy.grams = portion
            copy.amount = "\(portion) g"
            return copy
        }
    }

    /// Gemiddelde van de laatste volledige dagen (gisteren en eergisteren) tegenover het advies.
    static func recentIntakeRatio(_ state: AppState, now: Date) -> Double? {
        guard let dog = state.dog else { return nil }
        let need = Double(dailyNeed(for: dog).grams)
        let days = (1...2).map { TimeUtils.addingDays(-$0, to: now) }
        let withData = days.filter { day in state.logs.contains { $0.type == .food && TimeUtils.isSameDay($0.plannedAt, day) } }
        guard !withData.isEmpty, state.schedule.contains(where: { $0.type == .food && $0.grams != nil }) else { return nil }
        let eaten = withData.map { Double(eatenGrams(state, day: $0)) }
        return (eaten.reduce(0, +) / Double(eaten.count)) / need
    }
}
