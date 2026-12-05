import SwiftUI
import WebKit

struct PyaterochkaWebViewSheet: View {
  @Environment(\.dismiss) private var dismiss
  @ObservedObject var service = PyaterochkaService.shared
  @State private var sapCode: String = PyaterochkaService.shared.sapCode
  @State private var webViewRef: WKWebView?
  @State private var isLoading: Bool = true
  @State private var errorText: String?

  var body: some View {
    NavigationStack {
      VStack(spacing: 8) {
        HStack {
          TextField("Код магазина (SAP, напр. 3CRL)", text: $sapCode)
            .textFieldStyle(.roundedBorder)
            .textInputAutocapitalization(.characters)
          Button("Магазины") {
            if let url = URL(string: "https://5ka.ru/stores/") {
              webViewRef?.load(URLRequest(url: url))
            }
          }
          .buttonStyle(.bordered)
        }
        .padding(.horizontal)
        .padding(.top, 8)

        if isLoading {
          ProgressView("Загрузка 5ka.ru...")
            .padding(.vertical, 4)
        }

        if let err = errorText {
          Text(err)
            .font(.caption)
            .foregroundStyle(.red)
            .padding(.horizontal)
        }

        FiveKaWebViewRepresentable(
          onCreated: { webViewRef = $0 },
          onLoadingChange: { isLoading = $0 },
          onError: { errorText = $0 },
          onSapDetected: { sapCode = $0 }
        )
      }
      .navigationTitle("Вход в Пятёрочку")
      .navigationBarTitleDisplayMode(.inline)
      .toolbar {
        ToolbarItem(placement: .topBarLeading) {
          Button("Закрыть") { dismiss() }
        }
        ToolbarItem(placement: .topBarTrailing) {
          Button("Готово") {
            guard let wv = webViewRef else {
              dismiss()
              return
            }
            wv.configuration.websiteDataStore.httpCookieStore.getAllCookies { cookies in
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
  let onCreated: (WKWebView) -> Void
  let onLoadingChange: (Bool) -> Void
  let onError: (String?) -> Void
  let onSapDetected: (String) -> Void

  func makeCoordinator() -> Coordinator {
    Coordinator(
      onLoadingChange: onLoadingChange,
      onError: onError,
      onSapDetected: onSapDetected
    )
  }

  func makeUIView(context: Context) -> WKWebView {
    let config = WKWebViewConfiguration()
    config.allowsInlineMediaPlayback = true
    let wv = WKWebView(frame: .zero, configuration: config)
    wv.navigationDelegate = context.coordinator
    wv.customUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1"
    if let url = URL(string: "https://5ka.ru/") {
      wv.load(URLRequest(url: url))
    }
    DispatchQueue.main.async {
      onCreated(wv)
    }
    return wv
  }

  func updateUIView(_ uiView: WKWebView, context: Context) {}

  final class Coordinator: NSObject, WKNavigationDelegate {
    let onLoadingChange: (Bool) -> Void
    let onError: (String?) -> Void
    let onSapDetected: (String) -> Void

    private lazy var customAnchors: [SecCertificate] = {
      ["russian_trusted_root_ca", "russian_trusted_sub_ca"].compactMap { name in
        guard let url = Bundle.main.url(forResource: name, withExtension: "cer"),
              let data = try? Data(contentsOf: url)
        else { return nil }
        return SecCertificateCreateWithData(nil, data as CFData)
      }
    }()

    init(
      onLoadingChange: @escaping (Bool) -> Void,
      onError: @escaping (String?) -> Void,
      onSapDetected: @escaping (String) -> Void
    ) {
      self.onLoadingChange = onLoadingChange
      self.onError = onError
      self.onSapDetected = onSapDetected
    }

    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
      Task { @MainActor in
        onLoadingChange(true)
        onError(nil)
      }
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
      Task { @MainActor in
        onLoadingChange(false)
        onError("Ошибка загрузки: \(error.localizedDescription)")
      }
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
      Task { @MainActor in
        onLoadingChange(false)
        onError("Не удалось открыть сайт: \(error.localizedDescription)")
      }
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
      Task { @MainActor in onLoadingChange(false) }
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
