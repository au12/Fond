import Foundation
import Observation
import UserNotifications

/// What you've ticked off while cooking, per recipe, so a screen lock or a restart never loses your
/// place, and any ingredient swapped for today. Forgotten after a day, as on the web.
struct CookState: Codable, Equatable {
    var ing: Set<Int> = []
    var steps: Set<Int> = []
    var scale: Double = 1
    /// The line as written → the swap's id, worked out by the shared core.
    var swaps: [String: String] = [:]
    var at: Double = Date().timeIntervalSince1970

    enum CodingKeys: String, CodingKey { case ing, steps, scale, swaps, at }

    static func load(_ id: Int64) -> CookState {
        guard let data = UserDefaults.standard.data(forKey: "cook-\(id)"), let s = try? JSONDecoder().decode(CookState.self, from: data),
              Date().timeIntervalSince1970 - s.at < 24 * 3600 else { return CookState() }
        return s
    }

    func save(_ id: Int64) {
        var s = self
        s.at = Date().timeIntervalSince1970
        if let data = try? JSONEncoder().encode(s) { UserDefaults.standard.set(data, forKey: "cook-\(id)") }
    }
}

extension CookState {
    /// Progress saved before swaps existed has no "swaps"; it still loads.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        ing = try c.decodeIfPresent(Set<Int>.self, forKey: .ing) ?? []
        steps = try c.decodeIfPresent(Set<Int>.self, forKey: .steps) ?? []
        scale = try c.decodeIfPresent(Double.self, forKey: .scale) ?? 1
        swaps = try c.decodeIfPresent([String: String].self, forKey: .swaps) ?? [:]
        at = try c.decodeIfPresent(Double.self, forKey: .at) ?? Date().timeIntervalSince1970
    }
}

struct CookTimer: Codable, Identifiable, Equatable {
    var id: String
    var label: String
    var recipeId: Int64
    var recipeTitle: String
    var step: Int
    var total: Int
    /// When it rings, while running; nil while paused.
    var endsAt: Date?
    /// Seconds left, while paused.
    var pausedLeft: Int = 0

    func left(_ now: Date = Date()) -> Int {
        if let endsAt { return max(0, Int(ceil(endsAt.timeIntervalSince(now)))) }
        return pausedLeft
    }

    func done(_ now: Date = Date()) -> Bool { endsAt.map { $0 <= now } ?? false }
    var running: Bool { endsAt != nil }
}

/// Cooking timers. Each running timer has a local notification, so it rings on time with the screen
/// off or the app closed, and they're kept on disk so they survive the app being stopped.
@Observable
@MainActor
final class Timers {
    private(set) var all: [CookTimer] = []

    init() {
        if let data = UserDefaults.standard.data(forKey: "timers"), let list = try? JSONDecoder().decode([CookTimer].self, from: data) { all = list }
    }

    private func save() {
        if let data = try? JSONEncoder().encode(all) { UserDefaults.standard.set(data, forKey: "timers") }
    }

    func find(_ recipeId: Int64, _ step: Int, _ label: String) -> CookTimer? {
        all.first { $0.recipeId == recipeId && $0.step == step && $0.label == label }
    }

    func start(_ label: String, recipeId: Int64, title: String, step: Int, seconds: Int) {
        Timers.askOnce()
        let t = CookTimer(id: "\(recipeId)-\(step)-\(UUID().uuidString.prefix(6))", label: label, recipeId: recipeId, recipeTitle: title, step: step, total: seconds, endsAt: Date().addingTimeInterval(TimeInterval(seconds)))
        all.append(t)
        save()
        schedule(t)
    }

    func toggle(_ id: String) {
        guard let i = all.firstIndex(where: { $0.id == id }) else { return }
        if all[i].running {
            all[i].pausedLeft = all[i].left()
            all[i].endsAt = nil
            cancel(all[i])
        } else {
            all[i].endsAt = Date().addingTimeInterval(TimeInterval(all[i].pausedLeft))
            schedule(all[i])
        }
        save()
    }

    func addMinute(_ id: String) {
        guard let i = all.firstIndex(where: { $0.id == id }) else { return }
        all[i].total += 60
        if let e = all[i].endsAt { all[i].endsAt = max(e, Date()).addingTimeInterval(60); schedule(all[i]) } else { all[i].pausedLeft += 60 }
        save()
    }

    func remove(_ id: String) {
        if let t = all.first(where: { $0.id == id }) { cancel(t) }
        all.removeAll { $0.id == id }
        save()
    }

    private func schedule(_ t: CookTimer) {
        guard let end = t.endsAt else { return }
        let content = UNMutableNotificationContent()
        content.title = "\(t.label.prefix(1).uppercased() + t.label.dropFirst()) is up"
        content.body = t.recipeTitle
        content.sound = .default
        content.userInfo = ["recipe": t.recipeId]
        content.interruptionLevel = .active
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, end.timeIntervalSinceNow), repeats: false)
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: t.id, content: content, trigger: trigger))
    }

    private func cancel(_ t: CookTimer) {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [t.id])
        UNUserNotificationCenter.current().removeDeliveredNotifications(withIdentifiers: [t.id])
    }

    static func askOnce() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { _, _ in }
    }
}
