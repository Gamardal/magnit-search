package com.magnit.pricefinder.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.magnit.pricefinder.data.CartRepository
import com.magnit.pricefinder.data.MagnitApiClient
import com.magnit.pricefinder.data.StockStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

class StockCheckWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result = coroutineScope {
    val repo = CartRepository.getInstance(applicationContext)
    val items = repo.items.value.filter { !it.isBought }
    if (items.isEmpty()) return@coroutineScope Result.success()

    val api = MagnitApiClient()
    val updates = mutableMapOf<String, StockStatus>()
    val newlyOutOfStock = items.filter { !it.isOutOfStock }.let { previouslyInStock ->
      val results = items.map { item ->
        async {
          val status = api.checkProductStock(
            productId = item.productId,
            storeCode = item.storeCode,
            storeType = item.apiStoreType,
            catalogType = item.apiCatalogType,
          ).getOrNull()
          item to status
        }
      }.awaitAll()

      results.forEach { (item, status) ->
        if (status != null) {
          updates[item.key] = status
        }
      }

      val prevKeys = previouslyInStock.map { it.key }.toSet()
      results.mapNotNull { (item, status) ->
        if (status != null && !status.inStock && item.key in prevKeys) item else null
      }
    }

    if (updates.isNotEmpty()) {
      repo.updateStockStatuses(updates)
    }

    if (newlyOutOfStock.isNotEmpty()) {
      NotificationHelper.notifyOutOfStock(applicationContext, newlyOutOfStock)
    }

    Result.success()
  }

  companion object {
    private const val WORK_NAME = "magnit_cart_stock_check"

    fun schedule(context: Context) {
      val request = PeriodicWorkRequestBuilder<StockCheckWorker>(15, TimeUnit.MINUTES)
        .build()
      WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
        WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
      )
    }
  }
}
