import SwiftUI

/// A recipe's saved versions, newest first; any one can be put back (which makes a new version).
struct HistoryView: View {
    let id: Int64
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var versions: [Version]?
    @State private var current = 0
    @State private var open: Version?

    var body: some View {
        List {
            Text("A new version is kept each time the ingredients or steps really change.").font(F.small).foregroundStyle(P.ink2).listRowBackground(P.paper)
            ForEach(versions ?? []) { v in
                Button { open = v } label: {
                    HStack(spacing: 14) {
                        Text("\(v.version)").font(F.bodyBold).foregroundStyle(v.version == current ? P.onBay : P.bay)
                            .frame(width: 38, height: 38).background(Circle().fill(v.version == current ? P.bay : P.wash))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(v.note.isEmpty ? (v.version == 1 ? "First saved" : "Changed") : v.note).font(F.bodyBold).foregroundStyle(P.ink)
                            Text([v.user, timeAgo(v.at), v.version == current ? "current" : ""].filter { !$0.isEmpty }.joined(separator: " · ")).font(F.tiny).foregroundStyle(P.ink3)
                        }
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain).listRowBackground(P.paper)
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(P.paper)
        .navigationTitle("History")
        .navigationBarTitleDisplayMode(.inline)
        .overlay { if versions == nil { ProgressView().tint(P.bay) } }
        .task {
            do {
                let o = try await store.api.call("GET", "/recipes/\(id)/versions")
                current = o["version"]?.int ?? 0
                versions = try (o["versions"] ?? .array([])).decode([Version].self).sorted { $0.version > $1.version }
            } catch {
                store.oops(error)
            }
        }
        .sheet(item: $open) { v in
            SheetFrame(title: "Version \(v.version)") {
                Text("Ingredients").font(F.heading).foregroundStyle(P.ink)
                ForEach(Array(v.ingredients.enumerated()), id: \.offset) { _, l in
                    Text(l.h ? l.text : "• \(l.text)").font(l.h ? F.section : F.body).foregroundStyle(P.ink)
                }
                Text("Method").font(F.heading).foregroundStyle(P.ink).padding(.top, 10)
                ForEach(Array(numbered(v.steps).enumerated()), id: \.offset) { _, s in Text(s.1).font(s.0 ? F.section : F.body).foregroundStyle(P.ink) }
                if v.version != current {
                    Button { restore(v) } label: { Text("Restore this version").frame(maxWidth: .infinity) }.buttonStyle(PrimaryButtonStyle()).padding(.top, 12)
                }
            }
        }
    }

    private func numbered(_ steps: [Line]) -> [(Bool, String)] {
        var n = 0
        return steps.map { l in
            if l.h { return (true, l.text) }
            n += 1
            return (false, "\(n). \(l.text)")
        }
    }

    private func restore(_ v: Version) {
        Task {
            do {
                let saved = try await store.api.call("POST", "/recipes/\(id)/versions/\(v.version)/restore")
                store.write("recipe-\(id)", saved)
                open = nil
                dismiss()
                store.say("Back to version \(v.version), saved as version \(saved["version"]?.int ?? 0)")
            } catch {
                store.oops(error)
            }
        }
    }
}

struct SettingsView: View {
    @Environment(Store.self) private var store
    @Environment(\.openURL) private var openURL
    @AppStorage("debugLog") private var debugLog = false

    private func binding(_ key: String, _ get: @escaping (Prefs) -> String) -> Binding<String> {
        Binding(get: { get(store.prefs) }, set: { store.setPref(key, JSON($0)) })
    }

    private func toggle(_ key: String, _ get: @escaping (Prefs) -> Bool) -> Binding<Bool> {
        Binding(get: { get(store.prefs) }, set: { store.setPref(key, JSON($0)) })
    }

    var body: some View {
        List {
            if let m = store.me {
                Section {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(m.name.isEmpty ? m.username : m.name).font(F.title).foregroundStyle(P.ink)
                        Text("\(m.username) · \(store.api.base.replacingOccurrences(of: "https://", with: "").replacingOccurrences(of: "http://", with: ""))").font(F.small).foregroundStyle(P.ink2)
                    }
                    .listRowBackground(P.paper)
                }
            }
            Section {
                pick("Units", [("original", "As written"), ("metric", "Metric"), ("us", "US")], binding("system") { $0.system })
                row("Weigh by default", "Show cups and spoons as grams where Fond knows the weight", toggle("weigh") { $0.weigh })
                row("Fractions", "½ cup rather than 0.5 cup", toggle("fractions") { $0.fractions })
                pick("Oven temperatures", [("original", "As written"), ("C", "°C"), ("F", "°F")], binding("temp") { $0.temp })
                pick("A cup of flour", [("spoon", "Spooned, 120 g"), ("dip", "Dipped, 142 g")], binding("flour") { $0.flour })
            } header: { SectionLabel(text: "Measurements") }
            Section {
                row("Keep the screen on", "While a recipe is open", toggle("awake") { $0.awake })
                row("Baker’s percentages", "Offer them on recipes with flour", toggle("baker") { $0.baker })
                row("Nutrition", "Estimated from the ingredients", toggle("nutrition") { $0.nutrition })
            } header: { SectionLabel(text: "Kitchen") }
            Section {
                pick("Theme", [("auto", "Automatic"), ("light", "Light"), ("dark", "Dark")], binding("theme") { $0.theme })
            } header: { SectionLabel(text: "Appearance") }
            Section {
                Button { if let u = store.api.url("/settings") { openURL(u) } } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("More settings on the web").font(F.body).foregroundStyle(P.ink)
                        Text("Two-step sign-in, users, imports and backups").font(F.small).foregroundStyle(P.ink2)
                    }
                }
                Toggle(isOn: $debugLog) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Debug log").font(F.body).foregroundStyle(P.ink)
                        Text("Notes errors in a file you can send if something goes wrong").font(F.small).foregroundStyle(P.ink2)
                    }
                }
                .tint(P.bay)
                .onChange(of: debugLog) { _, on in if !on { Log.clear() } }
                if debugLog && FileManager.default.fileExists(atPath: Log.url.path) {
                    ShareLink(item: Log.url) { Text("Send the debug log").font(F.body) }
                }
                Button(role: .destructive) { Task { await store.signOut() } } label: { Label("Sign out", systemImage: "rectangle.portrait.and.arrow.right").font(F.body) }
            } header: { SectionLabel(text: "App") }
            .listRowBackground(P.paper)
            Text("Fond \(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "") (\(Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "")) · server \(store.me?.serverVersion ?? "")")
                .font(F.tiny).foregroundStyle(P.ink3).listRowBackground(P.paper)
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
        .background(P.paper)
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func pick(_ title: String, _ options: [(String, String)], _ value: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).font(F.body).foregroundStyle(P.ink)
            Segmented(options: options, selection: value)
        }
        .padding(.vertical, 4)
        .listRowBackground(P.surface)
    }

    private func row(_ title: String, _ hint: String, _ on: Binding<Bool>) -> some View {
        Toggle(isOn: on) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(F.body).foregroundStyle(P.ink)
                Text(hint).font(F.small).foregroundStyle(P.ink2)
            }
        }
        .tint(P.bay)
        .listRowBackground(P.surface)
    }
}
