package com.magnit.pricefinder.ui.main

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.magnit.pricefinder.data.CartItem
import com.magnit.pricefinder.data.formatPriceRub

@Composable
fun CartTab(
  items: List<CartItem>,
  storeAssignees: Map<String, String>,
  familyRoomCode: String?,
  syncError: String?,
  isCheckingStock: Boolean,
  statusMessage: String?,
  onToggleBought: (String) -> Unit,
  onUpdateQuantity: (String, Int) -> Unit,
  onRemoveItem: (String) -> Unit,
  onClearBought: () -> Unit,
  onCheckStockNow: () -> Unit,
  onSetStoreAssignee: (String, String) -> Unit,
  onBuildShareText: () -> String,
  onImportSharedList: (String, Boolean) -> Result<Int>,
  onCreateFamilyRoom: () -> Unit,
  onJoinFamilyRoom: (String) -> Result<String>,
  onLeaveFamilyRoom: () -> Unit,
) {
  val context = LocalContext.current
  var showImportDialog by remember { mutableStateOf(false) }
  var showJoinRoomDialog by remember { mutableStateOf(false) }
  var assigneeTargetStore by remember { mutableStateOf<Pair<String, String>?>(null) }

  val totalKopecks = items.sumOf { it.priceKopecks * it.quantity }
  val remainingKopecks = items.filter { !it.isBought }.sumOf { it.priceKopecks * it.quantity }
  val groupedByStore = remember(items) { items.groupBy { it.storeCode } }

  Column(modifier = Modifier.fillMaxSize()) {
    if (isCheckingStock) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    statusMessage?.let { msg ->
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(10.dp),
      ) {
        Text(
          text = msg,
          modifier = Modifier.padding(10.dp),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
    }

    syncError?.let { err ->
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(10.dp),
      ) {
        Text(
          text = err,
          modifier = Modifier.padding(10.dp),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
      }
    }

    FamilyRoomCard(
      roomCode = familyRoomCode,
      onCreateRoom = onCreateFamilyRoom,
      onOpenJoinDialog = { showJoinRoomDialog = true },
      onShareRoom = {
        val shareText = onBuildShareText()
        val intent = Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Пригласить в семейный список"))
      },
      onLeaveRoom = onLeaveFamilyRoom,
    )

    // Top Actions Card
    Card(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      shape = RoundedCornerShape(16.dp),
    ) {
      Column(modifier = Modifier.padding(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "Итого: ${formatPriceRub(totalKopecks)}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            if (remainingKopecks != totalKopecks) {
              Text(
                text = "Осталось купить на ${formatPriceRub(remainingKopecks)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          if (items.any { it.isBought }) {
            TextButton(onClick = onClearBought) {
              Text("Убрать купленное")
            }
          }
        }

        Spacer(Modifier.height(8.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilledTonalButton(
            onClick = onCheckStockNow,
            enabled = items.isNotEmpty() && !isCheckingStock,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Наличие", style = MaterialTheme.typography.labelMedium, maxLines = 1)
          }

          Button(
            onClick = {
              val shareText = onBuildShareText()
              val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
              }
              context.startActivity(Intent.createChooser(intent, "Поделиться списком покупок"))
            },
            enabled = items.isNotEmpty(),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Поделиться", style = MaterialTheme.typography.labelMedium, maxLines = 1)
          }

          OutlinedButton(
            onClick = { showImportDialog = true },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Загрузить", style = MaterialTheme.typography.labelMedium, maxLines = 1)
          }
        }
      }
    }

    if (items.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(32.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Rounded.ShoppingCart,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
          )
          Spacer(Modifier.height(12.dp))
          Text(
            text = "Корзина пуста",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = "Добавляйте товары из поиска по нужным магазинам или загрузите общий список от партнёра.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        groupedByStore.forEach { (storeCode, storeItems) ->
          val first = storeItems.first()
          val assignee = storeAssignees[storeCode].orEmpty()

          item(key = "header_$storeCode") {
            StoreGroupCard(
              storeFormat = first.storeFormat,
              storeAddress = first.storeAddress,
              assignee = assignee,
              storeItems = storeItems,
              onAssignClick = { assigneeTargetStore = storeCode to first.storeAddress },
              onToggleBought = onToggleBought,
              onUpdateQuantity = onUpdateQuantity,
              onRemoveItem = onRemoveItem,
            )
          }
        }
      }
    }
  }

  if (showImportDialog) {
    ImportSharedListDialog(
      onDismiss = { showImportDialog = false },
      onImport = { raw, replace ->
        val res = onImportSharedList(raw, replace)
        if (res.isSuccess) showImportDialog = false
        res
      },
    )
  }

  if (showJoinRoomDialog) {
    JoinFamilyRoomDialog(
      onDismiss = { showJoinRoomDialog = false },
      onJoin = { code ->
        val res = onJoinFamilyRoom(code)
        if (res.isSuccess) showJoinRoomDialog = false
        res
      },
    )
  }

  assigneeTargetStore?.let { (storeCode, address) ->
    AssigneeDialog(
      storeAddress = address,
      currentAssignee = storeAssignees[storeCode].orEmpty(),
      onDismiss = { assigneeTargetStore = null },
      onSave = { name ->
        onSetStoreAssignee(storeCode, name)
        assigneeTargetStore = null
      },
    )
  }
}

@Composable
private fun StoreGroupCard(
  storeFormat: String,
  storeAddress: String,
  assignee: String,
  storeItems: List<CartItem>,
  onAssignClick: () -> Unit,
  onToggleBought: (String) -> Unit,
  onUpdateQuantity: (String, Int) -> Unit,
  onRemoveItem: (String) -> Unit,
) {
  val storeSum = storeItems.sumOf { it.priceKopecks * it.quantity }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = storeFormat,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = storeAddress,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Text(
          text = formatPriceRub(storeSum),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }

      Spacer(Modifier.height(6.dp))

      AssistChip(
        onClick = onAssignClick,
        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = {
          Text(
            text = if (assignee.isBlank()) "Кто идёт в этот магазин?" else "Идёт: $assignee",
            style = MaterialTheme.typography.labelMedium,
          )
        },
      )

      Spacer(Modifier.height(6.dp))
      HorizontalDivider()
      Spacer(Modifier.height(6.dp))

      storeItems.forEachIndexed { idx, item ->
        CartItemRow(
          item = item,
          onToggleBought = { onToggleBought(item.key) },
          onIncrement = { onUpdateQuantity(item.key, +1) },
          onDecrement = { onUpdateQuantity(item.key, -1) },
          onRemove = { onRemoveItem(item.key) },
        )
        if (idx < storeItems.lastIndex) {
          HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
        }
      }
    }
  }
}

@Composable
private fun CartItemRow(
  item: CartItem,
  onToggleBought: () -> Unit,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onRemove: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onToggleBought),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(
        checked = item.isBought,
        onCheckedChange = { onToggleBought() },
      )

      if (item.imageUrl != null) {
        AsyncImage(
          model = item.imageUrl,
          contentDescription = item.productName,
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFF5F5F5)),
          contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.width(8.dp))
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.productName,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          textDecoration = if (item.isBought) TextDecoration.LineThrough else TextDecoration.None,
          color = if (item.isBought) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${formatPriceRub(item.priceKopecks)} × ${item.quantity} = ${formatPriceRub(item.priceKopecks * item.quantity)}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
      }

      IconButton(onClick = onDecrement, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Rounded.Remove, contentDescription = "Уменьшить", modifier = Modifier.size(18.dp))
      }
      Text(
        text = "${item.quantity}",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
      IconButton(onClick = onIncrement, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Rounded.Add, contentDescription = "Увеличить", modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
        Icon(
          Icons.Rounded.Delete,
          contentDescription = "Удалить",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    if (item.isOutOfStock && !item.isBought) {
      Spacer(Modifier.height(4.dp))
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.Rounded.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "Товар закончился в этом магазине!",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun AssigneeDialog(
  storeAddress: String,
  currentAssignee: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var name by remember { mutableStateOf(currentAssignee) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Кто идёт в магазин?") },
    text = {
      Column {
        Text(text = storeAddress, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("Я", "Партнёр", "Друг").forEach { preset ->
            AssistChip(onClick = { name = preset }, label = { Text(preset) })
          }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          placeholder = { Text("Имя (или оставьте пустым)") },
        )
      }
    },
    confirmButton = {
      Button(onClick = { onSave(name) }) { Text("Сохранить") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Отмена") }
    },
  )
}

@Composable
private fun FamilyRoomCard(
  roomCode: String?,
  onCreateRoom: () -> Unit,
  onOpenJoinDialog: () -> Unit,
  onShareRoom: () -> Unit,
  onLeaveRoom: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp),
    shape = RoundedCornerShape(14.dp),
    color = if (roomCode != null) {
      Color(0xFFE8F5E9)
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    },
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      if (roomCode != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Семейный список (Live): $roomCode",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = Color(0xFF1B5E20),
            )
            Text(
              text = "Все изменения синхронизируются в реальном времени",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF2E7D32),
            )
          }
          Row {
            TextButton(onClick = onShareRoom) { Text("Пригласить") }
            TextButton(onClick = onLeaveRoom) { Text("Выйти") }
          }
        }
      } else {
        Text(
          text = "Семейный список (Firebase Live)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Создайте комнату или войдите по коду, чтобы собирать покупки вместе в реальном времени.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onCreateRoom,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          ) {
            Text("Создать комнату", style = MaterialTheme.typography.labelMedium)
          }
          OutlinedButton(
            onClick = onOpenJoinDialog,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          ) {
            Text("Войти по коду", style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }
  }
}

@Composable
private fun JoinFamilyRoomDialog(
  onDismiss: () -> Unit,
  onJoin: (String) -> Result<String>,
) {
  var code by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Войти в семейный список") },
    text = {
      Column {
        Text(
          text = "Введите код комнаты (например: FAM-4829) или вставьте ссылку-приглашение:",
          style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = code,
          onValueChange = {
            code = it
            error = null
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
          placeholder = { Text("FAM-1234") },
        )
        error?.let {
          Spacer(Modifier.height(4.dp))
          Text(
            text = it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onJoin(code).onFailure { err ->
            error = err.localizedMessage ?: "Неверный код"
          }
        },
      ) { Text("Войти") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Отмена") }
    },
  )
}

@Composable
private fun ImportSharedListDialog(
  onDismiss: () -> Unit,
  onImport: (String, Boolean) -> Result<Int>,
) {
  var text by remember { mutableStateOf("") }
  var replaceExisting by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Загрузить общий список") },
    text = {
      Column {
        Text(
          text = "Вставьте сообщение или ссылку magnitcart://list?d=... от другого человека:",
          style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = text,
          onValueChange = {
            text = it
            error = null
          },
          minLines = 3,
          maxLines = 5,
          modifier = Modifier.fillMaxWidth(),
          placeholder = { Text("Вставьте текст списка...") },
        )
        Spacer(Modifier.height(8.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.clickable { replaceExisting = !replaceExisting },
        ) {
          Checkbox(
            checked = replaceExisting,
            onCheckedChange = { replaceExisting = it },
          )
          Text("Заменить текущую корзину", style = MaterialTheme.typography.bodySmall)
        }
        error?.let {
          Text(
            text = it,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onImport(text, replaceExisting).onFailure { err ->
            error = err.localizedMessage ?: "Не удалось прочитать список"
          }
        },
      ) { Text("Загрузить") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Отмена") }
    },
  )
}
