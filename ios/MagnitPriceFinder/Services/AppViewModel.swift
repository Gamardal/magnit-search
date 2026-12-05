import CoreLocation
import Foundation

@MainActor
final class AppViewModel: NSObject, ObservableObject, CLLocationManagerDelegate {
  @Published var locationQuery: String = "Москва"
  @Published var productQuery: String = ""
  @Published var stores: [MagnitStore] = []
  @Published var selectedStoreCodes: Set<String> = []
  @Published var singleStoreFilter: MagnitStore?
  @Published var isLoadingStores: Bool = false
  @Published var isSearchingProducts: Bool = false
  @Published var products: [AggregatedProduct] = []
  @Published var selectedProduct: AggregatedProduct?
  @Published var errorMessage: String?
  @Published var hasSearched: Bool = false
  @Published var userLocation: CLLocationCoordinate2D?

  private let api = MagnitApiClient()
  private let locationManager = CLLocationManager()
  private var pendingLocateRequest = false

  var activeStores: [MagnitStore] {
    if let single = singleStoreFilter { return [single] }
    if !selectedStoreCodes.isEmpty {
      return stores.filter { selectedStoreCodes.contains($0.storeCode) }
    }
    return Array(stores.prefix(10))
  }

  override init() {
    super.init()
    locationManager.delegate = self
    locationManager.desiredAccuracy = kCLLocationAccuracyHundredMeters
    Task { await loadStores("Москва") }
  }

  func locateNearbyStores() {
    let status = locationManager.authorizationStatus
    switch status {
    case .notDetermined:
      pendingLocateRequest = true
      locationManager.requestWhenInUseAuthorization()
    case .authorizedWhenInUse, .authorizedAlways:
      isLoadingStores = true
      pendingLocateRequest = true
      locationManager.requestLocation()
    default:
      errorMessage = "Разрешите доступ к геолокации в настройках iPhone"
    }
  }

  nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
    Task { @MainActor in
      if pendingLocateRequest && (manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways) {
        isLoadingStores = true
        manager.requestLocation()
      }
    }
  }

  nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
    guard let loc = locations.last else { return }
    Task { @MainActor in
      pendingLocateRequest = false
      userLocation = loc.coordinate
      let city = await api.defineCityByLocation(latitude: loc.coordinate.latitude, longitude: loc.coordinate.longitude)
      await loadStores(city ?? locationQuery)
    }
  }

  nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
    Task { @MainActor in
      pendingLocateRequest = false
      isLoadingStores = false
      errorMessage = "Не удалось определить геопозицию: \(error.localizedDescription)"
    }
  }

  func loadStores(_ query: String? = nil) async {
    let clean = (query ?? locationQuery).trimmingCharacters(in: .whitespacesAndNewlines)
    let target = clean.isEmpty ? "Москва" : clean
    locationQuery = target
    isLoadingStores = true
    errorMessage = nil
    singleStoreFilter = nil
    defer { isLoadingStores = false }

    do {
      var list = try await api.searchStores(query: target, limit: 60)
      if let userLoc = userLocation {
        list.sort { a, b in
          let da = (a.latitude == 0 && a.longitude == 0) ? Double.greatestFiniteMagnitude : distanceMeters(from: userLoc, toLat: a.latitude, toLon: a.longitude)
          let db = (b.latitude == 0 && b.longitude == 0) ? Double.greatestFiniteMagnitude : distanceMeters(from: userLoc, toLat: b.latitude, toLon: b.longitude)
          return da < db
        }
      }
      stores = list
      selectedStoreCodes = Set(list.prefix(10).map(\.storeCode))
      if list.isEmpty {
        errorMessage = "Магазины по запросу «\(target)» не найдены"
      }
    } catch {
      errorMessage = "Ошибка загрузки магазинов: \(error.localizedDescription)"
    }
  }

  func toggleStore(_ code: String) {
    singleStoreFilter = nil
    if selectedStoreCodes.contains(code) {
      selectedStoreCodes.remove(code)
    } else {
      selectedStoreCodes.insert(code)
    }
  }

  func selectAllStores(_ select: Bool) {
    singleStoreFilter = nil
    selectedStoreCodes = select ? Set(stores.prefix(15).map(\.storeCode)) : []
  }

  func searchProducts(_ overrideTerm: String? = nil) async {
    let term = (overrideTerm ?? productQuery).trimmingCharacters(in: .whitespacesAndNewlines)
    guard !term.isEmpty else { return }
    let targets = activeStores
    guard !targets.isEmpty else {
      errorMessage = "Выберите хотя бы один магазин на вкладке «Магазины»"
      return
    }

    productQuery = term
    isSearchingProducts = true
    errorMessage = nil
    hasSearched = true
    defer { isSearchingProducts = false }

    async let magnitTask = api.searchAcrossStores(term: term, stores: targets, limitPerStore: 20)
    async let fiveKaTask = PyaterochkaService.shared.searchProducts(term: term, limit: 15)
    let results = await magnitTask + fiveKaTask
    products = results
    if results.isEmpty {
      errorMessage = "По запросу «\(term)» ничего не найдено в выбранных магазинах"
    }
  }
}
