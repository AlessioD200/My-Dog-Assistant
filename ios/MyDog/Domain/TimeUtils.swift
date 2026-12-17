import Foundation

enum TimeUtils {
    static var calendar: Calendar { Calendar.current }

    private static let isoDay: DateFormatter = {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }()

    private static let clockFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "nl_BE")
        formatter.dateFormat = "HH:mm"
        return formatter
    }()

    /// "2026-12-14" in de huidige tijdzone.
    static func isoDate(_ date: Date) -> String {
        isoDay.timeZone = calendar.timeZone
        return isoDay.string(from: date)
    }

    static func clock(_ date: Date) -> String {
        clockFormatter.timeZone = calendar.timeZone
        return clockFormatter.string(from: date)
    }

    static func startOfDay(_ date: Date) -> Date { calendar.startOfDay(for: date) }

    static func at(_ day: Date, hour: Int, minute: Int) -> Date {
        calendar.date(bySettingHour: hour, minute: minute, second: 0, of: day) ?? day
    }

    static func addingDays(_ days: Int, to date: Date) -> Date {
        calendar.date(byAdding: .day, value: days, to: date) ?? date
    }

    static func addingMinutes(_ minutes: Int, to date: Date) -> Date {
        date.addingTimeInterval(TimeInterval(minutes * 60))
    }

    static func minutes(from: Date, to: Date) -> Int {
        Int((to.timeIntervalSince(from) / 60).rounded())
    }

    static func isSameDay(_ a: Date, _ b: Date) -> Bool { calendar.isDate(a, inSameDayAs: b) }

    /// Rondt naar boven af op een veelvoud van `step` minuten; seconden vallen weg.
    static func roundUp(_ date: Date, step: Int = 5) -> Date {
        let parts = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second, .nanosecond], from: date)
        let minute = parts.minute ?? 0
        let hasSeconds = (parts.second ?? 0) > 0 || (parts.nanosecond ?? 0) > 0
        var extra = (step - minute % step) % step
        if extra == 0 && hasSeconds { extra = step }
        var base = parts
        base.second = 0
        base.nanosecond = 0
        let trimmed = calendar.date(from: base) ?? date
        return addingMinutes(extra, to: trimmed)
    }

    static func hour(_ date: Date) -> Int { calendar.component(.hour, from: date) }

    static func minute(_ date: Date) -> Int { calendar.component(.minute, from: date) }
}
