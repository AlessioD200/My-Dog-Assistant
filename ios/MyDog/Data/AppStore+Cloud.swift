import Foundation
import UIKit

/// Delen met familie en vrienden: een eigen account zonder e-mail, een gedeelde hond op de server en
/// een lijst gebeurtenissen die elk toestel ophaalt en toepast.
extension AppStore {
    private func makeAPI() -> (SyncAPI, CloudLink)? {
        guard let link = state.cloud, let token = KeychainStore.token() else { return nil }
        return (SyncAPI(baseURL: link.serverURL, token: token), link)
    }

    // MARK: Starten, uitnodigen en stoppen

    /// Zet de eigen hond online en maakt een account met alleen een naam.
    func startSharing(name: String, serverURL: String) async throws {
        guard let dog = state.dog else { throw SyncError(message: "Voeg eerst je hond toe.") }
        let base = SyncAPI.normalized(serverURL)
        var api = SyncAPI(baseURL: base)
        let user = try await api.createUser(name: name)
        api.token = user.token
        let dogId = UUID().uuidString.lowercased()
        _ = dog
        let profile = try JSONValue(encoding: SharedProfile(state: state))
        let version = try await api.createDog(id: dogId, profile: profile)
        KeychainStore.saveToken(user.token)
        update { state in
            state.cloud = CloudLink(
                serverURL: base, userId: user.userId, userName: name, dogId: dogId, role: "owner", pushToken: nil)
            state.members = [HouseholdMember(userId: user.userId, name: name, role: "owner")]
            state.profileVersion = version
            state.profileDirty = false
            state.pendingEvents = []
            state.eventCursor = 0
            state.settings.userName = name
        }
        enablePush()
    }

    /// Voegt je toe aan de hond van iemand anders. Je eigen gegevens op dit toestel worden vervangen.
    func joinHousehold(code: String, serverURL: String, name: String) async throws {
        if state.cloud != nil { throw SyncError(message: "Stop eerst met delen voordat je een andere hond volgt.") }
        let base = SyncAPI.normalized(serverURL)
        var api = SyncAPI(baseURL: base)
        let user = try await api.createUser(name: name)
        api.token = user.token
        let dto = try await api.join(code: code)
        guard let profile = SharedProfile.decode(dto.profile, fallbackId: dto.id), !profile.dogs.isEmpty else {
            throw SyncError(message: "Onverwacht antwoord van de server.")
        }
        KeychainStore.saveToken(user.token)
        update { state in
            // Alle eigen honden op dit toestel worden vervangen door die van het gezin.
            state.dogs = profile.dogs.map { DogData(id: $0.id, dog: $0.dog, schedule: $0.schedule) }
            state.activeDogId = state.dogs.first?.id
            state.pendingEvents = []
            state.eventCursor = 0
            state.cloud = CloudLink(
                serverURL: base, userId: user.userId, userName: name, dogId: dto.id, role: "member", pushToken: nil)
            state.members = dto.members
            state.profileVersion = dto.version
            state.profileDirty = false
            state.settings.userName = name
        }
        pendingJoin = nil
        enablePush()
        await sync()
    }

    func createInvite() async throws -> InviteDTO {
        guard let (api, link) = makeAPI() else { throw SyncError(message: "Je deelt deze hond nog niet.") }
        return try await api.createInvite(dogId: link.dogId)
    }

    func renameMe(_ name: String) async throws {
        guard let (api, _) = makeAPI() else { return }
        try await api.rename(name)
        update { state in
            state.cloud?.userName = name
            state.settings.userName = name
            if let id = state.cloud?.userId, let index = state.members.firstIndex(where: { $0.userId == id }) {
                state.members[index].name = name
            }
        }
    }

    func removeMember(_ member: HouseholdMember) async throws {
        guard let (api, link) = makeAPI() else { return }
        try await api.removeMember(dogId: link.dogId, userId: member.userId)
        update { state in state.members.removeAll { $0.userId == member.userId } }
    }

    /// Stopt met delen. De hond en alle gegevens blijven op dit toestel staan.
    func stopSharing() async throws {
        if let (api, link) = makeAPI() {
            do {
                if let pushToken = link.pushToken { try? await api.unregisterDevice(pushToken: pushToken) }
                try await api.leave(dogId: link.dogId)
            } catch let error as SyncError where !error.isUnauthorized {
                throw error
            }
        }
        KeychainStore.deleteToken()
        update { state in
            state.cloud = nil
            state.members = []
            state.pendingEvents = []
            state.eventCursor = 0
            state.profileVersion = 0
            state.profileDirty = false
            state.lastSyncAt = nil
        }
        syncError = nil
    }

    // MARK: Pushmeldingen

    func enablePush() {
        UIApplication.shared.registerForRemoteNotifications()
    }

    func registerPushToken(_ token: String) {
        guard let (api, _) = makeAPI() else { return }
        Task {
            if (try? await api.registerDevice(pushToken: token)) != nil {
                update { state in state.cloud?.pushToken = token }
            }
        }
    }

    // MARK: Synchroniseren

    /// Start een synchronisatie zonder te wachten; meerdere verzoeken worden samengevoegd.
    func requestSync() {
        guard state.cloud != nil else { return }
        if isSyncing {
            syncPending = true
            return
        }
        Task { await sync() }
    }

    func sync() async {
        guard state.cloud != nil else { return }
        if isSyncing {
            syncPending = true
            return
        }
        isSyncing = true
        defer { isSyncing = false }
        repeat {
            syncPending = false
            guard let (api, link) = makeAPI() else {
                syncError = "Je account ontbreekt. Stop met delen en begin opnieuw."
                return
            }
            do {
                try await flushEvents(api, link)
                try await pushProfile(api, link)
                try await pullProfile(api, link)
                try await pullEvents(api, link)
                syncError = nil
                update { state in state.lastSyncAt = Date() }
            } catch let error as SyncError {
                syncError = error.isUnauthorized ? "Je hebt geen toegang meer tot deze hond." : error.message
            } catch {
                syncError = error.localizedDescription
            }
        } while syncPending
    }

    private func flushEvents(_ api: SyncAPI, _ link: CloudLink) async throws {
        while !state.pendingEvents.isEmpty {
            let batch = Array(state.pendingEvents.prefix(50))
            try await api.postEvents(dogId: link.dogId, events: batch)
            let sent = Set(batch.map(\.id))
            update { state in state.pendingEvents.removeAll { sent.contains($0.id) } }
        }
    }

    private func pushProfile(_ api: SyncAPI, _ link: CloudLink) async throws {
        guard state.profileDirty, !state.dogs.isEmpty else { return }
        let profile = try JSONValue(encoding: SharedProfile(state: state))
        let version = try await api.putProfile(dogId: link.dogId, profile: profile)
        update { state in
            state.profileVersion = version
            state.profileDirty = false
        }
    }

    private func pullProfile(_ api: SyncAPI, _ link: CloudLink) async throws {
        guard !state.profileDirty else { return }
        let dto = try await api.dog(id: link.dogId)
        let profile = SharedProfile.decode(dto.profile, fallbackId: link.dogId)
        update { state in
            state.members = dto.members
            guard let profile, !profile.dogs.isEmpty, dto.version != state.profileVersion else { return }
            Self.merge(profile, into: &state)
            state.profileVersion = dto.version
        }
    }

    /// Verwerkt het gezinsprofiel: bijwerken, nieuwe honden toevoegen en verdwenen honden weghalen.
    nonisolated static func merge(_ profile: SharedProfile, into state: inout AppState) {
        let remoteIds = Set(profile.dogs.map(\.id))
        // Wat een lokale hond met eigen id niet in het profiel staat, is door iemand anders verwijderd.
        state.dogs.removeAll { !remoteIds.contains($0.id) }
        for shared in profile.dogs {
            if let index = state.dogs.firstIndex(where: { $0.id == shared.id }) {
                let oldTimes = Dictionary(
                    uniqueKeysWithValues: state.dogs[index].schedule.map { ($0.id, $0.hour * 60 + $0.minute) })
                state.dogs[index].dog = shared.dog
                state.dogs[index].schedule = shared.schedule
                let ids = Set(shared.schedule.map(\.id))
                state.dogs[index].retries.removeAll { !ids.contains($0.scheduleItemId) }
                state.dogs[index].overrides.removeAll { override in
                    guard let item = shared.schedule.first(where: { $0.id == override.scheduleItemId }) else {
                        return true
                    }
                    return oldTimes[item.id] != item.hour * 60 + item.minute
                }
            } else {
                state.dogs.append(DogData(id: shared.id, dog: shared.dog, schedule: shared.schedule))
            }
        }
        if state.activeDogId == nil || !state.dogs.contains(where: { $0.id == state.activeDogId }) {
            state.activeDogId = state.dogs.first?.id
        }
    }

    private func pullEvents(_ api: SyncAPI, _ link: CloudLink) async throws {
        var hasMore = true
        while hasMore {
            let page = try await api.events(dogId: link.dogId, after: state.eventCursor)
            showBanner(for: page.events, mine: link.userId)
            update { state in
                for event in page.events { Self.apply(event, to: &state) }
                state.eventCursor = max(state.eventCursor, page.cursor)
            }
            hasMore = page.hasMore && !page.events.isEmpty
        }
    }

    /// Laat de nieuwste gebeurtenis van iemand anders zien, maar alleen als ze vers is: een toestel dat
    /// net online komt, speelt niet alle oude berichten af.
    private func showBanner(for events: [RemoteEvent], mine: String) {
        let known = Set(state.dogs.flatMap { $0.logs.map(\.id) + $0.outside.map(\.id) })
        let fresh = events.filter {
            $0.userId != mine && !known.contains($0.id) && Date().timeIntervalSince($0.at) < 10 * 60
        }
        guard let latest = fresh.max(by: { $0.at < $1.at }),
            let banner = LiveBannerComposer.banner(for: latest, dogName: Self.dogName(for: latest, in: state))
        else { return }
        self.banner = banner
    }

    /// De naam van de hond waar een gebeurtenis bij hoort.
    nonisolated static func dogName(for event: RemoteEvent, in state: AppState) -> String {
        let id = (event.payload["dogId"]?.stringValue ?? "").lowercased()
        return (state.dogs.first { $0.id == id } ?? state.dogs.first)?.dog.name ?? "je hond"
    }

    /// Past een gebeurtenis van iemand anders toe op de juiste hond. Bekende gebeurtenissen (ook je eigen) worden overgeslagen.
    nonisolated static func apply(_ event: RemoteEvent, to state: inout AppState) {
        let dogId = (event.payload["dogId"]?.stringValue ?? "").lowercased()
        guard let index = state.dogs.firstIndex(where: { $0.id == dogId }) ?? (state.dogs.isEmpty ? nil : 0) else {
            return
        }
        switch event.kind {
        case "meal":
            guard let payload = try? event.payload.decoded(MealEventPayload.self),
                !state.dogs[index].logs.contains(where: { $0.id == payload.logId })
            else { return }
            state.dogs[index].logs.append(
                FeedingLog(
                    id: payload.logId, scheduleItemId: payload.scheduleItemId, type: payload.mealType,
                    plannedAt: payload.plannedAt, recordedAt: event.at, outcome: payload.outcome,
                    attempt: payload.attempt, byName: event.userName, byUserId: event.userId))
            state.dogs[index].retries.removeAll {
                $0.scheduleItemId == payload.scheduleItemId && $0.originalPlannedAt == payload.plannedAt
            }
            if let retry = payload.retry { state.dogs[index].retries.append(retry) }
            if let override = payload.override {
                state.dogs[index].overrides.removeAll {
                    $0.scheduleItemId == override.scheduleItemId && $0.date == override.date
                }
                state.dogs[index].overrides.append(override)
            }
        case "outside":
            guard let payload = try? event.payload.decoded(OutsideEventPayload.self),
                !state.dogs[index].outside.contains(where: { $0.id == payload.logId })
            else { return }
            state.dogs[index].outside.append(
                OutsideLog(
                    id: payload.logId, at: event.at, activities: payload.activities, byName: event.userName,
                    byUserId: event.userId, weather: payload.weather))
        default:
            break
        }
    }
}

extension JoinInvite {
    /// Haalt de code (en eventueel de server) uit een geplakte link, een `mydog://`-link of een losse code.
    static func parse(_ text: String) -> JoinInvite? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        if let url = URL(string: trimmed), let scheme = url.scheme?.lowercased(), url.host != nil {
            let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
            if scheme == "mydog" {
                guard let code = items.first(where: { $0.name == "code" })?.value else { return nil }
                return JoinInvite(code: normalizedCode(code), serverURL: items.first { $0.name == "server" }?.value)
            }
            if let host = url.host, let code = url.pathComponents.drop(while: { $0 != "join" }).dropFirst().first {
                let origin = "\(scheme)://\(host)" + (url.port.map { ":\($0)" } ?? "")
                return JoinInvite(code: normalizedCode(code), serverURL: origin)
            }
            return nil
        }
        let code = normalizedCode(trimmed)
        return code.count == 8 ? JoinInvite(code: code, serverURL: nil) : nil
    }

    static func normalizedCode(_ raw: String) -> String {
        raw.uppercased().filter { $0.isLetter || $0.isNumber }
    }

    /// "ABCD-EFGH" voor in het scherm.
    var display: String {
        code.count == 8 ? "\(code.prefix(4))-\(code.suffix(4))" : code
    }
}
