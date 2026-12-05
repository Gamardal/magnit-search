import Foundation

final class MagnitApiClient {
  private let trustDelegate = RussianTrustDelegate()
  private lazy var session: URLSession = {
    let config = URLSessionConfiguration.default
    config.timeoutIntervalForRequest = 15
    config.timeoutIntervalForResource = 25
    return URLSession(configuration: config, delegate: trustDelegate, delegateQueue: nil)
  }()

  func defineCityByLocation(latitude: Double, longitude: Double) async -> String? {
    guard let url = URL(string: "https://magnit.ru/webgate/v1/cities/define?latitude=\(latitude)&longitude=\(longitude)") else {
      return nil
    }
    var req = URLRequest(url: url)
    req.httpMethod = "GET"
    applyMagnitHeaders(&req)
    guard
      let (data, response) = try? await session.data(for: req),
      let http = response as? HTTPURLResponse,
      (200..<300).contains(http.statusCode),
      let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
      let city = obj["city"] as? String, !city.isEmpty
    else { return nil }
    return city
  }

  func searchStores(query: String, limit: Int = 30) async throws -> [MagnitStore] {
    let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
    let payload: [String: Any] = [
      "filters": [
        "query": clean.isEmpty ? "Москва" : clean,
        "storeTypes": [
          "STORE_TYPE_MM",
          "STORE_TYPE_EXPRESS",
          "STORE_TYPE_HYPERMARKET",
          "STORE_TYPE_SUPERMARKET",
          "STORE_TYPE_EXTRA",
          "STORE_TYPE_COSMETIC",
        ],
      ],
      "pagination": [
        "size": limit,
        "number": 1,
      ],
    ]

    let data = try await postJSON(path: "/v1/stores-facade/search/detail", body: payload)
    guard
      let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
      let items = root["data"] as? [[String: Any]]
    else { return [] }

    return items.compactMap { obj in
      guard
        let ext = obj["externalId"] as? [String: Any],
        ext["owner"] as? String == "OWNER_MAGNIT",
        (obj["isActive"] as? Bool ?? true),
        let storeCode = ext["storeCode"] as? String, !storeCode.isEmpty
      else { return nil }

      let coords = obj["coordinates"] as? [String: Any]
      let hours = extractOpeningHours(obj["timetableList"] as? [[String: Any]])
      return MagnitStore(
        storeCode: storeCode,
        address: obj["address"] as? String ?? "Адрес не указан",
        storeType: obj["storeType"] as? String ?? "STORE_TYPE_MM",
        storeTypeV2: obj["storeTypeV2"] as? String ?? "MM",
        latitude: coords?["latitude"] as? Double ?? 0,
        longitude: coords?["longitude"] as? Double ?? 0,
        openingHours: hours
      )
    }
  }

  func searchProductsInStore(term: String, store: MagnitStore, limit: Int = 20) async -> [ProductOffer] {
    let payload: [String: Any] = [
      "term": term.trimmingCharacters(in: .whitespacesAndNewlines),
      "pagination": ["limit": limit, "offset": 0],
      "sort": ["order": "desc", "type": "popularity"],
      "storeCode": store.storeCode,
      "storeType": store.apiStoreType,
      "catalogType": store.apiCatalogType,
    ]

    guard
      let data = try? await postJSON(path: "/v2/goods/search", body: payload),
      let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
      let items = root["items"] as? [[String: Any]]
    else { return [] }

    return items.compactMap { item in
      if (item["isMissing"] as? Bool) == true { return nil }
      guard
        let id = item["id"] as? String, !id.isEmpty,
        let name = item["name"] as? String, !name.isEmpty,
        let priceNum = item["price"] as? NSNumber, priceNum.int64Value > 0
      else { return nil }

      let price = priceNum.int64Value
      let promo = item["promotion"] as? [String: Any]
      let isPromo = promo?["isPromotion"] as? Bool ?? false
      let oldPrice = (promo?["oldPrice"] as? NSNumber)?.int64Value
      let discount = (promo?["discountPercent"] as? NSNumber)?.intValue
      let qty = (item["quantity"] as? NSNumber)?.intValue ?? 0
      let gallery = item["gallery"] as? [[String: Any]]
      let imageUrl = gallery?.first?["url"] as? String

      return ProductOffer(
        store: store,
        productId: id,
        name: name,
        priceKopecks: price,
        oldPriceKopecks: (oldPrice != nil && oldPrice! > price) ? oldPrice : nil,
        discountPercent: (discount != nil && discount! > 0) ? discount : nil,
        isPromotion: isPromo,
        quantity: qty,
        imageUrl: imageUrl
      )
    }
  }

  func searchAcrossStores(term: String, stores: [MagnitStore], limitPerStore: Int = 20) async -> [AggregatedProduct] {
    guard !term.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, !stores.isEmpty else {
      return []
    }

    var allOffers: [ProductOffer] = []
    await withTaskGroup(of: [ProductOffer].self) { group in
      for store in stores {
        group.addTask {
          await self.searchProductsInStore(term: term, store: store, limit: limitPerStore)
        }
      }
      for await offers in group {
        allOffers.append(contentsOf: offers)
      }
    }

    let grouped = Dictionary(grouping: allOffers, by: \.productId)
    return grouped.values.compactMap { group in
      let sorted = group.sorted { $0.priceKopecks < $1.priceKopecks }
      guard let first = sorted.first else { return nil }
      return AggregatedProduct(
        productId: first.productId,
        name: first.name,
        imageUrl: sorted.compactMap(\.imageUrl).first,
        offers: sorted
      )
    }.sorted {
      if $0.storeCount != $1.storeCount { return $0.storeCount > $1.storeCount }
      return $0.minPriceKopecks < $1.minPriceKopecks
    }
  }

  func checkProductStock(
    productId: String,
    storeCode: String,
    storeType: String,
    catalogType: String
  ) async -> StockStatus? {
    guard let url = URL(
      string: "https://magnit.ru/webgate/v2/goods/\(productId)/stores/\(storeCode)?storetype=\(storeType)&catalogtype=\(catalogType)"
    ) else { return nil }

    var req = URLRequest(url: url)
    req.httpMethod = "GET"
    applyMagnitHeaders(&req)

    guard let (data, response) = try? await session.data(for: req),
          let http = response as? HTTPURLResponse
    else { return nil }

    if http.statusCode == 404 {
      return StockStatus(inStock: false, availableQuantity: 0, currentPriceKopecks: nil)
    }
    guard (200..<300).contains(http.statusCode),
          let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
    else { return nil }

    let isMissing = obj["isMissing"] as? Bool ?? false
    let qty = (obj["quantity"] as? NSNumber)?.intValue ?? 0
    let price = (obj["price"] as? NSNumber)?.int64Value
    return StockStatus(
      inStock: !isMissing && qty > 0,
      availableQuantity: qty,
      currentPriceKopecks: (price != nil && price! > 0) ? price : nil
    )
  }

  private func postJSON(path: String, body: [String: Any]) async throws -> Data {
    guard let url = URL(string: "https://magnit.ru/webgate\(path)") else {
      throw URLError(.badURL)
    }
    var req = URLRequest(url: url)
    req.httpMethod = "POST"
    req.httpBody = try JSONSerialization.data(withJSONObject: body)
    req.setValue("application/json", forHTTPHeaderField: "Content-Type")
    applyMagnitHeaders(&req)

    let (data, response) = try await session.data(for: req)
    if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
      throw NSError(domain: "MagnitAPI", code: http.statusCode)
    }
    return data
  }

  private func applyMagnitHeaders(_ req: inout URLRequest) {
    req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
    req.setValue("application/json", forHTTPHeaderField: "Accept")
    req.setValue("Web", forHTTPHeaderField: "x-platform-version")
    req.setValue("2026.12.4-16.51", forHTTPHeaderField: "x-app-version")
    req.setValue("magnit", forHTTPHeaderField: "x-client-name")
  }

  private func extractOpeningHours(_ list: [[String: Any]]?) -> String {
    guard let list else { return "Уточняйте в магазине" }
    for entry in list where (entry["key"] as? String) == "WORKING_TIMETABLE_TYPE_STORE" {
      guard let value = entry["value"] as? [String: Any] else { continue }
      if (value["is24hOpen"] as? Bool) == true { return "Круглосуточно" }
      if let monday = (value["weeklySchedule"] as? [String: Any])?["monday"] as? [String: Any],
         let daily = monday["dailySchedule"] as? [String: Any],
         let open = daily["openingTime"] as? String,
         let close = daily["closingTime"] as? String,
         !open.isEmpty, !close.isEmpty {
        return "\(open)–\(close)"
      }
    }
    return "Уточняйте в магазине"
  }
}

private final class RussianTrustDelegate: NSObject, URLSessionDelegate {
  private lazy var customAnchors: [SecCertificate] = {
    ["russian_trusted_root_ca", "russian_trusted_sub_ca"].compactMap { name in
      guard
        let url = Bundle.main.url(forResource: name, withExtension: "cer"),
        let data = try? Data(contentsOf: url)
      else { return nil }
      return SecCertificateCreateWithData(nil, data as CFData)
    }
  }()

  func urlSession(
    _ session: URLSession,
    didReceive challenge: URLAuthenticationChallenge,
    completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
  ) {
    guard
      challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
      let serverTrust = challenge.protectionSpace.serverTrust
    else {
      completionHandler(.performDefaultHandling, nil)
      return
    }

    if SecTrustEvaluateWithError(serverTrust, nil) {
      completionHandler(.useCredential, URLCredential(trust: serverTrust))
      return
    }

    if !customAnchors.isEmpty {
      SecTrustSetAnchorCertificates(serverTrust, customAnchors as CFArray)
      SecTrustSetAnchorCertificatesOnly(serverTrust, false)
      if SecTrustEvaluateWithError(serverTrust, nil) {
        completionHandler(.useCredential, URLCredential(trust: serverTrust))
        return
      }
    }

    completionHandler(.performDefaultHandling, nil)
  }
}
