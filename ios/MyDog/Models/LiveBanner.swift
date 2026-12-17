import Foundation

/// Een korte melding in de app als iemand anders iets invult, bv. "Alessio is buiten geweest met Fluffie".
struct LiveBanner: Identifiable, Equatable {
    enum Style: Equatable { case outside, food, water, refused }

    var id = UUID()
    var title: String
    var detail: String?
    var style: Style
}

enum LiveBannerComposer {
    /// Maakt de tekst voor een gebeurtenis van iemand anders; nil als er niets te melden valt.
    static func banner(for event: RemoteEvent, dogName: String) -> LiveBanner? {
        // `dogName` is de naam van de hond waar de gebeurtenis bij hoort.
        switch event.kind {
        case "outside":
            guard let payload = try? event.payload.decoded(OutsideEventPayload.self) else { return nil }
            return LiveBanner(
                title: "\(event.userName) is buiten geweest met \(dogName)",
                detail: [OutsideActivity.summary(payload.activities), payload.weather?.short]
                    .compactMap { $0 }.joined(separator: " · "),
                style: .outside)
        case "meal":
            guard let payload = try? event.payload.decoded(MealEventPayload.self) else { return nil }
            let food = payload.mealType == .food
            switch payload.outcome {
            case .eaten:
                return LiveBanner(
                    title: "\(event.userName): \(dogName) heeft \(food ? "gegeten" : "gedronken")",
                    detail: payload.itemLabel, style: food ? .food : .water)
            case .partial:
                return LiveBanner(
                    title: "\(event.userName): \(dogName) \(food ? "at maar een deel" : "dronk maar een beetje")",
                    detail: payload.itemLabel, style: .refused)
            case .refused:
                return LiveBanner(
                    title: "\(event.userName): \(dogName) wilde niet \(food ? "eten" : "drinken")",
                    detail: payload.itemLabel, style: .refused)
            }
        default:
            return nil
        }
    }
}
