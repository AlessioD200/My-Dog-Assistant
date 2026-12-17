import SwiftUI

/// Grote kaart bovenaan met de status ("Gezond", "Gematigd", ...) en de score.
struct StatusCard: View {
    var dogName: String
    var report: HealthReport

    var body: some View {
        let accent = Theme.color(for: report.level)
        HStack(spacing: 18) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Status van \(dogName)").font(.subheadline.weight(.semibold)).opacity(0.85)
                Text(report.level.rawValue).font(.system(size: 34, weight: .bold, design: .rounded))
                Text(report.headline).font(.subheadline).opacity(0.92)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            ScoreRing(
                score: report.score, color: .white, caption: "score", trackColor: .white.opacity(0.25),
                textColor: .white)
        }
        .foregroundStyle(.white)
        .padding(20)
        .background(
            LinearGradient(colors: [accent, accent.opacity(0.78)], startPoint: .topLeading, endPoint: .bottomTrailing),
            in: RoundedRectangle(cornerRadius: Theme.bigRadius, style: .continuous)
        )
        .animation(.easeInOut, value: report.level)
    }
}
