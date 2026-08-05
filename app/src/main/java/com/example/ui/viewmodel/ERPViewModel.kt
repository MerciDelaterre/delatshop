package com.example.ui.viewmodel

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.media.ToneGenerator
import android.media.AudioManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.model.*
import com.example.data.repository.ERPRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull

data class StockMovementNotification(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val movementId: Long? = null
)

class ERPViewModel(application: Application) : AndroidViewModel(application) {

    // Notification Flows for Stocks
    private val _stockNotifications = MutableStateFlow<List<StockMovementNotification>>(emptyList())
    val stockNotifications: StateFlow<List<StockMovementNotification>> = _stockNotifications.asStateFlow()

    private val _activePushBanner = MutableStateFlow<StockMovementNotification?>(null)
    val activePushBanner: StateFlow<StockMovementNotification?> = _activePushBanner.asStateFlow()

    val unreadNotificationsCount: StateFlow<Int> = _stockNotifications
        .map { list -> list.count { !it.isRead } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Alerte Flux Stock (Sécurité / Anti-Fraude)"
            val descriptionText = "Notifications d'alertes de mouvements de stocks (entrées, sorties, transferts) pour la sécurité des données."
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel("stock_movements_channel", name, importance).apply {
                description = descriptionText
            }
            val notificationManagerObj = getApplication<Application>().getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManagerObj.createNotificationChannel(channel)
        }
    }

    fun triggerSystemNotification(title: String, text: String) {
        createNotificationChannel()
        val context = getApplication<Application>()
        
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("ROUTE_TO_TAB", "stocks")
            putExtra("SUB_TAB", "tracking")
        }
        
        val pendingIntent = if (intent != null) {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            PendingIntent.getActivity(context, System.currentTimeMillis().toInt(), intent, flags)
        } else null

        val builder = NotificationCompat.Builder(context, "stock_movements_channel")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        
        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
        }

        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun addStockNotification(title: String, message: String, movementId: Long? = null) {
        val notif = StockMovementNotification(title = title, message = message, movementId = movementId)
        _stockNotifications.update { listOf(notif) + it }
        _activePushBanner.value = notif
        triggerSystemNotification(title, message)
    }

    fun dismissPushBanner() {
        _activePushBanner.value = null
    }

    // --- BACKGROUND STOCK THRESHOLD MONITORING SERVICE ---
    private val _isThresholdMonitoringActive = MutableStateFlow(true)
    val isThresholdMonitoringActive: StateFlow<Boolean> = _isThresholdMonitoringActive.asStateFlow()

    private val _monitoringIntervalSeconds = MutableStateFlow(10)
    val monitoringIntervalSeconds: StateFlow<Int> = _monitoringIntervalSeconds.asStateFlow()

    private val _globalAlertThreshold = MutableStateFlow(5)
    val globalAlertThreshold: StateFlow<Int> = _globalAlertThreshold.asStateFlow()

    private val _lowStockVisualAlerts = MutableStateFlow<List<Inventory>>(emptyList())
    val lowStockVisualAlerts: StateFlow<List<Inventory>> = _lowStockVisualAlerts.asStateFlow()

    private val _lastCheckTimestamp = MutableStateFlow<Long>(0L)
    val lastCheckTimestamp: StateFlow<Long> = _lastCheckTimestamp.asStateFlow()

    private var monitoringJob: Job? = null
    private val lastCheckedQuantities = mutableMapOf<String, Int>()

    fun setThresholdMonitoringActive(active: Boolean) {
        _isThresholdMonitoringActive.value = active
        if (active) {
            startThresholdMonitoring()
        } else {
            monitoringJob?.cancel()
        }
    }

    fun setMonitoringIntervalSeconds(seconds: Int) {
        _monitoringIntervalSeconds.value = seconds.coerceIn(3, 120)
        if (_isThresholdMonitoringActive.value) {
            startThresholdMonitoring()
        }
    }

    fun setGlobalAlertThreshold(threshold: Int) {
        _globalAlertThreshold.value = threshold.coerceAtLeast(0)
        triggerSingleStockCheck()
    }

    fun triggerSingleStockCheck() {
        viewModelScope.launch(Dispatchers.IO) {
            runStockThresholdCheck()
        }
    }

    fun startThresholdMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                if (_isThresholdMonitoringActive.value) {
                    runStockThresholdCheck()
                }
                delay(_monitoringIntervalSeconds.value * 1000L)
            }
        }
    }

    private suspend fun runStockThresholdCheck() {
        try {
            val allInvs = inventories.value
            val currentBoutiqueVal = currentBoutique.value
            val activeBoutiqueId = currentBoutiqueVal?.id

            val targetInvs = if (activeBoutiqueId != null) {
                allInvs.filter { it.boutiqueId == activeBoutiqueId }
            } else {
                allInvs
            }

            val lowStockList = mutableListOf<Inventory>()
            val productCache = products.value.associateBy { it.barcode }

            for (inv in targetInvs) {
                val threshold = if (inv.alertThreshold > 0) inv.alertThreshold else _globalAlertThreshold.value
                if (inv.quantity <= threshold) {
                    lowStockList.add(inv)

                    val key = "${inv.boutiqueId}_${inv.productBarcode}"
                    val prevQty = lastCheckedQuantities[key]
                    if (prevQty == null || (prevQty > threshold && inv.quantity <= threshold)) {
                        val prod = productCache[inv.productBarcode]
                        val prodName = prod?.name ?: inv.productBarcode
                        val boutiqueName = database.erpDao().getBoutiqueById(inv.boutiqueId)?.name ?: "Boutique #${inv.boutiqueId}"

                        viewModelScope.launch(Dispatchers.Main) {
                            addStockNotification(
                                title = "Alerte de Stock Bas ⚠️",
                                message = "Le produit '$prodName' est en rupture critique dans '$boutiqueName' : Stock actuel de ${inv.quantity} pcs (Seuil configuré: $threshold pcs)."
                            )
                            playBeepNotification()
                        }
                    }
                    lastCheckedQuantities[key] = inv.quantity
                } else {
                    val key = "${inv.boutiqueId}_${inv.productBarcode}"
                    lastCheckedQuantities[key] = inv.quantity
                }
            }

            _lowStockVisualAlerts.value = lowStockList
            _lastCheckTimestamp.value = System.currentTimeMillis()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun updateInventoryAlertThreshold(boutiqueId: Long, barcode: String, threshold: Int) {
        viewModelScope.launch {
            val existing = database.erpDao().getInventoryItem(boutiqueId, barcode)
            if (existing != null) {
                repository.saveInventory(existing.copy(alertThreshold = threshold))
                triggerSingleStockCheck()
            }
        }
    }
    // --- END BACKGROUND STOCK THRESHOLD MONITORING SERVICE ---

    fun markAllNotificationsAsRead() {
        _stockNotifications.update { list ->
            list.map { it.copy(isRead = true) }
        }
    }

    fun clearAllNotifications() {
        _stockNotifications.value = emptyList()
    }

    private val prefs = application.getSharedPreferences("erp_premium_prefs", Context.MODE_PRIVATE)

    private val _isPremium = MutableStateFlow(prefs.getBoolean("is_premium", false))
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private val _receiptHeader = MutableStateFlow(prefs.getString("receipt_header", "PRO FACTURE GROUP S.A.") ?: "PRO FACTURE GROUP S.A.")
    val receiptHeader: StateFlow<String> = _receiptHeader.asStateFlow()

    private val _receiptAddress = MutableStateFlow(prefs.getString("receipt_address", "88 Boulevard Saint-Germain, Paris") ?: "88 Boulevard Saint-Germain, Paris")
    val receiptAddress: StateFlow<String> = _receiptAddress.asStateFlow()

    private val _receiptPhone = MutableStateFlow(prefs.getString("receipt_phone", "+33 1 89 22 14 00") ?: "+33 1 89 22 14 00")
    val receiptPhone: StateFlow<String> = _receiptPhone.asStateFlow()

    private val _receiptFooter = MutableStateFlow(prefs.getString("receipt_footer", "MERCI POUR VOTRE MISSION DE CONFIANCE • À BIENTÔT") ?: "MERCI POUR VOTRE MISSION DE CONFIANCE • À BIENTÔT")
    val receiptFooter: StateFlow<String> = _receiptFooter.asStateFlow()

    private val _receiptTemplateType = MutableStateFlow(prefs.getString("receipt_template_type", "STANDARD") ?: "STANDARD") // STANDARD or CUSTOM_IMPORTED
    val receiptTemplateType: StateFlow<String> = _receiptTemplateType.asStateFlow()

    private val _customReceiptTemplateJson = MutableStateFlow(
        prefs.getString("custom_receipt_template_json", "{\n  \"version\": \"2.0\",\n  \"style\": \"Minimalist Dark\",\n  \"fontFamily\": \"Monospace\",\n  \"showBarcode\": true,\n  \"showFooter\": true,\n  \"legalNote\": \"Facture certifiée conforme et acquittée, enregistrée par l'ERP Premium S.A.\"\n}") ?: "{\n  \"version\": \"2.0\",\n  \"style\": \"Minimalist Dark\",\n  \"fontFamily\": \"Monospace\",\n  \"showBarcode\": true,\n  \"showFooter\": true,\n  \"legalNote\": \"Facture certifiée conforme et acquittée, enregistrée par l'ERP Premium S.A.\"\n}"
    )
    val customReceiptTemplateJson: StateFlow<String> = _customReceiptTemplateJson.asStateFlow()

    private val _appName = MutableStateFlow(prefs.getString("app_name", "DelatShop") ?: "DelatShop")
    val appName: StateFlow<String> = _appName.asStateFlow()

    private val _appLogo = MutableStateFlow(prefs.getString("app_logo", "delatshop_logo") ?: "delatshop_logo")
    val appLogo: StateFlow<String> = _appLogo.asStateFlow()

    private val _themePreference = MutableStateFlow(prefs.getString("theme_preference", "system") ?: "system")
    val themePreference: StateFlow<String> = _themePreference.asStateFlow()

    fun setThemePreference(pref: String) {
        prefs.edit().putString("theme_preference", pref).apply()
        _themePreference.value = pref
    }

    private val _paymentMtnPhone = MutableStateFlow(prefs.getString("payment_mtn_phone", "+229 97000000") ?: "+229 97000000")
    val paymentMtnPhone: StateFlow<String> = _paymentMtnPhone.asStateFlow()

    private val _paymentMtnActive = MutableStateFlow(prefs.getBoolean("payment_mtn_active", true))
    val paymentMtnActive: StateFlow<Boolean> = _paymentMtnActive.asStateFlow()

    private val _mtnPaymentStatus = MutableStateFlow<String>("") // "", "PENDING", "SUCCESS", "FAILED"
    val mtnPaymentStatus: StateFlow<String> = _mtnPaymentStatus.asStateFlow()

    fun updateMtnPaymentSettings(phone: String, active: Boolean) {
        _paymentMtnPhone.value = phone
        _paymentMtnActive.value = active
        prefs.edit()
            .putString("payment_mtn_phone", phone)
            .putBoolean("payment_mtn_active", active)
            .apply()
    }

    // --- INFOBIP SMS CONFIGURATION AND INTEGRATION FLOWS ---
    private val _infobipApiKey = MutableStateFlow(prefs.getString("infobip_api_key", com.example.BuildConfig.INFOBIP_API_KEY) ?: com.example.BuildConfig.INFOBIP_API_KEY)
    val infobipApiKey: StateFlow<String> = _infobipApiKey.asStateFlow()

    private val _infobipBaseUrl = MutableStateFlow(prefs.getString("infobip_base_url", com.example.BuildConfig.INFOBIP_BASE_URL) ?: com.example.BuildConfig.INFOBIP_BASE_URL)
    val infobipBaseUrl: StateFlow<String> = _infobipBaseUrl.asStateFlow()

    private val _infobipSender = MutableStateFlow(prefs.getString("infobip_sender", "DelatShop") ?: "DelatShop")
    val infobipSender: StateFlow<String> = _infobipSender.asStateFlow()

    private val _infobipSmsActive = MutableStateFlow(prefs.getBoolean("infobip_sms_active", true))
    val infobipSmsActive: StateFlow<Boolean> = _infobipSmsActive.asStateFlow()

    private val _smsSendStatus = MutableStateFlow<String>("idle") // "idle", "sending", "success", "error: <msg>"
    val smsSendStatus: StateFlow<String> = _smsSendStatus.asStateFlow()

    fun updateInfobipSettings(apiKey: String, baseUrl: String, sender: String, active: Boolean) {
        _infobipApiKey.value = apiKey
        _infobipBaseUrl.value = baseUrl
        _infobipSender.value = sender
        _infobipSmsActive.value = active
        prefs.edit()
            .putString("infobip_api_key", apiKey)
            .putString("infobip_base_url", baseUrl)
            .putString("infobip_sender", sender)
            .putBoolean("infobip_sms_active", active)
            .apply()
    }

    fun sendInfobipSms(toNumber: String, messageText: String, onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        if (toNumber.isBlank() || messageText.isBlank()) {
            onComplete(false, "Numéro ou message vide")
            return
        }
        
        viewModelScope.launch {
            _smsSendStatus.value = "sending"
            val apiKey = _infobipApiKey.value
            var baseUrl = _infobipBaseUrl.value.trim()
            val sender = _infobipSender.value.trim().ifBlank { "DelatShop" }
            
            if (baseUrl.isBlank()) {
                baseUrl = "d8ejdr.api.infobip.com"
            }
            
            // Format base URL
            if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
                baseUrl = "https://$baseUrl"
            }
            if (baseUrl.endsWith("/")) {
                baseUrl = baseUrl.substring(0, baseUrl.length - 1)
            }
            
            val fullUrl = "$baseUrl/sms/2/text/advanced"
            
            // Clean phone number (Infobip expects digits, usually with country code, e.g. 22997000000 or +22997000000)
            var cleanPhone = toNumber.replace(" ", "").replace("-", "")
            if (!cleanPhone.startsWith("+") && cleanPhone.length == 8) {
                // Prepend Benin country code as default if it's 8 digits long just in case
                cleanPhone = "+229$cleanPhone"
            }
            
            val escapedMessage = messageText
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t")
                
            val jsonPayload = """
                {
                  "messages": [
                    {
                      "destinations": [
                        {
                          "to": "$cleanPhone"
                        }
                      ],
                      "from": "$sender",
                      "text": "$escapedMessage"
                    }
                  ]
                }
            """.trimIndent()
            
            withContext(Dispatchers.IO) {
                try {
                    val client = OkHttpClient.Builder()
                        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                        .build()
                        
                    val mediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
                    val requestBody = jsonPayload.toRequestBody(mediaType)
                    
                    val request = Request.Builder()
                        .url(fullUrl)
                        .addHeader("Authorization", "App $apiKey")
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Accept", "application/json")
                        .post(requestBody)
                        .build()
                        
                    client.newCall(request).execute().use { response ->
                        val code = response.code
                        val bodyString = response.body?.string() ?: ""
                        if (response.isSuccessful) {
                            withContext(Dispatchers.Main) {
                                _smsSendStatus.value = "success"
                                addStockNotification(
                                    title = "SMS Envoyé avec succès ! ✉️",
                                    message = "Notification SMS envoyée via Infobip à $cleanPhone (Expéditeur : $sender)."
                                )
                                onComplete(true, "SMS envoyé avec succès: $bodyString")
                            }
                        } else {
                            withContext(Dispatchers.Main) {
                                val errMsg = "Code $code: $bodyString"
                                _smsSendStatus.value = "error: $errMsg"
                                addStockNotification(
                                    title = "Échec d'envoi SMS Infobip ❌",
                                    message = "L'envoi de SMS à $cleanPhone a échoué. Détails: $errMsg"
                                )
                                onComplete(false, errMsg)
                            }
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        val errMsg = e.message ?: "Connexion échouée"
                        _smsSendStatus.value = "error: $errMsg"
                        addStockNotification(
                            title = "Échec d'envoi SMS Infobip ❌",
                            message = "Erreur de connexion lors de l'envoi à $cleanPhone: $errMsg"
                        )
                        onComplete(false, errMsg)
                    }
                }
            }
        }
    }

    fun triggerMtnPaymentSimulation(amount: Double, customerPhone: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _mtnPaymentStatus.value = "PENDING"
            addStockNotification(
                title = "MTN MoMo : Demande de Paiement 📲",
                message = "Initiation du paiement de $amount FCFA vers le numéro client $customerPhone. En attente de confirmation..."
            )
            // Simulating API network call delay
            kotlinx.coroutines.delay(2500)
            
            if (customerPhone.length >= 8) {
                _mtnPaymentStatus.value = "SUCCESS"
                addStockNotification(
                    title = "MTN MoMo : Paiement Reçu ! ✅",
                    message = "Paiement de $amount FCFA reçu avec succès sur votre numéro marchand ${_paymentMtnPhone.value} depuis le numéro client $customerPhone."
                )
                onSuccess()
            } else {
                _mtnPaymentStatus.value = "FAILED"
                addStockNotification(
                    title = "MTN MoMo : Paiement Échoué ❌",
                    message = "La demande de paiement de $amount FCFA vers $customerPhone a échoué (Numéro de téléphone invalide)."
                )
                onError("Paiement MTN MoMo décliné (Numéro client trop court)")
            }
        }
    }

    private val _planStandardPrice = MutableStateFlow(prefs.getString("plan_standard_price", "0 FCFA") ?: "0 FCFA")
    val planStandardPrice: StateFlow<String> = _planStandardPrice.asStateFlow()

    private val _planProPrice = MutableStateFlow(prefs.getString("plan_pro_price", "10 000 FCFA / mois") ?: "10 000 FCFA / mois")
    val planProPrice: StateFlow<String> = _planProPrice.asStateFlow()

    private val _planGoldPrice = MutableStateFlow(prefs.getString("plan_gold_price", "90 000 FCFA / an") ?: "90 000 FCFA / an")
    val planGoldPrice: StateFlow<String> = _planGoldPrice.asStateFlow()

    fun updateAppNameAndLogo(name: String, logo: String) {
        _appName.value = name
        _appLogo.value = logo
        prefs.edit()
            .putString("app_name", name)
            .putString("app_logo", logo)
            .apply()
    }

    fun updatePlanPrices(standard: String, pro: String, gold: String) {
        _planStandardPrice.value = standard
        _planProPrice.value = pro
        _planGoldPrice.value = gold
        prefs.edit()
            .putString("plan_standard_price", standard)
            .putString("plan_pro_price", pro)
            .putString("plan_gold_price", gold)
            .apply()
    }

    fun toggleUserApproval(user: User) {
        viewModelScope.launch {
            val updated = user.copy(isApproved = !user.isApproved)
            repository.saveUser(updated)
            if (_currentUser.value?.id == user.id && !updated.isApproved) {
                _currentUser.value = null
            }
        }
    }

    fun setPremium(value: Boolean) {
        _isPremium.value = value
        prefs.edit().putBoolean("is_premium", value).apply()
        if (!value) {
            // Reset active boutique context to the first (default) boutique if downgrading
            viewModelScope.launch {
                val list = database.erpDao().getAllBoutiquesFlow().firstOrNull() ?: emptyList()
                if (list.isNotEmpty()) {
                    _selectedBoutiqueId.value = list.first().id
                }
            }
        }
    }

    fun updateReceiptSettings(header: String, address: String, phone: String, footer: String, templateType: String, templateJson: String) {
        _receiptHeader.value = header
        _receiptAddress.value = address
        _receiptPhone.value = phone
        _receiptFooter.value = footer
        _receiptTemplateType.value = templateType
        _customReceiptTemplateJson.value = templateJson

        prefs.edit()
            .putString("receipt_header", header)
            .putString("receipt_address", address)
            .putString("receipt_phone", phone)
            .putString("receipt_footer", footer)
            .putString("receipt_template_type", templateType)
            .putString("custom_receipt_template_json", templateJson)
            .apply()
    }

    val database = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        "erp_database_2.db"
    )
    .fallbackToDestructiveMigration()
    .build()

    val repository = ERPRepository(database.erpDao())

    val scope = viewModelScope

    // Language changing dynamic translation
    private val _currentLanguage = MutableStateFlow(prefs.getString("app_language", "fr") ?: "fr")
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    fun setLanguage(lang: String) {
        _currentLanguage.value = lang
        prefs.edit().putString("app_language", lang).apply()
    }

    private val translationsFr = mapOf(
        "nav_home" to "Accueil",
        "nav_stocks" to "Stocks",
        "nav_boutiques" to "Boutiques",
        "nav_reports" to "Rapports",
        "nav_users" to "Utilisateurs",
        "sales_today" to "Ventes du jour",
        "low_stock_alerts" to "Alertes Stock Bas",
        "total_stock" to "Total en stock",
        "new_sale_pos" to "Caisse / POS",
        "new_product" to "Nouveau Produit",
        "stock_in" to "Entrée stock",
        "stock_transfer" to "Transfert stock",
        "add_boutique" to "Ajouter Boutique",
        "erp_status" to "Statut ERP Connecté",
        "switch_user_verify" to "Basculez de compte pour vérifier l'isolation multi-boutique et les restrictions d'accès du personnel caissier.",
        "search_placeholder" to "Rechercher un produit (Nom, Code)",
        "pos_title" to "Terminal de Vente (POS)",
        "cart_empty" to "Le panier est vide",
        "client_name" to "Nom du Client",
        "discount_applied" to "Remise appliquée",
        "subtotal" to "Sous-total",
        "taxes" to "Taxes",
        "total" to "Total Général",
        "validate_checkout" to "Valider et Editer Facture",
        "payment_mode" to "Mode de paiement",
        "stock_level" to "Niveau Stock",
        "add_user" to "Créer Utilisateur",
        "username" to "Nom d'utilisateur",
        "password" to "Code PIN",
        "role" to "Rôle",
        "assigned_store" to "Boutique Assignée",
        "super_admin" to "Super Administrateur",
        "manager" to "Gérant de boutique",
        "cashier" to "Caissier",
        "actions" to "Actions",
        "all_stores" to "Toutes les boutiques",
        "active_store" to "Boutique active",
        "no_rights" to "Accès refusé. Droits administrateur requis.",
        "language" to "Langue",
        "manage_personnel" to "Gestion des Utilisateurs & Rôle",
        "recent_sales" to "Ventes récentes",
        "alerts_section" to "Alertes Rupture de Stock",
        "category" to "Catégorie",
        "purchase_price" to "Prix d'Achat",
        "sell_price" to "Prix de Vente",
        "initial_qty" to "Quantité Initiale",
        "barcode_sku" to "Code Barre (SKU)",
        "description" to "Description",
        "save" to "Enregistrer",
        "cancel" to "Annuler",
        "address" to "Adresse",
        "phone" to "Téléphone",
        "currency" to "Devise / Symbole",
        "tax_rate" to "Taux de Taxe (%)",
        "quantity" to "Quantité",
        "reasons" to "Justification / Motif",
        "destination_store" to "Boutique Destinataire",
        "note" to "Notes / Mémo",
        "role_rbac" to "Démonstrateur RBAC",
        "user_or_pass_empty" to "Le nom d'utilisateur et le mot de passe ne peuvent pas être vides."
    )

    private val translationsEn = mapOf(
        "nav_home" to "Home",
        "nav_stocks" to "Inventory",
        "nav_boutiques" to "Stores",
        "nav_reports" to "Reports",
        "nav_users" to "Users",
        "sales_today" to "Today's Sales",
        "low_stock_alerts" to "Low Stock Alerts",
        "total_stock" to "Total in Stock",
        "new_sale_pos" to "Register",
        "new_product" to "New Product",
        "stock_in" to "Restock / In",
        "stock_transfer" to "Inter-store Transfer",
        "add_boutique" to "Add Store",
        "erp_status" to "ERP Status Online",
        "switch_user_verify" to "Switch accounts to verify multi-store isolation and role-based access restrictions for cashiers.",
        "search_placeholder" to "Search products (Name, SKU)",
        "pos_title" to "POS Register",
        "cart_empty" to "Your cart is empty",
        "client_name" to "Customer Name",
        "discount_applied" to "Applied Discount",
        "subtotal" to "Subtotal",
        "taxes" to "Taxes",
        "total" to "Grand Total",
        "validate_checkout" to "Checkout & Print Invoice",
        "payment_mode" to "Payment Method",
        "stock_level" to "Stock Level",
        "add_user" to "Create User",
        "username" to "Username",
        "password" to "PIN Code",
        "role" to "Role",
        "assigned_store" to "Assigned Store",
        "super_admin" to "Super Admin",
        "manager" to "Store Manager",
        "cashier" to "Cashier",
        "actions" to "Actions",
        "all_stores" to "All Stores",
        "active_store" to "Active Store",
        "no_rights" to "Access Denied. Admin privileges required.",
        "language" to "Language",
        "manage_personnel" to "User & Role Management",
        "recent_sales" to "Recent Sales Log",
        "alerts_section" to "Low Stock Alerts Panel",
        "category" to "Category",
        "purchase_price" to "Purchase Price",
        "sell_price" to "Selling Price",
        "initial_qty" to "Initial Stock",
        "barcode_sku" to "Barcode / SKU",
        "description" to "Description",
        "save" to "Save",
        "cancel" to "Cancel",
        "address" to "Address",
        "phone" to "Phone Number",
        "currency" to "Currency Prefix",
        "tax_rate" to "Tax Rate (%)",
        "quantity" to "Quantity",
        "reasons" to "Reason / Notes",
        "destination_store" to "Target Store",
        "note" to "Notes / Memo",
        "role_rbac" to "RBAC Demonstrator",
        "user_or_pass_empty" to "Username and PIN code cannot be blank."
    )

    private val translationsEs = mapOf(
        "nav_home" to "Inicio",
        "nav_stocks" to "Inventario",
        "nav_boutiques" to "Tiendas",
        "nav_reports" to "Informes",
        "nav_users" to "Usuarios",
        "sales_today" to "Ventas de hoy",
        "low_stock_alerts" to "Alertas de stock bajo",
        "total_stock" to "Total en stock",
        "new_sale_pos" to "Caja / POS",
        "new_product" to "Nuevo producto",
        "stock_in" to "Entrada de stock",
        "stock_transfer" to "Transferencia de stock",
        "add_boutique" to "Añadir tienda",
        "erp_status" to "Estado ERP Activo",
        "switch_user_verify" to "Cambie de cuenta para verificar el aislamiento y las restricciones de roles.",
        "search_placeholder" to "Buscar producto...",
        "pos_title" to "Terminal de Venta (POS)",
        "cart_empty" to "El carrito está vacío",
        "client_name" to "Nombre del cliente",
        "discount_applied" to "Descuento aplicado",
        "subtotal" to "Subtotal",
        "taxes" to "Impuestos",
        "total" to "Total general",
        "validate_checkout" to "Validar y Facturar",
        "payment_mode" to "Método de pago",
        "stock_level" to "Nivel de stock",
        "add_user" to "Crear usuario",
        "username" to "Nombre de usuario",
        "password" to "Código PIN",
        "role" to "Rol",
        "assigned_store" to "Tienda asignada",
        "super_admin" to "Super Administrador",
        "manager" to "Gerente",
        "cashier" to "Cajero/a",
        "actions" to "Acciones",
        "all_stores" to "Todas las tiendas",
        "active_store" to "Tienda activa",
        "no_rights" to "Acceso denegado.",
        "language" to "Idioma",
        "manage_personnel" to "Gestión de personal",
        "recent_sales" to "Ventas recientes",
        "alerts_section" to "Alertas de ruptura de stock",
        "category" to "Categoría",
        "purchase_price" to "Precio de compra",
        "sell_price" to "Precio de venta",
        "initial_qty" to "Cantidad inicial",
        "barcode_sku" to "Código de barras",
        "description" to "Descripción",
        "save" to "Guardar",
        "cancel" to "Cancelar",
        "address" to "Dirección",
        "phone" to "Teléfono",
        "currency" to "Moneda",
        "tax_rate" to "Tasa de impuesto (%)",
        "quantity" to "Cantidad",
        "reasons" to "Motivo",
        "destination_store" to "Tienda destino",
        "note" to "Notas",
        "role_rbac" to "Demostración RBAC",
        "user_or_pass_empty" to "El usuario y la contraseña no pueden estar vacíos."
    )

    private val translationsAr = mapOf(
        "nav_home" to "الرئيسية",
        "nav_stocks" to "المخزون",
        "nav_boutiques" to "الفروع",
        "nav_reports" to "التقارير",
        "nav_users" to "المستخدمين",
        "sales_today" to "مبيعات اليوم",
        "low_stock_alerts" to "تنبيهات انخفاض المخزون",
        "total_stock" to "إجمالي المخزون",
        "new_sale_pos" to "نقطة البيع / الكاشير",
        "new_product" to "منتج جديد",
        "stock_in" to "توريد مخزني",
        "stock_transfer" to "نقل بين الفروع",
        "add_boutique" to "إضافة فرع",
        "erp_status" to "حالة النظام: متصل",
        "switch_user_verify" to "التبديل بين الحسابات للتحقق من صلاحيات الكاشير وعزل الفروع.",
        "search_placeholder" to "بحث عن منتج...",
        "pos_title" to "نظام نقطة البيع (POS)",
        "cart_empty" to "السلة فارغة",
        "client_name" to "اسم العميل",
        "discount_applied" to "الخصم المطبق",
        "subtotal" to "المجموع الفرعي",
        "taxes" to "الضرائب",
        "total" to "الإجمالي الكلي",
        "validate_checkout" to "تأكيد الدفع وإصدار الفاتورة",
        "payment_mode" to "طريقة الدفع",
        "stock_level" to "مستوى المخزون",
        "add_user" to "إنشاء مستخدم",
        "username" to "اسم المستخدم",
        "password" to "رمز المرور (PIN)",
        "role" to "الدور ووظيفته",
        "assigned_store" to "الفرع المعين",
        "super_admin" to "مدير عام النظام",
        "manager" to "مدير فرع",
        "cashier" to "كاشير / بائع",
        "actions" to "الإجراءات",
        "all_stores" to "جميع الفروع",
        "active_store" to "الفرع النشط",
        "no_rights" to "تم رفض الوصول. مطلوب صلاحيات المدير العام.",
        "language" to "اللغة",
        "manage_personnel" to "إدارة المستخدمين والصلاحيات",
        "recent_sales" to "سجل المبيعات الأخيرة",
        "alerts_section" to "قسم تنبيهات المخزون",
        "category" to "الفئة",
        "purchase_price" to "سعر الشراء",
        "sell_price" to "سعر البيع",
        "initial_qty" to "الكمية الأولية",
        "barcode_sku" to "الباركود / SKU",
        "description" to "الوصف",
        "save" to "حفظ التغييرات",
        "cancel" to "إلغاء",
        "address" to "العنوان",
        "phone" to "رقم الهاتف",
        "currency" to "العملة",
        "tax_rate" to "نسبة الضريبة (%)",
        "quantity" to "الكمية",
        "reasons" to "السبب / المبرر",
        "destination_store" to "الفرع المستلم",
        "note" to "ملاحظات",
        "role_rbac" to "محاكي الأدوار والصلاحيات",
        "user_or_pass_empty" to "اسم المستخدم ورمز المرور مطلوبان."
    )

    fun translate(key: String): String {
        val lang = _currentLanguage.value
        val map = when (lang) {
            "en" -> translationsEn
            "es" -> translationsEs
            "ar" -> translationsAr
            else -> translationsFr
        }
        return map[key] ?: key
    }

    // App Navigation & Selections
    private val _currentTab = MutableStateFlow("dashboard") // dashboard, stocks, boutiques, rapports
    val currentTab: StateFlow<String> = _currentTab.asStateFlow()

    private val _targetStockSubTab = MutableStateFlow<String?>(null)
    val targetStockSubTab: StateFlow<String?> = _targetStockSubTab.asStateFlow()

    fun setTargetStockSubTab(subTab: String?) {
        _targetStockSubTab.value = subTab
    }

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _selectedBoutiqueId = MutableStateFlow<Long>(1L)
    val selectedBoutiqueId: StateFlow<Long> = _selectedBoutiqueId.asStateFlow()

    // Base flows
    val boutiques: StateFlow<List<Boutique>> = repository.allBoutiques
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<Product>> = repository.allProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val brands: StateFlow<List<Brand>> = repository.allBrands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inventories: StateFlow<List<Inventory>> = repository.allInventories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val usersList: StateFlow<List<User>> = repository.allUsers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rolePermissions: StateFlow<List<RolePermission>> = repository.allRolePermissions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<Message>> = repository.allMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun hasPermission(task: String): Boolean {
        val user = _currentUser.value ?: return false
        val roleName = user.role
        if (roleName.uppercase() == "SUPER_ADMIN") return true

        val perm = rolePermissions.value.find { it.roleName.uppercase() == roleName.uppercase() }
        if (perm == null) {
            // Backward/Legacy compatibility defaults
            return when (roleName.uppercase()) {
                "MANAGER" -> {
                    when (task) {
                        "dashboard" -> true
                        "stocks" -> true
                        "pos" -> true
                        "rapports" -> true
                        else -> false
                    }
                }
                "CASHIER" -> {
                    when (task) {
                        "dashboard" -> true
                        "stocks" -> true
                        "pos" -> true
                        else -> false
                    }
                }
                else -> false
            }
        }

        return when (task) {
            "dashboard" -> perm.canViewDashboard
            "stocks" -> perm.canViewStocks
            "pos" -> perm.canAccessPos
            "rapports" -> perm.canViewReports
            "users" -> perm.canManageUsers
            else -> false
        }
    }

    fun saveRolePermission(permission: RolePermission) {
        viewModelScope.launch {
            repository.saveRolePermission(permission)
        }
    }

    fun deleteRolePermission(permission: RolePermission) {
        viewModelScope.launch {
            repository.deleteRolePermission(permission)
        }
    }

    // Derived reactive flows to enforce isolation & current selections
    val currentBoutique: StateFlow<Boutique?> = combine(boutiques, selectedBoutiqueId) { list, id ->
        list.find { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Security check: Cashiers / Managers can only see sales belonging to their assigned shop!
    val filteredSales: StateFlow<List<Sale>> = combine(repository.allSales, currentUser, selectedBoutiqueId) { sales, user, currentId ->
        when {
            user == null -> emptyList()
            user.role == "SUPER_ADMIN" -> sales.filter { it.boutiqueId == currentId }
            else -> sales.filter { it.boutiqueId == user.assignedBoutiqueId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Security check: Cashiers / Managers can only see stock belonging to their assigned shop!
    val filteredInventories: StateFlow<List<Inventory>> = combine(repository.allInventories, currentUser, selectedBoutiqueId) { inventoryList, user, currentId ->
        when {
            user == null -> emptyList()
            user.role == "SUPER_ADMIN" -> inventoryList.filter { it.boutiqueId == currentId }
            else -> inventoryList.filter { it.boutiqueId == (user.assignedBoutiqueId ?: currentId) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Direct movements reactive flow
    val filteredMovements: StateFlow<List<StockMovement>> = combine(repository.allStockMovements, currentUser, selectedBoutiqueId) { list, user, currentId ->
        when {
            user == null -> emptyList()
            user.role == "SUPER_ADMIN" -> list.filter { it.sourceBoutiqueId == currentId || it.targetBoutiqueId == currentId }
            else -> {
                val assigned = user.assignedBoutiqueId ?: currentId
                list.filter { it.sourceBoutiqueId == assigned || it.targetBoutiqueId == assigned }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active POS Cart state
    private val _posCart = MutableStateFlow<Map<Product, Int>>(emptyMap())
    val posCart: StateFlow<Map<Product, Int>> = _posCart.asStateFlow()

    private val _discount = MutableStateFlow<Double>(0.0)
    val discount: StateFlow<Double> = _discount.asStateFlow()

    private val _posClientName = MutableStateFlow("")
    val posClientName: StateFlow<String> = _posClientName.asStateFlow()

    private val _posClientPhone = MutableStateFlow("")
    val posClientPhone: StateFlow<String> = _posClientPhone.asStateFlow()

    private val _posPaymentMode = MutableStateFlow("CASH") // CASH, MOBILE_MONEY, CARD, DEBT
    val posPaymentMode: StateFlow<String> = _posPaymentMode.asStateFlow()

    private val _selectedInvoiceForPdf = MutableStateFlow<Pair<Sale, List<SaleItem>>?>(null)
    val selectedInvoiceForPdf: StateFlow<Pair<Sale, List<SaleItem>>?> = _selectedInvoiceForPdf.asStateFlow()

    private var toneGenerator: ToneGenerator? = null

    fun playBeepSound() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                if (toneGenerator == null) {
                    toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
                }
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun playBeepNotification() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                if (toneGenerator == null) {
                    toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
                }
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    init {
        // Run seed operations inside Coroutine
        viewModelScope.launch {
            try {
                // Initialize default role permissions if database doesn't have them
                val existingPerms = database.erpDao().getAllRolePermissionsFlow().firstOrNull() ?: emptyList()
                if (existingPerms.isEmpty()) {
                    database.erpDao().insertRolePermission(
                        RolePermission(
                            roleName = "SUPER_ADMIN",
                            canViewDashboard = true,
                            canViewStocks = true,
                            canAccessPos = true,
                            canViewReports = true,
                            canManageUsers = true
                        )
                    )
                    database.erpDao().insertRolePermission(
                        RolePermission(
                            roleName = "MANAGER",
                            canViewDashboard = true,
                            canViewStocks = true,
                            canAccessPos = true,
                            canViewReports = true,
                            canManageUsers = false
                        )
                    )
                    database.erpDao().insertRolePermission(
                        RolePermission(
                            roleName = "CASHIER",
                            canViewDashboard = true,
                            canViewStocks = true,
                            canAccessPos = true,
                            canViewReports = false,
                            canManageUsers = false
                        )
                    )
                    database.erpDao().insertRolePermission(
                        RolePermission(
                            roleName = "CONTROLEUR_STOCKS",
                            canViewDashboard = true,
                            canViewStocks = true,
                            canAccessPos = false,
                            canViewReports = false,
                            canManageUsers = false
                        )
                    )
                }
            } catch (e: Exception) {
                // Ignore seeding errors
            }

            database.erpDao().getAllBoutiquesFlow().firstOrNull().let { list ->
                if (list.isNullOrEmpty()) {
                    // Seed boutiques
                    val b1 = Boutique(
                        name = "Boutique Centre-Ville",
                        address = "12 Rue de la République, Paris",
                        phone = "+33 1 42 68 53 00",
                        currency = "€",
                        taxRate = 20.0
                    )
                    val b2 = Boutique(
                        name = "Port / Entrepôt Central",
                        address = "Zone Maritime Sud, Marseille",
                        phone = "+33 4 91 14 30 00",
                        currency = "€",
                        taxRate = 20.0
                    )
                    val b3 = Boutique(
                        name = "Boutique Dakar Plateaux",
                        address = "Avenue L. S. Senghor, Dakar",
                        phone = "+221 33 821 54 54",
                        currency = "FCFA",
                        taxRate = 18.0
                    )

                    val b1Id = database.erpDao().insertBoutique(b1)
                    val b2Id = database.erpDao().insertBoutique(b2)
                    val b3Id = database.erpDao().insertBoutique(b3)

                    // Seed catalogue
                    val p1 = Product("TEL-IP15", "iPhone 15 Pro Max", "Smartphone 256GB Titane", "Téléphonie", 950.0, 1290.0)
                    val p2 = Product("LAP-MACM3", "MacBook Air M3", "Apple Silicon M3 16GB", "Ordinateurs", 1100.0, 1450.0)
                    val p3 = Product("ACC-AIRPODS", "AirPods Pro 2", "Écouteurs réduction de bruit", "Accessoires", 180.0, 249.0)
                    val p4 = Product("ACC-COQUE", "Coque Silicone Magsafe", "Protection renforcée", "Accessoires", 10.0, 29.99)
                    val p5 = Product("EP-CAFE", "Café Arabica d'Éthiopie", "Sachet moulu de prestige 1kg", "Épicerie", 12.0, 19.50)

                    database.erpDao().insertProduct(p1)
                    database.erpDao().insertProduct(p2)
                    database.erpDao().insertProduct(p3)
                    database.erpDao().insertProduct(p4)
                    database.erpDao().insertProduct(p5)

                    // Seed Inventories
                    // Centre-Ville (Downtown)
                    database.erpDao().insertInventory(Inventory(b1Id, "TEL-IP15", quantity = 15, alertThreshold = 3, binLocation = "Rayon A"))
                    database.erpDao().insertInventory(Inventory(b1Id, "LAP-MACM3", quantity = 5, alertThreshold = 2, binLocation = "Bureau"))
                    database.erpDao().insertInventory(Inventory(b1Id, "ACC-AIRPODS", quantity = 25, alertThreshold = 5, binLocation = "R2-D1"))
                    database.erpDao().insertInventory(Inventory(b1Id, "ACC-COQUE", quantity = 3, alertThreshold = 10, binLocation = "Vitrine")) // Alert (stock 3 <= threshold 10)
                    database.erpDao().insertInventory(Inventory(b1Id, "EP-CAFE", quantity = 4, alertThreshold = 5, binLocation = "Étagère Épices")) // Alert (stock 4 <= threshold 5)

                    // Port (Warehouse)
                    database.erpDao().insertInventory(Inventory(b2Id, "TEL-IP15", quantity = 100, alertThreshold = 10, binLocation = "Palette 12"))
                    database.erpDao().insertInventory(Inventory(b2Id, "LAP-MACM3", quantity = 45, alertThreshold = 5, binLocation = "Palette 14"))
                    database.erpDao().insertInventory(Inventory(b2Id, "ACC-AIRPODS", quantity = 300, alertThreshold = 20, binLocation = "Palette 5"))
                    database.erpDao().insertInventory(Inventory(b2Id, "ACC-COQUE", quantity = 800, alertThreshold = 10, binLocation = "Palette 9"))
                    database.erpDao().insertInventory(Inventory(b2Id, "EP-CAFE", quantity = 250, alertThreshold = 10, binLocation = "Palette D3"))

                    // Dakar Plateaux
                    database.erpDao().insertInventory(Inventory(b3Id, "TEL-IP15", quantity = 5, alertThreshold = 2, binLocation = "Vitrine"))
                    database.erpDao().insertInventory(Inventory(b3Id, "ACC-AIRPODS", quantity = 2, alertThreshold = 4, binLocation = "Caisse")) // Alert

                    // Seed RBAC staffing with secure PIN codes
                    val uAdmin = User(username = "Admin Principal", passwordHash = "MErci0852421856!", role = "SUPER_ADMIN", assignedBoutiqueId = null, phoneNumber = "0782988769")
                    val uManagerB1 = User(username = "jean_gerant", passwordHash = "1234", role = "MANAGER", assignedBoutiqueId = b1Id, phoneNumber = "11111")
                    val uCashierB1 = User(username = "caissier_b1", passwordHash = "0000", role = "CASHIER", assignedBoutiqueId = b1Id, phoneNumber = "22222")
                    val uCashierB3 = User(username = "caissier_b3", passwordHash = "7777", role = "CASHIER", assignedBoutiqueId = b3Id, phoneNumber = "33333")

                    database.erpDao().insertUser(uAdmin)
                    database.erpDao().insertUser(uManagerB1)
                    database.erpDao().insertUser(uCashierB1)
                    database.erpDao().insertUser(uCashierB3)

                    // Pick default Admin user as initialized context
                    _selectedBoutiqueId.value = b1Id
                } else {
                    // Always make sure the correct SUPER_ADMIN user exists with phone "0782988769" and password "MErci0852421856!"
                    val existingMaster = database.erpDao().getUserByPhoneNumber("0782988769")
                    val masterUser = if (existingMaster == null) {
                        val m = User(
                            username = "Admin Principal",
                            passwordHash = "MErci0852421856!",
                            role = "SUPER_ADMIN",
                            assignedBoutiqueId = null,
                            phoneNumber = "0782988769",
                            isApproved = true
                        )
                        database.erpDao().insertUser(m)
                        m
                    } else {
                        if (existingMaster.passwordHash != "MErci0852421856!" || existingMaster.role != "SUPER_ADMIN") {
                            val corrected = existingMaster.copy(
                                username = "Admin Principal",
                                passwordHash = "MErci0852421856!",
                                role = "SUPER_ADMIN",
                                isApproved = true
                            )
                            database.erpDao().insertUser(corrected)
                            corrected
                        } else {
                            existingMaster
                        }
                    }

                    _selectedBoutiqueId.value = list.firstOrNull()?.id ?: 1L
                }
            }
            
            // Initialisation automatique de Firebase centralisé si configuré
            com.example.data.repository.FirebaseSyncManager.startFirebase(
                context = application,
                database = database,
                erpDao = database.erpDao(),
                scope = viewModelScope
            )

            // Start the background stock threshold monitoring service
            startThresholdMonitoring()
        }
    }

    // App View Methods
    fun setTab(tab: String) {
        _currentTab.value = tab
    }

    fun selectUser(user: User) {
        if (!user.isApproved) return
        _currentUser.value = user
        // Force corresponding boutique if restricted
        user.assignedBoutiqueId?.let { assignedId ->
            _selectedBoutiqueId.value = assignedId
        }
    }

    fun selectBoutique(id: Long) {
        val user = _currentUser.value
        // Security logic check: ONLY Super Admin can swap active working store context!
        if (user != null && user.role != "SUPER_ADMIN") return
        
        // Premium limitation: free users are pinned to the first boutique
        if (!_isPremium.value && boutiques.value.isNotEmpty()) {
            val firstBoutiqueId = boutiques.value.firstOrNull()?.id ?: 1L
            if (id != firstBoutiqueId) {
                // Rejection for free accounts (handled gracefully in UI)
                return
            }
        }
        _selectedBoutiqueId.value = id
    }

    // PO Cart logic
    fun addToCart(product: Product) {
        val cart = _posCart.value.toMutableMap()
        val currentQty = cart[product] ?: 0
        cart[product] = currentQty + 1
        _posCart.value = cart
        playBeepSound()
    }

    fun scanAndAddToCart(barcode: String, onSuccess: (Product) -> Unit, onError: (String) -> Unit) {
        val trimmed = barcode.trim()
        if (trimmed.isEmpty()) {
            onError(if (_currentLanguage.value == "en") "Empty barcode code!" else "Code-barre vide !")
            return
        }
        viewModelScope.launch {
            val product = database.erpDao().getProductByBarcode(trimmed)
            if (product == null) {
                onError(if (_currentLanguage.value == "en") "Product code '$trimmed' not found!" else "Code produit '$trimmed' introuvable !")
                return@launch
            }
            val activeBoutiqueId = _selectedBoutiqueId.value
            val inv = database.erpDao().getInventoryItem(activeBoutiqueId, product.barcode)
            val currentStock = inv?.quantity ?: 0
            val cart = _posCart.value.toMutableMap()
            val desiredQty = (cart[product] ?: 0) + 1
            if (currentStock < desiredQty) {
                val pName = product.name
                onError(
                    if (_currentLanguage.value == "en") 
                        "Insufficient stock for '$pName' (Only $currentStock items left)." 
                    else 
                        "Stock insuffisant pour '$pName' (Seulement $currentStock articles restants)."
                )
                return@launch
            }
            addToCart(product)
            onSuccess(product)
        }
    }

    fun removeFromCart(product: Product) {
        val cart = _posCart.value.toMutableMap()
        val currentQty = cart[product] ?: 0
        if (currentQty <= 1) {
            cart.remove(product)
        } else {
            cart[product] = currentQty - 1
        }
        _posCart.value = cart
        playBeepSound()
    }

    fun clearCart() {
        _posCart.value = emptyMap()
    }

    fun setDiscount(amount: Double) {
        _discount.value = maxOf(0.0, amount)
    }

    fun setPosClientName(name: String) {
        _posClientName.value = name
    }

    fun setPosClientPhone(phone: String) {
        _posClientPhone.value = phone
    }

    fun setPaymentMode(mode: String) {
        _posPaymentMode.value = mode
    }

    fun selectInvoiceForPdf(sale: Sale, items: List<SaleItem>) {
        _selectedInvoiceForPdf.value = Pair(sale, items)
    }

    fun loadAndSelectInvoicePdf(sale: Sale) {
        viewModelScope.launch {
            val items = database.erpDao().getSaleItemsForSale(sale.id)
            _selectedInvoiceForPdf.value = Pair(sale, items)
        }
    }

    fun closeInvoicePdf() {
        _selectedInvoiceForPdf.value = null
    }

    /**
     * Executes Checkout and outputs exact invoice number
     */
    fun checkoutPosCart(clientPhone: String? = null, onSuccess: (invoiceNo: String) -> Unit, onError: (String) -> Unit) {
        val cart = _posCart.value
        if (cart.isEmpty()) {
            onError("Le panier est vide")
            return
        }

        val user = _currentUser.value
        if (user == null) {
            onError("Aucun utilisateur connecté")
            return
        }

        val activeBoutiqueId = _selectedBoutiqueId.value
        val itemsList = cart.map { Pair(it.key, it.value) }

        viewModelScope.launch {
            try {
                // Validation: Ensure stock limits
                for ((product, requestedQty) in itemsList) {
                    val inv = database.erpDao().getInventoryItem(activeBoutiqueId, product.barcode)
                    val available = inv?.quantity ?: 0
                    if (available < requestedQty) {
                        onError("Stock de '${product.name}' insuffisant ($available disponibles, demandés : $requestedQty)")
                        return@launch
                    }
                }

                val saleId = repository.executeSale(
                    boutiqueId = activeBoutiqueId,
                    cashierId = user.id,
                    cashierName = user.username,
                    cashierRole = user.role,
                    clientName = _posClientName.value,
                    cartItems = itemsList,
                    discountAmount = _discount.value,
                    paymentMode = _posPaymentMode.value
                )

                if (saleId != -1L) {
                    val saleRecord = database.erpDao().getSaleById(saleId)
                    val itemsRecords = database.erpDao().getSaleItemsForSale(saleId)
                    if (saleRecord != null) {
                        _selectedInvoiceForPdf.value = Pair(saleRecord, itemsRecords)
                        playBeepNotification()
                        
                        // Push Auditable Sale Notification
                        val boutiqueName = database.erpDao().getBoutiqueById(activeBoutiqueId)?.name ?: "Boutique"
                        val totalQty = itemsList.sumOf { it.second }
                        val summaryText = itemsList.joinToString(", ") { "${it.second}x ${it.first.name}" }
                        addStockNotification(
                            title = "Vente POS : Sortie de Stock 🛒",
                            message = "Vente #${saleRecord.invoiceNumber} validée par ${user.username} (${user.role}) dans '$boutiqueName'. Articles vendus: $summaryText (-$totalQty pcs au stock)."
                        )
                        
                        // If Infobip SMS is active and client phone is supplied, send automated SMS receipt!
                        val finalPhone = if (!clientPhone.isNullOrBlank()) clientPhone else _posClientPhone.value
                        if (_infobipSmsActive.value && !finalPhone.isBlank()) {
                            val storeName = boutiqueName
                            val amtString = "%.2f".format(saleRecord.totalAmount)
                            val currencyStr = database.erpDao().getBoutiqueById(activeBoutiqueId)?.currency ?: "FCFA"
                            val smsMsg = if (_currentLanguage.value == "en") {
                                "Thank you for your purchase! Receipt #${saleRecord.invoiceNumber} from $storeName. Total: $amtString $currencyStr. Items: $summaryText."
                            } else {
                                "Merci pour votre achat ! Reçu #${saleRecord.invoiceNumber} chez $storeName. Total: $amtString $currencyStr. Articles: $summaryText."
                            }
                            sendInfobipSms(finalPhone, smsMsg)
                        }
                        
                        onSuccess(saleRecord.invoiceNumber)
                    } else {
                        onSuccess("Success")
                    }
                    clearCart()
                    setDiscount(0.0)
                    setPosClientName("")
                    setPosClientPhone("")
                    setPaymentMode("CASH")
                } else {
                    onError("Erreur d'écriture de la vente en base")
                }
            } catch (e: Exception) {
                onError("Erreur: ${e.message}")
            }
        }
    }

    // Catalog & Stock methods
    fun addProduct(barcode: String, name: String, desc: String, cat: String, pPrice: Double, sPrice: Double, quantityAtActive: Int, imageUrl: String? = null, brandName: String? = null, tags: String? = null) {
        viewModelScope.launch {
            val product = Product(barcode, name, desc, cat, pPrice, sPrice, imageUrl, brandName, tags)
            repository.saveProduct(product)

            val listBoutiques = database.erpDao().getAllBoutiquesFlow().firstOrNull() ?: emptyList()
            for (b in listBoutiques) {
                val initQty = if (b.id == _selectedBoutiqueId.value) quantityAtActive else 0
                val custom = Inventory(
                    boutiqueId = b.id,
                    productBarcode = barcode,
                    quantity = initQty,
                    alertThreshold = 10,
                    binLocation = "Vitrine"
                )
                repository.saveInventory(custom)
            }

            // Trigger Notification for new product referencing with initial stock
            val user = _currentUser.value
            val opName = user?.username ?: "Système"
            val opRole = user?.role ?: "ADMIN"
            val activeBId = _selectedBoutiqueId.value
            val boutiqueName = database.erpDao().getBoutiqueById(activeBId)?.name ?: "Boutique"
            addStockNotification(
                title = "Référencement Produit 📦",
                message = "L'opérateur $opName ($opRole) a enregistré le produit '$name' avec un stock initial de $quantityAtActive pcs dans '$boutiqueName' (Code-barres: $barcode)."
            )
        }
    }

    fun updateProductAndInventory(
        product: Product,
        name: String,
        description: String,
        category: String,
        purchasePrice: Double,
        sellPrice: Double,
        imageUrl: String?,
        inventory: Inventory,
        updatedQuantity: Int,
        updatedAlertThreshold: Int,
        updatedBinLocation: String,
        brandName: String? = null,
        tags: String? = null
    ) {
        viewModelScope.launch {
            val updatedProduct = product.copy(
                name = name,
                description = description,
                category = category,
                purchasePrice = purchasePrice,
                sellPrice = sellPrice,
                imageUrl = imageUrl,
                brandName = brandName,
                tags = tags
            )
            repository.saveProduct(updatedProduct)

            val updatedInv = inventory.copy(
                quantity = updatedQuantity,
                alertThreshold = updatedAlertThreshold,
                binLocation = updatedBinLocation
            )
            repository.saveInventory(updatedInv)
        }
    }

    fun quickRestockInventory(boutiqueId: Long, barcode: String, restockQty: Int, operatorName: String, operatorRole: String) {
        viewModelScope.launch {
            val existing = database.erpDao().getInventoryItem(boutiqueId, barcode)
            if (existing != null) {
                val newQty = existing.quantity + restockQty
                val updated = existing.copy(quantity = newQty)
                repository.saveInventory(updated)

                val movement = StockMovement(
                    sourceBoutiqueId = null,
                    targetBoutiqueId = boutiqueId,
                    productBarcode = barcode,
                    quantity = restockQty,
                    type = "ENTRY",
                    status = "RECEIVED",
                    timestamp = System.currentTimeMillis(),
                    notes = "Réapprovisionnement rapide automatique depuis le hub d'alertes",
                    operatorName = operatorName,
                    operatorRole = operatorRole
                )
                database.erpDao().insertStockMovement(movement)

                val prod = database.erpDao().getProductByBarcode(barcode)
                val pName = prod?.name ?: barcode
                val bName = database.erpDao().getBoutiqueById(boutiqueId)?.name ?: "Boutique #${boutiqueId}"

                addStockNotification(
                    title = "Réapprovisionnement Rapide ✅",
                    message = "L'opérateur $operatorName ($operatorRole) a réapprovisionné $restockQty pcs de '$pName' dans '$bName'. Nouveau stock : $newQty pcs."
                )
                triggerSingleStockCheck()
            }
        }
    }

    fun addBrand(name: String, logoUrl: String?, categoryName: String) {
        viewModelScope.launch {
            repository.saveBrand(Brand(name, logoUrl, categoryName))
        }
    }

    fun deleteBrand(brand: Brand) {
        viewModelScope.launch {
            repository.deleteBrand(brand)
        }
    }

    fun updateProfile(username: String, email: String?, bio: String?, photoUrl: String?) {
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            val updated = user.copy(
                username = username,
                email = email,
                bio = bio,
                photoUrl = photoUrl
            )
            repository.saveUser(updated)
            _currentUser.value = updated
        }
    }

    fun sendMessage(receiverId: Long?, text: String) {
        val sender = _currentUser.value ?: return
        viewModelScope.launch {
            val message = Message(
                senderId = sender.id,
                senderName = sender.username,
                receiverId = receiverId,
                text = text,
                timestamp = System.currentTimeMillis()
            )
            repository.saveMessage(message)
        }
    }

    fun deleteMessage(message: Message) {
        viewModelScope.launch {
            repository.deleteMessage(message)
        }
    }

    fun deleteProductAndInventory(product: Product, inventory: Inventory) {
        viewModelScope.launch {
            repository.deleteProduct(product)
            val listBoutiques = database.erpDao().getAllBoutiquesFlow().firstOrNull() ?: emptyList()
            for (b in listBoutiques) {
                database.erpDao().deleteInventory(b.id, product.barcode)
            }
        }
    }

    fun submitDirectStockAdjustment(barcode: String, quantity: Int, isEntry: Boolean, reasons: String) {
        val activeB = _selectedBoutiqueId.value
        val user = _currentUser.value
        val opName = user?.username ?: "Système"
        val opRole = user?.role ?: "ADMIN"
        viewModelScope.launch {
            repository.adjustInventory(activeB, barcode, quantity, isEntry, reasons, opName, opRole)
            
            // Rich Push Auditing
            val product = database.erpDao().getProductByBarcode(barcode)
            val pName = product?.name ?: barcode
            val bName = database.erpDao().getBoutiqueById(activeB)?.name ?: "Boutique"
            val typeText = if (isEntry) "Approvisionnement 📥" else "Ajustement (Sortie) 📤"
            val qtyPrefix = if (isEntry) "+" else "-"
            addStockNotification(
                title = "Flux Stock : $typeText",
                message = "L'opérateur $opName ($opRole) a effectué un ajustement de $qtyPrefix$quantity pcs pour le produit '$pName' dans la boutique '$bName'. Motif : $reasons"
            )
        }
    }

    fun requestLocalStockTransfer(targetBoutiqueId: Long, barcode: String, quantity: Int, memo: String, onStatus: (Boolean, String) -> Unit) {
        val srcB = _selectedBoutiqueId.value
        val user = _currentUser.value
        val opName = user?.username ?: "Système"
        val opRole = user?.role ?: "ADMIN"
        viewModelScope.launch {
            val stock = database.erpDao().getInventoryItem(srcB, barcode)
            val currentQty = stock?.quantity ?: 0
            if (currentQty < quantity) {
                onStatus(false, "Stock insuffisant dans la boutique source ($currentQty disponibles)")
                return@launch
            }
            val movementId = repository.createStockTransfer(srcB, targetBoutiqueId, barcode, quantity, memo, opName, opRole)
            if (movementId != -1L) {
                onStatus(true, "Transfert inter-boutique expédié vers le transit")
                
                // Rich Push Transfer Initiation
                val product = database.erpDao().getProductByBarcode(barcode)
                val pName = product?.name ?: barcode
                val srcBoutique = database.erpDao().getBoutiqueById(srcB)?.name ?: "Source"
                val targetBoutique = database.erpDao().getBoutiqueById(targetBoutiqueId)?.name ?: "Cible"
                addStockNotification(
                    title = "Transfert Expédié 🚚 (Sécurité)",
                    message = "L'opérateur $opName ($opRole) a initié le transfert de $quantity pcs de '$pName' depuis '$srcBoutique' vers '$targetBoutique'. Statut : Transit Encours."
                )
            } else {
                onStatus(false, "Erreur lors de l'expédition du transfert")
            }
        }
    }

    fun confirmTransferCompletion(movementId: Long) {
        val user = _currentUser.value
        val opName = user?.username ?: "Système"
        val opRole = user?.role ?: "ADMIN"
        viewModelScope.launch {
            val movement = database.erpDao().getStockMovementById(movementId)
            repository.confirmStockTransferReceipt(movementId, opName, opRole)
            
            if (movement != null) {
                val product = database.erpDao().getProductByBarcode(movement.productBarcode)
                val pName = product?.name ?: movement.productBarcode
                val srcBoutique = movement.sourceBoutiqueId?.let { database.erpDao().getBoutiqueById(it)?.name } ?: "Source"
                val targetBoutique = movement.targetBoutiqueId?.let { database.erpDao().getBoutiqueById(it)?.name } ?: "Destinataire"
                addStockNotification(
                    title = "Transfert Reçu ✅",
                    message = "L'opérateur $opName ($opRole) a validé et réceptionné avec succès ${movement.quantity} pcs de '$pName' à '$targetBoutique' (provenance : '$srcBoutique')."
                )
            }
        }
    }

    fun cancelTransferRequest(movementId: Long) {
        val user = _currentUser.value
        val opName = user?.username ?: "Système"
        val opRole = user?.role ?: "ADMIN"
        viewModelScope.launch {
            val movement = database.erpDao().getStockMovementById(movementId)
            repository.cancelStockTransfer(movementId, opName, opRole)
            
            if (movement != null) {
                val product = database.erpDao().getProductByBarcode(movement.productBarcode)
                val pName = product?.name ?: movement.productBarcode
                val srcBoutique = movement.sourceBoutiqueId?.let { database.erpDao().getBoutiqueById(it)?.name } ?: "Source"
                val targetBoutique = movement.targetBoutiqueId?.let { database.erpDao().getBoutiqueById(it)?.name } ?: "Transit"
                addStockNotification(
                    title = "Transfert Refusé / Annulé 🛑",
                    message = "L'opérateur $opName ($opRole) a rejeté ou annulé le transfert de ${movement.quantity} pcs de '$pName' destiné à '$targetBoutique'. Retour au stock de '$srcBoutique'."
                )
            }
        }
    }

    fun submitNewBoutique(name: String, addr: String, ph: String, curr: String, taxes: Double) {
        if (!_isPremium.value && boutiques.value.isNotEmpty()) {
            // Strict limitation of max 1 free boutique
            return
        }
        viewModelScope.launch {
            val bId = repository.saveBoutique(Boutique(name = name, address = addr, phone = ph, currency = curr, taxRate = taxes))
            // Pre-populate with exist item catalogs as 10 qty
            val productsList = database.erpDao().getAllProductsFlow().firstOrNull() ?: emptyList()
            for (p in productsList) {
                repository.saveInventory(Inventory(bId, p.barcode, quantity = 10, alertThreshold = 5))
            }
        }
    }

    fun addUser(
        username: String,
        passwordHash: String,
        role: String,
        assignedBoutiqueId: Long?,
        phoneNumber: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (username.isBlank() || passwordHash.isBlank()) {
            onError(translate("user_or_pass_empty"))
            return
        }
        viewModelScope.launch {
            val existing = database.erpDao().getUserByUsername(username)
            if (existing != null) {
                onError(if (_currentLanguage.value == "en") "Username already exists!" else "Ce nom d'utilisateur existe déjà !")
                return@launch
            }
            if (phoneNumber.isNotBlank()) {
                val existingPhone = database.erpDao().getUserByPhoneNumber(phoneNumber.trim())
                if (existingPhone != null) {
                    onError(if (_currentLanguage.value == "en") "Phone number already registered!" else "Ce numéro de téléphone est déjà enregistré pour un autre compte !")
                    return@launch
                }
            }
            val newUser = User(
                username = username,
                passwordHash = passwordHash,
                role = role,
                assignedBoutiqueId = if (role == "SUPER_ADMIN") null else assignedBoutiqueId,
                phoneNumber = phoneNumber.trim()
            )
            if (com.example.data.repository.FirebaseSyncManager.isInitialized.value) {
                com.example.data.repository.FirebaseSyncManager.registerFirebaseUser(
                    user = newUser,
                    onSuccess = {
                        viewModelScope.launch {
                            repository.saveUser(newUser)
                            onSuccess()
                        }
                    },
                    onError = {
                        onError(it)
                    }
                )
            } else {
                repository.saveUser(newUser)
                onSuccess()
            }
        }
    }

    fun loginWithPhoneAndPassword(
        phone: String,
        passwordHash: String,
        onSuccess: (User) -> Unit,
        onError: (String) -> Unit
    ) {
        val trimmedPhone = phone.trim()
        val trimmedPin = passwordHash.trim()
        if (trimmedPhone.isEmpty() || trimmedPin.isEmpty()) {
            onError(if (_currentLanguage.value == "en") "Phone and password/PIN are required!" else "Numéro de téléphone et mot de passe/PIN requis !")
            return
        }
        viewModelScope.launch {
            if (com.example.data.repository.FirebaseSyncManager.isInitialized.value) {
                com.example.data.repository.FirebaseSyncManager.loginFirebaseUser(
                    context = getApplication(),
                    phoneNumber = trimmedPhone,
                    passwordHash = trimmedPin,
                    onSuccess = { centralUser ->
                        viewModelScope.launch {
                            // Cache details from central database to local Room database
                            database.erpDao().insertUser(centralUser)
                            _currentUser.value = centralUser
                            centralUser.assignedBoutiqueId?.let { bId ->
                                _selectedBoutiqueId.value = bId
                            }
                            onSuccess(centralUser)
                        }
                    },
                    onError = { authError ->
                        // Offline or failover: query local cache Room DB
                        viewModelScope.launch {
                            val user = database.erpDao().getUserByPhoneNumber(trimmedPhone)
                            if (user != null && user.passwordHash == trimmedPin) {
                                if (!user.isApproved) {
                                    onError(if (_currentLanguage.value == "en") "Your account is deactivated." else "Ce compte est désactivé.")
                                    return@launch
                                }
                                _currentUser.value = user
                                user.assignedBoutiqueId?.let { bId ->
                                    _selectedBoutiqueId.value = bId
                                }
                                onSuccess(user)
                            } else {
                                onError("$authError (Local: Utilisateur introuvable)")
                            }
                        }
                    }
                )
            } else {
                val user = database.erpDao().getUserByPhoneNumber(trimmedPhone)
                if (user == null) {
                    onError(if (_currentLanguage.value == "en") "No account matching this phone!" else "Aucun compte associé à ce numéro !")
                    return@launch
                }
                if (user.passwordHash == trimmedPin) {
                    if (!user.isApproved) {
                        onError(if (_currentLanguage.value == "en") "Your account has been deactivated or is pending administrator approval." else "Ce compte est désactivé ou en attente de vérification par l'administrateur.")
                        return@launch
                    }
                    _currentUser.value = user
                    user.assignedBoutiqueId?.let { bId ->
                        _selectedBoutiqueId.value = bId
                    }
                    onSuccess(user)
                } else {
                    onError(if (_currentLanguage.value == "en") "Wrong PIN/password!" else "Mot de passe erroné !")
                }
            }
        }
    }

    fun checkPhoneExists(phone: String, onResult: (User?) -> Unit) {
        viewModelScope.launch {
            val user = database.erpDao().getUserByPhoneNumber(phone.trim())
            onResult(user)
        }
    }

    fun registerSuperAdminAndCompany(
        adminName: String,
        adminPostNom: String,
        adminPhone: String,
        adminPass: String,
        companyName: String,
        companyAddress: String,
        companyCurrency: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                // Save Boutique
                val bId = repository.saveBoutique(Boutique(
                    name = companyName,
                    address = companyAddress,
                    phone = adminPhone,
                    currency = companyCurrency,
                    taxRate = 18.0
                ))
                
                // Save User
                val usernameCombined = "$adminName $adminPostNom".trim()
                val user = User(
                    username = usernameCombined,
                    passwordHash = adminPass,
                    role = "SUPER_ADMIN",
                    assignedBoutiqueId = null,
                    phoneNumber = adminPhone.trim(),
                    isApproved = true
                )
                repository.saveUser(user)
                
                // Pre-populate with exist item catalogs
                val productsList = database.erpDao().getAllProductsFlow().firstOrNull() ?: emptyList()
                for (p in productsList) {
                    repository.saveInventory(Inventory(bId, p.barcode, quantity = 10, alertThreshold = 5))
                }
                
                // Auto login
                val registeredUser = database.erpDao().getUserByPhoneNumber(adminPhone.trim())
                if (registeredUser != null) {
                    _currentUser.value = registeredUser
                    _selectedBoutiqueId.value = bId
                }
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "Error during registration")
            }
        }
    }

    fun logout() {
        _currentUser.value = null
    }

    fun deleteUser(user: User) {
        viewModelScope.launch {
            database.erpDao().deleteUser(user)
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            toneGenerator?.release()
            toneGenerator = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
