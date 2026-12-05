package com.magnit.pricefinder.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class CartRepository private constructor(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("magnit_cart_prefs", Context.MODE_PRIVATE)

  private val _items = MutableStateFlow<List<CartItem>>(emptyList())
  val items: StateFlow<List<CartItem>> = _items.asStateFlow()

  private val _storeAssignees = MutableStateFlow<Map<String, String>>(emptyMap())
  val storeAssignees: StateFlow<Map<String, String>> = _storeAssignees.asStateFlow()

  private val _familyRoomCode = MutableStateFlow<String?>(null)
  val familyRoomCode: StateFlow<String?> = _familyRoomCode.asStateFlow()

  private val _syncError = MutableStateFlow<String?>(null)
  val syncError: StateFlow<String?> = _syncError.asStateFlow()

  private val syncManager = FirebaseSyncManager(
    onRemoteItemsChanged = { remoteItems ->
      saveItemsLocalOnly(remoteItems)
      _syncError.value = null
    },
    onRemoteAssigneesChanged = { remoteAssignees ->
      saveAssigneesLocalOnly(remoteAssignees)
    },
    onSyncError = { msg ->
      _syncError.value = msg
    },
  )

  init {
    reloadFromPrefs()
    _familyRoomCode.value?.let { code ->
      syncManager.startListening(code)
    }
  }

  fun reloadFromPrefs() {
    _items.value = readItemsFromPrefs()
    _storeAssignees.value = readAssigneesFromPrefs()
    _familyRoomCode.value = prefs.getString(KEY_FAMILY_ROOM, null)?.takeIf { it.isNotBlank() }
  }

  fun createFamilyRoom(): String {
    val code = FirebaseSyncManager.generateRoomCode()
    prefs.edit().putString(KEY_FAMILY_ROOM, code).apply()
    _familyRoomCode.value = code
    _syncError.value = null
    syncManager.uploadLocalSnapshot(code, _items.value, _storeAssignees.value)
    syncManager.startListening(code)
    return code
  }

  fun joinFamilyRoom(rawCode: String): Result<String> = runCatching {
    val extracted = Regex("""magnitcart://room\?code=([A-Za-z0-9-]+)""", RegexOption.IGNORE_CASE)
      .find(rawCode.trim())
      ?.groupValues
      ?.getOrNull(1)
      ?: rawCode

    val normalized = FirebaseSyncManager.normalizeRoomCode(extracted)
    if (normalized.length < 4) error("Введите код комнаты (например: FAM-4829)")

    prefs.edit().putString(KEY_FAMILY_ROOM, normalized).apply()
    _familyRoomCode.value = normalized
    _syncError.value = null
    syncManager.startListening(normalized)
    normalized
  }

  fun leaveFamilyRoom() {
    syncManager.stopListening()
    prefs.edit().remove(KEY_FAMILY_ROOM).apply()
    _familyRoomCode.value = null
    _syncError.value = null
  }

  fun addOffer(offer: ProductOffer) {
    val current = _items.value.toMutableList()
    val key = "${offer.productId}__${offer.store.storeCode}"
    val idx = current.indexOfFirst { it.key == key }
    val updatedItem = if (idx >= 0) {
      val existing = current[idx]
      existing.copy(
        quantity = existing.quantity + 1,
        priceKopecks = offer.priceKopecks,
        isOutOfStock = false,
      ).also { current[idx] = it }
    } else {
      CartItem(
        productId = offer.productId,
        productName = offer.name,
        imageUrl = offer.imageUrl,
        storeCode = offer.store.storeCode,
        storeFormat = offer.store.displayFormat,
        storeAddress = offer.store.shortAddress,
        apiStoreType = offer.store.apiStoreType,
        apiCatalogType = offer.store.apiCatalogType,
        priceKopecks = offer.priceKopecks,
        quantity = 1,
        isBought = false,
        isOutOfStock = false,
        availableStock = offer.quantity.takeIf { it > 0 },
      ).also { current.add(it) }
    }
    saveItemsLocalOnly(current)
    _familyRoomCode.value?.let { syncManager.pushItem(it, updatedItem) }
  }

  fun updateQuantity(itemKey: String, delta: Int) {
    val current = _items.value.toMutableList()
    val idx = current.indexOfFirst { it.key == itemKey }
    if (idx < 0) return
    val nextQty = current[idx].quantity + delta
    if (nextQty <= 0) {
      current.removeAt(idx)
      saveItemsLocalOnly(current)
      _familyRoomCode.value?.let { syncManager.deleteItem(it, itemKey) }
    } else {
      val updated = current[idx].copy(quantity = nextQty)
      current[idx] = updated
      saveItemsLocalOnly(current)
      _familyRoomCode.value?.let { syncManager.pushItem(it, updated) }
    }
  }

  fun toggleBought(itemKey: String) {
    var updatedItem: CartItem? = null
    val current = _items.value.map {
      if (it.key == itemKey) {
        it.copy(isBought = !it.isBought).also { next -> updatedItem = next }
      } else {
        it
      }
    }
    saveItemsLocalOnly(current)
    val room = _familyRoomCode.value
    val target = updatedItem
    if (room != null && target != null) {
      syncManager.pushItem(room, target)
    }
  }

  fun removeItem(itemKey: String) {
    saveItemsLocalOnly(_items.value.filterNot { it.key == itemKey })
    _familyRoomCode.value?.let { syncManager.deleteItem(it, itemKey) }
  }

  fun clearBought() {
    val boughtKeys = _items.value.filter { it.isBought }.map { it.key }
    saveItemsLocalOnly(_items.value.filterNot { it.isBought })
    val room = _familyRoomCode.value ?: return
    boughtKeys.forEach { syncManager.deleteItem(room, it) }
  }

  fun clearAll() {
    val allKeys = _items.value.map { it.key }
    saveItemsLocalOnly(emptyList())
    saveAssigneesLocalOnly(emptyMap())
    val room = _familyRoomCode.value ?: return
    allKeys.forEach { syncManager.deleteItem(room, it) }
    syncManager.pushAssignees(room, emptyMap())
  }

  fun setStoreAssignee(storeCode: String, assignee: String) {
    val next = _storeAssignees.value.toMutableMap()
    if (assignee.isBlank()) {
      next.remove(storeCode)
    } else {
      next[storeCode] = assignee.trim()
    }
    saveAssigneesLocalOnly(next)
    _familyRoomCode.value?.let { syncManager.pushAssignees(it, next) }
  }

  fun updateStockStatuses(updates: Map<String, StockStatus>) {
    val changedItems = mutableListOf<CartItem>()
    val current = _items.value.map { item ->
      val status = updates[item.key] ?: return@map item
      item.copy(
        isOutOfStock = !status.inStock,
        availableStock = status.availableQuantity,
        priceKopecks = status.currentPriceKopecks ?: item.priceKopecks,
      ).also { changedItems.add(it) }
    }
    saveItemsLocalOnly(current)
    val room = _familyRoomCode.value ?: return
    changedItems.forEach { syncManager.pushItem(room, it) }
  }

  fun buildShareText(): String {
    val roomCode = _familyRoomCode.value
    if (roomCode != null) {
      return buildString {
        appendLine("👨‍👩‍👧‍👦 Присоединяйся к нашему семейному списку покупок «Магнит Поиск»!")
        appendLine("Код комнаты: $roomCode")
        appendLine("Ссылка для входа: magnitcart://room?code=$roomCode")
      }
    }

    val currentItems = _items.value
    val assignees = _storeAssignees.value
    val grouped = currentItems.groupBy { it.storeCode }

    val sb = StringBuilder()
    sb.appendLine("🛒 Общий список покупок (Магнит):")
    sb.appendLine()

    grouped.forEach { (storeCode, storeItems) ->
      val first = storeItems.first()
      val who = assignees[storeCode]
      sb.append("📍 ${first.storeFormat}: ${first.storeAddress}")
      if (!who.isNullOrBlank()) sb.append(" (Идёт: $who)")
      sb.appendLine()
      storeItems.forEach { item ->
        val mark = if (item.isBought) "✅" else "⬜"
        val sum = formatPriceRub(item.priceKopecks * item.quantity)
        sb.appendLine("  $mark ${item.productName} ×${item.quantity} — $sum")
      }
      sb.appendLine()
    }

    val payloadJson = JSONObject().apply {
      put("items", itemsToJsonArray(currentItems))
      put("assignees", JSONObject(assignees))
    }.toString()

    val encoded = Base64.encodeToString(
      payloadJson.toByteArray(Charsets.UTF_8),
      Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
    )
    sb.appendLine("Чтобы загрузить список в приложение «Магнит Поиск», скопируйте это сообщение или откройте ссылку:")
    sb.appendLine("magnitcart://list?d=$encoded")
    return sb.toString()
  }

  fun importSharePayload(rawInput: String, replaceExisting: Boolean = false): Result<Int> = runCatching {
    val token = extractEncodedToken(rawInput)
      ?: error("Не найден код списка (magnitcart://list?d=...)")

    val decoded = String(
      Base64.decode(token, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
      Charsets.UTF_8,
    )
    val root = JSONObject(decoded)
    val importedItems = jsonArrayToItems(root.optJSONArray("items") ?: JSONArray())
    if (importedItems.isEmpty()) error("Список пуст")

    val importedAssignees = mutableMapOf<String, String>()
    val assigneesObj = root.optJSONObject("assignees")
    if (assigneesObj != null) {
      assigneesObj.keys().forEach { k ->
        val v = assigneesObj.optString(k)
        if (v.isNotBlank()) importedAssignees[k] = v
      }
    }

    if (replaceExisting) {
      saveItemsLocalOnly(importedItems)
      saveAssigneesLocalOnly(importedAssignees)
    } else {
      val merged = _items.value.associateBy { it.key }.toMutableMap()
      importedItems.forEach { item ->
        merged[item.key] = item
      }
      saveItemsLocalOnly(merged.values.toList())

      val mergedAssignees = _storeAssignees.value.toMutableMap()
      mergedAssignees.putAll(importedAssignees)
      saveAssigneesLocalOnly(mergedAssignees)
    }
    _familyRoomCode.value?.let { syncManager.uploadLocalSnapshot(it, _items.value, _storeAssignees.value) }
    importedItems.size
  }

  private fun extractEncodedToken(raw: String): String? {
    val trimmed = raw.trim()
    val linkMatch = Regex("""magnitcart://list\?d=([A-Za-z0-9_-]+)""").find(trimmed)
    if (linkMatch != null) return linkMatch.groupValues[1]

    val prefixMatch = Regex("""MAGNIT_LIST:([A-Za-z0-9_-]+)""").find(trimmed)
    if (prefixMatch != null) return prefixMatch.groupValues[1]

    if (Regex("""^[A-Za-z0-9_-]{20,}$""").matches(trimmed)) return trimmed
    return null
  }

  private fun saveItemsLocalOnly(list: List<CartItem>) {
    _items.value = list
    prefs.edit().putString(KEY_ITEMS, itemsToJsonArray(list).toString()).apply()
  }

  private fun saveAssigneesLocalOnly(map: Map<String, String>) {
    _storeAssignees.value = map
    prefs.edit().putString(KEY_ASSIGNEES, JSONObject(map).toString()).apply()
  }

  private fun readItemsFromPrefs(): List<CartItem> {
    val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
    return runCatching { jsonArrayToItems(JSONArray(raw)) }.getOrElse { emptyList() }
  }

  private fun readAssigneesFromPrefs(): Map<String, String> {
    val raw = prefs.getString(KEY_ASSIGNEES, null) ?: return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      buildMap {
        obj.keys().forEach { k ->
          put(k, obj.optString(k))
        }
      }
    }.getOrElse { emptyMap() }
  }

  private fun itemsToJsonArray(list: List<CartItem>): JSONArray {
    val arr = JSONArray()
    list.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("productId", item.productId)
          put("productName", item.productName)
          put("imageUrl", item.imageUrl ?: "")
          put("storeCode", item.storeCode)
          put("storeFormat", item.storeFormat)
          put("storeAddress", item.storeAddress)
          put("apiStoreType", item.apiStoreType)
          put("apiCatalogType", item.apiCatalogType)
          put("priceKopecks", item.priceKopecks)
          put("quantity", item.quantity)
          put("isBought", item.isBought)
          put("isOutOfStock", item.isOutOfStock)
          item.availableStock?.let { put("availableStock", it) }
        }
      )
    }
    return arr
  }

  private fun jsonArrayToItems(arr: JSONArray): List<CartItem> {
    val result = ArrayList<CartItem>(arr.length())
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      result.add(
        CartItem(
          productId = obj.optString("productId"),
          productName = obj.optString("productName"),
          imageUrl = obj.optString("imageUrl").takeIf { it.isNotBlank() },
          storeCode = obj.optString("storeCode"),
          storeFormat = obj.optString("storeFormat", "Магнит"),
          storeAddress = obj.optString("storeAddress"),
          apiStoreType = obj.optString("apiStoreType", "1"),
          apiCatalogType = obj.optString("apiCatalogType", "1"),
          priceKopecks = obj.optLong("priceKopecks", 0L),
          quantity = obj.optInt("quantity", 1).coerceAtLeast(1),
          isBought = obj.optBoolean("isBought", false),
          isOutOfStock = obj.optBoolean("isOutOfStock", false),
          availableStock = if (obj.has("availableStock")) obj.optInt("availableStock") else null,
        )
      )
    }
    return result
  }

  companion object {
    private const val KEY_ITEMS = "cart_items"
    private const val KEY_ASSIGNEES = "store_assignees"
    private const val KEY_FAMILY_ROOM = "family_room_code"

    @Volatile
    private var INSTANCE: CartRepository? = null

    fun getInstance(context: Context): CartRepository {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: CartRepository(context).also { INSTANCE = it }
      }
    }
  }
}
