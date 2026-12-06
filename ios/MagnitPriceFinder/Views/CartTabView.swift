import SwiftUI

struct CartTabView: View {
  @EnvironmentObject var cartStore: CartStore
  @State private var showJoinAlert = false
  @State private var joinCodeInput = ""
  @State private var assigneeStore: (code: String, address: String)?
  @State private var assigneeInput = ""

  private let magnitRed = Color(red: 0.90, green: 0.0, blue: 0.14)

  private var totalKopecks: Int64 {
    cartStore.items.reduce(0) { $0 + $1.priceKopecks * Int64($1.quantity) }
  }

  private var remainingKopecks: Int64 {
    cartStore.items.filter { !$0.isBought }.reduce(0) { $0 + $1.priceKopecks * Int64($1.quantity) }
  }

  private var groupedStores: [(storeCode: String, items: [CartItem])] {
    let dict = Dictionary(grouping: cartStore.items, by: \.storeCode)
    return dict.keys.sorted().map { ($0, dict[$0] ?? []) }
  }

  var body: some View {
    NavigationStack {
      ZStack {
        Color(.systemGroupedBackground).ignoresSafeArea()

        ScrollView {
          VStack(spacing: 12) {
            if let status = cartStore.statusMessage {
              Text(status)
                .font(.caption.weight(.medium))
                .padding(10)
                .frame(maxWidth: .infinity)
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(RoundedRectangle(cornerRadius: 10))
            }

            if let syncErr = cartStore.syncError {
              Text("Ошибка синхронизации: \(syncErr)")
                .font(.caption)
                .foregroundStyle(.red)
                .padding(10)
                .frame(maxWidth: .infinity)
                .background(Color.red.opacity(0.1))
                .clipShape(RoundedRectangle(cornerRadius: 10))
            }

            // Family Room Card
            VStack(alignment: .leading, spacing: 8) {
              if let code = cartStore.familyRoomCode {
                HStack {
                  VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                      Circle()
                        .fill(Color.green)
                        .frame(width: 8, height: 8)
                      Text("Семейный список: \(code)")
                        .font(.subheadline.weight(.bold))
                    }
                    Text("Живая синхронизация с Android и iPhone")
                      .font(.caption2)
                      .foregroundStyle(.secondary)
                  }
                  Spacer()
                  ShareLink(item: cartStore.buildShareText()) {
                    Text("Пригласить")
                      .font(.caption.weight(.semibold))
                      .padding(.horizontal, 10)
                      .padding(.vertical, 6)
                      .background(Color.green.opacity(0.15))
                      .foregroundStyle(.green)
                      .clipShape(Capsule())
                  }
                  Button {
                    cartStore.leaveFamilyRoom()
                  } label: {
                    Text("Выйти")
                      .font(.caption.weight(.semibold))
                      .padding(.horizontal, 10)
                      .padding(.vertical, 6)
                      .background(Color.red.opacity(0.12))
                      .foregroundStyle(.red)
                      .clipShape(Capsule())
                  }
                }
              } else {
                Text("Семейный список (Firebase Live)")
                  .font(.subheadline.weight(.semibold))
                Text("Создайте комнату или войдите по коду, чтобы собирать покупки вместе.")
                  .font(.caption)
                  .foregroundStyle(.secondary)
                HStack(spacing: 10) {
                  Button {
                    cartStore.createFamilyRoom()
                  } label: {
                    Text("Создать комнату")
                      .font(.caption.weight(.semibold))
                      .frame(maxWidth: .infinity)
                      .padding(.vertical, 8)
                      .background(magnitRed)
                      .foregroundStyle(.white)
                      .clipShape(RoundedRectangle(cornerRadius: 10))
                  }
                  Button {
                    joinCodeInput = ""
                    showJoinAlert = true
                  } label: {
                    Text("Войти по коду")
                      .font(.caption.weight(.semibold))
                      .frame(maxWidth: .infinity)
                      .padding(.vertical, 8)
                      .background(Color(.systemGray5))
                      .foregroundStyle(.primary)
                      .clipShape(RoundedRectangle(cornerRadius: 10))
                  }
                }
              }
            }
            .padding(14)
            .background(Color(.secondarySystemGroupedBackground))
            .clipShape(RoundedRectangle(cornerRadius: 16))

            // Summary Card
            VStack(spacing: 10) {
              HStack {
                VStack(alignment: .leading, spacing: 2) {
                  Text("Итого: \(formatPriceRub(totalKopecks))")
                    .font(.headline.weight(.bold))
                  if remainingKopecks != totalKopecks {
                    Text("Осталось купить: \(formatPriceRub(remainingKopecks))")
                      .font(.caption)
                      .foregroundStyle(magnitRed)
                  }
                }
                Spacer()
                if cartStore.items.contains(where: \.isBought) {
                  Button("Убрать купленное") { cartStore.clearBought() }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(magnitRed)
                }
              }

              HStack(spacing: 10) {
                Button {
                  Task { await cartStore.checkStockNow() }
                } label: {
                  Label("Наличие", systemImage: "bell.badge")
                    .font(.caption.weight(.semibold))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(Color(.systemGray5))
                    .foregroundStyle(.primary)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .disabled(cartStore.items.isEmpty || cartStore.isCheckingStock)

                ShareLink(item: cartStore.buildShareText()) {
                  Label("Поделиться", systemImage: "square.and.arrow.up")
                    .font(.caption.weight(.semibold))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .background(magnitRed)
                    .foregroundStyle(.white)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .disabled(cartStore.items.isEmpty)
              }
            }
            .padding(14)
            .background(Color(.secondarySystemGroupedBackground))
            .clipShape(RoundedRectangle(cornerRadius: 16))

            if cartStore.items.isEmpty {
              VStack(spacing: 10) {
                Image(systemName: "cart.fill")
                  .font(.system(size: 48))
                  .foregroundStyle(magnitRed.opacity(0.7))
                  .padding(.top, 36)
                Text("Корзина пуста")
                  .font(.title3.weight(.semibold))
                Text("Добавляйте товары из поиска или войдите в семейную комнату.")
                  .font(.subheadline)
                  .foregroundStyle(.secondary)
                  .multilineTextAlignment(.center)
                  .padding(.horizontal, 24)
              }
            } else {
              ForEach(groupedStores, id: \.storeCode) { group in
                let first = group.items.first!
                let assignee = cartStore.storeAssignees[group.storeCode] ?? ""
                let storeSum = group.items.reduce(0) { $0 + $1.priceKopecks * Int64($1.quantity) }

                VStack(alignment: .leading, spacing: 10) {
                  HStack {
                    VStack(alignment: .leading, spacing: 2) {
                      Text(first.storeFormat)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(magnitRed)
                      Text(first.storeAddress)
                        .font(.subheadline.weight(.semibold))
                    }
                    Spacer()
                    Text(formatPriceRub(storeSum))
                      .font(.subheadline.weight(.bold))
                  }

                  Button {
                    assigneeInput = assignee
                    assigneeStore = (group.storeCode, first.storeAddress)
                  } label: {
                    Label(assignee.isEmpty ? "Кто идёт в этот магазин?" : "Идёт: \(assignee)", systemImage: "person.fill")
                      .font(.caption.weight(.medium))
                      .padding(.horizontal, 10)
                      .padding(.vertical, 5)
                      .background(Color(.systemGray6))
                      .foregroundStyle(.primary)
                      .clipShape(Capsule())
                  }

                  Divider()

                  ForEach(group.items) { item in
                    VStack(alignment: .leading, spacing: 4) {
                      HStack(spacing: 10) {
                        Button {
                          cartStore.toggleBought(itemKey: item.key)
                        } label: {
                          Image(systemName: item.isBought ? "checkmark.circle.fill" : "circle")
                            .font(.title3)
                            .foregroundStyle(item.isBought ? .green : .secondary)
                        }

                        VStack(alignment: .leading, spacing: 2) {
                          Text(item.productName)
                            .font(.subheadline)
                            .strikethrough(item.isBought)
                            .foregroundStyle(item.isBought ? .secondary : .primary)
                          Text("\(formatPriceRub(item.priceKopecks)) × \(item.quantity) = \(formatPriceRub(item.priceKopecks * Int64(item.quantity)))")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(magnitRed)
                        }
                        Spacer()

                        HStack(spacing: 8) {
                          Button {
                            cartStore.updateQuantity(itemKey: item.key, delta: -1)
                          } label: {
                            Image(systemName: "minus.circle.fill")
                              .foregroundStyle(.secondary)
                          }
                          Text("\(item.quantity)")
                            .font(.subheadline.weight(.bold))
                          Button {
                            cartStore.updateQuantity(itemKey: item.key, delta: 1)
                          } label: {
                            Image(systemName: "plus.circle.fill")
                              .foregroundStyle(magnitRed)
                          }
                        }
                        .font(.title3)
                      }

                      if item.isOutOfStock && !item.isBought {
                        Label("Товар закончился в этом магазине!", systemImage: "exclamationmark.triangle.fill")
                          .font(.caption.weight(.bold))
                          .foregroundStyle(.red)
                          .padding(6)
                          .frame(maxWidth: .infinity, alignment: .leading)
                          .background(Color.red.opacity(0.1))
                          .clipShape(RoundedRectangle(cornerRadius: 8))
                      }
                    }
                  }
                }
                .padding(14)
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(RoundedRectangle(cornerRadius: 16))
              }
            }
          }
          .padding()
        }
      }
      .navigationTitle("Корзина")
      .navigationBarTitleDisplayMode(.inline)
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
