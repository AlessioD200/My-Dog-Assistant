import SwiftUI

struct ScheduleView: View {
    @Environment(AppStore.self) private var store
    @State private var editing: ScheduleItem?

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text(
                        "Je krijgt op elk moment een melding. Weigert je hond, dan plant de app automatisch een nieuwe "
                            + "poging en schuift de volgende maaltijd op als dat nodig is."
                    )
                    .font(.subheadline)
                    .foregroundStyle(Theme.muted)
                }
                if let dog = store.state.dog, let assessment = FeedingAdvisor.assess(store.state, now: Date()) {
                    Section {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Advies: ± \(assessment.need.grams) g per dag").font(.headline)
                                Text(assessment.plannedGrams.map { "Nu ingesteld: \($0) g" } ?? "Nog geen porties ingesteld")
                                    .font(.subheadline).foregroundStyle(Theme.muted)
                            }
                            Spacer()
                            if let verdict = assessment.verdict {
                                Text(verdict.label).font(.caption.weight(.semibold))
                                    .foregroundStyle(verdict == .good ? Theme.healthy : Theme.moderate)
                            }
                        }
                        if assessment.verdict != .good {
                            Button("Porties automatisch verdelen", systemImage: "wand.and.stars") {
                                store.distributePortions()
                            }
                        }
                    } header: {
                        Text("Voeding voor \(dog.name)")
                    } footer: {
                        Text("Gebaseerd op \(String(format: "%g", dog.weightKg)) kg en leeftijd. Pas gewicht en voer aan in Profiel.")
                    }
                }
                Section("Momenten") {
                    ForEach(store.state.schedule) { item in
                        row(item)
                    }
                    .onDelete { offsets in
                        for index in offsets { store.deleteScheduleItem(id: store.state.schedule[index].id) }
                    }
                }
                Section {
                    Button("Maaltijd toevoegen", systemImage: "fork.knife") {
                        editing = ScheduleItem(id: UUID().uuidString, type: .food, hour: 12, minute: 0, label: "Maaltijd")
                    }
                    Button("Watermoment toevoegen", systemImage: "drop.fill") {
                        editing = ScheduleItem(id: UUID().uuidString, type: .water, hour: 12, minute: 0, label: "Water")
                    }
                }
            }
            .screenBackground()
            .navigationTitle("Schema")
            .sheet(item: $editing) { item in
                ScheduleItemEditor(
                    item: item,
                    isNew: !store.state.schedule.contains { $0.id == item.id },
                    onSave: { store.saveScheduleItem($0) },
                    onDelete: { store.deleteScheduleItem(id: item.id) })
            }
        }
    }

    private func row(_ item: ScheduleItem) -> some View {
        let today = TimeUtils.isoDate(Date())
        let override = store.state.overrides.first { $0.scheduleItemId == item.id && $0.date == today }
        return HStack(spacing: 12) {
            Image(systemName: item.type == .food ? "fork.knife" : "drop.fill")
                .foregroundStyle(item.type == .food ? Theme.apricot : Theme.forest)
                .frame(width: 36, height: 36)
                .background((item.type == .food ? Theme.apricot : Theme.forest).opacity(0.15), in: Circle())
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(item.label).font(.headline)
                Text(String(format: "%02d:%02d", item.hour, item.minute) + (item.amount.isEmpty ? "" : " · \(item.amount)"))
                    .foregroundStyle(Theme.muted)
                if let override {
                    Text(String(format: "Vandaag verschoven naar %02d:%02d", override.hour, override.minute))
                        .font(.caption)
                        .foregroundStyle(Theme.apricot)
                }
            }
            Spacer()
            Toggle(
                "Actief",
                isOn: Binding(
                    get: { item.enabled },
                    set: { value in
                        var copy = item
                        copy.enabled = value
                        store.saveScheduleItem(copy)
                    })
            )
            .labelsHidden()
        }
        .contentShape(Rectangle())
        .onTapGesture { editing = item }
    }
}

private struct ScheduleItemEditor: View {
    @Environment(\.dismiss) private var dismiss
    @State var item: ScheduleItem
    @State private var gramsText: String
    var isNew: Bool
    var onSave: (ScheduleItem) -> Void
    var onDelete: () -> Void

    init(item: ScheduleItem, isNew: Bool, onSave: @escaping (ScheduleItem) -> Void, onDelete: @escaping () -> Void) {
        _item = State(initialValue: item)
        _gramsText = State(initialValue: item.grams.map(String.init) ?? "")
        self.isNew = isNew
        self.onSave = onSave
        self.onDelete = onDelete
    }

    private var time: Binding<Date> {
        Binding(
            get: { TimeUtils.at(Date(), hour: item.hour, minute: item.minute) },
            set: { date in
                item.hour = TimeUtils.hour(date)
                item.minute = TimeUtils.minute(date)
            })
    }

    var body: some View {
        NavigationStack {
            Form {
                Picker("Soort", selection: $item.type) {
                    Text("Eten").tag(MealType.food)
                    Text("Water").tag(MealType.water)
                }
                .pickerStyle(.segmented)
                TextField("Naam", text: $item.label)
                if item.type == .food {
                    TextField("Portie in gram (bv. 150)", text: $gramsText)
                        .keyboardType(.numberPad)
                }
                TextField("Opmerking, bv. \"1 bakje\" (optioneel)", text: $item.amount)
                DatePicker("Tijd", selection: time, displayedComponents: .hourAndMinute)
                if !isNew {
                    Button("Verwijderen", role: .destructive) {
                        onDelete()
                        dismiss()
                    }
                }
            }
            .screenBackground()
            .navigationTitle(isNew ? "Nieuw moment" : "Moment aanpassen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Annuleren") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Bewaren") {
                        if item.label.trimmingCharacters(in: .whitespaces).isEmpty {
                            item.label = item.type == .food ? "Maaltijd" : "Water"
                        }
                        let grams = Int(gramsText.trimmingCharacters(in: .whitespaces))
                        item.grams = item.type == .food ? grams.flatMap { $0 > 0 ? $0 : nil } : nil
                        if let grams = item.grams,
                            item.amount.isEmpty || item.amount.range(of: #"^\d+ g$"#, options: .regularExpression) != nil
                        {
                            item.amount = "\(grams) g"
                        }
                        onSave(item)
                        dismiss()
                    }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}
