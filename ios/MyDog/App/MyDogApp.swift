import SwiftUI

@main
struct MyDogApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @Environment(\.scenePhase) private var scenePhase
    @State private var store = AppStore.shared

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(store)
                .tint(Theme.forest)
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { store.rescheduleNotifications() }
        }
    }
}
