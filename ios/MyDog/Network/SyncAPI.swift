import Foundation

struct SyncError: LocalizedError {
    let message: String
    var status = 0
    var errorDescription: String? { message }
    /// De server kent dit account of deze hond niet (meer).
    var isUnauthorized: Bool { status == 401 || status == 404 }
}

struct DogDTO: Decodable {
    var id: String
    var profile: JSONValue
    var version: Int
    var members: [HouseholdMember]
}

struct InviteDTO: Decodable {
    var code: String
    var expiresAt: Date
    var link: String
}

struct EventPage: Decodable {
    var events: [RemoteEvent]
    var cursor: Int
    var hasMore: Bool
}

/// Praat met het deel-gedeelte van de My DOG-server (map backend/).
struct SyncAPI {
    var baseURL: String
    var token: String?

    private struct Empty: Encodable {}
    private struct NameBody: Encodable { let name: String }
    private struct UserDTO: Decodable { let userId: String; let token: String }
    private struct VersionDTO: Decodable { let version: Int }
    private struct CreateDogBody: Encodable { let id: String; let profile: JSONValue }
    private struct ProfileBody: Encodable { let profile: JSONValue }
    private struct JoinBody: Encodable { let code: String }
    private struct EventsBody: Encodable { let events: [SyncEvent] }
    private struct CursorDTO: Decodable { let cursor: Int }
    private struct DeviceBody: Encodable { let platform: String; let pushToken: String; let environment: String }
    private struct ErrorBody: Decodable { let error: String }

    /// Maakt een URL met https:// ervoor en zonder slash aan het einde.
    static func normalized(_ raw: String) -> String {
        var text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        while text.hasSuffix("/") { text.removeLast() }
        if !text.isEmpty && !text.contains("://") { text = "https://" + text }
        return text
    }

    func createUser(name: String) async throws -> (userId: String, token: String) {
        let dto: UserDTO = try await send("POST", "/v1/users", NameBody(name: name), auth: false)
        return (dto.userId, dto.token)
    }

    func rename(_ name: String) async throws {
        try await sendVoid("PATCH", "/v1/users/me", NameBody(name: name))
    }

    func registerDevice(pushToken: String) async throws {
        let environment = Self.pushEnvironment
        try await sendVoid(
            "POST", "/v1/devices", DeviceBody(platform: "ios", pushToken: pushToken, environment: environment))
    }

    /// Het soort pushserver van Apple waar dit toestel bij hoort: Xcode-builds gebruiken "development",
    /// TestFlight en de App Store "production". Dat staat in het provisioningprofiel van de app.
    static var pushEnvironment: String {
        #if targetEnvironment(simulator)
            return "development"
        #else
            guard let url = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision"),
                let data = try? Data(contentsOf: url),
                let text = String(data: data, encoding: .isoLatin1),
                let range = text.range(of: "<key>aps-environment</key>")
            else { return "production" }
            let tail = text[range.upperBound...].prefix(80)
            return tail.contains("<string>development</string>") ? "development" : "production"
        #endif
    }

    func unregisterDevice(pushToken: String) async throws {
        try await sendVoid(
            "DELETE", "/v1/devices", DeviceBody(platform: "ios", pushToken: pushToken, environment: ""))
    }

    func createDog(id: String, profile: JSONValue) async throws -> Int {
        let dto: VersionDTO = try await send("POST", "/v1/dogs", CreateDogBody(id: id, profile: profile))
        return dto.version
    }

    func putProfile(dogId: String, profile: JSONValue) async throws -> Int {
        let dto: VersionDTO = try await send("PUT", "/v1/dogs/\(dogId)", ProfileBody(profile: profile))
        return dto.version
    }

    func dog(id: String) async throws -> DogDTO {
        try await send("GET", "/v1/dogs/\(id)", nil as Empty?)
    }

    func createInvite(dogId: String) async throws -> InviteDTO {
        try await send("POST", "/v1/dogs/\(dogId)/invites", Empty())
    }

    func join(code: String) async throws -> DogDTO {
        try await send("POST", "/v1/invites/join", JoinBody(code: code))
    }

    func leave(dogId: String) async throws {
        try await sendVoid("DELETE", "/v1/dogs/\(dogId)/members/me", nil as Empty?)
    }

    func removeMember(dogId: String, userId: String) async throws {
        try await sendVoid("DELETE", "/v1/dogs/\(dogId)/members/\(userId)", nil as Empty?)
    }

    func postEvents(dogId: String, events: [SyncEvent]) async throws {
        let _: CursorDTO = try await send("POST", "/v1/dogs/\(dogId)/events", EventsBody(events: events))
    }

    func events(dogId: String, after: Int) async throws -> EventPage {
        try await send("GET", "/v1/dogs/\(dogId)/events?after=\(after)&limit=200", nil as Empty?)
    }

    // MARK: Verkeer

    private func request(_ method: String, _ path: String, _ body: (any Encodable)?, auth: Bool) throws -> URLRequest {
        guard !baseURL.isEmpty, let url = URL(string: baseURL + path) else {
            throw SyncError(message: "Stel eerst het serveradres in.")
        }
        var request = URLRequest(url: url, timeoutInterval: 25)
        request.httpMethod = method
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if auth, let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if let body {
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try SyncCoding.encoder.encode(body)
        }
        return request
    }

    private func perform(_ request: URLRequest) async throws -> Data {
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await URLSession.shared.data(for: request)
        } catch {
            throw SyncError(message: "Geen verbinding met de server. Controleer je internet.")
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(status) else {
            let message = (try? JSONDecoder().decode(ErrorBody.self, from: data))?.error
            throw SyncError(message: message ?? "De server gaf een fout (\(status)).", status: status)
        }
        return data
    }

    private func send<T: Decodable>(
        _ method: String, _ path: String, _ body: (any Encodable)?, auth: Bool = true
    ) async throws -> T {
        let data = try await perform(request(method, path, body, auth: auth))
        do {
            return try SyncCoding.decoder.decode(T.self, from: data)
        } catch {
            throw SyncError(message: "Onverwacht antwoord van de server.")
        }
    }

    private func sendVoid(_ method: String, _ path: String, _ body: (any Encodable)?) async throws {
        _ = try await perform(request(method, path, body, auth: true))
    }
}
