package com.magnit.pricefinder.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.magnit.pricefinder.data.AggregatedProduct
import com.magnit.pricefinder.data.CartItem
import com.magnit.pricefinder.data.CartRepository
import com.magnit.pricefinder.data.LocationHelper
import com.magnit.pricefinder.data.MagnitApiClient
import com.magnit.pricefinder.data.MagnitStore
import com.magnit.pricefinder.data.ProductOffer
import com.magnit.pricefinder.data.PyaterochkaService
import com.magnit.pricefinder.data.StockStatus
import com.magnit.pricefinder.data.distanceMeters
import com.magnit.pricefinder.notifications.NotificationHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
  val locationQuery: String = "Москва",
  val productQuery: String = "",
  val stores: List<MagnitStore> = emptyList(),
  val selectedStoreCodes: Set<String> = emptySet(),
  val isLoadingStores: Boolean = false,
  val isSearchingProducts: Boolean = false,
  val products: List<AggregatedProduct> = emptyList(),
  val selectedProduct: AggregatedProduct? = null,
  val singleStoreFilter: MagnitStore? = null,
  val errorMessage: String? = null,
  val hasSearched: Boolean = false,
  val isCheckingCartStock: Boolean = false,
  val cartStatusMessage: String? = null,
  val userLocation: Pair<Double, Double>? = null,
  val isPyaterochkaConnected: Boolean = false,
  val pyaterochkaSapCode: String = "3CRL",
) {
  val activeStores: List<MagnitStore>
    get() = when {
      singleStoreFilter != null -> listOf(singleStoreFilter)
      selectedStoreCodes.isNotEmpty() -> stores.filter { it.storeCode in selectedStoreCodes }
      else -> stores.take(10)
    }
}

class MainScreenViewModel(
  application: Application,
) : AndroidViewModel(application) {

  private val api = MagnitApiClient()
  private val cartRepository = CartRepository.getInstance(application)
  private val pyaterochka = PyaterochkaService.getInstance(application)

  private val _uiState = MutableStateFlow(
    MainUiState(
      isPyaterochkaConnected = pyaterochka.isConnected,
      pyaterochkaSapCode = pyaterochka.sapCode,
    )
  )
  val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

  val cartItems: StateFlow<List<CartItem>> = cartRepository.items
  val storeAssignees: StateFlow<Map<String, String>> = cartRepository.storeAssignees
  val familyRoomCode: StateFlow<String?> = cartRepository.familyRoomCode
  val syncError: StateFlow<String?> = cartRepository.syncError

  init {
    loadStores("Москва")
  }

  fun onLocationQueryChange(query: String) {
    _uiState.update { it.copy(locationQuery = query) }
  }

  fun onProductQueryChange(query: String) {
    _uiState.update { it.copy(productQuery = query) }
  }

  fun loadStores(query: String = _uiState.value.locationQuery) {
    val cleanQuery = query.trim().ifEmpty { "Москва" }
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          locationQuery = cleanQuery,
          isLoadingStores = true,
          errorMessage = null,
          singleStoreFilter = null,
        )
      }
      api.searchStores(cleanQuery, limit = 60)
        .onSuccess { list ->
          val userLoc = _uiState.value.userLocation
          val sorted = if (userLoc != null) {
            list.sortedBy { s ->
              if (s.latitude == 0.0 && s.longitude == 0.0) Double.MAX_VALUE
              else distanceMeters(userLoc.first, userLoc.second, s.latitude, s.longitude)
            }
          } else {
            list
          }
          val defaultSelected = sorted.take(10).map { it.storeCode }.toSet()
          _uiState.update {
            it.copy(
              stores = sorted,
              selectedStoreCodes = defaultSelected,
              isLoadingStores = false,
              errorMessage = if (sorted.isEmpty()) "Магазины по запросу «$cleanQuery» не найдены" else null,
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingStores = false,
              errorMessage = "Ошибка загрузки магазинов: ${err.localizedMessage ?: "проверьте интернет"}",
            )
          }
        }
    }
  }

  fun toggleStoreSelection(storeCode: String) {
    _uiState.update { state ->
      val next = state.selectedStoreCodes.toMutableSet()
      if (storeCode in next) next.remove(storeCode) else next.add(storeCode)
      state.copy(selectedStoreCodes = next, singleStoreFilter = null)
    }
  }

  fun selectAllStores(select: Boolean) {
    _uiState.update { state ->
      val next = if (select) state.stores.take(15).map { it.storeCode }.toSet() else emptySet()
      state.copy(selectedStoreCodes = next, singleStoreFilter = null)
    }
  }

  fun searchInSingleStore(store: MagnitStore) {
    _uiState.update {
      it.copy(
        singleStoreFilter = store,
        selectedStoreCodes = setOf(store.storeCode),
      )
    }
    if (_uiState.value.productQuery.isNotBlank()) {
      searchProducts()
    }
  }

  fun clearSingleStoreFilter() {
    _uiState.update { it.copy(singleStoreFilter = null) }
  }

  fun searchProducts(overrideTerm: String? = null) {
    val term = (overrideTerm ?: _uiState.value.productQuery).trim()
    if (term.isBlank()) return

    val targetStores = _uiState.value.activeStores
    if (targetStores.isEmpty()) {
      _uiState.update { it.copy(errorMessage = "Выберите хотя бы один магазин на вкладке «Магазины»") }
      return
    }

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          productQuery = term,
          isSearchingProducts = true,
          errorMessage = null,
          hasSearched = true,
        )
      }
      runCatching {
        coroutineScope {
          val magnitJob = async {
            api.searchAcrossStores(term = term, stores = targetStores, limitPerStore = 20)
          }
          val pyaterochkaJob = if (pyaterochka.isConnected) {
            async { pyaterochka.searchProducts(term = term, limit = 15).getOrElse { emptyList() } }
          } else {
            null
          }
          val magnitResults = magnitJob.await()
          val fiveResults = pyaterochkaJob?.await().orEmpty()
          magnitResults + fiveResults
        }
      }.onSuccess { results ->
        _uiState.update {
          it.copy(
            products = results,
            isSearchingProducts = false,
            errorMessage = if (results.isEmpty()) "По запросу «$term» ничего не найдено в выбранных магазинах" else null,
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isSearchingProducts = false,
            errorMessage = "Ошибка поиска: ${err.localizedMessage ?: "неизвестная ошибка"}",
          )
        }
      }
    }
  }

  fun openProductDetails(product: AggregatedProduct?) {
    _uiState.update { it.copy(selectedProduct = product) }
  }

  fun addToCart(offer: ProductOffer) {
    cartRepository.addOffer(offer)
    _uiState.update { it.copy(cartStatusMessage = "Добавлено в корзину: ${offer.name}") }
  }

  fun updateCartQuantity(itemKey: String, delta: Int) {
    cartRepository.updateQuantity(itemKey, delta)
  }

  fun toggleCartBought(itemKey: String) {
    cartRepository.toggleBought(itemKey)
  }

  fun removeFromCart(itemKey: String) {
    cartRepository.removeItem(itemKey)
  }

  fun clearBoughtFromCart() {
    cartRepository.clearBought()
  }

  fun clearCart() {
    cartRepository.clearAll()
  }

  fun setStoreAssignee(storeCode: String, assignee: String) {
    cartRepository.setStoreAssignee(storeCode, assignee)
  }

  fun clearCartStatusMessage() {
    _uiState.update { it.copy(cartStatusMessage = null) }
  }

  fun checkCartStockNow() {
    val unbought = cartRepository.items.value.filter { !it.isBought }
    if (unbought.isEmpty()) {
      _uiState.update { it.copy(cartStatusMessage = "В корзине нет активных товаров для проверки") }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isCheckingCartStock = true, cartStatusMessage = null) }
      val updates = mutableMapOf<String, StockStatus>()
      val outOfStock = mutableListOf<CartItem>()

      coroutineScope {
        val results = unbought.map { item ->
          async {
            val status = api.checkProductStock(
              productId = item.productId,
              storeCode = item.storeCode,
              storeType = item.apiStoreType,
              catalogType = item.apiCatalogType,
            ).getOrNull()
            item to status
          }
        }.awaitAll()

        results.forEach { (item, status) ->
          if (status != null) {
            updates[item.key] = status
            if (!status.inStock) {
              outOfStock.add(item)
            }
          }
        }
      }

      if (updates.isNotEmpty()) {
        cartRepository.updateStockStatuses(updates)
      }

      if (outOfStock.isNotEmpty()) {
        NotificationHelper.notifyOutOfStock(getApplication(), outOfStock)
        _uiState.update {
          it.copy(
            isCheckingCartStock = false,
            cartStatusMessage = "Нет в наличии: ${outOfStock.size} поз. (отправлено уведомление)",
          )
        }
      } else {
        _uiState.update {
          it.copy(
            isCheckingCartStock = false,
            cartStatusMessage = "Все товары в корзине есть в наличии",
          )
        }
      }
    }
  }

  fun buildShareText(): String = cartRepository.buildShareText()

  fun importSharedList(rawText: String, replaceExisting: Boolean): Result<Int> {
    return cartRepository.importSharePayload(rawText, replaceExisting).onSuccess { count ->
      _uiState.update { it.copy(cartStatusMessage = "Загружено позиций в общий список: $count") }
    }
  }

  fun createFamilyRoom() {
    val code = cartRepository.createFamilyRoom()
    _uiState.update { it.copy(cartStatusMessage = "Создана семейная комната: $code") }
  }

  fun joinFamilyRoom(code: String): Result<String> {
    return cartRepository.joinFamilyRoom(code).onSuccess { joined ->
      _uiState.update { it.copy(cartStatusMessage = "Вы вошли в семейную комнату: $joined") }
    }
  }

  fun leaveFamilyRoom() {
    cartRepository.leaveFamilyRoom()
    _uiState.update { it.copy(cartStatusMessage = "Вы вышли из семейной комнаты") }
  }

  fun locateNearbyStores() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingStores = true, errorMessage = null) }
      val loc = LocationHelper.getCurrentLocation(getApplication())
      if (loc == null) {
        _uiState.update {
          it.copy(
            isLoadingStores = false,
            errorMessage = "Не удалось определить геопозицию. Включите GPS и разрешите доступ.",
          )
        }
        return@launch
      }
      _uiState.update { it.copy(userLocation = loc) }
      val city = api.defineCityByLocation(loc.first, loc.second).getOrElse { _uiState.value.locationQuery }
      loadStores(city)
    }
  }

  fun savePyaterochkaSession(cookies: String, userAgent: String, sapCode: String) {
    pyaterochka.saveSession(cookies, userAgent, sapCode)
    _uiState.update {
      it.copy(
        isPyaterochkaConnected = pyaterochka.isConnected,
        pyaterochkaSapCode = pyaterochka.sapCode,
        cartStatusMessage = if (pyaterochka.isConnected) {
          "Пятёрочка подключена (магазин ${pyaterochka.sapCode})"
        } else {
          "Cookies не получены — попробуйте войти на 5ka.ru"
        },
      )
    }
  }
}
