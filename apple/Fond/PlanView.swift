import SwiftUI

struct PlanView: View {
    @Environment(Store.self) private var store
    @Environment(Nav.self) private var nav
    @State private var start = PlanView.weekStart(Date())
    @State private var entries: [PlanEntry] = []
    @State private var adding: Date?
    @State private var shopping = false

    static func weekStart(_ d: Date) -> Date {
        var cal = Calendar.current
        cal.firstWeekday = Calendar.current.firstWeekday
        return cal.dateInterval(of: .weekOfYear, for: d)?.start ?? Calendar.current.startOfDay(for: d)
    }

    private var days: [Date] { (0..<7).compactMap { Calendar.current.date(byAdding: .day, value: $0, to: start) } }

    var body: some View {
        List {
            Section {
                HStack(spacing: 4) {
                    Button { move(-1) } label: { Image(systemName: "chevron.left").frame(width: 36, height: 36) }.accessibilityLabel("Previous week")
                    Text("\(start.formatted(.dateTime.month(.abbreviated).day())) – \(days.last!.formatted(.dateTime.month(.abbreviated).day()))").font(F.bodyBold).foregroundStyle(P.ink)
                    Button { move(1) } label: { Image(systemName: "chevron.right").frame(width: 36, height: 36) }.accessibilityLabel("Next week")
                    if !days.contains(where: { Calendar.current.isDateInToday($0) }) {
                        Button("This week") { start = PlanView.weekStart(Date()) }.buttonStyle(QuietButtonStyle())
                    }
                    Spacer()
                    if entries.contains(where: { $0.recipeId != nil }) {
                        Button { shopWeek() } label: { Label(shopping ? "Adding…" : "Shop", systemImage: "basket") }.buttonStyle(OutlineButtonStyle()).disabled(shopping)
                    }
                }
                .buttonStyle(.plain).foregroundStyle(P.bay)
                .listRowBackground(P.paper).listRowSeparator(.hidden)
            }
            ForEach(days, id: \.self) { d in
                Section {
                    let mine = entries.filter { $0.day == isoDay(d) }.sorted { (mealIndex($0.meal), $0.position) < (mealIndex($1.meal), $1.position) }
                    if mine.isEmpty {
                        Text("Nothing planned").font(F.small).foregroundStyle(P.ink3).listRowBackground(P.paper).listRowSeparator(.hidden)
                    }
                    ForEach(mine) { e in entryRow(e) }
                } header: {
                    HStack(alignment: .firstTextBaseline) {
                        Text(d.formatted(.dateTime.weekday(.wide))).font(F.heading).foregroundStyle(Calendar.current.isDateInToday(d) ? P.bay : P.ink)
                        Text(d.formatted(.dateTime.month(.abbreviated).day())).font(F.small).foregroundStyle(P.ink3)
                        if Calendar.current.isDateInToday(d) { Text("· Today").font(F.label).foregroundStyle(P.bay) }
                        Spacer()
                        Button { adding = d } label: { Image(systemName: "plus").font(.system(size: 16, weight: .semibold)).foregroundStyle(P.bay).frame(width: 36, height: 30) }
                            .accessibilityLabel("Add to \(d.formatted(.dateTime.weekday(.wide)))")
                    }
                    .textCase(nil)
                }
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(P.paper)
        .navigationTitle("Meal plan")
        .refreshable { await load() }
        .task(id: start) {
            if let cached = store.read("plan-\(isoDay(start))"), let list = try? cached.decode([PlanEntry].self) { entries = list }
            await load()
        }
        .onChange(of: store.planRev) { _, _ in Task { await load() } }
        .sheet(item: Binding(get: { adding.map { DayID(date: $0) } }, set: { adding = $0?.date })) { d in
            PlanSheet(recipeId: nil, title: "", servings: 0, day: d.date) { Task { await load() } }
        }
    }

    struct DayID: Identifiable {
        var date: Date
        var id: Double { date.timeIntervalSince1970 }
    }

    private func entryRow(_ e: PlanEntry) -> some View {
        let card = store.cards.first { $0.id == e.recipeId }
        return Button { if let card { nav.go(.recipe(card.id)) } } label: {
            HStack(spacing: 14) {
                Group {
                    if let card { Color.clear.overlay { Photo(image: card.image, color: card.color, title: card.title, tags: card.tags, iconSize: 22) } }
                    else { P.sunk }
                }
                .frame(width: 52, height: 52).clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    SectionLabel(text: MEALS.first { $0.0 == e.meal }?.1 ?? e.meal)
                    Text(card?.title ?? e.text).font(F.bodyBold).foregroundStyle(P.ink).lineLimit(2)
                    let state = e.recipeId == nil ? "" : (e.onList > 0 && e.shopped >= 0 && e.shopped != e.servings ? "Servings changed since shopping" : e.onList > 0 ? "On the shopping list" : "")
                    let servings = e.servings > 0 ? "\(e.servings.rounded() == e.servings ? String(Int(e.servings)) : String(e.servings)) servings" : ""
                    let meta = [servings, state].filter { !$0.isEmpty }.joined(separator: " · ")
                    if !meta.isEmpty { Text(meta).font(F.tiny).foregroundStyle(P.ink3) }
                }
                Spacer(minLength: 0)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .listRowBackground(P.paper)
        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
            Button(role: .destructive) { remove(e) } label: { Label("Delete", systemImage: "trash") }
        }
    }

    private func mealIndex(_ meal: String) -> Int { MEALS.firstIndex { $0.0 == meal } ?? 9 }

    private func move(_ weeks: Int) {
        if let d = Calendar.current.date(byAdding: .day, value: 7 * weeks, to: start) { start = d }
    }

    private func load() async {
        let from = isoDay(days.first!), to = isoDay(days.last!)
        do {
            let list = try await store.api.call("GET", "/plan?from=\(from)&to=\(to)")
            entries = try list.decode([PlanEntry].self)
            store.write("plan-\(from)", list)
        } catch let e as APIError {
            if !e.offline { store.oops(e) }
        } catch {}
    }

    private func remove(_ e: PlanEntry) {
        entries.removeAll { $0.id == e.id }
        Task {
            do {
                try await store.api.call("DELETE", "/plan/\(e.id)")
                store.say("Taken off the plan", action: "Undo") {
                    try await store.api.call("POST", "/plan", ["day": JSON(e.day), "meal": JSON(e.meal), "servings": JSON(e.servings), "text": JSON(e.text), "recipeId": e.recipeId.map { JSON($0) } ?? .null])
                    await load()
                }
            } catch {
                store.oops(error)
            }
        }
    }

    /// Puts the week's planned recipes on the shopping list, each scaled to the servings planned.
    private func shopWeek() {
        let planned = entries.filter { $0.recipeId != nil }
        guard !planned.isEmpty else { return }
        shopping = true
        Task {
            defer { shopping = false }
            do {
                var recipes: [String: JSON] = [:]
                for id in Set(planned.compactMap(\.recipeId)) {
                    if let r = try? await store.recipe(id) { recipes[String(id)] = r.json }
                }
                let out = try await store.core.call("planItems", ["entries": JSON.encode(planned), "recipes": .object(recipes), "prefs": store.prefs.core])
                let items = out["items"]?.array ?? []
                let replace = out["replace"] ?? .array([])
                var i = 0
                repeat {
                    try await store.api.call("POST", "/shopping", ["items": .array(Array(items.dropFirst(i).prefix(300))), "replace": i == 0 ? replace : .array([])])
                    i += 300
                } while i < items.count
                await load()
                store.say("\(items.count) item\(items.count == 1 ? "" : "s") on your shopping list", action: "View") { nav.tab = .list }
            } catch {
                store.oops(error)
            }
        }
    }
}
