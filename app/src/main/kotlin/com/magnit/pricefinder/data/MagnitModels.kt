package com.magnit.pricefinder.data

import java.text.NumberFormat
import java.util.Locale

data class MagnitStore(
  val storeCode: String,
  val address: String,
  val storeType: String,
  val storeTypeV2: String,
  val latitude: Double,
  val longitude: Double,
  val openingHours: String,
) {
  val displayFormat: String
    get() = when (storeTypeV2.uppercase()) {
      "MM", "MAGNIT_EXPRESS", "EXPRESS" -> "Магнит у дома"
      "HYPERMARKET", "MAGNIT_EXTRA", "EXTRA" -> "Магнит Экстра"
      "SUPERMARKET", "FAMILY", "MAGNIT_FAMILY" -> "Магнит Семейный"
      "COSMETIC", "MAGNIT_COSMETIC" -> "Магнит Косметик"
      "OPT", "MAGNIT_OPT" -> "Магнит Опт"
      else -> "Магнит"
    }

  val apiStoreType: String
    get() = when (storeTypeV2.uppercase()) {
      "COSMETIC", "MAGNIT_COSMETIC" -> "4"
      else -> "1"
    }

  val apiCatalogType: String
    get() = when (storeTypeV2.uppercase()) {
      "COSMETIC", "MAGNIT_COSMETIC" -> "4"
      else -> "1"
    }

  val shortAddress: String
    get() = address
      .replace("г Москва, ", "")
      .replace("г Санкт-Петербург, ", "")
      .trim()
}

data class ProductOffer(
  val store: MagnitStore,
  val productId: String,
  val name: String,
  val priceKopecks: Long,
  val oldPriceKopecks: Long?,
  val discountPercent: Int?,
  val isPromotion: Boolean,
  val quantity: Int,
  val imageUrl: String?,
  val badges: List<String>,
)

data class AggregatedProduct(
  val productId: String,
  val name: String,
  val imageUrl: String?,
  val offers: List<ProductOffer>,
) {
  val minPriceKopecks: Long
    get() = offers.minOf { it.priceKopecks }

  val maxPriceKopecks: Long
    get() = offers.maxOf { it.priceKopecks }

  val storeCount: Int
    get() = offers.size

  val hasPromo: Boolean
    get() = offers.any { it.isPromotion || it.oldPriceKopecks != null }
}

data class CartItem(
  val productId: String,
  val productName: String,
  val imageUrl: String?,
  val storeCode: String,
  val storeFormat: String,
  val storeAddress: String,
  val apiStoreType: String,
  val apiCatalogType: String,
  val priceKopecks: Long,
  val quantity: Int = 1,
  val isBought: Boolean = false,
  val isOutOfStock: Boolean = false,
  val availableStock: Int? = null,
) {
  val key: String
    get() = "${productId}__${storeCode}"
}

data class StockStatus(
  val inStock: Boolean,
  val availableQuantity: Int,
  val currentPriceKopecks: Long?,
)

fun formatPriceRub(kopecks: Long): String {
  val rubles = kopecks / 100.0
  val nf = NumberFormat.getNumberInstance(Locale("ru", "RU")).apply {
    minimumFractionDigits = if (kopecks % 100L == 0L) 0 else 2
    maximumFractionDigits = 2
  }
  return "${nf.format(rubles)} ₽"
}

fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
  val r = 6371000.0
  val dLat = Math.toRadians(lat2 - lat1)
  val dLon = Math.toRadians(lon2 - lon1)
  val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
    kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
    kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
  val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
  return r * c
}

fun formatDistance(meters: Double): String {
  return if (meters < 1000.0) {
    "${meters.toInt()} м"
  } else {
    String.format(Locale("ru", "RU"), "%.1f км", meters / 1000.0)
  }
}
