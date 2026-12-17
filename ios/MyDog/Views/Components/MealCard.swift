import SwiftUI

struct MealCard: View {
    var meal: MealStatus
    var onRecord: (Outcome) -> Void

    private var isFood: Bool { meal.item.type == .food }

    private var status: (text: String, color: Color) {
        switch meal.state {
        case .upcoming: ("Gepland", Theme.muted)
        case .due: ("Aan de beurt", Theme.apricot)
        case .done: (isFood ? "Gegeten" : "Gedronken", Theme.healthy)
        case .partial: ("Deels", Theme.moderate)
        case .refused: ("Niet gelukt", Theme.bad)
        case .retryPending:
            ("Nieuwe poging om \(meal.retry.map { TimeUtils.clock($0.retryAt) } ?? "")", Theme.moderate)
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                Image(systemName: isFood ? "fork.knife" : "drop.fill")
                    .font(.headline)
                    .foregroundStyle(status.color)
                    .frame(width: 44, height: 44)
                    .background(status.color.opacity(0.15), in: Circle())
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 6) {
                    Text(meal.item.label).font(.headline)
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 8) { subtitleText; statusPill }
                        VStack(alignment: .leading, spacing: 6) { subtitleText; statusPill }
                    }
                }
                Spacer(minLength: 0)
            }
            if meal.state != .done {
                HStack(spacing: 8) {
                    Button { onRecord(.eaten) } label: {
                        Text(isFood ? "Gegeten" : "Gedronken").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    if isFood {
                        Button { onRecord(.partial) } label: { Text("Een deel").frame(maxWidth: .infinity) }
                            .buttonStyle(.bordered)
                    }
                    Button(role: .destructive) { onRecord(.refused) } label: {
                        Text("Niet").frame(maxWidth: isFood ? nil : .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(Theme.bad)
                }
                .controlSize(.large)
            }
        }
        .card()
        .opacity(meal.state == .done ? 0.7 : 1)
        .animation(.easeInOut, value: meal.state)
        .sensoryFeedback(.success, trigger: meal.state == .done)
    }

    private var subtitleText: some View {
        Text(subtitle).font(.subheadline).foregroundStyle(Theme.muted)
    }

    private var statusPill: some View {
        Text(status.text)
            .font(.caption.weight(.semibold))
            .foregroundStyle(status.color)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(status.color.opacity(0.15), in: Capsule())
    }

    private var subtitle: String {
        var text = TimeUtils.clock(meal.scheduledAt)
        if !meal.item.amount.isEmpty { text += " · \(meal.item.amount)" }
        if meal.shifted { text += " · verschoven" }
        if let log = meal.lastLog, let name = log.byName { text += " · \(name) \(TimeUtils.clock(log.recordedAt))" }
        return text
    }
}
