import SwiftUI

/// Kies wat de hond buiten deed. Plas en poep (en een wandeling) kun je samen aanvinken.
struct OutsideSheet: View {
    @Environment(\.dismiss) private var dismiss
    var dogName: String
    var onSave: ([OutsideActivity], Date) -> Void

    @State private var selected: Set<OutsideActivity> = []
    @State private var time = Date()

    private let options: [OutsideActivity] = [.walk, .pee, .poop]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Text("Wat deed \(dogName) buiten?").font(.title2.bold())
                    Text("Tik alles aan wat van toepassing is.").foregroundStyle(Theme.muted)

                    HStack(spacing: 10) {
                        ForEach(options) { option in tile(option) }
                    }

                    Button {
                        selected = [.pee, .poop]
                    } label: {
                        Label("Klein en groot toilet", systemImage: "checkmark.circle")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(Theme.forest)

                    DatePicker("Wanneer", selection: $time, in: ...Date(), displayedComponents: [.hourAndMinute])
                        .padding(.horizontal, 14)
                        .frame(minHeight: 50)
                        .background(Theme.surface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))

                    Button {
                        onSave(Array(selected), time)
                        dismiss()
                    } label: {
                        Text(selected.isEmpty ? "Alleen even buiten" : "Opslaan: \(OutsideActivity.summary(Array(selected)))")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.large)
                }
                .padding(24)
            }
            .screenBackground()
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Annuleren") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
    }

    private func tile(_ option: OutsideActivity) -> some View {
        let on = selected.contains(option)
        return Button {
            if on { selected.remove(option) } else { selected.insert(option) }
        } label: {
            VStack(spacing: 8) {
                Image(systemName: option.symbol).font(.title2)
                Text(option.label).font(.subheadline.weight(.semibold))
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 18)
            .foregroundStyle(on ? Color.white : Theme.ink)
            .background(
                on ? Theme.forest : Theme.surface, in: RoundedRectangle(cornerRadius: 16, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(on ? Color.clear : Theme.ink.opacity(0.1))
            )
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.selection, trigger: on)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
