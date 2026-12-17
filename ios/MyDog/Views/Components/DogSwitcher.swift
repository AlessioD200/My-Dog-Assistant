import SwiftUI

/// Kies welke hond je ziet. Verschijnt zodra er meer dan één hond is, of om er een toe te voegen.
struct DogSwitcher: View {
    @Environment(AppStore.self) private var store
    var onAdd: () -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(store.state.dogs) { data in
                    let active = data.id == store.state.active?.id
                    Button {
                        withAnimation(.snappy) { store.switchDog(data.id) }
                    } label: {
                        Text(data.dog.name)
                            .font(.subheadline.weight(.semibold))
                            .padding(.horizontal, 16)
                            .padding(.vertical, 8)
                            .foregroundStyle(active ? Color.white : Theme.ink)
                            .background(active ? Theme.forest : Theme.surface, in: Capsule())
                            .overlay(Capsule().stroke(Theme.ink.opacity(active ? 0 : 0.1)))
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(active ? .isSelected : [])
                }
                Button(action: onAdd) {
                    Label("Hond", systemImage: "plus")
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .foregroundStyle(Theme.forest)
                        .overlay(Capsule().stroke(Theme.forest.opacity(0.5), style: StrokeStyle(lineWidth: 1, dash: [4])))
                }
                .buttonStyle(.plain)
            }
            .padding(.vertical, 2)
        }
        .sensoryFeedback(.selection, trigger: store.state.activeDogId)
    }
}

/// Een extra hond toevoegen.
struct AddDogSheet: View {
    @Environment(AppStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    var onAdded: (String) -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Hond toevoegen").font(.title.bold())
                    Text("Elke hond krijgt een eigen schema, eigen voeding en een eigen logboek.")
                        .foregroundStyle(Theme.muted)
                    DogForm(initial: nil, buttonTitle: "Toevoegen") { dog in
                        store.addDog(dog)
                        onAdded(dog.name)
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
