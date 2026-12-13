import SwiftUI

struct SignInView: View {
    @Environment(Store.self) private var store
    @State private var step = 0
    @State private var server = ""
    @State private var username = ""
    @State private var password = ""
    @State private var code = ""
    @State private var ticket = ""
    @State private var busy = false
    @State private var error = ""
    @FocusState private var focus: Int?

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                Image("Mark").resizable().scaledToFit().frame(width: 64, height: 64)
                    .frame(width: 88, height: 88).background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(P.bay))
                    .padding(.top, 60)
                Text("Fond").font(F.display).foregroundStyle(P.ink)
                Group {
                    switch step {
                    case 0:
                        Text("Your recipes, from your own Fond server.").font(F.lead).foregroundStyle(P.ink2).multilineTextAlignment(.center)
                        field("Server address", text: $server, placeholder: "https://fond.example.com", tag: 0)
                            .keyboardType(.URL).textContentType(.URL).submitLabel(.go).onSubmit(connect)
                        Button("Continue", action: connect).buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(server.trimmingCharacters(in: .whitespaces).isEmpty || busy)
                    case 1:
                        Text(server.replacingOccurrences(of: "https://", with: "").replacingOccurrences(of: "http://", with: "")).font(F.small).foregroundStyle(P.ink2)
                        field("Username", text: $username, placeholder: "", tag: 1).textContentType(.username).submitLabel(.next).onSubmit { focus = 2 }
                        secure
                        Button("Sign in", action: signIn).buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(username.isEmpty || password.isEmpty || busy)
                        Button("Use another server") { step = 0; error = "" }.buttonStyle(QuietButtonStyle())
                    default:
                        Text("Enter the 6-digit code from your authenticator app, or a recovery code.").font(F.body).foregroundStyle(P.ink2).multilineTextAlignment(.center)
                        field("Code", text: $code, placeholder: "123 456", tag: 3).keyboardType(.numberPad).textContentType(.oneTimeCode)
                        Button("Sign in", action: sendCode).buttonStyle(PrimaryButtonStyle(busy: busy)).disabled(code.isEmpty || busy)
                        Button("Back") { step = 1; code = ""; error = "" }.buttonStyle(QuietButtonStyle())
                    }
                }
                .transition(.opacity)
                if !error.isEmpty {
                    Text(error).font(F.small).foregroundStyle(P.tomato).multilineTextAlignment(.center).padding(.top, 4)
                }
            }
            .frame(maxWidth: 420)
            .padding(28)
            .frame(maxWidth: .infinity)
            .animation(.easeOut(duration: 0.2), value: step)
        }
        .background(P.paper.ignoresSafeArea())
        .scrollDismissesKeyboard(.interactively)
        .onAppear {
            server = store.session.server
            username = store.session.username
            if !server.isEmpty { step = 1 }
        }
    }

    private func field(_ label: String, text: Binding<String>, placeholder: String, tag: Int) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(F.label).foregroundStyle(P.ink2)
            TextField(placeholder, text: text).font(F.body).textInputAutocapitalization(.never).autocorrectionDisabled()
                .focused($focus, equals: tag)
                .padding(.horizontal, 14).frame(height: 48)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface))
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
        }
    }

    private var secure: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Password").font(F.label).foregroundStyle(P.ink2)
            SecureField("", text: $password).font(F.body).textContentType(.password).focused($focus, equals: 2).submitLabel(.go).onSubmit(signIn)
                .padding(.horizontal, 14).frame(height: 48)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(P.surface))
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(P.line2))
        }
    }

    private func run(_ block: @escaping () async throws -> Void) {
        guard !busy else { return }
        busy = true
        error = ""
        Task {
            do { try await block() } catch { self.error = error.localizedDescription }
            busy = false
        }
    }

    private func connect() {
        run {
            server = try await store.api.probe(server)
            store.api.session.server = server
            withAnimation { step = 1 }
            focus = 1
        }
    }

    private func signIn() {
        run {
            store.api.session.server = server
            store.api.session.token = ""
            let out = try await store.api.call("POST", "/auth/login", ["username": JSON(username.trimmingCharacters(in: .whitespaces)), "password": JSON(password), "app": JSON(API.deviceName)])
            if out["twoFactor"]?.bool == true {
                ticket = out["ticket"]?.string ?? ""
                withAnimation { step = 2 }
                focus = 3
            } else {
                try await store.didSignIn(server: server, me: out)
            }
        }
    }

    private func sendCode() {
        run {
            let out = try await store.api.call("POST", "/auth/code", ["ticket": JSON(ticket), "code": JSON(code.trimmingCharacters(in: .whitespaces)), "app": JSON(API.deviceName)])
            try await store.didSignIn(server: server, me: out)
        }
    }
}
