import SwiftUI
import UIKit

/// Kleuren en vormen van My DOG, gelijk aan de Android-app.
enum Theme {
    static let forest = dynamic(light: 0x2F5D50, dark: 0x3F9479)
    static let forestLight = dynamic(light: 0xDCEBE4, dark: 0x24372F)
    static let apricot = dynamic(light: 0xF2994A, dark: 0xF5A55D)
    static let cream = dynamic(light: 0xFBF5EE, dark: 0x141B18)
    static let surface = dynamic(light: 0xFFFFFF, dark: 0x1F2925)
    static let ink = dynamic(light: 0x1F2A26, dark: 0xF1F5F3)
    static let muted = dynamic(light: 0x6B7772, dark: 0x9FADA7)

    static let healthy = Color(red: 0x2E / 255, green: 0x9E / 255, blue: 0x6B / 255)
    static let moderate = Color(red: 0xE0 / 255, green: 0xA5 / 255, blue: 0x26 / 255)
    static let unhealthy = Color(red: 0xE0 / 255, green: 0x7A / 255, blue: 0x2E / 255)
    static let bad = Color(red: 0xD6 / 255, green: 0x45 / 255, blue: 0x45 / 255)

    private static func dynamic(light: UInt32, dark: UInt32) -> Color {
        Color(
            uiColor: UIColor { traits in
                let hex = traits.userInterfaceStyle == .dark ? dark : light
                return UIColor(
                    red: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255,
                    blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
            })
    }

    static let cardRadius: CGFloat = 20
    static let bigRadius: CGFloat = 28

    static func color(for level: HealthLevel) -> Color {
        switch level {
        case .healthy: healthy
        case .moderate: moderate
        case .unhealthy: unhealthy
        case .bad: bad
        }
    }

    static func color(for verdict: Verdict) -> Color {
        switch verdict {
        case .safe: healthy
        case .caution: moderate
        case .dangerous: bad
        case .unknown: muted
        }
    }

    static func label(for verdict: Verdict) -> String {
        switch verdict {
        case .safe: "Mag"
        case .caution: "Met mate"
        case .dangerous: "Niet geven"
        case .unknown: "Onbekend"
        }
    }

    static func color(forScore score: Int) -> Color {
        switch score {
        case 80...: healthy
        case 60..<80: moderate
        case 40..<60: unhealthy
        default: bad
        }
    }
}

/// Kaart met afgeronde hoeken en een zachte schaduw, gebruikt op alle schermen.
struct CardStyle: ViewModifier {
    var radius: CGFloat = Theme.cardRadius
    var padding: CGFloat = 16

    func body(content: Content) -> some View {
        content
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Theme.surface, in: RoundedRectangle(cornerRadius: radius, style: .continuous))
            .shadow(color: Theme.ink.opacity(0.07), radius: 10, y: 3)
    }
}

/// Invoerveld dat bij de kaarten past.
struct FieldStyle: ViewModifier {
    func body(content: Content) -> some View {
        content
            .padding(.horizontal, 14)
            .frame(minHeight: 50)
            .background(Theme.surface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(Theme.ink.opacity(0.08)))
    }
}

extension View {
    func card(radius: CGFloat = Theme.cardRadius, padding: CGFloat = 16) -> some View {
        modifier(CardStyle(radius: radius, padding: padding))
    }

    func field() -> some View { modifier(FieldStyle()) }

    /// Crèmekleurige achtergrond voor schermen met een ScrollView, List of Form.
    func screenBackground() -> some View {
        scrollContentBackground(.hidden)
            .background(Theme.cream.ignoresSafeArea())
            .scrollDismissesKeyboard(.interactively)
    }
}

enum Keyboard {
    /// Sluit het toetsenbord, waar de focus ook staat.
    static func hide() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }

    private static var installed = false

    /// Eén tik-herkenner op het hele venster: tik je naast een invoerveld, dan sluit het toetsenbord.
    /// Hij blokkeert geen tikken (knoppen in lijsten blijven werken), anders dan een SwiftUI-gebaar op de lijst.
    @MainActor static func installTapToDismiss() {
        guard !installed else { return }
        let window = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows).first { $0.isKeyWindow }
        guard let window else { return }
        let tap = UITapGestureRecognizer(target: DismissTap.shared, action: #selector(DismissTap.tapped(_:)))
        tap.cancelsTouchesInView = false
        tap.delaysTouchesBegan = false
        tap.delaysTouchesEnded = false
        tap.delegate = DismissTap.shared
        window.addGestureRecognizer(tap)
        installed = true
    }
}

private final class DismissTap: NSObject, UIGestureRecognizerDelegate {
    static let shared = DismissTap()

    @objc func tapped(_ recognizer: UITapGestureRecognizer) {
        guard let window = recognizer.view else { return }
        var view = window.hitTest(recognizer.location(in: window), with: nil)
        while let current = view {
            if current is UITextField || current is UITextView { return }
            view = current.superview
        }
        Keyboard.hide()
    }

    func gestureRecognizer(
        _ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer
    ) -> Bool { true }
}
