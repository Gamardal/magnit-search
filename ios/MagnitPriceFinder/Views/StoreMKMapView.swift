import CoreLocation
import SwiftUI
import UIKit
import YandexMapsMobile

struct StoreMKMapView: UIViewRepresentable {
  let stores: [MagnitStore]
  let selectedStoreCodes: Set<String>
  let userLocation: CLLocationCoordinate2D?
  let onSelectStore: (MagnitStore) -> Void

  func makeCoordinator() -> Coordinator {
    Coordinator(onSelectStore: onSelectStore)
  }

  func makeUIView(context: Context) -> YMKMapView {
    let mapView = YMKMapView(frame: .zero)!
    mapView.mapWindow.map.move(
      with: YMKCameraPosition(
        target: YMKPoint(latitude: 55.7558, longitude: 37.6173),
        zoom: 12,
        azimuth: 0,
        tilt: 0
      )
    )
    return mapView
  }

  func updateUIView(_ mapView: YMKMapView, context: Context) {
    context.coordinator.onSelectStore = onSelectStore
    let map = mapView.mapWindow.map

    let validStores = stores.filter { $0.latitude != 0 && $0.longitude != 0 }
    let storesKey = validStores.map(\.storeCode).joined(separator: ",")
    let selectedKey = selectedStoreCodes.sorted().joined(separator: ",")
    let userKey = userLocation.map { "\($0.latitude),\($0.longitude)" } ?? ""
    let cameraKey = "\(storesKey)|\(userKey)"

    if context.coordinator.lastStoresKey != storesKey {
      context.coordinator.lastStoresKey = storesKey
      context.coordinator.lastSelectedKey = selectedKey
      map.mapObjects.clear()
      context.coordinator.placemarks.removeAll()

      if let userLoc = userLocation {
        let userMark = map.mapObjects.addPlacemark()
        userMark.geometry = YMKPoint(latitude: userLoc.latitude, longitude: userLoc.longitude)
        userMark.setIconWith(context.coordinator.userIcon)
      }

      for store in validStores {
        let isSelected = selectedStoreCodes.contains(store.storeCode)
        let placemark = map.mapObjects.addPlacemark()
        placemark.geometry = YMKPoint(latitude: store.latitude, longitude: store.longitude)
        placemark.setIconWith(isSelected ? context.coordinator.selectedIcon : context.coordinator.unselectedIcon)
        placemark.userData = store
        placemark.addTapListener(with: context.coordinator)
        context.coordinator.placemarks[store.storeCode] = placemark
      }
    } else if context.coordinator.lastSelectedKey != selectedKey {
      context.coordinator.lastSelectedKey = selectedKey
      for store in validStores {
        let isSelected = selectedStoreCodes.contains(store.storeCode)
        context.coordinator.placemarks[store.storeCode]?.setIconWith(
          isSelected ? context.coordinator.selectedIcon : context.coordinator.unselectedIcon
        )
      }
    }

    if (!validStores.isEmpty || userLocation != nil) && context.coordinator.lastCameraKey != cameraKey {
      context.coordinator.lastCameraKey = cameraKey
      fitMap(map, stores: validStores, userLocation: userLocation)
    }
  }

  private func fitMap(_ map: YMKMap, stores: [MagnitStore], userLocation: CLLocationCoordinate2D?) {
    if let userLoc = userLocation {
      map.move(
        with: YMKCameraPosition(
          target: YMKPoint(latitude: userLoc.latitude, longitude: userLoc.longitude),
          zoom: 14,
          azimuth: 0,
          tilt: 0
        ),
        animation: YMKAnimation(type: .smooth, duration: 0.4),
        cameraCallback: nil
      )
      return
    }

    guard !stores.isEmpty else { return }
    if stores.count == 1, let only = stores.first {
      map.move(
        with: YMKCameraPosition(
          target: YMKPoint(latitude: only.latitude, longitude: only.longitude),
          zoom: 15,
          azimuth: 0,
          tilt: 0
        ),
        animation: YMKAnimation(type: .smooth, duration: 0.4),
        cameraCallback: nil
      )
      return
    }

    let minLat = stores.map(\.latitude).min() ?? 55.75
    let maxLat = stores.map(\.latitude).max() ?? 55.75
    let minLon = stores.map(\.longitude).min() ?? 37.61
    let maxLon = stores.map(\.longitude).max() ?? 37.61
    let box = YMKBoundingBox(
      southWest: YMKPoint(latitude: minLat - 0.005, longitude: minLon - 0.005),
      northEast: YMKPoint(latitude: maxLat + 0.005, longitude: maxLon + 0.005)
    )
    let camPos = map.cameraPosition(with: YMKGeometry(boundingBox: box))
    map.move(
      with: YMKCameraPosition(
        target: camPos.target,
        zoom: max(3, camPos.zoom - 0.5),
        azimuth: 0,
        tilt: 0
      ),
      animation: YMKAnimation(type: .smooth, duration: 0.4),
      cameraCallback: nil
    )
  }

  final class Coordinator: NSObject, YMKMapObjectTapListener {
    var onSelectStore: (MagnitStore) -> Void
    var placemarks: [String: YMKPlacemarkMapObject] = [:]
    var lastStoresKey: String = ""
    var lastSelectedKey: String = ""
    var lastCameraKey: String = ""

    lazy var selectedIcon: UIImage = Self.makePinImage(color: UIColor(red: 0.90, green: 0.0, blue: 0.14, alpha: 1), selected: true)
    lazy var unselectedIcon: UIImage = Self.makePinImage(color: .systemGray, selected: false)
    lazy var userIcon: UIImage = Self.makePinImage(color: .systemBlue, selected: true)

    init(onSelectStore: @escaping (MagnitStore) -> Void) {
      self.onSelectStore = onSelectStore
    }

    func onMapObjectTap(with mapObject: YMKMapObject, point: YMKPoint) -> Bool {
      guard let store = mapObject.userData as? MagnitStore else { return false }
      Task { @MainActor in
        self.onSelectStore(store)
      }
      return true
    }

    private static func makePinImage(color: UIColor, selected: Bool) -> UIImage {
      let size = CGSize(width: 28, height: 28)
      let renderer = UIGraphicsImageRenderer(size: size)
      return renderer.image { ctx in
        let cg = ctx.cgContext
        cg.setFillColor(UIColor.white.cgColor)
        cg.fillEllipse(in: CGRect(origin: .zero, size: size))

        cg.setFillColor(color.cgColor)
        cg.fillEllipse(in: CGRect(x: 3, y: 3, width: 22, height: 22))

        if selected {
          cg.setFillColor(UIColor.white.cgColor)
          cg.fillEllipse(in: CGRect(x: 10, y: 10, width: 8, height: 8))
        }
      }
    }
  }
}
