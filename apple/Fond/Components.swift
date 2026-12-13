import SwiftUI
import UIKit

// MARK: images

/// Recipe photos and cookbook leather: a memory cache for scrolling, the URL cache on disk (the server
/// marks images as never changing), and thumbnails decoded at the size they're shown.
final class Images {
    static let shared = Images()
    private let memory = NSCache<NSString, UIImage>()
    private let session: URLSession

    init() {
        memory.totalCostLimit = 120 * 1024 * 1024
        let cfg = URLSessionConfiguration.default
        cfg.urlCache = URLCache(memoryCapacity: 16 * 1024 * 1024, diskCapacity: 300 * 1024 * 1024, directory: FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("images"))
        cfg.requestCachePolicy = .returnCacheDataElseLoad
        session = URLSession(configuration: cfg)
    }

    func cached(_ url: URL) -> UIImage? { memory.object(forKey: url.absoluteString as NSString) }

    func load(_ url: URL, token: String? = nil, maxPixels: CGFloat = 1200) async -> UIImage? {
        let key = url.absoluteString as NSString
        if let img = memory.object(forKey: key) { return img }
        var req = URLRequest(url: url)
        if let token { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        guard let result = try? await session.data(for: req), (result.1 as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        let data = result.0
        let img = await Task.detached(priority: .userInitiated) { Images.decode(data, maxPixels: maxPixels) }.value
        if let img { memory.setObject(img, forKey: key, cost: Int(img.size.width * img.size.height * img.scale * img.scale * 4)) }
        return img
    }

    /// Decodes straight to the size needed, off the main thread, so scrolling never stutters.
    static func decode(_ data: Data, maxPixels: CGFloat) -> UIImage? {
        guard let src = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let opts: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceCreateThumbnailWithTransform: true, kCGImageSourceThumbnailMaxPixelSize: maxPixels,
        ]
        guard let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, opts as CFDictionary) else { return nil }
        return UIImage(cgImage: cg)
    }
}

struct RemoteImage: View {
    var url: URL?
    var token: String? = nil
    var maxPixels: CGFloat = 1200
    var placeholder: Color = P.sunk
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            placeholder
            if let image {
                Image(uiImage: image).resizable().scaledToFill().transition(.opacity)
            }
        }
        .task(id: url) {
            guard let url else { return }
            if let hit = Images.shared.cached(url) { image = hit; return }
            let img = await Images.shared.load(url, token: token, maxPixels: maxPixels)
            withAnimation(.easeOut(duration: 0.2)) { image = img }
        }
    }
}

@MainActor func imageURL(_ store: Store, _ key: String, thumb: Bool) -> URL? { store.api.url("/img/\(key)\(thumb ? "_t" : "").jpg") }

private let TINTS: [UInt32] = [0xE7EEE6, 0xFBF2CB, 0xF6E3D7, 0xE3ECF1, 0xEFE6F0, 0xE9EEDB, 0xF8E9C9, 0xE0EFE9]
private let TINTS_DARK: [UInt32] = [0x1F2C25, 0x3A3418, 0x3A2A20, 0x1F2B33, 0x2E2433, 0x2A2F1C, 0x3A2F17, 0x1B302A]

/// The same soft background the web app gives a recipe without a photo.
func tintFor(_ seed: String) -> Color {
    var h: UInt32 = 0
    for u in seed.utf16 { h = h &* 31 &+ UInt32(u) }
    let i = Int(h % UInt32(TINTS.count))
    return Color(light: TINTS[i], dark: TINTS_DARK[i])
}

func parseHex(_ s: String) -> Color? {
    let hex = s.hasPrefix("#") ? String(s.dropFirst()) : s
    guard hex.count == 6, let v = UInt32(hex, radix: 16) else { return nil }
    return Color(hex: v)
}

/// A recipe's photo, or its food glyph on a soft tint when it has none.
struct Photo: View {
    @Environment(Store.self) private var store
    var image: String
    var color: String
    var title: String
    var tags: [String]
    var thumb = true
    var iconSize: CGFloat = 34

    var body: some View {
        if !image.isEmpty {
            RemoteImage(url: imageURL(store, image, thumb: thumb), maxPixels: thumb ? 700 : 1800, placeholder: parseHex(color) ?? P.sunk)
        } else {
            ZStack {
                tintFor(title)
                Image(store.foodIcon(title, tags)).resizable().renderingMode(.template).scaledToFit()
                    .frame(width: iconSize, height: iconSize).foregroundStyle(P.ink2.opacity(0.75))
            }
        }
    }
}

// MARK: controls

/// A round tick box, as on the web: an empty ring, or filled with a check that springs in.
struct Tick: View {
    var on: Bool
    var size: CGFloat = 22

    var body: some View {
        ZStack {
            Circle().strokeBorder(on ? Color.clear : P.line2, lineWidth: 1.5)
            Circle().fill(on ? P.bay : Color.clear)
            if on {
                Image(systemName: "checkmark").font(.system(size: size * 0.5, weight: .bold)).foregroundStyle(P.onBay).transition(.scale.combined(with: .opacity))
            }
        }
        .frame(width: size, height: size)
        .scaleEffect(on ? 1.06 : 1)
        .animation(.spring(response: 0.3, dampingFraction: 0.55), value: on)
    }
}

/// The web app's segmented control: a sunk pill with the chosen option raised.
struct Segmented: View {
    var options: [(String, String)]
    @Binding var selection: String
    @Namespace private var ns

    var body: some View {
        HStack(spacing: 2) {
            ForEach(options, id: \.0) { key, label in
                let on = key == selection
                Text(label).font(F.label).foregroundStyle(on ? P.ink : P.ink2).lineLimit(1).minimumScaleFactor(0.8)
                    .frame(maxWidth: .infinity, minHeight: 34).padding(.horizontal, 8)
                    .background {
                        if on { Capsule().fill(P.surface).shadow(color: .black.opacity(0.08), radius: 2, y: 1).matchedGeometryEffect(id: "seg", in: ns) }
                    }
                    .contentShape(Capsule())
                    .onTapGesture { withAnimation(.spring(duration: 0.25)) { selection = key } }
                    .accessibilityAddTraits(on ? [.isButton, .isSelected] : .isButton)
            }
        }
        .padding(3)
        .background(Capsule().fill(P.sunk))
    }
}

/// A pill that toggles, like "Weigh" and "Baker's %".
struct ToggleChip: View {
    var label: String
    var on: Bool
    var icon: String? = nil
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let icon { Image(systemName: icon).font(.system(size: 14, weight: .semibold)) }
                Text(label).font(F.label).lineLimit(1)
            }
            .foregroundStyle(on ? P.onBay : P.ink)
            .padding(.horizontal, 14).frame(height: 36)
            .background(Capsule().fill(on ? P.bay : P.surface))
            .overlay(Capsule().strokeBorder(on ? Color.clear : P.line2, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .animation(.easeOut(duration: 0.15), value: on)
    }
}

struct PrimaryButtonStyle: ButtonStyle {
    var busy = false
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: 8) {
            if busy { ProgressView().tint(P.onBay) }
            configuration.label
        }
        .font(F.bodyBold).foregroundStyle(P.onBay)
        .padding(.horizontal, 22).frame(minHeight: 48)
        .background(Capsule().fill(enabled ? P.bay : P.line2))
        .scaleEffect(configuration.isPressed ? 0.97 : 1)
        .animation(.easeOut(duration: 0.12), value: configuration.isPressed)
    }
}

struct OutlineButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(F.label.weight(.semibold)).foregroundStyle(P.ink)
            .padding(.horizontal, 16).frame(minHeight: 44)
            .background(Capsule().fill(P.surface))
            .overlay(Capsule().strokeBorder(P.line2, lineWidth: 1))
            .opacity(configuration.isPressed ? 0.7 : 1)
    }
}

struct QuietButtonStyle: ButtonStyle {
    var color: Color = P.bay
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(F.label).foregroundStyle(color)
            .padding(.horizontal, 10).frame(minHeight: 40)
            .contentShape(Rectangle())
            .opacity(configuration.isPressed ? 0.6 : 1)
    }
}

/// A round button that stays readable over any photo.
struct RoundButton: View {
    var icon: String
    var label: String
    var tint: Color = P.ink
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 16, weight: .semibold)).foregroundStyle(tint)
                .frame(width: 38, height: 38).background(Circle().fill(P.surface.opacity(0.92)))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

struct Stars: View {
    var rating: Double
    var onRate: (Int) -> Void

    var body: some View {
        HStack(spacing: 2) {
            ForEach(1...5, id: \.self) { n in
                Button { onRate(n) } label: {
                    Image(systemName: rating >= Double(n) ? "star.fill" : "star").font(.system(size: 22))
                        .foregroundStyle(rating >= Double(n) ? P.butter : P.line2).frame(width: 36, height: 36)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(n) stars")
            }
        }
    }
}

struct Chip: View {
    var text: String
    var body: some View {
        Text(text).font(F.tiny).foregroundStyle(P.ink2).padding(.horizontal, 11).padding(.vertical, 5).background(Capsule().fill(P.wash))
    }
}

struct SectionLabel: View {
    var text: String
    var body: some View {
        Text(text.uppercased()).font(F.tiny).tracking(0.8).foregroundStyle(P.ink3)
    }
}

struct Hairline: View {
    var body: some View { Rectangle().fill(P.line).frame(height: 1) }
}

/// A flow layout: chips and facts that wrap onto the next line.
struct Flow: Layout {
    var spacing: CGFloat = 8
    var lineSpacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, line: CGFloat = 0, widest: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > width { x = 0; y += line + lineSpacing; line = 0 }
            x += s.width + spacing
            widest = max(widest, x - spacing)
            line = max(line, s.height)
        }
        return CGSize(width: min(widest, width), height: y + line)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, line: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > bounds.minX && x + s.width > bounds.maxX { x = bounds.minX; y += line + lineSpacing; line = 0 }
            v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(s))
            x += s.width + spacing
            line = max(line, s.height)
        }
    }
}

/// Notes and descriptions: paragraphs, **bold** and links, like the web app's Rich.
func rich(_ text: String) -> AttributedString {
    var out = AttributedString()
    let re = try! NSRegularExpression(pattern: #"\*\*(.+?)\*\*|(https?://[^\s<>()]+[^\s<>().,;:!?])"#)
    let ns = text as NSString
    var pos = 0
    for m in re.matches(in: text, range: NSRange(location: 0, length: ns.length)) {
        out += AttributedString(ns.substring(with: NSRange(location: pos, length: m.range.location - pos)))
        if m.range(at: 1).location != NSNotFound {
            var b = AttributedString(ns.substring(with: m.range(at: 1)))
            b.inlinePresentationIntent = .stronglyEmphasized
            out += b
        } else {
            let url = ns.substring(with: m.range(at: 2))
            var l = AttributedString(String(url.replacingOccurrences(of: #"^https?://(www\.)?"#, with: "", options: .regularExpression).prefix(48)))
            l.link = URL(string: url)
            out += l
        }
        pos = m.range.location + m.range.length
    }
    out += AttributedString(ns.substring(from: pos))
    return out
}

func timeAgo(_ seconds: Int64) -> String {
    if seconds <= 0 { return "" }
    let d = Int64(Date().timeIntervalSince1970) - seconds
    switch d {
    case ..<60: return "just now"
    case ..<3600: return "\(d / 60) min ago"
    case ..<86400: return "\(d / 3600) hr ago"
    case ..<(86400 * 2): return "yesterday"
    case ..<(86400 * 30): return "\(d / 86400) days ago"
    case ..<(86400 * 365): return "\(d / (86400 * 30)) months ago"
    default: return "\(d / (86400 * 365)) years ago"
    }
}

func minutes(_ m: Int) -> String {
    if m <= 0 { return "" }
    if m < 60 { return "\(m) min" }
    return m % 60 == 0 ? "\(m / 60) hr" : "\(m / 60) hr \(m % 60) min"
}

func clock(_ seconds: Int) -> String {
    let h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60
    return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%d:%02d", m, s)
}

/// A search box in the web app's style.
struct SearchBox: View {
    @Binding var text: String
    var placeholder: String

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(P.ink3)
            TextField(placeholder, text: $text).font(F.body).foregroundStyle(P.ink).submitLabel(.search).autocorrectionDisabled()
            if !text.isEmpty {
                Button { text = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(P.ink3) }.buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 14).frame(height: 44)
        .background(Capsule().fill(P.sunk))
    }
}

/// The toast at the bottom of the screen.
struct ToastView: View {
    @Environment(Store.self) private var store
    var toast: Toast

    var body: some View {
        HStack(spacing: 12) {
            Text(toast.text).font(F.small).foregroundStyle(P.paper).frame(maxWidth: .infinity, alignment: .leading)
            if let action = toast.action {
                Button(action) {
                    let run = toast.run
                    store.toast = nil
                    Task { do { try await run?() } catch { store.oops(error) } }
                }
                .font(F.label).foregroundStyle(P.butter)
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 12)
        .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(P.ink))
        .shadow(color: .black.opacity(0.2), radius: 12, y: 4)
        .padding(.horizontal, 16)
        .task(id: toast.id) {
            try? await Task.sleep(nanoseconds: toast.action == nil ? 2_800_000_000 : 5_000_000_000)
            if store.toast?.id == toast.id { withAnimation { store.toast = nil } }
        }
    }
}

extension View {
    /// Keeps the screen on while this view is showing, if the reader wants that.
    func keepAwake(_ on: Bool) -> some View {
        onAppear { UIApplication.shared.isIdleTimerDisabled = on }
            .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }
}
