package com.magnit.pricefinder.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.magnit.pricefinder.MainActivity
import com.magnit.pricefinder.R
import com.magnit.pricefinder.data.CartItem

object NotificationHelper {
  private const val CHANNEL_ID = "magnit_stock_alerts"

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Наличие товаров в корзине",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Уведомления, когда товар из корзины заканчивается в выбранном магазине"
      }
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.createNotificationChannel(channel)
    }
  }

  fun notifyOutOfStock(context: Context, outOfStockItems: List<CartItem>) {
    if (outOfStockItems.isEmpty()) return
    ensureChannel(context)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra("open_tab", 2)
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      1001,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val title = if (outOfStockItems.size == 1) {
      "Товар закончился в магазине"
    } else {
      "Закончились товары в корзине (${outOfStockItems.size})"
    }

    val body = if (outOfStockItems.size == 1) {
      val item = outOfStockItems.first()
      "${item.productName} — нет в наличии (${item.storeAddress})"
    } else {
      outOfStockItems.joinToString("\n") { "• ${it.productName} (${it.storeAddress})" }
    }

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()

    NotificationManagerCompat.from(context).notify(2001, notification)
  }
}
