import SwiftUI

/// The inputs a recipe's view is worked out from; it's recomputed whenever one changes.
struct ViewKey: Equatable {
    var recipe: Recipe?
    var scale: Double
    var system: String
    var weigh: Bool
    var prefs: Prefs
    var swaps: [String: String] = [:]
}

extension Store {
    func view(_ k: ViewKey) async -> RecipeView? {
        guard let r = k.recipe else { return nil }
        let input: JSON = ["recipe": r.json, "prefs": k.prefs.core, "scale": JSON(k.scale), "system": JSON(k.system), "weigh": JSON(k.weigh), "swaps": .object(k.swaps.mapValues { JSON($0) })]
        do { return try await core.typed("recipe", input, as: RecipeView.self) } catch { oops(error); return nil }
    }
}

private let SwiftUIColor = AttributeScopes.SwiftUIAttributes.ForegroundColorAttribute.self
private let SwiftUIFont = AttributeScopes.SwiftUIAttributes.FontAttribute.self

/// A step's text with its timers as tappable links ("fond-timer://<step>/<token>") and temperatures converted.
func stepText(_ s: StepView, recipeId: Int64, timers: [CookTimer], now: Date, size: CGFloat) -> AttributedString {
    var out = AttributedString()
    for (k, tok) in s.tokens.enumerated() {
        switch tok.t {
        case "timer":
            let t = timers.first { $0.recipeId == recipeId && $0.step == s.i && $0.label == tok.v }
            let label = t == nil ? tok.v : (t!.done(now) ? "Done" : clock(t!.left(now)))
            var a = AttributedString("\u{23F1}\u{FE0E} " + label)
            a.link = URL(string: "fond-timer://\(s.i)/\(k)")
            a[SwiftUIFont] = F.sans(size * 0.92, .semibold)
            // Coloured like a link; a timer that has rung turns tomato.
            a[SwiftUIColor] = t?.done(now) == true ? P.tomato : P.bay
            out += a
        case "temp":
            var a = AttributedString(tok.shown)
            a[SwiftUIFont] = F.serif(size, .semibold)
            out += a
        default:
            out += AttributedString(tok.v)
        }
    }
    return out
}

struct RecipeScreen: View {
    let id: Int64
    @Environment(Store.self) private var store
    @Environment(Timers.self) private var timers
    @Environment(Nav.self) private var nav
    @Environment(\.openURL) private var openURL
    @State private var recipe: Recipe?
    @State private var view: RecipeView?
    @State private var missing = false
    @State private var cook = CookState()
    @State private var system = "original"
    @State private var weigh = false
    @State private var baker: Bool?
    @State private var sheet: String?
    @State private var confirmDelete = false
    @State private var tick = 0

    private var key: ViewKey { ViewKey(recipe: recipe, scale: cook.scale, system: system, weigh: weigh, prefs: store.prefs, swaps: cook.swaps) }
    private var stepsDone: Int { view?.steps.filter { !$0.h && $0.n > 0 && cook.steps.contains($0.i) }.count ?? 0 }

    var body: some View {
        content
            .background(P.paper)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            .keepAwake(store.prefs.awake)
            .sensoryFeedback(.selection, trigger: tick)
            .task(id: id) { await load() }
            .task(id: key) { if let v = await store.view(key) { view = v } }
            .sheet(item: Binding(get: { sheet.map { SheetID(id: $0) } }, set: { sheet = $0?.id })) { s in sheetView(s.id) }
            .confirmationDialog("Delete “\(recipe?.title ?? "")”?", isPresented: $confirmDelete, titleVisibility: .visible) {
                Button("Delete recipe", role: .destructive) { delete() }
            } message: { Text("This can’t be undone.") }
            .environment(\.openURL, OpenURLAction { url in
                if url.scheme == "fond-timer" { timerTapped(url); return .handled }
                return .systemAction
            })
    }

    @ViewBuilder private var content: some View {
        if missing {
            VStack(spacing: 8) {
                Text("This recipe isn’t here").font(F.title).foregroundStyle(P.ink)
                Text("It may have been deleted.").font(F.body).foregroundStyle(P.ink2)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let r = recipe {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0, pinnedViews: [.sectionHeaders]) {
                    intro(r)
                    Section {
                        if let v = view { details(r, v) }
                    } header: {
                        controls
                    }
                }
                .frame(maxWidth: 760)
                .frame(maxWidth: .infinity)
                .padding(.bottom, 100)
            }
        } else {
            ProgressView().tint(P.bay).frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    // MARK: header

    private func intro(_ r: Recipe) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            if !r.image.isEmpty {
                Color.clear.aspectRatio(4 / 3, contentMode: .fit)
                    .overlay { Photo(image: r.image, color: r.imageColor, title: r.title, tags: r.tags, thumb: false) }
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .padding(.bottom, 18)
            }
            Text(r.title).font(F.display).foregroundStyle(P.ink).fixedSize(horizontal: false, vertical: true)
            if !r.description.isEmpty {
                Text(rich(r.description)).font(F.lead).foregroundStyle(P.ink2).padding(.top, 10)
            }
            if let facts = view?.facts, !facts.isEmpty {
                Flow(spacing: 24, lineSpacing: 8) {
                    ForEach(facts, id: \.self) { f in
                        VStack(alignment: .leading, spacing: 1) {
                            Text(f.first ?? "").font(F.tiny).foregroundStyle(P.ink3)
                            Text(f.last ?? "").font(F.bodyBold).foregroundStyle(P.ink)
                        }
                    }
                }
                .padding(.top, 16)
            }
            if !r.sourceURL.isEmpty || !r.author.isEmpty {
                HStack(spacing: 4) {
                    if let u = URL(string: r.sourceURL), !r.sourceURL.isEmpty {
                        Text("From").font(F.small).foregroundStyle(P.ink2)
                        Link(destination: u) {
                            HStack(spacing: 3) {
                                Text(r.sourceName.isEmpty ? "the original page" : r.sourceName).font(F.label)
                                Image(systemName: "arrow.up.right").font(.system(size: 10, weight: .bold))
                            }
                            .foregroundStyle(P.bay)
                        }
                    }
                    if !r.author.isEmpty && r.author != r.sourceName {
                        Text("\(r.sourceURL.isEmpty ? "By" : "by") \(r.author)").font(F.small).foregroundStyle(P.ink2)
                    }
                }
                .padding(.top, 14)
            }
            if !r.tags.isEmpty {
                Flow(spacing: 6, lineSpacing: 6) { ForEach(r.tags, id: \.self) { Chip(text: $0) } }.padding(.top, 14)
            }
            if let v = view, v.stepTotal > 0 {
                Button { nav.go(.cook(id, system: system, weigh: weigh)) } label: {
                    Label(stepsDone > 0 && stepsDone < v.stepTotal ? "Keep cooking · step \(min(stepsDone + 1, v.stepTotal))" : "Start cooking", systemImage: "frying.pan")
                }
                .buttonStyle(PrimaryButtonStyle())
                .padding(.top, 20)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 8)
    }

    private var controls: some View {
        VStack(spacing: 10) {
            HStack(spacing: 6) {
                HStack(spacing: 0) {
                    Button { stepServings(-1) } label: { Image(systemName: "minus").frame(width: 40, height: 38) }.accessibilityLabel("Make less")
                    Text(view?.servingsText ?? " ").font(F.bodyBold.monospacedDigit()).foregroundStyle(P.ink).frame(minWidth: 96).lineLimit(1)
                    Button { stepServings(1) } label: { Image(systemName: "plus").frame(width: 40, height: 38) }.accessibilityLabel("Make more")
                }
                .foregroundStyle(P.bay).font(.system(size: 15, weight: .semibold))
                .background(Capsule().fill(P.surface)).overlay(Capsule().strokeBorder(P.line2))
                if cook.scale != 1 {
                    Button { setScale(1) } label: { Image(systemName: "arrow.counterclockwise").frame(width: 36, height: 36) }
                        .foregroundStyle(P.ink2).accessibilityLabel("Original amounts")
                }
                Spacer(minLength: 4)
                if (view?.counts.measurable ?? 0) > 0 {
                    ToggleChip(label: "Weigh", on: weigh, icon: "scalemass") { weigh.toggle() }
                }
                if view?.baker != nil {
                    ToggleChip(label: "%", on: baker == true, icon: "percent") { toggleBaker() }
                }
            }
            Segmented(options: [("original", "As written"), ("metric", "Metric"), ("us", "US")], selection: $system)
        }
        .padding(.horizontal, 20).padding(.top, 14).padding(.bottom, 10)
        .background(P.paper.opacity(0.98))
        .overlay(alignment: .bottom) { Hairline() }
    }

    // MARK: body

    @ViewBuilder private func details(_ r: Recipe, _ v: RecipeView) -> some View {
        let showBaker = baker == true && v.baker != nil
        VStack(alignment: .leading, spacing: 0) {
            Text("Ingredients").font(F.title).foregroundStyle(P.ink).padding(.top, 18)
            if weigh && v.counts.measurable > 0 {
                Button { sheet = "weights" } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "scalemass").font(.system(size: 14)).foregroundStyle(P.ink2)
                        weighLine(v.counts)
                        Spacer()
                        Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(P.ink3)
                    }
                    .padding(.horizontal, 12).padding(.vertical, 9)
                    .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(P.wash))
                }
                .buttonStyle(.plain).padding(.top, 10)
            }
            if v.tinyWeights && store.prefs.raw["seen"]?["smallWeights"] == nil {
                HStack(alignment: .top) {
                    Text("Amounts under a gram or two need a scale that reads to 0.01 g. Without one, the spoon measures in “As written” are the safer guide.")
                        .font(F.small).foregroundStyle(P.ink)
                    Button("Got it") {
                        var seen = store.prefs.raw["seen"]?.object ?? [:]
                        seen["smallWeights"] = true
                        store.setPref("seen", .object(seen))
                    }
                    .buttonStyle(QuietButtonStyle())
                }
                .padding(12).background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(P.butterSoft)).padding(.top, 8)
            }
            if !v.swapped.isEmpty { swappedBox(v) }
            if showBaker, let b = v.baker { BakerBox(b: b, onFlour: { g in if b.flourBase > 0 { setScale(g / b.flourBase) } }, onTotal: { g in if b.totalBase > 0 { setScale(g / b.totalBase) } }, onStarter: { s in update(r.withExtra(["starter": JSON(s)])) }) }
            ForEach(v.ingredients) { ing in
                IngredientRow(ing: ing, done: cook.ing.contains(ing.i), baker: showBaker, weigh: weigh) { toggleIng(ing.i) }
            }
            Flow(spacing: 0, lineSpacing: 0) {
                Button { sheet = "shop" } label: { Label("Add to shopping list", systemImage: "text.badge.plus") }.buttonStyle(QuietButtonStyle())
                if !v.swaps.isEmpty {
                    Button { sheet = "swap" } label: { Label("Swap an ingredient", systemImage: "arrow.left.arrow.right") }.buttonStyle(QuietButtonStyle())
                }
            }
            .padding(.top, 6).padding(.leading, -10)

            HStack(alignment: .firstTextBaseline) {
                Text("Method").font(F.title).foregroundStyle(P.ink)
                if stepsDone > 0 { Text("\(stepsDone) of \(v.stepTotal) done").font(F.small).foregroundStyle(P.ink3) }
                Spacer()
                if v.stepTotal > 0 {
                    Button { nav.go(.cook(id, system: system, weigh: weigh)) } label: { Label("Step by step", systemImage: "frying.pan") }.buttonStyle(QuietButtonStyle())
                }
            }
            .padding(.top, 26)
            if !v.swapped.isEmpty {
                Text("Ingredients and amounts written inside the steps are the original recipe’s.").font(F.small).foregroundStyle(P.ink2).padding(.top, 2)
            } else if cook.scale != 1 {
                Text("Amounts written inside the steps are for the original recipe.").font(F.small).foregroundStyle(P.ink2).padding(.top, 2)
            }
            TimelineView(.periodic(from: .now, by: timers.all.contains { $0.recipeId == id && $0.running } ? 0.5 : 3600)) { ctx in
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(v.steps) { s in
                        StepRow(step: s, done: cook.steps.contains(s.i), text: stepText(s, recipeId: id, timers: timers.all, now: ctx.date, size: 18)) { toggleStep(s, v) }
                    }
                }
            }
            if !r.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Text("Notes").font(F.heading).foregroundStyle(P.ink).padding(.top, 26)
                Text(rich(r.notes)).font(F.reading).foregroundStyle(P.ink).padding(.top, 8)
            }
            if let n = v.nutrition { NutritionPanel(n: n, scale: cook.scale).padding(.top, 26) }
            Hairline().padding(.top, 28)
            HStack(spacing: 12) {
                Button { cooked() } label: { Label("I made this", systemImage: "checkmark") }.buttonStyle(OutlineButtonStyle())
                Text(r.cookedCount > 0 ? "Made \(r.cookedCount == 1 ? "once" : "\(r.cookedCount) times"), last \(timeAgo(r.lastCooked))" : "Not made yet")
                    .font(F.small).foregroundStyle(P.ink2)
            }
            .padding(.top, 16)
            Stars(rating: r.rating) { rate($0) }.padding(.top, 10).padding(.leading, -6)
            NavigationLink(value: Route.history(id)) {
                Label("Version \(r.version) · \(r.version > 1 ? "changed \(timeAgo(r.updatedAt))" : "saved \(timeAgo(r.createdAt))")", systemImage: "clock.arrow.circlepath")
                    .font(F.small).foregroundStyle(P.ink3)
            }
            .padding(.top, 10)
        }
        .padding(.horizontal, 20)
    }

    /// What's swapped for today, each with Undo, and Change to pick again.
    private func swappedBox(_ v: RecipeView) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 8) {
                Image(systemName: "arrow.left.arrow.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(P.bay)
                Text("Swapped for today").font(F.sans(14, .bold)).foregroundStyle(P.ink)
                Spacer()
                Button("Change") { sheet = "swap" }.buttonStyle(QuietButtonStyle())
            }
            ForEach(v.swapped) { a in
                HStack {
                    Text(a.summary).font(F.small).foregroundStyle(P.ink2).padding(.leading, 21)
                    Spacer()
                    Button("Undo") { setSwap(a.line, nil) }.buttonStyle(QuietButtonStyle())
                }
            }
        }
        .padding(.leading, 12).padding(.trailing, 2).padding(.vertical, 4)
        .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(P.wash))
        .padding(.top, 10)
    }

    private func weighLine(_ c: Counts) -> Text {
        var t = Text("\(c.weighed) of \(c.measurable)").font(F.sans(14, .bold)).foregroundColor(P.ink) + Text(" by weight").font(F.small).foregroundColor(P.ink2)
        if c.measurable > c.weighed { t = t + Text("  ·  \(c.measurable - c.weighed) to look at").font(F.sans(14, .semibold)).foregroundColor(P.ink) }
        return t
    }

    @ToolbarContentBuilder private var toolbar: some ToolbarContent {
        ToolbarItemGroup(placement: .topBarTrailing) {
            if let r = recipe {
                Button { fav() } label: { Image(systemName: r.favorite ? "heart.fill" : "heart").foregroundStyle(r.favorite ? P.tomato : P.bay) }
                    .accessibilityLabel("Favorite")
                Button { sheet = "share" } label: { Image(systemName: "square.and.arrow.up") }.accessibilityLabel("Share")
                Button { nav.go(.edit(id)) } label: { Image(systemName: "pencil") }.accessibilityLabel("Edit")
                Menu {
                    Button { sheet = "plan" } label: { Label("Plan it", systemImage: "calendar.badge.plus") }
                    Button { sheet = "shop" } label: { Label("Add to shopping list", systemImage: "text.badge.plus") }
                    if !(view?.swaps.isEmpty ?? true) {
                        Button { sheet = "swap" } label: { Label("Swap an ingredient", systemImage: "arrow.left.arrow.right") }
                    }
                    Button { sheet = "books" } label: { Label("Cookbooks", systemImage: "books.vertical") }
                    Button { nav.go(.history(id)) } label: { Label("History · version \(r.version)", systemImage: "clock.arrow.circlepath") }
                    if !cook.ing.isEmpty || !cook.steps.isEmpty || cook.scale != 1 || !cook.swaps.isEmpty {
                        Button { setCook(CookState()) } label: { Label("Clear my progress", systemImage: "arrow.counterclockwise") }
                    }
                    Button { if let u = store.api.url("/r/\(r.id)-\(r.slug)") { openURL(u) } } label: { Label("Open on the web", systemImage: "safari") }
                    Button(role: .destructive) { confirmDelete = true } label: { Label("Delete recipe", systemImage: "trash") }
                } label: { Image(systemName: "ellipsis.circle") }
                .accessibilityLabel("More")
            }
        }
    }

    @ViewBuilder private func sheetView(_ s: String) -> some View {
        if let r = recipe, let v = view {
            switch s {
            case "shop": ShopSheet(recipe: r, view: v, cook: cook)
            case "plan": PlanSheet(recipeId: r.id, title: r.title, servings: r.servings > 0 ? Int((r.servings * cook.scale).rounded()) : 0)
            case "books": BooksSheet(recipe: r) { recipe = $0 }
            case "share": ShareSheet(recipe: r) { recipe = r.with(["shareToken": JSON($0)]) }
            case "swap": SwapSheet(offers: v.swaps, anySwapped: !v.swapped.isEmpty) { line, choice in setSwap(line, choice) } onReset: { var s = cook; s.swaps = [:]; setCook(s); sheet = nil }
            default: WeightsSheet(view: v)
            }
        }
    }

    // MARK: actions

    private func load() async {
        cook = CookState.load(id)
        system = store.prefs.system
        weigh = store.prefs.weigh
        if recipe == nil { recipe = store.cachedRecipe(id) }
        do {
            recipe = try await store.recipe(id)
        } catch let e as APIError {
            if recipe == nil { missing = true }
            if !e.offline { store.oops(e) }
        } catch {}
        if baker == nil, let r = recipe { baker = store.prefs.baker && r.baker }
    }

    private func setCook(_ s: CookState) {
        cook = s
        s.save(id)
    }

    private func setScale(_ x: Double) {
        var s = cook
        s.scale = min(max(x, 0.125), 50)
        setCook(s)
    }

    private func stepServings(_ d: Int) {
        guard let r = recipe else { return }
        if r.servings > 0 {
            let servings = r.servings * cook.scale
            let step: Double = r.servings >= 12 ? max(1, (r.servings / 4).rounded()) : 1
            setScale(max(step, (servings + Double(d) * step).rounded()) / r.servings)
        } else {
            let ladder: [Double] = [0.25, 0.5, 1, 1.5, 2, 3, 4, 6, 8]
            let i = ladder.firstIndex { abs($0 - cook.scale) < 0.01 } ?? 2
            setScale(ladder[min(max(i + d, 0), ladder.count - 1)])
        }
        tick += 1
    }

    /// Swaps a line for today, or with nil (or the same swap again) puts it back. The recipe never changes.
    private func setSwap(_ line: String, _ choice: String?) {
        var s = cook
        if let choice, s.swaps[line] != choice { s.swaps[line] = choice } else { s.swaps.removeValue(forKey: line) }
        setCook(s)
        sheet = nil
        tick += 1
    }

    private func toggleIng(_ i: Int) {
        var s = cook
        if s.ing.contains(i) { s.ing.remove(i) } else { s.ing.insert(i) }
        setCook(s)
        tick += 1
    }

    private func toggleStep(_ st: StepView, _ v: RecipeView) {
        var s = cook
        let was = s.steps.contains(st.i)
        if was { s.steps.remove(st.i) } else { s.steps.insert(st.i) }
        setCook(s)
        tick += 1
        let done = v.steps.filter { !$0.h && $0.n > 0 && s.steps.contains($0.i) }.count
        if !was && done == v.stepTotal && v.stepTotal > 0 { store.say("Every step done. Enjoy it!", action: "I made this") { await cookedAsync() } }
    }

    private func timerTapped(_ url: URL) {
        guard let r = recipe, let v = view, let step = Int(url.host ?? ""), let k = Int(url.lastPathComponent),
              let s = v.steps.first(where: { $0.i == step }), k < s.tokens.count else { return }
        let tok = s.tokens[k]
        if let t = timers.find(id, step, tok.v) {
            if t.done() { timers.remove(t.id) } else { timers.toggle(t.id) }
        } else {
            timers.start(tok.v, recipeId: id, title: r.title, step: step, seconds: tok.seconds)
        }
        tick += 1
    }

    private func update(_ next: Recipe) {
        recipe = next
        Task {
            do { recipe = try await store.save(next) } catch { store.oops(error) }
        }
    }

    private func toggleBaker() {
        guard let r = recipe else { return }
        baker = !(baker ?? false)
        update(r.withExtra(["baker": JSON(baker == true)]))
    }

    private func fav() {
        guard let r = recipe else { return }
        let on = !r.favorite
        recipe = r.with(["favorite": JSON(on)])
        store.updateCard(id) { $0.fav = on }
        tick += 1
        Task { do { try await store.api.call("PUT", "/recipes/\(id)/favorite", ["on": JSON(on)]) } catch { store.oops(error) } }
    }

    private func cookedAsync(undo: Bool = false) async {
        do {
            let out = try await store.api.call("POST", "/recipes/\(id)/cooked", ["undo": JSON(undo)])
            recipe = recipe?.with(["cookedCount": out["cookedCount"], "lastCooked": out["lastCooked"]])
            if !undo { store.say("Added to your cooking log", action: "Undo") { await cookedAsync(undo: true) } }
            try? await store.loadCards()
        } catch {
            store.oops(error)
        }
    }

    private func cooked() { Task { await cookedAsync() } }

    private func rate(_ n: Int) {
        guard let r = recipe else { return }
        let to = r.rating == Double(n) ? 0 : n
        recipe = r.with(["rating": JSON(to)])
        Task { do { try await store.api.call("PUT", "/recipes/\(id)/rating", ["rating": JSON(to)]) } catch { store.oops(error) } }
    }

    private func delete() {
        Task {
            do {
                try await store.delete(id)
                nav.back()
                store.say("Recipe deleted")
            } catch {
                store.oops(error)
            }
        }
    }
}

struct SheetID: Identifiable { var id: String }

struct IngredientRow: View {
    var ing: IngView
    var done: Bool
    var baker: Bool
    var weigh: Bool
    var onTick: () -> Void

    var body: some View {
        if ing.h {
            Text(ing.text).font(F.section).foregroundStyle(P.ink2).padding(.top, 18).padding(.bottom, 4)
        } else if ing.omit {
            // Left out today because of a swap: struck through, with why, and nothing to tick.
            VStack(spacing: 0) {
                HStack(alignment: .top, spacing: 12) {
                    Image(systemName: "nosign").font(.system(size: 17)).foregroundStyle(P.ink3).frame(width: 22, height: 22).padding(.top, 1)
                    VStack(alignment: .leading, spacing: 3) {
                        line.font(F.body).foregroundStyle(P.ink3).strikethrough(true, color: P.ink3)
                        Text(ing.why).font(F.small).foregroundStyle(P.bay.opacity(0.85))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading).multilineTextAlignment(.leading)
                }
                .padding(.vertical, 11)
                Hairline()
            }
        } else if !ing.text.isEmpty {
            VStack(spacing: 0) {
                Button(action: onTick) {
                    HStack(alignment: .top, spacing: 12) {
                        Tick(on: done).padding(.top, 1)
                        VStack(alignment: .leading, spacing: 3) {
                            line.font(F.body).foregroundStyle(done ? P.ink3 : P.ink).strikethrough(done, color: P.ink3)
                            if !ing.why.isEmpty { Text(ing.why).font(F.small).foregroundStyle(P.bay.opacity(done ? 0.5 : 0.85)) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading).multilineTextAlignment(.leading)
                        if weigh && ing.measurable && !ing.weighed { Text("?").font(F.bodyBold).foregroundStyle(P.tomato) }
                        if baker {
                            HStack(spacing: 3) {
                                if ing.flour { Image(systemName: "laurel.leading").font(.system(size: 11)) }
                                Text(ing.pct ?? "–").font(F.sans(14, .semibold).monospacedDigit())
                            }
                            .foregroundStyle(ing.flour ? P.bay : P.ink2).frame(minWidth: 56, alignment: .trailing)
                        }
                    }
                    .padding(.vertical, 11).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .animation(.easeOut(duration: 0.2), value: done)
                Hairline()
            }
        }
    }

    private var line: Text {
        var t = Text("")
        if !ing.measure.isEmpty { t = t + Text(ing.measure).font(F.sans(16, .bold)) + Text(" ") }
        t = t + Text(ing.rest)
        if !ing.also.isEmpty { t = t + Text("  " + ing.also).font(F.small).foregroundColor(P.ink3) }
        return t
    }
}

struct StepRow: View {
    var step: StepView
    var done: Bool
    var text: AttributedString
    var onTick: () -> Void

    var body: some View {
        if step.h {
            Text(step.text).font(F.section).foregroundStyle(P.ink2).padding(.top, 20).padding(.bottom, 2)
        } else if step.n > 0 {
            HStack(alignment: .top, spacing: 14) {
                Button(action: onTick) {
                    ZStack {
                        Circle().fill(done ? P.bay : P.wash)
                        if done { Image(systemName: "checkmark").font(.system(size: 14, weight: .bold)).foregroundStyle(P.onBay) }
                        else { Text("\(step.n)").font(F.serif(16, .semibold)).foregroundStyle(P.bay) }
                    }
                    .frame(width: 32, height: 32)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Step \(step.n) \(done ? "done" : "not done")")
                Text(text).font(F.reading).foregroundStyle(done ? P.ink3 : P.ink).lineSpacing(4).padding(.top, 3)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                    .onTapGesture(perform: onTick)
            }
            .padding(.vertical, 12)
            .animation(.easeOut(duration: 0.2), value: done)
        }
    }
}

struct BakerBox: View {
    var b: BakerView
    var onFlour: (Double) -> Void
    var onTotal: (Double) -> Void
    var onStarter: (Int) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Flow(spacing: 18, lineSpacing: 10) {
                NumberFigure(label: "Flour", value: b.flour, unit: "g", onSet: onFlour)
                NumberFigure(label: "Total", value: b.total, unit: "g", onSet: onTotal)
                ForEach(b.figures, id: \.self) { f in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(f.first ?? "").font(F.tiny).foregroundStyle(P.ink2)
                        Text(f.last ?? "").font(F.bodyBold).foregroundStyle(P.ink).frame(height: 32)
                    }
                }
                if b.hasStarter { NumberFigure(label: "Starter at", value: b.starter, unit: "%") { onStarter(Int($0.rounded())) } }
            }
            if !b.gap.isEmpty { Text(b.gap).font(F.small).foregroundStyle(P.ink2) }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(P.butterSoft))
        .padding(.top, 10)
    }
}

struct NumberFigure: View {
    var label: String
    var value: Int
    var unit: String
    var onSet: (Double) -> Void
    @State private var text = ""
    @FocusState private var focused: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label).font(F.tiny).foregroundStyle(P.ink2)
            HStack(spacing: 4) {
                TextField("", text: $text).font(F.bodyBold.monospacedDigit()).multilineTextAlignment(.trailing).keyboardType(.decimalPad)
                    .focused($focused).frame(width: 64, height: 32).padding(.horizontal, 6)
                    .background(RoundedRectangle(cornerRadius: 8).fill(P.surface)).overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(P.line2))
                    .onSubmit(commit)
                Text(unit).font(F.bodyBold).foregroundStyle(P.ink)
            }
        }
        .onAppear { text = "\(value)" }
        .onChange(of: value) { _, v in if !focused { text = "\(v)" } }
        .onChange(of: focused) { _, f in if !f { commit() } }
    }

    private func commit() {
        if let v = Double(text.replacingOccurrences(of: ",", with: ".")), v > 0, Int(v) != value { onSet(v) }
    }
}

struct NutritionPanel: View {
    var n: NutritionView
    var scale: Double
    @State private var whole = "serving"

    var body: some View {
        let per = n.each != nil && whole == "serving"
        let rows = per ? n.each! : n.total
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Nutrition").font(F.heading).foregroundStyle(P.ink)
                Spacer()
                if n.each != nil {
                    Segmented(options: [("serving", "Per serving"), ("whole", scale == 1 ? "Whole" : "All of it")], selection: $whole).frame(maxWidth: 230)
                }
            }
            VStack(alignment: .leading, spacing: 6) {
                if let kcal = rows.first(where: { $0.key == "kcal" }) {
                    HStack(alignment: .lastTextBaseline, spacing: 8) {
                        Text("\(n.approx ? "≈ " : "")\(kcal.value)").font(F.sans(32, .bold)).foregroundStyle(P.ink)
                        Text(per ? "calories a serving" : "calories").font(F.small).foregroundStyle(P.ink2)
                    }
                }
                ForEach(rows.dropFirst(), id: \.key) { x in
                    let sub = ["satfat", "sugar", "fiber"].contains(x.key)
                    HStack {
                        Text(x.label).font(F.small).foregroundStyle(sub ? P.ink2 : P.ink).padding(.leading, sub ? 14 : 0)
                        Spacer()
                        Text("\(x.value) \(x.unit)").font(F.label.monospacedDigit()).foregroundStyle(P.ink)
                    }
                }
            }
            .padding(16)
            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line))
            Text(n.note).font(F.tiny).foregroundStyle(P.ink3)
        }
    }
}
