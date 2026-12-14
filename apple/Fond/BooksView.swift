import SwiftUI

private let COVER: [String: UInt32] = [
    "bay": 0x2A3F30, "tomato": 0x62281F, "chestnut": 0x6A3B1C, "ocean": 0x223A4B,
    "plum": 0x44283B, "charcoal": 0x2A2B2C, "butter": 0xAD8840, "paper": 0xC6B796,
]
private let COLORS = ["bay", "tomato", "chestnut", "butter", "ocean", "plum", "charcoal", "paper"]

/// A cookbook's cover: the leather the server draws for it, with a hinge, a stamped frame and gilt lettering.
struct Cover: View {
    @Environment(Store.self) private var store
    var book: Cookbook
    var large = false

    var body: some View {
        let light = book.color == "butter" || book.color == "paper"
        let ink = book.color == "butter" ? Color(hex: 0x2C2210) : book.color == "paper" ? Color(hex: 0x33291A) : Color(hex: 0xD8C592)
        let shape = UnevenRoundedRectangle(topLeadingRadius: 5, bottomLeadingRadius: 5, bottomTrailingRadius: 12, topTrailingRadius: 12, style: .continuous)
        GeometryReader { g in
            let w = g.size.width
            ZStack {
                Color(hex: COVER[book.color] ?? 0x24362B)
                if book.leather > 0 {
                    RemoteImage(url: store.api.url("/leather/\(book.leather)-\(book.color)-\(large ? "l" : "s").jpg"), token: store.session.token, maxPixels: large ? 1400 : 700, placeholder: .clear)
                }
                // The hinge by the spine, and a little shade toward the corners.
                LinearGradient(stops: [
                    .init(color: .black.opacity(0.3), location: 0), .init(color: .white.opacity(0.05), location: 0.034), .init(color: .black.opacity(0.26), location: 0.066),
                    .init(color: .white.opacity(0.04), location: 0.088), .init(color: .clear, location: 0.125),
                ], startPoint: .leading, endPoint: .trailing)
                RadialGradient(stops: [.init(color: .clear, location: 0.52), .init(color: Color(hex: 0x140C04).opacity(0.2), location: 1)], center: .init(x: 0.48, y: 0.42), startRadius: 0, endRadius: w * 0.95)
                // A blind-stamped frame with a faint gilt line inside it.
                RoundedRectangle(cornerRadius: 3).strokeBorder(.black.opacity(0.34), lineWidth: 1)
                    .overlay(RoundedRectangle(cornerRadius: 2).strokeBorder(ink.opacity(0.3), lineWidth: 1).padding(w * 0.012))
                    .padding(.leading, w * 0.13).padding(.trailing, w * 0.06).padding(.vertical, w * 0.08)
                VStack(spacing: w * 0.03) {
                    Text(book.title).font(.custom("VollkornRoman-SemiBold", size: w * 0.15)).multilineTextAlignment(.center).lineLimit(4).minimumScaleFactor(0.6)
                        .foregroundStyle(ink.opacity(0.94)).shadow(color: light ? .white.opacity(0.28) : .black.opacity(0.45), radius: 0, y: light ? 1 : -1)
                    if !book.subtitle.isEmpty {
                        Text(book.subtitle).font(.custom("VollkornItalic-Italic", size: w * 0.07)).multilineTextAlignment(.center).lineLimit(3)
                            .foregroundStyle(ink.opacity(0.8))
                    }
                    Image("MarkMono").resizable().renderingMode(.template).scaledToFit().frame(width: w * 0.16).foregroundStyle(ink.opacity(0.82))
                }
                .padding(.leading, w * 0.18).padding(.trailing, w * 0.1).padding(.vertical, w * 0.12)
            }
        }
        .aspectRatio(3 / 4, contentMode: .fit)
        .clipShape(shape)
        .shadow(color: .black.opacity(0.18), radius: 6, y: 3)
    }
}

struct BooksView: View {
    @Environment(Store.self) private var store
    @State private var creating = false

    var body: some View {
        ScrollView {
            if store.books.isEmpty {
                Text("A cookbook is a collection you arrange yourself, bound in its own leather. Make one with +, then add recipes from a recipe’s menu.")
                    .font(F.body).foregroundStyle(P.ink2).padding(20)
            }
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 18)], spacing: 22) {
                ForEach(store.books) { b in
                    NavigationLink(value: Route.book(b.id)) {
                        VStack(alignment: .leading, spacing: 8) {
                            Cover(book: b)
                            Text("\(b.count) recipe\(b.count == 1 ? "" : "s")").font(F.tiny).foregroundStyle(P.ink3).padding(.leading, 2)
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 20).padding(.bottom, 90)
        }
        .background(P.paper)
        .navigationTitle("Cookbooks")
        .refreshable { try? await store.loadBooks() }
        .toolbar { ToolbarItem(placement: .topBarTrailing) { Button { creating = true } label: { Image(systemName: "plus") }.accessibilityLabel("New cookbook") } }
        .task { try? await store.loadBooks() }
        .sheet(isPresented: $creating) { NewBookSheet() }
    }
}

private struct NewBookSheet: View {
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""
    @State private var subtitle = ""
    @State private var color = "bay"

    var body: some View {
        SheetFrame(title: "New cookbook") {
            TextField("Title", text: $title).font(F.body).padding(.horizontal, 14).frame(height: 46)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface)).overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
            TextField("Subtitle (optional)", text: $subtitle).font(F.body).padding(.horizontal, 14).frame(height: 46)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface)).overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
            HStack(spacing: 10) {
                ForEach(COLORS, id: \.self) { k in
                    Circle().fill(Color(hex: COVER[k]!)).frame(width: 30, height: 30)
                        .overlay(Circle().strokeBorder(P.bay, lineWidth: k == color ? 2.5 : 0).padding(-4))
                        .onTapGesture { color = k }
                        .accessibilityLabel(k)
                }
            }
            .padding(.vertical, 6)
            Button {
                Task {
                    do {
                        try await store.api.call("POST", "/cookbooks", ["title": JSON(title.trimmingCharacters(in: .whitespaces)), "subtitle": JSON(subtitle.trimmingCharacters(in: .whitespaces)), "color": JSON(color), "leather": JSON(Int64.random(in: 1...4_294_967_295))])
                        try await store.loadBooks()
                        dismiss()
                    } catch {
                        store.oops(error)
                    }
                }
            } label: { Text("Create").frame(maxWidth: .infinity) }
                .buttonStyle(PrimaryButtonStyle()).disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
        }
    }
}

struct BookView: View {
    let id: Int64
    @Environment(Store.self) private var store
    @Environment(Nav.self) private var nav
    @State private var book: Cookbook?
    /// The book as the server sent it, so a save sends back everything this app doesn't show.
    @State private var raw: JSON?
    @State private var editing = false
    @State private var confirmDelete = false

    var body: some View {
        ScrollView {
            if let b = book ?? store.books.first(where: { $0.id == id }) {
                VStack(spacing: 0) {
                    Cover(book: b, large: true).frame(maxWidth: 240).padding(.horizontal, 60).padding(.top, 8)
                    if !b.description.isEmpty {
                        Text(b.description).font(F.lead).foregroundStyle(P.ink2).multilineTextAlignment(.center).padding(.top, 18).padding(.horizontal, 20)
                    }
                    let entries = b.entries ?? []
                    ForEach([""] + b.chapters, id: \.self) { ch in
                        let inside = entries.filter { $0.chapter == ch }.compactMap { e in store.cards.first { $0.id == e.recipeId } }
                        if !inside.isEmpty {
                            VStack(alignment: .leading, spacing: 0) {
                                if !ch.isEmpty { SectionLabel(text: ch).padding(.top, 22).padding(.bottom, 4) }
                                ForEach(inside) { c in
                                    NavigationLink(value: Route.recipe(c.id)) {
                                        HStack(spacing: 14) {
                                            Color.clear.frame(width: 56, height: 56).overlay { Photo(image: c.image, color: c.color, title: c.title, tags: c.tags, iconSize: 24) }
                                                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(c.title).font(F.serif(16, .semibold)).foregroundStyle(P.ink).lineLimit(2).multilineTextAlignment(.leading)
                                                if c.total > 0 { Text(minutes(c.total)).font(F.tiny).foregroundStyle(P.ink3) }
                                            }
                                            Spacer()
                                        }
                                        .padding(.vertical, 8).contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(.horizontal, 20)
                        }
                    }
                    if entries.isEmpty {
                        Text("No recipes in this cookbook yet. Add one from a recipe’s menu, under Cookbooks.").font(F.body).foregroundStyle(P.ink2).padding(20)
                    }
                }
                .frame(maxWidth: 760).frame(maxWidth: .infinity).padding(.bottom, 60)
            }
        }
        .background(P.paper)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if raw != nil {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button { editing = true } label: { Label("Change cover", systemImage: "paintpalette") }
                        Button(role: .destructive) { confirmDelete = true } label: { Label("Delete cookbook", systemImage: "trash") }
                    } label: { Image(systemName: "ellipsis.circle") }
                    .accessibilityLabel("More")
                }
            }
        }
        .sheet(isPresented: $editing) {
            if let b = book { CoverSheet(book: b) { color, leather in await saveCover(color, leather) } }
        }
        .confirmationDialog("Delete “\(book?.title ?? "")”?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Delete cookbook", role: .destructive) { delete() }
        } message: { Text("Its recipes stay in your library.") }
        .task {
            do {
                let out = try await store.api.call("GET", "/cookbooks/\(id)")
                raw = out
                book = try out.decode(Cookbook.self)
            } catch {
                store.oops(error)
            }
        }
    }

    private func saveCover(_ color: String, _ leather: Int64) async -> Bool {
        guard var body = raw?.object else { return false }
        body.removeValue(forKey: "entries")
        body["color"] = JSON(color)
        body["leather"] = JSON(leather)
        do {
            let out = try await store.api.call("PUT", "/cookbooks/\(id)", .object(body))
            raw = out
            book = try out.decode(Cookbook.self)
            try? await store.loadBooks()
            return true
        } catch {
            store.oops(error)
            return false
        }
    }

    private func delete() {
        Task {
            do {
                _ = try await store.api.call("DELETE", "/cookbooks/\(id)")
                try? await store.loadBooks()
                nav.back()
                store.say("Cookbook deleted")
            } catch {
                store.oops(error)
            }
        }
    }
}

/// The cover's colour and leather, as on the web: each New leather deals a different hide, Previous goes
/// back one, and nothing changes until Save.
private struct CoverSheet: View {
    var book: Cookbook
    var onSave: (String, Int64) async -> Bool
    @Environment(\.dismiss) private var dismiss
    @State private var color = ""
    @State private var leather: Int64 = 0
    @State private var passed: [Int64] = []
    @State private var busy = false

    var body: some View {
        SheetFrame(title: "Cover") {
            HStack(alignment: .top, spacing: 18) {
                Cover(book: draft).frame(width: 120)
                VStack(alignment: .leading, spacing: 12) {
                    LazyVGrid(columns: Array(repeating: GridItem(.fixed(32), spacing: 10), count: 4), alignment: .leading, spacing: 10) {
                        ForEach(COLORS, id: \.self) { k in
                            Circle().fill(Color(hex: COVER[k]!)).frame(width: 30, height: 30)
                                .overlay(Circle().strokeBorder(P.bay, lineWidth: k == color ? 2.5 : 0).padding(-4))
                                .onTapGesture { color = k }
                                .accessibilityLabel(k)
                        }
                    }
                    Button {
                        passed.append(leather)
                        leather = Int64.random(in: 1...4_294_967_295)
                    } label: { Label("New leather", systemImage: "arrow.clockwise") }
                        .buttonStyle(OutlineButtonStyle())
                    if !passed.isEmpty {
                        Button { leather = passed.removeLast() } label: { Label("Previous", systemImage: "arrow.uturn.backward") }
                            .buttonStyle(QuietButtonStyle())
                    }
                }
            }
            Text("Each press deals a different hide. The cover only changes when you save.").font(F.small).foregroundStyle(P.ink3)
            Button {
                busy = true
                Task {
                    if await onSave(color, leather) { dismiss() }
                    busy = false
                }
            } label: { Text("Save cover").frame(maxWidth: .infinity) }
                .buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(busy || (color == book.color && leather == book.leather))
        }
        .onAppear {
            color = book.color
            leather = book.leather
        }
    }

    private var draft: Cookbook {
        var b = book
        b.color = color.isEmpty ? book.color : color
        b.leather = leather == 0 ? book.leather : leather
        return b
    }
}
