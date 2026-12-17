import Foundation

/// Wat de app doet nadat de eigenaar een uitkomst invulde.
struct RetryDecision {
    var retry: Retry?
    var override: TimeOverride?
    var message: String
    var exhausted: Bool
}

/// Rekent uit wanneer een geweigerde maaltijd of drinkbeurt opnieuw aangeboden wordt, en schuift de
/// volgende maaltijd op als die anders te dicht op de nieuwe poging zou vallen.
/// Dezelfde regels als RetryPlanner.kt in de Android-app.
enum RetryPlanner {
    /// De geplande maaltijd plus maximaal drie nieuwe pogingen.
    static let maxAttempts = 4
    private static let foodMinGapMinutes = 120
    private static let foodMaxShiftMinutes = 180
    private static let waterMinGapMinutes = 15
    private static let latestHour = 22

    static func delays(for type: MealType, ageGroup: AgeGroup) -> [Int] {
        switch type {
        case .water: [15, 30, 60]
        case .food:
            switch ageGroup {
            case .puppy: [20, 45, 90]
            case .adult: [30, 60, 120]
            case .senior: [30, 60, 90]
            }
        }
    }

    static func plan(
        state: AppState, item: ScheduleItem, plannedAt: Date, outcome: Outcome, attempt: Int, now: Date
    ) -> RetryDecision {
        if outcome == .eaten {
            let text = item.type == .food ? "Top, smakelijk!" : "Top, goed gedronken!"
            return RetryDecision(retry: nil, override: nil, message: text, exhausted: false)
        }

        if attempt >= maxAttempts {
            let text =
                item.type == .food
                ? "Geen nieuwe poging meer voor deze maaltijd. Bied de volgende maaltijd gewoon aan. "
                    + "Eet je hond langer dan een dag niets, bel dan je dierenarts."
                : "Geen nieuwe poging meer. Zorg dat er altijd vers water klaarstaat en houd je hond in de gaten."
            return RetryDecision(retry: nil, override: nil, message: text, exhausted: true)
        }

        let list = delays(for: item.type, ageGroup: state.dog?.ageGroup ?? .adult)
        let baseDelay = list[min(max(attempt - 1, 0), list.count - 1)]
        let delay = outcome == .partial && item.type == .food ? baseDelay + 15 : baseDelay
        let retryAt = TimeUtils.roundUp(TimeUtils.addingMinutes(delay, to: now))

        let next = SchedulePlanner.nextOfType(
            state, type: item.type, after: now, excludingItem: item.id, on: plannedAt)

        var override: TimeOverride?
        var extra = ""

        if let next, item.type == .food {
            let earliestNext = TimeUtils.addingMinutes(foodMinGapMinutes, to: retryAt)
            if earliestNext > next.at {
                let shifted = TimeUtils.roundUp(earliestNext)
                let shift = TimeUtils.minutes(from: next.at, to: shifted)
                let sameDay = TimeUtils.isSameDay(shifted, next.at)
                if shift <= foodMaxShiftMinutes && sameDay && TimeUtils.hour(shifted) <= latestHour {
                    override = TimeOverride(
                        scheduleItemId: next.item.id,
                        date: TimeUtils.isoDate(next.at),
                        hour: TimeUtils.hour(shifted),
                        minute: TimeUtils.minute(shifted),
                        reason: "Opgeschoven na een geweigerde maaltijd")
                    extra =
                        " \(next.item.label) schuift op van \(TimeUtils.clock(next.at)) naar \(TimeUtils.clock(shifted))."
                } else {
                    let text =
                        "Geen extra poging: \(next.item.label) om \(TimeUtils.clock(next.at)) komt snel genoeg. "
                        + "Bied dan gewoon de volgende maaltijd aan."
                    return RetryDecision(retry: nil, override: nil, message: text, exhausted: false)
                }
            }
        }

        if let next, item.type == .water {
            if !(retryAt < TimeUtils.addingMinutes(-waterMinGapMinutes, to: next.at)) {
                let text =
                    "Het volgende watermoment om \(TimeUtils.clock(next.at)) komt snel. Zorg tot dan voor vers water."
                return RetryDecision(retry: nil, override: nil, message: text, exhausted: false)
            }
        }

        let retry = Retry(
            id: UUID().uuidString,
            scheduleItemId: item.id,
            type: item.type,
            originalPlannedAt: plannedAt,
            retryAt: retryAt,
            attempt: attempt + 1)
        let minutes = TimeUtils.minutes(from: now, to: retryAt)
        let text = "Nieuwe poging om \(TimeUtils.clock(retryAt)) (over \(minutes) min).\(extra)"
        return RetryDecision(retry: retry, override: override, message: text, exhausted: false)
    }
}
