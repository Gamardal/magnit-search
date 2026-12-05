package com.magnit.pricefinder.ui.main

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.magnit.pricefinder.data.MagnitStore
import com.magnit.pricefinder.data.distanceMeters
import com.magnit.pricefinder.data.formatDistance
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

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
  var focusedStore by remember(stores) { mutableStateOf<MagnitStore?>(null) }
  var lastCenteredKey by remember { mutableStateOf("") }

  val validStores = remember(stores) {
    stores.filter { it.latitude != 0.0 && it.longitude != 0.0 }
  }

  val selectedPin = remember(context) { createPinDrawable(context, 0xFFE60023.toInt(), true) }
  val unselectedPin = remember(context) { createPinDrawable(context, 0xFF757575.toInt(), false) }
  val userPin = remember(context) { createPinDrawable(context, 0xFF1976D2.toInt(), true) }

  val mapView = remember {
    Configuration.getInstance().userAgentValue = context.packageName
    MapView(context).apply {
      setTileSource(TileSourceFactory.MAPNIK)
      setMultiTouchControls(true)
      controller.setZoom(12.0)
      controller.setCenter(GeoPoint(55.7558, 37.6173))
    }
  }

  DisposableEffect(mapView) {
    onDispose { mapView.onDetach() }
  }

  Box(modifier = modifier.fillMaxSize()) {
    AndroidView(
      factory = { mapView },
      modifier = Modifier.fillMaxSize(),
      update = { map ->
        map.overlays.clear()
        userLocation?.let { (uLat, uLon) ->
          val userMarker = Marker(map).apply {
            position = GeoPoint(uLat, uLon)
            title = "Вы здесь"
            icon = userPin
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
          }
          map.overlays.add(userMarker)
        }
        validStores.forEach { store ->
          val isSelected = store.storeCode in selectedStoreCodes
          val marker = Marker(map).apply {
            position = GeoPoint(store.latitude, store.longitude)
            title = store.displayFormat
            snippet = store.shortAddress
            icon = if (isSelected) selectedPin else unselectedPin
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setOnMarkerClickListener { _, _ ->
              focusedStore = store
              onToggleStore(store.storeCode)
              true
            }
          }
          map.overlays.add(marker)
        }

        val currentKey = validStores.joinToString(",") { it.storeCode } + "|${userLocation?.first},${userLocation?.second}"
        if ((validStores.isNotEmpty() || userLocation != null) && currentKey != lastCenteredKey) {
          lastCenteredKey = currentKey
          if (userLocation != null) {
            map.controller.setZoom(14.0)
            map.controller.setCenter(GeoPoint(userLocation.first, userLocation.second))
          } else if (validStores.size == 1) {
            val s = validStores.first()
            map.controller.setZoom(15.0)
            map.controller.setCenter(GeoPoint(s.latitude, s.longitude))
          } else {
            val minLat = validStores.minOf { it.latitude }
            val maxLat = validStores.maxOf { it.latitude }
            val minLon = validStores.minOf { it.longitude }
            val maxLon = validStores.maxOf { it.longitude }
            val box = BoundingBox(maxLat + 0.01, maxLon + 0.01, minLat - 0.01, minLon - 0.01)
            map.post { map.zoomToBoundingBox(box, true, 64) }
          }
        }
        map.invalidate()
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
        }
      }
    }
  }
}

private fun createPinDrawable(context: Context, fillColor: Int, selected: Boolean): BitmapDrawable {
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

  return BitmapDrawable(context.resources, bitmap)
}
