import MapKit
import SwiftUI

struct StoreMKMapView: UIViewRepresentable {
  let stores: [MagnitStore]
  let selectedStoreCodes: Set<String>
  let userLocation: CLLocationCoordinate2D?
  let onSelectStore: (MagnitStore) -> Void

  func makeCoordinator() -> Coordinator {
    Coordinator(onSelectStore: onSelectStore)
  }

  func makeUIView(context: Context) -> MKMapView {
    let mapView = MKMapView(frame: .zero)
    mapView.delegate = context.coordinator
    mapView.showsUserLocation = true
    mapView.showsCompass = true
    mapView.showsScale = true
    mapView.pointOfInterestFilter = .excludingAll
    return mapView
  }

  func updateUIView(_ mapView: MKMapView, context: Context) {
    context.coordinator.onSelectStore = onSelectStore
    context.coordinator.selectedCodes = selectedStoreCodes

    let validStores = stores.filter { $0.latitude != 0 && $0.longitude != 0 }
    let storesKey = validStores.map(\.storeCode).joined(separator: ",")
    let selectedKey = selectedStoreCodes.sorted().joined(separator: ",")
    let userKey = userLocation.map { "\($0.latitude),\($0.longitude)" } ?? ""

    if context.coordinator.lastStoresKey != storesKey {
      context.coordinator.lastStoresKey = storesKey
      let existing = mapView.annotations.filter { !($0 is MKUserLocation) }
      mapView.removeAnnotations(existing)
      let annotations = validStores.map { StoreAnnotation(store: $0) }
      mapView.addAnnotations(annotations)
    }

    if context.coordinator.lastSelectedKey != selectedKey {
      context.coordinator.lastSelectedKey = selectedKey
      for annotation in mapView.annotations {
        guard let storeAnn = annotation as? StoreAnnotation,
              let markerView = mapView.view(for: storeAnn) as? MKMarkerAnnotationView
        else { continue }
        let isSelected = selectedStoreCodes.contains(storeAnn.store.storeCode)
        markerView.markerTintColor = isSelected ? UIColor(red: 0.90, green: 0.0, blue: 0.14, alpha: 1.0) : UIColor.systemGray
        markerView.glyphImage = UIImage(systemName: isSelected ? "checkmark" : "cart")
        markerView.displayPriority = isSelected ? .required : .defaultHigh
      }
    }

    let cameraKey = "\(storesKey)|\(userKey)"
    if context.coordinator.lastCameraKey != cameraKey {
      context.coordinator.lastCameraKey = cameraKey
      fitMap(mapView, stores: validStores, userLocation: userLocation)
    }
  }

  private func fitMap(_ mapView: MKMapView, stores: [MagnitStore], userLocation: CLLocationCoordinate2D?) {
    if let userLoc = userLocation {
      let region = MKCoordinateRegion(
        center: userLoc,
        span: MKCoordinateSpan(latitudeDelta: 0.035, longitudeDelta: 0.035)
      )
      mapView.setRegion(region, animated: true)
      return
    }

    guard !stores.isEmpty else { return }
    if stores.count == 1, let only = stores.first {
      let region = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: only.latitude, longitude: only.longitude),
        span: MKCoordinateSpan(latitudeDelta: 0.02, longitudeDelta: 0.02)
      )
      mapView.setRegion(region, animated: true)
      return
    }

    var rect = MKMapRect.null
    for store in stores {
      let point = MKMapPoint(CLLocationCoordinate2D(latitude: store.latitude, longitude: store.longitude))
      let pointRect = MKMapRect(x: point.x, y: point.y, width: 0.1, height: 0.1)
      rect = rect.union(pointRect)
    }
    let padding = UIEdgeInsets(top: 48, left: 48, bottom: 140, right: 48)
    mapView.setVisibleMapRect(rect, edgePadding: padding, animated: true)
  }

  final class StoreAnnotation: NSObject, MKAnnotation {
    let store: MagnitStore
    var coordinate: CLLocationCoordinate2D {
      CLLocationCoordinate2D(latitude: store.latitude, longitude: store.longitude)
    }
    var title: String? { store.displayFormat }
    var subtitle: String? { store.shortAddress }

    init(store: MagnitStore) {
      self.store = store
    }
  }

  final class Coordinator: NSObject, MKMapViewDelegate {
    var onSelectStore: (MagnitStore) -> Void
    var selectedCodes: Set<String> = []
    var lastStoresKey: String = ""
    var lastSelectedKey: String = ""
    var lastCameraKey: String = ""

    init(onSelectStore: @escaping (MagnitStore) -> Void) {
      self.onSelectStore = onSelectStore
    }

    func mapView(_ mapView: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
      guard let storeAnn = annotation as? StoreAnnotation else { return nil }
      let reuseId = "MagnitStorePin"
      let view = (mapView.dequeueReusableAnnotationView(withIdentifier: reuseId) as? MKMarkerAnnotationView)
        ?? MKMarkerAnnotationView(annotation: storeAnn, reuseIdentifier: reuseId)

      view.annotation = storeAnn
      view.canShowCallout = false
      let isSelected = selectedCodes.contains(storeAnn.store.storeCode)
      view.markerTintColor = isSelected ? UIColor(red: 0.90, green: 0.0, blue: 0.14, alpha: 1.0) : UIColor.systemGray
      view.glyphImage = UIImage(systemName: isSelected ? "checkmark" : "cart")
      view.displayPriority = isSelected ? .required : .defaultHigh
      return view
    }

    func mapView(_ mapView: MKMapView, didSelect view: MKAnnotationView) {
      guard let storeAnn = view.annotation as? StoreAnnotation else { return }
      mapView.deselectAnnotation(storeAnn, animated: false)
      onSelectStore(storeAnn.store)
    }
  }
}
