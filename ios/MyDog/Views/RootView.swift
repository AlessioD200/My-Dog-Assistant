import SwiftUI

struct RootView: View {
    @Environment(AppStore.self) private var store
    @State private var tab = 0
    @Environment(\.scenePhase) private var scenePhase
    @State private var toast: String?

    var body: some View {
        Group {
            if store.state.dog == nil {
                OnboardingView()
            } else {
                TabView(selection: $tab) {
                    Tab("Vandaag", systemImage: "pawprint.fill", value: 0) {
                        TodayView(onOpenCheck: { tab = 2 }, toast: $toast)
                    }
                    Tab("Schema", systemImage: "clock.fill", value: 1) {
                        ScheduleView()
                    }
                    Tab("Check", systemImage: "magnifyingglass", value: 2) {
                        FoodCheckView(toast: $toast)
                    }
                    Tab("Voeding", systemImage: "carrot.fill", value: 3) {
                        MyFoodsView(toast: $toast)
                    }
                    Tab("Profiel", systemImage: "dog.fill", value: 4) {
                        ProfileView(toast: $toast)
                    }
                }
                .task {
                    _ = await NotificationScheduler.requestPermission()
                    if store.state.cloud != nil { store.enablePush() }
                }
                .task(id: scenePhase) { await pollWhileActive() }
                .sheet(item: Binding(get: { store.pendingJoin }, set: { store.pendingJoin = $0 })) { invite in
                    JoinSheet(invite: invite)
                }
            }
        }
        .overlay(alignment: .top) {
            if let banner = store.banner {
                LiveBannerView(banner: banner) { withAnimation(.spring) { store.banner = nil } }
                    .padding(.top, 6)
                    .transition(.move(edge: .top).combined(with: .opacity))
                    .task(id: banner.id) {
                        try? await Task.sleep(for: .seconds(5.5))
                        withAnimation(.spring) { if store.banner?.id == banner.id { store.banner = nil } }
                    }
            }
        }
        .animation(.spring(response: 0.5, dampingFraction: 0.7), value: store.banner)
        .task {
            try? await Task.sleep(for: .milliseconds(300))
            Keyboard.installTapToDismiss()
        }
        .overlay(alignment: .bottom) {
            if let toast {
                Text(toast)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 12)
                    .background(Theme.ink.opacity(0.92), in: Capsule())
                    .padding(.horizontal, 20)
                    .padding(.bottom, 96)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .task(id: toast) {
                        try? await Task.sleep(for: .seconds(4))
                        withAnimation { self.toast = nil }
                    }
            }
        }
        .animation(.spring, value: toast)
        .onOpenURL { url in
            if let invite = JoinInvite.parse(url.absoluteString) { store.pendingJoin = invite }
        }
    }

    /// Haalt elke 20 seconden de nieuwste gegevens op zolang de app open staat.
    private func pollWhileActive() async {
        guard scenePhase == .active else { return }
        while !Task.isCancelled && store.state.cloud != nil {
            await store.sync()
            try? await Task.sleep(for: .seconds(20))
        }
    }
}
