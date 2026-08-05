package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.ERPDao
import com.example.data.model.*
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

object FirebaseSyncManager {
    private const val TAG = "FirebaseSyncManager"

    private val _isFirebaseEnabled = MutableStateFlow(false)
    val isFirebaseEnabled: StateFlow<Boolean> = _isFirebaseEnabled.asStateFlow()

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _syncStatus = MutableStateFlow("Non configuré. Utilisez le mode Wi-Fi ou connectez Firebase.")
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private var firebaseApp: FirebaseApp? = null
    private var firestore: FirebaseFirestore? = null
    private var auth: FirebaseAuth? = null

    private val activeListeners = CopyOnWriteArrayList<ListenerRegistration>()
    private var syncScope: CoroutineScope? = null
    private var localDatabase: AppDatabase? = null
    private var localDao: ERPDao? = null

    // For keeping track of local changes we just uploaded to avoid redundant Room writes
    private var lastUploadedDocId = ""

    fun isConfigured(context: Context): Boolean {
        val sharedPrefs = context.getSharedPreferences("firebase_sync_prefs", Context.MODE_PRIVATE)
        val apiKey = sharedPrefs.getString("api_key", "").orEmpty()
        val projectId = sharedPrefs.getString("project_id", "").orEmpty()
        val appId = sharedPrefs.getString("app_id", "").orEmpty()
        
        // Also check if .env has keys
        val envApiKey = com.example.BuildConfig.GEMINI_API_KEY // Example, check if we have separate ones
        return apiKey.isNotEmpty() && projectId.isNotEmpty() && appId.isNotEmpty()
    }

    fun loadSavedConfig(context: Context): Map<String, String> {
        val sharedPrefs = context.getSharedPreferences("firebase_sync_prefs", Context.MODE_PRIVATE)
        return mapOf(
            "api_key" to sharedPrefs.getString("api_key", "").orEmpty(),
            "project_id" to sharedPrefs.getString("project_id", "").orEmpty(),
            "app_id" to sharedPrefs.getString("app_id", "").orEmpty(),
            "database_url" to sharedPrefs.getString("database_url", "").orEmpty()
        )
    }

    fun saveConfig(context: Context, apiKey: String, projectId: String, appId: String, dbUrl: String) {
        val sharedPrefs = context.getSharedPreferences("firebase_sync_prefs", Context.MODE_PRIVATE)
        sharedPrefs.edit()
            .putString("api_key", apiKey.trim())
            .putString("project_id", projectId.trim())
            .putString("app_id", appId.trim())
            .putString("database_url", dbUrl.trim())
            .putBoolean("enabled", true)
            .apply()
        _isFirebaseEnabled.value = true
    }

    fun disableFirebase(context: Context) {
        val sharedPrefs = context.getSharedPreferences("firebase_sync_prefs", Context.MODE_PRIVATE)
        sharedPrefs.edit().putBoolean("enabled", false).apply()
        _isFirebaseEnabled.value = false
        stopSync()
        _isInitialized.value = false
        _syncStatus.value = "Firebase désactivé."
    }

    /**
     * Initializes Firebase App programmatically based on stored settings.
     */
    fun startFirebase(context: Context, database: AppDatabase, erpDao: ERPDao, scope: CoroutineScope): Boolean {
        val sharedPrefs = context.getSharedPreferences("firebase_sync_prefs", Context.MODE_PRIVATE)
        val isEnabled = sharedPrefs.getBoolean("enabled", false)
        if (!isEnabled) {
            _isFirebaseEnabled.value = false
            return false
        }

        val apiKey = sharedPrefs.getString("api_key", "").orEmpty()
        val projectId = sharedPrefs.getString("project_id", "").orEmpty()
        val appId = sharedPrefs.getString("app_id", "").orEmpty()
        val dbUrl = sharedPrefs.getString("database_url", "").orEmpty()

        if (apiKey.isEmpty() || projectId.isEmpty() || appId.isEmpty()) {
            _syncStatus.value = "Paramètres Firebase incomplets."
            return false
        }

        localDatabase = database
        localDao = erpDao
        syncScope = scope
        _isFirebaseEnabled.value = true

        try {
            // Check if already initialized
            val existingApp = FirebaseApp.getApps(context).firstOrNull { it.name == "[DEFAULT]" }
            firebaseApp = if (existingApp != null) {
                existingApp
            } else {
                val options = FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setProjectId(projectId)
                    .setApplicationId(appId).apply {
                        if (dbUrl.isNotEmpty()) {
                            setDatabaseUrl(dbUrl)
                        }
                    }
                    .build()
                FirebaseApp.initializeApp(context, options)
            }

            firestore = FirebaseFirestore.getInstance()
            auth = FirebaseAuth.getInstance()
            
            // Enable offline persistence settings
            firestore?.firestoreSettings = com.google.firebase.firestore.FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .build()

            _isInitialized.value = true
            _syncStatus.value = "Firebase initialisé avec succès 🚀"
            Log.d(TAG, "Firebase initialized successfully.")

            // Start Listening for centralized cloud updates in real-time
            startDbSync()
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing programmatic Firebase", e)
            _syncStatus.value = "Erreur configuration Firebase : ${e.localizedMessage}"
            _isInitialized.value = false
            return false
        }
    }

    // --- REALTIME SYNC ENGINE ---
    private fun startDbSync() {
        val fs = firestore ?: return
        val dao = localDao ?: return
        val scope = syncScope ?: return

        stopSync() // Ensure we don't duplicate listeners
        _syncStatus.value = "Synchronisation en temps réel active 🔄"

        // 1. Boutique listener
        val boutiqueListener = fs.collection("boutiques").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Boutique sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val boutique = json.toBoutique()
                            if (doc.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                dao.deleteBoutique(boutique)
                            } else {
                                dao.insertBoutique(boutique)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Boutique deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(boutiqueListener)

        // 2. Product listener
        val productListener = fs.collection("products").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Product sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val product = json.toProduct()
                            if (doc.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                dao.deleteProduct(product)
                            } else {
                                dao.insertProduct(product)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Product deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(productListener)

        // 3. Inventory listener
        val inventoryListener = fs.collection("inventories").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Inventory sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val inventory = json.toInventory()
                            if (doc.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                // Handled via replacement
                            } else {
                                dao.insertInventory(inventory)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Inventory deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(inventoryListener)

        // 4. Users listener
        val userListener = fs.collection("users").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "User sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val user = json.toUser()
                            if (doc.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                dao.deleteUser(user)
                            } else {
                                dao.insertUser(user)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "User deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(userListener)

        // 5. Sales listener
        val salesListener = fs.collection("sales").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Sales sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val sale = json.toSale()
                            dao.insertSale(sale)
                        } catch (e: Exception) {
                            Log.e(TAG, "Sale deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(salesListener)

        // 6. Sale Items listener
        val itemListener = fs.collection("sale_items").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Sale Item sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val saleItem = json.toSaleItem()
                            dao.insertSaleItem(saleItem)
                        } catch (e: Exception) {
                            Log.e(TAG, "SaleItem deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(itemListener)

        // 7. Stock movements listener
        val movementListener = fs.collection("stock_movements").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Movement sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val movement = json.toStockMovement()
                            dao.insertStockMovement(movement)
                        } catch (e: Exception) {
                            Log.e(TAG, "StockMovement deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(movementListener)

        // 8. Role permissions listener
        val roleListener = fs.collection("role_permissions").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Role sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val perm = json.toRolePermission()
                            if (doc.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                dao.deleteRolePermission(perm)
                            } else {
                                dao.insertRolePermission(perm)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Role permissions deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(roleListener)

        // 9. Chat messages listener
        val chatListener = fs.collection("messages").addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e(TAG, "Chat sync error", error)
                return@addSnapshotListener
            }
            if (snapshots != null) {
                scope.launch(Dispatchers.IO) {
                    for (doc in snapshots.documentChanges) {
                        val docId = doc.document.id
                        if (docId == lastUploadedDocId) continue
                        try {
                            val data = doc.document.data
                            val json = data.toJSONObject()
                            val msg = json.toMessage()
                            if (doc.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                dao.deleteMessage(msg)
                            } else {
                                dao.insertMessage(msg)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Message deserialization failed", e)
                        }
                    }
                }
            }
        }
        activeListeners.add(chatListener)
    }

    fun stopSync() {
        activeListeners.forEach { it.remove() }
        activeListeners.clear()
    }

    /**
     * Called by SyncManager.notifyUpdated whenever a local change is written in local repository,
     * so that we propagate changes to the centralised Cloud Firestore database.
     */
    fun notifyLocalUpdate(action: String, data: JSONObject) {
        val fs = firestore ?: return
        val scope = syncScope ?: return

        scope.launch(Dispatchers.IO) {
            try {
                val map = data.toMap()
                when (action) {
                    "UPSERT_BOUTIQUE" -> {
                        val id = data.optLong("id").toString()
                        lastUploadedDocId = id
                        fs.collection("boutiques").document(id).set(map)
                    }
                    "UPSERT_PRODUCT" -> {
                        val barcode = data.optString("barcode")
                        lastUploadedDocId = barcode
                        fs.collection("products").document(barcode).set(map)
                    }
                    "UPSERT_INVENTORY" -> {
                        val bId = data.optLong("boutiqueId")
                        val barcode = data.optString("productBarcode")
                        val key = "${bId}_${barcode}"
                        lastUploadedDocId = key
                        fs.collection("inventories").document(key).set(map)
                    }
                    "UPSERT_USER" -> {
                        val id = data.optLong("id").toString()
                        lastUploadedDocId = id
                        fs.collection("users").document(id).set(map)
                    }
                    "DELETE_USER" -> {
                        val id = data.optLong("id").toString()
                        fs.collection("users").document(id).delete()
                    }
                    "UPSERT_SALE" -> {
                        val id = data.optLong("id").toString()
                        lastUploadedDocId = id
                        fs.collection("sales").document(id).set(map)
                    }
                    "UPSERT_SALE_ITEM" -> {
                        val id = data.optLong("id").toString()
                        lastUploadedDocId = id
                        fs.collection("sale_items").document(id).set(map)
                    }
                    "UPSERT_MOVEMENT" -> {
                        val id = data.optLong("id").toString()
                        lastUploadedDocId = id
                        fs.collection("stock_movements").document(id).set(map)
                    }
                    "UPSERT_ROLE_PERMISSION" -> {
                        val roleName = data.optString("roleName")
                        lastUploadedDocId = roleName
                        fs.collection("role_permissions").document(roleName).set(map)
                    }
                    "SEND_CHAT_MESSAGE" -> {
                        val id = data.optLong("id").toString()
                        lastUploadedDocId = id
                        fs.collection("messages").document(id).set(map)
                    }
                    "DELETE_CHAT_MESSAGE" -> {
                        val id = data.optLong("id").toString()
                        fs.collection("messages").document(id).delete()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed uploading local operation to Firestore: $action", e)
            }
        }
    }

    // --- CENTRAL AUTHENTICATION ENGINE ---
    /**
     * Signs in via standard Firebase Auth. If successful, loads the user record from
     * Firestore to local database and populates the ViewModel.
     */
    fun loginFirebaseUser(
        context: Context,
        phoneNumber: String,
        passwordHash: String,
        onSuccess: (User) -> Unit,
        onError: (String) -> Unit
    ) {
        val fbAuth = auth ?: run {
            onError("Firebase non initialisé.")
            return
        }
        val safeEmail = "${phoneNumber.trim()}@delatshop.com"
        val trimmedPin = passwordHash.trim()

        _syncStatus.value = "Authentification centrale Firebase..."
        fbAuth.signInWithEmailAndPassword(safeEmail, trimmedPin)
            .addOnSuccessListener {
                // Fetch details from Firestore users
                val fs = firestore ?: run {
                    onError("Base centrale inaccessible.")
                    return@addOnSuccessListener
                }
                _syncStatus.value = "Chargement du profil et rôles depuis Cloud Firestore..."
                fs.collection("users")
                    .whereEqualTo("phoneNumber", phoneNumber.trim())
                    .get()
                    .addOnSuccessListener { snapshots ->
                        val doc = snapshots.documents.firstOrNull()
                        if (doc != null) {
                            try {
                                val json = doc.data?.toJSONObject() ?: JSONObject()
                                val user = json.toUser()
                                onSuccess(user)
                            } catch (e: Exception) {
                                onError("Erreur de décodage du profil : ${e.localizedMessage}")
                            }
                        } else {
                            onError("Utilisateur absent de la base centrale Firestore.")
                        }
                    }
                    .addOnFailureListener {
                        onError("Erreur d'accès à la base centrale : ${it.localizedMessage}")
                    }
            }
            .addOnFailureListener {
                onError("Mot de passe ou identifiant incorrect : ${it.localizedMessage}")
            }
    }

    /**
     * Registers user in Firebase Auth AND uploads their profile doc to Firestore so it is centrally synchronized.
     */
    fun registerFirebaseUser(
        user: User,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val fbAuth = auth ?: run {
            onError("Firebase non initialisé.")
            return
        }
        val safeEmail = "${user.phoneNumber.trim()}@delatshop.com"
        val trimmedPin = user.passwordHash.trim()

        _syncStatus.value = "Création du compte d'accès central..."
        fbAuth.createUserWithEmailAndPassword(safeEmail, trimmedPin)
            .addOnSuccessListener {
                val fs = firestore ?: run {
                    onError("Base centrale inaccessible.")
                    return@addOnSuccessListener
                }
                
                _syncStatus.value = "Sauvegarde du profil dans Firestore..."
                val map = user.toJSONObject().toMap()
                fs.collection("users").document(user.id.toString()).set(map)
                    .addOnSuccessListener {
                        Log.d(TAG, "Central user profile created in Firestore: ${user.username}")
                        onSuccess()
                    }
                    .addOnFailureListener {
                        onError("Profil créé mais échec de synchronisation de la fiche : ${it.localizedMessage}")
                    }
            }
            .addOnFailureListener {
                // If it already exists, still write profile to Firestore
                if (it.localizedMessage?.contains("already in use") == true) {
                    val fs = firestore ?: run {
                        onError("Déjà inscrit dans Auth. Base centrale fermée.")
                        return@addOnFailureListener
                    }
                    val map = user.toJSONObject().toMap()
                    fs.collection("users").document(user.id.toString()).set(map)
                        .addOnSuccessListener {
                            onSuccess()
                        }
                        .addOnFailureListener { err ->
                            onError("Erreur sauvegarde profil : ${err.localizedMessage}")
                        }
                } else {
                    onError("Échec d'authentification centrale : ${it.localizedMessage}")
                }
            }
    }

    // --- HELPER MAPPING CONVERSIONS ---
    private fun JSONObject.toMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        val keys = keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = get(key)
            if (value != JSONObject.NULL) {
                map[key] = value
            }
        }
        return map
    }

    private fun Map<String, Any?>.toJSONObject(): JSONObject {
        val json = JSONObject()
        for ((key, value) in this) {
            if (value != null) {
                json.put(key, value)
            }
        }
        return json
    }
}
