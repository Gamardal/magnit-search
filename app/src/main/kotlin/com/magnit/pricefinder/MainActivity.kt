package com.magnit.pricefinder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.magnit.pricefinder.data.CartRepository
import com.magnit.pricefinder.notifications.NotificationHelper
import com.magnit.pricefinder.notifications.StockCheckWorker
import com.magnit.pricefinder.ui.theme.Theme
import com.yandex.mapkit.MapKitFactory

class MainActivity : ComponentActivity() {

  private val requestNotificationPermission =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

  override fun onCreate(savedInstanceState: Bundle?) {
    MapKitFactory.setApiKey("4803dd4f-a3f7-49e4-84b2-d765eb15d165")
    MapKitFactory.initialize(this)
    super.onCreate(savedInstanceState)

    NotificationHelper.ensureChannel(this)
    StockCheckWorker.schedule(this)
    requestNotificationsIfNeeded()
    handleDeepLink(intent)

    enableEdgeToEdge()
    setContent {
      Theme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          MainNavigation()
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    MapKitFactory.getInstance().onStart()
  }

  override fun onStop() {
    MapKitFactory.getInstance().onStop()
    super.onStop()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleDeepLink(intent)
  }

  private fun requestNotificationsIfNeeded() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  private fun handleDeepLink(intent: Intent?) {
    val dataUri = intent?.dataString ?: return
    val repo = CartRepository.getInstance(this)
    when {
      dataUri.startsWith("magnitcart://room") -> {
        repo.joinFamilyRoom(dataUri)
          .onSuccess { code ->
            Toast.makeText(this, "Подключено к семейной комнате: $code", Toast.LENGTH_LONG).show()
          }
      }
      dataUri.startsWith("magnitcart://list") -> {
        repo.importSharePayload(dataUri, replaceExisting = false)
          .onSuccess { count ->
            Toast.makeText(this, "Загружено товаров в корзину: $count", Toast.LENGTH_LONG).show()
          }
      }
    }
  }
}
