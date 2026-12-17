import SwiftUI

/// Zoekbare lijst van alle rassen. Een eigen naam typen kan ook (bv. een kruising).
struct BreedPicker: View {
    @Environment(\.dismiss) private var dismiss
    var current: String
    var onPick: (String, BreedInfo?) -> Void

    @State private var query = ""
    @State private var detail: BreedInfo?

    private var results: [BreedInfo] { BreedCatalog.shared.search(query) }
    private var typed: String { query.trimmingCharacters(in: .whitespaces) }

    var body: some View {
        NavigationStack {
            List {
                if !typed.isEmpty && !results.contains(where: { $0.name.caseInsensitiveCompare(typed) == .orderedSame }) {
                    Button {
                        onPick(typed, nil)
                        dismiss()
                    } label: {
                        Label("Gebruik \"\(typed)\"", systemImage: "square.and.pencil")
                    }
                }
                ForEach(results) { breed in
                    HStack {
                        Button {
                            onPick(breed.name, breed)
                            dismiss()
                        } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                HStack {
                                    Text(breed.name).foregroundStyle(Theme.ink)
                                    if breed.name == current { Image(systemName: "checkmark").foregroundStyle(Theme.forest) }
                                }
                                Text("\(breed.size.capitalized) · \(breed.weightRangeText)")
                                    .font(.footnote).foregroundStyle(Theme.muted)
                            }
                        }
                        Spacer()
                        Button {
                            detail = breed
                        } label: {
                            Image(systemName: "info.circle").foregroundStyle(Theme.forest)
                        }
                        .buttonStyle(.borderless)
                        .accessibilityLabel("Meer over \(breed.name)")
                    }
                }
                if results.isEmpty && typed.isEmpty {
                    Text("Geen rassen gevonden.").foregroundStyle(Theme.muted)
                }
            }
            .screenBackground()
            .navigationTitle("Kies een ras")
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Zoek een ras")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Sluiten") { dismiss() } } }
            .sheet(item: $detail) { breed in
                NavigationStack {
                    BreedDetailView(breed: breed, dogWeight: nil)
                        .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Klaar") { detail = nil } } }
                }
            }
        }
    }
}

/// Kenmerken van een ras.
struct BreedDetailView: View {
    var breed: BreedInfo
    var dogWeight: Double?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(breed.name).font(.largeTitle.bold())
                    Text("\(breed.group) · \(breed.origin)").foregroundStyle(Theme.muted)
                    FlowTags(tags: breed.temperament)
                }

                VStack(alignment: .leading, spacing: 10) {
                    fact("scalemass.fill", "Gewicht", breed.weightRangeText)
                    fact("ruler.fill", "Schofthoogte", breed.heightCm.text(unit: "cm"))
                    fact("heart.fill", "Levensduur", breed.lifespanYears.text(unit: "jaar"))
                    if let dogWeight, let status = breed.weightStatus(for: dogWeight) {
                        Divider()
                        switch status {
                        case .normal:
                            Label("Jouw hond (\(String(format: "%g", dogWeight)) kg) zit in het gebruikelijke bereik.", systemImage: "checkmark.seal.fill")
                                .foregroundStyle(Theme.healthy)
                        case .below:
                            Label("Jouw hond (\(String(format: "%g", dogWeight)) kg) weegt minder dan gebruikelijk voor dit ras.", systemImage: "arrow.down.circle.fill")
                                .foregroundStyle(Theme.moderate)
                        case .above:
                            Label("Jouw hond (\(String(format: "%g", dogWeight)) kg) weegt meer dan gebruikelijk voor dit ras.", systemImage: "arrow.up.circle.fill")
                                .foregroundStyle(Theme.moderate)
                        }
                    }
                }
                .font(.subheadline)
                .card()

                VStack(alignment: .leading, spacing: 12) {
                    rating("Energie", breed.energy, "bolt.fill")
                    rating("Trainbaarheid", breed.trainability, "graduationcap.fill")
                    rating("Goed met kinderen", breed.goodWithKids, "figure.and.child.holdinghands")
                    rating("Vacht verzorgen", breed.grooming, "comb.fill")
                    rating("Haren verliezen", breed.shedding, "wind")
                    rating("Blaffen", breed.barking, "speaker.wave.2.fill")
                    Divider()
                    fact("figure.walk", "Beweging", "± \(breed.exerciseMinutes) min per dag")
                    fact("building.2.fill", "Flat of appartement", breed.apartmentFriendly ? "Past goed" : "Liever met tuin of veel uitloop")
                }
                .font(.subheadline)
                .card()

                if !breed.healthNotes.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        Label("Let op bij dit ras", systemImage: "stethoscope").font(.headline)
                        Text(breed.healthNotes.joined(separator: " · ")).font(.subheadline)
                        Text("Dit zijn aandachtspunten voor het ras in het algemeen, geen diagnose voor jouw hond.")
                            .font(.footnote).foregroundStyle(Theme.muted)
                    }
                    .card()
                }

                if !breed.fact.isEmpty {
                    Label(breed.fact, systemImage: "lightbulb.fill")
                        .font(.subheadline)
                        .foregroundStyle(Theme.ink)
                        .padding(16)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Theme.moderate.opacity(0.14), in: RoundedRectangle(cornerRadius: Theme.cardRadius, style: .continuous))
                }
            }
            .padding(20)
        }
        .screenBackground()
        .navigationBarTitleDisplayMode(.inline)
    }

    private func fact(_ symbol: String, _ title: String, _ value: String) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Image(systemName: symbol).foregroundStyle(Theme.forest).frame(width: 24)
            Text(title).foregroundStyle(Theme.muted)
            Spacer(minLength: 12)
            Text(value).multilineTextAlignment(.trailing)
        }
    }

    private func rating(_ title: String, _ value: Int, _ symbol: String) -> some View {
        HStack {
            Image(systemName: symbol).foregroundStyle(Theme.forest).frame(width: 24)
            Text(title).foregroundStyle(Theme.muted)
            Spacer()
            HStack(spacing: 4) {
                ForEach(1...5, id: \.self) { index in
                    Circle()
                        .fill(index <= value ? Theme.forest : Theme.forest.opacity(0.18))
                        .frame(width: 10, height: 10)
                }
            }
            .accessibilityElement()
            .accessibilityLabel("\(value) van 5")
        }
    }
}

/// Korte kenmerken als kleine labels onder elkaar.
struct FlowTags: View {
    var tags: [String]

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 6) { ForEach(tags, id: \.self, content: tag) }
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 6) { ForEach(tags.prefix(3), id: \.self, content: tag) }
                HStack(spacing: 6) { ForEach(tags.dropFirst(3), id: \.self, content: tag) }
            }
        }
    }

    private func tag(_ text: String) -> some View {
        Text(text.capitalized)
            .font(.caption.weight(.semibold))
            .foregroundStyle(Theme.forest)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(Theme.forestLight, in: Capsule())
    }
}
