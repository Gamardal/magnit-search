import SwiftUI

struct StoresTabView: View {
  @EnvironmentObject var viewModel: AppViewModel
  @Binding var selectedTab: Int

  var body: some View {
    NavigationStack {
      VStack(spacing: 0) {
        HStack {
          TextField("Город или улица...", text: $viewModel.locationQuery)
            .textFieldStyle(.roundedBorder)
            .submitLabel(.search)
            .onSubmit { Task { await viewModel.loadStores() } }
          Button("Найти") {
            Task { await viewModel.loadStores() }
          }
          .buttonStyle(.borderedProminent)
        }
        .padding()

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
        } else {
          List(viewModel.stores) { store in
            let selected = viewModel.selectedStoreCodes.contains(store.storeCode)
            HStack {
              Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                .foregroundStyle(selected ? .red : .secondary)
                .onTapGesture { viewModel.toggleStore(store.storeCode) }

              VStack(alignment: .leading, spacing: 2) {
                Text("\(store.displayFormat) • \(store.openingHours)")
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
