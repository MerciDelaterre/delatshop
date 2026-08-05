package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.data.model.*

@Database(
    entities = [
        Boutique::class,
        Product::class,
        Inventory::class,
        User::class,
        StockMovement::class,
        Sale::class,
        SaleItem::class,
        RolePermission::class,
        Brand::class,
        Message::class
    ],
    version = 11,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun erpDao(): ERPDao
}
