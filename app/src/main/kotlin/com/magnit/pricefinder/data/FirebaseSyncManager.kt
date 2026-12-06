package com.magnit.pricefinder.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

class FirebaseSyncManager(
  private val onRemoteItemsChanged: (List<CartItem>) -> Unit,
  private val onRemoteAssigneesChanged: (Map<String, String>) -> Unit,
  private val onSyncError: (String) -> Unit,
) {
  private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
  private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

  private var roomListener: ListenerRegistration? = null
  private var itemsListener: ListenerRegistration? = null
  private var activeRoomCode: String? = null

  fun startListening(roomCode: String) {
    val cleanCode = normalizeRoomCode(roomCode)
    if (cleanCode.isBlank()) return
    if (activeRoomCode == cleanCode && itemsListener != null) return

    stopListening()
    activeRoomCode = cleanCode

    ensureAuthThen {
      val roomRef = db.collection("families").document(cleanCode)
      val uid = auth.currentUser?.uid
      val attachListeners = {
        roomListener = roomRef.addSnapshotListener { snapshot, error ->
          if (error != null) {
            onSyncError("Ошибка синхронизации комнаты: ${error.localizedMessage}")
            return@addSnapshotListener
          }
          val rawMap = snapshot?.get("assignees") as? Map<*, *>
          val assignees = rawMap
            ?.entries
            ?.mapNotNull { (k, v) ->
              val key = k as? String
              val value = v as? String
              if (!key.isNullOrBlank() && !value.isNullOrBlank()) key to value else null
            }
            ?.toMap()
            ?: emptyMap()
          onRemoteAssigneesChanged(assignees)
        }

        itemsListener = roomRef.collection("items").addSnapshotListener { snapshot, error ->
          if (error != null) {
            onSyncError("Ошибка загрузки списка: ${error.localizedMessage}")
            return@addSnapshotListener
          }
          val list = snapshot?.documents?.mapNotNull { doc ->
            val productId = doc.getString("productId") ?: return@mapNotNull null
            val productName = doc.getString("productName") ?: return@mapNotNull null
            val storeCode = doc.getString("storeCode") ?: return@mapNotNull null
            CartItem(
              productId = productId,
              productName = productName,
              imageUrl = doc.getString("imageUrl")?.takeIf { it.isNotBlank() },
              storeCode = storeCode,
              storeFormat = doc.getString("storeFormat") ?: "Магнит",
              storeAddress = doc.getString("storeAddress") ?: "",
              apiStoreType = doc.getString("apiStoreType") ?: "1",
              apiCatalogType = doc.getString("apiCatalogType") ?: "1",
              priceKopecks = doc.getLong("priceKopecks") ?: 0L,
              quantity = (doc.getLong("quantity") ?: 1L).toInt().coerceAtLeast(1),
              isBought = doc.getBoolean("isBought") ?: false,
              isOutOfStock = doc.getBoolean("isOutOfStock") ?: false,
              availableStock = doc.getLong("availableStock")?.toInt(),
            )
          } ?: emptyList()

          onRemoteItemsChanged(list.sortedBy { it.storeAddress + it.productName })
        }
      }

      if (uid != null) {
        roomRef.set(mapOf("members" to FieldValue.arrayUnion(uid)), SetOptions.merge())
          .addOnSuccessListener { attachListeners() }
          .addOnFailureListener { e -> onSyncError("Ошибка входа в комнату: ${e.localizedMessage}") }
      } else {
        attachListeners()
      }
    }
  }

  fun stopListening() {
    roomListener?.remove()
    itemsListener?.remove()
    roomListener = null
    itemsListener = null
    activeRoomCode = null
  }

  fun pushItem(roomCode: String, item: CartItem) {
    val cleanCode = normalizeRoomCode(roomCode)
    if (cleanCode.isBlank()) return
    ensureAuthThen {
      val data = hashMapOf<String, Any?>(
        "productId" to item.productId,
        "productName" to item.productName,
        "imageUrl" to (item.imageUrl ?: ""),
        "storeCode" to item.storeCode,
        "storeFormat" to item.storeFormat,
        "storeAddress" to item.storeAddress,
        "apiStoreType" to item.apiStoreType,
        "apiCatalogType" to item.apiCatalogType,
        "priceKopecks" to item.priceKopecks,
        "quantity" to item.quantity,
        "isBought" to item.isBought,
        "isOutOfStock" to item.isOutOfStock,
        "availableStock" to item.availableStock,
      )
      db.collection("families")
        .document(cleanCode)
        .collection("items")
        .document(item.key)
        .set(data, SetOptions.merge())
        .addOnFailureListener { e -> onSyncError("Ошибка записи: ${e.localizedMessage}") }
    }
  }

  fun deleteItem(roomCode: String, itemKey: String) {
    val cleanCode = normalizeRoomCode(roomCode)
    if (cleanCode.isBlank()) return
    ensureAuthThen {
      db.collection("families")
        .document(cleanCode)
        .collection("items")
        .document(itemKey)
        .delete()
        .addOnFailureListener { e -> onSyncError("Ошибка удаления: ${e.localizedMessage}") }
    }
  }

  fun pushAssignees(roomCode: String, assignees: Map<String, String>) {
    val cleanCode = normalizeRoomCode(roomCode)
    if (cleanCode.isBlank()) return
    ensureAuthThen {
      db.collection("families")
        .document(cleanCode)
        .set(mapOf("assignees" to assignees), SetOptions.merge())
        .addOnFailureListener { e -> onSyncError("Ошибка сохранения: ${e.localizedMessage}") }
    }
  }

  fun uploadLocalSnapshot(roomCode: String, items: List<CartItem>, assignees: Map<String, String>) {
    val cleanCode = normalizeRoomCode(roomCode)
    if (cleanCode.isBlank()) return
    ensureAuthThen {
      val roomRef = db.collection("families").document(cleanCode)
      val payload = mutableMapOf<String, Any>("assignees" to assignees)
      auth.currentUser?.uid?.let { uid ->
        payload["members"] = FieldValue.arrayUnion(uid)
      }
      roomRef.set(payload, SetOptions.merge())
        .addOnSuccessListener {
          items.forEach { item -> pushItem(cleanCode, item) }
        }
        .addOnFailureListener { e -> onSyncError("Ошибка загрузки комнаты: ${e.localizedMessage}") }
    }
  }

  private fun ensureAuthThen(action: () -> Unit) {
    if (auth.currentUser != null) {
      action()
      return
    }
    auth.signInAnonymously()
      .addOnSuccessListener { action() }
      .addOnFailureListener {
        // Fallback to direct Firestore access (works if Firestore rules are in Test Mode)
        action()
      }
  }

  companion object {
    fun normalizeRoomCode(code: String): String =
      code.trim().uppercase().replace(Regex("""[^A-Z0-9-]"""), "")

    fun generateRoomCode(): String {
      val digits = (1000..9999).random()
      return "FAM-$digits"
    }
  }
}
