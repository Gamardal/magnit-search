package com.magnit.pricefinder.ui.main

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import coil.compose.AsyncImage
import com.magnit.pricefinder.data.AggregatedProduct
import com.magnit.pricefinder.data.LocationHelper
import com.magnit.pricefinder.data.MagnitStore
import com.magnit.pricefinder.data.ProductOffer
import com.magnit.pricefinder.data.distanceMeters
import com.magnit.pricefinder.data.formatDistance
import com.magnit.pricefinder.data.formatPriceRub

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: MainScreenViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
  val storeAssignees by viewModel.storeAssignees.collectAsStateWithLifecycle()
  val familyRoomCode by viewModel.familyRoomCode.collectAsStateWithLifecycle()
  val syncError by viewModel.syncError.collectAsStateWithLifecycle()
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  var showLocationDialog by rememberSaveable { mutableStateOf(false) }
  var showPyaterochkaLogin by rememberSaveable { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(uiState.cartStatusMessage, selectedTab) {
    val msg = uiState.cartStatusMessage
    if (msg != null && selectedTab != 2) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearCartStatusMessage()
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "Магнит Поиск",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Где взять и по какой цене",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            )
          }
        },
        actions = {
          Surface(
            modifier = Modifier
              .padding(end = 12.dp)
              .clip(RoundedCornerShape(20.dp))
              .clickable { showLocationDialog = true },
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = "Город",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = uiState.locationQuery,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.primary,
          titleContentColor = MaterialTheme.colorScheme.onPrimary,
        ),
      )
    },
    bottomBar = {
      NavigationBar {
        NavigationBarItem(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          label = { Text("Поиск цен") },
        )
        NavigationBarItem(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          icon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
          label = {
            val count = uiState.activeStores.size
            Text(if (count > 0) "Магазины ($count)" else "Магазины")
          },
        )
        NavigationBarItem(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          icon = { Icon(Icons.Rounded.ShoppingCart, contentDescription = null) },
          label = {
            val totalQty = cartItems.sumOf { it.quantity }
            Text(if (totalQty > 0) "Корзина ($totalQty)" else "Корзина")
          },
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      when (selectedTab) {
        0 -> SearchProductsTab(
          uiState = uiState,
          onQueryChange = viewModel::onProductQueryChange,
          onSearch = { viewModel.searchProducts() },
          onQuickSearch = { term -> viewModel.searchProducts(term) },
          onOpenStoresTab = { selectedTab = 1 },
          onClearSingleStore = viewModel::clearSingleStoreFilter,
          onOpenPyaterochkaLogin = { showPyaterochkaLogin = true },
          onProductClick = { product -> viewModel.openProductDetails(product) },
          onAddCheapestToCart = { product ->
            product.offers.firstOrNull()?.let { viewModel.addToCart(it) }
          },
        )

        1 -> StoresTab(
          uiState = uiState,
          onLocationChange = viewModel::onLocationQueryChange,
          onSearchStores = { viewModel.loadStores() },
          onLocateNearby = viewModel::locateNearbyStores,
          onToggleStore = viewModel::toggleStoreSelection,
          onSelectAll = viewModel::selectAllStores,
          onOpenStoreCatalog = { store ->
            viewModel.searchInSingleStore(store)
            selectedTab = 0
          },
        )

        2 -> CartTab(
          items = cartItems,
          storeAssignees = storeAssignees,
          familyRoomCode = familyRoomCode,
          syncError = syncError,
          isCheckingStock = uiState.isCheckingCartStock,
          statusMessage = uiState.cartStatusMessage,
          onToggleBought = viewModel::toggleCartBought,
          onUpdateQuantity = viewModel::updateCartQuantity,
          onRemoveItem = viewModel::removeFromCart,
          onClearBought = viewModel::clearBoughtFromCart,
          onCheckStockNow = viewModel::checkCartStockNow,
          onSetStoreAssignee = viewModel::setStoreAssignee,
          onBuildShareText = viewModel::buildShareText,
          onImportSharedList = viewModel::importSharedList,
          onCreateFamilyRoom = viewModel::createFamilyRoom,
          onJoinFamilyRoom = viewModel::joinFamilyRoom,
          onLeaveFamilyRoom = viewModel::leaveFamilyRoom,
        )
      }
    }
  }

  uiState.selectedProduct?.let { product ->
    ProductOffersBottomSheet(
      product = product,
      onDismiss = { viewModel.openProductDetails(null) },
      onAddOfferToCart = { offer -> viewModel.addToCart(offer) },
    )
  }

  if (showLocationDialog) {
    LocationDialog(
      currentLocation = uiState.locationQuery,
      onDismiss = { showLocationDialog = false },
      onConfirm = { newLocation ->
        showLocationDialog = false
        viewModel.loadStores(newLocation)
      },
    )
  }

  if (showPyaterochkaLogin) {
    PyaterochkaWebViewDialog(
      initialSapCode = uiState.pyaterochkaSapCode,
      onDismiss = { showPyaterochkaLogin = false },
      onSessionCaptured = { cookies, ua, sap ->
        showPyaterochkaLogin = false
        viewModel.savePyaterochkaSession(cookies, ua, sap)
      },
    )
  }
}

@Composable
private fun SearchProductsTab(
  uiState: MainUiState,
  onQueryChange: (String) -> Unit,
  onSearch: () -> Unit,
  onQuickSearch: (String) -> Unit,
  onOpenStoresTab: () -> Unit,
  onClearSingleStore: () -> Unit,
  onOpenPyaterochkaLogin: () -> Unit,
  onProductClick: (AggregatedProduct) -> Unit,
  onAddCheapestToCart: (AggregatedProduct) -> Unit,
) {
  val keyboard = LocalSoftwareKeyboardController.current
  val quickTerms = remember { listOf("Молоко", "Сыр", "Хлеб", "Кофе", "Яйца", "Масло", "Шоколад") }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      OutlinedTextField(
        value = uiState.productQuery,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Найти товар (например: молоко, сыр...)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          if (uiState.productQuery.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
              Icon(Icons.Rounded.Close, contentDescription = "Очистить")
            }
          }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
          onSearch = {
            keyboard?.hide()
            onSearch()
          },
        ),
      )

      Spacer(Modifier.height(8.dp))

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        quickTerms.forEach { term ->
          AssistChip(
            onClick = {
              keyboard?.hide()
              onQuickSearch(term)
            },
            label = { Text(term) },
          )
        }
      }

      Spacer(Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val single = uiState.singleStoreFilter
        if (single != null) {
          Text(
            text = "Только: ${single.shortAddress}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = onClearSingleStore) {
            Text("Все магазины")
          }
        } else {
          Text(
            text = if (uiState.isLoadingStores) {
              "Загрузка магазинов в «${uiState.locationQuery}»..."
            } else {
              "Магазинов для поиска: ${uiState.activeStores.size}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          TextButton(onClick = onOpenPyaterochkaLogin) {
            Text(
              text = if (uiState.isPyaterochkaConnected) "5ка ✓" else "5ка: Войти",
              color = if (uiState.isPyaterochkaConnected) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
            )
          }
          TextButton(onClick = onOpenStoresTab) {
            Text("Выбрать")
          }
        }
      }
    }

    if (uiState.isSearchingProducts || uiState.isLoadingStores) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    uiState.errorMessage?.let { msg ->
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
      ) {
        Text(
          text = msg,
          modifier = Modifier.padding(12.dp),
          color = MaterialTheme.colorScheme.onErrorContainer,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }

    if (!uiState.hasSearched && uiState.products.isEmpty() && !uiState.isSearchingProducts) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(32.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Rounded.ShoppingBag,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
          )
          Spacer(Modifier.height(12.dp))
          Text(
            text = "Сравните цены в магазинах Магнит",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = "Введите название товара или нажмите на быстрый тег выше — приложение проверит наличие и цены сразу по выбранным магазинам.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(uiState.products, key = { it.productId }) { product ->
          AggregatedProductCard(
            product = product,
            totalSearchedStores = uiState.activeStores.size,
            onClick = { onProductClick(product) },
            onAddToCart = { onAddCheapestToCart(product) },
          )
        }
      }
    }
  }
}

@Composable
private fun AggregatedProductCard(
  product: AggregatedProduct,
  totalSearchedStores: Int,
  onClick: () -> Unit,
  onAddToCart: () -> Unit,
) {
  val cheapest = product.offers.first()
  val priceLabel = if (product.minPriceKopecks == product.maxPriceKopecks) {
    formatPriceRub(product.minPriceKopecks)
  } else {
    "${formatPriceRub(product.minPriceKopecks)} – ${formatPriceRub(product.maxPriceKopecks)}"
  }

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(76.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFFF5F5F5)),
        contentAlignment = Alignment.Center,
      ) {
        if (product.imageUrl != null) {
          AsyncImage(
            model = product.imageUrl,
            contentDescription = product.name,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.ShoppingBag,
            contentDescription = null,
            tint = Color.Gray,
          )
        }
      }

      Spacer(Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = product.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(6.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = priceLabel,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          if (product.hasPromo) {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = "Акция",
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        Spacer(Modifier.height(4.dp))

        Text(
          text = "В наличии в ${product.storeCount} из $totalSearchedStores магаз.",
          style = MaterialTheme.typography.labelMedium,
          color = Color(0xFF2E7D32),
          fontWeight = FontWeight.Medium,
        )

        Spacer(Modifier.height(2.dp))

        Text(
          text = "Дешевле всего: ${cheapest.store.shortAddress}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      IconButton(onClick = onAddToCart) {
        Icon(
          imageVector = Icons.Rounded.AddShoppingCart,
          contentDescription = "В корзину",
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductOffersBottomSheet(
  product: AggregatedProduct,
  onDismiss: () -> Unit,
  onAddOfferToCart: (ProductOffer) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 24.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (product.imageUrl != null) {
          AsyncImage(
            model = product.imageUrl,
            contentDescription = product.name,
            modifier = Modifier
              .size(64.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFFF5F5F5)),
            contentScale = ContentScale.Fit,
          )
          Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = product.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = "Найдено в ${product.storeCount} магазинах (отсортировано по цене)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(Modifier.height(14.dp))
      HorizontalDivider()
      Spacer(Modifier.height(8.dp))

      LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(product.offers, key = { it.store.storeCode }) { offer ->
          StoreOfferRow(
            offer = offer,
            isCheapest = offer.priceKopecks == product.minPriceKopecks,
            onAddToCart = { onAddOfferToCart(offer) },
          )
        }
      }
    }
  }
}

@Composable
private fun StoreOfferRow(
  offer: ProductOffer,
  isCheapest: Boolean,
  onAddToCart: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = if (isCheapest) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    },
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = offer.store.displayFormat,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = offer.store.openingHours,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.height(2.dp))
        Text(
          text = offer.store.address,
          style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text = if (offer.quantity > 0) "В наличии: ${offer.quantity} шт." else "В наличии",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFF2E7D32),
        )
      }

      Spacer(Modifier.width(12.dp))

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = formatPriceRub(offer.priceKopecks),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = if (isCheapest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        offer.oldPriceKopecks?.let { old ->
          Text(
            text = formatPriceRub(old),
            style = MaterialTheme.typography.bodySmall,
            textDecoration = TextDecoration.LineThrough,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        offer.discountPercent?.let { pct ->
          Text(
            text = "-$pct%",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      Spacer(Modifier.width(6.dp))

      IconButton(onClick = onAddToCart) {
        Icon(
          imageVector = Icons.Rounded.AddShoppingCart,
          contentDescription = "В корзину",
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun StoresTab(
  uiState: MainUiState,
  onLocationChange: (String) -> Unit,
  onSearchStores: () -> Unit,
  onLocateNearby: () -> Unit,
  onToggleStore: (String) -> Unit,
  onSelectAll: (Boolean) -> Unit,
  onOpenStoreCatalog: (MagnitStore) -> Unit,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val keyboard = LocalSoftwareKeyboardController.current
  var showMap by rememberSaveable { mutableStateOf(true) }
  val locationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { result ->
    val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (granted) {
      onLocateNearby()
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = uiState.locationQuery,
        onValueChange = onLocationChange,
        modifier = Modifier.weight(1f),
        placeholder = { Text("Город или улица (Москва, Казань...)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
          onSearch = {
            keyboard?.hide()
            onSearchStores()
          },
        ),
      )
      Spacer(Modifier.width(6.dp))
      FilledTonalButton(
        onClick = {
          keyboard?.hide()
          if (LocationHelper.hasLocationPermission(context)) {
            onLocateNearby()
          } else {
            locationLauncher.launch(
              arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
              ),
            )
          }
        },
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
      ) {
        Icon(Icons.Rounded.MyLocation, contentDescription = "Рядом", modifier = Modifier.size(18.dp))
      }
      Spacer(Modifier.width(6.dp))
      Button(
        onClick = {
          keyboard?.hide()
          onSearchStores()
        },
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Найти")
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Найдено: ${uiState.stores.size} • Выбрано: ${uiState.selectedStoreCodes.size}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { showMap = !showMap }) {
          Text(if (showMap) "Список" else "Карта")
        }
        TextButton(onClick = { onSelectAll(true) }) { Text("Выбрать 15") }
        TextButton(onClick = { onSelectAll(false) }) { Text("Снять") }
      }
    }

    if (uiState.isLoadingStores) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    } else if (showMap) {
      StoreMapView(
        stores = uiState.stores,
        selectedStoreCodes = uiState.selectedStoreCodes,
        userLocation = uiState.userLocation,
        onToggleStore = onToggleStore,
        onOpenStoreCatalog = onOpenStoreCatalog,
      )
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(uiState.stores, key = { it.storeCode }) { store ->
          val checked = store.storeCode in uiState.selectedStoreCodes
          Card(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onToggleStore(store.storeCode) },
            shape = RoundedCornerShape(14.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = checked,
                onCheckedChange = { onToggleStore(store.storeCode) },
              )
              Spacer(Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = store.displayFormat,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Spacer(Modifier.width(8.dp))
                  val dist = uiState.userLocation?.let { (uLat, uLon) ->
                    if (store.latitude != 0.0 && store.longitude != 0.0) {
                      formatDistance(distanceMeters(uLat, uLon, store.latitude, store.longitude)) + " • "
                    } else ""
                  }.orEmpty()
                  Text(
                    text = "$dist${store.openingHours}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                  text = store.address,
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
              Spacer(Modifier.width(8.dp))
              FilledTonalButton(
                onClick = { onOpenStoreCatalog(store) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              ) {
                Text("Цены", style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LocationDialog(
  currentLocation: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var text by remember { mutableStateOf(currentLocation) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Город или адрес") },
    text = {
      Column {
        Text(
          text = "Введите город, район или улицу для поиска магазинов Магнит:",
          style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          placeholder = { Text("Например: Москва, Казань, Тверская") },
        )
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(text.ifBlank { "Москва" }) }) {
        Text("Применить")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Отмена")
      }
    },
  )
}
