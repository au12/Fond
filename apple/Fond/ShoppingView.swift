import SwiftUI

/// The shopping list: added up by the shared core, sorted into aisles, shared live with the household.
struct ShoppingView: View {
    @Environment(Store.self) private var store
    @State private var items: [ShopItem] = []
    @State private var shop = ShopView.empty
    @State private var draft = ""
    @State private var doneOpen = false
    @State private var selecting = false
    @State private var picked: Set<String> = []
    @State private var confirmClear = false
    @State private var tick = 0

    private var all: [ShopLine] { shop.aisles.flatMap(\.lines) + shop.done }
    private var pickedLines: [ShopLine] { all.filter { picked.contains($0.key) } }

    var body: some View {
        List {
            Section {
                HStack(spacing: 8) {
                    TextField("Add items, commas for several", text: $draft).font(F.body).submitLabel(.done).onSubmit(add)
                    Button(action: add) {
                        Image(systemName: "plus").font(.system(size: 15, weight: .bold)).foregroundStyle(draft.isEmpty ? P.ink3 : P.onBay)
                            .frame(width: 34, height: 34).background(Circle().fill(draft.isEmpty ? P.line : P.bay))
                    }
                    .buttonStyle(.plain).accessibilityLabel("Add")
                }
                .padding(.leading, 14).padding(.trailing, 5).frame(height: 46).background(Capsule().fill(P.sunk))
                .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16)).listRowSeparator(.hidden).listRowBackground(P.paper)
            }
            if shop.total == 0 {
                VStack(spacing: 6) {
                    Text("Nothing on the list").font(F.title).foregroundStyle(P.ink)
                    Text("Add things above, or from a recipe’s ingredients. Lines for the same food add up into one.").font(F.body).foregroundStyle(P.ink2).multilineTextAlignment(.center)
                }
                .frame(maxWidth: .infinity).padding(.vertical, 50).listRowBackground(P.paper).listRowSeparator(.hidden)
            }
            ForEach(shop.aisles, id: \.name) { a in
                Section {
                    ForEach(a.lines) { l in row(l) }
                } header: {
                    SectionLabel(text: a.name)
                }
            }
            if !shop.done.isEmpty {
                Section {
                    Button { withAnimation { doneOpen.toggle() } } label: {
                        HStack {
                            Text("In the basket · \(shop.done.count)").font(F.label).foregroundStyle(P.ink2)
                            Spacer()
                            Image(systemName: doneOpen ? "chevron.up" : "chevron.down").foregroundStyle(P.ink3)
                        }
                    }
                    .buttonStyle(.plain).listRowBackground(P.paper)
                    if doneOpen { ForEach(shop.done) { l in row(l) } }
                }
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(P.paper)
        .environment(\.defaultMinListRowHeight, 44)
        .refreshable { await refresh() }
        .navigationTitle(selecting ? "\(picked.count) selected" : "Shopping list")
        .navigationBarTitleDisplayMode(selecting ? .inline : .large)
        .toolbar { toolbar }
        .sensoryFeedback(.selection, trigger: tick)
        .task {
            if items.isEmpty, let cached = store.read("shopping"), let list = try? cached.decode([ShopItem].self) { items = list }
            await refresh()
        }
        .task(id: Recompute(items: items, prefs: store.prefs)) {
            let input: JSON = ["items": JSON.encode(items), "prefs": store.prefs.core]
            if let v = try? await store.core.typed("shopping", input, as: ShopView.self) { withAnimation(.easeOut(duration: 0.2)) { shop = v } }
        }
        .onChange(of: store.shoppingRev) { _, _ in Task { await refresh() } }
        .confirmationDialog("Clear the whole shopping list?", isPresented: $confirmClear, titleVisibility: .visible) {
            Button("Clear everything", role: .destructive) { clear(all: true) }
        }
    }

    struct Recompute: Equatable {
        var items: [ShopItem]
        var prefs: Prefs
    }

    @ToolbarContentBuilder private var toolbar: some ToolbarContent {
        if selecting {
            ToolbarItem(placement: .topBarLeading) { Button("Done") { selecting = false; picked = [] } }
            ToolbarItemGroup(placement: .topBarTrailing) {
                if pickedLines.count == 1 && pickedLines[0].count > 1 {
                    Button { separate(pickedLines[0]) } label: { Image(systemName: "arrow.triangle.branch") }.accessibilityLabel("Separate")
                }
                if pickedLines.count > 1 {
                    Button { merge() } label: { Image(systemName: "arrow.triangle.merge") }.accessibilityLabel("Merge")
                }
                Button(role: .destructive) { remove(pickedLines); selecting = false; picked = [] } label: { Image(systemName: "trash") }
                    .disabled(picked.isEmpty).accessibilityLabel("Delete")
            }
        } else {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button { selecting = true } label: { Label("Select", systemImage: "checkmark.circle") }
                    ShareLink(item: shareText) { Label("Share the list", systemImage: "square.and.arrow.up") }
                    Button { clear(all: false) } label: { Label("Clear ticked items", systemImage: "checkmark.circle.badge.xmark") }
                    Button(role: .destructive) { confirmClear = true } label: { Label("Clear everything", systemImage: "trash") }
                } label: { Image(systemName: "ellipsis.circle") }
            }
        }
    }

    private var shareText: String {
        shop.aisles.map { a in a.name + "\n" + a.lines.map { "• " + $0.text }.joined(separator: "\n") }.joined(separator: "\n\n")
    }

    private func row(_ l: ShopLine) -> some View {
        Button {
            if selecting { if picked.contains(l.key) { picked.remove(l.key) } else { picked.insert(l.key) } } else { toggle(l) }
        } label: {
            HStack(spacing: 14) {
                Tick(on: selecting ? picked.contains(l.key) : l.checked)
                VStack(alignment: .leading, spacing: 2) {
                    (l.amount.isEmpty ? Text("") : Text(l.amount + " ").font(F.sans(16, .bold))) + Text(l.name.isEmpty ? l.text : l.name)
                    let meta = [l.from.joined(separator: ", "), l.count > 1 ? "\(l.count) lines\(l.manual ? ", merged by hand" : "")" : ""].filter { !$0.isEmpty }.joined(separator: " · ")
                    if !meta.isEmpty { Text(meta).font(F.tiny).foregroundStyle(P.ink3).lineLimit(1) }
                }
                .font(F.body).foregroundStyle(l.checked ? P.ink3 : P.ink).strikethrough(l.checked && !selecting, color: P.ink3)
                Spacer(minLength: 0)
            }
            .padding(.vertical, 4).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .listRowBackground(picked.contains(l.key) ? P.wash : P.paper)
        .listRowSeparatorTint(P.line)
        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
            Button(role: .destructive) { remove([l]) } label: { Label("Delete", systemImage: "trash") }
        }
        .onLongPressGesture { selecting = true; picked.insert(l.key); tick += 1 }
    }

    // MARK: actions

    private func take(_ list: JSON) {
        if let decoded = try? list.decode([ShopItem].self) { items = decoded }
        store.write("shopping", list)
    }

    private func refresh() async {
        do { take(try await store.api.call("GET", "/shopping")) } catch let e as APIError { if !e.offline { store.oops(e) } } catch {}
    }

    private func bulk(_ ids: [Int64], _ body: [String: JSON]) {
        let real = ids.filter { $0 > 0 }
        guard !real.isEmpty else { return }
        var b = body
        b["ids"] = .array(real.map { JSON($0) })
        let send = JSON.object(b)
        Task { do { take(try await store.api.call("POST", "/shopping/bulk", send)) } catch { store.oops(error) } }
    }

    private func toggle(_ l: ShopLine) {
        let to = !l.checked
        for i in items.indices where l.ids.contains(items[i].id) { items[i].checked = to }
        tick += 1
        bulk(l.ids, ["checked": JSON(to)])
    }

    private func remove(_ lines: [ShopLine]) {
        let ids = Set(lines.flatMap(\.ids))
        let gone = items.filter { ids.contains($0.id) }
        items.removeAll { ids.contains($0.id) }
        bulk(Array(ids), ["delete": true])
        store.say("\(gone.count) line\(gone.count == 1 ? "" : "s") deleted", action: "Undo") {
            let back = gone.map { g -> JSON in
                var o: [String: JSON] = ["text": JSON(g.text), "recipeTitle": JSON(g.recipeTitle), "group": JSON(g.group)]
                if let r = g.recipeId { o["recipeId"] = JSON(r) }
                return .object(o)
            }
            take(try await store.api.call("POST", "/shopping", ["items": .array(back)]))
            let ticked = items.filter { b in !b.checked && gone.contains { $0.checked && $0.text == b.text } }.map(\.id)
            if !ticked.isEmpty { take(try await store.api.call("POST", "/shopping/bulk", ["ids": .array(ticked.map { JSON($0) }), "checked": true])) }
        }
    }

    private func group(_ ids: [Int64], _ g: String) async {
        do { take(try await store.api.call("POST", "/shopping/group", ["ids": .array(ids.map { JSON($0) }), "group": JSON(g)])) } catch { store.oops(error) }
    }

    private func merge() {
        let ids = pickedLines.flatMap(\.ids)
        selecting = false
        picked = []
        Task { await group(ids, "m:" + String(UUID().uuidString.prefix(8)).lowercased()) }
        store.say("Merged into one line")
    }

    private func separate(_ l: ShopLine) {
        selecting = false
        picked = []
        Task { for id in l.ids { await group([id], "solo:\(id)") } }
    }

    private func add() {
        let texts = draft.split(whereSeparator: { $0 == "," || $0 == "\n" }).map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        guard !texts.isEmpty else { return }
        draft = ""
        Task { do { take(try await store.api.call("POST", "/shopping", ["items": .array(texts.map { ["text": JSON($0)] })])) } catch { store.oops(error) } }
    }

    private func clear(all: Bool) {
        Task { do { take(try await store.api.call("POST", "/shopping/clear", ["all": JSON(all)])) } catch { store.oops(error) } }
    }
}
