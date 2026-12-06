package com.magnit.pricefinder.ui.main

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.magnit.pricefinder.data.MagnitStore
import com.magnit.pricefinder.data.distanceMeters
import com.magnit.pricefinder.data.formatDistance
import com.yandex.mapkit.Animation
import com.yandex.mapkit.geometry.BoundingBox
import com.yandex.mapkit.geometry.Geometry
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.map.CameraPosition
import com.yandex.mapkit.map.MapObjectTapListener
import com.yandex.mapkit.map.PlacemarkMapObject
import com.yandex.mapkit.mapview.MapView
import com.yandex.runtime.image.ImageProvider
import java.lang.ref.WeakReference

@Composable
fun StoreMapView(
  stores: List<MagnitStore>,
  selectedStoreCodes: Set<String>,
  userLocation: Pair<Double, Double>?,
  onToggleStore: (String) -> Unit,
  onOpenStoreCatalog: (MagnitStore) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var focusedStore by remember(stores) { mutableStateOf<MagnitStore?>(null) }
  var lastStoresKey by remember { mutableStateOf("") }
  var lastCameraKey by remember { mutableStateOf("") }
  var lastSelectedKey by remember { mutableStateOf("") }
  val placemarkMap = remember { mutableMapOf<String, PlacemarkMapObject>() }
  val tapListeners = remember { mutableListOf<MapObjectTapListener>() }

  val currentOnToggle by rememberUpdatedState(onToggleStore)

  val validStores = remember(stores) {
    stores.filter { it.latitude != 0.0 && it.longitude != 0.0 }
  }

  val selectedIcon = remember(context) {
    ImageProvider.fromBitmap(createPinBitmap(context, 0xFFE60023.toInt(), true))
  }
  val unselectedIcon = remember(context) {
    ImageProvider.fromBitmap(createPinBitmap(context, 0xFF757575.toInt(), false))
  }
  val userIcon = remember(context) {
    ImageProvider.fromBitmap(createPinBitmap(context, 0xFF1976D2.toInt(), true))
  }

  val mapView = remember {
    MapView(context).apply {
      mapWindow.map.move(
        CameraPosition(Point(55.7558, 37.6173), 12f, 0f, 0f)
      )
    }
  }

  DisposableEffect(lifecycleOwner, mapView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> mapView.onStart()
        Lifecycle.Event.ON_STOP -> mapView.onStop()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    AndroidView(
      factory = { mapView },
      modifier = Modifier.fillMaxSize(),
      update = { view ->
        val map = view.mapWindow.map
        val storesKey = validStores.joinToString(",") { it.storeCode }
        val selectedKey = selectedStoreCodes.sorted().joinToString(",")
        val cameraKey = "$storesKey|${userLocation?.first},${userLocation?.second}"

        if (storesKey != lastStoresKey) {
          lastStoresKey = storesKey
          lastSelectedKey = selectedKey
          map.mapObjects.clear()
          placemarkMap.clear()
          tapListeners.clear()

          userLocation?.let { (uLat, uLon) ->
            map.mapObjects.addPlacemark().apply {
              geometry = Point(uLat, uLon)
              setIcon(userIcon)
            }
          }

          validStores.forEach { store ->
            val isSelected = store.storeCode in selectedStoreCodes
            val placemark = map.mapObjects.addPlacemark().apply {
              geometry = Point(store.latitude, store.longitude)
              setIcon(if (isSelected) selectedIcon else unselectedIcon)
            }
            val listener = MapObjectTapListener { _, _ ->
              focusedStore = store
              currentOnToggle(store.storeCode)
              true
            }
            placemark.addTapListener(WeakReference(listener))
            tapListeners.add(listener)
            placemarkMap[store.storeCode] = placemark
          }
        } else if (selectedKey != lastSelectedKey) {
          lastSelectedKey = selectedKey
          validStores.forEach { store ->
            val icon = if (store.storeCode in selectedStoreCodes) selectedIcon else unselectedIcon
            placemarkMap[store.storeCode]?.setIcon(icon)
          }
        }

        if ((validStores.isNotEmpty() || userLocation != null) && cameraKey != lastCameraKey) {
          lastCameraKey = cameraKey
          if (userLocation != null) {
            map.move(
              CameraPosition(Point(userLocation.first, userLocation.second), 14f, 0f, 0f),
              Animation(Animation.Type.SMOOTH, 0.4f),
              null,
            )
          } else if (validStores.size == 1) {
            val s = validStores.first()
            map.move(
              CameraPosition(Point(s.latitude, s.longitude), 15f, 0f, 0f),
              Animation(Animation.Type.SMOOTH, 0.4f),
              null,
            )
          } else {
            val minLat = validStores.minOf { it.latitude }
            val maxLat = validStores.maxOf { it.latitude }
            val minLon = validStores.minOf { it.longitude }
            val maxLon = validStores.maxOf { it.longitude }
            val box = BoundingBox(
              Point(minLat - 0.005, minLon - 0.005),
              Point(maxLat + 0.005, maxLon + 0.005),
            )
            val camPos = map.cameraPosition(Geometry.fromBoundingBox(box))
            map.move(
              CameraPosition(camPos.target, (camPos.zoom - 0.5f).coerceAtLeast(3f), 0f, 0f),
              Animation(Animation.Type.SMOOTH, 0.4f),
              null,
            )
          }
        }
      },
    )

    focusedStore?.let { store ->
      val isSelected = store.storeCode in selectedStoreCodes
      Card(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(12.dp),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = store.displayFormat,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            val distText = userLocation?.let { (uLat, uLon) ->
              formatDistance(distanceMeters(uLat, uLon, store.latitude, store.longitude)) + " • "
            }.orEmpty()
            Text(
              text = "$distText${store.openingHours}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = store.address,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isSelected) {
              Button(
                onClick = { onToggleStore(store.storeCode) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
              ) {
                Text("Выбран ✓")
              }
            } else {
              OutlinedButton(
                onClick = { onToggleStore(store.storeCode) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
              ) {
                Text("Выбрать")
              }
            }
            Spacer(Modifier.width(4.dp))
            FilledTonalButton(
              onClick = { onOpenStoreCatalog(store) },
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Text("Цены")
            }
          }
          TextButton(
            onClick = {
              val uri = Uri.parse(
                "https://yandex.ru/maps/?pt=${store.longitude},${store.latitude}&z=17&l=map"
              )
              context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
          ) {
            Text("Открыть в Яндекс.Картах", style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }
  }
}

private fun createPinBitmap(context: Context, fillColor: Int, selected: Boolean): Bitmap {
  val density = context.resources.displayMetrics.density
  val size = (28 * density).toInt().coerceAtLeast(32)
  val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)

  val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.WHITE
    style = Paint.Style.FILL
  }
  val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = fillColor
    style = Paint.Style.FILL
  }

  val radius = size / 2f
  canvas.drawCircle(radius, radius, radius - 1f, borderPaint)
  canvas.drawCircle(radius, radius, radius - 3.5f * density, fillPaint)

  if (selected) {
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.WHITE
      style = Paint.Style.FILL
    }
    canvas.drawCircle(radius, radius, 4f * density, dotPaint)
  }

  return bitmap
}
