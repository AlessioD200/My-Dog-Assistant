import UIKit
import UserNotifications

/// Verwerkt een tik op "Gegeten", "Een deel" of "Niet" in een melding, ook als de app gesloten is.
final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        NotificationScheduler.registerCategories()
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        let token = deviceToken.map { String(format: "%02x", $0) }.joined()
        Task { @MainActor in AppStore.shared.registerPushToken(token) }
    }

    /// Een melding van de server ("Wendy is buiten geweest met Fluffie"): haal meteen de nieuwe gegevens op.
    func application(
        _ application: UIApplication, didReceiveRemoteNotification userInfo: [AnyHashable: Any]
    ) async -> UIBackgroundFetchResult {
        await AppStore.shared.sync()
        return .newData
    }

    /// Toon meldingen ook als de app open staat.
    func userNotificationCenter(
        _ center: UNUserNotificationCenter, willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        // Een melding van de server tonen we niet als de app open staat: de app laat zelf een
        // animatie zien zodra de gegevens binnen zijn.
        // Lokale herinneringen hebben een "itemId"; een melding van de server alleen een "dogId".
        let info = notification.request.content.userInfo
        if info["dogId"] != nil && info["itemId"] == nil {
            await AppStore.shared.sync()
            return []
        }
        return [.banner, .sound, .list]
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let info = response.notification.request.content.userInfo
        guard let itemId = info["itemId"] as? String,
            let planned = info["plannedAt"] as? TimeInterval,
            let attempt = info["attempt"] as? Int
        else { return }

        let outcome: Outcome
        switch response.actionIdentifier {
        case NotificationScheduler.actionEaten: outcome = .eaten
        case NotificationScheduler.actionPartial: outcome = .partial
        case NotificationScheduler.actionRefused: outcome = .refused
        default: return  // Gewoon op de melding getikt: de app opent.
        }

        await MainActor.run {
            let decision = AppStore.shared.recordOutcome(
                dogId: info["dogId"] as? String, itemId: itemId, plannedAt: Date(timeIntervalSince1970: planned), outcome: outcome, attempt: attempt)
            if let decision, outcome != .eaten {
                NotificationScheduler.showResult(
                    title: outcome == .partial ? "Deels gegeten" : "Niet gelukt", message: decision.message)
            }
        }
    }
}
