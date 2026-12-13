import Foundation
import Observation
import SwiftUI

/// A short message at the bottom of the screen, with an optional action ("Undo").
struct Toast: Identifiable, Equatable {
    let id = UUID()
    var text: String
    var action: String? = nil
    var run: (() async throws -> Void)? = nil
    static func == (a: Toast, b: Toast) -> Bool { a.id == b.id }
}

/// The app's shared state: who is signed in, their settings, the library and the cookbooks. Screens read
/// it; what was last loaded is kept on disk so the app opens instantly, even offline.
@Observable
@MainActor
final class Store {
    var session: Session
    let api: API
    let core = Core()
    var me: Me?
    var prefs = Prefs()
    var cards: [Card] = []
    var books: [Cookbook] = []
    var signedIn: Bool
    var loading = false
    var toast: Toast?
    /// Bumped when another device changes the shopping list or the plan (the server's live updates).
    var shoppingRev = 0
    var planRev = 0
    @ObservationIgnored var icons: [(NSRegularExpression, String)] = []
    @ObservationIgnored private var live: Task<Void, Never>?
    @ObservationIgnored private let dir: URL

    init() {
        let s = Session.load()
        session = s
        signedIn = s.signedIn
        api = API(session: s)
        dir = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("fond", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        api.onUnauthorized = { [weak self] in Task { @MainActor in self?.signedOut() } }
        if s.signedIn {
            if let m = read("me") { setMe(Me(raw: m)) }
            if let c = read("cards"), let list = try? c.decode([Card].self) { cards = list }
            if let b = read("books"), let list = try? b.decode([Cookbook].self) { books = list }
        }
        core.warm()
        Task {
            if let rules = try? await core.typed("iconRules", [:], as: [IconRule].self) {
                icons = rules.compactMap { r in (try? NSRegularExpression(pattern: r.pattern)).map { ($0, r.name) } }
            }
            if let r = read("rules") { _ = try? await core.call("rules", ["rules": r]) }
        }
    }

    func say(_ text: String, action: String? = nil, run: (() async throws -> Void)? = nil) {
        withAnimation(.spring(duration: 0.3)) { toast = Toast(text: text, action: action, run: run) }
    }

    func oops(_ e: Error) {
        Log.write("error: \(e.localizedDescription)")
        say(e.localizedDescription)
    }

    private func setMe(_ m: Me) {
        me = m
        prefs = m.prefs
    }

    // MARK: disk cache

    func read(_ name: String) -> JSON? {
        (try? Data(contentsOf: dir.appendingPathComponent(name + ".json"))).flatMap { JSON.from($0) }
    }

    func write(_ name: String, _ value: JSON) {
        let url = dir.appendingPathComponent(name + ".json")
        let data = value.data
        Task.detached(priority: .utility) { try? data.write(to: url, options: .atomic) }
    }

    // MARK: session

    func didSignIn(server: String, me out: JSON) async throws {
        // Servers before the phone apps sign in with a cookie and send no token.
        guard let token = out["token"]?.string, !token.isEmpty else {
            throw APIError(status: 0, message: "This Fond server is too old for the app. Update it to Fond 3.4.0 or later and try again.")
        }
        session = Session(server: server, token: out["token"]?.string ?? "", username: out["user"]?["username"]?.string ?? "")
        session.save()
        api.session = session
        var m = out.object ?? [:]
        m.removeValue(forKey: "token")
        setMe(Me(raw: .object(m)))
        write("me", .object(m))
        signedIn = true
        await refresh()
        startLive()
    }

    func signOut() async {
        _ = try? await api.call("POST", "/auth/logout")
        signedOut()
    }

    func signedOut() {
        session.token = ""
        session.save()
        api.session = session
        signedIn = false
        me = nil
        cards = []
        books = []
        stopLive()
        try? FileManager.default.removeItem(at: dir)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
    }

    // MARK: loading

    func refresh() async {
        guard session.signedIn else { return }
        loading = true
        defer { loading = false }
        do {
            let m = try await api.call("GET", "/me")
            setMe(Me(raw: m))
            write("me", m)
            try await loadCards()
            try await loadBooks()
            if let rules = try? await api.call("GET", "/food-rules") {
                _ = try? await core.call("rules", ["rules": rules])
                write("rules", rules)
            }
        } catch let e as APIError {
            if !e.offline { oops(e) }
        } catch {
            oops(error)
        }
    }

    func loadCards() async throws {
        let list = try await api.call("GET", "/recipes")
        cards = try list.decode([Card].self)
        write("cards", list)
    }

    func loadBooks() async throws {
        let list = try await api.call("GET", "/cookbooks")
        books = try list.decode([Cookbook].self)
        write("books", list)
    }

    func updateCard(_ id: Int64, _ f: (inout Card) -> Void) {
        if let i = cards.firstIndex(where: { $0.id == id }) { f(&cards[i]) }
    }

    // MARK: recipes

    func cachedRecipe(_ id: Int64) -> Recipe? { read("recipe-\(id)")?.object.map { Recipe($0) } }

    func recipe(_ id: Int64) async throws -> Recipe {
        let r = try await api.call("GET", "/recipes/\(id)")
        guard let o = r.object else { throw APIError(status: 500, message: "That recipe couldn’t be read") }
        write("recipe-\(id)", r)
        return Recipe(o)
    }

    func save(_ r: Recipe) async throws -> Recipe {
        let out = r.id > 0 ? try await api.call("PUT", "/recipes/\(r.id)", r.json) : try await api.call("POST", "/recipes", r.json)
        guard let o = out.object else { throw APIError(status: 500, message: "The server’s answer couldn’t be read") }
        let saved = Recipe(o)
        write("recipe-\(saved.id)", out)
        Task { try? await loadCards() }
        return saved
    }

    func delete(_ id: Int64) async throws {
        try await api.call("DELETE", "/recipes/\(id)")
        try? FileManager.default.removeItem(at: dir.appendingPathComponent("recipe-\(id).json"))
        cards.removeAll { $0.id == id }
    }

    // MARK: settings

    func setPref(_ key: String, _ value: JSON) {
        prefs.raw[key] = value
        let all = JSON.object(prefs.raw)
        Task {
            do {
                let m = try await api.call("PUT", "/me/prefs", all)
                setMe(Me(raw: m))
                write("me", m)
            } catch {
                oops(error)
            }
        }
    }

    // MARK: live updates

    /// Listens for changes made on other devices while the app is open (the shopping list, the plan).
    func startLive() {
        guard live == nil, session.signedIn, var req = try? api.request("GET", "/events") else { return }
        req.setValue("text/event-stream", forHTTPHeaderField: "Accept")
        req.timeoutInterval = 3600
        let client = api.client
        live = Task { [weak self] in
            while !Task.isCancelled {
                do {
                    let (bytes, _) = try await URLSession.shared.bytes(for: req)
                    for try await line in bytes.lines {
                        guard line.hasPrefix("data:"), let o = JSON.from(Data(line.dropFirst(5).utf8)) else { continue }
                        if o["by"]?.string == client { continue }
                        await MainActor.run {
                            switch o["topic"]?.string {
                            case "shopping": self?.shoppingRev += 1
                            case "plan": self?.planRev += 1
                            default: break
                            }
                        }
                    }
                } catch {}
                try? await Task.sleep(nanoseconds: 5_000_000_000)
            }
        }
    }

    func stopLive() {
        live?.cancel()
        live = nil
    }

    /// The food glyph for a recipe with no photo, from the web app's rules (via the shared core).
    func foodIcon(_ title: String, _ tags: [String]) -> String {
        let hay = (title + " " + tags.joined(separator: " ")).lowercased()
        let range = NSRange(hay.startIndex..., in: hay)
        for (re, name) in icons where re.firstMatch(in: hay, range: range) != nil { return "food-" + name }
        return "food-utensils"
    }
}
