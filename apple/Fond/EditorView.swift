import PhotosUI
import SwiftUI
import UIKit

/// One editable line, with an id that stays put while lines move around.
struct EditLine: Identifiable, Equatable {
    let id = UUID()
    var text: String
    var h: Bool
}

/// The recipe editor. Ingredients and steps are lists you type into like a list in a document: Return
/// starts the next line, deleting all of a line's text and pressing Delete again removes it, pasting
/// several lines splits them, the handles drag lines to a new place, and "H" makes a section heading.
struct EditorView: View {
    let id: Int64
    var draft: Recipe?
    @Environment(Store.self) private var store
    @Environment(Nav.self) private var nav
    @Environment(\.dismiss) private var dismiss
    @State private var base: Recipe?
    @State private var loaded: Recipe?
    @State private var title = ""
    @State private var summary = ""
    @State private var yields = ""
    @State private var servings = ""
    @State private var prep = ""
    @State private var cookMin = ""
    @State private var total = ""
    @State private var notes = ""
    @State private var source = ""
    @State private var tags: [String] = []
    @State private var tagDraft = ""
    @State private var ingredients: [EditLine] = []
    @State private var steps: [EditLine] = []
    @State private var photo: PhotosPickerItem?
    @State private var photoData: Data?
    @State private var versionNote = ""
    @State private var busy = false
    @State private var confirmLeave = false
    @FocusState private var focus: UUID?

    private func lines(_ l: [EditLine]) -> [Line] { l.map { Line(text: $0.text.trimmingCharacters(in: .whitespaces), h: $0.h) }.filter { !$0.text.isEmpty } }
    private var linesChanged: Bool { guard let r = loaded else { return false }; return lines(ingredients) != r.ingredients || lines(steps) != r.steps }
    private func fmt(_ v: Double) -> String { v.rounded() == v ? String(Int(v)) : String(v) }
    private var changed: Bool {
        guard let r = loaded else { return false }
        return linesChanged || title != r.title || summary != r.description || yields != r.yields || notes != r.notes || source != r.sourceURL || tags != r.tags || photoData != nil
            || servings != (r.servings > 0 ? fmt(r.servings) : "") || prep != (r.prepMin > 0 ? "\(r.prepMin)" : "") || cookMin != (r.cookMin > 0 ? "\(r.cookMin)" : "") || total != (r.totalMin > 0 ? "\(r.totalMin)" : "")
    }

    var body: some View {
        List {
            Section {
                PhotosPicker(selection: $photo, matching: .images) {
                    ZStack(alignment: .bottomTrailing) {
                        Color.clear.aspectRatio(16 / 9, contentMode: .fit).overlay {
                            if let photoData, let img = UIImage(data: photoData) { Image(uiImage: img).resizable().scaledToFill() }
                            else if let b = base, !b.image.isEmpty { RemoteImage(url: imageURL(store, b.image, thumb: false)) }
                            else { P.sunk }
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        Label(photoData != nil || !(base?.image.isEmpty ?? true) ? "Change photo" : "Add a photo", systemImage: "photo.badge.plus")
                            .font(F.label).foregroundStyle(P.bay).padding(.horizontal, 12).padding(.vertical, 7).background(Capsule().fill(P.surface.opacity(0.92))).padding(10)
                    }
                }
                .buttonStyle(.plain)
                TextField("Title", text: $title, axis: .vertical).font(F.title).textInputAutocapitalization(.words)
                TextField("A line or two about it", text: $summary, axis: .vertical).font(F.lead).foregroundStyle(P.ink2)
                HStack(spacing: 10) {
                    small("Serves", $servings, .decimalPad)
                    small("Makes", $yields, .default)
                }
                HStack(spacing: 10) {
                    small("Prep min", $prep, .numberPad)
                    small("Cook min", $cookMin, .numberPad)
                    small("Total min", $total, .numberPad)
                }
            }
            .listRowSeparator(.hidden).listRowBackground(P.paper)

            lineSection("Ingredients", hint: "One per line. Return starts the next; H makes a heading.", lines: $ingredients, numbered: false, placeholder: "2 cups flour")
            lineSection("Method", hint: "One step per line.", lines: $steps, numbered: true, placeholder: "Describe this step")

            Section {
                Flow(spacing: 6, lineSpacing: 6) {
                    ForEach(tags, id: \.self) { t in
                        Button { tags.removeAll { $0 == t } } label: {
                            HStack(spacing: 4) { Text(t).font(F.label); Image(systemName: "xmark").font(.system(size: 10, weight: .bold)).foregroundStyle(P.ink3) }
                                .foregroundStyle(P.ink).padding(.horizontal, 12).padding(.vertical, 6).background(Capsule().fill(P.wash))
                        }
                        .buttonStyle(.plain)
                    }
                }
                TextField("Add a tag: dinner, vegetarian…", text: $tagDraft).font(F.body).submitLabel(.done)
                    .onSubmit(addTag)
                    .onChange(of: tagDraft) { _, v in if v.hasSuffix(",") { addTag() } }
            } header: { header("Tags", nil) }
            .listRowSeparator(.hidden).listRowBackground(P.paper)

            Section {
                TextField("Tips, swaps, what you’d change", text: $notes, axis: .vertical).font(F.body).lineLimit(3...12)
                TextField("Source link", text: $source).font(F.body).keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled()
            } header: { header("Notes", nil) }
            .listRowBackground(P.paper)

            if id > 0 && linesChanged {
                Section {
                    TextField("Less sugar, longer bake…", text: $versionNote).font(F.body)
                } header: { header("What changed?", "Kept with this version in the recipe’s history. Optional.") }
                .listRowBackground(P.paper)
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(P.paper)
        .environment(\.editMode, .constant(.active))
        .navigationTitle(id > 0 ? "Edit recipe" : "New recipe")
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(true)
        .interactiveDismissDisabled(changed)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancel") { if changed { confirmLeave = true } else { close() } } }
            ToolbarItem(placement: .confirmationAction) {
                Button(busy ? "Saving…" : "Save") { save() }.fontWeight(.semibold).disabled(busy || (!changed && id > 0))
            }
        }
        .confirmationDialog("Discard your changes?", isPresented: $confirmLeave, titleVisibility: .visible) {
            Button("Discard", role: .destructive) { close() }
            Button("Keep editing", role: .cancel) {}
        }
        .task {
            guard loaded == nil else { return }
            base = id > 0 ? store.cachedRecipe(id) : (draft ?? Recipe.blank())
            if id > 0, let r = try? await store.recipe(id) { base = r }
            if let b = base { fill(b) }
        }
        .onChange(of: photo) { _, item in
            Task { if let d = try? await item?.loadTransferable(type: Data.self) { photoData = UIImage(data: d)?.jpegData(compressionQuality: 0.88) ?? d } }
        }
    }

    private func header(_ title: String, _ hint: String?) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(F.title).foregroundStyle(P.ink)
            if let hint { Text(hint).font(F.tiny).foregroundStyle(P.ink3) }
        }
        .textCase(nil).padding(.top, 14)
    }

    private func small(_ label: String, _ text: Binding<String>, _ kb: UIKeyboardType) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label).font(F.tiny).foregroundStyle(P.ink2)
            TextField("", text: text).font(F.body).keyboardType(kb).padding(.horizontal, 10).frame(height: 40)
                .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(P.surface)).overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).strokeBorder(P.line2))
        }
    }

    private func lineSection(_ title: String, hint: String, lines: Binding<[EditLine]>, numbered: Bool, placeholder: String) -> some View {
        Section {
            ForEach(lines) { $line in
                let n = numberFor(line, in: lines.wrappedValue)
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    if !line.h {
                        Text(numbered ? "\(n)." : "•").font(numbered ? F.bodyBold : F.body).foregroundStyle(P.ink3).frame(width: numbered ? 24 : 12, alignment: .leading)
                    }
                    TextField(line.h ? "Section heading" : placeholder, text: $line.text, axis: .vertical)
                        .font(line.h ? F.section : (numbered ? F.reading : F.body))
                        .foregroundStyle(line.h ? P.ink2 : P.ink)
                        .focused($focus, equals: line.id)
                        .onChange(of: line.text) { _, v in split(v, line: line.id, in: lines) }
                        .onKeyPress(.delete) {
                            guard line.text.isEmpty, lines.wrappedValue.count > 1, let i = lines.wrappedValue.firstIndex(where: { $0.id == line.id }) else { return .ignored }
                            lines.wrappedValue.remove(at: i)
                            focus = lines.wrappedValue[max(0, i - 1)].id
                            return .handled
                        }
                    if focus == line.id {
                        Button { line.h.toggle() } label: {
                            Image(systemName: "textformat").font(.system(size: 13, weight: .semibold)).foregroundStyle(line.h ? P.onBay : P.ink2)
                                .frame(width: 30, height: 30).background(Circle().fill(line.h ? P.bay : P.sunk))
                        }
                        .buttonStyle(.plain).accessibilityLabel("Heading")
                    }
                }
                .listRowBackground(P.paper)
            }
            .onMove { lines.wrappedValue.move(fromOffsets: $0, toOffset: $1) }
            .onDelete { lines.wrappedValue.remove(atOffsets: $0) }
            Button {
                let l = EditLine(text: "", h: false)
                lines.wrappedValue.append(l)
                focus = l.id
            } label: { Label(numbered ? "Add a step" : "Add an ingredient", systemImage: "plus") }
                .buttonStyle(QuietButtonStyle()).listRowBackground(P.paper)
        } header: { header(title, hint) }
    }

    private func numberFor(_ line: EditLine, in all: [EditLine]) -> Int {
        var n = 0
        for l in all {
            if !l.h { n += 1 }
            if l.id == line.id { return n }
        }
        return n
    }

    /// Return (or a paste of several lines) splits a line into lines.
    private func split(_ v: String, line id: UUID, in lines: Binding<[EditLine]>) {
        guard v.contains("\n"), let i = lines.wrappedValue.firstIndex(where: { $0.id == id }) else { return }
        var parts = v.components(separatedBy: "\n")
        let first = parts.removeFirst()
        lines.wrappedValue[i].text = first
        let rest = parts.count > 1 ? parts.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty } : parts.map { $0.trimmingCharacters(in: .whitespaces) }
        let new = (rest.isEmpty ? [""] : rest).map { EditLine(text: $0, h: false) }
        lines.wrappedValue.insert(contentsOf: new, at: i + 1)
        focus = new.last?.id
    }

    private func addTag() {
        let t = tagDraft.trimmingCharacters(in: CharacterSet(charactersIn: ", ")).trimmingCharacters(in: .whitespaces)
        if !t.isEmpty && !tags.contains(where: { $0.caseInsensitiveCompare(t) == .orderedSame }) { tags.append(t) }
        tagDraft = ""
    }

    private func fill(_ r: Recipe) {
        title = r.title; summary = r.description; yields = r.yields
        servings = r.servings > 0 ? fmt(r.servings) : ""
        prep = r.prepMin > 0 ? "\(r.prepMin)" : ""; cookMin = r.cookMin > 0 ? "\(r.cookMin)" : ""; total = r.totalMin > 0 ? "\(r.totalMin)" : ""
        notes = r.notes; source = r.sourceURL; tags = r.tags
        ingredients = r.ingredients.map { EditLine(text: $0.text, h: $0.h) }
        steps = r.steps.map { EditLine(text: $0.text, h: $0.h) }
        if ingredients.isEmpty { ingredients = [EditLine(text: "", h: false)] }
        if steps.isEmpty { steps = [EditLine(text: "", h: false)] }
        loaded = r
    }

    private func close() {
        if id > 0 { dismiss() } else { nav.newRecipe = nil; dismiss() }
    }

    private func num(_ s: String) -> Double? { Double(s.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: ".")) }

    private func save() {
        guard let b = base else { return }
        if title.trimmingCharacters(in: .whitespaces).isEmpty { store.say("Give the recipe a title"); return }
        addTag()
        busy = true
        let changedLines = linesChanged
        var changes: [String: JSON?] = [
            "title": JSON(title.trimmingCharacters(in: .whitespaces)), "description": JSON(summary.trimmingCharacters(in: .whitespacesAndNewlines)),
            "yield": JSON(yields.trimmingCharacters(in: .whitespaces)), "servings": JSON(num(servings) ?? 0),
            "prepMin": JSON(Int(num(prep) ?? 0)), "cookMin": JSON(Int(num(cookMin) ?? 0)), "totalMin": JSON(Int(num(total) ?? 0)),
            "notes": JSON(notes.trimmingCharacters(in: .whitespacesAndNewlines)), "sourceUrl": JSON(source.trimmingCharacters(in: .whitespaces)),
            "tags": .array(tags.map { JSON($0) }),
            "ingredients": .array(lines(ingredients).map(\.json)), "steps": .array(lines(steps).map(\.json)),
        ]
        // Present but empty removes a note left over from an earlier save.
        changes.updateValue(changedLines && !versionNote.isEmpty ? JSON(versionNote.trimmingCharacters(in: .whitespaces)) : nil, forKey: "versionNote")
        let next = b.with(changes)
        let data = photoData
        Task {
            defer { busy = false }
            do {
                var saved = try await store.save(next)
                if let data {
                    _ = try await store.api.upload("/recipes/\(saved.id)/image", data: data)
                    saved = try await store.recipe(saved.id)
                    try? await store.loadCards()
                }
                if id > 0 {
                    dismiss()
                    store.say("Saved" + (changedLines ? " as version \(saved.version)" : ""))
                } else {
                    nav.newRecipe = nil
                    dismiss()
                    nav.open(saved.id)
                    store.say("Recipe saved")
                }
            } catch {
                store.oops(error)
            }
        }
    }
}
