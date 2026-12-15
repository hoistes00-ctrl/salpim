import Foundation
import Photos

/// 사진·녹화 저장: 웹 화면이 조각(base64)으로 나눠 넘기면 임시 파일에 모았다가
/// 사진·영상은 사진 앱에, 그 밖의 파일(또는 사진 앱 권한이 없을 때)은 파일 앱 › 나의 iPhone › 살핌에 둔다.
final class Saver {
    private struct Job { let url: URL; let handle: FileHandle; let name: String; let mime: String }
    private var jobs: [String: Job] = [:]

    func begin(id: String, name: String, mime: String) {
        guard !id.isEmpty else { return }
        let safe = Saver.safeName(name)
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + "-" + safe)
        FileManager.default.createFile(atPath: url.path, contents: nil)
        guard let h = try? FileHandle(forWritingTo: url) else { return }
        jobs[id] = Job(url: url, handle: h, name: safe, mime: mime)
    }

    func chunk(id: String, b64: String) {
        guard let job = jobs[id], let data = Data(base64Encoded: b64) else { return }
        job.handle.write(data)
    }

    func end(id: String, done: @escaping (Bool, String) -> Void) {
        guard let job = jobs.removeValue(forKey: id) else { done(false, ""); return }
        try? job.handle.close()
        let lower = job.name.lowercased()
        let isPhoto = job.mime.hasPrefix("image/")
        let isVideo = job.mime == "video/mp4" || job.mime == "video/quicktime" || lower.hasSuffix(".mp4") || lower.hasSuffix(".mov")
        guard isPhoto || isVideo else { toFiles(job, done); return }

        PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
            guard status == .authorized || status == .limited else {
                DispatchQueue.main.async { self.toFiles(job, done) }
                return
            }
            PHPhotoLibrary.shared().performChanges({
                let req = PHAssetCreationRequest.forAsset()
                let opt = PHAssetResourceCreationOptions()
                opt.originalFilename = job.name
                req.addResource(with: isPhoto ? .photo : .video, fileURL: job.url, options: opt)
            }) { ok, _ in
                DispatchQueue.main.async {
                    if ok { try? FileManager.default.removeItem(at: job.url); done(true, "사진 앱") }
                    else { self.toFiles(job, done) }
                }
            }
        }
    }

    private func toFiles(_ job: Job, _ done: (Bool, String) -> Void) {
        do {
            let docs = try FileManager.default.url(for: .documentDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
            let dir = docs.appendingPathComponent("살핌", isDirectory: true)
            try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            var dest = dir.appendingPathComponent(job.name)
            var n = 1
            while FileManager.default.fileExists(atPath: dest.path) {
                let base = (job.name as NSString).deletingPathExtension, ext = (job.name as NSString).pathExtension
                dest = dir.appendingPathComponent("\(base) (\(n))" + (ext.isEmpty ? "" : ".\(ext)"))
                n += 1
            }
            try FileManager.default.moveItem(at: job.url, to: dest)
            done(true, "파일 앱 › 나의 iPhone › 살핌")
        } catch {
            try? FileManager.default.removeItem(at: job.url)
            done(false, "")
        }
    }

    static func safeName(_ s: String) -> String {
        let bad = CharacterSet(charactersIn: "/\\:?*\"<>|\n\r\t")
        let cleaned = s.components(separatedBy: bad).joined(separator: "_").trimmingCharacters(in: .whitespaces)
        return cleaned.isEmpty ? "salpim" : String(cleaned.prefix(120))
    }
}
