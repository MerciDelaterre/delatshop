package com.example.data.model

import org.json.JSONObject

fun Boutique.toJSONObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("address", address)
    put("phone", phone)
    put("currency", currency)
    put("taxRate", taxRate)
}

fun JSONObject.toBoutique(): Boutique = Boutique(
    id = optLong("id", 0L),
    name = optString("name", ""),
    address = optString("address", ""),
    phone = optString("phone", ""),
    currency = optString("currency", "FCFA"),
    taxRate = optDouble("taxRate", 0.0)
)

fun Product.toJSONObject(): JSONObject = JSONObject().apply {
    put("barcode", barcode)
    put("name", name)
    put("description", description)
    put("category", category)
    put("purchasePrice", purchasePrice)
    put("sellPrice", sellPrice)
    put("imageUrl", imageUrl ?: JSONObject.NULL)
    put("brandName", brandName ?: JSONObject.NULL)
    put("tags", tags ?: JSONObject.NULL)
}

fun JSONObject.toProduct(): Product = Product(
    barcode = optString("barcode", ""),
    name = optString("name", ""),
    description = optString("description", ""),
    category = optString("category", ""),
    purchasePrice = optDouble("purchasePrice", 0.0),
    sellPrice = optDouble("sellPrice", 0.0),
    imageUrl = if (isNull("imageUrl")) null else optString("imageUrl"),
    brandName = if (isNull("brandName")) null else optString("brandName"),
    tags = if (isNull("tags")) null else optString("tags")
)

fun Inventory.toJSONObject(): JSONObject = JSONObject().apply {
    put("boutiqueId", boutiqueId)
    put("productBarcode", productBarcode)
    put("quantity", quantity)
    put("alertThreshold", alertThreshold)
    put("binLocation", binLocation)
}

fun JSONObject.toInventory(): Inventory = Inventory(
    boutiqueId = optLong("boutiqueId", 0L),
    productBarcode = optString("productBarcode", ""),
    quantity = optInt("quantity", 0),
    alertThreshold = optInt("alertThreshold", 0),
    binLocation = optString("binLocation", "A-01")
)

fun User.toJSONObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("username", username)
    put("passwordHash", passwordHash)
    put("role", role)
    put("assignedBoutiqueId", assignedBoutiqueId ?: -1L)
    put("phoneNumber", phoneNumber)
    put("isApproved", isApproved)
    put("photoUrl", photoUrl ?: JSONObject.NULL)
    put("email", email ?: JSONObject.NULL)
    put("bio", bio ?: JSONObject.NULL)
}

fun JSONObject.toUser(): User = User(
    id = optLong("id", 0L),
    username = optString("username", ""),
    passwordHash = optString("passwordHash", ""),
    role = optString("role", "CASHIER"),
    assignedBoutiqueId = if (optLong("assignedBoutiqueId", -1L) == -1L) null else optLong("assignedBoutiqueId"),
    phoneNumber = optString("phoneNumber", ""),
    isApproved = optBoolean("isApproved", true),
    photoUrl = if (isNull("photoUrl")) null else optString("photoUrl"),
    email = if (isNull("email")) null else optString("email"),
    bio = if (isNull("bio")) null else optString("bio")
)

fun Message.toJSONObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("senderId", senderId)
    put("senderName", senderName)
    put("receiverId", receiverId ?: -1L)
    put("text", text)
    put("timestamp", timestamp)
}

fun JSONObject.toMessage(): Message = Message(
    id = optLong("id", 0L),
    senderId = optLong("senderId", 0L),
    senderName = optString("senderName", ""),
    receiverId = if (optLong("receiverId", -1L) == -1L) null else optLong("receiverId"),
    text = optString("text", ""),
    timestamp = optLong("timestamp", System.currentTimeMillis())
)

fun StockMovement.toJSONObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("sourceBoutiqueId", sourceBoutiqueId ?: -1L)
    put("targetBoutiqueId", targetBoutiqueId ?: -1L)
    put("productBarcode", productBarcode)
    put("quantity", quantity)
    put("type", type)
    put("status", status)
    put("timestamp", timestamp)
    put("notes", notes)
    put("operatorName", operatorName)
    put("operatorRole", operatorRole)
}

fun JSONObject.toStockMovement(): StockMovement = StockMovement(
    id = optLong("id", 0L),
    sourceBoutiqueId = if (optLong("sourceBoutiqueId", -1L) == -1L) null else optLong("sourceBoutiqueId"),
    targetBoutiqueId = if (optLong("targetBoutiqueId", -1L) == -1L) null else optLong("targetBoutiqueId"),
    productBarcode = optString("productBarcode", ""),
    quantity = optInt("quantity", 0),
    type = optString("type", "ENTRY"),
    status = optString("status", "RECEIVED"),
    timestamp = optLong("timestamp", System.currentTimeMillis()),
    notes = optString("notes", ""),
    operatorName = optString("operatorName", ""),
    operatorRole = optString("operatorRole", "")
)

fun Sale.toJSONObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("invoiceNumber", invoiceNumber)
    put("boutiqueId", boutiqueId)
    put("cashierId", cashierId)
    put("cashierName", cashierName)
    put("cashierRole", cashierRole)
    put("clientName", clientName)
    put("subTotal", subTotal)
    put("taxAmount", taxAmount)
    put("discountAmount", discountAmount)
    put("totalAmount", totalAmount)
    put("paymentMode", paymentMode)
    put("timestamp", timestamp)
}

fun JSONObject.toSale(): Sale = Sale(
    id = optLong("id", 0L),
    invoiceNumber = optString("invoiceNumber", ""),
    boutiqueId = optLong("boutiqueId", 0L),
    cashierId = optLong("cashierId", 0L),
    cashierName = optString("cashierName", ""),
    cashierRole = optString("cashierRole", ""),
    clientName = optString("clientName", "Client Comptant"),
    subTotal = optDouble("subTotal", 0.0),
    taxAmount = optDouble("taxAmount", 0.0),
    discountAmount = optDouble("discountAmount", 0.0),
    totalAmount = optDouble("totalAmount", 0.0),
    paymentMode = optString("paymentMode", "CASH"),
    timestamp = optLong("timestamp", System.currentTimeMillis())
)

fun SaleItem.toJSONObject(): JSONObject = JSONObject().apply {
    put("id", id)
    put("saleId", saleId)
    put("productBarcode", productBarcode)
    put("productName", productName)
    put("quantity", quantity)
    put("unitPrice", unitPrice)
    put("discountAmount", discountAmount)
    put("total", total)
}

fun JSONObject.toSaleItem(): SaleItem = SaleItem(
    id = optLong("id", 0L),
    saleId = optLong("saleId", 0L),
    productBarcode = optString("productBarcode", ""),
    productName = optString("productName", ""),
    quantity = optInt("quantity", 0),
    unitPrice = optDouble("unitPrice", 0.0),
    discountAmount = optDouble("discountAmount", 0.0),
    total = optDouble("total", 0.0)
)

fun RolePermission.toJSONObject(): JSONObject = JSONObject().apply {
    put("roleName", roleName)
    put("canViewDashboard", canViewDashboard)
    put("canViewStocks", canViewStocks)
    put("canAccessPos", canAccessPos)
    put("canViewReports", canViewReports)
    put("canManageUsers", canManageUsers)
}

fun JSONObject.toRolePermission(): RolePermission = RolePermission(
    roleName = optString("roleName", ""),
    canViewDashboard = optBoolean("canViewDashboard", true),
    canViewStocks = optBoolean("canViewStocks", true),
    canAccessPos = optBoolean("canAccessPos", false),
    canViewReports = optBoolean("canViewReports", false),
    canManageUsers = optBoolean("canManageUsers", false)
)
