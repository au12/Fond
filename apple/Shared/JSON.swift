import Foundation

/// Any JSON value. Recipes are kept as the JSON the server sent, so saving one sends back whatever
/// this app doesn't know about (the cook's corrections, roles in the baker's formula, fields a newer
/// server adds) untouched.
enum JSON: Codable, Equatable, Hashable {
    case null
    case bool(Bool)
    case number(Double)
    case string(String)
    case array([JSON])
    case object([String: JSON])

    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null }
        else if let b = try? c.decode(Bool.self) { self = .bool(b) }
        else if let n = try? c.decode(Double.self) { self = .number(n) }
        else if let s = try? c.decode(String.self) { self = .string(s) }
        else if let a = try? c.decode([JSON].self) { self = .array(a) }
        else if let o = try? c.decode([String: JSON].self) { self = .object(o) }
        else { throw DecodingError.dataCorruptedError(in: c, debugDescription: "Not JSON") }
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self {
        case .null: try c.encodeNil()
        case .bool(let b): try c.encode(b)
        case .number(let n):
            // Whole numbers go out as integers: the server reads ids and minutes as int64.
            if n.rounded() == n && abs(n) < 9e15 { try c.encode(Int64(n)) } else { try c.encode(n) }
        case .string(let s): try c.encode(s)
        case .array(let a): try c.encode(a)
        case .object(let o): try c.encode(o)
        }
    }

    subscript(key: String) -> JSON? {
        if case .object(let o) = self { return o[key] }
        return nil
    }

    var string: String? { if case .string(let s) = self { return s }; return nil }
    var double: Double? {
        switch self {
        case .number(let n): return n
        case .string(let s): return Double(s)
        default: return nil
        }
    }
    var int: Int { Int(double ?? 0) }
    var int64: Int64 { Int64(double ?? 0) }
    var bool: Bool { if case .bool(let b) = self { return b }; return false }
    var array: [JSON] { if case .array(let a) = self { return a }; return [] }
    var object: [String: JSON]? { if case .object(let o) = self { return o }; return nil }

    static func from(_ data: Data) -> JSON? { try? JSONDecoder().decode(JSON.self, from: data) }
    var data: Data { (try? JSONEncoder().encode(self)) ?? Data("null".utf8) }
    var text: String { String(decoding: data, as: UTF8.self) }

    /// Decodes this value into a Codable type.
    func decode<T: Decodable>(_ type: T.Type) throws -> T { try JSONDecoder().decode(T.self, from: data) }

    static func encode<T: Encodable>(_ value: T) -> JSON { (try? JSONDecoder().decode(JSON.self, from: JSONEncoder().encode(value))) ?? .null }
}

extension JSON: ExpressibleByStringLiteral, ExpressibleByBooleanLiteral, ExpressibleByIntegerLiteral, ExpressibleByFloatLiteral, ExpressibleByDictionaryLiteral, ExpressibleByArrayLiteral {
    init(stringLiteral v: String) { self = .string(v) }
    init(booleanLiteral v: Bool) { self = .bool(v) }
    init(integerLiteral v: Int) { self = .number(Double(v)) }
    init(floatLiteral v: Double) { self = .number(v) }
    init(dictionaryLiteral elements: (String, JSON)...) { self = .object(Dictionary(elements, uniquingKeysWith: { $1 })) }
    init(arrayLiteral elements: JSON...) { self = .array(elements) }
}

extension JSON {
    init(_ v: String) { self = .string(v) }
    init(_ v: Bool) { self = .bool(v) }
    init(_ v: Int) { self = .number(Double(v)) }
    init(_ v: Int64) { self = .number(Double(v)) }
    init(_ v: Double) { self = .number(v) }
}
