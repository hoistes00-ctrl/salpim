import SwiftUI
import UserNotifications

/// 살핌 아이폰·아이패드 앱.
/// 화면(index.html)은 앱에 넣지 않고 GitHub Pages 주소를 그대로 연다(안드로이드 앱과 같음).
/// 그래서 저장소에 올린 변경은 앱을 다시 설치하지 않아도 다음 실행 때 바로 적용된다.
/// 앱 쪽은 웹만으로는 안 되는 일(휴대폰 알림, 화면 켜 두기, 백그라운드에서 소리 유지, 사진·영상 저장)만 맡는다.
@main
struct SalpimApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate

    var body: some Scene {
        WindowGroup {
            WebScreen()
                .ignoresSafeArea()
                .background(Color(red: 0x10 / 255, green: 0x11 / 255, blue: 0x14 / 255))
                .preferredColorScheme(.dark)
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    // 앱이 화면에 떠 있을 때는 웹 화면이 직접 알리므로 휴대폰 알림을 띄우지 않는다
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        completionHandler()
    }
}

struct WebScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> WebViewController { WebViewController() }
    func updateUIViewController(_ vc: WebViewController, context: Context) {}
}
