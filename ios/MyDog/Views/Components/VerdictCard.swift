import SwiftUI

/// Toont of een hond iets mag eten, met veiligheids- en kwaliteitsscore.
struct VerdictCard: View {
    var result: FoodResult
    var onDogAteIt: (() -> Void)?

    var body: some View {
        let accent = Theme.color(for: result.verdict)
        VStack(alignment: .leading, spacing: 14) {
            Text(result.name).font(.title.bold())
            Text(Theme.label(for: result.verdict))
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.white)
                .padding(.horizontal, 12)
                .padding(.vertical, 5)
                .background(accent, in: Capsule())

            HStack(spacing: 20) {
                ScoreRing(
                    score: result.safetyScore, color: Theme.color(forScore: result.safetyScore), size: 82, lineWidth: 8,
                    caption: "veilig")
                ScoreRing(
                    score: result.qualityScore, color: Theme.color(forScore: result.qualityScore), size: 82,
                    lineWidth: 8, caption: "kwaliteit")
                Spacer(minLength: 0)
            }
            Text(result.summary).font(.body)

            VStack(alignment: .leading, spacing: 6) {
                ForEach(result.reasons, id: \.self) { reason in
                    HStack(alignment: .top, spacing: 8) {
                        Text("•").foregroundStyle(accent)
                        Text(reason).font(.subheadline)
                    }
                }
            }

            VStack(alignment: .leading, spacing: 2) {
                Text("Portie").font(.headline)
                Text(result.portionAdvice).font(.subheadline)
            }

            if result.seeVet {
                Label("Heeft je hond dit gegeten? Bel meteen je dierenarts.", systemImage: "phone.fill")
                    .font(.headline)
                    .foregroundStyle(Theme.bad)
            }

            Text(
                result.source == .ai
                    ? "Beoordeeld door AI (Claude). Twijfel je? Vraag je dierenarts."
                    : "Uit de ingebouwde lijst van My DOG."
            )
            .font(.caption)
            .foregroundStyle(Theme.muted)

            if let onDogAteIt, result.verdict == .caution || result.verdict == .dangerous {
                Button("Mijn hond heeft dit gegeten", action: onDogAteIt)
                    .buttonStyle(.bordered)
                    .frame(maxWidth: .infinity)
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Theme.surface, in: RoundedRectangle(cornerRadius: Theme.bigRadius, style: .continuous))
        .shadow(color: Theme.ink.opacity(0.07), radius: 10, y: 3)
    }
}
