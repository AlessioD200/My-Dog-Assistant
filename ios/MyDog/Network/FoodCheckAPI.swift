import Foundation

struct FoodCheckError: LocalizedError {
    let message: String
    var errorDescription: String? { message }
}

/// Praat met de My DOG-server (map backend/), die de vraag of foto door Claude laat beoordelen.
struct FoodCheckAPI {
    private struct DogInfo: Encodable {
        let weightKg: Double
        let ageGroup: String
    }

    private struct CheckBody: Encodable {
        let question: String?
        let imageBase64: String?
        let mediaType: String?
        let dog: DogInfo?
    }

    private struct ScoreBody: Encodable {
        let name: String
        let ingredients: [String]
        let dog: DogInfo?
    }

    private struct Assessment: Decodable {
        let recognized: Bool
        let foodName: String
        let verdict: Verdict
        let safetyScore: Int
        let qualityScore: Int
        let summary: String
        let reasons: [String]
        let portionAdvice: String
        let seeVet: Bool
    }

    private struct ErrorBody: Decodable {
        let error: String
    }

    func check(settings: AppSettings, dog: Dog?, question: String?, jpeg: Data?) async throws -> FoodResult {
        let body = CheckBody(
            question: question?.isEmpty == false ? question : nil,
            imageBase64: jpeg?.base64EncodedString(),
            mediaType: jpeg == nil ? nil : "image/jpeg",
            dog: dog.map(Self.info))
        return try await post(settings: settings, path: "/v1/food-check", body: body)
    }

    func score(settings: AppSettings, dog: Dog?, name: String, ingredients: [String]) async throws -> FoodResult {
        let body = ScoreBody(name: name, ingredients: ingredients, dog: dog.map(Self.info))
        return try await post(settings: settings, path: "/v1/food-score", body: body)
    }

    private static func info(_ dog: Dog) -> DogInfo { DogInfo(weightKg: dog.weightKg, ageGroup: dog.ageGroup.rawValue) }

    private func post(settings: AppSettings, path: String, body: some Encodable) async throws -> FoodResult {
        let configured = settings.backendUrl.isEmpty ? AppConfig.serverURL : settings.backendUrl
        let base = configured.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        guard !base.isEmpty, let url = URL(string: base + path) else {
            throw FoodCheckError(message: "De AI-server is niet beschikbaar.")
        }
        var request = URLRequest(url: url, timeoutInterval: 90)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(settings.appToken, forHTTPHeaderField: "X-App-Token")
        request.httpBody = try JSONEncoder().encode(body)

        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await URLSession.shared.data(for: request)
        } catch {
            throw FoodCheckError(message: "Geen verbinding met de server. Controleer je internet.")
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(status) else {
            let message = (try? JSONDecoder().decode(ErrorBody.self, from: data))?.error
            throw FoodCheckError(message: message ?? "De server gaf een fout (\(status)).")
        }
        let assessment = try JSONDecoder().decode(Assessment.self, from: data)
        return FoodResult(
            name: assessment.recognized ? assessment.foodName : "Niet herkend",
            verdict: assessment.recognized ? assessment.verdict : .unknown,
            safetyScore: assessment.safetyScore,
            qualityScore: assessment.qualityScore,
            summary: assessment.summary,
            reasons: assessment.reasons,
            portionAdvice: assessment.portionAdvice,
            seeVet: assessment.seeVet,
            source: .ai)
    }
}
