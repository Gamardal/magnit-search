import SwiftUI
import UserNotifications
import YandexMapsMobile
#if canImport(FirebaseCore)
import FirebaseCore
#endif

@main
struct MagnitPriceFinderApp: App {
  @StateObject private var viewModel = AppViewModel()
  @StateObject private var cartStore = CartStore()

  init() {
    YMKMapKit.setApiKey("4803dd4f-a3f7-49e4-84b2-d765eb15d165")
    YMKMapKit.sharedInstance().onStart()
#if canImport(FirebaseCore)
    if Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
      FirebaseApp.configure()
    }
#endif
    UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
  }

  var body: some Scene {
    WindowGroup {
      MainTabView()
        .environmentObject(viewModel)
        .environmentObject(cartStore)
        .tint(Color(red: 0.90, green: 0.0, blue: 0.14))
        .onOpenURL { url in
          let urlStr = url.absoluteString
          if urlStr.lowercased().hasPrefix("magnitcart://room") {
            _ = cartStore.joinFamilyRoom(raw: urlStr)
          }
        }
    }
  }
}
