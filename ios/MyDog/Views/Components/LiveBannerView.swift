import SwiftUI

/// Een melding die van boven inschuift met een kleine animatie, bv. pootjes die over het scherm lopen.
struct LiveBannerView: View {
    var banner: LiveBanner
    var onDismiss: () -> Void

    @State private var appeared = false

    private var tint: Color {
        switch banner.style {
        case .outside: Theme.healthy
        case .food: Theme.apricot
        case .water: Theme.forest
        case .refused: Theme.moderate
        }
    }

    private var symbol: String {
        switch banner.style {
        case .outside: "figure.walk"
        case .food: "fork.knife"
        case .water: "drop.fill"
        case .refused: "exclamationmark.circle.fill"
        }
    }

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: symbol)
                .font(.title3)
                .foregroundStyle(.white)
                .frame(width: 42, height: 42)
                .background(tint, in: Circle())
                .symbolEffect(.bounce, options: .repeat(2), value: appeared)
            VStack(alignment: .leading, spacing: 2) {
                Text(banner.title).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink)
                if let detail = banner.detail {
                    Text(detail).font(.footnote).foregroundStyle(Theme.muted)
                }
                if banner.style == .outside { PawTrail(tint: tint).padding(.top, 2) }
            }
            Spacer(minLength: 0)
        }
        .padding(14)
        .background(Theme.surface, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(tint.opacity(0.35), lineWidth: 1.5))
        .shadow(color: .black.opacity(0.18), radius: 16, y: 6)
        .padding(.horizontal, 16)
        .scaleEffect(appeared ? 1 : 0.92)
        .onAppear { appeared = true }
        .onTapGesture(perform: onDismiss)
        .gesture(DragGesture(minimumDistance: 12).onEnded { if $0.translation.height < 0 { onDismiss() } })
        .sensoryFeedback(.success, trigger: appeared)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
        .accessibilityHint("Tik om te sluiten")
    }
}

/// Vier pootafdrukken die één voor één verschijnen en weer vervagen, alsof de hond voorbijloopt.
private struct PawTrail: View {
    var tint: Color

    var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 20)) { context in
            let t = context.date.timeIntervalSinceReferenceDate
            HStack(spacing: 10) {
                ForEach(0..<5, id: \.self) { index in
                    let phase = (t * 1.4 - Double(index) * 0.22).truncatingRemainder(dividingBy: 2.2)
                    let opacity = phase < 0 ? 0 : max(0, 1 - abs(phase - 0.5) * 1.6)
                    Image(systemName: "pawprint.fill")
                        .font(.system(size: 11))
                        .rotationEffect(.degrees(index.isMultiple(of: 2) ? 12 : -12))
                        .offset(y: index.isMultiple(of: 2) ? -2 : 2)
                        .foregroundStyle(tint.opacity(opacity))
                }
            }
        }
        .accessibilityHidden(true)
    }
}
