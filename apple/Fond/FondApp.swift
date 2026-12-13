import SwiftUI
import UserNotifications

@main
struct FondApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @State private var store = Store()
    @State private var timers = Timers()
    @Environment(\.scenePhase) private var phase

    init() {
        Chrome.apply()
    }

    var body: some Scene {
        WindowGroup {
            Root()
                .environment(store)
                .environment(timers)
                .preferredColorScheme(store.prefs.theme == "dark" ? .dark : store.prefs.theme == "light" ? .light : nil)
                .tint(P.bay)
                .onChange(of: phase) { _, p in
                    if p == .active { store.startLive(); Task { await store.refresh() } } else if p == .background { store.stopLive() }
                }
        }
    }
}

/// Shows timer notifications while the app is open, and opens the recipe when one is tapped.
final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, ObservableObject {
    @Published var pending: Int64 = 0

    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .sound, .list]
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        if let id = response.notification.request.content.userInfo["recipe"] as? Int64 {
            await MainActor.run { pending = id }
        } else if let n = response.notification.request.content.userInfo["recipe"] as? NSNumber {
            await MainActor.run { pending = n.int64Value }
        }
    }
}
