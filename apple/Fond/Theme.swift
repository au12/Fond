import SwiftUI
import UIKit

extension Color {
    /// A colour with a light and a dark value, following the system appearance (or the reader's theme).
    init(light: UInt32, dark: UInt32) {
        self.init(UIColor { t in UIColor(hex: t.userInterfaceStyle == .dark ? dark : light) })
    }

    init(hex: UInt32) { self.init(UIColor(hex: hex)) }
}

extension UIColor {
    convenience init(hex: UInt32) {
        self.init(red: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255, blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
    }
}

/// The web app's palette (web/src/app.css), light and dark.
enum Palette {
    static let paper = Color(light: 0xF7F8F3, dark: 0x111714)
    static let surface = Color(light: 0xFFFFFF, dark: 0x19211C)
    static let sunk = Color(light: 0xEEF0E8, dark: 0x0D1210)
    static let ink = Color(light: 0x1B241F, dark: 0xE9EDE5)
    static let ink2 = Color(light: 0x536058, dark: 0xAAB5AC)
    static let ink3 = Color(light: 0x87918A, dark: 0x78847B)
    static let line = Color(light: 0xDFE3DA, dark: 0x2A352F)
    static let line2 = Color(light: 0xC9CFC4, dark: 0x3A4740)
    static let bay = Color(light: 0x2C4A3A, dark: 0xA5CDB1)
    static let onBay = Color(light: 0xF4F7F1, dark: 0x10201A)
    static let wash = Color(light: 0xE7EEE6, dark: 0x1F2C25)
    static let butter = Color(light: 0xF2D264, dark: 0xE6C555)
    static let butterSoft = Color(light: 0xFBF2CB, dark: 0x3A3418)
    static let tomato = Color(light: 0xCF4530, dark: 0xEF7A66)
    static let tomatoSoft = Color(light: 0xFBE6E1, dark: 0x3B1E19)
}

typealias P = Palette

/// Vollkorn for titles and recipe text, Figtree for everything else, as on the web. Sizes follow
/// Dynamic Type.
enum Fonts {
    static func serif(_ size: CGFloat, _ weight: Font.Weight = .regular, italic: Bool = false, relativeTo style: Font.TextStyle = .body) -> Font {
        let name: String
        switch (weight == .semibold || weight == .bold, italic) {
        case (true, true): name = "VollkornItalic-SemiBoldItalic"
        case (true, false): name = "VollkornRoman-SemiBold"
        case (false, true): name = "VollkornItalic-Italic"
        case (false, false): name = "VollkornRoman-Regular"
        }
        return .custom(name, size: size, relativeTo: style)
    }

    static func sans(_ size: CGFloat, _ weight: Font.Weight = .regular, relativeTo style: Font.TextStyle = .body) -> Font {
        let name: String
        switch weight {
        case .bold, .heavy, .black: name = "Figtree-Bold"
        case .semibold: name = "Figtree-SemiBold"
        case .medium: name = "Figtree-Medium"
        default: name = "Figtree-Regular"
        }
        return .custom(name, size: size, relativeTo: style)
    }

    static let display = serif(32, .semibold, relativeTo: .largeTitle)
    static let title = serif(24, .semibold, relativeTo: .title)
    static let heading = serif(19, .semibold, relativeTo: .title3)
    static let section = serif(17, .semibold, italic: true, relativeTo: .headline)
    static let lead = serif(17, relativeTo: .body)
    static let reading = serif(18, relativeTo: .body)
    static let body = sans(16, relativeTo: .body)
    static let bodyBold = sans(16, .semibold, relativeTo: .body)
    static let small = sans(14, relativeTo: .subheadline)
    static let label = sans(13, .semibold, relativeTo: .footnote)
    static let tiny = sans(12, .medium, relativeTo: .caption)
}

typealias F = Fonts

/// UIKit chrome (navigation and tab bars) in the same colours and type: solid, no glass.
enum Chrome {
    static func apply() {
        let nav = UINavigationBarAppearance()
        nav.configureWithOpaqueBackground()
        nav.backgroundColor = UIColor(P.paper)
        nav.shadowColor = .clear
        nav.titleTextAttributes = [.foregroundColor: UIColor(P.ink), .font: UIFont(name: "Figtree-SemiBold", size: 17) ?? .systemFont(ofSize: 17, weight: .semibold)]
        nav.largeTitleTextAttributes = [.foregroundColor: UIColor(P.ink), .font: UIFont(name: "VollkornRoman-SemiBold", size: 34) ?? .systemFont(ofSize: 34, weight: .bold)]
        UINavigationBar.appearance().standardAppearance = nav
        UINavigationBar.appearance().scrollEdgeAppearance = nav
        UINavigationBar.appearance().compactAppearance = nav
        UINavigationBar.appearance().tintColor = UIColor(P.bay)

        let tab = UITabBarAppearance()
        tab.configureWithOpaqueBackground()
        tab.backgroundColor = UIColor(P.surface)
        tab.shadowColor = UIColor(P.line)
        let item = UITabBarItemAppearance()
        let font = UIFont(name: "Figtree-Medium", size: 11) ?? .systemFont(ofSize: 11, weight: .medium)
        item.normal.iconColor = UIColor(P.ink3)
        item.normal.titleTextAttributes = [.foregroundColor: UIColor(P.ink3), .font: font]
        item.selected.iconColor = UIColor(P.bay)
        item.selected.titleTextAttributes = [.foregroundColor: UIColor(P.bay), .font: font]
        tab.stackedLayoutAppearance = item
        tab.inlineLayoutAppearance = item
        tab.compactInlineLayoutAppearance = item
        UITabBar.appearance().standardAppearance = tab
        UITabBar.appearance().scrollEdgeAppearance = tab
        UISegmentedControl.appearance().selectedSegmentTintColor = UIColor(P.surface)
    }
}
