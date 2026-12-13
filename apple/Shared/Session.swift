import Foundation
import Security
#if canImport(UIKit)
import UIKit
#endif

/// Where the server is and the device's sign-in, in the keychain, shared with the share extension
/// (through the keychain group in FondKeychainGroup). A build that can't use the group (an unsigned
/// simulator build) keeps it to the app.
struct Session: Codable, Equatable {
    var server: String = ""
    var token: String = ""
    var username: String = ""

    var signedIn: Bool { !server.isEmpty && !token.isEmpty }

    private static let service = "com.au12.fond"
    private static let account = "session"
    private static var group: String? {
        guard let g = Bundle.main.object(forInfoDictionaryKey: "FondKeychainGroup") as? String, !g.hasPrefix("$(") else { return nil }
        return g
    }

    private static func query(_ group: String?) -> [String: Any] {
        var q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: account]
        if let group { q[kSecAttrAccessGroup as String] = group }
        return q
    }

    static func load() -> Session {
        for g in [group, nil] {
            var q = query(g)
            q[kSecReturnData as String] = true
            q[kSecMatchLimit as String] = kSecMatchLimitOne
            var out: AnyObject?
            if SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let data = out as? Data, let s = try? JSONDecoder().decode(Session.self, from: data) {
                return s
            }
        }
        if let data = UserDefaults.standard.data(forKey: "session"), let s = try? JSONDecoder().decode(Session.self, from: data) { return s }
        return Session()
    }

    func save() {
        guard let data = try? JSONEncoder().encode(self) else { return }
        for g in [Session.group, nil] {
            let q = Session.query(g)
            SecItemDelete(q as CFDictionary)
            var add = q
            add[kSecValueData as String] = data
            add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
            if SecItemAdd(add as CFDictionary, nil) == errSecSuccess {
                UserDefaults.standard.removeObject(forKey: "session")
                return
            }
        }
        // No keychain at all (some unsigned builds): the app's own defaults.
        UserDefaults.standard.set(data, forKey: "session")
    }
}

/// The server said no (status and its message), or couldn't be reached (status 0).
struct APIError: LocalizedError {
    var status: Int
    var message: String
    var body: JSON? = nil
    var errorDescription: String? { message }
    var offline: Bool { status == 0 || status == 502 || status == 503 || status == 504 }
}

/// The Fond API. Every call carries the device's token; a 401 means it was revoked (Settings, API
/// tokens, on the web) and the app goes back to the sign-in screen.
final class API {
    var session: Session
    var onUnauthorized: () -> Void = {}
    /// This install, so live updates it caused itself aren't echoed back to it.
    let client = String(UUID().uuidString.prefix(10))
    let urlSession: URLSession

    init(session: Session) {
        self.session = session
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 30
        cfg.timeoutIntervalForResource = 120
        cfg.httpCookieStorage = nil
        cfg.httpShouldSetCookies = false
        urlSession = URLSession(configuration: cfg)
    }

    var base: String { session.server.trimmingCharacters(in: CharacterSet(charactersIn: "/")) }

    func url(_ path: String) -> URL? { URL(string: base + path) }

    func request(_ method: String, _ path: String) throws -> URLRequest {
        guard let u = url("/api" + path) else { throw APIError(status: 0, message: "That server address isn’t valid.") }
        var r = URLRequest(url: u)
        r.httpMethod = method
        r.setValue(client, forHTTPHeaderField: "X-Fond-Client")
        r.setValue("Fond-iOS/\(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")", forHTTPHeaderField: "User-Agent")
        if !session.token.isEmpty { r.setValue("Bearer \(session.token)", forHTTPHeaderField: "Authorization") }
        return r
    }

    @discardableResult
    func call(_ method: String, _ path: String, _ body: JSON? = nil) async throws -> JSON {
        var r = try request(method, path)
        if let body {
            r.httpBody = body.data
            r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        } else if method != "GET" && method != "DELETE" {
            r.httpBody = Data("{}".utf8)
            r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        return try await send(r, path)
    }

    func get<T: Decodable>(_ path: String, as type: T.Type) async throws -> T {
        try await call("GET", path).decode(T.self)
    }

    func upload(_ path: String, data: Data, mime: String = "image/jpeg") async throws -> JSON {
        var r = try request("POST", path)
        let boundary = "fond-\(UUID().uuidString)"
        r.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        var body = Data()
        body.append(Data("--\(boundary)\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo.jpg\"\r\nContent-Type: \(mime)\r\n\r\n".utf8))
        body.append(data)
        body.append(Data("\r\n--\(boundary)--\r\n".utf8))
        r.httpBody = body
        r.timeoutInterval = 120
        return try await send(r, path)
    }

    private func send(_ r: URLRequest, _ path: String) async throws -> JSON {
        let data: Data
        let res: URLResponse
        do {
            (data, res) = try await urlSession.data(for: r)
        } catch {
            throw APIError(status: 0, message: "Fond can’t reach the server. Check your connection.")
        }
        let status = (res as? HTTPURLResponse)?.statusCode ?? 0
        let json = data.isEmpty ? JSON.object([:]) : (JSON.from(data) ?? .null)
        if !(200..<300).contains(status) {
            if status == 401 && !path.hasPrefix("/auth/") { DispatchQueue.main.async { self.onUnauthorized() } }
            throw APIError(status: status, message: json["error"]?.string ?? "Request failed (\(status))", body: json)
        }
        return json
    }

    // MARK: signing in

    /// Checks the address answers like a Fond server; returns the normalised address.
    func probe(_ address: String) async throws -> String {
        var a = address.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if !a.hasPrefix("http://") && !a.hasPrefix("https://") { a = "https://" + a }
        guard let u = URL(string: a + "/api/state") else { throw APIError(status: 0, message: "That doesn’t look like a web address.") }
        var r = URLRequest(url: u)
        r.timeoutInterval = 12
        let data: Data
        let res: URLResponse
        do {
            (data, res) = try await urlSession.data(for: r)
        } catch {
            throw APIError(status: 0, message: "Nothing answered at \(a). Check the address, and that this phone can reach it.")
        }
        let text = String(decoding: data, as: UTF8.self)
        guard (res as? HTTPURLResponse)?.statusCode == 200, text.contains("\"setup\"") else {
            throw APIError(status: 0, message: "That address answered, but it isn’t a Fond server.")
        }
        if text.contains("\"setup\":true") { throw APIError(status: 409, message: "This Fond server has no accounts yet. Open it in a browser first to create the admin account.") }
        return a
    }

    static var deviceName: String {
        #if canImport(UIKit)
        return UIDevice.current.userInterfaceIdiom == .pad ? "iPad" : "iPhone"
        #else
        return "Apple device"
        #endif
    }
}
