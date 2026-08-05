package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "boutiques")
data class Boutique(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val address: String,
    val phone: String,
    val currency: String = "€",
    val taxRate: Double = 20.0
)

@Entity(tableName = "products")
data class Product(
    @PrimaryKey val barcode: String, // SKU unique SKU code
    val name: String,
    val description: String,
    val category: String,
    val purchasePrice: Double,
    val sellPrice: Double,
    val imageUrl: String? = null,
    val brandName: String? = null,
    val tags: String? = null
)

@Entity(tableName = "brands")
data class Brand(
    @PrimaryKey val name: String,
    val logoUrl: String? = null,
    val categoryName: String = "Général"
)

@Entity(tableName = "inventories", primaryKeys = ["boutiqueId", "productBarcode"])
data class Inventory(
    val boutiqueId: Long,
    val productBarcode: String,
    val quantity: Int,
    val alertThreshold: Int,
    val binLocation: String = "A-01"
)

@Entity(tableName = "users")
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val passwordHash: String, // Simulates real PIN/Passcode auth
    val role: String, // "SUPER_ADMIN", "MANAGER", "CASHIER"
    val assignedBoutiqueId: Long? = null, // Null for Super Admin, specific ID otherwise
    val phoneNumber: String = "", // Added phone number for mobile connection
    val isApproved: Boolean = true,
    val photoUrl: String? = null,
    val email: String? = null,
    val bio: String? = null
)

@Entity(tableName = "messages")
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val senderId: Long,
    val senderName: String,
    val receiverId: Long?, // Null represents public announcement channel, otherwise private chat to a user ID
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "stock_movements")
data class StockMovement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceBoutiqueId: Long?,
    val targetBoutiqueId: Long?,
    val productBarcode: String,
    val quantity: Int,
    val type: String, // "ENTRY", "EXIT", "TRANSFER"
    val status: String, // "PENDING", "SHIPPED", "RECEIVED"
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = "",
    val operatorName: String = "",
    val operatorRole: String = ""
)

@Entity(tableName = "sales")
data class Sale(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNumber: String,
    val boutiqueId: Long,
    val cashierId: Long,
    val cashierName: String,
    val cashierRole: String = "",
    val clientName: String = "Client Comptant",
    val subTotal: Double,
    val taxAmount: Double,
    val discountAmount: Double = 0.0,
    val totalAmount: Double,
    val paymentMode: String = "CASH", // "CASH", "MOBILE_MONEY", "CARD", "DEBT"
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "sale_items")
data class SaleItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val productBarcode: String,
    val productName: String,
    val quantity: Int,
    val unitPrice: Double,
    val discountAmount: Double = 0.0,
    val total: Double
)

@Entity(tableName = "role_permissions")
data class RolePermission(
    @PrimaryKey val roleName: String,
    val canViewDashboard: Boolean = true,
    val canViewStocks: Boolean = true,
    val canAccessPos: Boolean = false,
    val canViewReports: Boolean = false,
    val canManageUsers: Boolean = false
)

