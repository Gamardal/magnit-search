import Foundation

@MainActor
final class AppViewModel: ObservableObject {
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

  private let api = MagnitApiClient()

  var activeStores: [MagnitStore] {
    if let single = singleStoreFilter { return [single] }
    if !selectedStoreCodes.isEmpty {
      return stores.filter { selectedStoreCodes.contains($0.storeCode) }
    }
    return Array(stores.prefix(10))
  }

  init() {
    Task { await loadStores("Москва") }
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
      let list = try await api.searchStores(query: target, limit: 30)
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

    let results = await api.searchAcrossStores(term: term, stores: targets, limitPerStore: 20)
    products = results
    if results.isEmpty {
      errorMessage = "По запросу «\(term)» ничего не найдено в выбранных магазинах"
    }
  }
}
