import Foundation

/// 지출 내역을 앱 안 JSON 파일에 저장한다.
final class EntryStore {

    private let lock = NSLock()

    private var fileURL: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: base, withIntermediateDirectories: true)
        return base.appendingPathComponent("entries.json")
    }

    func load() -> [Entry] {
        lock.lock()
        defer { lock.unlock() }
        return loadUnlocked()
    }

    private func loadUnlocked() -> [Entry] {
        let url = fileURL
        guard let data = try? Data(contentsOf: url) else { return [] }
        return (try? JSONDecoder().decode([Entry].self, from: data)) ?? []
    }

    func append(_ entries: [Entry]) -> [Entry] {
        lock.lock()
        defer { lock.unlock() }
        let all = loadUnlocked() + entries
        saveUnlocked(all)
        return all
    }

    func remove(id: Int) -> [Entry] {
        lock.lock()
        defer { lock.unlock() }
        let rest = loadUnlocked().filter { $0.id != id }
        saveUnlocked(rest)
        return rest
    }

    func replaceAll(_ entries: [Entry]) -> [Entry] {
        lock.lock()
        defer { lock.unlock() }
        saveUnlocked(entries)
        return entries
    }

    func nextId() -> Int {
        lock.lock()
        defer { lock.unlock() }
        return (loadUnlocked().map { $0.id }.max() ?? 0) + 1
    }

    private func saveUnlocked(_ entries: [Entry]) {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted]
        guard let data = try? encoder.encode(entries) else { return }
        try? data.write(to: fileURL, options: .atomic)
    }
}
