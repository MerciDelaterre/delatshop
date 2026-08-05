package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ERPDao {
    // Boutiques
    @Query("SELECT * FROM boutiques ORDER BY id ASC")
    fun getAllBoutiquesFlow(): Flow<List<Boutique>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBoutique(boutique: Boutique): Long

    @Query("SELECT * FROM boutiques WHERE id = :id LIMIT 1")
    suspend fun getBoutiqueById(id: Long): Boutique?

    @Delete
    suspend fun deleteBoutique(boutique: Boutique)

    // Products
    @Query("SELECT * FROM products ORDER BY name ASC")
    fun getAllProductsFlow(): Flow<List<Product>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: Product)

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): Product?

    @Delete
    suspend fun deleteProduct(product: Product)

    // Inventories
    @Query("SELECT * FROM inventories")
    fun getAllInventoriesFlow(): Flow<List<Inventory>>

    @Query("SELECT * FROM inventories WHERE boutiqueId = :boutiqueId")
    fun getInventoryForBoutiqueFlow(boutiqueId: Long): Flow<List<Inventory>>

    @Query("SELECT * FROM inventories WHERE boutiqueId = :boutiqueId AND productBarcode = :productBarcode LIMIT 1")
    suspend fun getInventoryItem(boutiqueId: Long, productBarcode: String): Inventory?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInventory(inventory: Inventory)

    @Update
    suspend fun updateInventory(inventory: Inventory)

    @Query("DELETE FROM inventories WHERE boutiqueId = :boutiqueId AND productBarcode = :productBarcode")
    suspend fun deleteInventory(boutiqueId: Long, productBarcode: String)

    // Users
    @Query("SELECT * FROM users ORDER BY username ASC")
    fun getAllUsersFlow(): Flow<List<User>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: User): Long

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getUserByUsername(username: String): User?

    @Query("SELECT * FROM users WHERE phoneNumber = :phone LIMIT 1")
    suspend fun getUserByPhoneNumber(phone: String): User?

    @Delete
    suspend fun deleteUser(user: User)

    // Stock Movements
    @Query("SELECT * FROM stock_movements ORDER BY timestamp DESC")
    fun getAllStockMovementsFlow(): Flow<List<StockMovement>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovement): Long

    @Update
    suspend fun updateStockMovement(movement: StockMovement)

    @Query("SELECT * FROM stock_movements WHERE id = :id LIMIT 1")
    suspend fun getStockMovementById(id: Long): StockMovement?

    // Sales
    @Query("SELECT * FROM sales ORDER BY timestamp DESC")
    fun getAllSalesFlow(): Flow<List<Sale>>

    @Query("SELECT * FROM sales WHERE boutiqueId = :boutiqueId ORDER BY timestamp DESC")
    fun getSalesForBoutiqueFlow(boutiqueId: Long): Flow<List<Sale>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: Sale): Long

    @Query("SELECT * FROM sales WHERE id = :id LIMIT 1")
    suspend fun getSaleById(id: Long): Sale?

    // Sale Items
    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    fun getSaleItemsForSaleFlow(saleId: Long): Flow<List<SaleItem>>

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getSaleItemsForSale(saleId: Long): List<SaleItem>

    @Query("SELECT * FROM sale_items")
    fun getAllSaleItemsFlow(): Flow<List<SaleItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleItem>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItem(item: SaleItem): Long

    // Role Permissions
    @Query("SELECT * FROM role_permissions ORDER BY roleName ASC")
    fun getAllRolePermissionsFlow(): Flow<List<RolePermission>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRolePermission(permission: RolePermission)

    @Query("SELECT * FROM role_permissions WHERE roleName = :roleName LIMIT 1")
    suspend fun getRolePermissionByName(roleName: String): RolePermission?

    @Delete
    suspend fun deleteRolePermission(permission: RolePermission)

    // Brands
    @Query("SELECT * FROM brands ORDER BY name ASC")
    fun getAllBrandsFlow(): Flow<List<Brand>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBrand(brand: Brand)

    @Delete
    suspend fun deleteBrand(brand: Brand)

    // Messages
    @Query("SELECT * FROM messages ORDER BY timestamp ASC")
    fun getAllMessagesFlow(): Flow<List<Message>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: Message)

    @Delete
    suspend fun deleteMessage(message: Message)
}
