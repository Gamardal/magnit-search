import SwiftUI

struct MainTabView: View {
  @EnvironmentObject var viewModel: AppViewModel
  @EnvironmentObject var cartStore: CartStore
  @State private var selectedTab = 0

  var body: some View {
    TabView(selection: $selectedTab) {
      SearchTabView(selectedTab: $selectedTab)
        .tabItem {
          Label("Поиск цен", systemImage: "magnifyingglass")
        }
        .tag(0)

      StoresTabView(selectedTab: $selectedTab)
        .tabItem {
          Label("Магазины", systemImage: "storefront")
        }
        .tag(1)

      CartTabView()
        .tabItem {
          Label("Корзина", systemImage: "cart")
        }
        .badge(cartStore.items.reduce(0) { $0 + $1.quantity })
        .tag(2)
    }
  }
}
