import XCTest
@testable import Fond

/// The shared core (core.js) running in JavaScriptCore, as the app runs it, decoding into the app's types.
final class CoreTests: XCTestCase {
    private let core = Core()
    private let prefs: JSON = ["system": "original", "weigh": false, "fractions": true, "temp": "original", "flour": "spoon", "nutrition": true]
    private let bread: JSON = [
        "id": 1, "title": "Country loaf", "tags": ["bread"], "servings": 2, "yield": "2 loaves", "prepMin": 20, "cookMin": 45, "totalMin": 65,
        "ingredients": [["text": "Dough", "h": true], ["text": "4 cups all-purpose flour"], ["text": "1 1/2 cups water"], ["text": "2 teaspoons fine sea salt"], ["text": "1 teaspoon instant yeast"]],
        "steps": [["text": "Mix the flour, water, salt and yeast."], ["text": "Bake at 450°F for 40 minutes."]],
    ]

    func testReadsAndWeighsARecipe() async throws {
        let v = try await core.typed("recipe", ["recipe": bread, "prefs": prefs, "system": "metric", "weigh": true, "scale": 2], as: RecipeView.self)
        XCTAssertEqual(v.ingredients[1].measure, "960 g")
        XCTAssertEqual(v.yieldText, "4 loaves")
        XCTAssertNotNil(v.baker)
        XCTAssertEqual(v.ingredients[1].pct, "100%")
        XCTAssertTrue(v.steps[1].tokens.contains { $0.t == "timer" && $0.seconds == 2400 })
    }

    func testSwapsSaltedButterAndTakesOutItsSalt() async throws {
        let cookies: JSON = [
            "id": 2, "title": "Cookies", "tags": [], "servings": 18, "yield": "", "prepMin": 0, "cookMin": 0, "totalMin": 0,
            "ingredients": [["text": "1 tsp salt"], ["text": "1 cup unsalted butter"], ["text": "1 cup buttermilk"]],
            "steps": [["text": "Stir in the buttermilk."]],
        ]
        let swaps: JSON = ["1 cup unsalted butter": "salted", "1 cup buttermilk": "soured-milk"]
        let v = try await core.typed("recipe", ["recipe": cookies, "prefs": prefs, "swaps": swaps], as: RecipeView.self)
        XCTAssertEqual(v.swapped.map(\.summary), ["Salted butter for unsalted", "Milk and lemon juice for buttermilk"])
        XCTAssertEqual(v.ingredients[0].measure, "⅜ tsp")
        XCTAssertTrue(v.ingredients[0].why.hasPrefix("Was 1 tsp."))
        XCTAssertEqual(v.ingredients.map(\.i), [0, 1, 2, 1021])
        XCTAssertTrue(v.ingredients[3].added)
        XCTAssertEqual(v.steps[0].uses, [2, 1021])
    }

    func testAddsUpTheShoppingList() async throws {
        let items: JSON = [
            ["id": 1, "text": "1 cup all-purpose flour", "checked": false, "recipeTitle": "A", "group": ""],
            ["id": 2, "text": "200 g all-purpose flour", "checked": false, "recipeTitle": "B", "group": ""],
        ]
        let s = try await core.typed("shopping", ["items": items, "prefs": prefs], as: ShopView.self)
        XCTAssertEqual(s.aisles.first?.lines.first?.amount, "320 g")
    }

    func testIdsGoOutAsIntegers() {
        XCTAssertEqual(JSON.object(["id": JSON(Int64(12)), "servings": JSON(2.5)]).text.contains("\"id\":12"), true)
    }

    func testIsQuickEnough() async throws {
        _ = try await core.call("recipe", ["recipe": bread, "prefs": prefs])
        let start = Date()
        for i in 0..<20 { _ = try await core.call("recipe", ["recipe": bread, "prefs": prefs, "scale": JSON(Double(i + 1))]) }
        let ms = Date().timeIntervalSince(start) * 1000 / 20
        print("recipe() takes \(String(format: "%.1f", ms)) ms in JavaScriptCore")
        XCTAssertLessThan(ms, 250)
    }
}
