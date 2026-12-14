import SwiftUI

private enum CookCard: Hashable {
    case ready
    case step(StepView)
    case done
}

/// Cook mode: the recipe one step at a time, in type you can read from across the counter. Each step
/// carries the ingredients it uses and its timers; swipe or tap Next to move on (which ticks the step).
struct CookView: View {
    let id: Int64
    let system: String
    let weigh: Bool
    @Environment(Store.self) private var store
    @Environment(Timers.self) private var timers
    @Environment(Nav.self) private var nav
    @Environment(\.dismiss) private var dismiss
    @State private var recipe: Recipe?
    @State private var view: RecipeView?
    @State private var cook = CookState()
    @State private var page = 0
    @State private var logged = false
    @State private var tick = 0

    private var cards: [CookCard] {
        guard let v = view else { return [] }
        return [.ready] + v.steps.filter { !$0.h && $0.n > 0 }.map { .step($0) } + [.done]
    }

    var body: some View {
        VStack(spacing: 0) {
            if let r = recipe, let v = view, !cards.isEmpty {
                header(r, v)
                TabView(selection: $page) {
                    ForEach(Array(cards.enumerated()), id: \.offset) { i, card in
                        ScrollView { cardView(card, r, v).frame(maxWidth: 640).frame(maxWidth: .infinity).padding(24) }.tag(i)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                .onChange(of: page) { old, new in
                    // Moving past a step counts as doing it.
                    if new > old, case .step(let s) = cards[old], !cook.steps.contains(s.i) { var c = cook; c.steps.insert(s.i); setCook(c) }
                    tick += 1
                }
                HStack(spacing: 12) {
                    Button { withAnimation { page = max(0, page - 1) } } label: { Label("Back", systemImage: "arrow.left").frame(maxWidth: .infinity) }
                        .buttonStyle(OutlineButtonStyle()).disabled(page == 0)
                    if page < cards.count - 1 {
                        Button { withAnimation { page += 1 } } label: { Label(page == 0 ? "Start" : "Next", systemImage: "arrow.right").frame(maxWidth: .infinity) }
                            .buttonStyle(PrimaryButtonStyle())
                    }
                }
                .padding(16)
            } else {
                ProgressView().tint(P.bay).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .background(P.paper.ignoresSafeArea())
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .tabBar)
        .toolbar {
            ToolbarItem(placement: .topBarLeading) { Button { dismiss() } label: { Image(systemName: "xmark") }.accessibilityLabel("Close") }
        }
        .navigationBarTitleDisplayMode(.inline)
        .keepAwake(true)
        .sensoryFeedback(.selection, trigger: tick)
        .onAppear { nav.cooking = true }
        .onDisappear { nav.cooking = false }
        .task {
            cook = CookState.load(id)
            recipe = store.cachedRecipe(id)
            if let r = try? await store.recipe(id) { recipe = r }
            view = await store.view(ViewKey(recipe: recipe, scale: cook.scale, system: system, weigh: weigh, prefs: store.prefs, swaps: cook.swaps))
            // Pick up where you left off: the first step not yet done.
            if let v = view {
                let steps = v.steps.filter { !$0.h && $0.n > 0 }
                if steps.contains(where: { cook.steps.contains($0.i) }) {
                    page = (steps.firstIndex { !cook.steps.contains($0.i) }).map { $0 + 1 } ?? cards.count - 1
                }
            }
        }
        .environment(\.openURL, OpenURLAction { url in
            if url.scheme == "fond-timer", let host = url.host, let step = Int(host), let k = Int(url.lastPathComponent),
               let s = view?.steps.first(where: { $0.i == step }), k < s.tokens.count { timer(s, s.tokens[k]); return .handled }
            return .systemAction
        })
    }

    private func header(_ r: Recipe, _ v: RecipeView) -> some View {
        VStack(spacing: 6) {
            Text(r.title).font(F.label).foregroundStyle(P.ink2).lineLimit(1)
            Group {
                switch cards[min(page, cards.count - 1)] {
                case .ready: Text("Get ready")
                case .step(let s): Text("Step \(s.n) of \(v.stepTotal)")
                case .done: Text("Done")
                }
            }
            .font(F.tiny).foregroundStyle(P.ink3)
            ProgressView(value: Double(page), total: Double(max(cards.count - 1, 1))).tint(P.bay).padding(.horizontal, 20)
            TimelineView(.periodic(from: .now, by: 0.5)) { ctx in
                let others = timers.all.filter { t in
                    if case .step(let s) = cards[min(page, cards.count - 1)], t.recipeId == id, t.step == s.i { return false }
                    return true
                }
                if !others.isEmpty {
                    HStack(spacing: 8) {
                        ForEach(others.prefix(3)) { t in
                            let done = t.done(ctx.date)
                            Button {
                                if done { timers.remove(t.id) }
                                else if t.recipeId == id, let i = cards.firstIndex(where: { if case .step(let s) = $0 { return s.i == t.step }; return false }) { withAnimation { page = i } }
                            } label: {
                                Label(done ? "Done" : clock(t.left(ctx.date)), systemImage: "timer").font(F.label.monospacedDigit())
                                    .foregroundStyle(done ? P.onBay : P.bay).padding(.horizontal, 12).padding(.vertical, 6)
                                    .background(Capsule().fill(done ? P.tomato : P.wash))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.top, 4)
                }
            }
        }
        .padding(.bottom, 4)
    }

    @ViewBuilder private func cardView(_ card: CookCard, _ r: Recipe, _ v: RecipeView) -> some View {
        switch card {
        case .ready:
            VStack(alignment: .leading, spacing: 0) {
                Text("You’ll need").font(F.display).foregroundStyle(P.ink)
                if cook.scale != 1 { Text(v.servingsText).font(F.body).foregroundStyle(P.ink2).padding(.top, 4) }
                ForEach(v.ingredients) { ing in IngredientRow(ing: ing, done: cook.ing.contains(ing.i), baker: false, weigh: false) { toggleIng(ing.i) } }
                    .padding(.top, 4)
            }
        case .step(let s):
            VStack(alignment: .leading, spacing: 0) {
                if !s.section.isEmpty { Text(s.section).font(F.section).foregroundStyle(P.ink2) }
                Text("Step \(s.n)").font(F.heading).foregroundStyle(P.bay).padding(.top, 4)
                TimelineView(.periodic(from: .now, by: 0.5)) { ctx in
                    VStack(alignment: .leading, spacing: 0) {
                        Text(stepText(s, recipeId: id, timers: timers.all, now: ctx.date, size: 25)).font(F.serif(25, relativeTo: .title2)).foregroundStyle(P.ink).lineSpacing(8).padding(.top, 10)
                        let mine = s.tokens.filter { $0.t == "timer" }
                        if !mine.isEmpty {
                            VStack(spacing: 10) { ForEach(mine, id: \.self) { tok in bigTimer(s, tok, ctx.date) } }.padding(.top, 18)
                        }
                    }
                }
                if !s.uses.isEmpty {
                    SectionLabel(text: "For this step").padding(.top, 22)
                    ForEach(s.uses, id: \.self) { i in
                        if let ing = v.ingredients.first(where: { $0.i == i }) {
                            IngredientRow(ing: ing, done: cook.ing.contains(ing.i), baker: false, weigh: false) { toggleIng(ing.i) }
                        }
                    }
                }
            }
        case .done:
            VStack(spacing: 10) {
                Text("Enjoy it!").font(F.serif(40, .semibold, relativeTo: .largeTitle)).foregroundStyle(P.ink).padding(.top, 40)
                Text("Every step done.").font(F.lead).foregroundStyle(P.ink2)
                Button { made() } label: { Label(logged ? "In your cooking log" : "I made this", systemImage: "checkmark").frame(maxWidth: .infinity) }
                    .buttonStyle(PrimaryButtonStyle()).disabled(logged).padding(.top, 20)
                Button { dismiss() } label: { Text("Back to the recipe").frame(maxWidth: .infinity) }.buttonStyle(OutlineButtonStyle())
            }
            .frame(maxWidth: .infinity)
        }
    }

    private func bigTimer(_ s: StepView, _ tok: Token, _ now: Date) -> some View {
        let run = timers.find(id, s.i, tok.v)
        let done = run?.done(now) == true
        let live = run?.running == true && !done
        let fg = done || live ? P.onBay : P.bay
        return Button { timer(s, tok) } label: {
            HStack(spacing: 12) {
                Image(systemName: run == nil ? "timer" : done ? "checkmark" : live ? "pause.fill" : "play.fill").font(.system(size: 22, weight: .semibold))
                VStack(alignment: .leading, spacing: 2) {
                    Text(run == nil ? clock(tok.seconds) : done ? "Time’s up" : clock(run!.left(now))).font(F.sans(30, .bold).monospacedDigit())
                    Text(run == nil ? "Start a timer for \(tok.v)" : done ? "Tap to clear" : live ? "Tap to pause" : "Paused · tap to go on").font(F.small).opacity(0.85)
                }
                Spacer()
                if let run, !done {
                    Button { timers.addMinute(run.id) } label: { Label("1", systemImage: "plus").font(F.label).frame(width: 52, height: 40).background(Circle().fill(P.onBay.opacity(0.15))) }
                        .buttonStyle(.plain).accessibilityLabel("One more minute")
                }
            }
            .foregroundStyle(fg)
            .padding(.horizontal, 18).padding(.vertical, 14)
            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(done ? P.tomato : live ? P.bay : P.wash))
        }
        .buttonStyle(.plain)
    }

    private func setCook(_ s: CookState) {
        cook = s
        s.save(id)
    }

    private func toggleIng(_ i: Int) {
        var s = cook
        if s.ing.contains(i) { s.ing.remove(i) } else { s.ing.insert(i) }
        setCook(s)
        tick += 1
    }

    private func timer(_ s: StepView, _ tok: Token) {
        guard let r = recipe else { return }
        if let t = timers.find(id, s.i, tok.v) {
            if t.done() { timers.remove(t.id) } else { timers.toggle(t.id) }
        } else {
            timers.start(tok.v, recipeId: id, title: r.title, step: s.i, seconds: tok.seconds)
        }
        tick += 1
    }

    private func made() {
        Task {
            do {
                try await store.api.call("POST", "/recipes/\(id)/cooked", ["undo": false])
                logged = true
                store.say("Added to your cooking log")
                try? await store.loadCards()
            } catch {
                store.oops(error)
            }
        }
    }
}
