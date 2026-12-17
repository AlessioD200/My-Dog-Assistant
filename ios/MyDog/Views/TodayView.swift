import SwiftUI

struct TodayView: View {
    @Environment(AppStore.self) private var store
    var onOpenCheck: () -> Void
    @Binding var toast: String?
    @State private var askOutside = false
    @State private var addDog = false

    private static let dateFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "nl_BE")
        formatter.dateFormat = "EEEE d MMMM"
        return formatter
    }()

    var body: some View {
        // Elke 30 seconden opnieuw berekenen, zodat "Aan de beurt" en de stemming van de hond vanzelf veranderen.
        TimelineView(.periodic(from: .now, by: 30)) { context in
            let now = context.date
            let state = store.state
            let meals = SchedulePlanner.dayPlan(state, day: now, now: now)
            let report = HealthEvaluator.evaluate(state, now: now)
            let dogName = state.dog?.name ?? "je hond"
            let todayOutside = state.outside.filter { TimeUtils.isSameDay($0.at, now) }.sorted { $0.at > $1.at }

            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    header(now: now, state: state)
                    Text("Hoi \(dogName) 👋").font(.largeTitle.bold())
                    DogSwitcher { addDog = true }

                    DogScene(mood: mood(now: now, meals: meals, state: state))
                        .padding(.vertical, 4)

                    overview(meals: meals, outside: todayOutside)

                    WeatherCard()

                    if let fact = DailyFact.item(for: now, breed: state.dog.flatMap { BreedCatalog.shared.find($0.breed) }) {
                        Label {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(fact.title).font(.footnote.weight(.semibold)).foregroundStyle(Theme.moderate)
                                Text(fact.text).font(.subheadline).foregroundStyle(Theme.ink)
                            }
                        } icon: {
                            Image(systemName: "lightbulb.fill").foregroundStyle(Theme.moderate)
                        }
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(
                            Theme.moderate.opacity(0.13),
                            in: RoundedRectangle(cornerRadius: Theme.cardRadius, style: .continuous))
                    }

                    StatusCard(dogName: dogName, report: report).padding(.top, 4)

                    if let dog = state.dog, let assessment = FeedingAdvisor.assess(state, now: now) {
                        NutritionCard(dog: dog, assessment: assessment) { store.distributePortions() }
                    }

                    Text("Vandaag").font(.title2.bold()).padding(.top, 16)
                    if meals.isEmpty {
                        Text("Nog niets gepland. Voeg momenten toe in het tabblad Schema.")
                            .foregroundStyle(Theme.muted)
                    }
                    ForEach(meals) { meal in
                        MealCard(meal: meal) { outcome in
                            if let decision = store.record(meal, outcome: outcome) { toast = decision.message }
                        }
                    }

                    Button {
                        askOutside = true
                    } label: {
                        Label("Buiten geweest", systemImage: "tree.fill").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(Theme.apricot)
                    .foregroundStyle(Theme.ink)
                    .controlSize(.large)
                    .padding(.top, 4)
                    .sheet(isPresented: $addDog) {
                        AddDogSheet { name in toast = "\(name) is toegevoegd." }
                    }
                    .sheet(isPresented: $askOutside) {
                        OutsideSheet(dogName: dogName) { activities, time in
                            store.recordOutside(activities, at: time)
                            toast = "Genoteerd: \(dogName) is buiten geweest."
                        }
                    }
                    .sensoryFeedback(.success, trigger: todayOutside.count)

                    let feed = activity(state: state, now: now)
                    if !feed.isEmpty {
                        Text("Activiteit").font(.title2.bold()).padding(.top, 16)
                        VStack(spacing: 0) {
                            ForEach(Array(feed.enumerated()), id: \.element.id) { index, entry in
                                if index > 0 { Divider() }
                                ActivityRow(entry: entry)
                            }
                        }
                        .card(padding: 4)
                    }

                    Button(action: onOpenCheck) {
                        Label("Mag mijn hond dit eten?", systemImage: "magnifyingglass").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.large)
                    .padding(.top, 12)

                    Text("Tips").font(.title2.bold()).padding(.top, 16)
                    ForEach(report.tips) { tip in TipCard(tip: tip) }
                }
                .padding(20)
            }
            .refreshable { await store.sync() }
            .screenBackground()
        }
    }

    private func header(now: Date, state: AppState) -> some View {
        HStack {
            Text(Self.dateFormatter.string(from: now).prefix(1).uppercased() + Self.dateFormatter.string(from: now).dropFirst())
                .foregroundStyle(Theme.muted)
            Spacer()
            if state.cloud != nil {
                HStack(spacing: 4) {
                    Image(systemName: store.syncError == nil ? "person.2.fill" : "exclamationmark.arrow.triangle.2.circlepath")
                    Text(store.syncError == nil ? "\(max(state.members.count, 1)) personen" : "Offline")
                }
                .font(.footnote.weight(.semibold))
                .foregroundStyle(store.syncError == nil ? Theme.forest : Theme.bad)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background((store.syncError == nil ? Theme.forest : Theme.bad).opacity(0.12), in: Capsule())
                .accessibilityLabel(store.syncError == nil ? "Gedeeld met \(state.members.count) personen" : "Geen verbinding")
            }
        }
    }

    /// Eten, water en buiten in één oogopslag.
    private func overview(meals: [MealStatus], outside: [OutsideLog]) -> some View {
        let food = meals.filter { $0.item.type == .food }
        let water = meals.filter { $0.item.type == .water }
        let lastOutside = outside.first
        return HStack(spacing: 10) {
            OverviewTile(
                symbol: "fork.knife", tint: Theme.apricot,
                value: "\(food.filter { $0.state == .done }.count)/\(food.count)", caption: "Eten")
            OverviewTile(
                symbol: "drop.fill", tint: Theme.forest,
                value: "\(water.filter { $0.state == .done }.count)/\(water.count)", caption: "Water")
            OverviewTile(
                symbol: "tree.fill", tint: Theme.healthy,
                value: lastOutside.map { TimeUtils.clock($0.at) } ?? "–",
                caption: lastOutside.map { "Buiten" + ($0.byName.map { " · \($0)" } ?? "") } ?? "Nog niet buiten")
        }
    }

    private func mood(now: Date, meals: [MealStatus], state: AppState) -> DogMood {
        let hour = TimeUtils.hour(now)
        if hour >= 22 || hour < 7 { return .sleeping }
        if meals.contains(where: { $0.item.type == .food && $0.state == .due }) { return .hungry }
        let recentMeal = state.logs.contains { $0.outcome == .eaten && now.timeIntervalSince($0.recordedAt) < 45 * 60 }
        let recentOutside = state.outside.contains { now.timeIntervalSince($0.at) < 30 * 60 }
        return recentMeal || recentOutside ? .happy : .idle
    }

    private func activity(state: AppState, now: Date) -> [ActivityEntry] {
        let meals = state.logs.filter { TimeUtils.isSameDay($0.recordedAt, now) }.compactMap { log -> ActivityEntry? in
            let label = state.schedule.first { $0.id == log.scheduleItemId }?.label ?? (log.type == .food ? "Maaltijd" : "Water")
            return ActivityEntry(
                id: log.id, at: log.recordedAt, byName: log.byName, symbol: log.type == .food ? "fork.knife" : "drop.fill",
                tint: log.type == .food ? Theme.apricot : Theme.forest,
                text: Self.mealText(label: label, type: log.type, outcome: log.outcome))
        }
        let outside = state.outside.filter { TimeUtils.isSameDay($0.at, now) }.map {
            ActivityEntry(
                id: $0.id, at: $0.at, byName: $0.byName, symbol: $0.symbol, tint: Theme.healthy,
                text: "Buiten geweest · \($0.summary.lowercased())" + ($0.weather.map { " · \($0.short)" } ?? ""))
        }
        return Array((meals + outside).sorted { $0.at > $1.at }.prefix(8))
    }

    private static func mealText(label: String, type: MealType, outcome: Outcome) -> String {
        switch (type, outcome) {
        case (.food, .eaten): "\(label) gegeten"
        case (.food, .partial): "\(label) deels gegeten"
        case (.food, .refused): "\(label) niet gegeten"
        case (.water, .eaten): "\(label) gedronken"
        case (.water, .partial): "\(label) een beetje gedronken"
        case (.water, .refused): "\(label) niet gedronken"
        }
    }
}

struct ActivityEntry: Identifiable {
    var id: String
    var at: Date
    var byName: String?
    var symbol: String
    var tint: Color
    var text: String
}

private struct ActivityRow: View {
    var entry: ActivityEntry

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: entry.symbol)
                .font(.subheadline)
                .foregroundStyle(entry.tint)
                .frame(width: 34, height: 34)
                .background(entry.tint.opacity(0.15), in: Circle())
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 1) {
                Text(entry.text).font(.subheadline.weight(.medium))
                if let name = entry.byName { Text(name).font(.footnote).foregroundStyle(Theme.muted) }
            }
            Spacer()
            Text(TimeUtils.clock(entry.at)).font(.subheadline).foregroundStyle(Theme.muted)
        }
        .padding(12)
    }
}

private struct OverviewTile: View {
    var symbol: String
    var tint: Color
    var value: String
    var caption: String

    var body: some View {
        VStack(spacing: 4) {
            Image(systemName: symbol).foregroundStyle(tint)
            Text(value).font(.title3.bold().monospacedDigit()).foregroundStyle(Theme.ink)
            Text(caption).font(.caption).foregroundStyle(Theme.muted).lineLimit(1).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 12)
        .padding(.horizontal, 4)
        .background(Theme.surface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .shadow(color: Theme.ink.opacity(0.07), radius: 8, y: 2)
        .accessibilityElement(children: .combine)
    }
}
