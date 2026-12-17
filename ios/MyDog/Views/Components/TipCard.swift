import SwiftUI

struct TipCard: View {
    var tip: Tip

    var body: some View {
        let (icon, color): (String, Color) =
            switch tip.kind {
            case .good: ("checkmark.seal.fill", Theme.healthy)
            case .advice: ("lightbulb.fill", Theme.moderate)
            case .warning: ("exclamationmark.triangle.fill", Theme.bad)
            }
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon).font(.title3).foregroundStyle(color)
            VStack(alignment: .leading, spacing: 2) {
                Text(tip.title).font(.headline)
                Text(tip.text).font(.subheadline)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(color.opacity(0.10), in: RoundedRectangle(cornerRadius: Theme.cardRadius, style: .continuous))
    }
}
