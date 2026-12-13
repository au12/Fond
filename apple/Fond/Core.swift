import Foundation
import JavaScriptCore

/// Fond's ingredient maths, from the web app's own code (mobile/core, bundled as core.js), run in
/// JavaScriptCore. A JSContext mustn't be used from two threads at once, so every call goes through
/// one serial queue; a call takes a few milliseconds, so the screens never wait on it noticeably.
final class Core {
    private let queue = DispatchQueue(label: "com.au12.fond.core", qos: .userInitiated)
    private var context: JSContext?
    private var fond: JSValue?
    private let source: () -> String?

    init(source: @escaping () -> String? = { Bundle.main.url(forResource: "core", withExtension: "js").flatMap { try? String(contentsOf: $0, encoding: .utf8) } }) {
        self.source = source
    }

    private func load() -> JSValue? {
        if let fond { return fond }
        guard let js = source(), let ctx = JSContext() else { return nil }
        ctx.exceptionHandler = { _, e in Log.write("core: \(e?.toString() ?? "?")") }
        ctx.evaluateScript(js, withSourceURL: URL(string: "core.js"))
        context = ctx
        fond = ctx.objectForKeyedSubscript("FondCore")
        return fond
    }

    /// Calls a core function with JSON text in and out, on the core's own queue.
    func callNow(_ name: String, _ input: String) -> String {
        queue.sync {
            guard let f = load(), let out = f.invokeMethod("call", withArguments: [name, input]), out.isString else { return #"{"error":"The shared core isn't loaded"}"# }
            return out.toString()
        }
    }

    func call(_ name: String, _ input: JSON) async throws -> JSON {
        let text = input.text
        let out: String = await withCheckedContinuation { cont in
            queue.async {
                let result: String
                if let f = self.load(), let v = f.invokeMethod("call", withArguments: [name, text]), v.isString { result = v.toString() }
                else { result = #"{"error":"The shared core isn't loaded"}"# }
                cont.resume(returning: result)
            }
        }
        guard let json = JSON.from(Data(out.utf8)) else { throw APIError(status: -1, message: "The shared core answered with something unreadable") }
        if let e = json["error"]?.string { throw APIError(status: -1, message: "Core \(name): \(e)") }
        return json
    }

    func typed<T: Decodable>(_ name: String, _ input: JSON, as type: T.Type) async throws -> T {
        try await call(name, input).decode(T.self)
    }

    /// Loads the engine early so the first recipe opens without the start-up cost.
    func warm() { queue.async { _ = self.load() } }
}

/// A debug log you can switch on in Settings and send back as one file.
enum Log {
    static var on: Bool { UserDefaults.standard.bool(forKey: "debugLog") }
    static var url: URL { FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("fond-log.txt") }

    static func write(_ line: String) {
        guard on else { return }
        let stamp = ISO8601DateFormatter().string(from: Date())
        let text = "\(stamp) \(line)\n"
        if let h = try? FileHandle(forWritingTo: url) {
            h.seekToEndOfFile()
            h.write(Data(text.utf8))
            try? h.close()
        } else {
            try? Data(text.utf8).write(to: url)
        }
    }

    static func clear() { try? FileManager.default.removeItem(at: url) }
}
