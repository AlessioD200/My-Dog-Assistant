import SwiftUI

/// Zelf toegevoegde voeding, met een veiligheids- en kwaliteitsscore.
struct MyFoodsView: View {
    @Environment(AppStore.self) private var store
    @Binding var toast: String?
    @State private var editing: CustomFood?
    @State private var adding = false
    @State private var opened: CustomFood?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text(
                        "Voeg voer, snacks of zelfgemaakte recepten toe. Op basis van de ingrediënten krijg je een "
                            + "veiligheidsscore en een kwaliteitsscore."
                    )
                    .foregroundStyle(Theme.muted)

                    Button {
                        adding = true
                    } label: {
                        Label("Voeding toevoegen", systemImage: "plus").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.large)

                    if store.state.customFoods.isEmpty {
                        ContentUnavailableView(
                            "Nog niets toegevoegd", systemImage: "carrot",
                            description: Text("Voeg het voer of de snack van je hond toe om het te laten beoordelen."))
                        .padding(.top, 24)
                    }

                    ForEach(store.state.customFoods.sorted { $0.createdAt > $1.createdAt }) { food in
                        Button {
                            opened = food
                        } label: {
                            row(food)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(20)
            }
            .screenBackground()
            .navigationTitle("Mijn voeding")
            .sheet(isPresented: $adding) { FoodEditor(initial: nil, onSave: save) }
            .sheet(item: $editing) { food in FoodEditor(initial: food, onSave: save) }
            .sheet(item: $opened) { food in
                NavigationStack {
                    ScrollView { VerdictCard(result: food.result).padding(20) }
                        .screenBackground()
                        .toolbar {
                            ToolbarItem(placement: .cancellationAction) { Button("Sluiten") { opened = nil } }
                            ToolbarItem(placement: .primaryAction) {
                                Menu("Meer", systemImage: "ellipsis.circle") {
                                    Button("Aanpassen", systemImage: "pencil") {
                                        opened = nil
                                        editing = food
                                    }
                                    Button("Verwijderen", systemImage: "trash", role: .destructive) {
                                        store.deleteCustomFood(id: food.id)
                                        opened = nil
                                    }
                                }
                            }
                        }
                }
            }
        }
    }

    private func row(_ food: CustomFood) -> some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(food.name).font(.headline)
                Text(Theme.label(for: food.result.verdict))
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(Theme.color(for: food.result.verdict))
                Text(food.ingredients.isEmpty ? "Geen ingrediënten opgegeven" : food.ingredients.joined(separator: ", "))
                    .font(.subheadline)
                    .foregroundStyle(Theme.muted)
                    .lineLimit(2)
            }
            Spacer()
            ScoreRing(
                score: food.result.safetyScore, color: Theme.color(forScore: food.result.safetyScore), size: 56,
                lineWidth: 6, caption: "veilig")
            ScoreRing(
                score: food.result.qualityScore, color: Theme.color(forScore: food.result.qualityScore), size: 56,
                lineWidth: 6, caption: "kwal.")
        }
        .card()
    }

    /// Scoort lokaal en bewaart meteen; daarna optioneel een tweede mening van de AI.
    private func save(existing: CustomFood?, name: String, ingredients: [String], useAI: Bool) {
        let id = existing?.id ?? UUID().uuidString
        let local = IngredientScorer.score(name: name, ingredients: ingredients, knowledgeBase: store.knowledgeBase)
        store.saveCustomFood(id: id, name: name, ingredients: ingredients, result: local)
        guard useAI else { return }

        let settings = store.state.settings
        let dog = store.state.dog
        Task {
            do {
                var ai = try await store.api.score(settings: settings, dog: dog, name: name, ingredients: ingredients)
                // De AI mag een score nooit veiliger maken dan de lokale controle op giftige ingrediënten.
                if local.verdict.severity > ai.verdict.severity {
                    ai.verdict = local.verdict
                    ai.safetyScore = min(ai.safetyScore, local.safetyScore)
                }
                store.saveCustomFood(id: id, name: name, ingredients: ingredients, result: ai)
                toast = "AI-analyse toegevoegd."
            } catch {
                toast = error.localizedDescription
            }
        }
    }
}

private struct FoodEditor: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    var initial: CustomFood?
    var onSave: (CustomFood?, String, [String], Bool) -> Void

    @State private var name = ""
    @State private var ingredients = ""
    @State private var useAI = true

    var body: some View {
        let aiAvailable = store.aiAvailable
        NavigationStack {
            Form {
                TextField("Naam", text: $name)
                Section("Ingrediënten, gescheiden door komma's") {
                    TextField("kip, rijst, wortel", text: $ingredients, axis: .vertical)
                        .lineLimit(3...8)
                }
                if aiAvailable {
                    Toggle("Ook laten beoordelen door AI", isOn: $useAI)
                }
            }
            .screenBackground()
            .navigationTitle(initial == nil ? "Voeding toevoegen" : "Voeding aanpassen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Annuleren") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Bewaren") {
                        let list = ingredients
                            .split(whereSeparator: { ",;\n".contains($0) })
                            .map { $0.trimmingCharacters(in: .whitespaces) }
                            .filter { !$0.isEmpty }
                        onSave(initial, name.trimmingCharacters(in: .whitespaces), list, aiAvailable && useAI)
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear {
                guard let initial else { return }
                name = initial.name
                ingredients = initial.ingredients.joined(separator: ", ")
            }
        }
    }
}
