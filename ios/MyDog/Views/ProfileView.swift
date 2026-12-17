import SwiftUI
import UserNotifications

struct ProfileView: View {
    @Environment(AppStore.self) private var store
    @Environment(\.openURL) private var openURL
    @Binding var toast: String?
    @State private var backendUrl = ""
    @State private var appToken = ""
    @State private var notificationsAllowed = true
    @State private var myName = ""
    // De sheets hangen hier en niet in SharingSection: die wisselt van inhoud zodra het delen start.
    @State private var showStart = false
    @State private var showJoin = false
    @State private var showInvite = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Je hond") {
                    DogForm(initial: store.state.dog, buttonTitle: "Bewaren") { dog in
                        store.saveDog(dog)
                        toast = "Profiel bewaard."
                    }
                    .padding(.vertical, 6)
                }

                if let dog = store.state.dog, let breed = BreedCatalog.shared.find(dog.breed) {
                    Section {
                        NavigationLink {
                            BreedDetailView(breed: breed, dogWeight: dog.weightKg)
                        } label: {
                            Label("Over de \(breed.name)", systemImage: "book.fill")
                        }
                    }
                }

                if store.state.cloud == nil {
                    Section {
                        TextField("Jouw naam", text: $myName)
                            .submitLabel(.done)
                            .onSubmit { store.saveMyName(myName) }
                    } header: {
                        Text("Jij")
                    } footer: {
                        Text("Je naam staat bij alles wat je invult, zoals \"Buiten geweest\".")
                    }
                }

                SharingSection(toast: $toast, showStart: $showStart, showJoin: $showJoin, showInvite: $showInvite)

                Section("Meldingen") {
                    if notificationsAllowed {
                        Label("Meldingen staan aan", systemImage: "bell.badge.fill")
                    } else {
                        Text("Meldingen staan uit. Zet ze aan om herinneringen te krijgen.")
                        Button("Instellingen openen") {
                            if let url = URL(string: UIApplication.openNotificationSettingsURLString) { openURL(url) }
                        }
                    }
                }

                if AppConfig.aiEnabled {
                    Section {
                        TextField(AppConfig.serverURL, text: $backendUrl)
                            .keyboardType(.URL)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                        SecureField("App-sleutel", text: $appToken)
                        Button("Bewaren") {
                            var settings = store.state.settings
                            settings.backendUrl = backendUrl.trimmingCharacters(in: .whitespaces)
                            settings.appToken = appToken.trimmingCharacters(in: .whitespaces)
                            store.saveSettings(settings)
                            toast = "Instellingen bewaard."
                        }
                    } header: {
                        Text("AI-server")
                    } footer: {
                        Text("Nodig voor foto's en voor voeding die niet in de ingebouwde lijst staat. Zie backend/README.md.")
                    }
                }
            }
            .screenBackground()
            .onDisappear { if store.state.cloud == nil { store.saveMyName(myName) } }
            .sheet(isPresented: $showStart) { StartSharingSheet { toast = "Delen staat aan." } }
            .sheet(isPresented: $showInvite) { InviteSheet() }
            .sheet(isPresented: $showJoin) { JoinHouseholdSheet { name in toast = "Je volgt nu \(name)." } }
            .navigationTitle("Profiel")
            .onAppear {
                myName = store.myName
                backendUrl = store.state.settings.backendUrl
                appToken = store.state.settings.appToken
            }
            .task {
                let settings = await UNUserNotificationCenter.current().notificationSettings()
                notificationsAllowed = settings.authorizationStatus == .authorized
            }
        }
    }
}
