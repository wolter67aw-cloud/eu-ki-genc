import SwiftUI
import PhotosUI
import AVFoundation
import AVKit
import PDFKit
import UniformTypeIdentifiers

// MARK: Werbevideo – kurze Clips aus eigenen Fotos, Videos und Dateien, mit KI-Werbetexten

enum PromoFormat: String, CaseIterable, Identifiable {
    case portrait, square, landscape
    var id: String { rawValue }
    var label: String {
        switch self {
        case .portrait: return "9:16"
        case .square: return "1:1"
        case .landscape: return "16:9"
        }
    }
    var title: String {
        switch self {
        case .portrait: return "Hochformat 9:16"
        case .square: return "Quadrat 1:1"
        case .landscape: return "Querformat 16:9"
        }
    }
    var size: CGSize {
        switch self {
        case .portrait: return CGSize(width: 720, height: 1280)
        case .square: return CGSize(width: 720, height: 720)
        case .landscape: return CGSize(width: 1280, height: 720)
        }
    }
}

/// Übergang zwischen zwei Szenen.
enum PromoTransition: String, CaseIterable, Identifiable {
    case fade, slide, zoom, wipe, mix
    var id: String { rawValue }
    var label: String {
        switch self {
        case .fade: return "Überblenden"
        case .slide: return "Schieben"
        case .zoom: return "Zoom"
        case .wipe: return "Wischen"
        case .mix: return "Abwechselnd"
        }
    }
    /// Tatsächlicher Übergang vor Szene i (bei „Abwechselnd“ reihum).
    func at(_ i: Int) -> PromoTransition { self == .mix ? [PromoTransition.slide, .zoom, .wipe, .fade][i % 4] : self }
}

/// Wie Slogan und Einblendungen erscheinen.
enum PromoTextAnim: String, CaseIterable, Identifiable {
    case fade, rise, pop, type
    var id: String { rawValue }
    var label: String {
        switch self {
        case .fade: return "Einblenden"
        case .rise: return "Hochgleiten"
        case .pop: return "Aufpoppen"
        case .type: return "Schreibmaschine"
        }
    }
}

/// Bewegung der Fotos.
enum PromoMotion: String, CaseIterable, Identifiable {
    case gentle, strong, still
    var id: String { rawValue }
    var label: String {
        switch self {
        case .gentle: return "Sanft"
        case .strong: return "Dynamisch"
        case .still: return "Ruhig"
        }
    }
}

/// Hintergrund, wenn ein Bild nicht ins Format passt.
enum PromoBackdrop: String, CaseIterable, Identifiable {
    case blur, gradient, fill
    var id: String { rawValue }
    var label: String {
        switch self {
        case .blur: return "Unscharf"
        case .gradient: return "Farbverlauf"
        case .fill: return "Bild füllen"
        }
    }
}

/// Hintergrund der Einblendungen.
enum PromoTextStyle: String, CaseIterable, Identifiable {
    case dark, color, shadow
    var id: String { rawValue }
    var label: String {
        switch self {
        case .dark: return "Dunkles Band"
        case .color: return "Farbiges Band"
        case .shadow: return "Nur Schatten"
        }
    }
}

/// Plattform-Voreinstellung: Format, empfohlene Höchstlänge, Abstand der Einblendungen vom unteren Rand.
enum PromoPlatform: String, CaseIterable, Identifiable {
    case reels, tiktok, shorts, status, feed, youtube
    var id: String { rawValue }
    var label: String {
        switch self {
        case .reels: return "Instagram Reels"
        case .tiktok: return "TikTok"
        case .shorts: return "YouTube Shorts"
        case .status: return "WhatsApp-Status"
        case .feed: return "Instagram-Beitrag"
        case .youtube: return "YouTube"
        }
    }
    var format: PromoFormat {
        switch self {
        case .feed: return .square
        case .youtube: return .landscape
        default: return .portrait
        }
    }
    var maxSec: Int {
        switch self {
        case .reels, .tiktok: return 30
        case .youtube: return 90
        default: return 60
        }
    }
    var bottomSafe: CGFloat {
        switch self {
        case .reels: return 0.20
        case .tiktok: return 0.22
        case .shorts: return 0.18
        case .status: return 0.10
        case .feed, .youtube: return 0.07
        }
    }
}

/// Gestaltung des Videos (Animation, Hintergrund, Farbe).
struct PromoStyle {
    var transition: PromoTransition = .fade
    var textAnim: PromoTextAnim = .fade
    var motion: PromoMotion = .gentle
    var backdrop: PromoBackdrop = .blur
    var textStyle: PromoTextStyle = .dark
    var colorIndex = 0
    /// Abstand der Einblendungen vom unteren Rand (Anteil der Höhe); nil = Standard je Format.
    var bottomSafe: CGFloat?
}

struct PromoScene: Identifiable {
    enum Kind {
        /// Foto oder PDF-Seite (fit = vollständig zeigen, z. B. bei PDF-Seiten)
        case image(UIImage, fit: Bool)
        case clip(URL, duration: Double)
    }
    let id = UUID()
    var kind: Kind
    var label: String
    var caption = ""
    var thumb: UIImage?
    /// Eigene Länge dieser Szene in Sekunden (von der KI-Regie gewählt); 0 = Standard.
    var seconds: Double = 0
}

struct PromoDoc: Identifiable {
    let id = UUID()
    var name: String
    var text: String
}

struct PromoEndCard {
    var name: String
    var cta: String
    var contact: String
    var colorIndex: Int
}

enum PromoRenderer {
    static let fps: Int32 = 30
    static let fade = 0.5
    static let endDuration = 3.0
    static let maxScenes = 20

    /// Farben der Abschluss-Karte (Name, oben, unten).
    static let colors: [(String, UIColor, UIColor)] = [
        ("Nachtblau", UIColor(red: 0.02, green: 0.06, blue: 0.23, alpha: 1), UIColor(red: 0.23, green: 0.48, blue: 0.95, alpha: 1)),
        ("Violett", UIColor(red: 0.08, green: 0.04, blue: 0.24, alpha: 1), UIColor(red: 0.55, green: 0.36, blue: 0.96, alpha: 1)),
        ("Rot", UIColor(red: 0.29, green: 0.04, blue: 0.04, alpha: 1), UIColor(red: 0.90, green: 0.22, blue: 0.21, alpha: 1)),
        ("Grün", UIColor(red: 0.02, green: 0.16, blue: 0.10, alpha: 1), UIColor(red: 0.18, green: 0.62, blue: 0.36, alpha: 1)),
        ("Gold", UIColor(red: 0.17, green: 0.11, blue: 0.0, alpha: 1), UIColor(red: 0.83, green: 0.63, blue: 0.09, alpha: 1)),
        ("Schwarz", UIColor.black, UIColor(white: 0.23, alpha: 1)),
        ("Türkis", UIColor(red: 0.01, green: 0.16, blue: 0.18, alpha: 1), UIColor(red: 0.08, green: 0.72, blue: 0.65, alpha: 1)),
        ("Orange", UIColor(red: 0.23, green: 0.08, blue: 0.01, alpha: 1), UIColor(red: 0.98, green: 0.45, blue: 0.09, alpha: 1)),
        ("Pink", UIColor(red: 0.23, green: 0.02, blue: 0.14, alpha: 1), UIColor(red: 0.93, green: 0.28, blue: 0.60, alpha: 1)),
    ]

    static func easeInOut(_ t: CGFloat) -> CGFloat {
        let x = min(1, max(0, t))
        return x < 0.5 ? 4 * x * x * x : 1 - pow(-2 * x + 2, 3) / 2
    }

    static func duration(_ s: PromoScene, photo: Double, clip: Double) -> Double {
        switch s.kind {
        case .image: return s.seconds > 0 ? min(8, max(1, s.seconds)) : photo
        case .clip(_, let d):
            if s.seconds > 0 { return max(1, min(10, min(s.seconds, d > 0 ? d : s.seconds))) }
            return max(1, min(clip, d > 0 ? d : clip))
        }
    }

    static func total(scenes: [PromoScene], photo: Double, clip: Double, endCard: Bool) -> Double {
        var d = scenes.map { duration($0, photo: photo, clip: clip) }
        if endCard { d.append(endDuration) }
        guard !d.isEmpty else { return 0 }
        return d.reduce(0, +) - fade * Double(d.count - 1)
    }

    private enum Part {
        case scene(PromoScene, Double, Int)
        case end(PromoEndCard)
        var duration: Double {
            switch self {
            case .scene(_, let d, _): return d
            case .end: return PromoRenderer.endDuration
            }
        }
    }

    /// Rendert das Werbevideo Bild für Bild (H.264, ohne Ton).
    static func render(format: PromoFormat, scenes: [PromoScene], photo: Double, clip: Double, slogan: String,
                       endCard: PromoEndCard?, style: PromoStyle = PromoStyle(), progress: @escaping (Double) -> Void) async throws -> URL {
        let size = format.size
        let w = Int(size.width), h = Int(size.height)
        var parts: [Part] = scenes.enumerated().map { .scene($1, duration($1, photo: photo, clip: clip), $0) }
        if let endCard { parts.append(.end(endCard)) }
        guard !parts.isEmpty else { throw APIError(code: 0, message: "Keine Bilder oder Clips gewählt.") }
        var starts: [Double] = []
        var t = 0.0
        for (i, p) in parts.enumerated() {
            starts.append(t)
            t += p.duration - (i < parts.count - 1 ? fade : 0)
        }
        let totalFrames = max(1, Int(t * Double(fps)))

        let url = FileManager.default.temporaryDirectory.appendingPathComponent("KI-GenC-Werbevideo-\(Int(Date().timeIntervalSince1970)).mp4")
        try? FileManager.default.removeItem(at: url)
        let writer = try AVAssetWriter(outputURL: url, fileType: .mp4)
        let input = AVAssetWriterInput(mediaType: .video, outputSettings: [
            AVVideoCodecKey: AVVideoCodecType.h264, AVVideoWidthKey: w, AVVideoHeightKey: h,
            AVVideoCompressionPropertiesKey: [AVVideoAverageBitRateKey: w == h ? 4_000_000 : 6_000_000],
        ])
        input.expectsMediaDataInRealTime = false
        let adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: input, sourcePixelBufferAttributes: [
            kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
            kCVPixelBufferWidthKey as String: w, kCVPixelBufferHeightKey as String: h,
        ])
        writer.add(input)
        guard writer.startWriting() else { throw writer.error ?? APIError(code: 0, message: "Video konnte nicht erstellt werden.") }
        writer.startSession(atSourceTime: .zero)

        var stills: [Int: CGImage] = [:]
        var clips: [Int: ClipReader] = [:]
        let text = TextPainter(size: size, style: style)

        func drawPart(_ ctx: CGContext, _ i: Int, local: Double, alpha: CGFloat, textAlpha: CGFloat) async {
            switch parts[i] {
            case .scene(let scene, let d, let index):
                switch scene.kind {
                case .image(let img, let fit):
                    if stills[i] == nil { stills[i] = prepareStill(img, size: size, fit: fit, backdrop: style.backdrop, colorIndex: style.colorIndex) }
                    if let cg = stills[i] {
                        let p = CGFloat(min(1, max(0, local / d)))
                        let zoomIn = index % 2 == 0
                        let fx = [0.5, 0.3, 0.7, 0.5][index % 4], fy = [0.4, 0.5, 0.5, 0.6][index % 4]
                        var s: CGFloat = 1
                        var cx = size.width * fx, pan: CGFloat = 0
                        let cy = size.height * fy
                        switch style.motion {
                        case .still: break
                        case .gentle: s = zoomIn ? 1 + 0.10 * p : 1.10 - 0.10 * p
                        case .strong:
                            // Immer mind. 12 % vergrößert → genug Rand für die Kamerafahrt (±4 %)
                            s = zoomIn ? 1.12 + 0.12 * p : 1.24 - 0.12 * p
                            cx = size.width * 0.5
                            pan = (p - 0.5) * 0.08 * size.width * (index % 4 < 2 ? 1 : -1)
                        }
                        ctx.saveGState()
                        ctx.setAlpha(alpha)
                        ctx.translateBy(x: cx + pan, y: cy)
                        ctx.scaleBy(x: s, y: s)
                        ctx.translateBy(x: -cx, y: -cy)
                        UIImage(cgImage: cg).draw(in: CGRect(origin: .zero, size: size))
                        ctx.restoreGState()
                    }
                case .clip(let url, let dur):
                    if clips[i] == nil { clips[i] = ClipReader(url: url, maxSide: max(size.width, size.height)) }
                    let at = dur > 0 ? min(local, max(0, dur - 0.05)) : local
                    if let cg = await clips[i]?.frame(at: at) {
                        let iw = CGFloat(cg.width), ih = CGFloat(cg.height)
                        let sc = max(size.width / iw, size.height / ih)
                        let dw = iw * sc, dh = ih * sc
                        ctx.saveGState()
                        ctx.setAlpha(alpha)
                        UIImage(cgImage: cg).draw(in: CGRect(x: (size.width - dw) / 2, y: (size.height - dh) / 2, width: dw, height: dh))
                        ctx.restoreGState()
                    }
                }
                if index == 0, !slogan.trimmingCharacters(in: .whitespaces).isEmpty {
                    text.slogan(slogan.trimmingCharacters(in: .whitespacesAndNewlines), alpha: textAlpha, local: local)
                }
                let cap = scene.caption.trimmingCharacters(in: .whitespacesAndNewlines)
                if !cap.isEmpty { text.caption(cap, alpha: textAlpha, local: local) }
            case .end(let card):
                drawEnd(ctx, card: card, size: size, local: local, alpha: alpha)
            }
        }

        for f in 0..<totalFrames {
            try Task.checkCancellation()
            let tSec = Double(f) / Double(fps)
            var i = 0
            while i < parts.count - 1 && starts[i + 1] <= tSec { i += 1 }
            // Nicht mehr benötigte Abschnitte freigeben
            for k in 0..<max(0, i - 1) { stills[k] = nil; clips[k] = nil }

            while !input.isReadyForMoreMediaData { try await Task.sleep(nanoseconds: 3_000_000) }
            guard let pool = adaptor.pixelBufferPool else { throw writer.error ?? APIError(code: 0, message: "Video-Puffer nicht verfügbar.") }
            var pbOut: CVPixelBuffer?
            CVPixelBufferPoolCreatePixelBuffer(nil, pool, &pbOut)
            guard let pb = pbOut else { continue }
            CVPixelBufferLockBaseAddress(pb, [])
            guard let ctx = CGContext(data: CVPixelBufferGetBaseAddress(pb), width: w, height: h, bitsPerComponent: 8,
                                      bytesPerRow: CVPixelBufferGetBytesPerRow(pb), space: CGColorSpaceCreateDeviceRGB(),
                                      bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue) else {
                CVPixelBufferUnlockBaseAddress(pb, [])
                continue
            }
            // UIKit-Koordinaten (Ursprung oben links)
            ctx.translateBy(x: 0, y: CGFloat(h))
            ctx.scaleBy(x: 1, y: -1)
            UIGraphicsPushContext(ctx)
            ctx.setFillColor(UIColor.black.cgColor)
            ctx.fill(CGRect(origin: .zero, size: size))
            if i > 0 && tSec < starts[i] + fade {
                let p = CGFloat((tSec - starts[i]) / fade)
                let e = easeInOut(p)
                let prev = tSec - starts[i - 1], cur = tSec - starts[i]
                let W = size.width, H = size.height
                switch style.transition.at(i) {
                case .slide:
                    ctx.saveGState(); ctx.translateBy(x: -e * W, y: 0)
                    await drawPart(ctx, i - 1, local: prev, alpha: 1, textAlpha: 1)
                    ctx.restoreGState()
                    ctx.saveGState(); ctx.translateBy(x: (1 - e) * W, y: 0)
                    await drawPart(ctx, i, local: cur, alpha: 1, textAlpha: 1)
                    ctx.restoreGState()
                case .zoom:
                    // Alte Szene zoomt heran, neue kommt aus der Nähe zurück auf normale Größe
                    let s1 = 1 + 0.25 * e, s2 = 1.25 - 0.25 * e
                    ctx.saveGState(); ctx.translateBy(x: W / 2, y: H / 2); ctx.scaleBy(x: s1, y: s1); ctx.translateBy(x: -W / 2, y: -H / 2)
                    await drawPart(ctx, i - 1, local: prev, alpha: 1, textAlpha: 1 - p)
                    ctx.restoreGState()
                    ctx.saveGState(); ctx.translateBy(x: W / 2, y: H / 2); ctx.scaleBy(x: s2, y: s2); ctx.translateBy(x: -W / 2, y: -H / 2)
                    await drawPart(ctx, i, local: cur, alpha: e, textAlpha: e)
                    ctx.restoreGState()
                case .wipe:
                    await drawPart(ctx, i - 1, local: prev, alpha: 1, textAlpha: 1)
                    let x = e * W
                    ctx.saveGState(); ctx.clip(to: CGRect(x: 0, y: 0, width: x, height: H))
                    await drawPart(ctx, i, local: cur, alpha: 1, textAlpha: 1)
                    ctx.restoreGState()
                    if p < 1 { ctx.setFillColor(UIColor.white.cgColor); ctx.fill(CGRect(x: x - 2, y: 0, width: 4, height: H)) }
                default:
                    await drawPart(ctx, i - 1, local: prev, alpha: 1, textAlpha: 1 - p)
                    await drawPart(ctx, i, local: cur, alpha: p, textAlpha: p)
                }
            } else {
                if i > 0 { stills[i - 1] = nil; clips[i - 1] = nil }
                await drawPart(ctx, i, local: tSec - starts[i], alpha: 1, textAlpha: 1)
            }
            UIGraphicsPopContext()
            CVPixelBufferUnlockBaseAddress(pb, [])
            adaptor.append(pb, withPresentationTime: CMTime(value: Int64(f), timescale: fps))
            if f % 6 == 0 || f == totalFrames - 1 { progress(Double(f + 1) / Double(totalFrames)) }
        }
        input.markAsFinished()
        await writer.finishWriting()
        guard writer.status == .completed else { throw writer.error ?? APIError(code: 0, message: "Video konnte nicht erstellt werden.") }
        return url
    }

    /// Liest Einzelbilder eines Videoclips (ohne Ton).
    private final class ClipReader {
        let gen: AVAssetImageGenerator
        var last: CGImage?
        var lastTime = -1.0
        init(url: URL, maxSide: CGFloat) {
            gen = AVAssetImageGenerator(asset: AVURLAsset(url: url))
            gen.appliesPreferredTrackTransform = true
            gen.maximumSize = CGSize(width: maxSide, height: maxSide)
            let tol = CMTime(value: 1, timescale: 60)
            gen.requestedTimeToleranceBefore = tol
            gen.requestedTimeToleranceAfter = tol
        }
        func frame(at seconds: Double) async -> CGImage? {
            if abs(seconds - lastTime) < 0.001 { return last }
            if let (cg, _) = try? await gen.image(at: CMTime(seconds: seconds, preferredTimescale: 600)) { last = cg }
            lastTime = seconds
            return last
        }
    }

    /// Bild auf Videogröße: füllend – bei stark abweichendem Format (oder PDF) vollständig auf unscharfem Hintergrund.
    static func prepareStill(_ image: UIImage, size: CGSize, fit: Bool, backdrop: PromoBackdrop = .blur, colorIndex: Int = 0) -> CGImage? {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let isz = image.size
        guard isz.width > 0, isz.height > 0 else { return nil }
        let srcRatio = isz.width / isz.height, dstRatio = size.width / size.height
        let mismatch = max(srcRatio / dstRatio, dstRatio / srcRatio)
        let cover = max(size.width / isz.width, size.height / isz.height)
        func rect(_ s: CGFloat) -> CGRect {
            CGRect(x: (size.width - isz.width * s) / 2, y: (size.height - isz.height * s) / 2, width: isz.width * s, height: isz.height * s)
        }
        let img = UIGraphicsImageRenderer(size: size, format: format).image { c in
            UIColor.black.setFill()
            c.fill(CGRect(origin: .zero, size: size))
            if !fit && (mismatch < 1.45 || backdrop == .fill) {
                // „Bild füllen“: immer formatfüllend zuschneiden (außer PDF-Seiten)
                image.draw(in: rect(cover))
            } else if backdrop == .gradient {
                // Farbverlauf in der Videofarbe, Bild vollständig mit weichem Schatten darauf
                let col = colors.indices.contains(colorIndex) ? colors[colorIndex] : colors[0]
                if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: [col.1.cgColor, col.2.cgColor] as CFArray, locations: [0, 1]) {
                    c.cgContext.drawLinearGradient(g, start: .zero, end: CGPoint(x: size.width * 0.3, y: size.height), options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
                }
                let r = rect(min(size.width / isz.width, size.height / isz.height) * 0.9)
                let radius = min(size.width, size.height) * 0.03
                let path = UIBezierPath(roundedRect: r, cornerRadius: radius)
                c.cgContext.saveGState()
                c.cgContext.setShadow(offset: CGSize(width: 0, height: radius * 0.4), blur: radius, color: UIColor.black.withAlphaComponent(0.45).cgColor)
                UIColor.black.setFill()
                path.fill()
                c.cgContext.restoreGState()
                c.cgContext.saveGState()
                path.addClip()
                image.draw(in: r)
                c.cgContext.restoreGState()
            } else {
                // Unscharfer Hintergrund: stark verkleinert und wieder vergrößert
                let small = image.scaled(maxSide: 40)
                c.cgContext.interpolationQuality = .high
                small.draw(in: rect(cover))
                UIColor.black.withAlphaComponent(0.6).setFill()
                c.fill(CGRect(origin: .zero, size: size))
                image.draw(in: rect(min(size.width / isz.width, size.height / isz.height) * 0.94))
            }
        }
        return img.cgImage
    }

    private static func drawEnd(_ ctx: CGContext, card: PromoEndCard, size: CGSize, local: Double, alpha: CGFloat) {
        let c = colors.indices.contains(card.colorIndex) ? colors[card.colorIndex] : colors[0]
        ctx.saveGState()
        ctx.setAlpha(alpha)
        if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: [c.1.cgColor, c.2.cgColor] as CFArray, locations: [0, 1]) {
            ctx.drawLinearGradient(g, start: .zero, end: CGPoint(x: size.width * 0.3, y: size.height), options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
        }
        // Lebendiger Hintergrund: zwei weiche Lichtflecken wandern langsam über den Farbverlauf
        let t = CGFloat(local)
        let radius = min(size.width, size.height) * 0.75
        func light(_ center: CGPoint, _ color: UIColor, _ strength: CGFloat) {
            guard let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(),
                                     colors: [color.withAlphaComponent(strength).cgColor, color.withAlphaComponent(0).cgColor] as CFArray,
                                     locations: [0, 1]) else { return }
            ctx.drawRadialGradient(g, startCenter: center, startRadius: 0, endCenter: center, endRadius: radius, options: [])
        }
        light(CGPoint(x: size.width * (0.22 + 0.12 * sin(t * 1.3)), y: size.height * (0.22 + 0.05 * cos(t))), .white, 0.18)
        light(CGPoint(x: size.width * (0.78 - 0.12 * sin(t)), y: size.height * (0.80 - 0.05 * cos(t * 1.2))), c.2, 0.35)
        let p = CGFloat(min(1, max(0, local / 0.5)))
        let scale = 0.92 + 0.08 * p
        ctx.translateBy(x: size.width / 2, y: size.height / 2)
        ctx.scaleBy(x: scale, y: scale)
        ctx.translateBy(x: -size.width / 2, y: -size.height / 2)
        let minSide = min(size.width, size.height)
        let gap = minSide * 0.05
        let shadow = NSShadow()
        shadow.shadowColor = UIColor.black.withAlphaComponent(0.5)
        shadow.shadowBlurRadius = 8
        shadow.shadowOffset = CGSize(width: 0, height: 3)
        let name = TextPainter.attributed(card.name, size: minSide * 0.09, bold: true, color: UIColor.white.withAlphaComponent(p), shadow: shadow)
        let cta = TextPainter.attributed(card.cta, size: minSide * 0.055, bold: true, color: c.1.withAlphaComponent(p), shadow: nil)
        let contact = TextPainter.attributed(card.contact, size: minSide * 0.045, bold: false, color: UIColor.white.withAlphaComponent(p), shadow: nil)
        let width = size.width * 0.84
        func box(_ s: NSAttributedString, _ wdt: CGFloat) -> CGRect {
            s.boundingRect(with: CGSize(width: wdt, height: .greatestFiniteMagnitude), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil).integral
        }
        let padH = minSide * 0.05, padV = minSide * 0.025
        var blocks: [(NSAttributedString, CGRect, Bool)] = []
        if card.name.trimmingCharacters(in: .whitespaces).count > 0 { blocks.append((name, box(name, width), false)) }
        if card.cta.trimmingCharacters(in: .whitespaces).count > 0 { blocks.append((cta, box(cta, size.width * 0.7), true)) }
        if card.contact.trimmingCharacters(in: .whitespaces).count > 0 { blocks.append((contact, box(contact, width), false)) }
        let total = blocks.reduce(CGFloat(0)) { $0 + $1.1.height + ($1.2 ? 2 * padV : 0) } + gap * CGFloat(max(0, blocks.count - 1))
        var y = (size.height - total) / 2
        for (s, r, pill) in blocks {
            if pill {
                let pr = CGRect(x: size.width / 2 - r.width / 2 - padH, y: y, width: r.width + 2 * padH, height: r.height + 2 * padV)
                UIColor.white.withAlphaComponent(p).setFill()
                UIBezierPath(roundedRect: pr, cornerRadius: pr.height / 2).fill()
                s.draw(with: CGRect(x: size.width / 2 - r.width / 2, y: y + padV, width: r.width, height: r.height), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
                y += pr.height + gap
            } else {
                let wdt = s === cta ? size.width * 0.7 : width
                s.draw(with: CGRect(x: (size.width - wdt) / 2, y: y, width: wdt, height: r.height), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
                y += r.height + gap
            }
        }
        ctx.restoreGState()
    }

    /// Slogan (groß, Mitte) und Einblendungen (unten auf dunklem Band).
    final class TextPainter {
        let size: CGSize
        let minSide: CGFloat
        let style: PromoStyle
        init(size: CGSize, style: PromoStyle = PromoStyle()) { self.size = size; self.style = style; minSide = min(size.width, size.height) }

        /// Ablauf der Text-Animation: Deckkraft, Verschiebung nach unten, Größe, sichtbare Zeichen.
        private func step(_ text: String, local: Double, fade: CGFloat) -> (alpha: CGFloat, dy: CGFloat, scale: CGFloat, chars: Int) {
            let t = CGFloat(local)
            switch style.textAnim {
            case .fade:
                return (min(1, max(0, t / 0.4)) * fade, 0, 1, text.count)
            case .rise:
                let e = 1 - pow(1 - min(1, max(0, t / 0.55)), 3)
                return (e * fade, (1 - e) * minSide * 0.08, 1, text.count)
            case .pop:
                let x = min(1, max(0, t / 0.45))
                let c: CGFloat = 1.9
                let back = 1 + (c + 1) * pow(x - 1, 3) + c * pow(x - 1, 2)
                return (min(1, x * 2.5) * fade, 0, 0.5 + 0.5 * back, text.count)
            case .type:
                let perChar = min(0.045, 1.4 / CGFloat(max(1, text.count)))
                return (min(1, max(0, t / 0.15)) * fade, 0, 1, min(text.count, max(1, Int(t / perChar))))
            }
        }

        static func attributed(_ text: String, size: CGFloat, bold: Bool, color: UIColor, shadow: NSShadow?) -> NSAttributedString {
            let para = NSMutableParagraphStyle()
            para.alignment = .center
            para.lineBreakMode = .byWordWrapping
            var attrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: size, weight: bold ? .bold : .regular),
                .foregroundColor: color, .paragraphStyle: para,
            ]
            if let shadow { attrs[.shadow] = shadow }
            return NSAttributedString(string: text.trimmingCharacters(in: .whitespacesAndNewlines), attributes: attrs)
        }

        func caption(_ text: String, alpha fade: CGFloat, local: Double) {
            let st = step(text, local: local, fade: fade)
            let alpha = st.alpha
            let shadowOnly = style.textStyle == .shadow
            var shadow: NSShadow?
            if shadowOnly {
                shadow = NSShadow()
                shadow?.shadowColor = UIColor.black.withAlphaComponent(alpha)
                shadow?.shadowBlurRadius = 10
                shadow?.shadowOffset = CGSize(width: 0, height: 3)
            }
            let fontSize = minSide * (shadowOnly ? 0.06 : 0.055)
            let full = Self.attributed(text, size: fontSize, bold: true, color: UIColor.white.withAlphaComponent(alpha), shadow: shadow)
            let maxW = size.width * 0.82
            let r = full.boundingRect(with: CGSize(width: maxW, height: minSide * 0.6), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil).integral
            let padH = minSide * 0.04, padV = minSide * 0.025
            // Im Hochformat höher, damit Bedienelemente von Reels/TikTok nichts verdecken (je Plattform)
            let bottom = size.height - size.height * (style.bottomSafe ?? (size.height > size.width ? 0.16 : 0.07))
            let band = CGRect(x: size.width / 2 - r.width / 2 - padH, y: bottom - r.height - 2 * padV, width: r.width + 2 * padH, height: r.height + 2 * padV)
            guard let ctx = UIGraphicsGetCurrentContext() else { return }
            ctx.saveGState()
            ctx.translateBy(x: 0, y: st.dy)
            if st.scale != 1 {
                ctx.translateBy(x: band.midX, y: band.midY); ctx.scaleBy(x: st.scale, y: st.scale); ctx.translateBy(x: -band.midX, y: -band.midY)
            }
            if !shadowOnly {
                if style.textStyle == .color {
                    let col = PromoRenderer.colors.indices.contains(style.colorIndex) ? PromoRenderer.colors[style.colorIndex] : PromoRenderer.colors[0]
                    col.2.withAlphaComponent(0.92 * alpha).setFill()
                } else {
                    UIColor.black.withAlphaComponent(0.59 * alpha).setFill()
                }
                UIBezierPath(roundedRect: band, cornerRadius: minSide * 0.025).fill()
            }
            let shown = st.chars < text.count
                ? Self.attributed(String(text.prefix(st.chars)), size: fontSize, bold: true, color: UIColor.white.withAlphaComponent(alpha), shadow: shadow)
                : full
            // Gleiche Box wie der ganze Text, damit sich beim Tippen nichts verschiebt
            shown.draw(with: CGRect(x: size.width / 2 - r.width / 2, y: band.minY + padV, width: r.width, height: r.height),
                       options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
            ctx.restoreGState()
        }

        func slogan(_ text: String, alpha fade: CGFloat, local: Double) {
            let st = step(text, local: local, fade: fade)
            let alpha = st.alpha
            let shadow = NSShadow()
            shadow.shadowColor = UIColor.black.withAlphaComponent(alpha)
            shadow.shadowBlurRadius = 12
            shadow.shadowOffset = CGSize(width: 0, height: 4)
            let full = Self.attributed(text, size: minSide * 0.085, bold: true, color: UIColor.white.withAlphaComponent(alpha), shadow: shadow)
            let maxW = size.width * 0.86
            let r = full.boundingRect(with: CGSize(width: maxW, height: size.height * 0.5), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil).integral
            // Bei „Einblenden“ wie bisher leicht von unten
            let rise = style.textAnim == .fade ? (1 - CGFloat(min(1, local / 0.6))) * minSide * 0.03 : st.dy
            let shown = st.chars < text.count
                ? Self.attributed(String(text.prefix(st.chars)), size: minSide * 0.085, bold: true, color: UIColor.white.withAlphaComponent(alpha), shadow: shadow)
                : full
            guard let ctx = UIGraphicsGetCurrentContext() else { return }
            ctx.saveGState()
            if st.scale != 1 {
                let cy = size.height * 0.38
                ctx.translateBy(x: size.width / 2, y: cy); ctx.scaleBy(x: st.scale, y: st.scale); ctx.translateBy(x: -size.width / 2, y: -cy)
            }
            shown.draw(with: CGRect(x: (size.width - maxW) / 2, y: size.height * 0.38 - r.height / 2 + rise, width: maxW, height: r.height),
                       options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
            ctx.restoreGState()
        }
    }

    /// Legt Hintergrundmusik unter das Video (gekürzt, am Ende ausgeblendet).
    static func addMusic(video: URL, music: URL) async throws -> URL {
        let vAsset = AVURLAsset(url: video)
        let aAsset = AVURLAsset(url: music)
        let comp = AVMutableComposition()
        guard let vSrc = try await vAsset.loadTracks(withMediaType: .video).first,
              let aSrc = try await aAsset.loadTracks(withMediaType: .audio).first else {
            throw APIError(code: 0, message: "Keine Tonspur in der Musikdatei gefunden.")
        }
        let vDur = try await vAsset.load(.duration)
        let aDur = try await aAsset.load(.duration)
        let range = CMTimeRange(start: .zero, duration: CMTimeMinimum(vDur, aDur))
        let vTrack = comp.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid)
        try vTrack?.insertTimeRange(CMTimeRange(start: .zero, duration: vDur), of: vSrc, at: .zero)
        let aTrack = comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid)
        try aTrack?.insertTimeRange(range, of: aSrc, at: .zero)
        let mix = AVMutableAudioMix()
        if let aTrack {
            let params = AVMutableAudioMixInputParameters(track: aTrack)
            let fadeStart = CMTimeSubtract(range.duration, CMTime(seconds: min(1.5, range.duration.seconds / 3), preferredTimescale: 600))
            params.setVolumeRamp(fromStartVolume: 1, toEndVolume: 0, timeRange: CMTimeRange(start: fadeStart, end: range.duration))
            mix.inputParameters = [params]
        }
        guard let export = AVAssetExportSession(asset: comp, presetName: AVAssetExportPresetHighestQuality) else {
            throw APIError(code: 0, message: "Musik konnte nicht eingefügt werden.")
        }
        let out = video.deletingPathExtension().appendingPathExtension("musik.mp4")
        try? FileManager.default.removeItem(at: out)
        export.outputURL = out
        export.outputFileType = .mp4
        export.audioMix = mix
        await export.export()
        guard export.status == .completed else { throw export.error ?? APIError(code: 0, message: "Musik konnte nicht eingefügt werden.") }
        return out
    }
}

struct PromoVideoView: View {
    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var session: SessionController
    @State private var picks: [PhotosPickerItem] = []
    @State private var scenes: [PromoScene] = []
    @State private var docs: [PromoDoc] = []
    @State private var format: PromoFormat = .portrait
    @State private var about = ""
    @State private var slogan = ""
    @State private var endOn = true
    @State private var endName = ""
    @State private var endCta = ""
    @State private var endContact = ""
    @State private var endColor = 0
    @State private var photoSeconds = 2.5
    @State private var clipSeconds = 4.0
    @State private var musicURL: URL?
    @State private var showKit = false
    @State private var musicTitle: String?
    @State private var musicCredit: String?
    @State private var showFreeMusic = false
    @State private var showFiles = false
    @State private var showMusic = false
    @State private var loading = false
    @State private var writing = false
    @State private var progress: Double?
    @State private var resultURL: URL?
    @State private var error: String?
    @State private var info: String?
    // Plattform & Stil
    @State private var platform: PromoPlatform?
    @State private var transition: PromoTransition = .fade
    @State private var textAnim: PromoTextAnim = .fade
    @State private var motion: PromoMotion = .gentle
    @State private var backdrop: PromoBackdrop = .blur
    @State private var textStyle: PromoTextStyle = .dark
    // Video aus einer Idee
    @State private var idea = ""
    @State private var ideaCount = 5
    @State private var ideaStatus: String?
    @State private var ideaTask: Task<Void, Never>?
    /// KI-Regie (eigene Fotos) läuft – Statusanzeige in der richtigen Karte
    @State private var directing = false
    /// KI wählt passende freie Musik selbst (nur wenn noch keine Musik gewählt ist)
    @State private var autoMusic = true

    private var style: PromoStyle {
        PromoStyle(transition: transition, textAnim: textAnim, motion: motion, backdrop: backdrop, textStyle: textStyle,
                   colorIndex: endColor, bottomSafe: platform?.bottomSafe)
    }

    private var busy: Bool { progress != nil || ideaStatus != nil }

    private var endCard: PromoEndCard? {
        guard endOn, !(endName + endCta + endContact).trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        return PromoEndCard(name: endName, cta: endCta, contact: endContact, colorIndex: endColor)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text(L("Kurze Werbevideos für Reels, TikTok, WhatsApp-Status oder YouTube aus deinen Fotos, Videoclips und Dateien. Die KI schreibt auf Wunsch Slogan und Einblendungen. Das Video entsteht direkt auf deinem iPhone."))
                    .font(.callout).foregroundStyle(Theme.secondaryText)

                ideaCard

                heading("1. Fotos, Videos & Dateien")
                HStack {
                    PhotosPicker(selection: $picks, maxSelectionCount: PromoRenderer.maxScenes, matching: .any(of: [.images, .videos])) {
                        Label(L("Fotos & Videos"), systemImage: "photo.on.rectangle")
                    }
                    Button { session.externalPickerActive = true; showFiles = true } label: { Label(L("Dateien"), systemImage: "doc") }
                }
                .buttonStyle(.bordered).tint(Theme.cyan)
                .disabled(busy || loading)
                Text(L("Dateien: PDF (Seiten werden zu Bildern), Word oder Text (z. B. Flyer, Speisekarte, Angebot) – die KI nutzt den Inhalt für die Werbetexte."))
                    .font(.caption).foregroundStyle(Theme.secondaryText)
                if loading { HStack { ProgressView(); Text(L("Lese Dateien …")).font(.callout) } }
                if !docs.isEmpty {
                    ForEach(docs) { d in
                        HStack {
                            Image(systemName: "doc.text")
                            Text(L(d.name)).font(.callout).lineLimit(1)
                            Spacer()
                            Button { docs.removeAll { $0.id == d.id } } label: { Image(systemName: "xmark.circle.fill") }
                                .accessibilityLabel(L("Datei „\(d.name)“ entfernen"))
                        }
                        .foregroundStyle(Theme.text)
                    }
                }
                ForEach(Array(scenes.enumerated()), id: \.element.id) { index, scene in
                    sceneRow(index, scene)
                }
                if !scenes.isEmpty { directCard }

                heading("2. Plattform & Format")
                Text(L("Wo soll das Video laufen?")).font(.subheadline)
                chips("Plattform", PromoPlatform.allCases, selected: platform, label: { $0.label }) { p in
                    platform = platform == p ? nil : p
                    if let p = platform { format = p.format }
                    resultURL = nil
                }
                Picker(L("Format"), selection: $format) {
                    ForEach(PromoFormat.allCases) { Text(L($0.title)).tag($0) }
                }
                .pickerStyle(.segmented)
                .onChange(of: format) { _, f in
                    // Eigene Formatwahl, die nicht zur Plattform passt → Plattform aufheben
                    if platform?.format != f { platform = nil }
                    resultURL = nil
                }
                if let p = platform {
                    Text(L("Für \(p.label) optimiert: \(p.format.title), empfohlen höchstens \(p.maxSec) s, Einblendungen frei von den Bedienelementen der App."))
                        .font(.caption).foregroundStyle(Theme.secondaryText)
                }

                heading("3. Werbetexte")
                TextField(L("Was bewirbst du? (z. B. „Bäckerei Sonnenschein, Angebot der Woche“)"), text: $about, axis: .vertical).lineLimit(2...4)
                    .padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
                GradientButton(title: writing ? "KI schreibt …" : "Werbetexte mit KI schreiben", icon: "sparkles", busy: writing) { Task { await writeTexts() } }
                    .disabled(!settings.hasKey || busy)
                TextField(L("Slogan (groß auf der ersten Szene)"), text: $slogan)
                    .padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))

                heading("4. Animation & Hintergrund")
                styleRow("Übergang", PromoTransition.allCases, selected: transition, label: { $0.label }) { transition = $0 }
                styleRow("Text erscheint", PromoTextAnim.allCases, selected: textAnim, label: { $0.label }) { textAnim = $0 }
                styleRow("Bewegung der Fotos", PromoMotion.allCases, selected: motion, label: { $0.label }) { motion = $0 }
                styleRow("Hintergrund (wenn ein Bild nicht ins Format passt)", PromoBackdrop.allCases, selected: backdrop, label: { $0.label }) { backdrop = $0 }
                styleRow("Einblendungen", PromoTextStyle.allCases, selected: textStyle, label: { $0.label }) { textStyle = $0 }
                Text(L("Farbe (Abschluss-Karte, Farbverlauf, farbiges Band)")).font(.subheadline)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(PromoRenderer.colors.indices, id: \.self) { i in
                            let c = PromoRenderer.colors[i]
                            Circle()
                                .fill(LinearGradient(colors: [Color(c.1), Color(c.2)], startPoint: .topLeading, endPoint: .bottomTrailing))
                                .frame(width: 34, height: 34)
                                .overlay(Circle().stroke(i == endColor ? Theme.cyan : Color.gray.opacity(0.5), lineWidth: i == endColor ? 3 : 1))
                                .padding(2)
                                .onTapGesture { endColor = i; resultURL = nil }
                                .accessibilityLabel(L("Farbe \(c.0)"))
                                .accessibilityAddTraits(i == endColor ? [.isButton, .isSelected] : .isButton)
                        }
                    }
                }

                HStack {
                    heading("5. Abschluss-Karte")
                    Spacer()
                    Toggle(L("Abschluss-Karte zeigen"), isOn: $endOn).labelsHidden()
                }
                if endOn {
                    TextField(L("Name / Firma"), text: $endName).padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
                    TextField(L("Aufruf (z. B. „Jetzt bestellen“)"), text: $endCta).padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
                    TextField(L("Kontakt (Webseite, Telefon, Adresse)"), text: $endContact, axis: .vertical).lineLimit(1...3)
                        .padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
                    Text(L("Farbe unter „4. Animation & Hintergrund“. Der Hintergrund der Karte bewegt sich sanft."))
                        .font(.caption).foregroundStyle(Theme.secondaryText)
                }

                heading("6. Länge & Musik")
                secondsSlider("Sekunden pro Foto/Seite", $photoSeconds, 1.5...5)
                    .onChange(of: photoSeconds) { _, _ in clearSceneSeconds() }
                if scenes.contains(where: { $0.seconds > 0 }) {
                    Text(L("Die KI hat jeder Szene eine eigene Länge gegeben. Der Regler setzt alle wieder gleich."))
                        .font(.caption).foregroundStyle(Theme.secondaryText)
                }
                if scenes.contains(where: { if case .clip = $0.kind { return true } else { return false } }) {
                    secondsSlider("Höchstens Sekunden pro Clip", $clipSeconds, 2...10)
                    Text(L("Von jedem Clip wird der Anfang verwendet (ohne Originalton).")).font(.caption).foregroundStyle(Theme.secondaryText)
                }
                HStack {
                    Button { session.externalPickerActive = true; showMusic = true } label: {
                        Label(L(musicURL == nil ? "Eigene Musik" : "Andere Datei"), systemImage: "music.note")
                    }
                    .buttonStyle(.bordered).tint(Theme.cyan)
                    Button { showFreeMusic = true } label: { Label(L("Freie Musik"), systemImage: "music.note.list") }
                        .buttonStyle(.borderedProminent).tint(Theme.cyan)
                }
                Button { showKit = true } label: { Label(L("Musik selbst bauen (Baukasten)"), systemImage: "pianokeys") }
                    .buttonStyle(.bordered).tint(Theme.cyan)
                if let musicURL {
                    HStack {
                        Text(L("Musik: \(musicTitle ?? musicURL.lastPathComponent)")).font(.caption).lineLimit(1)
                        Spacer()
                        Button { self.musicURL = nil; musicTitle = nil; musicCredit = nil } label: { Image(systemName: "xmark.circle.fill") }
                            .accessibilityLabel(L("Musik entfernen"))
                    }
                }
                if let musicCredit { MusicCreditView(credit: musicCredit) }

                let total = PromoRenderer.total(scenes: scenes, photo: photoSeconds, clip: clipSeconds, endCard: endCard != nil)
                if let p = platform, !scenes.isEmpty, total > Double(p.maxSec) {
                    HStack {
                        Text(L("Ca. \(Int(total.rounded())) s – für \(p.label) sind höchstens \(p.maxSec) s empfohlen."))
                            .font(.caption).foregroundStyle(.orange)
                        Spacer()
                        Button(L("Auf \(p.maxSec) s kürzen")) { fitToPlatform(p) }
                            .buttonStyle(.bordered).tint(Theme.cyan).disabled(busy)
                    }
                }
                GradientButton(
                    title: progress != nil ? "Erstelle Werbevideo … \(Int((progress ?? 0) * 100)) %"
                        : scenes.isEmpty ? "Erst Fotos, Videos oder Dateien hinzufügen" : "Werbevideo erstellen (ca. \(Int(total.rounded())) s)",
                    icon: "play.rectangle", busy: progress != nil
                ) { Task { await create() } }
                .disabled(scenes.isEmpty || busy)
                if let progress {
                    ProgressView(value: progress).accessibilityLabel(L("Video wird erstellt …"))
                    Text(L("Bitte die App geöffnet lassen – Clips brauchen etwas länger.")).font(.caption).foregroundStyle(Theme.secondaryText)
                }
                if let info { Text(L(info)).font(.callout).foregroundStyle(Theme.cyan) }
                if let error { ErrorCard(message: error) }
                if let resultURL {
                    heading("Werbevideo bereit")
                    VideoPlayer(player: AVPlayer(url: resultURL))
                        .aspectRatio(format.size.width / format.size.height, contentMode: .fit)
                        .frame(maxHeight: 420)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .accessibilityLabel(L("Erstelltes Werbevideo"))
                    HStack {
                        ShareLink(item: resultURL) { Label(L("Teilen"), systemImage: "square.and.arrow.up") }
                        Spacer()
                        Button {
                            UISaveVideoAtPathToSavedPhotosAlbum(resultURL.path, nil, nil, nil)
                            info = "In Fotos gesichert."
                        } label: { Label(L("In Fotos sichern"), systemImage: "square.and.arrow.down") }
                    }
                    if let musicCredit { MusicCreditView(credit: musicCredit) }
                }
            }
            .padding()
        }
        // VoiceOver: Fortschritt der KI, Hinweise und Fehler ansagen, auch wenn sie weiter unten erscheinen
        .announceChanges(ideaStatus, info, error)
        .onChange(of: picks) { _, items in
            guard !items.isEmpty else { return }
            Task { await loadPicks(items) }
        }
        .fileImporter(isPresented: $showFiles,
                      allowedContentTypes: [.pdf, .plainText, .text, .image, .movie, UTType(filenameExtension: "docx") ?? .data],
                      allowsMultipleSelection: true) { r in
            session.externalPickerActive = false
            if case .success(let urls) = r { Task { await loadFiles(urls) } }
        }
        .background(EmptyView().fileImporter(isPresented: $showMusic, allowedContentTypes: [.audio]) { r in
            session.externalPickerActive = false
            if case .success(let url) = r {
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                let local = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + "-" + url.lastPathComponent)
                if (try? FileManager.default.copyItem(at: url, to: local)) != nil { musicURL = local; musicTitle = nil; musicCredit = nil }
            }
        })
        .sheet(isPresented: $showKit) {
            MusicKitSheet(seconds: Int(PromoRenderer.total(scenes: scenes, photo: photoSeconds, clip: clipSeconds, endCard: endCard != nil).rounded(.up))) { r in
                musicURL = r.url
                musicTitle = r.name
                musicCredit = r.credit
            }
        }
        .sheet(isPresented: $showFreeMusic) {
            FreeMusicView { url, track in
                musicURL = url
                musicTitle = "\(track.title) – \(track.creator)"
                musicCredit = track.needsCredit ? track.credit : nil
            }
        }
    }

    /// KI-Regie: die KI macht aus den eigenen Fotos/Clips das ganze Video.
    private var directCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label(L("KI-Regie: Die KI macht das Video"), systemImage: "wand.and.stars")
                .font(.headline).foregroundStyle(Theme.cyan).accessibilityAddTraits(.isHeader)
            Text(L("Die KI sieht sich deine \(scenes.count) Szenen an, ordnet sie zu einer Geschichte (Aufhänger, Inhalt, Höhepunkt, Abschluss), schreibt Einblendungen, Slogan und Aufruf, wählt Stil, Farbe und Tempo jeder Szene – und erstellt das Video. Danach kannst du alles ändern."))
                .font(.caption).foregroundStyle(Theme.secondaryText)
            Toggle(L("Musik automatisch wählen"), isOn: $autoMusic).font(.subheadline).disabled(busy)
            if let ideaStatus, directing {
                HStack {
                    ProgressView()
                    Text(L(ideaStatus)).font(.callout)
                    Spacer()
                    Button(L("Abbrechen")) { ideaTask?.cancel(); ideaTask = nil; self.ideaStatus = nil; directing = false }
                }
            } else {
                GradientButton(title: "KI macht das Video", icon: "wand.and.stars", busy: false) {
                    ideaTask = Task { await aiDirect() }
                }
                .disabled(!settings.hasKey || busy)
            }
        }
        .card()
    }

    private func clearSceneSeconds() {
        if scenes.contains(where: { $0.seconds > 0 }) { for i in scenes.indices { scenes[i].seconds = 0 } }
    }

    /// Stil-Felder für die KI-Anweisung (gemeinsam für Idee und KI-Regie).
    private var styleFields: String {
        let colorNames = PromoRenderer.colors.map { $0.0 }.joined(separator: ", ")
        return """
        "color": eine von \(colorNames) – passend zu Marke und Stimmung,
        "transition": eine von \(PromoTransition.allCases.map { $0.label }.joined(separator: ", ")),
        "text_animation": eine von \(PromoTextAnim.allCases.map { $0.label }.joined(separator: ", ")),
        "motion": eine von \(PromoMotion.allCases.map { $0.label }.joined(separator: ", ")) (Dynamisch für Energie, Ruhig für Eleganz),
        "text_style": eine von \(PromoTextStyle.allCases.map { $0.label }.joined(separator: ", ")),
        "backdrop": eine von \(PromoBackdrop.allCases.map { $0.label }.joined(separator: ", ")),
        "music_mood": eine von \(FreeMusic.moods.map { $0.0 }.joined(separator: ", ")) – passend zur Stimmung des Videos.
        """
    }

    /// Stil aus der KI-Antwort übernehmen.
    private func applyStyle(_ o: [String: Any]) {
        func str(_ k: String) -> String { (o[k] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
        if let i = PromoRenderer.colors.firstIndex(where: { $0.0.lowercased() == str("color") }) { endColor = i }
        if let t = PromoTransition.allCases.first(where: { $0.label.lowercased() == str("transition") }) { transition = t }
        if let a = PromoTextAnim.allCases.first(where: { $0.label.lowercased() == str("text_animation") }) { textAnim = a }
        if let m = PromoMotion.allCases.first(where: { $0.label.lowercased() == str("motion") }) { motion = m }
        if let t = PromoTextStyle.allCases.first(where: { $0.label.lowercased() == str("text_style") }) { textStyle = t }
        if let b = PromoBackdrop.allCases.first(where: { $0.label.lowercased() == str("backdrop") }) { backdrop = b }
    }

    /// Passende freie Musik selbst aussuchen (nur wenn „Musik automatisch“ an und noch keine Musik gewählt ist).
    @MainActor
    private func autoPickMusic(_ mood: String) async {
        guard autoMusic, musicURL == nil else { return }
        let m = mood.trimmingCharacters(in: .whitespacesAndNewlines)
        let term = FreeMusic.moods.first(where: { $0.0.lowercased() == m.lowercased() })?.1 ?? (m.isEmpty ? FreeMusic.moods[0].1 : m)
        ideaStatus = "Passende Musik wird ausgesucht …"
        do {
            let total = PromoRenderer.total(scenes: scenes, photo: photoSeconds, clip: clipSeconds, endCard: endCard != nil)
            let tracks = try await FreeMusic.search(term)
            guard let pick = tracks.first(where: { Double($0.durationMs) / 1000 >= total }) ?? tracks.max(by: { $0.durationMs < $1.durationMs }) else { return }
            let url = try await FreeMusic.download(pick)
            musicURL = url
            musicTitle = "\(pick.title) – \(pick.creator)"
            musicCredit = pick.needsCredit ? pick.credit : nil
        } catch {
            if Task.isCancelled { return }
            ErrorLog.report(error, context: "Werbevideo-Musik automatisch")
            info = "Keine passende Musik gefunden – das Video entsteht ohne Musik (du kannst unten selbst eine wählen)."
        }
    }

    /// KI-Regie für eigene Fotos und Clips: Reihenfolge, Texte, Stil, Tempo, Musik – und das Video.
    @MainActor
    private func aiDirect() async {
        guard !scenes.isEmpty, progress == nil else { return }
        error = nil; info = nil
        directing = true
        ideaStatus = "Die KI sieht sich deine Szenen an …"
        defer { ideaStatus = nil; ideaTask = nil; directing = false }
        let seen = Array(scenes.prefix(8))
        var images: [String] = []
        var kinds: [String] = []
        for (i, s) in seen.enumerated() {
            switch s.kind {
            case .image(let img, let fit):
                if let d = img.scaled(maxSide: 768).dataURL { images.append(d) }
                kinds.append("\(i + 1): \(fit ? "Dokumentseite" : "Foto")")
            case .clip(let url, let d):
                if let f = await AttachmentLoader.videoFrames(url, count: 1).first, let du = f.scaled(maxSide: 768).dataURL { images.append(du) }
                kinds.append("\(i + 1): Videoclip (\(Int(d)) s)")
            }
        }
        if Task.isCancelled { return }
        let docText = String(docs.filter { !$0.text.isEmpty }.map { "### \($0.name)\n\($0.text)" }.joined(separator: "\n\n").prefix(8_000))
        let topic = about.trimmingCharacters(in: .whitespacesAndNewlines)
        let maxSec = platform?.maxSec ?? 30
        let prompt = """
        Du führst Regie bei einem professionellen Werbevideo für \(platform?.label ?? format.title) (\(format.title)).
        Was beworben wird: \(topic.isEmpty ? "(nicht angegeben – aus den Bildern und Unterlagen ableiten)" : topic)
        Die \(images.count) Bilder sind die Szenen 1–\(seen.count) (bei Videoclips ein Standbild); die Szenen sind:
        \(kinds.joined(separator: "\n"))
        \(docText.isEmpty ? "" : "\nUnterlagen:\n\(docText)\n")
        Plane das Video wie ein Profi: starker Aufhänger in den ersten 2 Sekunden (das stärkste, auffälligste Bild zuerst), dann Inhalt mit Abwechslung (nicht zwei ähnliche Bilder hintereinander), Höhepunkt, ruhiger Abschluss. Tempo: Aufhänger kurz, Detail- und Produktbilder etwas länger, Dokumentseiten lang genug zum Lesen. Ziel-Gesamtlänge höchstens \(maxSec) Sekunden.
        Antworte nur als JSON-Objekt mit den Feldern:
        "about": was beworben wird (1 kurzer Satz),
        "slogan": kurzer, einprägsamer Werbeslogan (max. 7 Wörter),
        "scenes": Liste ALLER \(seen.count) Szenen in der neuen Reihenfolge, je ein Objekt mit "scene" (Nummer 1–\(seen.count), jede genau einmal), "caption" (Einblendung, max. 5 Wörter, ohne Emojis, kein Wiederholen des Slogans) und "seconds" (1.5 bis 5, Videoclips höchstens ihre Länge),
        "cta": Aufruf zum Handeln (max. 4 Wörter),
        "name": Firmen- oder Produktname nur wenn erkennbar, sonst leer,
        "contact": Webseite/Telefon/Adresse NUR wenn wörtlich in Bildern oder Unterlagen, sonst leer,
        \(styleFields)
        Texte auf Deutsch, werbewirksam und ehrlich – keine erfundenen Preise, Adressen oder Versprechen.
        """
        let messages = [
            ApiMessage(role: "system", text: "Du bist ein erfahrener Werbefilm-Regisseur, Cutter und Werbetexter für Social-Media-Videos."),
            ApiMessage(role: "user", text: prompt, images: images),
        ]
        var raw = ""
        var lastError: Error?
        var tried = Set<String>()
        for m in [settings.chatModel, "mistral-medium-latest", MistralClient.fallbackModel] where tried.insert(m).inserted {
            do {
                raw = try await MistralClient.shared.complete(key: settings.key, model: m, messages: messages, json: true, temperature: 0.7)
                if !raw.isEmpty { break }
            } catch let e as APIError where e.code == 401 || e.code == 429 {
                error = friendly(e); return
            } catch {
                if Task.isCancelled { return }
                lastError = error
            }
        }
        guard let start = raw.firstIndex(of: "{"), let end = raw.lastIndex(of: "}"),
              let data = String(raw[start...end]).data(using: .utf8),
              let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            error = lastError.map(friendly) ?? "Die KI hat keinen verwertbaren Plan geliefert."
            return
        }
        func str(_ k: String) -> String { (o[k] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        var ordered: [PromoScene] = []
        for e in (o["scenes"] as? [[String: Any]] ?? []) {
            let idx = ((e["scene"] as? NSNumber)?.intValue ?? 0) - 1
            guard seen.indices.contains(idx), !ordered.contains(where: { $0.id == seen[idx].id }) else { continue }
            var sc = seen[idx]
            let cap = (e["caption"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if !cap.isEmpty { sc.caption = String(cap.prefix(120)) }
            let secs = (e["seconds"] as? NSNumber)?.doubleValue ?? 0
            sc.seconds = secs > 0 ? min(8, max(1.5, secs)) : 0
            ordered.append(sc)
        }
        let rest = scenes.filter { s in !ordered.contains(where: { $0.id == s.id }) }
        scenes = ordered + rest
        if topic.isEmpty, !str("about").isEmpty { about = String(str("about").prefix(500)) }
        if !str("slogan").isEmpty { slogan = String(str("slogan").prefix(80)) }
        if !str("cta").isEmpty { endCta = String(str("cta").prefix(40)) }
        if endName.isEmpty, !str("name").isEmpty { endName = String(str("name").prefix(60)) }
        if endContact.isEmpty, !str("contact").isEmpty { endContact = String(str("contact").prefix(160)) }
        applyStyle(o)
        endOn = true
        await autoPickMusic(str("music_mood"))
        if Task.isCancelled { return }
        resultURL = nil
        ideaStatus = nil
        await create()
    }

    /// Schnellstart: Video aus einer Idee (KI plant, malt Bilder und erstellt das Video).
    private var ideaCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label(L("Schnellstart: Video aus einer Idee"), systemImage: "lightbulb")
                .font(.headline).foregroundStyle(Theme.cyan).accessibilityAddTraits(.isHeader)
            Text(L("Beschreibe nur deine Idee – die KI schreibt die Texte, malt passende Bilder und erstellt daraus das Video. Ganz ohne eigene Fotos."))
                .font(.caption).foregroundStyle(Theme.secondaryText)
            TextField(L("Deine Idee (z. B. „Eröffnung meines Cafés am Samstag“)"), text: $idea, axis: .vertical)
                .lineLimit(2...4)
                .padding(10).background(Theme.cardHigh, in: RoundedRectangle(cornerRadius: 10))
                .disabled(busy)
            Picker(L("Szenen:"), selection: $ideaCount) {
                ForEach([4, 5, 6], id: \.self) { Text(L("\($0) Szenen")).tag($0) }
            }
            .pickerStyle(.segmented)
            .disabled(busy)
            Toggle(L("Musik automatisch wählen"), isOn: $autoMusic).font(.subheadline).disabled(busy)
            if let ideaStatus, !directing {
                HStack {
                    ProgressView()
                    Text(L(ideaStatus)).font(.callout)
                    Spacer()
                    Button(L("Abbrechen")) { ideaTask?.cancel(); ideaTask = nil; self.ideaStatus = nil }
                }
            } else {
                GradientButton(title: "Video aus Idee erstellen", icon: "sparkles", busy: false) {
                    ideaTask = Task { await createFromIdea() }
                }
                .disabled(!settings.hasKey || busy || idea.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
            Text(L("Dauert je Bild ca. 10–30 Sekunden. Bilder kommen vom eingestellten Bildgenerator (Optionen → Bildgenerator). Danach kannst du alles ändern."))
                .font(.caption2).foregroundStyle(Theme.secondaryText)
        }
        .card()
    }

    /// Auswahl als Kapseln (seitlich scrollbar), ausgewählte farbig.
    /// VoiceOver liest „Übergang: Schieben“ statt nur „Schieben“ ([group] = wozu die Auswahl gehört).
    private func chips<T: Hashable>(_ group: String, _ options: [T], selected: T?, label: @escaping (T) -> String, onTap: @escaping (T) -> Void) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(options, id: \.self) { o in
                    Button { onTap(o) } label: {
                        Text(L(label(o))).font(.callout)
                            .padding(.horizontal, 12).padding(.vertical, 7)
                            .background(o == selected ? AnyShapeStyle(Theme.accentGradient) : AnyShapeStyle(Theme.card), in: Capsule())
                            .foregroundStyle(o == selected ? Theme.onAccent : Theme.text)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(L(group)): \(L(label(o)))")
                    .accessibilityAddTraits(o == selected ? .isSelected : [])
                }
            }
        }
        .disabled(busy)
    }

    private func styleRow<T: Hashable>(_ title: String, _ options: [T], selected: T, label: @escaping (T) -> String, onTap: @escaping (T) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(L(title)).font(.subheadline)
            chips(title, options, selected: selected, label: label) { onTap($0); resultURL = nil }
        }
    }

    /// Kürzt die Sekunden pro Foto (und ggf. pro Clip) auf die empfohlene Länge der Plattform.
    private func fitToPlatform(_ p: PromoPlatform) {
        guard !scenes.isEmpty else { return }
        clearSceneSeconds()
        let maxS = Double(p.maxSec)
        let hasEnd = endCard != nil
        let parts = scenes.count + (hasEnd ? 1 : 0)
        let fixed = (hasEnd ? PromoRenderer.endDuration : 0) - PromoRenderer.fade * Double(parts - 1)
        let photos = scenes.filter { if case .image = $0.kind { return true } else { return false } }.count
        func clipSum(_ c: Double) -> Double {
            scenes.filter { if case .clip = $0.kind { return true } else { return false } }
                .map { PromoRenderer.duration($0, photo: 0, clip: c) }.reduce(0, +)
        }
        if photos > 0 {
            var ps = (maxS - fixed - clipSum(clipSeconds)) / Double(photos)
            if ps < 1.5 {
                clipSeconds = 2
                ps = (maxS - fixed - clipSum(2)) / Double(photos)
            }
            photoSeconds = min(5, max(1.5, (ps * 2).rounded(.down) / 2))
        } else {
            let cs = (maxS - fixed) / Double(scenes.count)
            clipSeconds = min(10, max(2, (cs * 2).rounded(.down) / 2))
        }
        resultURL = nil
        let total = PromoRenderer.total(scenes: scenes, photo: photoSeconds, clip: clipSeconds, endCard: hasEnd)
        info = total <= maxS ? "Länge angepasst: ca. \(Int(total.rounded())) s." : "Kürzer geht es mit diesen Szenen nicht (ca. \(Int(total.rounded())) s) – entferne einzelne Szenen."
    }

    /// Video aus einer Idee: KI plant Slogan, Szenen (Einblendung + Bildbeschreibung), Aufruf und Stil,
    /// dann wird je Szene ein Bild erzeugt und das Video sofort erstellt.
    @MainActor
    private func createFromIdea() async {
        let text = idea.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, progress == nil else { return }
        error = nil; info = nil
        ideaStatus = "Die KI plant dein Video …"
        defer { ideaStatus = nil; ideaTask = nil }
        let where_ = platform?.label ?? format.title
        let prompt = """
        Plane ein kurzes Werbevideo für \(where_) (\(format.title)) zu dieser Idee:
        "\(text)"

        Antworte nur als JSON-Objekt mit den Feldern:
        "about": was beworben wird (1 kurzer Satz),
        "slogan": kurzer, einprägsamer Werbeslogan (max. 8 Wörter),
        "scenes": Liste mit genau \(ideaCount) Szenen wie in einem professionellen Werbespot: Szene 1 ist ein starker Aufhänger (überraschend, emotional, sofort klar worum es geht), dann Inhalt mit Abwechslung, Höhepunkt, Abschluss. Wechsle die Einstellungen (Totale, Halbnah, Nahaufnahme, Detail, Menschen in Aktion) und halte Licht, Farbwelt und Stil über alle Szenen einheitlich. Je Szene ein Objekt mit
          "caption": Einblendung (max. 5 Wörter, ohne Emojis, nicht der Slogan),
          "seconds": Länge der Szene (1.5 bis 4; Aufhänger kurz, Höhepunkt etwas länger) und
          "image_prompt": detaillierte englische Bildbeschreibung für einen Bildgenerator (Einstellungsgröße, Motiv, Umgebung, Licht, Farben, Kamera und Objektiv), hochwertige Werbefotografie, einheitlicher Look, KEIN Text, keine Buchstaben, keine Logos im Bild,
        "cta": Aufruf zum Handeln (max. 4 Wörter),
        "name": Firmen- oder Produktname nur wenn in der Idee genannt, sonst leer,
        \(styleFields)
        Texte auf Deutsch (image_prompt auf Englisch), werbewirksam und ehrlich: keine erfundenen Preise, Adressen, Telefonnummern oder Versprechen.
        """
        let messages = [
            ApiMessage(role: "system", text: "Du bist ein erfahrener Werbetexter und Art Director für Social-Media-Videos."),
            ApiMessage(role: "user", text: prompt),
        ]
        var raw = ""
        var lastError: Error?
        var seen = Set<String>()
        for m in [settings.chatModel, MistralClient.fallbackModel, "mistral-medium-latest"] where seen.insert(m).inserted {
            do {
                raw = try await MistralClient.shared.complete(key: settings.key, model: m, messages: messages, json: true, temperature: 0.8)
                if !raw.isEmpty { break }
            } catch let e as APIError where e.code == 401 || e.code == 429 {
                error = friendly(e); return
            } catch {
                if Task.isCancelled { return }
                lastError = error
            }
        }
        guard let start = raw.firstIndex(of: "{"), let end = raw.lastIndex(of: "}"),
              let data = String(raw[start...end]).data(using: .utf8),
              let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let plan = o["scenes"] as? [[String: Any]], !plan.isEmpty else {
            error = lastError.map(friendly) ?? "Die KI hat keinen verwertbaren Plan geliefert."
            return
        }
        func str(_ k: String) -> String { (o[k] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        if about.trimmingCharacters(in: .whitespaces).isEmpty, !str("about").isEmpty { about = String(str("about").prefix(500)) }
        if !str("slogan").isEmpty { slogan = String(str("slogan").prefix(80)) }
        if !str("cta").isEmpty { endCta = String(str("cta").prefix(40)) }
        if endName.isEmpty, !str("name").isEmpty { endName = String(str("name").prefix(60)) }
        applyStyle(o)
        endOn = true
        let wanted = Array(plan.prefix(max(0, PromoRenderer.maxScenes - scenes.count)))
        guard !wanted.isEmpty else { error = "Kein Platz mehr – höchstens \(PromoRenderer.maxScenes) Szenen."; return }
        let aspect = Double(format.size.width / format.size.height)
        var made = 0
        var imageError: Error?
        for (k, sc) in wanted.enumerated() {
            if Task.isCancelled { return }
            ideaStatus = "Bild \(k + 1) von \(wanted.count) wird gemalt …"
            let caption = String(((sc["caption"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines).prefix(120))
            let secs = (sc["seconds"] as? NSNumber)?.doubleValue ?? 0
            var imagePrompt = ((sc["image_prompt"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if imagePrompt.isEmpty { imagePrompt = "\(text), \(caption)" }
            imagePrompt += ", professional advertising photo, high detail, no text, no letters, no logo"
            do {
                let (data, _) = try await ImageService.generate(prompt: imagePrompt, aspect: aspect, settings: settings)
                guard let img = UIImage(data: data) else { continue }
                let small = img.scaled(maxSide: 1600)
                scenes.append(PromoScene(kind: .image(small, fit: false), label: "KI-Bild", caption: caption, thumb: Self.thumb(small),
                                         seconds: secs > 0 ? min(6, max(1.5, secs)) : 0))
                made += 1
            } catch {
                if Task.isCancelled { return }
                ErrorLog.report(error, context: "Werbevideo-Idee (Bild)")
                imageError = error
            }
        }
        guard made > 0 else {
            error = "Es konnte kein Bild erzeugt werden: \(imageError.map(friendly) ?? "unbekannter Fehler")"
            return
        }
        await autoPickMusic(str("music_mood"))
        if Task.isCancelled { return }
        resultURL = nil
        ideaStatus = nil
        await create()
        if made < wanted.count { info = "\(wanted.count - made) Bild(er) konnten nicht erzeugt werden – das Video entstand mit \(made) Szenen." }
    }

    private func heading(_ text: String) -> some View {
        Text(L(text)).font(.headline).foregroundStyle(Theme.cyan).accessibilityAddTraits(.isHeader)
    }

    /// Regler in halben Sekunden; VoiceOver liest Name und Sekunden statt nur „Prozent“.
    private func secondsSlider(_ title: String, _ value: Binding<Double>, _ range: ClosedRange<Double>) -> some View {
        let shown = String(format: "%.1f", value.wrappedValue)
        return HStack {
            Text(L(title) + ": " + shown).accessibilityHidden(true)
            Slider(value: value, in: range, step: 0.5)
                .accessibilityLabel(L(title))
                .accessibilityValue(L("\(shown) Sekunden"))
        }
    }

    @ViewBuilder
    private func sceneRow(_ index: Int, _ scene: PromoScene) -> some View {
        HStack(alignment: .center, spacing: 10) {
            Group {
                if let t = scene.thumb {
                    Image(uiImage: t).resizable().scaledToFill()
                } else {
                    Rectangle().fill(Theme.cardHigh)
                }
            }
            .frame(width: 60, height: 60).clipShape(RoundedRectangle(cornerRadius: 8))
            .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 4) {
                Text(L("\(index + 1). \(scene.label)")).font(.caption).foregroundStyle(Theme.secondaryText)
                TextField(L("Einblendung (optional)"), text: Binding(
                    get: { scenes.first(where: { $0.id == scene.id })?.caption ?? "" },
                    set: { v in if let k = scenes.firstIndex(where: { $0.id == scene.id }) { scenes[k].caption = String(v.prefix(120)) } }
                ), axis: .vertical)
                .lineLimit(1...2)
                .padding(8).background(Theme.cardHigh, in: RoundedRectangle(cornerRadius: 8))
                .accessibilityLabel(L("Einblendung für Szene \(index + 1)"))
            }
            VStack(spacing: 6) {
                Button { move(index, -1) } label: { Image(systemName: "chevron.up") }.disabled(index == 0)
                    .accessibilityLabel(L("Szene \(index + 1) nach oben"))
                Button { scenes.removeAll { $0.id == scene.id }; resultURL = nil } label: { Image(systemName: "xmark") }
                    .accessibilityLabel(L("Szene \(index + 1) entfernen"))
                Button { move(index, 1) } label: { Image(systemName: "chevron.down") }.disabled(index == scenes.count - 1)
                    .accessibilityLabel(L("Szene \(index + 1) nach unten"))
            }
            .buttonStyle(.borderless)
            .disabled(busy)
        }
        .card()
    }

    private func move(_ index: Int, _ delta: Int) {
        let t = index + delta
        guard scenes.indices.contains(index), scenes.indices.contains(t) else { return }
        scenes.swapAt(index, t)
        A11y.announce("Szene jetzt an Position \(t + 1) von \(scenes.count)")
    }

    private static func thumb(_ img: UIImage) -> UIImage { img.scaled(maxSide: 200) }

    private static func clipScene(_ url: URL) async -> PromoScene {
        let dur = (try? await AVURLAsset(url: url).load(.duration).seconds) ?? 0
        let frame = await AttachmentLoader.videoFrames(url, count: 1).first
        let secs = Int(dur)
        return PromoScene(kind: .clip(url, duration: dur), label: String(format: "Clip %d:%02d", secs / 60, secs % 60), thumb: frame.map(thumb))
    }

    @MainActor
    private func loadPicks(_ items: [PhotosPickerItem]) async {
        loading = true; error = nil
        defer { loading = false; picks = [] }
        var skipped = 0
        for item in items {
            guard scenes.count < PromoRenderer.maxScenes else { skipped += 1; continue }
            if item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) }) {
                if let v = try? await item.loadTransferable(type: VideoFile.self) { scenes.append(await Self.clipScene(v.url)) }
                else { error = "Ein Video konnte nicht geladen werden." }
            } else if let data = try? await item.loadTransferable(type: Data.self), let img = UIImage(data: data) {
                let small = img.scaled(maxSide: 1600)
                scenes.append(PromoScene(kind: .image(small, fit: false), label: "Foto", thumb: Self.thumb(small)))
            }
        }
        if skipped > 0 { error = "Höchstens \(PromoRenderer.maxScenes) Szenen – \(skipped) nicht übernommen." }
        resultURL = nil
        announceLoaded()
    }

    @MainActor
    private func loadFiles(_ urls: [URL]) async {
        loading = true; error = nil
        defer { loading = false }
        var problems: [String] = []
        for url in urls {
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let name = url.lastPathComponent
            let ext = url.pathExtension.lowercased()
            let local = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + "-" + name)
            guard (try? FileManager.default.copyItem(at: url, to: local)) != nil else { problems.append("\(name): nicht lesbar"); continue }
            if ["jpg", "jpeg", "png", "heic", "webp", "gif"].contains(ext) {
                if scenes.count < PromoRenderer.maxScenes, let img = UIImage(contentsOfFile: local.path) {
                    let small = img.scaled(maxSide: 1600)
                    scenes.append(PromoScene(kind: .image(small, fit: false), label: "Foto", thumb: Self.thumb(small)))
                }
            } else if ["mp4", "mov", "m4v"].contains(ext) {
                if scenes.count < PromoRenderer.maxScenes { scenes.append(await Self.clipScene(local)) }
            } else if ext == "pdf", let doc = PDFDocument(url: local) {
                var text = ""
                for i in 0..<doc.pageCount { text += (doc.page(at: i)?.string ?? "") + "\n" }
                text = text.trimmingCharacters(in: .whitespacesAndNewlines)
                docs.append(PromoDoc(name: name, text: String(text.prefix(20_000))))
                for i in 0..<min(doc.pageCount, 5) where scenes.count < PromoRenderer.maxScenes {
                    guard let page = doc.page(at: i) else { continue }
                    let img = page.thumbnail(of: CGSize(width: 1400, height: 1400), for: .mediaBox)
                    scenes.append(PromoScene(kind: .image(img, fit: true), label: "PDF S. \(i + 1)", thumb: Self.thumb(img)))
                }
            } else {
                do {
                    let a = try AttachmentLoader.file(local)
                    docs.append(PromoDoc(name: name, text: a.text))
                } catch {
                    problems.append("\(name): \(friendly(error))")
                }
            }
        }
        if !problems.isEmpty { error = problems.joined(separator: "\n") }
        resultURL = nil
        announceLoaded()
    }

    /// VoiceOver: Bescheid geben, dass die gewählten Dateien da sind (Fehler werden gesondert angesagt).
    private func announceLoaded() {
        guard error == nil, !(scenes.isEmpty && docs.isEmpty) else { return }
        A11y.announce("Dateien gelesen – Szenen im Video: \(scenes.count)")
    }

    @MainActor
    private func writeTexts() async {
        if scenes.isEmpty && docs.isEmpty && about.trimmingCharacters(in: .whitespaces).isEmpty {
            error = "Füge zuerst Fotos, Videos oder Dateien hinzu oder beschreibe, was beworben werden soll."
            return
        }
        writing = true; error = nil; info = nil
        defer { writing = false }
        var images: [String] = []
        for s in scenes.prefix(6) {
            switch s.kind {
            case .image(let img, _): if let d = img.scaled(maxSide: 768).dataURL { images.append(d) }
            case .clip(let url, _): if let f = await AttachmentLoader.videoFrames(url, count: 1).first, let d = f.scaled(maxSide: 768).dataURL { images.append(d) }
            }
        }
        let docText = String(docs.filter { !$0.text.isEmpty }.map { "### \($0.name)\n\($0.text)" }.joined(separator: "\n\n").prefix(12_000))
        let n = scenes.count
        var prompt = "Erstelle Texte für ein kurzes Werbevideo (\(format.title), \(n) Szenen).\n"
        let topic = about.trimmingCharacters(in: .whitespacesAndNewlines)
        prompt += "Was beworben wird: \(topic.isEmpty ? "(nicht angegeben – aus Bildern und Unterlagen ableiten)" : topic)\n"
        if !images.isEmpty { prompt += "Die \(images.count) Bilder zeigen die Szenen 1–\(images.count) in Reihenfolge.\n" }
        if !docText.isEmpty { prompt += "\nUnterlagen:\n\(docText)\n" }
        prompt += """

        Antworte nur als JSON-Objekt mit den Feldern:
        "slogan": kurzer, einprägsamer Werbeslogan (max. 8 Wörter),
        "captions": Liste mit genau \(n) kurzen Einblendungen (je max. 6 Wörter, passend zur jeweiligen Szene, ohne Emojis),
        "cta": Aufruf zum Handeln (max. 4 Wörter, z. B. „Jetzt bestellen“),
        "name": Firmen- oder Produktname, nur wenn erkennbar, sonst leer,
        "contact": Webseite/Telefon/Adresse NUR wenn wörtlich in den Unterlagen oder Bildern, sonst leer – nichts erfinden.
        Alle Texte auf Deutsch, werbewirksam, ehrlich (keine falschen Versprechen oder Preise).
        """
        let messages = [
            ApiMessage(role: "system", text: "Du bist ein erfahrener Werbetexter für Social-Media-Videos."),
            ApiMessage(role: "user", text: prompt, images: images),
        ]
        var models = [settings.chatModel, MistralClient.fallbackModel, "mistral-medium-latest"]
        if settings.chatModel.contains("ministral") || settings.chatModel.contains("magistral") { models.removeFirst() }
        var raw = ""
        var lastError: Error?
        var seen = Set<String>()
        for m in models where seen.insert(m).inserted {
            do {
                raw = try await MistralClient.shared.complete(key: settings.key, model: m, messages: messages, json: true, temperature: 0.7)
                if !raw.isEmpty { break }
            } catch let e as APIError where e.code == 401 || e.code == 429 {
                error = friendly(e); return
            } catch {
                lastError = error
            }
        }
        guard let start = raw.firstIndex(of: "{"), let end = raw.lastIndex(of: "}"),
              let data = String(raw[start...end]).data(using: .utf8),
              let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            error = lastError.map(friendly) ?? "Die KI hat keine verwertbaren Texte geliefert."
            return
        }
        func str(_ k: String) -> String { (o[k] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        if !str("slogan").isEmpty { slogan = str("slogan") }
        if let caps = o["captions"] as? [Any] {
            for i in scenes.indices where i < caps.count {
                let c = (caps[i] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                if !c.isEmpty { scenes[i].caption = String(c.prefix(120)) }
            }
        }
        if !str("cta").isEmpty { endCta = str("cta") }
        if endName.isEmpty, !str("name").isEmpty { endName = str("name") }
        if endContact.isEmpty, !str("contact").isEmpty { endContact = str("contact") }
        info = "Werbetexte eingesetzt – du kannst alles noch ändern."
    }

    @MainActor
    private func create() async {
        guard !scenes.isEmpty, progress == nil else { return }
        progress = 0; error = nil; info = nil; resultURL = nil
        defer { progress = nil }
        do {
            let video = try await PromoRenderer.render(
                format: format, scenes: scenes, photo: photoSeconds, clip: clipSeconds, slogan: slogan, endCard: endCard, style: style
            ) { p in Task { @MainActor in if progress != nil { progress = p * 0.92 } } }
            if let musicURL {
                do {
                    resultURL = try await PromoRenderer.addMusic(video: video, music: musicURL)
                } catch {
                    ErrorLog.report(error, context: "Werbevideo-Musik")
                    info = "Musik konnte nicht eingefügt werden – Video ohne Ton erstellt."
                    resultURL = video
                }
            } else {
                resultURL = video
            }
            // Bei einem Hinweis (z. B. „Video ohne Ton erstellt“) wird dieser statt der Fertig-Meldung angesagt
            if info == nil { A11y.announce("Werbevideo fertig – Abspielen, Speichern und Teilen unten") }
        } catch {
            ErrorLog.report(error, context: "Werbevideo")
            self.error = "Werbevideo konnte nicht erstellt werden: \(friendly(error))"
        }
    }
}
