import SwiftUI

struct SearchTabView: View {
  @EnvironmentObject var viewModel: AppViewModel
  @EnvironmentObject var cartStore: CartStore
  @ObservedObject private var fiveKaService = PyaterochkaService.shared
  @Binding var selectedTab: Int
  @State private var showLocationAlert = false
  @State private var showFiveKaLogin = false
  @State private var tempLocation = ""

  private let quickTerms = ["Молоко", "Сыр", "Хлеб", "Кофе", "Яйца", "Масло", "Шоколад"]
  private let magnitRed = Color(red: 0.90, green: 0.0, blue: 0.14)

  var body: some View {
    NavigationStack {
      ZStack {
        Color(.systemGroupedBackground).ignoresSafeArea()

        VStack(spacing: 0) {
          // Search & Filters Header
          VStack(spacing: 10) {
            HStack(spacing: 8) {
              HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                  .foregroundStyle(.secondary)
                TextField("Найти товар (молоко, сыр...)", text: $viewModel.productQuery)
                  .submitLabel(.search)
                  .onSubmit { Task { await viewModel.searchProducts() } }
                if !viewModel.productQuery.isEmpty {
                  Button {
                    viewModel.productQuery = ""
                  } label: {
                    Image(systemName: "xmark.circle.fill")
                      .foregroundStyle(.secondary)
                  }
                }
              }
              .padding(.horizontal, 12)
              .padding(.vertical, 10)
              .background(Color(.secondarySystemGroupedBackground))
              .clipShape(RoundedRectangle(cornerRadius: 12))

              Button {
                Task { await viewModel.searchProducts() }
              } label: {
                Text("Найти")
                  .font(.subheadline.weight(.semibold))
                  .padding(.horizontal, 14)
                  .padding(.vertical, 10)
              }
              .background(magnitRed)
              .foregroundStyle(.white)
              .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            ScrollView(.horizontal, showsIndicators: false) {
              HStack(spacing: 8) {
                ForEach(quickTerms, id: \.self) { term in
                  Button {
                    Task { await viewModel.searchProducts(term) }
                  } label: {
                    Text(term)
                      .font(.caption.weight(.medium))
                      .padding(.horizontal, 12)
                      .padding(.vertical, 6)
                      .background(
                        viewModel.productQuery.caseInsensitiveCompare(term) == .orderedSame
                        ? magnitRed.opacity(0.15)
                        : Color(.secondarySystemGroupedBackground)
                      )
                      .foregroundStyle(
                        viewModel.productQuery.caseInsensitiveCompare(term) == .orderedSame
                        ? magnitRed
                        : .primary
                      )
                      .clipShape(Capsule())
                  }
                }
              }
            }

            HStack {
              if let single = viewModel.singleStoreFilter {
                Label("Только: \(single.shortAddress)", systemImage: "storefront.fill")
                  .font(.caption.weight(.medium))
                  .foregroundStyle(magnitRed)
                  .lineLimit(1)
                Spacer()
                Button("Все магазины") { viewModel.singleStoreFilter = nil }
                  .font(.caption.weight(.semibold))
              } else {
                Label("Магазинов для поиска: \(viewModel.activeStores.count)", systemImage: "mappin.and.ellipse")
                  .font(.caption)
                  .foregroundStyle(.secondary)
                Spacer()
                Button(fiveKaService.isConnected ? "5ка ✓" : "5ка: Войти") {
                  showFiveKaLogin = true
                }
                .font(.caption.weight(.semibold))
                .foregroundStyle(fiveKaService.isConnected ? Color.green : magnitRed)
                Button("Выбрать") { selectedTab = 1 }
                  .font(.caption.weight(.semibold))
                  .foregroundStyle(magnitRed)
              }
            }
          }
          .padding(.horizontal)
          .padding(.top, 8)
          .padding(.bottom, 10)

          if viewModel.isSearchingProducts || viewModel.isLoadingStores {
            ProgressView()
              .tint(magnitRed)
              .padding(.vertical, 8)
          }

          if let err = viewModel.errorMessage {
            Text(err)
              .font(.caption)
              .foregroundStyle(.red)
              .padding(10)
              .frame(maxWidth: .infinity)
              .background(Color.red.opacity(0.1))
              .clipShape(RoundedRectangle(cornerRadius: 10))
              .padding(.horizontal)
              .padding(.bottom, 6)
          }

          if viewModel.products.isEmpty && !viewModel.isSearchingProducts {
            Spacer()
            VStack(spacing: 12) {
              Image(systemName: "bag.fill")
                .font(.system(size: 48))
                .foregroundStyle(magnitRed.opacity(0.75))
              Text("Сравните цены в Магните")
                .font(.title3.weight(.semibold))
              Text("Введите название товара или выберите тег выше — покажем, где дешевле и где есть в наличии.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 32)
            }
            Spacer()
          } else {
            ScrollView {
              LazyVStack(spacing: 10) {
                ForEach(viewModel.products) { product in
                  ProductCardView(
                    product: product,
                    totalStores: viewModel.activeStores.count,
                    magnitRed: magnitRed
                  ) {
                    if let best = product.offers.first {
                      cartStore.addOffer(best)
                    }
                  }
                  .onTapGesture {
                    viewModel.selectedProduct = product
                  }
                }
              }
              .padding(.horizontal)
              .padding(.vertical, 6)
            }
          }
        }
      }
      .navigationTitle("Магнит Поиск")
      .navigationBarTitleDisplayMode(.inline)
      .toolbar {
        ToolbarItem(placement: .topBarTrailing) {
          Button {
            tempLocation = viewModel.locationQuery
            showLocationAlert = true
          } label: {
            HStack(spacing: 4) {
              Image(systemName: "location.fill")
                .font(.caption)
              Text(viewModel.locationQuery)
                .font(.caption.weight(.semibold))
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(magnitRed.opacity(0.12))
            .foregroundStyle(magnitRed)
            .clipShape(Capsule())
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
        ProductOffersSheet(product: product, magnitRed: magnitRed)
      }
      .sheet(isPresented: $showFiveKaLogin) {
        PyaterochkaWebViewSheet()
      }
    }
  }
}

private struct ProductCardView: View {
  let product: AggregatedProduct
  let totalStores: Int
  let magnitRed: Color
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
      .frame(width: 72, height: 72)
      .background(Color(.systemGray6))
      .clipShape(RoundedRectangle(cornerRadius: 12))

      VStack(alignment: .leading, spacing: 5) {
        Text(product.name)
          .font(.subheadline.weight(.semibold))
          .lineLimit(2)

        HStack(spacing: 6) {
          Text(priceText)
            .font(.headline.weight(.bold))
            .foregroundStyle(magnitRed)
          if product.hasPromo {
            Text("Акция")
              .font(.caption2.weight(.bold))
              .padding(.horizontal, 6)
              .padding(.vertical, 2)
              .background(magnitRed.opacity(0.14))
              .foregroundStyle(magnitRed)
              .clipShape(RoundedRectangle(cornerRadius: 5))
          }
        }

        Text("В наличии в \(product.storeCount) из \(totalStores) маг.")
          .font(.caption.weight(.medium))
          .foregroundStyle(Color(red: 0.12, green: 0.55, blue: 0.22))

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
          .font(.body.weight(.semibold))
          .foregroundStyle(.white)
          .frame(width: 38, height: 38)
          .background(magnitRed)
          .clipShape(Circle())
      }
    }
    .padding(12)
    .background(Color(.secondarySystemGroupedBackground))
    .clipShape(RoundedRectangle(cornerRadius: 16))
    .shadow(color: .black.opacity(0.05), radius: 4, y: 2)
  }
}

private struct ProductOffersSheet: View {
  @EnvironmentObject var cartStore: CartStore
  @Environment(\.dismiss) private var dismiss
  let product: AggregatedProduct
  let magnitRed: Color

  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(spacing: 10) {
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
                .font(.headline)
              Text("Найдено в \(product.storeCount) магазинах (сначала дешевле)")
                .font(.caption)
                .foregroundStyle(.secondary)
            }
            Spacer()
          }
          .padding()
          .background(Color(.secondarySystemGroupedBackground))
          .clipShape(RoundedRectangle(cornerRadius: 14))

          ForEach(product.offers) { offer in
            let isCheapest = offer.priceKopecks == product.minPriceKopecks
            HStack {
              VStack(alignment: .leading, spacing: 4) {
                Text("\(offer.store.displayFormat) • \(offer.store.openingHours)")
                  .font(.caption.weight(.bold))
                  .foregroundStyle(magnitRed)
                Text(offer.store.address)
                  .font(.subheadline)
                Text(offer.quantity > 0 ? "В наличии: \(offer.quantity) шт." : "В наличии")
                  .font(.caption)
                  .foregroundStyle(Color(red: 0.12, green: 0.55, blue: 0.22))
              }
              Spacer()
              VStack(alignment: .trailing, spacing: 2) {
                Text(formatPriceRub(offer.priceKopecks))
                  .font(.headline.weight(.bold))
                  .foregroundStyle(isCheapest ? magnitRed : .primary)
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
                  .foregroundStyle(.white)
                  .frame(width: 34, height: 34)
                  .background(magnitRed)
                  .clipShape(Circle())
              }
              .padding(.leading, 6)
            }
            .padding(12)
            .background(isCheapest ? magnitRed.opacity(0.08) : Color(.secondarySystemGroupedBackground))
            .overlay(
              RoundedRectangle(cornerRadius: 14)
                .stroke(isCheapest ? magnitRed.opacity(0.35) : Color.clear, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14))
          }
        }
        .padding()
      }
      .background(Color(.systemGroupedBackground))
      .navigationTitle("Где купить")
      .navigationBarTitleDisplayMode(.inline)
      .toolbar {
        ToolbarItem(placement: .topBarTrailing) {
          Button("Готово") { dismiss() }
        }
      }
    }
  }
}
