import SwiftUI

struct OnboardingView: View {
    @Environment(AppStore.self) private var store

    private enum Step { case choose, ownDog, join }
    @State private var step: Step = .choose
    @State private var myName = ""

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                if step != .choose {
                    Button {
                        withAnimation { step = .choose }
                    } label: {
                        Label("Terug", systemImage: "chevron.left")
                    }
                    .padding(.bottom, 4)
                }
                AnimatedDog(mood: .happy)
                    .scaleEffect(0.9)
                    .frame(maxWidth: .infinity)
                    .frame(height: 162)
                Text("Welkom bij My DOG").font(.largeTitle.bold()).padding(.top, 8)

                switch step {
                case .choose: choose
                case .ownDog: ownDog
                case .join: join
                }
            }
            .padding(24)
        }
        .screenBackground()
        .onAppear { if store.pendingJoin != nil { step = .join } }
        .onChange(of: store.pendingJoin) { _, invite in if invite != nil { step = .join } }
    }

    private var choose: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Hoe wil je beginnen?").foregroundStyle(Theme.muted)
            optionCard(
                title: "Mijn eigen hond", text: "Maak een voedings- en drinkschema voor je hond.",
                symbol: "pawprint.fill"
            ) { withAnimation { step = .ownDog } }
            optionCard(
                title: "Aansluiten bij een gezin",
                text: "Sluit aan bij het gezin van iemand anders met een uitnodigingscode of link.",
                symbol: "person.2.fill"
            ) { withAnimation { step = .join } }
        }
        .padding(.top, 4)
    }

    private func optionCard(title: String, text: String, symbol: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: symbol)
                    .font(.title2)
                    .foregroundStyle(Theme.forest)
                    .frame(width: 52, height: 52)
                    .background(Theme.forestLight, in: Circle())
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).font(.headline).foregroundStyle(Theme.ink)
                    Text(text).font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right").foregroundStyle(Theme.muted)
            }
            .card()
        }
        .buttonStyle(.plain)
    }

    private var ownDog: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Vertel ons wie je hond is. We maken meteen een voedings- en drinkschema dat je later kunt aanpassen.")
                .foregroundStyle(Theme.muted)
            TextField("Jouw naam (bv. Wendy)", text: $myName)
                .textContentType(.givenName)
                .field()
            Text("Zo zie je later wie met de hond buiten is geweest of hem eten gaf, ook als je het met familie deelt.")
                .font(.footnote)
                .foregroundStyle(Theme.muted)
            DogForm(initial: nil, buttonTitle: "Start") { dog in
                store.saveMyName(myName)
                store.saveDog(dog)
                Task { _ = await NotificationScheduler.requestPermission() }
            }
            .padding(.top, 4)
        }
    }

    private var join: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Vul de code of plak de link die je kreeg. Je ziet dan wie de hond eten en water geeft en wanneer hij buiten is geweest.")
                .foregroundStyle(Theme.muted)
            JoinForm(invite: store.pendingJoin) {
                Task { _ = await NotificationScheduler.requestPermission() }
            }
            .padding(.top, 4)
        }
    }
}
