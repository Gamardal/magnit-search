package com.magnit.pricefinder.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MagnitApiClient {
  private val client = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  suspend fun defineCityByLocation(latitude: Double, longitude: Double): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val url = "https://magnit.ru/webgate/v1/cities/define?latitude=$latitude&longitude=$longitude"
        val request = Request.Builder()
          .url(url)
          .get()
          .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
          .header("Accept", "application/json")
          .header("x-platform-version", "Web")
          .header("x-app-version", "2026.12.4-16.51")
          .header("x-client-name", "magnit")
          .build()

        client.newCall(request).execute().use { response ->
          val text = response.body?.string().orEmpty()
          if (!response.isSuccessful) error("HTTP ${response.code}")
          val obj = JSONObject(text)
          obj.optString("city").takeIf { it.isNotBlank() } ?: "Москва"
        }
      }
    }

  suspend fun searchStores(query: String, limit: Int = 30): Result<List<MagnitStore>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = query.trim().ifEmpty { "Москва" }
        val payload = JSONObject().apply {
          put(
            "filters",
            JSONObject().apply {
              put("query", trimmed)
              put(
                "storeTypes",
                JSONArray(
                  listOf(
                    "STORE_TYPE_MM",
                    "STORE_TYPE_EXPRESS",
                    "STORE_TYPE_HYPERMARKET",
                    "STORE_TYPE_SUPERMARKET",
                    "STORE_TYPE_EXTRA",
                    "STORE_TYPE_COSMETIC",
                  )
                ),
              )
            },
          )
          put(
            "pagination",
            JSONObject().apply {
              put("size", limit)
              put("number", 1)
            },
          )
        }

        val responseText = postJson("/v1/stores-facade/search/detail", payload)
        val root = JSONObject(responseText)
        val data = root.optJSONArray("data") ?: JSONArray()
        val stores = ArrayList<MagnitStore>(data.length())

        for (i in 0 until data.length()) {
          val obj = data.optJSONObject(i) ?: continue
          val externalId = obj.optJSONObject("externalId") ?: continue
          if (externalId.optString("owner") != "OWNER_MAGNIT") continue
          if (!obj.optBoolean("isActive", true)) continue

          val storeCode = externalId.optString("storeCode")
          if (storeCode.isBlank()) continue

          val coords = obj.optJSONObject("coordinates")
          val hours = extractOpeningHours(obj.optJSONArray("timetableList"))

          stores.add(
            MagnitStore(
              storeCode = storeCode,
              address = obj.optString("address", "Адрес не указан"),
              storeType = obj.optString("storeType", "STORE_TYPE_MM"),
              storeTypeV2 = obj.optString("storeTypeV2", "MM"),
              latitude = coords?.optDouble("latitude", 0.0) ?: 0.0,
              longitude = coords?.optDouble("longitude", 0.0) ?: 0.0,
              openingHours = hours,
            )
          )
        }
        stores
      }
    }

  suspend fun searchProductsInStore(
    term: String,
    store: MagnitStore,
    limit: Int = 20,
  ): List<ProductOffer> = withContext(Dispatchers.IO) {
    runCatching {
      val payload = JSONObject().apply {
        put("term", term.trim())
        put(
          "pagination",
          JSONObject().apply {
            put("limit", limit)
            put("offset", 0)
          },
        )
        put(
          "sort",
          JSONObject().apply {
            put("order", "desc")
            put("type", "popularity")
          },
        )
        put("storeCode", store.storeCode)
        put("storeType", store.apiStoreType)
        put("catalogType", store.apiCatalogType)
      }

      val responseText = postJson("/v2/goods/search", payload)
      val root = JSONObject(responseText)
      val items = root.optJSONArray("items") ?: JSONArray()
      val offers = ArrayList<ProductOffer>(items.length())

      for (i in 0 until items.length()) {
        val item = items.optJSONObject(i) ?: continue
        if (item.optBoolean("isMissing", false)) continue

        val id = item.optString("id")
        val name = item.optString("name")
        val price = item.optLong("price", -1L)
        if (id.isBlank() || name.isBlank() || price <= 0L) continue

        val promo = item.optJSONObject("promotion")
        val isPromo = promo?.optBoolean("isPromotion", false) ?: false
        val oldPrice = promo?.let {
          if (it.isNull("oldPrice")) null else it.optLong("oldPrice", 0L).takeIf { p -> p > price }
        }
        val discountPercent = promo?.let {
          if (it.isNull("discountPercent")) null else it.optInt("discountPercent", 0).takeIf { d -> d > 0 }
        }

        val quantity = item.optInt("quantity", 0)
        val gallery = item.optJSONArray("gallery")
        val imageUrl = gallery?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }

        val badgesArr = item.optJSONArray("badges")
        val badges = buildList {
          if (badgesArr != null) {
            for (b in 0 until badgesArr.length()) {
              val text = badgesArr.optJSONObject(b)?.optString("text")?.trim()
              if (!text.isNullOrBlank()) add(text)
            }
          }
        }

        offers.add(
          ProductOffer(
            store = store,
            productId = id,
            name = name,
            priceKopecks = price,
            oldPriceKopecks = oldPrice,
            discountPercent = discountPercent,
            isPromotion = isPromo,
            quantity = quantity,
            imageUrl = imageUrl,
            badges = badges,
          )
        )
      }
      offers
    }.getOrElse { emptyList() }
  }

  suspend fun searchAcrossStores(
    term: String,
    stores: List<MagnitStore>,
    limitPerStore: Int = 20,
  ): List<AggregatedProduct> = coroutineScope {
    if (term.isBlank() || stores.isEmpty()) return@coroutineScope emptyList()
    val semaphore = Semaphore(5)
    val allOffers = stores.map { store ->
      async {
        semaphore.withPermit {
          searchProductsInStore(term = term, store = store, limit = limitPerStore)
        }
      }
    }.awaitAll().flatten()

    allOffers
      .groupBy { it.productId }
      .values
      .map { group ->
        val sortedOffers = group.sortedBy { it.priceKopecks }
        val first = sortedOffers.first()
        AggregatedProduct(
          productId = first.productId,
          name = first.name,
          imageUrl = sortedOffers.firstNotNullOfOrNull { it.imageUrl },
          offers = sortedOffers,
        )
      }
      .sortedWith(
        compareByDescending<AggregatedProduct> { it.storeCount }
          .thenBy { it.minPriceKopecks }
      )
  }

  private fun postJson(path: String, body: JSONObject): String {
    val request = Request.Builder()
      .url("https://magnit.ru/webgate$path")
      .post(body.toString().toRequestBody(jsonMediaType))
      .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
      .header("Accept", "application/json")
      .header("Content-Type", "application/json")
      .header("x-platform-version", "Web")
      .header("x-app-version", "2026.12.4-16.51")
      .header("x-client-name", "magnit")
      .build()

    client.newCall(request).execute().use { response ->
      val text = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        error("HTTP ${response.code}: $text")
      }
      return text
    }
  }

  suspend fun checkProductStock(
    productId: String,
    storeCode: String,
    storeType: String,
    catalogType: String,
  ): Result<StockStatus> = withContext(Dispatchers.IO) {
    runCatching {
      val url = "https://magnit.ru/webgate/v2/goods/$productId/stores/$storeCode" +
        "?storetype=$storeType&catalogtype=$catalogType"
      val request = Request.Builder()
        .url(url)
        .get()
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        .header("Accept", "application/json")
        .header("x-platform-version", "Web")
        .header("x-app-version", "2026.12.4-16.51")
        .header("x-client-name", "magnit")
        .build()

      client.newCall(request).execute().use { response ->
        if (response.code == 404) {
          return@runCatching StockStatus(inStock = false, availableQuantity = 0, currentPriceKopecks = null)
        }
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          error("HTTP ${response.code}: $text")
        }
        val obj = JSONObject(text)
        val isMissing = obj.optBoolean("isMissing", false)
        val qty = obj.optInt("quantity", 0)
        val price = obj.optLong("price", 0L).takeIf { it > 0L }
        val inStock = !isMissing && qty > 0
        StockStatus(inStock = inStock, availableQuantity = qty, currentPriceKopecks = price)
      }
    }
  }

  private fun extractOpeningHours(timetableList: JSONArray?): String {
    if (timetableList == null) return "Время работы не указано"
    for (i in 0 until timetableList.length()) {
      val entry = timetableList.optJSONObject(i) ?: continue
      if (entry.optString("key") == "WORKING_TIMETABLE_TYPE_STORE") {
        val value = entry.optJSONObject("value") ?: continue
        if (value.optBoolean("is24hOpen", false)) return "Круглосуточно"
        val monday = value.optJSONObject("weeklySchedule")
          ?.optJSONObject("monday")
          ?.optJSONObject("dailySchedule")
        if (monday != null) {
          val open = monday.optString("openingTime", "")
          val close = monday.optString("closingTime", "")
          if (open.isNotBlank() && close.isNotBlank()) return "$open–$close"
        }
      }
    }
    return "Уточняйте в магазине"
  }
}
