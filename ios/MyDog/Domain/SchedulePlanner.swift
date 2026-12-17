import Foundation

/// Een moment waarop de eigenaar een melding moet krijgen.
struct Occurrence: Equatable {
    var item: ScheduleItem
    var at: Date
    var retry: Retry?

    var attempt: Int { retry?.attempt ?? 1 }
    /// Het oorspronkelijk geplande moment, ook bij een nieuwe poging.
    var plannedAt: Date { retry?.originalPlannedAt ?? at }
}

enum MealState {
    /// Nog niet aan de beurt.
    case upcoming
    /// Tijd verstreken, nog niets ingevuld.
    case due
    case done
    case partial
    case refused
    /// Geweigerd, er staat een nieuwe poging gepland.
    case retryPending
}

struct MealStatus: Identifiable {
    var item: ScheduleItem
    var scheduledAt: Date
    var state: MealState
    var lastLog: FeedingLog?
    var retry: Retry?
    var shifted: Bool

    var id: String { item.id }
    /// Het volgende pogingnummer als de eigenaar nu iets invult.
    var nextAttempt: Int { (lastLog?.attempt ?? 0) + 1 }
    var plannedAt: Date { retry?.originalPlannedAt ?? scheduledAt }
}

enum SchedulePlanner {
    static func time(for item: ScheduleItem, on day: Date, in state: AppState) -> Date {
        let iso = TimeUtils.isoDate(day)
        if let override = state.overrides.first(where: { $0.scheduleItemId == item.id && $0.date == iso }) {
            return TimeUtils.at(day, hour: override.hour, minute: override.minute)
        }
        return TimeUtils.at(day, hour: item.hour, minute: item.minute)
    }

    static func isShifted(_ item: ScheduleItem, on day: Date, in state: AppState) -> Bool {
        let iso = TimeUtils.isoDate(day)
        return state.overrides.contains { $0.scheduleItemId == item.id && $0.date == iso }
    }

    static func logs(for item: ScheduleItem, on day: Date, in state: AppState) -> [FeedingLog] {
        state.logs
            .filter { $0.scheduleItemId == item.id && TimeUtils.isSameDay($0.plannedAt, day) }
            .sorted { $0.attempt < $1.attempt }
    }

    /// Alle maaltijd- en watermomenten van één dag, met hun status.
    static func dayPlan(_ state: AppState, day: Date, now: Date) -> [MealStatus] {
        state.schedule
            .filter(\.enabled)
            .map { item in
                let at = time(for: item, on: day, in: state)
                let last = logs(for: item, on: day, in: state).last
                let retry = state.retries.first {
                    $0.scheduleItemId == item.id && TimeUtils.isSameDay($0.originalPlannedAt, day)
                }
                let mealState: MealState
                if let last {
                    if last.outcome == .eaten {
                        mealState = .done
                    } else if retry != nil {
                        mealState = .retryPending
                    } else {
                        mealState = last.outcome == .partial ? .partial : .refused
                    }
                } else {
                    mealState = now < at ? .upcoming : .due
                }
                return MealStatus(
                    item: item, scheduledAt: at, state: mealState, lastLog: last, retry: retry,
                    shifted: isShifted(item, on: day, in: state))
            }
            .sorted { $0.scheduledAt < $1.scheduledAt }
    }

    /// Alle momenten vanaf `from` waarvoor een melding nodig is.
    static func upcoming(_ state: AppState, from: Date, days: Int) -> [Occurrence] {
        let startDay = TimeUtils.startOfDay(from)
        var result: [Occurrence] = []
        for offset in 0..<days {
            let day = TimeUtils.addingDays(offset, to: startDay)
            for item in state.schedule where item.enabled && logs(for: item, on: day, in: state).isEmpty {
                result.append(Occurrence(item: item, at: time(for: item, on: day, in: state)))
            }
        }
        for retry in state.retries {
            guard let item = state.schedule.first(where: { $0.id == retry.scheduleItemId }) else { continue }
            result.append(Occurrence(item: item, at: retry.retryAt, retry: retry))
        }
        return result.filter { $0.at > from }.sorted { $0.at < $1.at }
    }

    /// Het eerstvolgende geplande moment van hetzelfde type, behalve het item dat net geweigerd werd.
    static func nextOfType(
        _ state: AppState, type: MealType, after: Date, excludingItem itemId: String, on excludedDay: Date
    ) -> Occurrence? {
        upcoming(state, from: after, days: 2).first {
            $0.retry == nil && $0.item.type == type
                && !($0.item.id == itemId && TimeUtils.isSameDay($0.at, excludedDay))
        }
    }
}
