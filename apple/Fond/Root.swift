import SwiftUI

/// Where a tab's stack can go.
enum Route: Hashable {
    case recipe(Int64)
    case cook(Int64, system: String, weigh: Bool)
    case edit(Int64)
    case history(Int64)
    case book(Int64)
    case settings
}

enum Tab: Hashable { case recipes, plan, list, books }

/// Navigation: one stack per tab. A screen pushes with `nav.go(...)`; the editor for a new recipe is a sheet.
@Observable
@MainActor
final class Nav {
    var tab: Tab = .recipes
    var recipes: [Route] = []
    var plan: [Route] = []
    var list: [Route] = []
    var books: [Route] = []
    var newRecipe: Recipe?
    // Cook mode shows its own timers, so the dock steps aside.
    var cooking = false

    func go(_ r: Route) {
        switch tab {
        case .recipes: recipes.append(r)
        case .plan: plan.append(r)
        case .list: list.append(r)
        case .books: books.append(r)
        }
    }

    func back() {
        switch tab {
        case .recipes: _ = recipes.popLast()
        case .plan: _ = plan.popLast()
        case .list: _ = list.popLast()
        case .books: _ = books.popLast()
        }
    }

    /// Replaces the screen on top (a new recipe's editor becomes its page).
    func replace(_ r: Route) {
        back()
        go(r)
    }

    func open(_ id: Int64) {
        tab = .recipes
        recipes = [.recipe(id)]
    }
}

struct Root: View {
    @Environment(Store.self) private var store
    @EnvironmentObject private var delegate: AppDelegate
    @State private var nav = Nav()

    var body: some View {
        Group {
            if store.signedIn {
                tabs
            } else {
                SignInView()
            }
        }
        .environment(nav)
        .overlay(alignment: .bottom) {
            if let t = store.toast {
                ToastView(toast: t).padding(.bottom, store.signedIn ? 64 : 24).transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .onChange(of: delegate.pending) { _, id in
            if id > 0 { nav.open(id); delegate.pending = 0 }
        }
    }

    private var tabs: some View {
        @Bindable var nav = nav
        return TabView(selection: $nav.tab) {
            NavigationStack(path: $nav.recipes) { LibraryView().destinations() }
                .tabItem { Label("Recipes", image: "food-utensils") }.tag(Tab.recipes)
            NavigationStack(path: $nav.plan) { PlanView().destinations() }
                .tabItem { Label("Plan", systemImage: "calendar") }.tag(Tab.plan)
            NavigationStack(path: $nav.list) { ShoppingView().destinations() }
                .tabItem { Label("List", systemImage: "basket") }.tag(Tab.list)
            NavigationStack(path: $nav.books) { BooksView().destinations() }
                .tabItem { Label("Cookbooks", systemImage: "books.vertical") }.tag(Tab.books)
        }
        .overlay(alignment: .bottom) { TimerDock().padding(.bottom, 58) }
        .sheet(item: Binding(get: { nav.newRecipe.map { IdentifiedRecipe(recipe: $0) } }, set: { nav.newRecipe = $0?.recipe })) { item in
            NavigationStack { EditorView(id: 0, draft: item.recipe) }
        }
        .task { await store.refresh() }
    }
}

struct IdentifiedRecipe: Identifiable {
    let id = UUID()
    var recipe: Recipe
}

extension View {
    func destinations() -> some View {
        navigationDestination(for: Route.self) { r in
            switch r {
            case .recipe(let id): RecipeScreen(id: id)
            case .cook(let id, let system, let weigh): CookView(id: id, system: system, weigh: weigh)
            case .edit(let id): EditorView(id: id, draft: nil)
            case .history(let id): HistoryView(id: id)
            case .book(let id): BookView(id: id)
            case .settings: SettingsView()
            }
        }
    }
}

/// Running timers, floating above whatever screen is open (cook mode shows them itself).
struct TimerDock: View {
    @Environment(Timers.self) private var timers
    @Environment(Nav.self) private var nav

    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.5)) { ctx in
            VStack(spacing: 8) {
                ForEach(timers.all.sorted { $0.left(ctx.date) < $1.left(ctx.date) }.prefix(3)) { t in
                    let done = t.done(ctx.date)
                    HStack(spacing: 10) {
                        Image(systemName: "timer").foregroundStyle(P.paper)
                        VStack(alignment: .leading, spacing: 0) {
                            Text(done ? "Done · \(t.label)" : clock(t.left(ctx.date))).font(F.bodyBold.monospacedDigit()).foregroundStyle(P.paper)
                            Text(t.recipeTitle).font(F.tiny).foregroundStyle(P.paper.opacity(0.7)).lineLimit(1)
                        }
                        Spacer(minLength: 8)
                        if !done {
                            Button { timers.toggle(t.id) } label: { Image(systemName: t.running ? "pause.fill" : "play.fill").frame(width: 36, height: 36) }
                                .foregroundStyle(P.paper).accessibilityLabel(t.running ? "Pause" : "Go on")
                        }
                        Button { timers.remove(t.id) } label: { Image(systemName: "xmark").frame(width: 36, height: 36) }
                            .foregroundStyle(P.paper).accessibilityLabel("Stop")
                    }
                    .padding(.leading, 16).padding(.trailing, 6).padding(.vertical, 6)
                    .background(Capsule().fill(done ? P.tomato : P.ink))
                    .shadow(color: .black.opacity(0.2), radius: 8, y: 3)
                    .onTapGesture { nav.open(t.recipeId) }
                    .frame(maxWidth: 420)
                }
            }
            .padding(.horizontal, 16)
        }
        .opacity(timers.all.isEmpty || nav.cooking ? 0 : 1)
        .allowsHitTesting(!timers.all.isEmpty && !nav.cooking)
    }
}
