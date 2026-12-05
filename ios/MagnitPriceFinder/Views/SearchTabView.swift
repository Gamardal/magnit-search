import SwiftUI

struct SearchTabView: View {
  @EnvironmentObject var viewModel: AppViewModel
  @EnvironmentObject var cartStore: CartStore
  @Binding var selectedTab: Int
  @State private var showLocationAlert = false
  @State private var tempLocation = ""

  private let quickTerms = ["Молоко", "Сыр", "Хлеб", "Кофе", "Яйца", "Масло", "Шоколад"]

  var body: some View {
    NavigationStack {
      VStack(spacing: 0) {
        VStack(spacing: 8) {
          HStack {
            TextField("Найти товар (молоко, сыр...)", text: $viewModel.productQuery)
              .textFieldStyle(.roundedBorder)
              .submitLabel(.search)
              .onSubmit { Task { await viewModel.searchProducts() } }
            Button("Найти") {
              Task { await viewModel.searchProducts() }
            }
            .buttonStyle(.borderedProminent)
          }

          ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
              ForEach(quickTerms, id: \.self) { term in
                Button(term) {
                  Task { await viewModel.searchProducts(term) }
                }
                .buttonStyle(.bordered)
                .controlSize(.small)
              }
            }
          }

          HStack {
            if let single = viewModel.singleStoreFilter {
              Text("Только: \(single.shortAddress)")
                .font(.caption)
                .foregroundStyle(.red)
                .lineLimit(1)
              Spacer()
              Button("Все магазины") { viewModel.singleStoreFilter = nil }
                .font(.caption)
            } else {
              Text("Магазинов для поиска: \(viewModel.activeStores.count)")
                .font(.caption)
                .foregroundStyle(.secondary)
              Spacer()
              Button("Выбрать") { selectedTab = 1 }
                .font(.caption)
            }
          }
        }
        .padding()

        if viewModel.isSearchingProducts || viewModel.isLoadingStores {
          ProgressView()
            .padding(.bottom, 8)
        }

        if let err = viewModel.errorMessage {
          Text(err)
            .font(.subheadline)
            .foregroundStyle(.red)
            .padding(.horizontal)
        }

        if viewModel.products.isEmpty && !viewModel.isSearchingProducts {
          Spacer()
          VStack(spacing: 10) {
            Image(systemName: "bag")
              .font(.system(size: 48))
              .foregroundStyle(.red.opacity(0.6))
            Text("Сравните цены в магазинах Магнит")
              .font(.headline)
            Text("Введите название товара — приложение проверит наличие и цены сразу по выбранным магазинам.")
              .font(.subheadline)
              .foregroundStyle(.secondary)
              .multilineTextAlignment(.center)
              .padding(.horizontal, 32)
          }
          Spacer()
        } else {
          List(viewModel.products) { product in
            ProductRowView(product: product, totalStores: viewModel.activeStores.count) {
              if let best = product.offers.first {
                cartStore.addOffer(best)
              }
            }
            .contentShape(Rectangle())
            .onTapGesture {
              viewModel.selectedProduct = product
            }
          }
          .listStyle(.plain)
        }
      }
      .navigationTitle("Магнит Поиск")
      .toolbar {
        ToolbarItem(placement: .topBarTrailing) {
          Button {
            tempLocation = viewModel.locationQuery
            showLocationAlert = true
          } label: {
            Label(viewModel.locationQuery, systemImage: "location.fill")
          }
        }
      }
      .alert("Город или адрес", isPresented: $showLocationAlert) {
        TextField("Москва, Казань...", text: $tempLocation)
        Button("Применить") {
          Task { await viewModel.loadStores(tempLocation) }
        }
        Button("Отмена", role: .cancel) {}
      }
      .sheet(item: $viewModel.selectedProduct) { product in
        ProductOffersSheet(product: product)
      }
    }
  }
}

private struct ProductRowView: View {
  let product: AggregatedProduct
  let totalStores: Int
  let onAddCheapest: () -> Void

  var priceText: String {
    if product.minPriceKopecks == product.maxPriceKopecks {
      return formatPriceRub(product.minPriceKopecks)
    }
    return "\(formatPriceRub(product.minPriceKopecks)) – \(formatPriceRub(product.maxPriceKopecks))"
  }

  var body: some View {
    HStack(spacing: 12) {
      AsyncImage(url: product.imageUrl.flatMap(URL.init)) { img in
        img.resizable().scaledToFit()
      } placeholder: {
        Color(.systemGray6)
      }
      .frame(width: 64, height: 64)
      .clipShape(RoundedRectangle(cornerRadius: 10))

      VStack(alignment: .leading, spacing: 4) {
        Text(product.name)
          .font(.subheadline.weight(.semibold))
          .lineLimit(2)
        Text(priceText)
          .font(.headline)
          .foregroundStyle(.red)
        Text("В наличии в \(product.storeCount) из \(totalStores) магаз.")
          .font(.caption)
          .foregroundStyle(.green)
        if let cheapest = product.offers.first {
          Text("Дешевле всего: \(cheapest.store.shortAddress)")
            .font(.caption2)
            .foregroundStyle(.secondary)
            .lineLimit(1)
        }
      }

      Spacer()

      Button(action: onAddCheapest) {
        Image(systemName: "cart.badge.plus")
          .font(.title3)
      }
      .buttonStyle(.borderless)
    }
    .padding(.vertical, 4)
  }
}

private struct ProductOffersSheet: View {
  @EnvironmentObject var cartStore: CartStore
  let product: AggregatedProduct

  var body: some View {
    NavigationStack {
      List(product.offers) { offer in
        HStack {
          VStack(alignment: .leading, spacing: 3) {
            Text("\(offer.store.displayFormat) • \(offer.store.openingHours)")
              .font(.caption.weight(.bold))
              .foregroundStyle(.red)
            Text(offer.store.address)
              .font(.subheadline)
            Text(offer.quantity > 0 ? "В наличии: \(offer.quantity) шт." : "В наличии")
              .font(.caption)
              .foregroundStyle(.green)
          }
          Spacer()
          VStack(alignment: .trailing) {
            Text(formatPriceRub(offer.priceKopecks))
              .font(.headline)
            if let old = offer.oldPriceKopecks {
              Text(formatPriceRub(old))
                .font(.caption)
                .strikethrough()
                .foregroundStyle(.secondary)
            }
          }
          Button {
            cartStore.addOffer(offer)
          } label: {
            Image(systemName: "cart.badge.plus")
          }
          .buttonStyle(.borderless)
          .padding(.leading, 8)
        }
      }
      .navigationTitle(product.name)
      .navigationBarTitleDisplayMode(.inline)
    }
  }
}
