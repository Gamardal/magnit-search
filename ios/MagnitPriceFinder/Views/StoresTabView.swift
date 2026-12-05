import MapKit
import SwiftUI

struct StoresTabView: View {
  @EnvironmentObject var viewModel: AppViewModel
  @Binding var selectedTab: Int
  @State private var showMap = true
  @State private var focusedStore: MagnitStore?
  @State private var region = MKCoordinateRegion(
    center: CLLocationCoordinate2D(latitude: 55.7558, longitude: 37.6173),
    span: MKCoordinateSpan(latitudeDelta: 0.08, longitudeDelta: 0.08)
  )

  private var mappableStores: [MagnitStore] {
    viewModel.stores.filter { $0.latitude != 0 && $0.longitude != 0 }
  }

  var body: some View {
    NavigationStack {
      VStack(spacing: 0) {
        HStack {
          TextField("Город или улица...", text: $viewModel.locationQuery)
            .textFieldStyle(.roundedBorder)
            .submitLabel(.search)
            .onSubmit { Task { await viewModel.loadStores() } }
          Button {
            viewModel.locateNearbyStores()
          } label: {
            Image(systemName: "location.fill")
          }
          .buttonStyle(.bordered)
          Button("Найти") {
            Task { await viewModel.loadStores() }
          }
          .buttonStyle(.borderedProminent)
        }
        .padding()

        Picker("Режим", selection: $showMap) {
          Text("Карта").tag(true)
          Text("Список").tag(false)
        }
        .pickerStyle(.segmented)
        .padding(.horizontal)
        .padding(.bottom, 6)

        HStack {
          Text("Найдено: \(viewModel.stores.count) • Выбрано: \(viewModel.selectedStoreCodes.count)")
            .font(.caption)
            .foregroundStyle(.secondary)
          Spacer()
          Button("Выбрать 15") { viewModel.selectAllStores(true) }
            .font(.caption)
          Button("Снять") { viewModel.selectAllStores(false) }
            .font(.caption)
        }
        .padding(.horizontal)
        .padding(.bottom, 6)

        if viewModel.isLoadingStores {
          Spacer()
          ProgressView()
          Spacer()
        } else if showMap {
          ZStack(alignment: .bottom) {
            Map(
              coordinateRegion: $region,
              showsUserLocation: true,
              annotationItems: mappableStores
            ) { store in
              MapAnnotation(coordinate: CLLocationCoordinate2D(latitude: store.latitude, longitude: store.longitude)) {
                let isSelected = viewModel.selectedStoreCodes.contains(store.storeCode)
                Button {
                  focusedStore = store
                  viewModel.toggleStore(store.storeCode)
                } label: {
                  ZStack {
                    Circle()
                      .fill(Color.white)
                      .frame(width: 28, height: 28)
                      .shadow(radius: 2)
                    Circle()
                      .fill(isSelected ? Color.red : Color.gray)
                      .frame(width: 22, height: 22)
                    if isSelected {
                      Circle()
                        .fill(Color.white)
                        .frame(width: 8, height: 8)
                    }
                  }
                }
              }
            }
            .onChange(of: viewModel.stores) { newStores in
              if let userLoc = viewModel.userLocation {
                region = MKCoordinateRegion(
                  center: userLoc,
                  span: MKCoordinateSpan(latitudeDelta: 0.04, longitudeDelta: 0.04)
                )
              } else if let first = newStores.first(where: { $0.latitude != 0 && $0.longitude != 0 }) {
                region = MKCoordinateRegion(
                  center: CLLocationCoordinate2D(latitude: first.latitude, longitude: first.longitude),
                  span: MKCoordinateSpan(latitudeDelta: 0.08, longitudeDelta: 0.08)
                )
              }
            }

            if let store = focusedStore {
              let isSelected = viewModel.selectedStoreCodes.contains(store.storeCode)
              VStack(alignment: .leading, spacing: 6) {
                HStack {
                  Text(store.displayFormat)
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.red)
                  Spacer()
                  Text(store.openingHours)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                }
                Text(store.address)
                  .font(.subheadline.weight(.medium))
                HStack {
                  Button(isSelected ? "Выбран ✓" : "Выбрать") {
                    viewModel.toggleStore(store.storeCode)
                  }
                  .buttonStyle(.borderedProminent)
                  .tint(isSelected ? .red : .gray)
                  Spacer()
                  Button("Цены") {
                    viewModel.singleStoreFilter = store
                    viewModel.selectedStoreCodes = [store.storeCode]
                    selectedTab = 0
                  }
                  .buttonStyle(.bordered)
                }
              }
              .padding(12)
              .background(.ultraThickMaterial)
              .clipShape(RoundedRectangle(cornerRadius: 14))
              .padding(12)
            }
          }
        } else {
          List(viewModel.stores) { store in
            let selected = viewModel.selectedStoreCodes.contains(store.storeCode)
            HStack {
              Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                .foregroundStyle(selected ? .red : .secondary)
                .onTapGesture { viewModel.toggleStore(store.storeCode) }

              VStack(alignment: .leading, spacing: 2) {
                let dist = viewModel.userLocation.flatMap { loc -> String? in
                  guard store.latitude != 0 || store.longitude != 0 else { return nil }
                  return formatDistance(distanceMeters(from: loc, toLat: store.latitude, toLon: store.longitude))
                }
                Text("\(store.displayFormat) • \(dist != nil ? "\(dist!) • " : "")\(store.openingHours)")
                  .font(.caption.weight(.bold))
                  .foregroundStyle(.red)
                Text(store.address)
                  .font(.subheadline)
              }
              .contentShape(Rectangle())
              .onTapGesture { viewModel.toggleStore(store.storeCode) }

              Spacer()

              Button("Цены") {
                viewModel.singleStoreFilter = store
                viewModel.selectedStoreCodes = [store.storeCode]
                selectedTab = 0
              }
              .buttonStyle(.bordered)
              .controlSize(.small)
            }
          }
          .listStyle(.plain)
        }
      }
      .navigationTitle("Магазины")
    }
  }
}
