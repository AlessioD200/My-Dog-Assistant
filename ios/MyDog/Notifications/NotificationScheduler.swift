import Foundation
import UserNotifications

/// Plant lokale meldingen met knoppen. Er is geen pushserver of Apple-pushcertificaat nodig: alles
/// gebeurt op het toestel. iOS bewaart maximaal 64 geplande meldingen, dus we plannen telkens drie
/// dagen vooruit en plannen opnieuw na elke wijziging en bij het openen van de app.
enum NotificationScheduler {
    static let foodCategory = "MEAL_FOOD"
    static let waterCategory = "MEAL_WATER"
    static let actionEaten = "EATEN"
    static let actionPartial = "PARTIAL"
    static let actionRefused = "REFUSED"

    private static let daysAhead = 3
    private static let maxPending = 60
    private static let idPrefix = "mydog."

    static func registerCategories() {
        let eaten = UNNotificationAction(identifier: actionEaten, title: "Gegeten")
        let drank = UNNotificationAction(identifier: actionEaten, title: "Gedronken")
        let partial = UNNotificationAction(identifier: actionPartial, title: "Een deel")
        let refused = UNNotificationAction(identifier: actionRefused, title: "Niet", options: [.destructive])
        let food = UNNotificationCategory(identifier: foodCategory, actions: [eaten, partial, refused], intentIdentifiers: [])
        let water = UNNotificationCategory(identifier: waterCategory, actions: [drank, refused], intentIdentifiers: [])
        UNUserNotificationCenter.current().setNotificationCategories([food, water])
    }

    static func requestPermission() async -> Bool {
        (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    static func reschedule(_ state: AppState) {
        let center = UNUserNotificationCenter.current()
        let requests = buildRequests(state)
        center.getPendingNotificationRequests { pending in
            let ours = pending.map(\.identifier).filter { $0.hasPrefix(idPrefix) }
            center.removePendingNotificationRequests(withIdentifiers: ours)
            for request in requests { center.add(request) }
        }
    }

    private static func buildRequests(_ state: AppState) -> [UNNotificationRequest] {
        guard !state.dogs.isEmpty else { return [] }
        let many = state.dogs.count > 1
        // Per hond de komende momenten, daarna samen op tijd gesorteerd binnen de limiet van iOS.
        var all: [(dog: DogData, occurrence: Occurrence)] = []
        for data in state.dogs {
            let focused = state.focused(on: data.id)
            for occurrence in SchedulePlanner.upcoming(focused, from: Date(), days: daysAhead) {
                all.append((data, occurrence))
            }
        }
        all.sort { $0.occurrence.at < $1.occurrence.at }

        return all.prefix(maxPending).map { entry in
            let item = entry.occurrence.item
            let occurrence = entry.occurrence
            let name = entry.dog.dog.name
            let content = UNMutableNotificationContent()
            let what = item.label.lowercased()
            content.title =
                occurrence.attempt > 1
                ? "Nieuwe poging: \(what)\(many ? " (\(name))" : "")"
                : "Tijd voor \(what)\(many ? " (\(name))" : "")"
            var body = item.type == .food ? "Heeft \(name) gegeten?" : "Heeft \(name) gedronken?"
            if !item.amount.isEmpty { body += " (\(item.amount))" }
            content.body = body
            content.sound = .default
            content.categoryIdentifier = item.type == .food ? foodCategory : waterCategory
            content.threadIdentifier = "\(entry.dog.id).\(item.id)"
            content.userInfo = [
                "dogId": entry.dog.id,
                "itemId": item.id,
                "plannedAt": occurrence.plannedAt.timeIntervalSince1970,
                "attempt": occurrence.attempt,
            ]
            let components = TimeUtils.calendar.dateComponents(
                [.year, .month, .day, .hour, .minute], from: occurrence.at)
            let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
            let id =
                "\(idPrefix)\(entry.dog.id).\(item.id).\(Int(occurrence.plannedAt.timeIntervalSince1970)).\(occurrence.attempt)"
            return UNNotificationRequest(identifier: id, content: content, trigger: trigger)
        }
    }

    /// Toont meteen het resultaat, bv. "Nieuwe poging om 08:15".
    static func showResult(title: String, message: String) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = message
        let request = UNNotificationRequest(identifier: "result.\(UUID().uuidString)", content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request)
    }
}
