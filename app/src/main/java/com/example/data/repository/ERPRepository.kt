package com.example.data.repository

import com.example.data.local.ERPDao
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ERPRepository(private val erpDao: ERPDao) {

    // Reading lists reactively
    val allBoutiques: Flow<List<Boutique>> = erpDao.getAllBoutiquesFlow()
    val allProducts: Flow<List<Product>> = erpDao.getAllProductsFlow()
    val allInventories: Flow<List<Inventory>> = erpDao.getAllInventoriesFlow()
    val allUsers: Flow<List<User>> = erpDao.getAllUsersFlow()
    val allStockMovements: Flow<List<StockMovement>> = erpDao.getAllStockMovementsFlow()
    val allSales: Flow<List<Sale>> = erpDao.getAllSalesFlow()
    val allRolePermissions: Flow<List<RolePermission>> = erpDao.getAllRolePermissionsFlow()
    val allBrands: Flow<List<Brand>> = erpDao.getAllBrandsFlow()
    val allMessages: Flow<List<Message>> = erpDao.getAllMessagesFlow()

    fun getInventoryForBoutique(boutiqueId: Long): Flow<List<Inventory>> =
        erpDao.getInventoryForBoutiqueFlow(boutiqueId)

    fun getSalesForBoutique(boutiqueId: Long): Flow<List<Sale>> =
        erpDao.getSalesForBoutiqueFlow(boutiqueId)

    fun getSaleItemsForSale(saleId: Long): Flow<List<SaleItem>> =
        erpDao.getSaleItemsForSaleFlow(saleId)

    // Writers
    suspend fun saveBoutique(boutique: Boutique): Long {
        val id = erpDao.insertBoutique(boutique)
        val saved = if (boutique.id == 0L) boutique.copy(id = id) else boutique
        SyncManager.notifyUpdated("UPSERT_BOUTIQUE", saved.toJSONObject())
        return id
    }

    suspend fun saveProduct(product: Product) {
        erpDao.insertProduct(product)
        SyncManager.notifyUpdated("UPSERT_PRODUCT", product.toJSONObject())
    }

    suspend fun saveInventory(inventory: Inventory) {
        erpDao.insertInventory(inventory)
        SyncManager.notifyUpdated("UPSERT_INVENTORY", inventory.toJSONObject())
    }

    suspend fun saveUser(user: User): Long {
        val id = erpDao.insertUser(user)
        val saved = if (user.id == 0L) user.copy(id = id) else user
        SyncManager.notifyUpdated("UPSERT_USER", saved.toJSONObject())
        return id
    }

    suspend fun deleteBoutique(boutique: Boutique) {
        erpDao.deleteBoutique(boutique)
        // Handled locally
    }

    suspend fun deleteProduct(product: Product) {
        erpDao.deleteProduct(product)
        // Handled locally
    }

    suspend fun deleteUser(user: User) {
        erpDao.deleteUser(user)
        SyncManager.notifyUpdated("DELETE_USER", user.toJSONObject())
    }

    /**
     * Executes a Point-Of-Sale Cashier transaction:
     * - Saves the Sale master record
     * - Inserts all SaleItem lines
     * - Decrements each product stock count from the target Boutique's inventory record.
     */
    suspend fun executeSale(
        boutiqueId: Long,
        cashierId: Long,
        cashierName: String,
        cashierRole: String,
        clientName: String,
        cartItems: List<Pair<Product, Int>>, // Product and purchased quantity
        discountAmount: Double,
        paymentMode: String
    ): Long {
        if (cartItems.isEmpty()) return -1L

        // Get the boutique's configuration for taxes
        val boutique = erpDao.getBoutiqueById(boutiqueId)
        val taxRate = boutique?.taxRate ?: 20.0

        // Calculate Totals
        var subTotal = 0.0
        for ((product, qty) in cartItems) {
            subTotal += product.sellPrice * qty
        }
        val taxableAmount = maxOf(0.0, subTotal - discountAmount)
        val taxAmount = taxableAmount * (taxRate / 100.0)
        val totalAmount = taxableAmount + taxAmount

        val invoiceNo = "FACT-${System.currentTimeMillis() % 1000000}-${(10..99).random()}"

        // 1. Create and Insert the master Sale entity
        val sale = Sale(
            invoiceNumber = invoiceNo,
            boutiqueId = boutiqueId,
            cashierId = cashierId,
            cashierName = cashierName,
            cashierRole = cashierRole,
            clientName = clientName.ifBlank { "Client Comptant" },
            subTotal = subTotal,
            taxAmount = taxAmount,
            discountAmount = discountAmount,
            totalAmount = totalAmount,
            paymentMode = paymentMode,
            timestamp = System.currentTimeMillis()
        )
        val saleId = erpDao.insertSale(sale)
        val savedSale = sale.copy(id = saleId)
        SyncManager.notifyUpdated("UPSERT_SALE", savedSale.toJSONObject())

        // 2. Prep and insert SaleItems, and update inventory counts
        val saleItems = mutableListOf<SaleItem>()
        for ((product, qty) in cartItems) {
            val itemTotal = product.sellPrice * qty
            val item = SaleItem(
                saleId = saleId,
                productBarcode = product.barcode,
                productName = product.name,
                quantity = qty,
                unitPrice = product.sellPrice,
                discountAmount = 0.0,
                total = itemTotal
            )
            val itemId = erpDao.insertSaleItem(item)
            val savedItem = item.copy(id = itemId)
            SyncManager.notifyUpdated("UPSERT_SALE_ITEM", savedItem.toJSONObject())

            // Deduct stock pivot inventory
            val existingInventory = erpDao.getInventoryItem(boutiqueId, product.barcode)
            val updatedInventory = if (existingInventory != null) {
                val newQty = maxOf(0, existingInventory.quantity - qty)
                existingInventory.copy(quantity = newQty)
            } else {
                Inventory(
                    boutiqueId = boutiqueId,
                    productBarcode = product.barcode,
                    quantity = -qty,
                    alertThreshold = 10,
                    binLocation = "A-01"
                )
            }
            erpDao.insertInventory(updatedInventory)
            SyncManager.notifyUpdated("UPSERT_INVENTORY", updatedInventory.toJSONObject())
        }

        // 3. Create a system audit log for the inventory decrement
        for ((product, qty) in cartItems) {
            val movement = StockMovement(
                sourceBoutiqueId = boutiqueId,
                targetBoutiqueId = null,
                productBarcode = product.barcode,
                quantity = qty,
                type = "EXIT",
                status = "RECEIVED",
                notes = "Vente POS du Ticket #$invoiceNo",
                operatorName = cashierName,
                operatorRole = cashierRole
            )
            val movementId = erpDao.insertStockMovement(movement)
            val savedMov = movement.copy(id = movementId)
            SyncManager.notifyUpdated("UPSERT_MOVEMENT", savedMov.toJSONObject())
        }

        return saleId
    }

    /**
     * Records a direct stock entry (goods receipt / supply) or exit (waste / loss).
     */
    suspend fun adjustInventory(
        boutiqueId: Long,
        barcode: String,
        quantity: Int,
        isEntry: Boolean, // True for entry/receipt, False for exit/waste
        notes: String,
        operatorName: String,
        operatorRole: String
    ) {
        val existing = erpDao.getInventoryItem(boutiqueId, barcode)
        val currentQty = existing?.quantity ?: 0
        val changeValue = if (isEntry) quantity else -quantity
        val finalQty = maxOf(0, currentQty + changeValue)

        val updatedInventory = if (existing != null) {
            existing.copy(quantity = finalQty)
        } else {
            Inventory(
                boutiqueId = boutiqueId,
                productBarcode = barcode,
                quantity = finalQty,
                alertThreshold = 5,
                binLocation = "A-01"
            )
        }
        erpDao.insertInventory(updatedInventory)
        SyncManager.notifyUpdated("UPSERT_INVENTORY", updatedInventory.toJSONObject())

        // Save movement audit
        val movement = StockMovement(
            sourceBoutiqueId = if (isEntry) null else boutiqueId,
            targetBoutiqueId = if (isEntry) boutiqueId else null,
            productBarcode = barcode,
            quantity = quantity,
            type = if (isEntry) "ENTRY" else "EXIT",
            status = "RECEIVED",
            notes = notes,
            operatorName = operatorName,
            operatorRole = operatorRole
        )
        val movementId = erpDao.insertStockMovement(movement)
        SyncManager.notifyUpdated("UPSERT_MOVEMENT", movement.copy(id = movementId).toJSONObject())
    }

    /**
     * Workflow for creating an inter-boutique transfer request (Status: PENDING).
     */
    suspend fun createStockTransfer(
        sourceBoutiqueId: Long,
        targetBoutiqueId: Long,
        barcode: String,
        quantity: Int,
        notes: String,
        operatorName: String,
        operatorRole: String
    ): Long {
        if (sourceBoutiqueId == targetBoutiqueId) return -1L

        // Deduct from source inventory immediately as the stock is "shipped" or "transit bounded"
        val sourceInv = erpDao.getInventoryItem(sourceBoutiqueId, barcode)
        if (sourceInv != null) {
            val newQty = maxOf(0, sourceInv.quantity - quantity)
            val updatedInventory = sourceInv.copy(quantity = newQty)
            erpDao.updateInventory(updatedInventory)
            SyncManager.notifyUpdated("UPSERT_INVENTORY", updatedInventory.toJSONObject())
        }

        val movement = StockMovement(
            sourceBoutiqueId = sourceBoutiqueId,
            targetBoutiqueId = targetBoutiqueId,
            productBarcode = barcode,
            quantity = quantity,
            type = "TRANSFER",
            status = "PENDING",
            notes = notes,
            operatorName = operatorName,
            operatorRole = operatorRole
        )
        val movementId = erpDao.insertStockMovement(movement)
        SyncManager.notifyUpdated("UPSERT_MOVEMENT", movement.copy(id = movementId).toJSONObject())
        return movementId
    }

    /**
     * Completes/Receives a pending inter-boutique stock transfer.
     * Transitions state from PENDING to RECEIVED and adds stock to target boutique.
     */
    suspend fun confirmStockTransferReceipt(movementId: Long, operatorName: String, operatorRole: String) {
        val movement = erpDao.getStockMovementById(movementId) ?: return
        if (movement.type != "TRANSFER" || movement.status != "PENDING") return

        val targetBoutiqueId = movement.targetBoutiqueId ?: return
        val barcode = movement.productBarcode
        val quantity = movement.quantity

        // Add to target inventory
        val targetInv = erpDao.getInventoryItem(targetBoutiqueId, barcode)
        val updatedInventory = if (targetInv != null) {
            val newQty = targetInv.quantity + quantity
            targetInv.copy(quantity = newQty)
        } else {
            Inventory(
                boutiqueId = targetBoutiqueId,
                productBarcode = barcode,
                quantity = quantity,
                alertThreshold = 5,
                binLocation = "A-01"
            )
        }
        erpDao.insertInventory(updatedInventory)
        SyncManager.notifyUpdated("UPSERT_INVENTORY", updatedInventory.toJSONObject())

        // Update movement audit record
        val updatedMovement = movement.copy(
            status = "RECEIVED",
            operatorName = operatorName,
            operatorRole = operatorRole
        )
        erpDao.updateStockMovement(updatedMovement)
        SyncManager.notifyUpdated("UPSERT_MOVEMENT", updatedMovement.toJSONObject())
    }

    /**
     * Refuses/Cancels a pending stock transfer. Returns transit quantities back to the source boutique.
     */
    suspend fun cancelStockTransfer(movementId: Long, operatorName: String, operatorRole: String) {
        val movement = erpDao.getStockMovementById(movementId) ?: return
        if (movement.type != "TRANSFER" || movement.status != "PENDING") return

        val sourceBoutiqueId = movement.sourceBoutiqueId ?: return
        val barcode = movement.productBarcode
        val quantity = movement.quantity

        // Refund back to source boutique
        val sourceInv = erpDao.getInventoryItem(sourceBoutiqueId, barcode)
        if (sourceInv != null) {
            val updatedInventory = sourceInv.copy(quantity = sourceInv.quantity + quantity)
            erpDao.updateInventory(updatedInventory)
            SyncManager.notifyUpdated("UPSERT_INVENTORY", updatedInventory.toJSONObject())
        }

        val updatedMovement = movement.copy(
            status = "CANCELLED",
            operatorName = operatorName,
            operatorRole = operatorRole
        )
        erpDao.updateStockMovement(updatedMovement)
        SyncManager.notifyUpdated("UPSERT_MOVEMENT", updatedMovement.toJSONObject())
    }

    /**
     * Authenticate a user against password simulation
     */
    suspend fun login(username: String, pin: String): User? {
        val user = erpDao.getUserByUsername(username)
        if (user != null && user.passwordHash == pin) {
            return user
        }
        return null
    }

    suspend fun saveRolePermission(permission: RolePermission) {
        erpDao.insertRolePermission(permission)
        SyncManager.notifyUpdated("UPSERT_ROLE_PERMISSION", permission.toJSONObject())
    }

    suspend fun getRolePermissionByName(roleName: String): RolePermission? = erpDao.getRolePermissionByName(roleName)

    suspend fun deleteRolePermission(permission: RolePermission) {
        erpDao.deleteRolePermission(permission)
    }

    suspend fun saveBrand(brand: Brand) {
        erpDao.insertBrand(brand)
    }

    suspend fun deleteBrand(brand: Brand) {
        erpDao.deleteBrand(brand)
    }

    suspend fun saveMessage(message: Message) {
        erpDao.insertMessage(message)
        SyncManager.notifyUpdated("SEND_CHAT_MESSAGE", message.toJSONObject())
    }

    suspend fun deleteMessage(message: Message) {
        erpDao.deleteMessage(message)
        SyncManager.notifyUpdated("DELETE_CHAT_MESSAGE", message.toJSONObject())
    }
}
