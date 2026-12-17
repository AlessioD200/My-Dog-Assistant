import SwiftUI

/// De hele lijst van wat een hond wel en niet mag eten, doorzoekbaar en te filteren.
struct FoodListView: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    private enum Filter: String, CaseIterable, Identifiable {
        case all = "Alles"
        case safe = "Mag"
        case caution = "Met mate"
        case dangerous = "Niet geven"
        var id: String { rawValue }
    }

    @State private var query = ""
    @State private var filter: Filter = .all
    @State private var opened: FoodEntry?

    private var entries: [FoodEntry] {
        let base = store.knowledgeBase.entries
        let filtered = base.filter { entry in
            switch filter {
            case .all: true
            case .safe: entry.verdict == .safe
            case .caution: entry.verdict == .caution
            case .dangerous: entry.verdict == .dangerous
            }
        }
        let q = FoodKnowledgeBase.normalize(query)
        guard !q.isEmpty else {
            return filtered.sorted { $0.displayName.localizedCompare($1.displayName) == .orderedAscending }
        }
        let direct = filtered.filter { entry in
            entry.names.contains { FoodKnowledgeBase.normalize($0).contains(q) }
        }
        if !direct.isEmpty {
            return direct.sorted { $0.displayName.localizedCompare($1.displayName) == .orderedAscending }
        }
        // Geen treffer: toon wat lijkt op wat er getypt is.
        if let close = store.knowledgeBase.suggest(query), filtered.contains(where: { $0.id == close.id }) {
            return [close]
        }
        return []
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Picker("Filter", selection: $filter) {
                        ForEach(Filter.allCases) { Text($0.rawValue).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets())
                }
                Section("\(entries.count) voedingsmiddelen") {
                    ForEach(entries) { entry in
                        Button {
                            opened = entry
                        } label: {
                            HStack {
                                Circle().fill(Theme.color(for: entry.verdict)).frame(width: 10, height: 10)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(entry.displayName).foregroundStyle(Theme.ink)
                                    Text(entry.summary).font(.footnote).foregroundStyle(Theme.muted).lineLimit(1)
                                }
                                Spacer()
                                Text(Theme.label(for: entry.verdict))
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(Theme.color(for: entry.verdict))
                            }
                        }
                    }
                    if entries.isEmpty {
                        Text("Niets gevonden. Typ je het goed? Je kunt de vraag ook stellen in het tabblad Check.")
                            .foregroundStyle(Theme.muted)
                    }
                }
            }
            .screenBackground()
            .navigationTitle("Wat mag mijn hond?")
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Zoek een voedingsmiddel")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Sluiten") { dismiss() } } }
            .sheet(item: $opened) { entry in
                NavigationStack {
                    ScrollView { VerdictCard(result: entry.toResult()).padding(20) }
                        .screenBackground()
                        .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Klaar") { opened = nil } } }
                }
            }
        }
    }
}
