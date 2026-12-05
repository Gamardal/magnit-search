import SwiftUI

struct CartTabView: View {
  @EnvironmentObject var cartStore: CartStore
  @State private var showJoinAlert = false
  @State private var joinCodeInput = ""
  @State private var assigneeStore: (code: String, address: String)?
  @State private var assigneeInput = ""

  private var totalKopecks: Int64 {
    cartStore.items.reduce(0) { $0 + $1.priceKopecks * Int64($1.quantity) }
  }

  private var groupedStores: [(storeCode: String, items: [CartItem])] {
    let dict = Dictionary(grouping: cartStore.items, by: \.storeCode)
    return dict.keys.sorted().map { ($0, dict[$0] ?? []) }
  }

  var body: some View {
    NavigationStack {
      VStack(spacing: 8) {
        if let status = cartStore.statusMessage {
          Text(status)
            .font(.caption)
            .padding(8)
            .frame(maxWidth: .infinity)
            .background(Color(.secondarySystemBackground))
            .clipShape(RoundedRectangle(cornerRadius: 8))
            .padding(.horizontal)
        }

        // Family Room Card
        VStack(alignment: .leading, spacing: 6) {
          if let code = cartStore.familyRoomCode {
            HStack {
              VStack(alignment: .leading) {
                Text("Семейный список (Live): \(code)")
                  .font(.subheadline.weight(.bold))
                  .foregroundStyle(.green)
                Text("Синхронизация с Android и iPhone в реальном времени")
                  .font(.caption2)
                  .foregroundStyle(.secondary)
              }
              Spacer()
              ShareLink(item: cartStore.buildShareText()) {
                Text("Пригласить")
              }
              .font(.caption)
              Button("Выйти") { cartStore.leaveFamilyRoom() }
                .font(.caption)
                .foregroundStyle(.red)
            }
          } else {
            Text("Семейный список (Firebase Live)")
              .font(.subheadline.weight(.semibold))
            HStack {
              Button("Создать комнату") { cartStore.createFamilyRoom() }
                .buttonStyle(.borderedProminent)
                .controlSize(.small)
              Button("Войти по коду") {
                joinCodeInput = ""
                showJoinAlert = true
              }
              .buttonStyle(.bordered)
              .controlSize(.small)
            }
          }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal)

        // Summary & Actions
        HStack {
          VStack(alignment: .leading) {
            Text("Итого: \(formatPriceRub(totalKopecks))")
              .font(.headline)
          }
          Spacer()
          Button {
            Task { await cartStore.checkStockNow() }
          } label: {
            Label("Наличие", systemImage: "bell.badge")
          }
          .buttonStyle(.bordered)
          .controlSize(.small)
          .disabled(cartStore.items.isEmpty || cartStore.isCheckingStock)

          ShareLink(item: cartStore.buildShareText()) {
            Label("Поделиться", systemImage: "square.and.arrow.up")
          }
          .buttonStyle(.borderedProminent)
          .controlSize(.small)
          .disabled(cartStore.items.isEmpty)
        }
        .padding(.horizontal)

        if cartStore.items.isEmpty {
          Spacer()
          VStack(spacing: 8) {
            Image(systemName: "cart")
              .font(.system(size: 48))
              .foregroundStyle(.red.opacity(0.6))
            Text("Корзина пуста")
              .font(.headline)
            Text("Добавляйте товары из поиска или войдите в семейную комнату.")
              .font(.subheadline)
              .foregroundStyle(.secondary)
              .multilineTextAlignment(.center)
              .padding(.horizontal, 32)
          }
          Spacer()
        } else {
          List {
            ForEach(groupedStores, id: \.storeCode) { group in
              let first = group.items.first!
              let assignee = cartStore.storeAssignees[group.storeCode] ?? ""
              Section {
                ForEach(group.items) { item in
                  VStack(alignment: .leading, spacing: 4) {
                    HStack {
                      Image(systemName: item.isBought ? "checkmark.circle.fill" : "circle")
                        .foregroundStyle(item.isBought ? .green : .secondary)
                        .onTapGesture { cartStore.toggleBought(itemKey: item.key) }

                      VStack(alignment: .leading) {
                        Text(item.productName)
                          .font(.subheadline)
                          .strikethrough(item.isBought)
                        Text("\(formatPriceRub(item.priceKopecks)) × \(item.quantity) = \(formatPriceRub(item.priceKopecks * Int64(item.quantity)))")
                          .font(.caption.weight(.semibold))
                          .foregroundStyle(.red)
                      }
                      Spacer()
                      Stepper("", value: Binding(
                        get: { item.quantity },
                        set: { newVal in
                          cartStore.updateQuantity(itemKey: item.key, delta: newVal - item.quantity)
                        }
                      ), in: 0...99)
                      .labelsHidden()
                    }
                    if item.isOutOfStock && !item.isBought {
                      Text("Товар закончился в этом магазине!")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.red)
                    }
                  }
                }
              } header: {
                HStack {
                  VStack(alignment: .leading) {
                    Text(first.storeFormat).foregroundStyle(.red)
                    Text(first.storeAddress).font(.caption)
                  }
                  Spacer()
                  Button(assignee.isEmpty ? "Кто идёт?" : "Идёт: \(assignee)") {
                    assigneeInput = assignee
                    assigneeStore = (group.storeCode, first.storeAddress)
                  }
                  .font(.caption)
                }
              }
            }
          }
          .listStyle(.insetGrouped)
        }
      }
      .navigationTitle("Корзина")
      .toolbar {
        if cartStore.items.contains(where: \.isBought) {
          ToolbarItem(placement: .topBarTrailing) {
            Button("Убрать купленное") { cartStore.clearBought() }
          }
        }
      }
      .alert("Войти в семейную комнату", isPresented: $showJoinAlert) {
        TextField("FAM-1234", text: $joinCodeInput)
        Button("Войти") {
          _ = cartStore.joinFamilyRoom(raw: joinCodeInput)
        }
        Button("Отмена", role: .cancel) {}
      }
      .alert("Кто идёт в магазин?", isPresented: Binding(
        get: { assigneeStore != nil },
        set: { if !$0 { assigneeStore = nil } }
      )) {
        TextField("Я, Партнёр...", text: $assigneeInput)
        Button("Сохранить") {
          if let s = assigneeStore {
            cartStore.setStoreAssignee(storeCode: s.code, assignee: assigneeInput)
          }
          assigneeStore = nil
        }
        Button("Отмена", role: .cancel) { assigneeStore = nil }
      }
    }
  }
}
