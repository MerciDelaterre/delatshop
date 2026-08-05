package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.ERPDao
import com.example.data.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList

object SyncManager {
    private const val TAG = "SyncManager"
    const val SYNC_PORT = 9090

    // Server-side state
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val clientHandlers = CopyOnWriteArrayList<ClientHandler>()
    
    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _connectedClientsCount = MutableStateFlow(0)
    val connectedClientsCount: StateFlow<Int> = _connectedClientsCount.asStateFlow()

    // Client-side state
    private var clientSocket: Socket? = null
    private var clientJob: Job? = null
    private var clientWriter: PrintWriter? = null

    private val _isClientConnected = MutableStateFlow(false)
    val isClientConnected: StateFlow<Boolean> = _isClientConnected.asStateFlow()

    private val _activeServerIp = MutableStateFlow<String?>(null)
    val activeServerIp: StateFlow<String?> = _activeServerIp.asStateFlow()

    private val _syncStatusText = MutableStateFlow("")
    val syncStatusText: StateFlow<String> = _syncStatusText.asStateFlow()

    fun getLocalIpAddress(): String {
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (networkInterface in interfaces) {
                val addresses = Collections.list(networkInterface.inetAddresses)
                for (address in addresses) {
                    if (!address.isLoopbackAddress) {
                        val sAddr = address.hostAddress
                        val isIPv4 = sAddr.indexOf(':') < 0
                        if (isIPv4) {
                            return sAddr
                        }
                    }
                }
            }
        } catch (ex: Exception) {
            Log.e(TAG, "Error getting IP", ex)
        }
        return "127.0.0.1"
    }

    // --- SERVER OPERATIONS ---
    fun startServer(database: AppDatabase, erpDao: ERPDao, scope: CoroutineScope) {
        if (_isServerRunning.value) return
        stopClient() // Ensure we don't act as both server and client at the same time
        
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                serverSocket = ServerSocket(SYNC_PORT).apply {
                    reuseAddress = true
                }
                _isServerRunning.value = true
                _syncStatusText.value = "Serveur démarré sur l'IP : ${getLocalIpAddress()}"
                Log.d(TAG, "Sync server started on port $SYNC_PORT")

                while (isActive) {
                    val socket = serverSocket?.accept() ?: break
                    Log.d(TAG, "Client connected: ${socket.inetAddress.hostAddress}")
                    
                    val handler = ClientHandler(socket, database, erpDao, scope)
                    clientHandlers.add(handler)
                    _connectedClientsCount.value = clientHandlers.size
                    handler.start()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Server exception", e)
                _syncStatusText.value = "Erreur serveur : ${e.localizedMessage}"
            } finally {
                _isServerRunning.value = false
                _connectedClientsCount.value = 0
            }
        }
    }

    fun stopServer() {
        serverJob?.cancel()
        serverJob = null
        try {
            serverSocket?.close()
        } catch (e: Exception) {}
        serverSocket = null

        clientHandlers.forEach { it.close() }
        clientHandlers.clear()
        
        _isServerRunning.value = false
        _connectedClientsCount.value = 0
        _syncStatusText.value = "Serveur arrêté"
    }

    // Broadcast update from Server to all other devices
    fun broadcastToClients(action: String, data: JSONObject, excludeSenderId: String? = null) {
        if (!_isServerRunning.value) return
        val payload = JSONObject().apply {
            put("action", action)
            put("data", data)
        }.toString()

        clientHandlers.forEach { handler ->
            if (excludeSenderId == null || handler.handlerId != excludeSenderId) {
                handler.send(payload)
            }
        }
    }

    fun notifyUpdated(action: String, data: JSONObject) {
        if (_isServerRunning.value) {
            broadcastToClients(action, data)
        } else if (_isClientConnected.value) {
            sendUpdateToServer(action, data)
        }
        
        // Central Firebase synchronization
        FirebaseSyncManager.notifyLocalUpdate(action, data)
    }

    // --- CLIENT OPERATIONS ---
    fun connectToServer(
        ip: String,
        database: AppDatabase,
        erpDao: ERPDao,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (_isClientConnected.value) return
        stopServer() // Ensure we don't act as both server and client

        _syncStatusText.value = "Connexion à $ip..."
        clientJob = scope.launch(Dispatchers.IO) {
            try {
                val socket = Socket(ip, SYNC_PORT)
                clientSocket = socket
                clientWriter = PrintWriter(socket.getOutputStream(), true)
                _isClientConnected.value = true
                _activeServerIp.value = ip
                _syncStatusText.value = "Connecté au serveur $ip !"
                
                // Trigger success callback on Main thread
                withContext(Dispatchers.Main) { onSuccess() }

                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    handleClientReceivedPayload(line, database, erpDao, scope)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Client connection error", e)
                withContext(Dispatchers.Main) { 
                    onError(e.localizedMessage ?: "Échec de connexion") 
                }
                _syncStatusText.value = "Déconnecté : ${e.localizedMessage}"
            } finally {
                _isClientConnected.value = false
                _activeServerIp.value = null
                clientWriter = null
                try {
                    clientSocket?.close()
                } catch (e: Exception) {}
                clientSocket = null
            }
        }
    }

    fun stopClient() {
        clientJob?.cancel()
        clientJob = null
        try {
            clientSocket?.close()
        } catch (e: Exception) {}
        clientSocket = null
        clientWriter = null
        _isClientConnected.value = false
        _activeServerIp.value = null
        _syncStatusText.value = "Déconnecté"
    }

    // Client sends update back to Server
    fun sendUpdateToServer(action: String, data: JSONObject) {
        if (!_isClientConnected.value) return
        val payload = JSONObject().apply {
            put("action", action)
            put("data", data)
        }.toString()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                clientWriter?.println(payload)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send update to server", e)
            }
        }
    }

    // --- DATA HANDLING PROCESSORS ---
    private fun handleClientReceivedPayload(
        payloadStr: String,
        database: AppDatabase,
        erpDao: ERPDao,
        scope: CoroutineScope
    ) {
        try {
            val json = JSONObject(payloadStr)
            val action = json.optString("action")
            
            if (action == "FULL_SYNC") {
                val data = json.getJSONObject("data")
                scope.launch {
                    applyFullSyncPayload(data, database, erpDao)
                }
            } else {
                val data = json.getJSONObject("data")
                scope.launch {
                    applySingleUpsertPayload(action, data, erpDao)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling client packet", e)
        }
    }

    private suspend fun applyFullSyncPayload(data: JSONObject, database: AppDatabase, erpDao: ERPDao) {
        try {
            database.runInTransaction {
                // Clear and sync everything in Room
                val boutiquesJson = data.optJSONArray("boutiques") ?: JSONArray()
                for (i in 0 until boutiquesJson.length()) {
                    val entity = boutiquesJson.getJSONObject(i).toBoutique()
                    runBlocking { erpDao.insertBoutique(entity) }
                }

                val productsJson = data.optJSONArray("products") ?: JSONArray()
                for (i in 0 until productsJson.length()) {
                    val entity = productsJson.getJSONObject(i).toProduct()
                    runBlocking { erpDao.insertProduct(entity) }
                }

                val inventoriesJson = data.optJSONArray("inventories") ?: JSONArray()
                for (i in 0 until inventoriesJson.length()) {
                    val entity = inventoriesJson.getJSONObject(i).toInventory()
                    runBlocking { erpDao.insertInventory(entity) }
                }

                val usersJson = data.optJSONArray("users") ?: JSONArray()
                for (i in 0 until usersJson.length()) {
                    val entity = usersJson.getJSONObject(i).toUser()
                    runBlocking { erpDao.insertUser(entity) }
                }

                val salesJson = data.optJSONArray("sales") ?: JSONArray()
                for (i in 0 until salesJson.length()) {
                    val entity = salesJson.getJSONObject(i).toSale()
                    runBlocking { erpDao.insertSale(entity) }
                }

                val saleItemsJson = data.optJSONArray("saleItems") ?: JSONArray()
                for (i in 0 until saleItemsJson.length()) {
                    val entity = saleItemsJson.getJSONObject(i).toSaleItem()
                    runBlocking { erpDao.insertSaleItem(entity) }
                }

                val movementsJson = data.optJSONArray("movements") ?: JSONArray()
                for (i in 0 until movementsJson.length()) {
                    val entity = movementsJson.getJSONObject(i).toStockMovement()
                    runBlocking { erpDao.insertStockMovement(entity) }
                }

                val rolePermsJson = data.optJSONArray("rolePermissions") ?: JSONArray()
                for (i in 0 until rolePermsJson.length()) {
                    val entity = rolePermsJson.getJSONObject(i).toRolePermission()
                    runBlocking { erpDao.insertRolePermission(entity) }
                }

                val messagesJson = data.optJSONArray("messages") ?: JSONArray()
                for (i in 0 until messagesJson.length()) {
                    val entity = messagesJson.getJSONObject(i).toMessage()
                    runBlocking { erpDao.insertMessage(entity) }
                }
            }
            _syncStatusText.value = "Synchronisation initiale réussie !"
        } catch (e: Exception) {
            Log.e(TAG, "Sync database failed", e)
        }
    }

    private suspend fun applySingleUpsertPayload(action: String, data: JSONObject, erpDao: ERPDao) {
        try {
            when (action) {
                "UPSERT_PRODUCT" -> erpDao.insertProduct(data.toProduct())
                "UPSERT_BOUTIQUE" -> erpDao.insertBoutique(data.toBoutique())
                "UPSERT_INVENTORY" -> erpDao.insertInventory(data.toInventory())
                "UPSERT_USER" -> erpDao.insertUser(data.toUser())
                "DELETE_USER" -> {
                    val user = erpDao.getUserByPhoneNumber(data.optString("phoneNumber"))
                    if (user != null) erpDao.deleteUser(user)
                }
                "UPSERT_MOVEMENT" -> erpDao.insertStockMovement(data.toStockMovement())
                "UPSERT_SALE" -> erpDao.insertSale(data.toSale())
                "UPSERT_SALE_ITEM" -> erpDao.insertSaleItem(data.toSaleItem())
                "SEND_CHAT_MESSAGE" -> erpDao.insertMessage(data.toMessage())
                "DELETE_CHAT_MESSAGE" -> erpDao.deleteMessage(data.toMessage())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error performing single sync update: $action", e)
        }
    }

    // --- SERVER-SIDE CLIENT HANDLER ---
    private class ClientHandler(
        private val socket: Socket,
        private val database: AppDatabase,
        private val erpDao: ERPDao,
        private val scope: CoroutineScope
    ) {
        val handlerId = java.util.UUID.randomUUID().toString()
        private var writer: PrintWriter? = null
        private var handlerJob: Job? = null

        fun start() {
            handlerJob = scope.launch(Dispatchers.IO) {
                try {
                    writer = PrintWriter(socket.getOutputStream(), true)
                    
                    // 1. Immediately send full local state dump to newly connected client
                    sendInitialFullDump()

                    // 2. Continuous reading of client packets
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        handleClientInput(line)
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "Client handler disconnected: ${e.localizedMessage}")
                } finally {
                    close()
                }
            }
        }

        private suspend fun sendInitialFullDump() {
            try {
                val fullPayload = JSONObject().apply {
                    put("action", "FULL_SYNC")
                    val data = JSONObject().apply {
                        // 1. Boutiques
                        val boutiques = erpDao.getAllBoutiquesFlow().firstOrNull() ?: emptyList()
                        put("boutiques", JSONArray().apply { boutiques.forEach { put(it.toJSONObject()) } })

                        // 2. Products
                        val products = erpDao.getAllProductsFlow().firstOrNull() ?: emptyList()
                        put("products", JSONArray().apply { products.forEach { put(it.toJSONObject()) } })

                        // 3. Inventories
                        val inventories = erpDao.getAllInventoriesFlow().firstOrNull() ?: emptyList()
                        put("inventories", JSONArray().apply { inventories.forEach { put(it.toJSONObject()) } })

                        // 4. Users
                        val users = erpDao.getAllUsersFlow().firstOrNull() ?: emptyList()
                        put("users", JSONArray().apply { users.forEach { put(it.toJSONObject()) } })

                        // 5. Sales
                        val sales = erpDao.getAllSalesFlow().firstOrNull() ?: emptyList()
                        put("sales", JSONArray().apply { sales.forEach { put(it.toJSONObject()) } })

                        // 6. Sale Items
                        val saleItems = erpDao.getAllSaleItemsFlow().firstOrNull() ?: emptyList()
                        put("saleItems", JSONArray().apply { saleItems.forEach { put(it.toJSONObject()) } })

                        // 7. Movements
                        val movements = erpDao.getAllStockMovementsFlow().firstOrNull() ?: emptyList()
                        put("movements", JSONArray().apply { movements.forEach { put(it.toJSONObject()) } })

                        // 8. Permissions
                        val perms = erpDao.getAllRolePermissionsFlow().firstOrNull() ?: emptyList()
                        put("rolePermissions", JSONArray().apply { perms.forEach { put(it.toJSONObject()) } })

                        // 9. Messages
                        val msgs = erpDao.getAllMessagesFlow().firstOrNull() ?: emptyList()
                        put("messages", JSONArray().apply { msgs.forEach { put(it.toJSONObject()) } })
                    }
                    put("data", data)
                }.toString()

                send(fullPayload)
            } catch (e: Exception) {
                Log.e(TAG, "Error compiling full sync dump", e)
            }
        }

        private fun handleClientInput(lineStr: String) {
            try {
                val json = JSONObject(lineStr)
                val action = json.optString("action")
                val data = json.getJSONObject("data")

                // 1. Apply to the Master Server's Room database
                scope.launch {
                    applySingleUpsertPayload(action, data, erpDao)
                }

                // 2. Broadcast to all other connected client devices
                broadcastToClients(action, data, excludeSenderId = handlerId)
            } catch (e: Exception) {
                Log.e(TAG, "Server handler parse error", e)
            }
        }

        fun send(payload: String) {
            scope.launch(Dispatchers.IO) {
                try {
                    writer?.println(payload)
                } catch (e: Exception) {
                    Log.e(TAG, "Error writing to client socket", e)
                }
            }
        }

        fun close() {
            handlerJob?.cancel()
            try {
                socket.close()
            } catch (e: Exception) {}
            clientHandlers.remove(this)
            _connectedClientsCount.value = clientHandlers.size
        }
    }
}
