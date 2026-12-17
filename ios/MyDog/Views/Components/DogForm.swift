import SwiftUI

/// Formulier voor naam, ras, gewicht en leeftijd van de hond.
struct DogForm: View {
    var initial: Dog?
    var buttonTitle: String
    var onSave: (Dog) -> Void

    @State private var name = ""
    @State private var breed = ""
    @State private var weight = ""
    @State private var ageGroup: AgeGroup = .adult
    @State private var neutered = true
    @State private var kcal = ""
    @State private var showBreeds = false
    @State private var showFood = false

    private var weightValue: Double? { Double(weight.replacingOccurrences(of: ",", with: ".")) }
    private var kcalValue: Double? { Double(kcal.replacingOccurrences(of: ",", with: ".")) }
    private var isValid: Bool {
        !name.trimmingCharacters(in: .whitespaces).isEmpty && (weightValue.map { (0.5...120).contains($0) } ?? false)
    }
    private var breedInfo: BreedInfo? { BreedCatalog.shared.find(breed) }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            TextField("Naam", text: $name)
                .textContentType(.name)
                .submitLabel(.next)
                .field()

            Button {
                showBreeds = true
            } label: {
                HStack {
                    Text(breed.isEmpty ? "Ras kiezen (optioneel)" : breed)
                        .foregroundStyle(breed.isEmpty ? Theme.muted.opacity(0.7) : Theme.ink)
                    Spacer()
                    if !breed.isEmpty {
                        Button {
                            breed = ""
                        } label: {
                            Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.muted)
                        }
                        .buttonStyle(.borderless)
                        .accessibilityLabel("Ras wissen")
                    }
                    Image(systemName: "chevron.up.chevron.down").font(.footnote).foregroundStyle(Theme.muted)
                }
                .field()
            }
            .buttonStyle(.plain)
            .sheet(isPresented: $showBreeds) {
                BreedPicker(current: breed) { picked, info in
                    breed = picked
                    if weight.isEmpty, let info {
                        let mid = (info.weightKg.min + info.weightKg.max) / 2
                        weight = String(format: "%g", (mid * 10).rounded() / 10)
                    }
                }
            }

            TextField("Gewicht (kg)", text: $weight)
                .keyboardType(.decimalPad)
                .field()
            if let info = breedInfo {
                Text("Gebruikelijk voor \(info.name): \(info.weightRangeText).")
                    .font(.footnote)
                    .foregroundStyle(Theme.muted)
            }

            Text("Leeftijd").font(.headline).padding(.top, 4)
            Picker("Leeftijd", selection: $ageGroup) {
                ForEach(AgeGroup.allCases) { group in Text(group.label).tag(group) }
            }
            .pickerStyle(.segmented)

            DisclosureGroup(isExpanded: $showFood) {
                VStack(alignment: .leading, spacing: 10) {
                    Toggle("Gesteriliseerd of gecastreerd", isOn: $neutered)
                    TextField("Voer: kcal per 100 g (standaard 350)", text: $kcal)
                        .keyboardType(.decimalPad)
                        .field()
                    Text("Droogvoer is meestal 330 tot 400, natvoer 70 tot 110. Staat op de verpakking. Hiermee rekenen we uit hoeveel gram je hond per dag nodig heeft.")
                        .font(.footnote)
                        .foregroundStyle(Theme.muted)
                }
                .padding(.top, 8)
            } label: {
                Text("Voeding en energie").font(.headline)
            }
            .tint(Theme.forest)

            Button {
                onSave(
                    Dog(
                        name: name.trimmingCharacters(in: .whitespaces),
                        breed: breed.trimmingCharacters(in: .whitespaces),
                        weightKg: weightValue ?? 10,
                        ageGroup: ageGroup,
                        neutered: neutered,
                        foodKcalPer100g: kcalValue.flatMap { (30...600).contains($0) ? $0 : nil }))
            } label: {
                Text(buttonTitle).frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .padding(.top, 4)
            .disabled(!isValid)
        }
        .onAppear {
            guard let initial else { return }
            name = initial.name
            breed = initial.breed
            weight = String(format: "%g", initial.weightKg)
            ageGroup = initial.ageGroup
            neutered = initial.neutered ?? true
            kcal = initial.foodKcalPer100g.map { String(format: "%g", $0) } ?? ""
        }
    }
}
