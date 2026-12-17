import SwiftUI

/// Formulier om je aan te sluiten bij de hond van iemand anders, met een uitnodigingscode of -link.
struct JoinForm: View {
    @Environment(AppStore.self) private var store
    var invite: JoinInvite?
    var onJoined: () -> Void

    @State private var name = ""
    @State private var codeText = ""
    @State private var busy = false
    @State private var error: String?

    private var parsed: JoinInvite? { JoinInvite.parse(codeText) }
    private var canJoin: Bool {
        !name.trimmingCharacters(in: .whitespaces).isEmpty && parsed != nil
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            TextField("Jouw naam (bv. Wendy)", text: $name)
                .textContentType(.givenName)
                .field()
            TextField("Uitnodigingscode of link", text: $codeText)
                .textInputAutocapitalization(.characters)
                .autocorrectionDisabled()
                .field()
            if let error {
                Label(error, systemImage: "exclamationmark.triangle.fill")
                    .font(.subheadline)
                    .foregroundStyle(Theme.bad)
            }
            Button {
                join()
            } label: {
                HStack {
                    if busy { ProgressView().tint(.white) }
                    Text("Toevoegen").frame(maxWidth: .infinity)
                }
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(!canJoin || busy)
            .padding(.top, 4)
        }
        .onAppear {
            if let invite, codeText.isEmpty { codeText = invite.display }
            if name.isEmpty { name = store.myName }
        }
    }

    private func join() {
        guard let parsed else { return }
        let base = parsed.serverURL ?? invite?.serverURL ?? AppConfig.serverURL
        busy = true
        error = nil
        Task {
            do {
                try await store.joinHousehold(
                    code: parsed.code, serverURL: base, name: name.trimmingCharacters(in: .whitespaces))
                onJoined()
            } catch {
                self.error = error.localizedDescription
            }
            busy = false
        }
    }
}

/// Dezelfde uitnodiging in een sheet, voor een link die de app opent.
struct JoinSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(AppStore.self) private var store
    var invite: JoinInvite

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Je bent uitgenodigd").font(.title.bold())
                    Text("Vul je naam in om de hond te volgen. Je ziet dan wie hem eten en water geeft en wanneer hij buiten is geweest.")
                        .foregroundStyle(Theme.muted)
                    if store.state.dog != nil {
                        Label("Je eigen gegevens op dit toestel worden vervangen.", systemImage: "info.circle")
                            .font(.footnote)
                            .foregroundStyle(Theme.muted)
                    }
                    JoinForm(invite: invite) { dismiss() }.padding(.top, 8)
                }
                .padding(24)
            }
            .screenBackground()
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Annuleren") { dismiss() } } }
        }
    }
}
