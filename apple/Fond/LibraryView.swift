import PhotosUI
import SwiftUI
import UIKit

private let SORTS: [(String, String)] = [("new", "Newest"), ("az", "A to Z"), ("cooked", "Recently made"), ("quick", "Quickest")]

struct LibraryView: View {
    @Environment(Store.self) private var store
    @Environment(Nav.self) private var nav
    @State private var q = ""
    @State private var fav = false
    @State private var quick = false
    @State private var tag = ""
    @AppStorage("sort") private var sort = "new"
    @State private var hits: [Int64]?
    @State private var adding = false

    private var tags: [String] {
        var counts: [String: Int] = [:]
        for c in store.cards { for t in c.tags { counts[t, default: 0] += 1 } }
        return counts.sorted { $0.value != $1.value ? $0.value > $1.value : $0.key < $1.key }.prefix(14).map(\.key)
    }

    private var shown: [Card] {
        var list = store.cards
        if fav { list = list.filter(\.fav) }
        if quick { list = list.filter { $0.total > 0 && $0.total <= 30 } }
        if !tag.isEmpty { list = list.filter { $0.tags.contains(tag) } }
        let term = q.trimmingCharacters(in: .whitespaces).lowercased()
        if !term.isEmpty {
            let words = term.split(separator: " ").map(String.init)
            func local(_ c: Card) -> Bool { words.allSatisfy { w in c.title.lowercased().contains(w) || c.tags.contains { $0.lowercased().contains(w) } } }
            var rank: [Int64: Int] = [:]
            for (i, id) in (hits ?? []).enumerated() { rank[id] = i }
            return list.filter { local($0) || rank[$0.id] != nil }
                .sorted { (local($0) ? 0 : 1, rank[$0.id] ?? 1_000_000) < (local($1) ? 0 : 1, rank[$1.id] ?? 1_000_000) }
        }
        switch sort {
        case "az": return list.sorted { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending }
        case "cooked": return list.sorted { ($0.lastCooked, $0.created) > ($1.lastCooked, $1.created) }
        case "quick": return list.sorted { ($0.total > 0 ? $0.total : 1_000_000) < ($1.total > 0 ? $1.total : 1_000_000) }
        default: return list.sorted { ($0.created, $0.id) > ($1.created, $1.id) }
        }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                SearchBox(text: $q, placeholder: store.cards.isEmpty ? "Search recipes" : "Search \(store.cards.count) recipes")
                    .padding(.horizontal, 16)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ToggleChip(label: "Favorites", on: fav, icon: "heart.fill") { fav.toggle() }
                        ToggleChip(label: "Quick", on: quick, icon: "clock") { quick.toggle() }
                        ForEach(tags, id: \.self) { t in ToggleChip(label: t, on: tag == t) { tag = tag == t ? "" : t } }
                        Menu {
                            Picker("Sort", selection: $sort) { ForEach(SORTS, id: \.0) { Text($0.1).tag($0.0) } }
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "arrow.up.arrow.down").font(.system(size: 13, weight: .semibold))
                                Text(SORTS.first { $0.0 == sort }?.1 ?? "Newest").font(F.label)
                            }
                            .foregroundStyle(P.ink).padding(.horizontal, 14).frame(height: 36)
                            .background(Capsule().fill(P.surface)).overlay(Capsule().strokeBorder(P.line2))
                        }
                    }
                    .padding(.horizontal, 16).padding(.vertical, 12)
                }
                if shown.isEmpty && !store.loading {
                    VStack(spacing: 6) {
                        Text(store.cards.isEmpty ? "No recipes yet" : "Nothing matches").font(F.title).foregroundStyle(P.ink)
                        Text(store.cards.isEmpty ? "Save one from any recipe site with the + button, or share a page to Fond from Safari." : "Try fewer words, or clear the filters.")
                            .font(F.body).foregroundStyle(P.ink2).multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity).padding(.vertical, 60).padding(.horizontal, 24)
                }
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 158), spacing: 14)], spacing: 18) {
                    ForEach(shown) { card in
                        NavigationLink(value: Route.recipe(card.id)) { RecipeTile(card: card) }.buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 90)
            }
        }
        .background(P.paper)
        .refreshable { await store.refresh() }
        .navigationTitle("Recipes")
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button { if let pick = (shown.isEmpty ? store.cards : shown).randomElement() { nav.go(.recipe(pick.id)) } } label: { Image(systemName: "dice") }
                    .accessibilityLabel("Surprise me")
                Button { nav.go(.settings) } label: { Image(systemName: "gearshape") }.accessibilityLabel("Settings")
                Button { adding = true } label: { Image(systemName: "plus.circle.fill").font(.system(size: 20)) }.accessibilityLabel("Add a recipe")
            }
        }
        .task(id: q) {
            hits = nil
            let term = q.trimmingCharacters(in: .whitespaces)
            guard term.count >= 2 else { return }
            try? await Task.sleep(nanoseconds: 160_000_000)
            if Task.isCancelled { return }
            if let r = try? await store.api.call("GET", "/search?q=" + (term.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "")) {
                hits = r.array.map(\.int64)
            }
        }
        .sheet(isPresented: $adding) { AddSheet().presentationDetents([.medium, .large]) }
    }
}

struct RecipeTile: View {
    var card: Card

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Color.clear.aspectRatio(4 / 3, contentMode: .fit)
                .overlay { Photo(image: card.image, color: card.color, title: card.title, tags: card.tags) }
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(alignment: .topTrailing) {
                    if card.fav {
                        Image(systemName: "heart.fill").font(.system(size: 13)).foregroundStyle(P.tomato)
                            .frame(width: 28, height: 28).background(Circle().fill(P.surface.opacity(0.92))).padding(8)
                    }
                }
            Text(card.title).font(F.serif(16, .semibold, relativeTo: .headline)).foregroundStyle(P.ink).lineLimit(2).multilineTextAlignment(.leading)
                .padding(.top, 8).padding(.horizontal, 2)
            let meta = [minutes(card.total), card.source].filter { !$0.isEmpty }.joined(separator: " · ")
            if !meta.isEmpty {
                Text(meta).font(F.tiny).foregroundStyle(P.ink3).lineLimit(1).padding(.top, 2).padding(.horizontal, 2)
            }
        }
        .contentShape(Rectangle())
    }
}

/// Add a recipe: from a link (the clipboard's, if it holds one), from pasted text, a photo, or by hand.
struct AddSheet: View {
    @Environment(Store.self) private var store
    @Environment(Nav.self) private var nav
    @Environment(\.dismiss) private var dismiss
    @State private var mode = "link"
    @State private var url = ""
    @State private var text = ""
    @State private var busy = false
    @State private var error = ""
    @State private var duplicate: JSON?
    @State private var draft: JSON?
    @State private var photo: PhotosPickerItem?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Segmented(options: [("link", "From a link"), ("text", "Paste text")], selection: $mode)
                    if mode == "link" {
                        TextField("https://…", text: $url).font(F.body).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled()
                            .padding(.horizontal, 14).frame(height: 48)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface))
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
                            .submitLabel(.go).onSubmit { save() }
                        if url.isEmpty && (UIPasteboard.general.hasURLs || UIPasteboard.general.hasStrings) {
                            // A paste button reads the clipboard without iOS asking for permission each time.
                            PasteButton(payloadType: String.self) { strings in
                                let s = strings.first ?? ""
                                if let m = s.range(of: #"https?://\S+"#, options: .regularExpression) { url = String(s[m]) } else { url = s }
                            }
                            .buttonBorderShape(.capsule)
                            .tint(P.bay)
                        }
                        Button { save() } label: { Label("Save to Fond", systemImage: "link").frame(maxWidth: .infinity) }
                            .buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(url.trimmingCharacters(in: .whitespaces).isEmpty || busy)
                    } else {
                        TextEditor(text: $text).font(F.body).frame(minHeight: 160).scrollContentBackground(.hidden).padding(8)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface))
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
                            .overlay(alignment: .topLeading) {
                                if text.isEmpty { Text("Paste the title, ingredients and steps").font(F.body).foregroundStyle(P.ink3).padding(16).allowsHitTesting(false) }
                            }
                        Button { saveText() } label: { Label("Read it", systemImage: "doc.on.clipboard").frame(maxWidth: .infinity) }
                            .buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || busy)
                    }
                    if !error.isEmpty {
                        Text(error).font(F.small).foregroundStyle(P.tomato)
                        if let d = draft {
                            Button("Fill it in yourself") {
                                let r = Recipe.blank().with(["title": d["title"] ?? JSON(""), "description": d["description"] ?? JSON(""), "sourceUrl": d["sourceUrl"] ?? JSON("")])
                                dismiss()
                                nav.newRecipe = r
                            }
                            .buttonStyle(QuietButtonStyle())
                        }
                    }
                    if let d = duplicate {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("“\(d["title"]?.string ?? "")” is already in Fond.").font(F.body).foregroundStyle(P.ink)
                            HStack {
                                Button("Open it") { open(d) }.buttonStyle(QuietButtonStyle())
                                Button("Save another copy") { save(force: true) }.buttonStyle(QuietButtonStyle())
                            }
                        }
                        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.butterSoft))
                    }
                    Hairline().padding(.top, 6)
                    if store.me?.ai == true {
                        PhotosPicker(selection: $photo, matching: .images) {
                            row("camera", "From a photo", "A cookbook page or a recipe card")
                        }
                        .buttonStyle(.plain)
                    }
                    Button { dismiss(); nav.newRecipe = Recipe.blank() } label: { row("square.and.pencil", "Write one", "Start from a blank recipe") }.buttonStyle(.plain)
                }
                .padding(20)
            }
            .background(P.paper)
            .navigationTitle("Add a recipe")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
        .onChange(of: photo) { _, item in
            guard let item else { return }
            busy = true
            error = ""
            Task {
                defer { busy = false }
                do {
                    guard let data = try await item.loadTransferable(type: Data.self) else { return }
                    let jpeg = UIImage(data: data)?.jpegData(compressionQuality: 0.85) ?? data
                    let out = try await store.api.upload("/import/photo", data: jpeg)
                    if let r = out["recipe"] { open(r) }
                } catch {
                    self.error = error.localizedDescription
                }
            }
        }
    }

    private func row(_ icon: String, _ title: String, _ hint: String) -> some View {
        HStack(spacing: 14) {
            Image(systemName: icon).font(.system(size: 18)).foregroundStyle(P.bay).frame(width: 26)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(F.bodyBold).foregroundStyle(P.ink)
                Text(hint).font(F.small).foregroundStyle(P.ink2)
            }
            Spacer()
        }
        .padding(.vertical, 10).contentShape(Rectangle())
    }

    private func open(_ r: JSON) {
        Task { try? await store.loadCards() }
        dismiss()
        nav.open(r["id"]?.int64 ?? 0)
    }

    private func save(force: Bool = false) {
        guard !busy else { return }
        busy = true; error = ""; duplicate = nil; draft = nil
        Task {
            defer { busy = false }
            do {
                let out = try await store.api.call("POST", "/import/url", ["url": JSON(url.trimmingCharacters(in: .whitespaces)), "force": JSON(force)])
                if out["duplicate"]?.bool == true { duplicate = out["recipe"] }
                else if let r = out["recipe"] {
                    store.say("Saved “\(r["title"]?.string ?? "")”")
                    open(r)
                }
            } catch let e as APIError {
                error = e.message
                draft = e.body?["draft"]
            } catch {
                self.error = error.localizedDescription
            }
        }
    }

    private func saveText() {
        guard !busy else { return }
        busy = true; error = ""
        Task {
            defer { busy = false }
            do {
                let out = try await store.api.call("POST", "/import/text", ["text": JSON(text)])
                if let r = out["recipe"] { open(r) }
            } catch {
                self.error = error.localizedDescription
            }
        }
    }
}
