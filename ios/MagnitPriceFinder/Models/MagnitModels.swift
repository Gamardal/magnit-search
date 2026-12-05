import CoreLocation
import Foundation

struct MagnitStore: Identifiable, Hashable, Codable {
  var id: String { storeCode }
  let storeCode: String
  let address: String
  let storeType: String
  let storeTypeV2: String
  let latitude: Double
  let longitude: Double
  let openingHours: String

  var displayFormat: String {
    switch storeTypeV2.uppercased() {
    case "MM", "MAGNIT_EXPRESS", "EXPRESS": return "Магнит у дома"
    case "HYPERMARKET", "MAGNIT_EXTRA", "EXTRA": return "Магнит Экстра"
    case "SUPERMARKET", "FAMILY", "MAGNIT_FAMILY": return "Магнит Семейный"
    case "COSMETIC", "MAGNIT_COSMETIC": return "Магнит Косметик"
    case "OPT", "MAGNIT_OPT": return "Магнит Опт"
    default: return "Магнит"
    }
  }

  var apiStoreType: String {
    switch storeTypeV2.uppercased() {
    case "COSMETIC", "MAGNIT_COSMETIC": return "4"
    default: return "1"
    }
  }

  var apiCatalogType: String {
    switch storeTypeV2.uppercased() {
    case "COSMETIC", "MAGNIT_COSMETIC": return "4"
    default: return "1"
    }
  }

  var shortAddress: String {
    address
      .replacingOccurrences(of: "г Москва, ", with: "")
      .replacingOccurrences(of: "г Санкт-Петербург, ", with: "")
      .trimmingCharacters(in: .whitespacesAndNewlines)
  }
}

struct ProductOffer: Identifiable, Hashable {
  var id: String { "\(productId)__\(store.storeCode)" }
  let store: MagnitStore
  let productId: String
  let name: String
  let priceKopecks: Int64
  let oldPriceKopecks: Int64?
  let discountPercent: Int?
  let isPromotion: Bool
  let quantity: Int
  let imageUrl: String?
}

struct AggregatedProduct: Identifiable {
  var id: String { productId }
  let productId: String
  let name: String
  let imageUrl: String?
  let offers: [ProductOffer]

  var minPriceKopecks: Int64 { offers.map(\.priceKopecks).min() ?? 0 }
  var maxPriceKopecks: Int64 { offers.map(\.priceKopecks).max() ?? 0 }
  var storeCount: Int { offers.count }
  var hasPromo: Bool { offers.contains { $0.isPromotion || $0.oldPriceKopecks != nil } }
}

struct CartItem: Identifiable, Codable, Hashable {
  var id: String { key }
  var key: String { "\(productId)__\(storeCode)" }
  let productId: String
  let productName: String
  let imageUrl: String?
  let storeCode: String
  let storeFormat: String
  let storeAddress: String
  let apiStoreType: String
  let apiCatalogType: String
  var priceKopecks: Int64
  var quantity: Int
  var isBought: Bool
  var isOutOfStock: Bool
  var availableStock: Int?
}

struct StockStatus {
  let inStock: Bool
  let availableQuantity: Int
  let currentPriceKopecks: Int64?
}

func formatPriceRub(_ kopecks: Int64) -> String {
  let rubles = Double(kopecks) / 100.0
  let formatter = NumberFormatter()
  formatter.locale = Locale(identifier: "ru_RU")
  formatter.numberStyle = .decimal
  formatter.minimumFractionDigits = (kopecks % 100 == 0) ? 0 : 2
  formatter.maximumFractionDigits = 2
  return "\(formatter.string(from: NSNumber(value: rubles)) ?? "\(rubles)") ₽"
}

func distanceMeters(from: CLLocationCoordinate2D, toLat: Double, toLon: Double) -> Double {
  let a = CLLocation(latitude: from.latitude, longitude: from.longitude)
  let b = CLLocation(latitude: toLat, longitude: toLon)
  return a.distance(from: b)
}

func formatDistance(_ meters: Double) -> String {
  if meters < 1000 {
    return "\(Int(meters)) м"
  }
  return String(format: "%.1f км", meters / 1000.0)
}
