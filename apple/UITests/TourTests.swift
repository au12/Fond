import XCTest

/// A tour of the app against a real Fond server with the demo recipes (scripts/seed_demo.py), run by
/// CI on a simulator: sign in, the library, a recipe (as written, then metric and weighed), cook mode,
/// the shopping list, the plan, the cookbooks and settings. Each stop is kept as a screenshot.
///
/// The server comes from FOND_SERVER (CI sets TEST_RUNNER_FOND_SERVER), else localhost:8080.
final class TourTests: XCTestCase {
    private let server = (ProcessInfo.processInfo.environment["FOND_SERVER"] ?? "http://localhost:8080")
    private var app: XCUIApplication!
    private var platform: String { UIDevice.current.userInterfaceIdiom == .pad ? "ipad" : "iphone" }

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launch()
    }

    func testTour() throws {
        // Notification permission, asked the first time a timer starts.
        addUIInterruptionMonitor(withDescription: "Notifications") { alert in
            if alert.buttons["Allow"].exists { alert.buttons["Allow"].tap(); return true }
            return false
        }
        let address = app.textFields["https://fond.example.com"]
        if address.waitForExistence(timeout: 8) {
            shot("0-sign-in")
            address.tap()
            address.typeText(server)
            app.buttons["Continue"].tap()
            let user = app.textFields.element(boundBy: 0)
            XCTAssertTrue(user.waitForExistence(timeout: 20))
            user.tap()
            user.typeText("adam")
            let pass = app.secureTextFields.element(boundBy: 0)
            pass.tap()
            pass.typeText("demo-password")
            app.buttons["Sign in"].tap()
        }
        XCTAssertTrue(app.staticTexts["Country Sourdough Loaf"].waitForExistence(timeout: 60))
        sleep(3)
        shot("1-library")

        app.staticTexts["Butter Chicken"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Ingredients"].waitForExistence(timeout: 20))
        sleep(2)
        shot("2-recipe")
        element("Metric").tap()
        element("Weigh").tap()
        sleep(1)
        app.swipeUp()
        sleep(1)
        shot("3-recipe-metric")

        app.swipeDown()
        app.swipeDown()
        element("Start cooking").tap()
        XCTAssertTrue(app.staticTexts["You’ll need"].waitForExistence(timeout: 10))
        shot("4-cook-ready")
        element("Start").tap()
        XCTAssertTrue(app.staticTexts["Step 1"].waitForExistence(timeout: 10))
        sleep(1)
        shot("5-cook-step")
        element("Close").tap()
        sleep(1)
        app.navigationBars.buttons.element(boundBy: 0).tap()

        app.tabBars.buttons["List"].tap()
        XCTAssertTrue(app.navigationBars["Shopping list"].waitForExistence(timeout: 10))
        sleep(2)
        shot("6-shopping")
        app.tabBars.buttons["Plan"].tap()
        XCTAssertTrue(app.navigationBars["Meal plan"].waitForExistence(timeout: 10))
        shot("7-plan")
        app.tabBars.buttons["Cookbooks"].tap()
        XCTAssertTrue(app.navigationBars["Cookbooks"].waitForExistence(timeout: 10))
        sleep(4)
        shot("8-cookbooks")
        app.tabBars.buttons["Recipes"].tap()
        element("Settings").tap()
        XCTAssertTrue(app.staticTexts["MEASUREMENTS"].waitForExistence(timeout: 10))
        shot("9-settings")
    }

    /// Any element with this label or identifier: a SwiftUI control can show up as a button, a text or other.
    private func element(_ label: String) -> XCUIElement {
        let e = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@ OR identifier == %@", label, label)).firstMatch
        XCTAssertTrue(e.waitForExistence(timeout: 10), "No \(label) on screen")
        return e
    }

    private func shot(_ name: String) {
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = "\(platform)-\(name)"
        a.lifetime = .keepAlways
        add(a)
    }
}
