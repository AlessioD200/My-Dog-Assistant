import SwiftUI

/// Hoeveel voer past bij leeftijd en gewicht, en past het schema daarbij?
struct NutritionCard: View {
    var dog: Dog
    var assessment: FeedingAssessment
    var onDistribute: () -> Void

    private var color: Color {
        switch assessment.verdict {
        case .good: Theme.healthy
        case .tooLittle: Theme.moderate
        case .tooMuch: Theme.bad
        case nil: Theme.muted
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Label("Voeding", systemImage: "scalemass.fill").font(.headline)
                Spacer()
                if let verdict = assessment.verdict {
                    Text(verdict.label)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(color)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(color.opacity(0.15), in: Capsule())
                }
            }

            Text("\(dog.name) (\(String(format: "%g", dog.weightKg)) kg, \(dog.ageGroup.shortLabel)) heeft ongeveer **\(assessment.need.kcal) kcal** nodig, dat is **± \(assessment.need.grams) g** voer per dag.")
                .font(.subheadline)

            if let planned = assessment.plannedGrams, let ratio = assessment.plannedRatio {
                gauge(ratio: ratio)
                HStack {
                    Text("Schema: \(planned) g per dag")
                    Spacer()
                    Text("Vandaag gegeten: \(assessment.eatenTodayGrams) g")
                }
                .font(.footnote)
                .foregroundStyle(Theme.muted)
                Text(advice(planned: planned))
                    .font(.footnote)
                    .foregroundStyle(Theme.ink)
                if assessment.verdict != .good {
                    Button("Porties automatisch aanpassen", action: onDistribute)
                        .buttonStyle(.bordered)
                        .controlSize(.small)
                }
            } else {
                Text("Er staan nog geen hoeveelheden in het schema. Stel per maaltijd het aantal gram in om te zien of het klopt.")
                    .font(.footnote)
                    .foregroundStyle(Theme.muted)
                Button("Porties automatisch instellen", action: onDistribute)
                    .buttonStyle(.bordered)
                    .controlSize(.small)
            }
            Text("Richtlijn bij \(Int(dog.foodKcalPer100g ?? FeedingAdvisor.defaultKcalPer100g)) kcal per 100 g voer. Activiteit, ras en conditie tellen ook mee; snacks tel je erbij. Twijfel je, vraag je dierenarts.")
                .font(.caption2)
                .foregroundStyle(Theme.muted)
        }
        .card()
    }

    private func advice(planned: Int) -> String {
        switch assessment.verdict {
        case .tooLittle: "Dit is minder dan nodig: \(assessment.need.grams - planned) g per dag te weinig. Op termijn kan je hond afvallen."
        case .tooMuch: "Dit is \(planned - assessment.need.grams) g per dag meer dan nodig. Op termijn kan je hond aankomen."
        default: "Dit zit binnen de richtlijn (\(assessment.need.gramsLow) tot \(assessment.need.gramsHigh) g)."
        }
    }

    /// Balk met het schema ten opzichte van het advies; het groene vak is het goede bereik.
    private func gauge(ratio: Double) -> some View {
        GeometryReader { proxy in
            let width = proxy.size.width
            let scale = 1.6
            let low = (1 - FeedingAdvisor.tolerance) / scale
            let high = (1 + FeedingAdvisor.tolerance) / scale
            ZStack(alignment: .leading) {
                Capsule().fill(Theme.ink.opacity(0.08))
                Capsule().fill(Theme.healthy.opacity(0.25))
                    .frame(width: width * (high - low))
                    .offset(x: width * low)
                Circle()
                    .fill(color)
                    .overlay(Circle().stroke(Theme.surface, lineWidth: 2))
                    .frame(width: 16, height: 16)
                    .offset(x: min(max(width * ratio / scale - 8, 0), width - 16))
            }
        }
        .frame(height: 16)
        .accessibilityElement()
        .accessibilityLabel("Schema is \(Int(ratio * 100)) procent van het advies")
    }
}
