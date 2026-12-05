package com.magnit.pricefinder.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class PyaterochkaService private constructor(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("pyaterochka_prefs", Context.MODE_PRIVATE)

  private val client = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()

  var cookies: String
    get() = prefs.getString(KEY_COOKIES, "").orEmpty()
    private set(value) = prefs.edit().putString(KEY_COOKIES, value).apply()

  var userAgent: String
    get() = prefs.getString(KEY_UA, DEFAULT_UA).orEmpty().ifBlank { DEFAULT_UA }
    private set(value) = prefs.edit().putString(KEY_UA, value).apply()

  var sapCode: String
    get() = prefs.getString(KEY_SAP, "3CRL").orEmpty().ifBlank { "3CRL" }
    set(value) = prefs.edit().putString(KEY_SAP, value.trim().uppercase()).apply()

  val isConnected: Boolean
    get() = cookies.isNotBlank()

  fun saveSession(cookies: String, userAgent: String, detectedSapCode: String?) {
    this.cookies = cookies
    if (userAgent.isNotBlank()) this.userAgent = userAgent
    if (!detectedSapCode.isNullOrBlank()) this.sapCode = detectedSapCode
  }

  fun clearSession() {
    prefs.edit().remove(KEY_COOKIES).apply()
  }

  suspend fun searchProducts(term: String, limit: Int = 15): Result<List<AggregatedProduct>> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (!isConnected) error("Сначала войдите в Пятёрочку")
        val encoded = URLEncoder.encode(term.trim(), "UTF-8")
        val url = "https://5d.5ka.ru/api/catalog/v3/stores/$sapCode/search" +
          "?mode=store&include_restrict=true&q=$encoded&limit=$limit"

        val request = Request.Builder()
          .url(url)
          .get()
          .header("User-Agent", userAgent)
          .header("Accept", "application/json, text/plain, */*")
          .header("Origin", "https://5ka.ru")
          .header("Referer", "https://5ka.ru/")
          .header("Cookie", cookies)
          .build()

        client.newCall(request).execute().use { response ->
          val text = response.body?.string().orEmpty()
          if (response.code == 401 || response.code == 403) {
            error("Сессия Пятёрочки истекла (HTTP ${response.code}). Войдите снова.")
          }
          if (!response.isSuccessful) {
            error("Ошибка Пятёрочки: HTTP ${response.code}")
          }

          val root = JSONObject(text)
          val productsArr = root.optJSONArray("products") ?: JSONArray()
          val store = MagnitStore(
            storeCode = "5ka_$sapCode",
            address = "Пятёрочка (магазин $sapCode)",
            storeType = "5KA",
            storeTypeV2 = "5KA",
            latitude = 0.0,
            longitude = 0.0,
            openingHours = "См. на 5ka.ru",
          )

          val list = ArrayList<AggregatedProduct>(productsArr.length())
          for (i in 0 until productsArr.length()) {
            val obj = productsArr.optJSONObject(i) ?: continue
            val plu = obj.optString("plu").ifBlank { obj.optString("id") }
            val name = obj.optString("name")
            if (plu.isBlank() || name.isBlank()) continue

            val prices = obj.optJSONObject("prices")
            val regularRub = prices?.optString("regular")?.toDoubleOrNull()
              ?: obj.optDouble("price_reg__min", 0.0)
            val promoRub = prices?.optString("discount")?.toDoubleOrNull()
              ?: obj.optDouble("price_promo__min", 0.0)

            val activeRub = if (promoRub > 0.0) promoRub else regularRub
            if (activeRub <= 0.0) continue

            val priceKopecks = (activeRub * 100).toLong()
            val oldKopecks = if (promoRub > 0.0 && regularRub > promoRub) {
              (regularRub * 100).toLong()
            } else {
              null
            }

            val imageUrl = obj.optString("image_links")
              .takeIf { it.startsWith("http") }
              ?: obj.optJSONObject("image_links")
                ?.optJSONArray("normal")
                ?.optString(0)

            val offer = ProductOffer(
              store = store,
              productId = "5ka_$plu",
              name = "Пятёрочка: $name",
              priceKopecks = priceKopecks,
              oldPriceKopecks = oldKopecks,
              discountPercent = null,
              isPromotion = oldKopecks != null,
              quantity = 1,
              imageUrl = imageUrl,
              badges = listOf("Пятёрочка"),
            )

            list.add(
              AggregatedProduct(
                productId = offer.productId,
                name = offer.name,
                imageUrl = imageUrl,
                offers = listOf(offer),
              )
            )
          }
          list
        }
      }
    }

  companion object {
    private const val KEY_COOKIES = "cookies"
    private const val KEY_UA = "user_agent"
    private const val KEY_SAP = "sap_code"
    private const val DEFAULT_UA =
      "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var INSTANCE: PyaterochkaService? = null

    fun getInstance(context: Context): PyaterochkaService {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: PyaterochkaService(context).also { INSTANCE = it }
      }
    }
  }
}
