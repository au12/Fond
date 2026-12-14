import Foundation

/// One line of a recipe's ingredients or steps. `h` marks a heading ("For the frosting").
struct Line: Codable, Equatable, Hashable {
    var text: String
    var h: Bool = false

    init(text: String, h: Bool = false) {
        self.text = text
        self.h = h
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        text = try c.decodeIfPresent(String.self, forKey: .text) ?? ""
        h = try c.decodeIfPresent(Bool.self, forKey: .h) ?? false
    }

    var json: JSON { h ? ["text": JSON(text), "h": true] : ["text": JSON(text)] }
}

/// A recipe, kept as the JSON the server sent; saving sends the same object back with only the edited
/// fields changed.
struct Recipe: Equatable, Identifiable {
    var raw: [String: JSON]

    init(_ raw: [String: JSON]) { self.raw = raw }

    static func blank() -> Recipe { Recipe(["title": "", "ingredients": [], "steps": [], "tags": []]) }

    private func s(_ k: String) -> String { raw[k]?.string ?? "" }
    var id: Int64 { raw["id"]?.int64 ?? 0 }
    var slug: String { s("slug") }
    var title: String { s("title") }
    var description: String { s("description") }
    var image: String { s("image") }
    var imageColor: String { s("imageColor") }
    var sourceURL: String { s("sourceUrl") }
    var sourceName: String { s("sourceName") }
    var author: String { s("author") }
    var yields: String { s("yield") }
    var servings: Double { raw["servings"]?.double ?? 0 }
    var prepMin: Int { raw["prepMin"]?.int ?? 0 }
    var cookMin: Int { raw["cookMin"]?.int ?? 0 }
    var totalMin: Int { raw["totalMin"]?.int ?? 0 }
    var ingredients: [Line] { lines("ingredients") }
    var steps: [Line] { lines("steps") }
    var notes: String { s("notes") }
    var tags: [String] { raw["tags"]?.array.compactMap { $0.string } ?? [] }
    var rating: Double { raw["rating"]?.double ?? 0 }
    var favorite: Bool { raw["favorite"]?.bool ?? false }
    var cookedCount: Int { raw["cookedCount"]?.int ?? 0 }
    var lastCooked: Int64 { raw["lastCooked"]?.int64 ?? 0 }
    var shareToken: String { s("shareToken") }
    var cookbooks: [Int64] { raw["cookbooks"]?.array.map { $0.int64 } ?? [] }
    var version: Int { raw["version"]?.int ?? 0 }
    var createdAt: Int64 { raw["createdAt"]?.int64 ?? 0 }
    var updatedAt: Int64 { raw["updatedAt"]?.int64 ?? 0 }
    var extra: [String: JSON] { raw["extra"]?.object ?? [:] }
    var baker: Bool { extra["baker"]?.bool ?? false }

    private func lines(_ k: String) -> [Line] {
        (raw[k]?.array ?? []).compactMap { e in e.object.map { Line(text: $0["text"]?.string ?? "", h: $0["h"]?.bool ?? false) } }
    }

    var json: JSON { .object(raw) }

    func with(_ changes: [String: JSON?]) -> Recipe {
        var r = raw
        for (k, v) in changes { r[k] = v }
        return Recipe(r)
    }

    func withExtra(_ changes: [String: JSON]) -> Recipe {
        var e = extra
        for (k, v) in changes { e[k] = v }
        return with(["extra": .object(e)])
    }
}

/// The compact recipe shape the library grid uses.
struct Card: Codable, Identifiable, Equatable, Hashable {
    var id: Int64
    var slug: String = ""
    var title: String = ""
    var image: String = ""
    var color: String = ""
    var tags: [String] = []
    var total: Int = 0
    var fav: Bool = false
    var rating: Double = 0
    var cooked: Int = 0
    var lastCooked: Int64 = 0
    var source: String = ""
    var created: Int64 = 0
    var updated: Int64 = 0

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(Int64.self, forKey: .id)
        slug = try c.decodeIfPresent(String.self, forKey: .slug) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        image = try c.decodeIfPresent(String.self, forKey: .image) ?? ""
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? ""
        tags = try c.decodeIfPresent([String].self, forKey: .tags) ?? []
        total = try c.decodeIfPresent(Int.self, forKey: .total) ?? 0
        fav = try c.decodeIfPresent(Bool.self, forKey: .fav) ?? false
        rating = try c.decodeIfPresent(Double.self, forKey: .rating) ?? 0
        cooked = try c.decodeIfPresent(Int.self, forKey: .cooked) ?? 0
        lastCooked = try c.decodeIfPresent(Int64.self, forKey: .lastCooked) ?? 0
        source = try c.decodeIfPresent(String.self, forKey: .source) ?? ""
        created = try c.decodeIfPresent(Int64.self, forKey: .created) ?? 0
        updated = try c.decodeIfPresent(Int64.self, forKey: .updated) ?? 0
    }
}

struct CookbookEntry: Codable, Equatable, Hashable {
    var recipeId: Int64
    var chapter: String
}

struct Cookbook: Codable, Identifiable, Equatable, Hashable {
    var id: Int64
    var title: String
    var subtitle: String
    var description: String
    var color: String
    var chapters: [String]
    var leather: Int64
    var count: Int
    var entries: [CookbookEntry]?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(Int64.self, forKey: .id)
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        subtitle = try c.decodeIfPresent(String.self, forKey: .subtitle) ?? ""
        description = try c.decodeIfPresent(String.self, forKey: .description) ?? ""
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "bay"
        chapters = try c.decodeIfPresent([String].self, forKey: .chapters) ?? []
        leather = try c.decodeIfPresent(Int64.self, forKey: .leather) ?? 0
        count = try c.decodeIfPresent(Int.self, forKey: .count) ?? 0
        entries = try c.decodeIfPresent([CookbookEntry].self, forKey: .entries)
    }
}

struct ShopItem: Codable, Identifiable, Equatable, Hashable {
    var id: Int64
    var text: String
    var checked: Bool
    var recipeId: Int64?
    var recipeTitle: String
    var group: String
    var planId: Int64?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(Int64.self, forKey: .id)
        text = try c.decodeIfPresent(String.self, forKey: .text) ?? ""
        checked = try c.decodeIfPresent(Bool.self, forKey: .checked) ?? false
        recipeId = try c.decodeIfPresent(Int64.self, forKey: .recipeId)
        recipeTitle = try c.decodeIfPresent(String.self, forKey: .recipeTitle) ?? ""
        group = try c.decodeIfPresent(String.self, forKey: .group) ?? ""
        planId = try c.decodeIfPresent(Int64.self, forKey: .planId)
    }
}

struct PlanEntry: Codable, Identifiable, Equatable, Hashable {
    var id: Int64
    var day: String
    var meal: String
    var recipeId: Int64?
    var text: String
    var servings: Double
    var position: Int
    var shopped: Double
    var onList: Int

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(Int64.self, forKey: .id)
        day = try c.decodeIfPresent(String.self, forKey: .day) ?? ""
        meal = try c.decodeIfPresent(String.self, forKey: .meal) ?? "dinner"
        recipeId = try c.decodeIfPresent(Int64.self, forKey: .recipeId)
        text = try c.decodeIfPresent(String.self, forKey: .text) ?? ""
        servings = try c.decodeIfPresent(Double.self, forKey: .servings) ?? 0
        position = try c.decodeIfPresent(Int.self, forKey: .position) ?? 0
        shopped = try c.decodeIfPresent(Double.self, forKey: .shopped) ?? -1
        onList = try c.decodeIfPresent(Int.self, forKey: .onList) ?? 0
    }
}

struct Version: Codable, Identifiable, Equatable {
    var version: Int
    var note: String
    var user: String
    var at: Int64
    var ingredients: [Line]
    var steps: [Line]
    var id: Int { version }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        version = try c.decode(Int.self, forKey: .version)
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
        user = try c.decodeIfPresent(String.self, forKey: .user) ?? ""
        at = try c.decodeIfPresent(Int64.self, forKey: .at) ?? 0
        ingredients = try c.decodeIfPresent([Line].self, forKey: .ingredients) ?? []
        steps = try c.decodeIfPresent([Line].self, forKey: .steps) ?? []
    }

    enum CodingKeys: String, CodingKey { case version, note, user, at, ingredients, steps }
}

/// The reader's settings, kept as the server's JSON (the web app keeps print settings and one-time notes
/// in there too). Changing one sends the whole object back with just that key changed.
struct Prefs: Equatable {
    var raw: [String: JSON] = [:]

    var system: String { raw["system"]?.string ?? "original" }
    var weigh: Bool { raw["weigh"].map { $0.bool } ?? false }
    var fractions: Bool { raw["fractions"].map { $0.bool } ?? true }
    var temp: String { raw["temp"]?.string ?? "original" }
    var theme: String { raw["theme"]?.string ?? "auto" }
    var awake: Bool { raw["awake"].map { $0.bool } ?? true }
    var baker: Bool { raw["baker"].map { $0.bool } ?? true }
    var flour: String { raw["flour"]?.string ?? "spoon" }
    var nutrition: Bool { raw["nutrition"].map { $0.bool } ?? true }

    /// What the shared core needs to know.
    var core: JSON {
        ["system": JSON(system), "weigh": JSON(weigh), "fractions": JSON(fractions), "temp": JSON(temp), "flour": JSON(flour), "nutrition": JSON(nutrition)]
    }
}

struct Me: Equatable {
    var raw: JSON
    var user: [String: JSON] { raw["user"]?.object ?? [:] }
    var name: String { user["name"]?.string ?? "" }
    var username: String { user["username"]?.string ?? "" }
    var prefs: Prefs { Prefs(raw: user["prefs"]?.object ?? [:]) }
    var serverVersion: String { raw["version"]?.string ?? "" }
    var origin: String { raw["origin"]?.string ?? "" }
    var ai: Bool { raw["features"]?["ai"]?.bool ?? false }
}

// MARK: what the shared core works out

struct Token: Codable, Hashable {
    var t: String
    var v: String
    var seconds: Int
    var shown: String
    var converted: Bool
}

struct IngView: Codable, Hashable, Identifiable {
    var i: Int
    var h: Bool
    var text: String
    var measure: String
    var rest: String
    var also: String
    var converted: Bool
    var tip: String
    var measurable: Bool
    var weighed: Bool
    var grams: Double?
    var gramsText: String
    var basis: String
    var shop: String
    var pct: String?
    var flour: Bool
    var role: String?
    /// Today's swaps: a line to leave out, a line a swap added, a line a swap changed, and why.
    var omit: Bool
    var added: Bool
    var changed: Bool
    var why: String
    var id: Int { i }
}

struct StepView: Codable, Hashable, Identifiable {
    var i: Int
    var h: Bool
    var n: Int
    var text: String
    var tokens: [Token]
    var uses: [Int]
    var section: String
    var id: Int { i }
}

struct Counts: Codable, Hashable {
    var measurable: Int
    var weighed: Int
    var writable: Int
}

struct BakerView: Codable, Hashable {
    var flour: Int
    var total: Int
    var flourBase: Double
    var totalBase: Double
    var figures: [[String]]
    var hasStarter: Bool
    var starter: Int
    var gap: String
}

struct Nutrient: Codable, Hashable {
    var key: String
    var label: String
    var unit: String
    var value: String
}

struct NutritionView: Codable, Hashable {
    var approx: Bool
    var servings: Double
    var each: [Nutrient]?
    var total: [Nutrient]
    var note: String
}

struct RecipeView: Codable, Hashable {
    var scale: Double
    var system: String
    var weigh: Bool
    var ingredients: [IngView]
    var steps: [StepView]
    var stepTotal: Int
    var counts: Counts
    var tinyWeights: Bool
    var servings: Double
    var servingsText: String
    var scaleText: String
    var yieldText: String
    var facts: [[String]]
    var baker: BakerView?
    var nutrition: NutritionView?
    /// The swaps on offer, line by line, and the ones in force today.
    var swaps: [SwapOffer]
    var swapped: [SwapActive]
}

struct SwapOption: Codable, Hashable, Identifiable {
    var id: String
    var label: String
    var summary: String
    var on: Bool
}

struct SwapOffer: Codable, Hashable, Identifiable {
    var line: String
    var options: [SwapOption]
    var id: String { line }
}

struct SwapActive: Codable, Hashable, Identifiable {
    var line: String
    var summary: String
    var id: String { line }
}

struct ShopLine: Codable, Hashable, Identifiable {
    var key: String
    var ids: [Int64]
    var amount: String
    var name: String
    var text: String
    var checked: Bool
    var aisle: String
    var from: [String]
    var manual: Bool
    var count: Int
    var id: String { key }
}

struct Aisle: Codable, Hashable {
    var name: String
    var lines: [ShopLine]
}

struct ShopView: Codable, Hashable {
    var aisles: [Aisle]
    var done: [ShopLine]
    var total: Int
    static let empty = ShopView(aisles: [], done: [], total: 0)
}

struct IconRule: Codable {
    var pattern: String
    var name: String
}
