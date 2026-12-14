import SwiftUI

/// A sheet with a title and a Close button, in the app's colours.
struct SheetFrame<Content: View>: View {
    var title: String
    @ViewBuilder var content: () -> Content
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) { content() }.padding(20)
            }
            .background(P.paper)
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

struct ShopSheet: View {
    var recipe: Recipe
    var view: RecipeView
    var cook: CookState
    @Environment(Store.self) private var store
    @Environment(Nav.self) private var nav
    @Environment(\.dismiss) private var dismiss
    @State private var pick: Set<Int> = []
    @State private var busy = false

    var body: some View {
        SheetFrame(title: "Add to shopping list") {
            ForEach(view.ingredients) { ing in
                if ing.h {
                    SectionLabel(text: ing.text).padding(.top, 8)
                } else if !ing.text.isEmpty && !ing.omit {
                    Button {
                        if pick.contains(ing.i) { pick.remove(ing.i) } else { pick.insert(ing.i) }
                    } label: {
                        HStack(spacing: 12) {
                            Tick(on: pick.contains(ing.i))
                            Text(ing.shop).font(F.body).foregroundStyle(P.ink).frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .padding(.vertical, 6).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            Button { add() } label: { Text("Add \(pick.count) to list").frame(maxWidth: .infinity) }
                .buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(pick.isEmpty || busy).padding(.top, 8)
        }
        .onAppear { pick = Set(view.ingredients.filter { !$0.h && !$0.omit && !$0.text.isEmpty && !cook.ing.contains($0.i) }.map(\.i)) }
    }

    private func add() {
        busy = true
        let items = view.ingredients.filter { !$0.h && pick.contains($0.i) }.map { JSON.object(["text": JSON($0.shop), "recipeId": JSON(recipe.id), "recipeTitle": JSON(recipe.title)]) }
        Task {
            defer { busy = false }
            do {
                try await store.api.call("POST", "/shopping", ["items": .array(items)])
                dismiss()
                let n = items.count
                store.say("\(n) item\(n == 1 ? "" : "s") added to your shopping list", action: "View") { nav.tab = .list }
            } catch {
                store.oops(error)
            }
        }
    }
}

let MEALS: [(String, String)] = [("breakfast", "Breakfast"), ("lunch", "Lunch"), ("dinner", "Dinner"), ("snack", "Snack")]

func isoDay(_ d: Date) -> String {
    let f = DateFormatter()
    f.calendar = Calendar(identifier: .gregorian)
    f.locale = Locale(identifier: "en_US_POSIX")
    f.dateFormat = "yyyy-MM-dd"
    return f.string(from: d)
}

func parseDay(_ s: String) -> Date {
    let f = DateFormatter()
    f.calendar = Calendar(identifier: .gregorian)
    f.locale = Locale(identifier: "en_US_POSIX")
    f.dateFormat = "yyyy-MM-dd"
    return f.date(from: s) ?? Date()
}

struct PlanSheet: View {
    var recipeId: Int64?
    var title: String
    var servings: Int
    var day: Date? = nil
    var onSaved: () -> Void = {}
    @Environment(Store.self) private var store
    @Environment(Nav.self) private var nav
    @Environment(\.dismiss) private var dismiss
    @State private var pickDay = Calendar.current.startOfDay(for: Date())
    @State private var meal = "dinner"
    @State private var count = 0
    @State private var note = ""
    @State private var chosen: Int64?
    @State private var chosenTitle = ""
    @State private var query = ""
    @State private var busy = false

    private var days: [Date] { (0..<21).compactMap { Calendar.current.date(byAdding: .day, value: $0, to: Calendar.current.startOfDay(for: Date())) } }

    var body: some View {
        SheetFrame(title: recipeId != nil ? "Plan it" : "Add to the plan") {
            if recipeId == nil {
                if chosen == nil {
                    SearchBox(text: $query, placeholder: "Find a recipe, or write a note below")
                    let found: [Card] = query.isEmpty ? [] : Array(store.cards.filter { $0.title.localizedCaseInsensitiveContains(query.trimmingCharacters(in: .whitespaces)) }.prefix(5))
                    ForEach(found) { c in
                        Button { chosen = c.id; chosenTitle = c.title; query = "" } label: {
                            HStack(spacing: 12) {
                                Color.clear.frame(width: 44, height: 44).overlay { Photo(image: c.image, color: c.color, title: c.title, tags: c.tags, iconSize: 20) }
                                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                                Text(c.title).font(F.body).foregroundStyle(P.ink)
                                Spacer()
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                    if found.isEmpty {
                        TextField("Or a note: leftovers, eating out…", text: $note).font(F.body).padding(.horizontal, 14).frame(height: 46)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface))
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
                    }
                } else {
                    HStack {
                        Text(chosenTitle).font(F.heading).foregroundStyle(P.ink)
                        Spacer()
                        Button("Change") { chosen = nil }.buttonStyle(QuietButtonStyle())
                    }
                }
            } else {
                Text(title).font(F.heading).foregroundStyle(P.ink2)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(days, id: \.self) { d in
                        let on = Calendar.current.isDate(d, inSameDayAs: pickDay)
                        Button { pickDay = d } label: {
                            VStack(spacing: 2) {
                                Text(Calendar.current.isDateInToday(d) ? "Today" : d.formatted(.dateTime.weekday(.abbreviated))).font(F.tiny)
                                Text(d.formatted(.dateTime.day())).font(F.bodyBold)
                            }
                            .foregroundStyle(on ? P.onBay : P.ink).frame(minWidth: 52).padding(.vertical, 8)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(on ? P.bay : P.surface))
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(on ? P.bay : P.line2))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            Segmented(options: MEALS, selection: $meal)
            HStack {
                Text("Servings").font(F.body).foregroundStyle(P.ink)
                Spacer()
                Stepper(count > 0 ? "\(count)" : "—", value: $count, in: 0...100).font(F.bodyBold).fixedSize()
            }
            Button { save() } label: { Text("Add to the plan").frame(maxWidth: .infinity) }
                .buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(busy || (chosen == nil && note.trimmingCharacters(in: .whitespaces).isEmpty))
        }
        .onAppear {
            count = servings
            chosen = recipeId
            chosenTitle = title
            if let day { pickDay = day }
        }
    }

    private func save() {
        busy = true
        let body: JSON = ["day": JSON(isoDay(pickDay)), "meal": JSON(meal), "servings": JSON(count), "text": JSON(chosen != nil ? "" : note.trimmingCharacters(in: .whitespaces)), "recipeId": chosen.map { JSON($0) } ?? .null]
        Task {
            defer { busy = false }
            do {
                try await store.api.call("POST", "/plan", body)
                dismiss()
                onSaved()
                let label = MEALS.first { $0.0 == meal }?.1 ?? meal
                let when = Calendar.current.isDateInToday(pickDay) ? "today" : pickDay.formatted(.dateTime.weekday(.wide).month(.abbreviated).day())
                if recipeId != nil {
                    store.say("\(chosenTitle) · \(label) \(when)", action: "View plan") { nav.tab = .plan }
                } else {
                    store.say("\(chosenTitle.isEmpty ? note : chosenTitle) · \(label) \(when)")
                }
            } catch {
                store.oops(error)
            }
        }
    }
}

struct BooksSheet: View {
    var recipe: Recipe
    var onChange: (Recipe) -> Void
    @Environment(Store.self) private var store
    @State private var mine: Set<Int64> = []
    @State private var name = ""

    var body: some View {
        SheetFrame(title: "Cookbooks") {
            if store.books.isEmpty {
                Text("A cookbook is a collection you arrange yourself. A recipe can sit in as many as you like.").font(F.body).foregroundStyle(P.ink2)
            }
            ForEach(store.books) { b in
                Button { send(mine.contains(b.id) ? mine.subtracting([b.id]) : mine.union([b.id])) } label: {
                    HStack(spacing: 12) {
                        Tick(on: mine.contains(b.id))
                        Text(b.title).font(F.body).foregroundStyle(P.ink)
                        Spacer()
                        Text("\(b.count)").font(F.small).foregroundStyle(P.ink3)
                    }
                    .padding(.vertical, 6).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            HStack {
                TextField("New cookbook", text: $name).font(F.body).padding(.horizontal, 14).frame(height: 46)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface))
                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
                Button("Create") { create() }.buttonStyle(OutlineButtonStyle()).disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
            }
            .padding(.top, 8)
        }
        .onAppear { mine = Set(recipe.cookbooks) }
    }

    private func send(_ next: Set<Int64>) {
        mine = next
        let ids = JSON.array(next.sorted().map { JSON($0) })
        onChange(recipe.with(["cookbooks": ids]))
        Task {
            do {
                try await store.api.call("PUT", "/recipes/\(recipe.id)/cookbooks", ["ids": ids])
                try await store.loadBooks()
            } catch {
                store.oops(error)
            }
        }
    }

    private func create() {
        let title = name.trimmingCharacters(in: .whitespaces)
        Task {
            do {
                let b = try await store.api.call("POST", "/cookbooks", ["title": JSON(title), "color": "bay", "leather": JSON(Int64.random(in: 1...4_294_967_295))])
                name = ""
                try await store.loadBooks()
                send(mine.union([b["id"]?.int64 ?? 0]))
            } catch {
                store.oops(error)
            }
        }
    }
}

struct ShareSheet: View {
    var recipe: Recipe
    var onToken: (String) -> Void
    @Environment(Store.self) private var store
    @State private var token = ""
    @State private var busy = false

    private var link: URL? { URL(string: "\((store.me?.origin.isEmpty == false ? store.me!.origin : store.api.base).trimmingCharacters(in: CharacterSet(charactersIn: "/")))/s/\(token)") }

    private var plain: String {
        var out = recipe.title + "\n\n"
        for l in recipe.ingredients { out += l.h ? "\n\(l.text)\n" : "• \(l.text)\n" }
        out += "\n"
        var n = 0
        for l in recipe.steps {
            if l.h { out += "\n\(l.text)\n" } else { n += 1; out += "\(n). \(l.text)\n" }
        }
        if !recipe.sourceURL.isEmpty { out += "\n\(recipe.sourceURL)" }
        return out.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    var body: some View {
        SheetFrame(title: "Share") {
            Toggle(isOn: Binding(get: { !token.isEmpty }, set: { setShared($0) })) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Public link").font(F.bodyBold).foregroundStyle(P.ink)
                    Text(token.isEmpty ? "Make a link anyone can open, without an account." : "Anyone with the link can read this recipe, without signing in.").font(F.small).foregroundStyle(P.ink2)
                }
            }
            .tint(P.bay).disabled(busy)
            if !token.isEmpty, let link {
                ShareLink(item: link, subject: Text(recipe.title)) { Label("Share the link", systemImage: "square.and.arrow.up").frame(maxWidth: .infinity) }
                    .buttonStyle(PrimaryButtonStyle()).padding(.top, 6)
            } else {
                Button { setShared(true) } label: { Label("Make a link", systemImage: "link").frame(maxWidth: .infinity) }
                    .buttonStyle(PrimaryButtonStyle(busy: busy)).padding(.top, 6)
            }
            ShareLink(item: plain, subject: Text(recipe.title)) { Text("Share as text").frame(maxWidth: .infinity) }.buttonStyle(OutlineButtonStyle())
        }
        .onAppear { token = recipe.shareToken }
    }

    private func setShared(_ on: Bool) {
        busy = true
        Task {
            defer { busy = false }
            do {
                token = try await store.api.call("PUT", "/recipes/\(recipe.id)/share", ["on": JSON(on)])["shareToken"]?.string ?? ""
                onToken(token)
            } catch {
                store.oops(error)
            }
        }
    }
}

/// Out of something? Each line Fond knows a swap for, with its choices. Tapping a choice swaps it for today.
struct SwapSheet: View {
    var offers: [SwapOffer]
    var anySwapped: Bool
    var onPick: (String, String) -> Void
    var onReset: () -> Void

    var body: some View {
        SheetFrame(title: "Swap an ingredient") {
            Text("Out of something? Swap it for today and Fond works out what else changes. The recipe itself stays as written.")
                .font(F.body).foregroundStyle(P.ink2)
            ForEach(offers) { o in
                VStack(alignment: .leading, spacing: 8) {
                    Text(o.line).font(F.bodyBold).foregroundStyle(P.ink)
                    Flow(spacing: 6, lineSpacing: 6) {
                        ForEach(o.options) { x in
                            ToggleChip(label: x.label, on: x.on, icon: x.on ? "checkmark" : nil) { onPick(o.line, x.id) }
                        }
                    }
                }
                .padding(.vertical, 6)
                Hairline()
            }
            if anySwapped {
                Button { onReset() } label: { Label("Put everything back", systemImage: "arrow.counterclockwise").frame(maxWidth: .infinity) }
                    .buttonStyle(OutlineButtonStyle()).padding(.top, 6)
            }
        }
    }
}

struct WeightsSheet: View {
    var view: RecipeView

    var body: some View {
        SheetFrame(title: "Weights") {
            Text(view.counts.measurable == 0 ? "Nothing in this recipe is measured by volume."
                 : view.counts.weighed == view.counts.measurable ? "Every measured ingredient has a weight."
                 : "\(view.counts.weighed) of \(view.counts.measurable) measured ingredients have a weight. To teach Fond the others, open the recipe on the web and tap a line marked ?.")
                .font(F.body).foregroundStyle(P.ink2)
            ForEach(view.ingredients.filter { !$0.h && !$0.omit && ($0.measurable || $0.grams != nil) }) { ing in
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(ing.text).font(F.body).foregroundStyle(P.ink)
                        if !ing.basis.isEmpty { Text(ing.basis).font(F.tiny).foregroundStyle(P.ink3) }
                    }
                    Spacer()
                    Text(ing.gramsText.isEmpty ? "?" : ing.gramsText).font(F.bodyBold).foregroundStyle(ing.gramsText.isEmpty ? P.tomato : P.ink)
                }
                Hairline()
            }
            if view.scale != 1 {
                Text("Weights here are for the amounts you are making now (\(view.scaleText)× the recipe).").font(F.tiny).foregroundStyle(P.ink3)
            }
        }
    }
}
