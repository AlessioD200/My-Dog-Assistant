import PhotosUI
import SwiftUI

struct FoodCheckView: View {
    @Environment(AppStore.self) private var store
    @Binding var toast: String?

    private enum Phase {
        case idle
        case loading
        case result(FoodResult)
        case error(String)
        case suggestion(original: String, entries: [FoodEntry])
    }

    @State private var question = ""
    @State private var phase: Phase = .idle
    @State private var showCamera = false
    @State private var photoItem: PhotosPickerItem?
    @State private var showList = false

    private let examples = ["Chocolade", "Wortel", "Druiven", "Kaas", "Banaan"]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("Mag mijn hond dit?").font(.title.bold())
                Text(
                    store.aiAvailable
                        ? "Typ een voedingsmiddel of neem een foto. Bekende voeding wordt meteen herkend, de rest beoordeelt de AI."
                        : "Typ een voedingsmiddel en je ziet meteen of je hond het mag eten."
                )
                .foregroundStyle(Theme.muted)
                .padding(.bottom, 4)

                TextField("Bv. Mag mijn hond een stukje kaas?", text: $question)
                    .submitLabel(.search)
                    .field()
                    .onSubmit { ask(question) }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack {
                        ForEach(examples, id: \.self) { example in
                            Button(example) {
                                question = example
                                ask(example)
                            }
                            .buttonStyle(.bordered)
                            .buttonBorderShape(.capsule)
                        }
                    }
                }

                Button {
                    ask(question)
                } label: {
                    Text("Controleer").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .disabled(question.trimmingCharacters(in: .whitespaces).isEmpty)

                if store.aiAvailable {
                    HStack {
                        Button {
                            showCamera = true
                        } label: {
                            Label("Foto nemen", systemImage: "camera.fill").frame(maxWidth: .infinity)
                        }
                        PhotosPicker(selection: $photoItem, matching: .images) {
                            Label("Uit galerij", systemImage: "photo").frame(maxWidth: .infinity)
                        }
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.large)
                }

                Button {
                    showList = true
                } label: {
                    Label("Bekijk de hele lijst", systemImage: "list.bullet").frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .controlSize(.large)

                resultView.padding(.top, 8)
            }
            .padding(20)
        }
        .screenBackground()
        .sheet(isPresented: $showList) { FoodListView() }
        .fullScreenCover(isPresented: $showCamera) {
            CameraPicker { image in checkPhoto(image.jpegForUpload()) }.ignoresSafeArea()
        }
        .onChange(of: photoItem) { _, item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self), let image = UIImage(data: data) {
                    checkPhoto(image.jpegForUpload())
                }
                photoItem = nil
            }
        }
    }

    @ViewBuilder
    private var resultView: some View {
        switch phase {
        case .idle:
            EmptyView()
        case .loading:
            HStack {
                Spacer()
                VStack(spacing: 12) {
                    ProgressView()
                    Text("Even kijken…")
                }
                Spacer()
            }
            .padding(32)
        case .suggestion(let original, let entries):
            VStack(alignment: .leading, spacing: 12) {
                Label(
                    "Bedoelde je \(entries.map { "\"\($0.displayName.lowercased())\"" }.joined(separator: " of "))?",
                    systemImage: "questionmark.bubble.fill"
                )
                .font(.headline)
                Text("Ik vond niets voor \"\(original)\", maar dit lijkt erop.")
                    .font(.subheadline)
                    .foregroundStyle(Theme.muted)
                ForEach(Array(entries.enumerated()), id: \.element.id) { index, entry in
                    if index == 0 {
                        suggestionButton(entry).buttonStyle(.borderedProminent)
                    } else {
                        suggestionButton(entry).buttonStyle(.bordered)
                    }
                }
                if store.aiAvailable {
                    Button {
                        askAI(original)
                    } label: {
                        Text("Nee, vraag de AI").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.large)
                }
            }
            .card()
        case .error(let message):
            Label(message, systemImage: "exclamationmark.triangle.fill")
                .font(.subheadline)
                .foregroundStyle(Theme.bad)
                .card()
        case .result(let result):
            VerdictCard(result: result) {
                store.addIncident(result)
                toast = "Genoteerd. De status van je hond is bijgewerkt."
            }
        }
    }

    private func suggestionButton(_ entry: FoodEntry) -> some View {
        Button {
            question = entry.displayName
            phase = .result(entry.toResult())
        } label: {
            Text("Ja, toon \(entry.displayName.lowercased())").frame(maxWidth: .infinity)
        }
        .controlSize(.large)
    }

    /// Eerst de lokale kennisbank; pas als die niets vindt, vragen we het aan de AI.
    private func ask(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return }
        if let local = store.knowledgeBase.lookup(trimmed) {
            phase = .result(local)
            return
        }
        let close = store.knowledgeBase.suggestions(trimmed)
        if !close.isEmpty {
            phase = .suggestion(original: trimmed, entries: close)
            return
        }
        askAI(trimmed)
    }

    private func askAI(_ text: String) {
        runAI { settings, dog in
            try await store.api.check(settings: settings, dog: dog, question: text, jpeg: nil)
        }
    }

    private func checkPhoto(_ jpeg: Data?) {
        guard let jpeg else { return }
        runAI { settings, dog in
            try await store.api.check(settings: settings, dog: dog, question: nil, jpeg: jpeg)
        }
    }

    private func runAI(_ call: @escaping (AppSettings, Dog?) async throws -> FoodResult) {
        let settings = store.state.settings
        guard store.aiAvailable else {
            phase = .error(
                "Dit voedingsmiddel staat nog niet in de lijst. Controleer de spelling of bekijk de hele lijst."
            )
            return
        }
        phase = .loading
        let dog = store.state.dog
        Task {
            do {
                phase = .result(try await call(settings, dog))
            } catch {
                phase = .error(error.localizedDescription)
            }
        }
    }
}
