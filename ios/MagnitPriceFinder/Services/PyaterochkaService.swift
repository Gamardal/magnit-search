import Foundation

@MainActor
final class PyaterochkaService: ObservableObject {
  static let shared = PyaterochkaService()

  @Published var isConnected: Bool = false
  @Published var sapCode: String = "3CRL"

  private let defaults = UserDefaults.standard
  private let cookiesKey = "5ka_cookies"
  private let sapKey = "5ka_sap_code"
  private let trustDelegate = RussianTrustDelegate()
  private lazy var session: URLSession = {
    let config = URLSessionConfiguration.default
    config.timeoutIntervalForRequest = 15
    return URLSession(configuration: config, delegate: trustDelegate, delegateQueue: nil)
  }()

  private init() {
    let savedCookies = defaults.string(forKey: cookiesKey) ?? ""
    sapCode = defaults.string(forKey: sapKey) ?? "3CRL"
    isConnected = !savedCookies.isEmpty
  }

  func saveSession(cookies: String, sapCode: String) {
    let cleanSap = sapCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
    let finalSap = cleanSap.isEmpty ? "3CRL" : cleanSap
    defaults.set(cookies, forKey: cookiesKey)
    defaults.set(finalSap, forKey: sapKey)
    self.sapCode = finalSap
    self.isConnected = !cookies.isEmpty
  }

  func searchProducts(term: String, limit: Int = 15) async -> [AggregatedProduct] {
    guard isConnected, let cookies = defaults.string(forKey: cookiesKey), !cookies.isEmpty else {
      return []
    }
    let encoded = term.trimmingCharacters(in: .whitespacesAndNewlines)
      .addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
    guard let url = URL(
      string: "https://5d.5ka.ru/api/catalog/v3/stores/\(sapCode)/search?mode=store&include_restrict=true&q=\(encoded)&limit=\(limit)"
    ) else { return [] }

    var req = URLRequest(url: url)
    req.httpMethod = "GET"
    req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 16_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.0 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
    req.setValue("application/json, text/plain, */*", forHTTPHeaderField: "Accept")
    req.setValue("https://5ka.ru", forHTTPHeaderField: "Origin")
    req.setValue("https://5ka.ru/", forHTTPHeaderField: "Referer")
    req.setValue(cookies, forHTTPHeaderField: "Cookie")

    guard
      let (data, response) = try? await session.data(for: req),
      let http = response as? HTTPURLResponse,
      (200..<300).contains(http.statusCode),
      let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
      let products = root["products"] as? [[String: Any]]
    else { return [] }

    let store = MagnitStore(
      storeCode: "5ka_\(sapCode)",
      address: "Пятёрочка (магазин \(sapCode))",
      storeType: "5KA",
      storeTypeV2: "5KA",
      latitude: 0,
      longitude: 0,
      openingHours: "См. на 5ka.ru"
    )

    return products.compactMap { obj in
      let plu = (obj["plu"] as? String) ?? (obj["id"] as? NSNumber)?.stringValue ?? ""
      guard let name = obj["name"] as? String, !plu.isEmpty, !name.isEmpty else { return nil }

      let prices = obj["prices"] as? [String: Any]
      let regular = Double(prices?["regular"] as? String ?? "") ?? (obj["price_reg__min"] as? NSNumber)?.doubleValue ?? 0
      let promo = Double(prices?["discount"] as? String ?? "") ?? (obj["price_promo__min"] as? NSNumber)?.doubleValue ?? 0
      let active = promo > 0 ? promo : regular
      guard active > 0 else { return nil }

      let priceKopecks = Int64(active * 100)
      let oldKopecks: Int64? = (promo > 0 && regular > promo) ? Int64(regular * 100) : nil
      let imageUrl = (obj["image_links"] as? [String: Any])?["normal"] as? [String]

      let offer = ProductOffer(
        store: store,
        productId: "5ka_\(plu)",
        name: "Пятёрочка: \(name)",
        priceKopecks: priceKopecks,
        oldPriceKopecks: oldKopecks,
        discountPercent: nil,
        isPromotion: oldKopecks != nil,
        quantity: 1,
        imageUrl: imageUrl?.first
      )
      return AggregatedProduct(
        productId: offer.productId,
        name: offer.name,
        imageUrl: offer.imageUrl,
        offers: [offer]
      )
    }
  }
}
