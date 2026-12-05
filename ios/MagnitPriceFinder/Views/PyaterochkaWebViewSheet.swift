import SwiftUI
import WebKit

struct PyaterochkaWebViewSheet: View {
  @Environment(\.dismiss) private var dismiss
  @ObservedObject var service = PyaterochkaService.shared
  @State private var sapCode: String = PyaterochkaService.shared.sapCode
  @State private var webView = WKWebView()

  var body: some View {
    NavigationStack {
      VStack(spacing: 8) {
        HStack {
          TextField("Код магазина (SAP, напр. 3CRL)", text: $sapCode)
            .textFieldStyle(.roundedBorder)
            .textInputAutocapitalization(.characters)
          Button("Магазины") {
            if let url = URL(string: "https://5ka.ru/stores/") {
              webView.load(URLRequest(url: url))
            }
          }
          .buttonStyle(.bordered)
        }
        .padding(.horizontal)
        .padding(.top, 8)

        FiveKaWebViewRepresentable(webView: webView) { detectedSap in
          sapCode = detectedSap
        }
      }
      .navigationTitle("Вход в Пятёрочку")
      .navigationBarTitleDisplayMode(.inline)
      .toolbar {
        ToolbarItem(placement: .topBarLeading) {
          Button("Закрыть") { dismiss() }
        }
        ToolbarItem(placement: .topBarTrailing) {
          Button("Готово") {
            webView.configuration.websiteDataStore.httpCookieStore.getAllCookies { cookies in
              let fiveKaCookies = cookies.filter { $0.domain.contains("5ka.ru") }
              let header = fiveKaCookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
              Task { @MainActor in
                service.saveSession(cookies: header, sapCode: sapCode)
                dismiss()
              }
            }
          }
          .fontWeight(.semibold)
        }
      }
    }
  }
}

private struct FiveKaWebViewRepresentable: UIViewRepresentable {
  let webView: WKWebView
  let onSapDetected: (String) -> Void

  func makeCoordinator() -> Coordinator {
    Coordinator(onSapDetected: onSapDetected)
  }

  func makeUIView(context: Context) -> WKWebView {
    webView.navigationDelegate = context.coordinator
    if webView.url == nil, let url = URL(string: "https://5ka.ru/") {
      webView.load(URLRequest(url: url))
    }
    return webView
  }

  func updateUIView(_ uiView: WKWebView, context: Context) {}

  final class Coordinator: NSObject, WKNavigationDelegate {
    let onSapDetected: (String) -> Void
    private lazy var customAnchors: [SecCertificate] = {
      ["russian_trusted_root_ca", "russian_trusted_sub_ca"].compactMap { name in
        guard let url = Bundle.main.url(forResource: name, withExtension: "cer"),
              let data = try? Data(contentsOf: url)
        else { return nil }
        return SecCertificateCreateWithData(nil, data as CFData)
      }
    }()

    init(onSapDetected: @escaping (String) -> Void) {
      self.onSapDetected = onSapDetected
    }

    func webView(
      _ webView: WKWebView,
      didReceive challenge: URLAuthenticationChallenge,
      completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
      guard challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
            let trust = challenge.protectionSpace.serverTrust
      else {
        completionHandler(.performDefaultHandling, nil)
        return
      }
      if SecTrustEvaluateWithError(trust, nil) {
        completionHandler(.useCredential, URLCredential(trust: trust))
        return
      }
      if !customAnchors.isEmpty {
        SecTrustSetAnchorCertificates(trust, customAnchors as CFArray)
        SecTrustSetAnchorCertificatesOnly(trust, false)
        if SecTrustEvaluateWithError(trust, nil) {
          completionHandler(.useCredential, URLCredential(trust: trust))
          return
        }
      }
      completionHandler(.performDefaultHandling, nil)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
      let js = """
      (function(){
        try {
          for (var i = 0; i < localStorage.length; i++) {
            var v = localStorage.getItem(localStorage.key(i));
            if (v && v.indexOf('sap_code') !== -1) return v;
          }
        } catch(e) {}
        return '';
      })()
      """
      webView.evaluateJavaScript(js) { result, _ in
        guard let text = result as? String,
              let range = text.range(of: #"sap_code[\\"]*:[\\"]*([A-Z0-9]{3,6})"#, options: .regularExpression)
        else { return }
        let matched = String(text[range])
        if let code = matched.components(separatedBy: CharacterSet.alphanumerics.inverted).last, !code.isEmpty {
          Task { @MainActor in self.onSapDetected(code) }
        }
      }
    }
  }
}
