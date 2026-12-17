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
    @State private var showAddDog = false
    @State private var showPlace = false
    @State private var dogToDelete: DogData?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    ForEach(store.state.dogs) { data in
                        HStack {
                            Image(systemName: data.id == store.state.active?.id ? "pawprint.circle.fill" : "pawprint.circle")
                                .foregroundStyle(Theme.forest)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(data.dog.name)
                                if !data.dog.breed.isEmpty {
                                    Text(data.dog.breed).font(.footnote).foregroundStyle(Theme.muted)
                                }
                            }
                            Spacer()
                            if data.id == store.state.active?.id {
                                Text("Gekozen").font(.footnote).foregroundStyle(Theme.muted)
                            }
                        }
                        .contentShape(Rectangle())
                        .onTapGesture { store.switchDog(data.id) }
                        .swipeActions {
                            if store.state.dogs.count > 1 {
                                Button("Verwijder", role: .destructive) { dogToDelete = data }
                            }
                        }
                    }
                    Button("Hond toevoegen", systemImage: "plus") { showAddDog = true }
                } header: {
                    Text("Mijn honden")
                } footer: {
                    if store.state.dogs.count > 1 { Text("Veeg een hond naar links om te verwijderen.") }
                }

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

                Section {
                    if let place = store.state.settings.weatherPlace {
                        Label(place.name, systemImage: "location.fill")
                        Button("Andere plaats kiezen") { showPlace = true }
                        Button("Weer uitzetten", role: .destructive) { store.saveWeatherPlace(nil) }
                    } else {
                        Button("Plaats instellen", systemImage: "cloud.sun.fill") { showPlace = true }
                    }
                } header: {
                    Text("Weer")
                } footer: {
                    Text("Voor wandeladvies bij warm of nat weer. Alleen de plaatsnaam gaat naar Open-Meteo, je locatie wordt niet gevolgd.")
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
            .sheet(isPresented: $showAddDog) { AddDogSheet { name in toast = "\(name) is toegevoegd." } }
            .sheet(isPresented: $showPlace) { PlacePicker() }
            .confirmationDialog(
                "Hond verwijderen?", isPresented: Binding(get: { dogToDelete != nil }, set: { if !$0 { dogToDelete = nil } }),
                titleVisibility: .visible
            ) {
                Button("Verwijder \(dogToDelete?.dog.name ?? "hond")", role: .destructive) {
                    if let dogToDelete { store.deleteDog(dogToDelete.id) }
                    dogToDelete = nil
                }
            } message: {
                Text("Het schema en alles wat is ingevuld voor deze hond verdwijnt. Dit geldt ook voor je gezin.")
            }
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
