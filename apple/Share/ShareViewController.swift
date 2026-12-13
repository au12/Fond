import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// "Fond" in Safari's share sheet: imports the page and shows the result on a small card, using the
/// server and sign-in the app keeps in the shared keychain.
final class ShareViewController: UIViewController {
    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        let host = UIHostingController(rootView: ShareCard(items: extensionContext?.inputItems as? [NSExtensionItem] ?? []) { [weak self] in
            self?.extensionContext?.completeRequest(returningItems: nil)
        })
        host.view.backgroundColor = .clear
        addChild(host)
        host.view.frame = view.bounds
        host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(host.view)
        host.didMove(toParent: self)
    }
}

private let paper = Color(UIColor { $0.userInterfaceStyle == .dark ? UIColor(red: 0.067, green: 0.09, blue: 0.078, alpha: 1) : UIColor(red: 0.97, green: 0.973, blue: 0.953, alpha: 1) })
private let bay = Color(UIColor { $0.userInterfaceStyle == .dark ? UIColor(red: 0.647, green: 0.804, blue: 0.694, alpha: 1) : UIColor(red: 0.173, green: 0.29, blue: 0.227, alpha: 1) })
private let onBay = Color(UIColor { $0.userInterfaceStyle == .dark ? UIColor(red: 0.063, green: 0.125, blue: 0.102, alpha: 1) : UIColor(red: 0.957, green: 0.969, blue: 0.945, alpha: 1) })

struct ShareCard: View {
    var items: [NSExtensionItem]
    var done: () -> Void
    @State private var state = "saving"
    @State private var title = ""
    @State private var message = ""
    @State private var url: String?
    @State private var text = ""

    var body: some View {
        ZStack {
            Color.black.opacity(0.25).ignoresSafeArea().onTapGesture { if state != "saving" { done() } }
            VStack(spacing: 12) {
                switch state {
                case "saving":
                    ProgressView().controlSize(.large).tint(bay)
                    Text("Saving to Fond…").font(.headline)
                    if let url { Text(url.replacingOccurrences(of: "https://", with: "")).font(.footnote).foregroundStyle(.secondary).lineLimit(1) }
                case "saved", "duplicate":
                    Image(systemName: "checkmark.circle.fill").font(.system(size: 40)).foregroundStyle(bay)
                    Text(state == "saved" ? "Saved" : "Already in Fond").font(.footnote).foregroundStyle(.secondary)
                    Text(title).font(.title3.weight(.semibold)).multilineTextAlignment(.center)
                    HStack {
                        if state == "duplicate" { Button("Save a copy") { Task { await save(force: true) } }.buttonStyle(.bordered) }
                        Button("Done", action: done).buttonStyle(.borderedProminent).tint(bay)
                    }
                    .padding(.top, 6)
                case "signin":
                    Text("Sign in first").font(.title3.weight(.semibold))
                    Text("Open the Fond app and sign in to your server, then share the page again.").font(.body).foregroundStyle(.secondary).multilineTextAlignment(.center)
                    Button("OK", action: done).buttonStyle(.borderedProminent).tint(bay)
                default:
                    Text("Couldn’t save that").font(.title3.weight(.semibold))
                    Text(message).font(.body).foregroundStyle(.secondary).multilineTextAlignment(.center)
                    HStack {
                        Button("Close", action: done).buttonStyle(.bordered)
                        Button("Try again") { Task { await save() } }.buttonStyle(.borderedProminent).tint(bay)
                    }
                }
            }
            .padding(24)
            .frame(maxWidth: 360)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(paper))
            .padding(24)
        }
        .task {
            await read()
            await save()
        }
    }

    /// The page's address (or the shared text, when there is no link).
    private func read() async {
        for item in items {
            for p in item.attachments ?? [] {
                if p.hasItemConformingToTypeIdentifier(UTType.url.identifier), let u = try? await p.loadItem(forTypeIdentifier: UTType.url.identifier) as? URL, u.scheme?.hasPrefix("http") == true {
                    url = u.absoluteString
                    return
                }
                if p.hasItemConformingToTypeIdentifier(UTType.plainText.identifier), let s = try? await p.loadItem(forTypeIdentifier: UTType.plainText.identifier) as? String {
                    if let r = s.range(of: #"https?://\S+"#, options: .regularExpression) { url = String(s[r]); return }
                    text += s + "\n"
                }
            }
        }
    }

    private func save(force: Bool = false) async {
        let session = Session.load()
        guard session.signedIn else { state = "signin"; return }
        state = "saving"
        let api = API(session: session)
        do {
            let out: JSON
            if let url { out = try await api.call("POST", "/import/url", ["url": JSON(url), "force": JSON(force)]) }
            else if !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { out = try await api.call("POST", "/import/text", ["text": JSON(text)]) }
            else { message = "There was nothing to save."; state = "error"; return }
            title = out["recipe"]?["title"]?.string ?? ""
            state = out["duplicate"]?.bool == true ? "duplicate" : "saved"
            UINotificationFeedbackGenerator().notificationOccurred(.success)
        } catch {
            message = error.localizedDescription
            state = "error"
        }
    }
}
