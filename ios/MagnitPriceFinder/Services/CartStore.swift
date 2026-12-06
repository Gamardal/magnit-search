import Foundation
import UserNotifications
#if canImport(FirebaseCore)
import FirebaseCore
#endif
#if canImport(FirebaseAuth)
import FirebaseAuth
#endif
#if canImport(FirebaseFirestore)
import FirebaseFirestore
#endif

@MainActor
final class CartStore: ObservableObject {
  @Published var items: [CartItem] = []
  @Published var storeAssignees: [String: String] = [:]
  @Published var familyRoomCode: String?
  @Published var syncError: String?
  @Published var statusMessage: String?
  @Published var isCheckingStock: Bool = false

  private let api = MagnitApiClient()
  private let defaults = UserDefaults.standard
  private let itemsKey = "magnit_cart_items"
  private let assigneesKey = "magnit_store_assignees"
  private let roomKey = "magnit_family_room"

#if canImport(FirebaseFirestore)
  private var roomListener: ListenerRegistration?
  private var itemsListener: ListenerRegistration?
#endif

  var isFirebaseConfigured: Bool {
#if canImport(FirebaseCore)
    return FirebaseApp.app() != nil
#else
    return false
#endif
  }

  init() {
    loadLocal()
    if let code = familyRoomCode {
      startListening(roomCode: code)
    }
  }

  func addOffer(_ offer: ProductOffer) {
    let key = "\(offer.productId)__\(offer.store.storeCode)"
    if let idx = items.firstIndex(where: { $0.key == key }) {
      items[idx].quantity += 1
      items[idx].priceKopecks = offer.priceKopecks
      items[idx].isOutOfStock = false
      pushItemIfSynced(items[idx])
    } else {
      let newItem = CartItem(
        productId: offer.productId,
        productName: offer.name,
        imageUrl: offer.imageUrl,
        storeCode: offer.store.storeCode,
        storeFormat: offer.store.displayFormat,
        storeAddress: offer.store.shortAddress,
        apiStoreType: offer.store.apiStoreType,
        apiCatalogType: offer.store.apiCatalogType,
        priceKopecks: offer.priceKopecks,
        quantity: 1,
        isBought: false,
        isOutOfStock: false,
        availableStock: offer.quantity > 0 ? offer.quantity : nil
      )
      items.append(newItem)
      pushItemIfSynced(newItem)
    }
    saveLocal()
    statusMessage = "Добавлено в корзину: \(offer.name)"
  }

  func updateQuantity(itemKey: String, delta: Int) {
    guard let idx = items.firstIndex(where: { $0.key == itemKey }) else { return }
    let next = items[idx].quantity + delta
    if next <= 0 {
      items.remove(at: idx)
      deleteItemIfSynced(itemKey)
    } else {
      items[idx].quantity = next
      pushItemIfSynced(items[idx])
    }
    saveLocal()
  }

  func toggleBought(itemKey: String) {
    guard let idx = items.firstIndex(where: { $0.key == itemKey }) else { return }
    items[idx].isBought.toggle()
    pushItemIfSynced(items[idx])
    saveLocal()
  }

  func removeItem(itemKey: String) {
    items.removeAll { $0.key == itemKey }
    deleteItemIfSynced(itemKey)
    saveLocal()
  }

  func clearBought() {
    let boughtKeys = items.filter(\.isBought).map(\.key)
    items.removeAll { $0.isBought }
    boughtKeys.forEach { deleteItemIfSynced($0) }
    saveLocal()
  }

  func setStoreAssignee(storeCode: String, assignee: String) {
    let trimmed = assignee.trimmingCharacters(in: .whitespacesAndNewlines)
    if trimmed.isEmpty {
      storeAssignees.removeValue(forKey: storeCode)
    } else {
      storeAssignees[storeCode] = trimmed
    }
    saveLocal()
    pushAssigneesIfSynced()
  }

  func createFamilyRoom() {
    let code = "FAM-\(Int.random(in: 1000...9999))"
    familyRoomCode = code
    defaults.set(code, forKey: roomKey)
    syncError = nil
    uploadLocalSnapshot(roomCode: code)
    startListening(roomCode: code)
    statusMessage = "Создана семейная комната: \(code)"
  }

  func joinFamilyRoom(raw: String) -> Bool {
    let cleaned = raw
      .replacingOccurrences(of: "magnitcart://room?code=", with: "", options: .caseInsensitive)
      .trimmingCharacters(in: .whitespacesAndNewlines)
      .uppercased()
      .filter { $0.isLetter || $0.isNumber || $0 == "-" }
    guard cleaned.count >= 4 else { return false }
    familyRoomCode = cleaned
    defaults.set(cleaned, forKey: roomKey)
    syncError = nil
    startListening(roomCode: cleaned)
    statusMessage = "Подключено к комнате: \(cleaned)"
    return true
  }

  func leaveFamilyRoom() {
    stopListening()
    familyRoomCode = nil
    defaults.removeObject(forKey: roomKey)
    syncError = nil
    statusMessage = "Вы вышли из семейной комнаты"
  }

  func checkStockNow() async {
    let unbought = items.filter { !$0.isBought }
    guard !unbought.isEmpty else {
      statusMessage = "В корзине нет активных товаров для проверки"
      return
    }
    isCheckingStock = true
    defer { isCheckingStock = false }

    var outOfStock: [CartItem] = []
    for item in unbought {
      if let status = await api.checkProductStock(
        productId: item.productId,
        storeCode: item.storeCode,
        storeType: item.apiStoreType,
        catalogType: item.apiCatalogType
      ), let idx = items.firstIndex(where: { $0.key == item.key }) {
        items[idx].isOutOfStock = !status.inStock
        items[idx].availableStock = status.availableQuantity
        if let p = status.currentPriceKopecks { items[idx].priceKopecks = p }
        pushItemIfSynced(items[idx])
        if !status.inStock {
          outOfStock.append(items[idx])
        }
      }
    }
    saveLocal()

    if outOfStock.isEmpty {
      statusMessage = "Все товары в корзине есть в наличии"
    } else {
      statusMessage = "Нет в наличии: \(outOfStock.count) поз."
      sendOutOfStockNotification(outOfStock)
    }
  }

  func buildShareText() -> String {
    if let code = familyRoomCode {
      return """
      👨‍👩‍👧‍👦 Присоединяйся к нашему семейному списку покупок «Магнит Поиск»!
      Код комнаты: \(code)
      Ссылка для входа: magnitcart://room?code=\(code)
      """
    }
    let grouped = Dictionary(grouping: items, by: \.storeCode)
    var lines = ["🛒 Список покупок (Магнит):"]
    for (storeCode, storeItems) in grouped {
      guard let first = storeItems.first else { continue }
      let who = storeAssignees[storeCode]
      let whoText = (who != nil && !who!.isEmpty) ? " (Идёт: \(who!))" : ""
      lines.append("\n📍 \(first.storeFormat): \(first.storeAddress)\(whoText)")
      for item in storeItems {
        let mark = item.isBought ? "✅" : "⬜"
        lines.append("  \(mark) \(item.productName) ×\(item.quantity) — \(formatPriceRub(item.priceKopecks * Int64(item.quantity)))")
      }
    }
    return lines.joined(separator: "\n")
  }

  private func sendOutOfStockNotification(_ missing: [CartItem]) {
    let content = UNMutableNotificationContent()
    content.title = missing.count == 1 ? "Товар закончился в магазине" : "Закончились товары в корзине (\(missing.count))"
    content.body = missing.map { "\($0.productName) (\($0.storeAddress))" }.joined(separator: "\n")
    content.sound = .default
    let req = UNNotificationRequest(identifier: "magnit_stock_\(Date().timeIntervalSince1970)", content: content, trigger: nil)
    UNUserNotificationCenter.current().add(req)
  }

  private func loadLocal() {
    if let data = defaults.data(forKey: itemsKey),
       let decoded = try? JSONDecoder().decode([CartItem].self, from: data) {
      items = decoded
    }
    if let map = defaults.dictionary(forKey: assigneesKey) as? [String: String] {
      storeAssignees = map
    }
    familyRoomCode = defaults.string(forKey: roomKey)
  }

  private func saveLocal() {
    if let data = try? JSONEncoder().encode(items) {
      defaults.set(data, forKey: itemsKey)
    }
    defaults.set(storeAssignees, forKey: assigneesKey)
  }

  // MARK: - Firebase Firestore Sync (matches Android schema: families/{roomCode}/items/{key})

  private func ensureFirebaseAuth(_ completion: @escaping () -> Void) {
#if canImport(FirebaseAuth) && canImport(FirebaseCore)
    guard isFirebaseConfigured else { return }
    if Auth.auth().currentUser != nil {
      completion()
      return
    }
    Auth.auth().signInAnonymously { _, _ in
      completion()
    }
#endif
  }

  private func startListening(roomCode: String) {
#if canImport(FirebaseFirestore)
    guard isFirebaseConfigured else {
      syncError = "Добавьте GoogleService-Info.plist для синхронизации Firebase"
      return
    }
    stopListening()
    ensureFirebaseAuth { [weak self] in
      guard let self else { return }
      let db = Firestore.firestore()
      let roomRef = db.collection("families").document(roomCode)

      let attachListeners = {
        self.roomListener = roomRef.addSnapshotListener { snapshot, error in
          if let error {
            Task { @MainActor in self.syncError = error.localizedDescription }
            return
          }
          let raw = snapshot?.data()?["assignees"] as? [String: String] ?? [:]
          Task { @MainActor in
            self.storeAssignees = raw
            self.saveLocal()
          }
        }

        self.itemsListener = roomRef.collection("items").addSnapshotListener { snapshot, error in
          if let error {
            Task { @MainActor in self.syncError = error.localizedDescription }
            return
          }
          let remote: [CartItem] = snapshot?.documents.compactMap { doc in
            let d = doc.data()
            guard
              let productId = d["productId"] as? String,
              let productName = d["productName"] as? String,
              let storeCode = d["storeCode"] as? String
            else { return nil }
            return CartItem(
              productId: productId,
              productName: productName,
              imageUrl: (d["imageUrl"] as? String).flatMap { $0.isEmpty ? nil : $0 },
              storeCode: storeCode,
              storeFormat: d["storeFormat"] as? String ?? "Магнит",
              storeAddress: d["storeAddress"] as? String ?? "",
              apiStoreType: d["apiStoreType"] as? String ?? "1",
              apiCatalogType: d["apiCatalogType"] as? String ?? "1",
              priceKopecks: (d["priceKopecks"] as? NSNumber)?.int64Value ?? 0,
              quantity: max(1, (d["quantity"] as? NSNumber)?.intValue ?? 1),
              isBought: d["isBought"] as? Bool ?? false,
              isOutOfStock: d["isOutOfStock"] as? Bool ?? false,
              availableStock: (d["availableStock"] as? NSNumber)?.intValue
            )
          } ?? []

          Task { @MainActor in
            self.items = remote.sorted { ($0.storeAddress + $0.productName) < ($1.storeAddress + $1.productName) }
            self.saveLocal()
            self.syncError = nil
          }
        }
      }

#if canImport(FirebaseAuth)
      if let uid = Auth.auth().currentUser?.uid {
        roomRef.setData(["members": FieldValue.arrayUnion([uid])], merge: true) { err in
          if let err {
            Task { @MainActor in self.syncError = err.localizedDescription }
            return
          }
          attachListeners()
        }
      } else {
        attachListeners()
      }
#else
      attachListeners()
#endif
    }
#endif
  }

  private func stopListening() {
#if canImport(FirebaseFirestore)
    roomListener?.remove()
    itemsListener?.remove()
    roomListener = nullCleanup()
    itemsListener = nullCleanup()
#endif
  }

#if canImport(FirebaseFirestore)
  private func nullCleanup() -> ListenerRegistration? { nil }
#endif

  private func pushItemIfSynced(_ item: CartItem) {
#if canImport(FirebaseFirestore)
    guard let code = familyRoomCode, isFirebaseConfigured else { return }
    ensureFirebaseAuth {
      var data: [String: Any] = [
        "productId": item.productId,
        "productName": item.productName,
        "imageUrl": item.imageUrl ?? "",
        "storeCode": item.storeCode,
        "storeFormat": item.storeFormat,
        "storeAddress": item.storeAddress,
        "apiStoreType": item.apiStoreType,
        "apiCatalogType": item.apiCatalogType,
        "priceKopecks": item.priceKopecks,
        "quantity": item.quantity,
        "isBought": item.isBought,
        "isOutOfStock": item.isOutOfStock,
      ]
      if let stock = item.availableStock {
        data["availableStock"] = stock
      }
      Firestore.firestore()
        .collection("families").document(code)
        .collection("items").document(item.key)
        .setData(data, merge: true)
    }
#endif
  }

  private func deleteItemIfSynced(_ key: String) {
#if canImport(FirebaseFirestore)
    guard let code = familyRoomCode, isFirebaseConfigured else { return }
    ensureFirebaseAuth {
      Firestore.firestore()
        .collection("families").document(code)
        .collection("items").document(key)
        .delete()
    }
#endif
  }

  private func pushAssigneesIfSynced() {
#if canImport(FirebaseFirestore)
    guard let code = familyRoomCode, isFirebaseConfigured else { return }
    ensureFirebaseAuth {
      Firestore.firestore()
        .collection("families").document(code)
        .setData(["assignees": self.storeAssignees], merge: true)
    }
#endif
  }

  private func uploadLocalSnapshot(roomCode: String) {
#if canImport(FirebaseFirestore)
    guard isFirebaseConfigured else { return }
    ensureFirebaseAuth {
      var payload: [String: Any] = ["assignees": self.storeAssignees]
#if canImport(FirebaseAuth)
      if let uid = Auth.auth().currentUser?.uid {
        payload["members"] = FieldValue.arrayUnion([uid])
      }
#endif
      Firestore.firestore()
        .collection("families").document(roomCode)
        .setData(payload, merge: true) { err in
          if err == nil {
            self.items.forEach { self.pushItemIfSynced($0) }
          }
        }
    }
#endif
  }
}
