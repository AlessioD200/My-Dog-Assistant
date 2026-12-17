import SwiftUI

/// "Delen met familie" in het profiel.
struct SharingSection: View {
    @Environment(AppStore.self) private var store
    @Binding var toast: String?
    @Binding var showStart: Bool
    @Binding var showJoin: Bool
    @Binding var showInvite: Bool
    @State private var confirmStop = false
    @State private var name = ""
    @State private var actionError: String?

    private var dogName: String { store.state.dog?.name ?? "je hond" }

    var body: some View {
        if let cloud = store.state.cloud {
            Section {
                ForEach(store.state.members) { member in
                    HStack {
                        Image(systemName: member.userId == cloud.userId ? "person.crop.circle.fill" : "person.crop.circle")
                            .foregroundStyle(Theme.forest)
                        Text(member.name)
                        if member.userId == cloud.userId { Text("(jij)").foregroundStyle(Theme.muted) }
                        Spacer()
                        if member.role == "owner" { Text("Eigenaar").font(.footnote).foregroundStyle(Theme.muted) }
                    }
                    .swipeActions {
                        if cloud.role == "owner" && member.userId != cloud.userId {
                            Button("Verwijder", role: .destructive) { remove(member) }
                        }
                    }
                }
                Button("Iemand uitnodigen", systemImage: "person.badge.plus") { showInvite = true }
                HStack {
                    TextField("Jouw naam", text: $name)
                        .submitLabel(.done)
                        .onSubmit(saveName)
                    if name != cloud.userName && !name.trimmingCharacters(in: .whitespaces).isEmpty {
                        Button("Bewaar", action: saveName)
                    }
                }
            } header: {
                Text("Gedeeld met familie")
            } footer: {
                VStack(alignment: .leading, spacing: 4) {
                    Text(statusText)
                    if let actionError { Text(actionError).foregroundStyle(Theme.bad) }
                }
            }
            Section {
                Button("Nu synchroniseren", systemImage: "arrow.triangle.2.circlepath") {
                    Task { await store.sync() }
                }
                .disabled(store.isSyncing)
                Button("Stop met delen", systemImage: "person.2.slash", role: .destructive) { confirmStop = true }
            }
            .onAppear { name = cloud.userName }
            .confirmationDialog(
                "Stoppen met delen?", isPresented: $confirmStop, titleVisibility: .visible
            ) {
                Button("Stop met delen", role: .destructive, action: stop)
            } message: {
                Text("\(dogName) blijft op dit toestel staan, maar je ziet de anderen niet meer en zij zien jou niet meer.")
            }
        } else {
            Section {
                Text("Deel \(dogName) met familie of vrienden. Iedereen kan invullen of hij gegeten heeft of buiten is geweest, en jullie krijgen een melding als iemand iets invult.")
                    .font(.subheadline)
                Button("Delen met familie starten", systemImage: "person.2.fill") { showStart = true }
                Button("Hond van iemand anders volgen", systemImage: "link") { showJoin = true }
            } header: {
                Text("Delen met familie")
            }
        }
    }

    private var statusText: String {
        if let error = store.syncError { return error }
        if store.isSyncing { return "Bezig met synchroniseren…" }
        if let last = store.state.lastSyncAt { return "Laatst gesynchroniseerd om \(TimeUtils.clock(last))." }
        return "Nog niet gesynchroniseerd."
    }

    private func saveName() {
        let value = name.trimmingCharacters(in: .whitespaces)
        guard !value.isEmpty else { return }
        Task {
            do {
                try await store.renameMe(value)
                actionError = nil
            } catch {
                actionError = error.localizedDescription
            }
        }
    }

    private func remove(_ member: HouseholdMember) {
        Task {
            do {
                try await store.removeMember(member)
                actionError = nil
            } catch {
                actionError = error.localizedDescription
            }
        }
    }

    private func stop() {
        Task {
            do {
                try await store.stopSharing()
                toast = "Je deelt \(dogName) niet meer."
            } catch {
                actionError = error.localizedDescription
            }
        }
    }
}

/// Eerste keer delen: naam invullen, daarna meteen een uitnodiging tonen.
struct StartSharingSheet: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    var onStarted: () -> Void

    @State private var name = ""
    @State private var busy = false
    @State private var error: String?
    @State private var started = false

    var body: some View {
        NavigationStack {
            if started {
                InviteContent(onDone: { dismiss() })
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Delen met familie").font(.title.bold())
                        Text("Je hond komt online te staan op de My DOG-server. Je hebt geen e-mail of wachtwoord nodig, alleen een naam zodat de anderen zien dat jij het was.")
                            .foregroundStyle(Theme.muted)
                        TextField("Jouw naam (bv. Mama)", text: $name)
                            .textContentType(.givenName)
                            .field()
                            .padding(.top, 8)
                        if let error {
                            Label(error, systemImage: "exclamationmark.triangle.fill")
                                .font(.subheadline).foregroundStyle(Theme.bad)
                        }
                        Button(action: start) {
                            HStack {
                                if busy { ProgressView().tint(.white) }
                                Text("Start delen").frame(maxWidth: .infinity)
                            }
                        }
                        .buttonStyle(.borderedProminent)
                        .controlSize(.large)
                        .disabled(busy || name.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                    .padding(24)
                }
                .screenBackground()
                .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Annuleren") { dismiss() } } }
                .onAppear { name = store.myName }
            }
        }
    }

    private func start() {
        busy = true
        error = nil
        Task {
            do {
                try await store.startSharing(
                    name: name.trimmingCharacters(in: .whitespaces), serverURL: AppConfig.serverURL)
                started = true
                onStarted()
            } catch {
                self.error = error.localizedDescription
            }
            busy = false
        }
    }
}

struct InviteSheet: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack { InviteContent(onDone: { dismiss() }) }
    }
}

/// Maakt een uitnodiging en laat code en deelknop zien.
private struct InviteContent: View {
    @Environment(AppStore.self) private var store
    var onDone: () -> Void

    @State private var invite: InviteDTO?
    @State private var error: String?

    private var dogName: String { store.state.dog?.name ?? "mijn hond" }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("Nodig iemand uit").font(.title.bold())
                Text("Stuur de link of de code naar familie of vrienden. Zij openen My DOG en kiezen \"Hond van iemand anders\".")
                    .foregroundStyle(Theme.muted)
                if let invite {
                    VStack(spacing: 6) {
                        Text("Uitnodigingscode").font(.subheadline).foregroundStyle(Theme.muted)
                        Text(display(invite.code))
                            .font(.system(size: 36, weight: .bold, design: .monospaced))
                            .foregroundStyle(Theme.forest)
                            .textSelection(.enabled)
                        Text("Geldig tot \(invite.expiresAt.formatted(date: .abbreviated, time: .omitted))")
                            .font(.footnote).foregroundStyle(Theme.muted)
                    }
                    .frame(maxWidth: .infinity)
                    .card()
                    ShareLink(item: message(invite)) {
                        Label("Deel uitnodiging", systemImage: "square.and.arrow.up").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.large)
                } else if let error {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .foregroundStyle(Theme.bad)
                    Button("Opnieuw proberen", action: load).buttonStyle(.bordered)
                } else {
                    ProgressView().frame(maxWidth: .infinity).padding()
                }
            }
            .padding(24)
        }
        .screenBackground()
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Klaar", action: onDone) } }
        .task { load() }
    }

    private func display(_ code: String) -> String {
        let clean = JoinInvite.normalizedCode(code)
        return clean.count == 8 ? "\(clean.prefix(4))-\(clean.suffix(4))" : clean
    }

    private func message(_ invite: InviteDTO) -> String {
        "Volg \(dogName) in My DOG! Open deze link: \(invite.link)\nOf vul de code \(display(invite.code)) in de app in."
    }

    private func load() {
        error = nil
        Task {
            do {
                invite = try await store.createInvite()
            } catch {
                self.error = error.localizedDescription
            }
        }
    }
}

/// "Hond van iemand anders" vanuit het profiel.
struct JoinHouseholdSheet: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    var onJoined: (String) -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Hond van iemand anders").font(.title.bold())
                    Label("Je eigen gegevens op dit toestel worden vervangen.", systemImage: "info.circle")
                        .font(.footnote).foregroundStyle(Theme.muted)
                    JoinForm(invite: nil) {
                        onJoined(store.state.dog?.name ?? "de hond")
                        dismiss()
                    }
                    .padding(.top, 8)
                }
                .padding(24)
            }
            .screenBackground()
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Annuleren") { dismiss() } } }
        }
    }
}
