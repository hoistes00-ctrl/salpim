import UIKit
import WebKit
import AVFoundation
import UserNotifications

/// GitHub Pages의 살핌 화면을 여는 웹 화면 + 앱 기능 연결(window.SalpimIOS).
final class WebViewController: UIViewController, WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandler {
    static let home = "https://hoistes00-ctrl.github.io/salpim/"
    static let host = "hoistes00-ctrl.github.io"
    static let bg = UIColor(red: 0x10 / 255, green: 0x11 / 255, blue: 0x14 / 255, alpha: 1)

    private var web: WKWebView!
    private var watchingRole = ""
    private let saver = Saver()

    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = Self.bg
        makeWebView()
        load()

        let nc = NotificationCenter.default
        nc.addObserver(self, selector: #selector(becameActive), name: UIApplication.didBecomeActiveNotification, object: nil)
        nc.addObserver(self, selector: #selector(resignActive), name: UIApplication.willResignActiveNotification, object: nil)
        nc.addObserver(self, selector: #selector(audioInterrupted(_:)), name: AVAudioSession.interruptionNotification, object: nil)
    }

    private func load() {
        // 매번 새로 받아오도록 시각을 붙인다(GitHub Pages는 10분 동안 예전 화면을 캐시하기도 함)
        let t = Int(Date().timeIntervalSince1970 * 1000)
        web.load(URLRequest(url: URL(string: "\(Self.home)?app=ios&t=\(t)")!, cachePolicy: .reloadIgnoringLocalCacheData))
    }

    private func makeWebView() {
        let cfg = WKWebViewConfiguration()
        cfg.allowsInlineMediaPlayback = true
        cfg.allowsPictureInPictureMediaPlayback = true
        cfg.mediaTypesRequiringUserActionForPlayback = []
        cfg.websiteDataStore = .default()   // 저장한 카메라 이름 등(localStorage)을 계속 보관
        // 'iPhone' 등 원래 정보는 그대로 두고 끝에 앱 표시만 붙인다
        cfg.applicationNameForUserAgent = "Mobile/15E148 SalpimApp/\(Self.appVersion)"

        let ucc = WKUserContentController()
        ucc.addUserScript(WKUserScript(source: Bridge.script(version: Self.appVersion),
                                       injectionTime: .atDocumentStart, forMainFrameOnly: true))
        ucc.add(WeakHandler(self), name: "salpim")
        cfg.userContentController = ucc

        web = WKWebView(frame: view.bounds, configuration: cfg)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.isOpaque = false
        web.backgroundColor = Self.bg
        web.scrollView.backgroundColor = Self.bg
        web.scrollView.contentInsetAdjustmentBehavior = .never   // 화면이 안전 영역(노치)을 직접 처리
        web.allowsBackForwardNavigationGestures = false
        web.navigationDelegate = self
        web.uiDelegate = self
        if #available(iOS 16.4, *) {
            #if DEBUG
            web.isInspectable = true
            #endif
        }
        view.addSubview(web)
    }

    static var appVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "?"
    }

    private func js(_ code: String) {
        web?.evaluateJavaScript(code, completionHandler: nil)
    }

    private func tellWeb(_ key: String, _ value: Bool) {
        js("window.__salpimNative && window.__salpimNative('\(key)', \(value ? "true" : "false"))")
    }

    // MARK: - 앱 상태

    @objc private func becameActive() {
        tellWeb("active", true)
        refreshNotiState()
        UNUserNotificationCenter.current().removeAllDeliveredNotifications()
        if !watchingRole.isEmpty { activateAudio() }
    }

    @objc private func resignActive() {
        tellWeb("active", false)
    }

    @objc private func audioInterrupted(_ n: Notification) {
        // 전화 등으로 소리가 끊겼다 끝나면 다시 켠다(보는 기기의 지킴 소리 유지)
        guard let raw = n.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
              AVAudioSession.InterruptionType(rawValue: raw) == .ended, !watchingRole.isEmpty else { return }
        activateAudio()
        js("window.dispatchEvent(new Event('salpimresume'))")
    }

    private func activateAudio() {
        let s = AVAudioSession.sharedInstance()
        do {
            try s.setCategory(.playAndRecord, mode: .default,
                              options: [.mixWithOthers, .defaultToSpeaker, .allowBluetoothA2DP])
            try s.setActive(true)
        } catch {
            NSLog("audio session: \(error)")
        }
    }

    // MARK: - 웹 화면에서 부르는 것들 (window.SalpimIOS → webkit.messageHandlers.salpim)

    func userContentController(_ ucc: WKUserContentController, didReceive message: WKScriptMessage) {
        guard message.frameInfo.isMainFrame,
              message.frameInfo.securityOrigin.host == Self.host,
              let m = message.body as? [String: Any], let c = m["c"] as? String else { return }
        switch c {
        case "watch":
            watchingRole = m["role"] as? String ?? ""
            if !watchingRole.isEmpty { activateAudio() }
        case "screen":
            UIApplication.shared.isIdleTimerDisabled = (m["on"] as? Bool) ?? false
        case "notify":
            notify(title: m["title"] as? String ?? "살핌", body: m["body"] as? String ?? "", tag: m["tag"] as? String ?? "salpim")
        case "reqNoti":
            requestNotiPermission()
        case "saveBegin":
            saver.begin(id: m["id"] as? String ?? "", name: m["name"] as? String ?? "salpim", mime: m["mime"] as? String ?? "")
        case "saveChunk":
            saver.chunk(id: m["id"] as? String ?? "", b64: m["b64"] as? String ?? "")
        case "saveEnd":
            saver.end(id: m["id"] as? String ?? "") { [weak self] ok, place in
                let msg = ok ? "\(place)에 저장했습니다" : "저장하지 못했습니다"
                let esc = msg.replacingOccurrences(of: "'", with: "\\'")
                self?.js("window.dispatchEvent(new CustomEvent('salpimsaved', {detail: {ok: \(ok), msg: '\(esc)'}}))")
            }
        default:
            break
        }
    }

    // MARK: - 알림

    private func refreshNotiState() {
        UNUserNotificationCenter.current().getNotificationSettings { st in
            let ok = st.authorizationStatus == .authorized || st.authorizationStatus == .provisional
            DispatchQueue.main.async { self.tellWeb("noti", ok) }
        }
    }

    private func requestNotiPermission() {
        let center = UNUserNotificationCenter.current()
        center.getNotificationSettings { st in
            DispatchQueue.main.async {
                if st.authorizationStatus == .denied {
                    self.openAppSettings()   // 이미 거절했으면 설정 화면으로
                    return
                }
                center.requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in
                    self.refreshNotiState()
                }
            }
        }
    }

    private func notify(title: String, body: String, tag: String) {
        // 앱이 화면에 떠 있으면 웹 화면이 직접 알린다
        guard UIApplication.shared.applicationState != .active else { return }
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        content.threadIdentifier = tag
        // 같은 카메라의 알림은 하나로 바꿔 쓴다
        let req = UNNotificationRequest(identifier: tag, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(req, withCompletionHandler: nil)
    }

    private func openAppSettings() {
        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
    }

    // MARK: - 카메라·마이크 권한: 살핌 화면에서만 허용

    @available(iOS 15.0, *)
    func webView(_ webView: WKWebView, requestMediaCapturePermissionFor origin: WKSecurityOrigin,
                 initiatedByFrame frame: WKFrameInfo, type: WKMediaCaptureType,
                 decisionHandler: @escaping (WKPermissionDecision) -> Void) {
        decisionHandler(origin.host == Self.host ? .grant : .deny)
    }

    // MARK: - 이동: 살핌 화면 밖의 링크는 사파리로

    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard let url = action.request.url else { decisionHandler(.cancel); return }
        let scheme = url.scheme?.lowercased() ?? ""
        let inSubFrame = action.targetFrame.map { !$0.isMainFrame } ?? false
        if ["about", "blob", "data"].contains(scheme) || url.host == Self.host || inSubFrame {
            decisionHandler(.allow)
            return
        }
        UIApplication.shared.open(url)
        decisionHandler(.cancel)
    }

    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for action: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = action.request.url {
            if url.host == Self.host { webView.load(action.request) } else { UIApplication.shared.open(url) }
        }
        return nil
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        tellWeb("active", UIApplication.shared.applicationState == .active)
        refreshNotiState()
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        // 웹 화면 처리가 죽으면 다시 연다
        load()
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        showOffline(error)
    }

    private func showOffline(_ error: Error) {
        let html = """
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <body style="background:#101114;color:#e8e8ea;font:17px -apple-system,sans-serif;padding:48px 24px;text-align:center">
        <h2>살핌을 열 수 없습니다</h2><p>인터넷 연결을 확인한 뒤 다시 시도해 주세요.</p>
        <p><a href="\(Self.home)" style="display:inline-block;padding:12px 24px;border-radius:12px;background:#7cc4ff;color:#101114;text-decoration:none;font-weight:700">다시 시도</a></p>
        </body>
        """
        web.loadHTMLString(html, baseURL: URL(string: Self.home))
    }

    // MARK: - alert · confirm · prompt (웹 화면이 쓰는 확인 창)

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let a = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "확인", style: .default) { _ in completionHandler() })
        present(a, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let a = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "취소", style: .cancel) { _ in completionHandler(false) })
        a.addAction(UIAlertAction(title: "확인", style: .default) { _ in completionHandler(true) })
        present(a, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt prompt: String, defaultText: String?,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (String?) -> Void) {
        let a = UIAlertController(title: nil, message: prompt, preferredStyle: .alert)
        a.addTextField { $0.text = defaultText }
        a.addAction(UIAlertAction(title: "취소", style: .cancel) { _ in completionHandler(nil) })
        a.addAction(UIAlertAction(title: "확인", style: .default) { _ in completionHandler(a.textFields?.first?.text ?? "") })
        present(a, animated: true)
    }
}

/// WKUserContentController가 화면을 붙잡아 두지 않게(메모리 누수 방지)
private final class WeakHandler: NSObject, WKScriptMessageHandler {
    weak var target: WKScriptMessageHandler?
    init(_ t: WKScriptMessageHandler) { target = t }
    func userContentController(_ ucc: WKUserContentController, didReceive message: WKScriptMessage) {
        target?.userContentController(ucc, didReceive: message)
    }
}
