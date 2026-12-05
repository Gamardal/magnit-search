import SwiftUI

struct StoresTabView: View {
  @EnvironmentObject var viewModel: AppViewModel
  @Binding var selectedTab: Int
  @State private var showMap = true
  @State private var focusedStore: MagnitStore?

  private let magnitRed = Color(red: 0.90, green: 0.0, blue: 0.14)

  var body: some View {
    NavigationStack {
      ZStack {
        Color(.systemGroupedBackground).ignoresSafeArea()

        VStack(spacing: 8) {
          // Search & GPS Bar
          HStack(spacing: 8) {
            HStack(spacing: 8) {
              Image(systemName: "mappin.circle.fill")
                .foregroundStyle(magnitRed)
              TextField("Город или улица...", text: $viewModel.locationQuery)
                .submitLabel(.search)
                .onSubmit { Task { await viewModel.loadStores() } }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(Color(.secondarySystemGroupedBackground))
            .clipShape(RoundedRectangle(cornerRadius: 12))

            Button {
              viewModel.locateNearbyStores()
            } label: {
              Image(systemName: "location.fill")
                .font(.subheadline.weight(.semibold))
                .frame(width: 40, height: 40)
                .background(Color(.secondarySystemGroupedBackground))
                .foregroundStyle(magnitRed)
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            Button {
              Task { await viewModel.loadStores() }
            } label: {
              Text("Найти")
                .font(.subheadline.weight(.semibold))
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(magnitRed)
                .foregroundStyle(.white)
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
          }
          .padding(.horizontal)
          .padding(.top, 8)

          Picker("Режим", selection: $showMap) {
            Text("Карта").tag(true)
            Text("Список").tag(false)
          }
          .pickerStyle(.segmented)
          .padding(.horizontal)

          HStack {
            Text("Найдено: \(viewModel.stores.count) • Выбрано: \(viewModel.selectedStoreCodes.count)")
              .font(.caption)
              .foregroundStyle(.secondary)
            Spacer()
            Button("Выбрать 15") { viewModel.selectAllStores(true) }
              .font(.caption.weight(.semibold))
              .foregroundStyle(magnitRed)
            Button("Снять") { viewModel.selectAllStores(false) }
              .font(.caption.weight(.semibold))
              .foregroundStyle(.secondary)
          }
          .padding(.horizontal)

          if viewModel.isLoadingStores {
            Spacer()
            ProgressView("Загружаем магазины...")
              .tint(magnitRed)
            Spacer()
          } else if showMap {
            ZStack(alignment: .bottom) {
              StoreMKMapView(
                stores: viewModel.stores,
                selectedStoreCodes: viewModel.selectedStoreCodes,
                userLocation: viewModel.userLocation,
                onSelectStore: { store in
                  focusedStore = store
                  viewModel.toggleStore(store.storeCode)
                }
              )
              .clipShape(RoundedRectangle(cornerRadius: 16))
              .padding(.horizontal, 8)
              .padding(.bottom, 8)

              if let store = focusedStore {
                let isSelected = viewModel.selectedStoreCodes.contains(store.storeCode)
                VStack(alignment: .leading, spacing: 8) {
                  HStack {
                    Text(store.displayFormat)
                      .font(.caption.weight(.bold))
                      .foregroundStyle(magnitRed)
                    Spacer()
                    let dist = viewModel.userLocation.flatMap { loc -> String? in
                      guard store.latitude != 0 || store.longitude != 0 else { return nil }
                      return formatDistance(distanceMeters(from: loc, toLat: store.latitude, toLon: store.longitude))
                    }
                    Text("\(dist != nil ? "\(dist!) • " : "")\(store.openingHours)")
                      .font(.caption2)
                      .foregroundStyle(.secondary)
                  }
                  Text(store.address)
                    .font(.subheadline.weight(.medium))

                  HStack(spacing: 10) {
                    Button {
                      viewModel.toggleStore(store.storeCode)
                    } label: {
                      Text(isSelected ? "Выбран ✓" : "Выбрать")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(isSelected ? magnitRed : Color(.systemGray5))
                        .foregroundStyle(isSelected ? .white : .primary)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }

                    Button {
                      viewModel.singleStoreFilter = store
                      viewModel.selectedStoreCodes = [store.storeCode]
                      selectedTab = 0
                    } label: {
                      Text("Цены")
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 16)
                        .padding(.vertical, 8)
                        .background(magnitRed.opacity(0.14))
                        .foregroundStyle(magnitRed)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                  }

                  if let ymUrl = URL(string: "https://yandex.ru/maps/?pt=\(store.longitude),\(store.latitude)&z=17&l=map") {
                    Link("Открыть в Яндекс.Картах", destination: ymUrl)
                      .font(.caption.weight(.semibold))
                      .foregroundStyle(magnitRed)
                  }
                }
                .padding(14)
                .background(.ultraThickMaterial)
                .clipShape(RoundedRectangle(cornerRadius: 16))
                .shadow(color: .black.opacity(0.12), radius: 8, y: 3)
                .padding(16)
              }
            }
          } else {
            ScrollView {
              LazyVStack(spacing: 8) {
                ForEach(viewModel.stores) { store in
                  let selected = viewModel.selectedStoreCodes.contains(store.storeCode)
                  HStack(spacing: 10) {
                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                      .font(.title3)
                      .foregroundStyle(selected ? magnitRed : .secondary)

                    VStack(alignment: .leading, spacing: 3) {
                      let dist = viewModel.userLocation.flatMap { loc -> String? in
                        guard store.latitude != 0 || store.longitude != 0 else { return nil }
                        return formatDistance(distanceMeters(from: loc, toLat: store.latitude, toLon: store.longitude))
                      }
                      Text("\(store.displayFormat) • \(dist != nil ? "\(dist!) • " : "")\(store.openingHours)")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(magnitRed)
                      Text(store.address)
                        .font(.subheadline)
                    }

                    Spacer()

                    Button {
                      viewModel.singleStoreFilter = store
                      viewModel.selectedStoreCodes = [store.storeCode]
                      selectedTab = 0
                    } label: {
                      Text("Цены")
                        .font(.caption.weight(.semibold))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(magnitRed.opacity(0.12))
                        .foregroundStyle(magnitRed)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                    }
                  }
                  .padding(12)
                  .background(Color(.secondarySystemGroupedBackground))
                  .clipShape(RoundedRectangle(cornerRadius: 14))
                  .onTapGesture { viewModel.toggleStore(store.storeCode) }
                }
              }
              .padding(.horizontal)
              .padding(.bottom, 12)
            }
          }
        }
      }
      .navigationTitle("Магазины")
      .navigationBarTitleDisplayMode(.inline)
    }
  }
}
