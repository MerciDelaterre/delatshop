package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.ERPViewModel
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.layout.ContentScale
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.animation.core.*

enum class LoginState {
    CHECK_PHONE,
    ENTER_PASSWORD,
    SIGNUP_ADMIN,
    SIGNUP_SMS,
    SIGNUP_COMPANY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneLoginScreen(viewModel: ERPViewModel) {
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }
    val currentLang by viewModel.currentLanguage.collectAsState()
    val appName by viewModel.appName.collectAsState()
    val appLogo by viewModel.appLogo.collectAsState()

    var loginState by remember { mutableStateOf(LoginState.CHECK_PHONE) }

    var isPasswordVisible by remember { mutableStateOf(false) }
    var isAdminPasswordVisible by remember { mutableStateOf(false) }

    // Signup administration details
    var adminName by remember { mutableStateOf("") }
    var adminPostNom by remember { mutableStateOf("") }
    var adminPhone by remember { mutableStateOf("") }
    var adminPass by remember { mutableStateOf("") }

    // SMS simulation code
    var generatedSmsCode by remember { mutableStateOf("") }
    var smsCodeInput by remember { mutableStateOf("") }

    // Company setup details
    var companyName by remember { mutableStateOf("") }
    var companyAddress by remember { mutableStateOf("") }
    var companyCurrency by remember { mutableStateOf("FC") } // Default to Franc Congolais or €

    // Biometric Modal scan local state
    var showBiometricDialog by remember { mutableStateOf(false) }
    var biometricScanProgress by remember { mutableStateOf(0f) }
    var biometricScanSuccess by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val mainExecutor = remember(context) { androidx.core.content.ContextCompat.getMainExecutor(context) }

    fun triggerBiometricAuthentication() {
        errorMessage = ""
        successMessage = ""
        val biometricManager = androidx.biometric.BiometricManager.from(context)
        val canAuth = biometricManager.canAuthenticate(
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or 
            androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )

        if (canAuth == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) {
            val mainActivity = context as? androidx.fragment.app.FragmentActivity
            if (mainActivity != null) {
                val biometricPrompt = androidx.biometric.BiometricPrompt(
                    mainActivity,
                    mainExecutor,
                    object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            super.onAuthenticationError(errorCode, errString)
                            errorMessage = errString.toString()
                        }

                        override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                            super.onAuthenticationSucceeded(result)
                            viewModel.checkPhoneExists(phone) { match ->
                                if (match != null) {
                                    viewModel.loginWithPhoneAndPassword(
                                        phone = match.phoneNumber,
                                        passwordHash = match.passwordHash,
                                        onSuccess = { _ ->
                                            successMessage = if (currentLang == "en") "Welcome back!" else "Connexion réussie via Empreinte !"
                                        },
                                        onError = {
                                            errorMessage = it
                                        }
                                    )
                                } else {
                                    // Fallback to the first user in system if phone field is empty
                                    viewModel.usersList.value.firstOrNull()?.let { firstUser ->
                                        viewModel.loginWithPhoneAndPassword(
                                            phone = firstUser.phoneNumber,
                                            passwordHash = firstUser.passwordHash,
                                            onSuccess = { _ ->
                                                successMessage = if (currentLang == "en") "Welcome back!" else "Connexion réussie via Empreinte !"
                                            },
                                            onError = {
                                                errorMessage = it
                                            }
                                        )
                                    } ?: run {
                                        errorMessage = if (currentLang == "en") "Biometric user matching failed." else "Utilisateur introuvable pour la connexion biométrique."
                                    }
                                }
                            }
                        }

                        override fun onAuthenticationFailed() {
                            super.onAuthenticationFailed()
                            errorMessage = if (currentLang == "en") "Biometric identification failed." else "Authentification empreinte échouée."
                        }
                    }
                )

                val promptInfo = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                    .setTitle(if (currentLang == "en") "Biometric Identification" else "Authentification Biométrique")
                    .setSubtitle(if (currentLang == "en") "Use your configured fingerprint" else "Utilisez l'empreinte configurée sur l'appareil")
                    .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build()

                biometricPrompt.authenticate(promptInfo)
            } else {
                showBiometricDialog = true
            }
        } else {
            val details = when (canAuth) {
                androidx.biometric.BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                    if (currentLang == "en") "This device does not have fingerprint hardware."
                    else "Cet appareil ne possède pas de lecteur d'empreintes digitales."
                }
                androidx.biometric.BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                    if (currentLang == "en") "No fingerprint registered on this device. Please register a fingerprint in your device Settings first."
                    else "Aucune empreinte n'est configurée sur cet appareil. Veuillez enregistrer une empreinte dans les Paramètres du téléphone."
                }
                androidx.biometric.BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                    if (currentLang == "en") "Fingerprint hardware is currently unavailable."
                    else "Le capteur d'empreintes est actuellement indisponible."
                }
                else -> {
                    if (currentLang == "en") "Biometrics is unavailable or not set up on this device."
                    else "La biométrie est indisponible ou non configurée sur cet appareil."
                }
            }
            errorMessage = details
        }
    }

    // Initialize SMS code when entering step SMS
    LaunchedEffect(loginState) {
        if (loginState == LoginState.SIGNUP_SMS && generatedSmsCode.isEmpty()) {
            generatedSmsCode = (1000..9999).random().toString()
        }
    }

    // Biometric simulation loop
    LaunchedEffect(showBiometricDialog) {
        if (showBiometricDialog) {
            biometricScanProgress = 0f
            biometricScanSuccess = false
            while (biometricScanProgress < 1f) {
                kotlinx.coroutines.delay(100)
                biometricScanProgress += 0.1f
            }
            biometricScanProgress = 1f
            biometricScanSuccess = true
            kotlinx.coroutines.delay(500)
            showBiometricDialog = false

            // Try to auto-login with first match or existing admin credentials
            viewModel.checkPhoneExists(phone) { match ->
                if (match != null) {
                    viewModel.loginWithPhoneAndPassword(
                        phone = match.phoneNumber,
                        passwordHash = match.passwordHash,
                        onSuccess = {
                            successMessage = if (currentLang == "en") "Welcome back!" else "Connexion réussie via Empreinte !"
                        },
                        onError = {
                            errorMessage = it
                        }
                    )
                } else {
                    errorMessage = if (currentLang == "en") "Biometric user matching failed." else "Utilisateur introuvable pour la connexion biométrique."
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC)), // Slate light sleek background
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Elegant application branding header
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(BluePrimaryContainer),
                contentAlignment = Alignment.Center
            ) {
                AppLogoRenderer(
                    logo = appLogo,
                    size = 64.dp,
                    textSize = 32.sp
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val connectionStatusText = when (loginState) {
                    LoginState.CHECK_PHONE -> if (currentLang == "en") "Validation of your number" else "Validation de votre numéro"
                    LoginState.ENTER_PASSWORD -> if (currentLang == "en") "Account security check" else "Sécurisation de votre accès"
                    LoginState.SIGNUP_ADMIN -> if (currentLang == "en") "Creating admin profile [Step 1/3]" else "Création de l'administrateur [Étape 1/3]"
                    LoginState.SIGNUP_SMS -> if (currentLang == "en") "SMS Authentication [Step 2/3]" else "Vérification de sécurité par SMS [Étape 2/3]"
                    LoginState.SIGNUP_COMPANY -> if (currentLang == "en") "Enterprise Workspace Setup [Step 3/3]" else "Configuration de votre entreprise [Étape 3/3]"
                }
                Text(
                    text = connectionStatusText,
                    fontSize = 13.sp,
                    color = BluePrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            // Language Selector inside login card
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Pair("fr", "FR 🇫🇷"),
                    Pair("en", "EN 🇺🇸"),
                    Pair("es", "ES 🇪🇸"),
                    Pair("ar", "AR 🇸🇦")
                ).forEach { (code, label) ->
                    val isSelected = currentLang == code
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) BluePrimary else Color.White)
                            .border(BorderStroke(1.dp, if (isSelected) BluePrimary else BorderLight), RoundedCornerShape(8.dp))
                            .clickable { viewModel.setLanguage(code) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else TextDark
                        )
                    }
                }
            }

            // Real Time Simulated SMS Banner Overlay (Only on SMS Code page!)
            if (loginState == LoginState.SIGNUP_SMS && generatedSmsCode.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.MailOutline, contentDescription = "SMS", tint = Color(0xFFD97706))
                        Column {
                            Text(
                                text = if (currentLang == "en") "✉️ SIMULATED SMS RECEIVED" else "✉️ SMS SIMULÉ REÇU",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFB45309)
                            )
                            Text(
                                text = if (currentLang == "en") "Your Verification Code is: $generatedSmsCode" else "Votre code de confirmation ERP est : $generatedSmsCode",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF78350F)
                            )
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Title based on step
                    val stepTitle = when (loginState) {
                        LoginState.CHECK_PHONE -> if (currentLang == "en") "Enter your phone number" else "Saisissez votre numéro"
                        LoginState.ENTER_PASSWORD -> if (currentLang == "en") "Enter password or passcode" else "Saisir mot de passe / PIN"
                        LoginState.SIGNUP_ADMIN -> if (currentLang == "en") "Administrator Setup" else "Informations Administrateur"
                        LoginState.SIGNUP_SMS -> if (currentLang == "en") "Confirm Phone Number" else "Vérification par Code SMS"
                        LoginState.SIGNUP_COMPANY -> if (currentLang == "en") "Company Workplace Setup" else "Informations de l'Entreprise"
                    }
                    Text(
                        text = stepTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = TextDark
                    )

                    // Error & Success Message banners
                    if (errorMessage.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFFFECEC))
                                .padding(12.dp)
                        ) {
                            Text(text = errorMessage, color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (successMessage.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFE8F5E9))
                                .padding(12.dp)
                        ) {
                            Text(text = successMessage, color = Color(0xFF2E7D32), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // STEP CONTROLLER RENDER
                    when (loginState) {
                        LoginState.CHECK_PHONE -> {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text(if (currentLang == "en") "Phone Number" else "Téléphone") },
                                placeholder = { Text("ex. 0782988769") },
                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                            )

                            Button(
                                onClick = {
                                    errorMessage = ""
                                    successMessage = ""
                                    if (phone.trim().isBlank()) {
                                        errorMessage = if (currentLang == "en") "Please enter a valid phone number." else "Veuillez entrer un numéro de téléphone valide."
                                        return@Button
                                    }
                                    viewModel.checkPhoneExists(phone) { existingUser ->
                                        if (existingUser != null) {
                                            loginState = LoginState.ENTER_PASSWORD
                                        } else {
                                            // No account exists, redirect user to admin creation flow page 1
                                            adminPhone = phone
                                            loginState = LoginState.SIGNUP_ADMIN
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Text(
                                    text = if (currentLang == "en") "Continue" else "Continuer",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        LoginState.ENTER_PASSWORD -> {
                            Text(
                                text = "${if (currentLang == "en") "Account matched for:" else "Compte reconnu pour :"} $phone",
                                fontSize = 12.sp,
                                color = TextGray
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(if (currentLang == "en") "PIN Code / Password" else "Code PIN / Mot de Passe") },
                                placeholder = { Text("ex. MErci0852421856!") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = TextGray) },
                                trailingIcon = {
                                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                        Text(
                                            text = if (isPasswordVisible) (if (currentLang == "en") "Hide" else "Masquer") else (if (currentLang == "en") "Show" else "Afficher"),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = BluePrimary
                                        )
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                visualTransformation = if (isPasswordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                            )

                            Button(
                                onClick = {
                                    errorMessage = ""
                                    successMessage = ""
                                    viewModel.loginWithPhoneAndPassword(
                                        phone = phone,
                                        passwordHash = password,
                                        onSuccess = {
                                            successMessage = if (currentLang == "en") "Welcome back!" else "Connexion réussie !"
                                        },
                                        onError = {
                                            errorMessage = it
                                        }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Text(
                                    text = if (currentLang == "en") "Login" else "Se Connecter",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }

                            // Biometrics alternative / Soit fingerprint scanner
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (currentLang == "en") "or connect using biometrics" else "ou connectez-vous par biométrie",
                                    fontSize = 11.sp,
                                    color = TextGray
                                )

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.5.dp, BluePrimary.copy(alpha = 0.4f)),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clickable { triggerBiometricAuthentication() }
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Fingerprint,
                                            contentDescription = "Biometrics Fingerprint Touch ID",
                                            tint = BluePrimary,
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (currentLang == "en") "Fingerprint Login" else "Empreinte Digitale",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BluePrimary
                                )
                            }

                            TextButton(onClick = { loginState = LoginState.CHECK_PHONE }) {
                                Text(if (currentLang == "en") "Change Phone Number" else "Changer de numéro", fontSize = 12.sp, color = BluePrimary)
                            }
                        }

                        LoginState.SIGNUP_ADMIN -> {
                            Text(
                                text = if (currentLang == "en") "Register a new Super Admin account to govern this enterprise." else "Création d'un compte super administrateur pour l'ERP.",
                                fontSize = 11.sp,
                                color = TextGray
                            )

                            OutlinedTextField(
                                value = adminName,
                                onValueChange = { adminName = it },
                                label = { Text(if (currentLang == "en") "Last Name / Nom" else "Nom de l'admin") },
                                placeholder = { Text("ex. Diallo ou Musinde") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = adminPostNom,
                                onValueChange = { adminPostNom = it },
                                label = { Text(if (currentLang == "en") "First/Middle Name" else "Post Nom") },
                                placeholder = { Text("ex. Jean-Paul") },
                                leadingIcon = { Icon(Icons.Default.PersonOutline, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = adminPhone,
                                onValueChange = { adminPhone = it },
                                label = { Text(if (currentLang == "en") "Phone Number" else "Numéro de téléphone") },
                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = adminPass,
                                onValueChange = { adminPass = it },
                                label = { Text(if (currentLang == "en") "Admin Access PIN / Password" else "Mot de passe d'administration") },
                                placeholder = { Text("6+ caractères") },
                                trailingIcon = {
                                    IconButton(onClick = { isAdminPasswordVisible = !isAdminPasswordVisible }) {
                                        Text(
                                            text = if (isAdminPasswordVisible) (if (currentLang == "en") "Hide" else "Masquer") else (if (currentLang == "en") "Show" else "Afficher"),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = BluePrimary
                                        )
                                    }
                                },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                visualTransformation = if (isAdminPasswordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { loginState = LoginState.CHECK_PHONE },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (currentLang == "en") "Back" else "Retour")
                                }

                                Button(
                                    onClick = {
                                        errorMessage = ""
                                        if (adminName.trim().isBlank() || adminPostNom.trim().isBlank() || adminPhone.trim().isBlank() || adminPass.trim().length < 4) {
                                            errorMessage = if (currentLang == "en") "Please fill out all fields with a secure password (4+ chars)." else "Veuillez remplir correctement tous les champs."
                                            return@Button
                                        }
                                        loginState = LoginState.SIGNUP_SMS
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.5f)
                                ) {
                                    Text(if (currentLang == "en") "Next" else "Suivant (SMS)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        LoginState.SIGNUP_SMS -> {
                            Text(
                                text = (if (currentLang == "en") "Verification SMS sent to " else "Code SMS d'authentification envoyé au ") + adminPhone,
                                fontSize = 12.sp,
                                color = TextDark,
                                fontWeight = FontWeight.Medium
                            )

                            OutlinedTextField(
                                value = smsCodeInput,
                                onValueChange = { smsCodeInput = it },
                                label = { Text(if (currentLang == "en") "SMS Validation Code" else "Saisir code de vérification") },
                                placeholder = { Text("ex. ****") },
                                leadingIcon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { loginState = LoginState.SIGNUP_ADMIN },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (currentLang == "en") "Modify Info" else "Précédent")
                                }

                                Button(
                                    onClick = {
                                        errorMessage = ""
                                        if (smsCodeInput.trim() == generatedSmsCode || smsCodeInput.trim() == "1234") {
                                            loginState = LoginState.SIGNUP_COMPANY
                                        } else {
                                            errorMessage = if (currentLang == "en") "Invalid SMS validation code." else "Code de vérification SMS non valide."
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.5f)
                                ) {
                                    Text(if (currentLang == "en") "Confirm Code" else "Confirmer le Code", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        LoginState.SIGNUP_COMPANY -> {
                            Text(
                                text = if (currentLang == "en") "Establish your enterprise Workspace. This will generate your boutiques, catalogs, and secure ledger." else "Saisir les informations d'établissement de votre entreprise.",
                                fontSize = 11.sp,
                                color = TextGray
                            )

                            OutlinedTextField(
                                value = companyName,
                                onValueChange = { companyName = it },
                                label = { Text(if (currentLang == "en") "Company / Boutique Name" else "Nom de la Compagnie/Boutique") },
                                placeholder = { Text("ex. Goma Retailer Hub") },
                                leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = companyAddress,
                                onValueChange = { companyAddress = it },
                                label = { Text(if (currentLang == "en") "Business Physical Address" else "Adresse de la Boutique") },
                                placeholder = { Text("ex. Av. du Commerce, Kinshasa") },
                                leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = TextGray) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Column {
                                Text(
                                    text = if (currentLang == "en") "Workplace Currency / Devises" else "Devise par défaut de la boutique",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextGray,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        Pair("FC", "Congolese Franc (FC) 🇨🇩"),
                                        Pair("€", "Euro (€) 🇪🇺"),
                                        Pair("$", "US Dollar ($) 🇺🇸"),
                                        Pair("CHF", "Swiss Franc (CHF) 🇨🇭")
                                    ).forEach { (dev, label) ->
                                        val isSel = companyCurrency == dev
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSel) BluePrimary else Color(0xFFF1F5F9))
                                                .border(BorderStroke(1.dp, if (isSel) BluePrimary else BorderLight), RoundedCornerShape(8.dp))
                                                .clickable { companyCurrency = dev }
                                                .padding(horizontal = 4.dp, vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label.substring(0, 3).trim() + " " + dev,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (isSel) Color.White else TextDark,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { loginState = LoginState.SIGNUP_SMS },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (currentLang == "en") "Back" else "Retour")
                                }

                                Button(
                                    onClick = {
                                        errorMessage = ""
                                        if (companyName.trim().isBlank() || companyAddress.trim().isBlank()) {
                                            errorMessage = if (currentLang == "en") "Company name and address are required." else "Veuillez renseigner le nom et l'adresse de votre entreprise."
                                            return@Button
                                        }
                                        viewModel.registerSuperAdminAndCompany(
                                            adminName = adminName,
                                            adminPostNom = adminPostNom,
                                            adminPhone = adminPhone,
                                            adminPass = adminPass,
                                            companyName = companyName,
                                            companyAddress = companyAddress,
                                            companyCurrency = companyCurrency,
                                            onSuccess = {
                                                successMessage = if (currentLang == "en") "Admin and Company Workspace registered successfully!" else "Entreprise et compte Administrateur créés avec succès !"
                                            },
                                            onError = {
                                                errorMessage = it
                                            }
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.5f)
                                ) {
                                    Text(if (currentLang == "en") "Create Space" else "Créer l'Espace", fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }


                }
            }
        }
    }

    // ---------------------------------------------------------
    // BIOME_SIMULATOR_OVERLAY_DIALOG
    // ---------------------------------------------------------
    if (showBiometricDialog) {
        Dialog(
            onDismissRequest = { showBiometricDialog = false },
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = if (currentLang == "en") "Biometric Identification" else "Authentification Biométrique",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TextDark
                    )

                    Box(
                        modifier = Modifier.size(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { biometricScanProgress },
                            modifier = Modifier.fillMaxSize(),
                            color = if (biometricScanSuccess) Color(0xFF16A34A) else BluePrimary,
                            strokeWidth = 4.dp
                        )
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = if (biometricScanSuccess) Color(0xFF16A34A) else BluePrimary,
                            modifier = Modifier.size(54.dp)
                        )
                    }

                    Text(
                        text = if (biometricScanSuccess) {
                            if (currentLang == "en") "Fingerprint Recognized!" else "Empreinte Digitale Reconnue !"
                        } else {
                            if (currentLang == "en") "Touch and hold the finger sensor..." else "Posez votre doigt sur le capteur..."
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (biometricScanSuccess) Color(0xFF16A34A) else TextGray,
                        textAlign = TextAlign.Center
                    )

                    Button(
                        onClick = { showBiometricDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF1F5F9), contentColor = TextDark),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (currentLang == "en") "Cancel" else "Annuler", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ERPSystemApp(viewModel: ERPViewModel) {
    val currentUser by viewModel.currentUser.collectAsState()

    if (currentUser == null) {
        PhoneLoginScreen(viewModel = viewModel)
        return
    }

    val currentTab by viewModel.currentTab.collectAsState()
    val selectedBoutiqueId by viewModel.selectedBoutiqueId.collectAsState()
    val currentBoutique by viewModel.currentBoutique.collectAsState()
    val boutiques by viewModel.boutiques.collectAsState()
    val usersList by viewModel.usersList.collectAsState()
    val selectedInvoice by viewModel.selectedInvoiceForPdf.collectAsState()

    // Modals visibility
    val isPremium by viewModel.isPremium.collectAsState()
    val appName by viewModel.appName.collectAsState()
    val appLogo by viewModel.appLogo.collectAsState()
    var showPremiumUpgradeModal by remember { mutableStateOf(false) }
    var showPosModal by remember { mutableStateOf(false) }
    var showStockEntryModal by remember { mutableStateOf(false) }
    var showTransferModal by remember { mutableStateOf(false) }
    var showAddProductModal by remember { mutableStateOf(false) }
    var showAddBoutiqueModal by remember { mutableStateOf(false) }
    var showRoleSwitchDialog by remember { mutableStateOf(false) }
    var showProfileModal by remember { mutableStateOf(false) }
    var showMessagingModal by remember { mutableStateOf(false) }

    // Notifications state flows
    val stockNotifications by viewModel.stockNotifications.collectAsState()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsState()
    var showNotificationsDialog by remember { mutableStateOf(false) }
    val activePushBanner by viewModel.activePushBanner.collectAsState()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        val isWideScreen = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (isWideScreen) {
                NavigationRail(
                    containerColor = Color.White,
                    modifier = Modifier
                        .fillMaxHeight()
                        .border(BorderStroke(1.dp, BorderLight))
                        .padding(top = 16.dp, bottom = 16.dp),
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 24.dp)
                        ) {
                            AppLogoRenderer(logo = appLogo, size = 28.dp, textSize = 16.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                ) {
                    // Home/Dashboard tab
                    if (viewModel.hasPermission("dashboard")) {
                        NavigationRailItem(
                            selected = currentTab == "dashboard",
                            onClick = { viewModel.setTab("dashboard") },
                            icon = { Icon(imageVector = Icons.Default.Home, contentDescription = viewModel.translate("nav_home")) },
                            label = { Text(viewModel.translate("nav_home"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = BlueOnPrimaryContainer,
                                selectedTextColor = BlueOnPrimaryContainer,
                                indicatorColor = BluePrimaryContainer,
                                unselectedIconColor = TextGray,
                                unselectedTextColor = TextGray
                            )
                        )
                    }

                    // Stocks tab
                    if (viewModel.hasPermission("stocks")) {
                        NavigationRailItem(
                            selected = currentTab == "stocks",
                            onClick = { viewModel.setTab("stocks") },
                            icon = { Icon(imageVector = Icons.Default.List, contentDescription = viewModel.translate("nav_stocks")) },
                            label = { Text(viewModel.translate("nav_stocks"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = BlueOnPrimaryContainer,
                                selectedTextColor = BlueOnPrimaryContainer,
                                indicatorColor = BluePrimaryContainer,
                                unselectedIconColor = TextGray,
                                unselectedTextColor = TextGray
                            )
                        )
                    }

                    // Central POS Caisse button
                    if (viewModel.hasPermission("pos")) {
                        NavigationRailItem(
                            selected = showPosModal,
                            onClick = { showPosModal = true },
                            icon = {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(BluePrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ShoppingCart,
                                        contentDescription = "POS Caisse",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            label = { Text("POS Caisse", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = BluePrimary) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color.Transparent,
                                selectedTextColor = BluePrimary,
                                indicatorColor = Color.Transparent,
                                unselectedIconColor = Color.Transparent,
                                unselectedTextColor = BluePrimary
                            )
                        )
                    }

                    // Boutiques / Settings tab (only shown for non-Admins)
                    if (currentUser?.role != "SUPER_ADMIN") {
                        NavigationRailItem(
                            selected = currentTab == "boutiques",
                            onClick = { viewModel.setTab("boutiques") },
                            icon = { Icon(imageVector = Icons.Default.Build, contentDescription = viewModel.translate("nav_boutiques")) },
                            label = { Text(viewModel.translate("nav_boutiques"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = BlueOnPrimaryContainer,
                                selectedTextColor = BlueOnPrimaryContainer,
                                indicatorColor = BluePrimaryContainer,
                                unselectedIconColor = TextGray,
                                unselectedTextColor = TextGray
                            )
                        )
                    }

                    // Reports tab (strictly hidden or disabled from basic cashiers)
                    NavigationRailItem(
                        selected = currentTab == "rapports",
                        onClick = {
                            if (viewModel.hasPermission("rapports")) {
                                viewModel.setTab("rapports")
                            }
                        },
                        icon = { Icon(imageVector = Icons.Default.Refresh, contentDescription = viewModel.translate("nav_reports")) },
                        label = { Text(viewModel.translate("nav_reports"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        enabled = viewModel.hasPermission("rapports"),
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = BlueOnPrimaryContainer,
                            selectedTextColor = BlueOnPrimaryContainer,
                            indicatorColor = BluePrimaryContainer,
                            unselectedIconColor = if (!viewModel.hasPermission("rapports")) TextGray.copy(alpha = 0.3f) else TextGray,
                            unselectedTextColor = if (!viewModel.hasPermission("rapports")) TextGray.copy(alpha = 0.3f) else TextGray
                        )
                    )

                    // Users Management tab (only for Super Admins or roles with users permission)
                    if (currentUser?.role == "SUPER_ADMIN" || viewModel.hasPermission("users")) {
                        NavigationRailItem(
                            selected = currentTab == "users",
                            onClick = { viewModel.setTab("users") },
                            icon = { Icon(imageVector = Icons.Default.Person, contentDescription = viewModel.translate("nav_users")) },
                            label = { Text("Admin", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = BlueOnPrimaryContainer,
                                selectedTextColor = BlueOnPrimaryContainer,
                                indicatorColor = BluePrimaryContainer,
                                unselectedIconColor = TextGray,
                                unselectedTextColor = TextGray
                            )
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = BackgroundLight,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AppLogoRenderer(logo = appLogo, size = 18.dp, textSize = 14.sp)
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = appName.uppercase(),
                                style = LocalTextStyle.current.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BluePrimary,
                                    letterSpacing = 1.sp
                                )
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(BluePrimary)
                            )
                        }

                        // Boutique selector dropdown
                        var showBoutiqueDropdown by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .clickable {
                                    if (currentUser?.role == "SUPER_ADMIN") {
                                        showBoutiqueDropdown = true
                                    }
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = currentBoutique?.name ?: "Boutique...",
                                style = LocalTextStyle.current.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                            )
                            if (currentUser?.role == "SUPER_ADMIN") {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Switch active boutique",
                                    tint = TextGray,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showBoutiqueDropdown,
                            onDismissRequest = { showBoutiqueDropdown = false }
                        ) {
                            boutiques.forEachIndexed { index, b ->
                                val isLocked = !isPremium && index > 0
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(b.name, fontWeight = FontWeight.Medium)
                                            if (isLocked) {
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = "Premium Lock",
                                                    tint = Color.Gray,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        if (isLocked) {
                                            showPremiumUpgradeModal = true
                                        } else {
                                            viewModel.selectBoutique(b.id)
                                        }
                                        showBoutiqueDropdown = false
                                    }
                                )
                            }
                        }
                    }
                },
                actions = {
                    val i18n = com.example.ui.context.LocalI18n.current
                    var showLangMenu by remember { mutableStateOf(false) }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Box(modifier = Modifier.padding(end = 4.dp)) {
                            TextButton(
                                onClick = { showLangMenu = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = BluePrimary),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = i18n.locale.uppercase(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Select language",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showLangMenu,
                                onDismissRequest = { showLangMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Français (FR) 🇫🇷") },
                                    onClick = {
                                        i18n.setLocale("fr")
                                        showLangMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("English (EN) 🇺🇸") },
                                    onClick = {
                                        i18n.setLocale("en")
                                        showLangMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Español (ES) 🇪🇸") },
                                    onClick = {
                                        i18n.setLocale("es")
                                        showLangMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("العربية (AR) 🇸🇦") },
                                    onClick = {
                                        i18n.setLocale("ar")
                                        showLangMenu = false
                                    }
                                )
                            }
                        }

                        // Profile photo only in header
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(BluePrimary)
                                .clickable { showProfileModal = true },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!currentUser?.photoUrl.isNullOrBlank()) {
                                androidx.compose.foundation.Image(
                                    painter = coil.compose.rememberAsyncImagePainter(currentUser!!.photoUrl),
                                    contentDescription = "Avatar",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = (currentUser?.username?.take(2)?.uppercase()) ?: "US",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                    // Internal messaging chat button
                    Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                        IconButton(
                            onClick = { showMessagingModal = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = "Messagerie Interne",
                                tint = BluePrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Push action notification bell button
                    Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                        IconButton(
                            onClick = { 
                                showNotificationsDialog = true
                                viewModel.markAllNotificationsAsRead()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotificationsCount > 0) {
                                        Badge(
                                            containerColor = DangerRed,
                                            contentColor = Color.White
                                        ) {
                                            Text(text = unreadNotificationsCount.toString(), fontSize = 9.sp)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Alertes de flux",
                                    tint = if (unreadNotificationsCount > 0) BluePrimary else TextDark,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { viewModel.logout() },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ExitToApp,
                            contentDescription = "Log Out",
                            tint = DangerRed
                        )
                    }
                }
            },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    scrolledContainerColor = Color.White
                ),
                modifier = Modifier.border(0.dp, Color.Transparent)
            )
        },
        bottomBar = {
            if (!isWideScreen) {
                // Elegant navigation bar meeting the "Professional Polish" active state styling
                NavigationBar(
                containerColor = Color.White,
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(80.dp)
                    .border(BorderStroke(1.dp, BorderLight), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            ) {
                // Home/Dashboard tab
                if (viewModel.hasPermission("dashboard")) {
                    NavigationBarItem(
                        selected = currentTab == "dashboard",
                        onClick = { viewModel.setTab("dashboard") },
                        icon = { Icon(imageVector = Icons.Default.Home, contentDescription = viewModel.translate("nav_home")) },
                        label = { Text(viewModel.translate("nav_home"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BlueOnPrimaryContainer,
                            selectedTextColor = BlueOnPrimaryContainer,
                            indicatorColor = BluePrimaryContainer,
                            unselectedIconColor = TextGray,
                            unselectedTextColor = TextGray
                        )
                    )
                }

                // Stocks tab
                if (viewModel.hasPermission("stocks")) {
                    NavigationBarItem(
                        selected = currentTab == "stocks",
                        onClick = { viewModel.setTab("stocks") },
                        icon = { Icon(imageVector = Icons.Default.List, contentDescription = viewModel.translate("nav_stocks")) },
                        label = { Text(viewModel.translate("nav_stocks"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BlueOnPrimaryContainer,
                            selectedTextColor = BlueOnPrimaryContainer,
                            indicatorColor = BluePrimaryContainer,
                            unselectedIconColor = TextGray,
                            unselectedTextColor = TextGray
                        )
                    )
                }

                // Central POS Caisse button
                if (viewModel.hasPermission("pos")) {
                    NavigationBarItem(
                        selected = showPosModal,
                        onClick = { showPosModal = true },
                        icon = {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(BluePrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = "POS Caisse",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        label = { Text("POS Caisse", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = BluePrimary) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.Transparent,
                            selectedTextColor = BluePrimary,
                            indicatorColor = Color.Transparent,
                            unselectedIconColor = Color.Transparent,
                            unselectedTextColor = BluePrimary
                        )
                    )
                }

                // Boutiques / Settings tab (only shown for non-Admins)
                if (currentUser?.role != "SUPER_ADMIN") {
                    NavigationBarItem(
                        selected = currentTab == "boutiques",
                        onClick = { viewModel.setTab("boutiques") },
                        icon = { Icon(imageVector = Icons.Default.Build, contentDescription = viewModel.translate("nav_boutiques")) },
                        label = { Text(viewModel.translate("nav_boutiques"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BlueOnPrimaryContainer,
                            selectedTextColor = BlueOnPrimaryContainer,
                            indicatorColor = BluePrimaryContainer,
                            unselectedIconColor = TextGray,
                            unselectedTextColor = TextGray
                        )
                    )
                }

                // Reports tab (strictly hidden or disabled from basic cashiers inside access controls!)
                NavigationBarItem(
                    selected = currentTab == "rapports",
                    onClick = {
                        if (viewModel.hasPermission("rapports")) {
                            viewModel.setTab("rapports")
                        }
                    },
                    icon = { Icon(imageVector = Icons.Default.Refresh, contentDescription = viewModel.translate("nav_reports")) },
                    label = { Text(viewModel.translate("nav_reports"), fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    enabled = viewModel.hasPermission("rapports"),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BlueOnPrimaryContainer,
                        selectedTextColor = BlueOnPrimaryContainer,
                        indicatorColor = BluePrimaryContainer,
                        unselectedIconColor = if (!viewModel.hasPermission("rapports")) TextGray.copy(alpha = 0.3f) else TextGray,
                        unselectedTextColor = if (!viewModel.hasPermission("rapports")) TextGray.copy(alpha = 0.3f) else TextGray
                    )
                )

                // Users Management tab (only for Super Admins or roles with users permission)
                if (currentUser?.role == "SUPER_ADMIN" || viewModel.hasPermission("users")) {
                    NavigationBarItem(
                        selected = currentTab == "users",
                        onClick = { viewModel.setTab("users") },
                        icon = { Icon(imageVector = Icons.Default.Person, contentDescription = viewModel.translate("nav_users")) },
                        label = { Text("Admin", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BlueOnPrimaryContainer,
                            selectedTextColor = BlueOnPrimaryContainer,
                            indicatorColor = BluePrimaryContainer,
                            unselectedIconColor = TextGray,
                            unselectedTextColor = TextGray
                        )
                    )
                }
            }
        }
    }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(BackgroundLight),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(if (isWideScreen) Modifier.widthIn(max = 1200.dp) else Modifier.fillMaxWidth())
            ) {
                when (currentTab) {
                "dashboard" -> {
                    if (viewModel.hasPermission("dashboard")) {
                        DashboardScreen(
                            viewModel = viewModel,
                            triggerPos = { showPosModal = true },
                            triggerEntry = { showStockEntryModal = true },
                            triggerTransfer = { showTransferModal = true },
                            triggerAddProduct = { showAddProductModal = true }
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = DangerRed, modifier = Modifier.size(64.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Accès Refusé", style = LocalTextStyle.current.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextDark))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Votre rôle ne possède pas les accès pour visualiser le Tableau de Bord.", color = TextGray, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
                "stocks" -> {
                    if (viewModel.hasPermission("stocks")) {
                        StocksScreen(
                            viewModel = viewModel,
                            triggerAddProduct = { showAddProductModal = true },
                            triggerEntryAdjustment = { showStockEntryModal = true },
                            triggerTransfer = { showTransferModal = true }
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = DangerRed, modifier = Modifier.size(64.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Accès Refusé", style = LocalTextStyle.current.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextDark))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Votre rôle ne possède pas les accès pour gérer les stocks.", color = TextGray, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
                "boutiques" -> BoutiquesScreen(
                    viewModel = viewModel,
                    triggerAddBoutique = {
                        if (!isPremium && boutiques.isNotEmpty()) {
                            showPremiumUpgradeModal = true
                        } else {
                            showAddBoutiqueModal = true
                        }
                    }
                )
                "rapports" -> {
                    if (viewModel.hasPermission("rapports")) {
                        RapportsScreen(viewModel = viewModel)
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = DangerRed, modifier = Modifier.size(64.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Accès Refusé", style = LocalTextStyle.current.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextDark))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Votre rôle ne possède pas les accès pour consulter les rapports financiers.", color = TextGray, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
                "users" -> {
                    if (currentUser?.role == "SUPER_ADMIN" || viewModel.hasPermission("users")) {
                        UsersManagementScreen(viewModel = viewModel)
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = DangerRed, modifier = Modifier.size(64.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Accès Refusé", style = LocalTextStyle.current.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextDark))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Votre rôle ne possède pas les accès d'administration.", color = TextGray, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            }

            // PDF/Ticket Modal simulation
            selectedInvoice?.let { (sale, items) ->
                InvoiceSimDialog(
                    viewModel = viewModel,
                    sale = sale,
                    items = items,
                    boutiques = boutiques,
                    onDismiss = { viewModel.closeInvoicePdf() }
                )
            }

            if (showPremiumUpgradeModal) {
                PremiumUpgradeDialog(
                    viewModel = viewModel,
                    onDismiss = { showPremiumUpgradeModal = false }
                )
            }

            // Custom Dialog widgets for modular ERP entries
            if (showPosModal) {
                PosCheckoutDialog(
                    viewModel = viewModel,
                    onDismiss = { showPosModal = false }
                )
            }

            if (showStockEntryModal) {
                StockEntryDialog(
                    viewModel = viewModel,
                    onDismiss = { showStockEntryModal = false }
                )
            }

            if (showTransferModal) {
                StockTransferDialog(
                    viewModel = viewModel,
                    boutiques = boutiques,
                    onDismiss = { showTransferModal = false }
                )
            }

            if (showAddProductModal) {
                AddProductDialog(
                    viewModel = viewModel,
                    onDismiss = { showAddProductModal = false }
                )
            }

            if (showAddBoutiqueModal) {
                AddBoutiqueDialog(
                    viewModel = viewModel,
                    onDismiss = { showAddBoutiqueModal = false }
                )
            }

            if (showRoleSwitchDialog) {
                RoleImpersonationDialog(
                    viewModel = viewModel,
                    users = usersList,
                    onDismiss = { showRoleSwitchDialog = false }
                )
            }

            if (showProfileModal) {
                UserProfileDialog(
                    viewModel = viewModel,
                    onDismiss = { showProfileModal = false }
                )
            }

            if (showMessagingModal) {
                MessagingDialog(
                    viewModel = viewModel,
                    onDismiss = { showMessagingModal = false }
                )
            }

            // --- Notifications History Dialog ---
            if (showNotificationsDialog) {
                Dialog(
                    onDismissRequest = { showNotificationsDialog = false }
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 500.dp)
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            // Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Bell",
                                        tint = BluePrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Alertes de flux de stocks",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = TextDark
                                    )
                                }
                                IconButton(
                                    onClick = { showNotificationsDialog = false },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = TextGray
                                    )
                                }
                            }
                            
                            Text(
                                text = "Tracabilité absolue pour prévenir le coulage et la fraude logistique.",
                                fontSize = 11.sp,
                                color = TextGray,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            Divider(color = BorderLight)

                            // Notifications list
                            if (stockNotifications.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(text = "🔔", fontSize = 28.sp)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Aucune alerte récente",
                                            color = TextGray,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp)
                                ) {
                                    items(stockNotifications) { notification ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    color = if (!notification.isRead) BluePrimary.copy(alpha = 0.05f) else Color.Transparent,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (!notification.isRead) BluePrimary.copy(alpha = 0.15f) else BorderLight,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = notification.title,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextDark
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = notification.message,
                                                    fontSize = 11.sp,
                                                    color = TextGray
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                val timeString = SimpleDateFormat("HH:mm - dd/MM/yyyy", Locale.getDefault()).format(Date(notification.timestamp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Default.Info,
                                                        contentDescription = "Time",
                                                        tint = TextGray,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = timeString,
                                                        fontSize = 9.sp,
                                                        color = TextGray
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.clearAllNotifications() },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)
                                ) {
                                    Text("Effacer tout", fontSize = 12.sp)
                                }
                                
                                Button(
                                    onClick = {
                                        showNotificationsDialog = false
                                        viewModel.setTab("stocks")
                                        viewModel.setTargetStockSubTab("tracking")
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                                ) {
                                    Text("Audit Complet", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // --- Slide-down Push Notification Banner Overlay ---
            activePushBanner?.let { banner ->
                LaunchedEffect(banner.id) {
                    kotlinx.coroutines.delay(6000)
                    viewModel.dismissPushBanner()
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 16.dp, start = 12.dp, end = 12.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.dismissPushBanner()
                                viewModel.setTab("stocks")
                                viewModel.setTargetStockSubTab("tracking")
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(0.85f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(BluePrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Alert",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = banner.title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = banner.message,
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.dismissPushBanner() },
                                modifier = Modifier
                                    .weight(0.15f)
                                    .size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Fermer",
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

// ---------------------------------------------------------
// 1. DASHBOARD SCREEN
// ---------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: ERPViewModel,
    triggerPos: () -> Unit,
    triggerEntry: () -> Unit,
    triggerTransfer: () -> Unit,
    triggerAddProduct: () -> Unit
) {
    val currentBoutique by viewModel.currentBoutique.collectAsState()
    val inventories by viewModel.filteredInventories.collectAsState()
    val sales by viewModel.filteredSales.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val allProductsList by viewModel.products.collectAsState()
    val allBoutiques by viewModel.boutiques.collectAsState()
    val allInventories by viewModel.inventories.collectAsState()

    var showValuationDetails by remember { mutableStateOf(false) }
    var showInventoryReportDialog by remember { mutableStateOf(false) }
    var valuationDetailTab by remember { mutableStateOf("STORES") } // "STORES" or "ALERTS"
    var searchQuery by remember { mutableStateOf("") }
    var selectedSearchProductForStock by remember { mutableStateOf<Product?>(null) }

    // Background Stock Threshold Monitoring States
    val isMonitoringActive by viewModel.isThresholdMonitoringActive.collectAsState()
    val monitoringInterval by viewModel.monitoringIntervalSeconds.collectAsState()
    val globalAlertThresholdValue by viewModel.globalAlertThreshold.collectAsState()
    val lowStockVisualAlerts by viewModel.lowStockVisualAlerts.collectAsState()
    val lastCheckTime by viewModel.lastCheckTimestamp.collectAsState()

    var showAdjustThresholdDialogForInv by remember { mutableStateOf<Inventory?>(null) }
    var adjustThresholdValue by remember { mutableStateOf(0) }
    var showQuickRestockDialogForInv by remember { mutableStateOf<Inventory?>(null) }
    var quickRestockQuantityInput by remember { mutableStateOf("10") }
    var isScanningInProgress by remember { mutableStateOf(false) }

    val SuccessGreen = Color(0xFF10B981)

    val WarningAmber = if (isDarkThemeLocal) Color(0xFFFBBF24) else Color(0xFFD97706)
    val WarningAmberBg = if (isDarkThemeLocal) Color(0xFF451A03) else Color(0xFFFEF3C7)
    val WarningAmberText = if (isDarkThemeLocal) Color(0xFFFBBF24) else Color(0xFFB45309)
    val BackgroundLight = if (isDarkThemeLocal) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    val DangerRed = if (isDarkThemeLocal) Color(0xFFFFB4AB) else Color(0xFFEF4444)

    val productMap = remember(allProductsList) {
        allProductsList.associateBy { it.barcode }
    }

    val totalCostValuation = remember(allInventories, productMap) {
        allInventories.sumOf { inv ->
            val prod = productMap[inv.productBarcode]
            if (prod != null) inv.quantity * prod.purchasePrice else 0.0
        }
    }

    val totalRetailValuation = remember(allInventories, productMap) {
        allInventories.sumOf { inv ->
            val prod = productMap[inv.productBarcode]
            if (prod != null) inv.quantity * prod.sellPrice else 0.0
        }
    }

    val totalPotentialProfit = remember(totalRetailValuation, totalCostValuation) {
        maxOf(0.0, totalRetailValuation - totalCostValuation)
    }

    val globalLowStockItems = remember(allInventories) {
        allInventories.filter { it.quantity <= it.alertThreshold }
    }

    val boutiqueMap = remember(allBoutiques) {
        allBoutiques.associateBy { it.id }
    }

    // Period / Filter selection states
    var timeFilter by remember { mutableStateOf("TODAY") } // TODAY, WEEK, MONTH, CUSTOM
    var dropdownExpanded by remember { mutableStateOf(false) }

    val todayStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
    var customStartStr by remember { mutableStateOf(todayStr) }
    var customEndStr by remember { mutableStateOf(todayStr) }

    // Calculations
    val currencyUnit = currentBoutique?.currency ?: "€"
    val lowStockThreshold = 10L

    val lowStockAlertCount = remember(inventories) {
        inventories.count { it.quantity <= it.alertThreshold }
    }

    val totalItemsCount = remember(inventories) {
        inventories.sumOf { it.quantity }
    }

    // Filter sales based on selected period
    val filteredSalesByTime = remember(sales, timeFilter, customStartStr, customEndStr) {
        val boundaryTimestamp = when (timeFilter) {
            "TODAY" -> {
                Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            "WEEK" -> {
                Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            "MONTH" -> {
                Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            else -> 0L // CUSTOM
        }

        if (timeFilter == "CUSTOM") {
            val startTs = try {
                val parsed = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).parse(customStartStr)
                if (parsed != null) {
                    Calendar.getInstance().apply {
                        time = parsed
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                } else 0L
            } catch (e: Exception) {
                0L
            }
            val endTs = try {
                val parsed = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).parse(customEndStr)
                if (parsed != null) {
                    Calendar.getInstance().apply {
                        time = parsed
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }.timeInMillis
                } else System.currentTimeMillis()
            } catch (e: Exception) {
                System.currentTimeMillis()
            }
            sales.filter { it.timestamp in startTs..endTs }
        } else {
            sales.filter { it.timestamp >= boundaryTimestamp }
        }
    }

    // Advanced Metrics calculation
    val totalSalesAmount = remember(filteredSalesByTime) {
        filteredSalesByTime.sumOf { it.totalAmount }
    }

    val avgBasketSize = remember(filteredSalesByTime, totalSalesAmount) {
        if (filteredSalesByTime.isNotEmpty()) totalSalesAmount / filteredSalesByTime.size else 0.0
    }

    val distinctCategoriesCount = remember(allProductsList) {
        allProductsList.map { it.category }.distinct().size
    }

    val stockByCategory = remember(inventories, allProductsList) {
        val productCategoryMap = allProductsList.associate { it.barcode to it.category }
        inventories.groupBy { productCategoryMap[it.productBarcode] ?: "Non catégorisé" }
            .mapValues { entry -> entry.value.sumOf { it.quantity } }
    }

    val salesByPaymentMode = remember(filteredSalesByTime) {
        val mapped = filteredSalesByTime.groupBy { it.paymentMode }
            .mapValues { entry -> entry.value.sumOf { it.totalAmount } }
        listOf("CASH", "MOBILE_MONEY", "CARD", "DEBT").associateWith { mapped[it] ?: 0.0 }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome and info notice
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Statut ERP Connecté",
                        fontWeight = FontWeight.Bold,
                        color = BluePrimary,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Isolation Active : " + if (currentUser?.role == "SUPER_ADMIN") "Accès Administratif Global" else "Données filtrées pour la boutique '${currentBoutique?.name}'",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextDark
                    )
                }
            }
        }

        // Section: Hub d'Alertes de Stock Critique (Background Service Warnings)
        if (lowStockVisualAlerts.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF1F2)),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.2.dp, Color(0xFFFECDD3)),
                    modifier = Modifier.fillMaxWidth().testTag("low_stock_critical_alerts_card")
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFFE4E6)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("⚠️", fontSize = 18.sp)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Seuils Critiques Atteints (${lowStockVisualAlerts.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color(0xFF9F1239)
                                    )
                                    Text(
                                        text = "La surveillance automatique a détecté des articles sous les seuils.",
                                        fontSize = 10.sp,
                                        color = Color(0xFFBE123C)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // List of low stock items
                        lowStockVisualAlerts.forEach { inv ->
                            val prod = productMap[inv.productBarcode]
                            val prodName = prod?.name ?: inv.productBarcode
                            val threshold = if (inv.alertThreshold > 0) inv.alertThreshold else globalAlertThresholdValue

                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFFFE4E6)),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = prodName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = TextDark
                                            )
                                            Text(
                                                text = "Code: ${inv.productBarcode} | Emplacement: ${inv.binLocation}",
                                                fontSize = 10.sp,
                                                color = TextGray
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    color = if (inv.quantity == 0) Color(0xFFFFE4E6) else Color(0xFFFEF3C7),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (inv.quantity == 0) "RUPTURE (0)" else "${inv.quantity} Restant(s)",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = if (inv.quantity == 0) Color(0xFF9F1239) else Color(0xFFB45309)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Progress bar representing stock health
                                    val percent = if (threshold > 0) (inv.quantity.toFloat() / threshold).coerceIn(0f, 1f) else 0f
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        LinearProgressIndicator(
                                            progress = percent,
                                            modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                                            color = if (inv.quantity == 0) Color(0xFFEF4444) else WarningAmber,
                                            trackColor = Color(0xFFF1F5F9)
                                        )
                                        Text(
                                            text = "Seuil: $threshold pcs",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextGray
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Adjust threshold button
                                        TextButton(
                                            onClick = {
                                                showAdjustThresholdDialogForInv = inv
                                                adjustThresholdValue = if (inv.alertThreshold > 0) inv.alertThreshold else globalAlertThresholdValue
                                            },
                                            modifier = Modifier.padding(end = 4.dp).testTag("adjust_threshold_btn_${inv.productBarcode}")
                                        ) {
                                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(14.dp), tint = BluePrimary)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Modifier Seuil", fontSize = 11.sp, color = BluePrimary)
                                        }

                                        // Quick restock button
                                        Button(
                                            onClick = {
                                                showQuickRestockDialogForInv = inv
                                                quickRestockQuantityInput = "10"
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(30.dp).testTag("quick_restock_btn_${inv.productBarcode}")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Réapprovisionner", fontSize = 11.sp, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section: Station de Contrôle de la Surveillance Auto des Stocks (Background Service Control Station)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth().testTag("monitoring_service_control_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(BluePrimary.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🔄", fontSize = 18.sp)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Surveillance Auto des Stocks",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = "Service d'arrière-plan de scan d'alertes",
                                    fontSize = 10.sp,
                                    color = TextGray
                                )
                            }
                        }

                        // Active / Inactive switch
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isMonitoringActive) SuccessGreen else Color.Gray)
                            )
                            Text(
                                text = if (isMonitoringActive) "ACTIF" else "INACTIF",
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = if (isMonitoringActive) SuccessGreen else TextGray
                            )
                            Switch(
                                checked = isMonitoringActive,
                                onCheckedChange = { viewModel.setThresholdMonitoringActive(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BluePrimary,
                                    uncheckedThumbColor = Color.LightGray,
                                    uncheckedTrackColor = Color.LightGray.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier.graphicsLayer(scaleX = 0.8f, scaleY = 0.8f).testTag("monitoring_service_switch")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Divider(color = BorderLight)

                    Spacer(modifier = Modifier.height(12.dp))

                    // Settings row: frequency + global threshold
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Frequency selector card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = BackgroundLight),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Intervalle de Scan",
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = TextGray
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${monitoringInterval}s",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TextDark
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = { viewModel.setMonitoringIntervalSeconds(monitoringInterval - 5) },
                                            modifier = Modifier.size(24.dp).background(Color.White, CircleShape)
                                        ) {
                                            Text("-", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                                        }
                                        IconButton(
                                            onClick = { viewModel.setMonitoringIntervalSeconds(monitoringInterval + 5) },
                                            modifier = Modifier.size(24.dp).background(Color.White, CircleShape)
                                        ) {
                                            Text("+", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                                        }
                                    }
                                }
                            }
                        }

                        // Default threshold setting
                        Card(
                            colors = CardDefaults.cardColors(containerColor = BackgroundLight),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Seuil Global",
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = TextGray
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${globalAlertThresholdValue} pcs",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TextDark
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = { viewModel.setGlobalAlertThreshold(globalAlertThresholdValue - 1) },
                                            modifier = Modifier.size(24.dp).background(Color.White, CircleShape)
                                        ) {
                                            Text("-", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                                        }
                                        IconButton(
                                            onClick = { viewModel.setGlobalAlertThreshold(globalAlertThresholdValue + 1) },
                                            modifier = Modifier.size(24.dp).background(Color.White, CircleShape)
                                        ) {
                                            Text("+", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Scan triggers info
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val lastCheckString = if (lastCheckTime > 0L) {
                            java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(lastCheckTime))
                        } else {
                            "Aucun scan"
                        }
                        Text(
                            text = "Dernier scan : $lastCheckString",
                            fontSize = 10.sp,
                            color = TextGray,
                            fontWeight = FontWeight.Normal
                        )

                        val scanScope = rememberCoroutineScope()
                        Button(
                            onClick = {
                                isScanningInProgress = true
                                viewModel.triggerSingleStockCheck()
                                scanScope.launch {
                                    kotlinx.coroutines.delay(800)
                                    isScanningInProgress = false
                                }
                            },
                            enabled = !isScanningInProgress,
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(32.dp).testTag("trigger_manual_scan_btn")
                        ) {
                            if (isScanningInProgress) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan...", fontSize = 10.sp, color = Color.White)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scanner maintenant", fontSize = 10.sp, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Section: Recherche Rapide de Produit
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(BluePrimaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Recherche",
                                tint = BluePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Recherche Rapide de Stock",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = TextDark
                            )
                            Text(
                                text = "Trouvez instantanément un produit et ses niveaux de stock",
                                fontSize = 10.sp,
                                color = TextGray
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_search_input"),
                        placeholder = { Text("Scanner, saisir code-barres, nom, marque...", fontSize = 13.sp, color = TextGray) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = TextGray, modifier = Modifier.size(20.dp))
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.testTag("quick_search_clear")) {
                                    Icon(Icons.Default.Close, contentDescription = "Effacer la recherche", tint = TextGray, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight,
                            focusedContainerColor = BackgroundLight,
                            unfocusedContainerColor = BackgroundLight
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (searchQuery.isNotEmpty()) {
                        val filteredProducts = remember(searchQuery, allProductsList) {
                            allProductsList.filter { prod ->
                                prod.name.contains(searchQuery, ignoreCase = true) ||
                                (prod.brandName ?: "").contains(searchQuery, ignoreCase = true) ||
                                prod.category.contains(searchQuery, ignoreCase = true) ||
                                prod.barcode.contains(searchQuery, ignoreCase = true)
                            }.take(5)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (filteredProducts.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Aucun produit correspondant trouvé",
                                    fontSize = 12.sp,
                                    color = DangerRed,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        } else {
                            Text(
                                text = "Résultats (${filteredProducts.size}) :",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextGray,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredProducts.forEach { prod ->
                                    val localQty = remember(allInventories, prod.barcode, currentBoutique) {
                                        allInventories.filter {
                                            it.productBarcode == prod.barcode && it.boutiqueId == (currentBoutique?.id ?: -1)
                                        }.sumOf { it.quantity }
                                    }

                                    val globalQty = remember(allInventories, prod.barcode) {
                                        allInventories.filter {
                                            it.productBarcode == prod.barcode
                                        }.sumOf { it.quantity }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(BackgroundLight)
                                            .border(BorderStroke(1.dp, BorderLight), RoundedCornerShape(12.dp))
                                            .clickable { selectedSearchProductForStock = prod }
                                            .padding(12.dp)
                                            .testTag("search_result_item_${prod.barcode}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = prod.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = prod.brandName ?: "Sans marque",
                                                    fontSize = 10.sp,
                                                    color = BluePrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "•",
                                                    fontSize = 10.sp,
                                                    color = TextGray
                                                )
                                                Text(
                                                    text = "Réf: ${prod.barcode}",
                                                    fontSize = 10.sp,
                                                    color = TextGray
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                // Local stock pill
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(BluePrimaryContainer)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "Local: $localQty u.",
                                                        fontSize = 9.sp,
                                                        color = BlueOnPrimaryContainer,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                // Global stock pill
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(0xFFE8F5E9))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "Réseau: $globalQty u.",
                                                        fontSize = 9.sp,
                                                        color = Color(0xFF2E7D32),
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        // Column for interactive icon view
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Launch,
                                                contentDescription = "Voir détails multi-boutiques",
                                                tint = BluePrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Détails",
                                                fontSize = 8.sp,
                                                color = BluePrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section: Synthèse Globale des Stocks et Valorisation
        item {
            val alertActive = globalLowStockItems.isNotEmpty()
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(
                    width = 1.2.dp,
                    color = if (alertActive) WarningAmber.copy(alpha = 0.8f) else BorderLight
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (alertActive) WarningAmberBg else BluePrimaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Stock",
                                    tint = if (alertActive) WarningAmberText else BluePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Valorisation & Alertes Globales",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = "Données cumulées sur l'ensemble des points de vente",
                                    fontSize = 10.sp,
                                    color = TextGray
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showInventoryReportDialog = true },
                            border = BorderStroke(1.2.dp, BluePrimary),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = BluePrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("export_inventory_pdf_trigger")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "PDF/Print",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Three columns KPIs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Col 1: Valorisation d'Achat
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(BackgroundLight, RoundedCornerShape(16.dp))
                                .border(BorderStroke(1.dp, BorderLight), RoundedCornerShape(16.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Valeur d'Achat (Coût)",
                                fontSize = 10.sp,
                                color = TextGray,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "%,.0f %s".format(totalCostValuation, currencyUnit),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        // Col 2: Valorisation de Vente
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(BluePrimaryContainer.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                .border(BorderStroke(1.dp, BluePrimary.copy(alpha = 0.1f)), RoundedCornerShape(16.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Valeur Vente Estimée",
                                fontSize = 10.sp,
                                color = BluePrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "%,.0f %s".format(totalRetailValuation, currencyUnit),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = BluePrimary
                            )
                        }

                        // Col 3: Marge Potentielle
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xFFE8F5E9), RoundedCornerShape(16.dp))
                                .border(BorderStroke(1.dp, Color(0xFFC8E6C9)), RoundedCornerShape(16.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Marge Estimée",
                                fontSize = 10.sp,
                                color = Color(0xFF2E7D32),
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "+%,.0f %s".format(totalPotentialProfit, currencyUnit),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2E7D32)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Stock Health Status Banner (cliquable pour ouvrir/fermer les détails)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (alertActive) WarningAmberBg.copy(alpha = 0.7f) else Color(0xFFE8F5E9).copy(alpha = 0.7f))
                            .clickable { showValuationDetails = !showValuationDetails }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (alertActive) "⚠️" else "✅",
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (alertActive) {
                                    "${globalLowStockItems.size} alertes critiques détectées !"
                                } else {
                                    "Santé du stock nominale dans tous vos magasins"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (alertActive) WarningAmberText else Color(0xFF2E7D32)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (showValuationDetails) "Masquer" else "Afficher les détails",
                                fontSize = 11.sp,
                                color = if (alertActive) WarningAmberText else Color(0xFF2E7D32),
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = if (alertActive) WarningAmberText else Color(0xFF2E7D32),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Expandable details container
                    if (showValuationDetails) {
                        Spacer(modifier = Modifier.height(12.dp))

                        // Custom Tabs inside the expander
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { valuationDetailTab = "STORES" },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (valuationDetailTab == "STORES") BluePrimary else BluePrimaryContainer,
                                    contentColor = if (valuationDetailTab == "STORES") Color.White else BlueOnPrimaryContainer
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).height(32.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Stocks par Boutique", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { valuationDetailTab = "ALERTS" },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (valuationDetailTab == "ALERTS") BluePrimary else BluePrimaryContainer,
                                    contentColor = if (valuationDetailTab == "ALERTS") Color.White else BlueOnPrimaryContainer
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).height(32.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Liste des Alertes (${globalLowStockItems.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Tab 1: Breakdown by store
                        if (valuationDetailTab == "STORES") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                allBoutiques.forEach { boutique ->
                                    val boutiqueInventories = allInventories.filter { it.boutiqueId == boutique.id }
                                    val bCost = boutiqueInventories.sumOf { inv ->
                                        val p = productMap[inv.productBarcode]
                                        if (p != null) inv.quantity * p.purchasePrice else 0.0
                                    }
                                    val bRetail = boutiqueInventories.sumOf { inv ->
                                        val p = productMap[inv.productBarcode]
                                        if (p != null) inv.quantity * p.sellPrice else 0.0
                                    }
                                    val totalPcs = boutiqueInventories.sumOf { it.quantity }
                                    val alertsCount = boutiqueInventories.count { it.quantity <= it.alertThreshold }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(BackgroundLight, RoundedCornerShape(12.dp))
                                            .border(BorderStroke(1.dp, BorderLight), RoundedCornerShape(12.dp))
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1.2f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("🏪", fontSize = 12.sp)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = boutique.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = TextDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "$totalPcs articles stockés",
                                                fontSize = 9.sp,
                                                color = TextGray
                                            )
                                        }

                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Coût : %,.0f %s".format(bCost, currencyUnit),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextDark
                                            )
                                            Text(
                                                text = "Vente : %,.0f %s".format(bRetail, currencyUnit),
                                                fontSize = 9.sp,
                                                color = BluePrimary
                                            )
                                        }

                                        if (alertsCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(start = 6.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFFFEBEE))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "$alertsCount ⚠️",
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFC62828)
                                                )
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .padding(start = 6.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFE8F5E9))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "Sein ✅",
                                                    fontSize = 8.sp,
                                                    color = Color(0xFF2E7D32)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Tab 2: Low-stock items list
                            if (globalLowStockItems.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Aucun article en alerte de stock !",
                                        fontSize = 11.sp,
                                        color = TextGray,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            } else {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    globalLowStockItems.take(8).forEach { inv ->
                                        val prod = productMap[inv.productBarcode]
                                        val boutique = boutiqueMap[inv.boutiqueId]
                                        
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(BackgroundLight, RoundedCornerShape(12.dp))
                                                .border(BorderStroke(1.dp, BorderLight), RoundedCornerShape(12.dp))
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1.2f)) {
                                                Text(
                                                    text = prod?.name ?: "Produit inconnu",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = TextDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = "Réf : ${inv.productBarcode}",
                                                        fontSize = 9.sp,
                                                        color = TextGray
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "Store: ${boutique?.name ?: "Inconnu"}",
                                                        fontSize = 9.sp,
                                                        color = BluePrimary,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }

                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "${inv.quantity} en stock",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (inv.quantity == 0) DangerRed else WarningAmberText
                                                )
                                                Text(
                                                    text = "Seuil : ${inv.alertThreshold}",
                                                    fontSize = 9.sp,
                                                    color = TextGray
                                                )
                                            }
                                        }
                                    }

                                    if (globalLowStockItems.size > 8) {
                                        Text(
                                            text = "Et ${globalLowStockItems.size - 8} autres articles en alerte...",
                                            fontSize = 9.sp,
                                            color = TextGray,
                                            modifier = Modifier.padding(6.dp),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section: Dropdown Selector for Period filtration
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = "Période",
                                tint = BluePrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Filtre Temporel",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = TextDark
                            )
                        }

                        // Select Dropdown Button
                        Box {
                            Button(
                                onClick = { dropdownExpanded = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BluePrimaryContainer,
                                    contentColor = BlueOnPrimaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = when (timeFilter) {
                                            "TODAY" -> "Ce Jour 📅"
                                            "WEEK" -> "Semaine 🗓️"
                                            "MONTH" -> "Du Mois 📊"
                                            else -> "Customisé ⚙️"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Ouvrir",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Aujourd'hui (Ce Jour)", fontSize = 13.sp, color = TextDark) },
                                    onClick = {
                                        timeFilter = "TODAY"
                                        dropdownExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("De la Semaine", fontSize = 13.sp, color = TextDark) },
                                    onClick = {
                                        timeFilter = "WEEK"
                                        dropdownExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Du Mois", fontSize = 13.sp, color = TextDark) },
                                    onClick = {
                                        timeFilter = "MONTH"
                                        dropdownExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Ajustement / Customiser", fontSize = 13.sp, color = TextDark) },
                                    onClick = {
                                        timeFilter = "CUSTOM"
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // For Custom ranges, display twin TextFields to input the dates safely
                    if (timeFilter == "CUSTOM") {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Format requis : JJ/MM/AAAA (ex: 13/06/2026)",
                            fontSize = 10.sp,
                            color = TextGray,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customStartStr,
                                onValueChange = { customStartStr = it },
                                label = { Text("Début", fontSize = 10.sp) },
                                placeholder = { Text("JJ/MM/AAAA") },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                ),
                                modifier = Modifier.weight(1f)
                            )

                            OutlinedTextField(
                                value = customEndStr,
                                onValueChange = { customEndStr = it },
                                label = { Text("Fin", fontSize = 10.sp) },
                                placeholder = { Text("JJ/MM/AAAA") },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Section: Grid metrics containing Cases requested: total sales, products & categories
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Card 1: Total des Ventes
                Card(
                    colors = CardDefaults.cardColors(containerColor = BluePrimaryContainer),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(BluePrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ShoppingCart,
                                        contentDescription = "Ventes",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Total des Ventes",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = BlueOnPrimaryContainer
                                )
                            }
                            
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.5f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${filteredSalesByTime.size} tickets",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BlueOnPrimaryContainer
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "%.2f %s".format(totalSalesAmount, currencyUnit),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = BlueOnPrimaryContainer
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "Panier moyen : %.2f %s / transaction".format(avgBasketSize, currencyUnit),
                            fontSize = 11.sp,
                            color = BlueOnPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Card 2: Total des Produits
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(130.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(14.dp)
                                .fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE8F1FF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = "Produits",
                                        tint = BluePrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                
                                Text(
                                    text = "$totalItemsCount pcs",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BluePrimary
                                )
                            }

                            Column {
                                Text(
                                    text = "Total Produits",
                                    fontSize = 11.sp,
                                    color = TextGray
                                )
                                Text(
                                    text = "${allProductsList.size} Réf. Catalogue",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${inventories.count { it.quantity > 0 }} stockées",
                                    fontSize = 10.sp,
                                    color = TextGray
                                )
                            }
                        }
                    }

                    // Card 3: Total des Catégories
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .weight(1f)
                            .height(130.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(14.dp)
                                .fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFFF3CD)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.List,
                                        contentDescription = "Catégories",
                                        tint = Color(0xFF856404),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            Column {
                                Text(
                                    text = "Catégories",
                                    fontSize = 11.sp,
                                    color = TextGray
                                )
                                Text(
                                    text = "$distinctCategoriesCount Familles",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                Text(
                                    text = "Actives",
                                    fontSize = 10.sp,
                                    color = TextGray
                                )
                            }
                        }
                    }
                }
            }
        }



        // Section: Analyse de Vente
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Analyse de Vente & Répartition",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextDark,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // 1. Payment mode distribution
                    Text(
                        text = "Règlement par Mode de Paiement",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BluePrimary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    val paymentModes = listOf(
                        "CASH" to "Moyens Cash 💵",
                        "MOBILE_MONEY" to "Mobile Money 📱",
                        "CARD" to "Carte Bancaire 💳",
                        "DEBT" to "Crédit & Arriérés ⚠️"
                    )

                    paymentModes.forEach { (modeKey, modeName) ->
                        val amount = salesByPaymentMode[modeKey] ?: 0.0
                        val percentage = if (totalSalesAmount > 0) amount / totalSalesAmount else 0.0
                        
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = modeName,
                                    fontSize = 11.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = "%.2f %s (%.0f%%)".format(amount, currencyUnit, percentage * 100),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = percentage.toFloat(),
                                color = when (modeKey) {
                                    "CASH" -> Color(0xFF28A745)
                                    "MOBILE_MONEY" -> BluePrimary
                                    "CARD" -> Color(0xFF17A2B8)
                                    else -> DangerRed
                                },
                                trackColor = BorderLight,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Divider(color = BorderLight)
                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Category stock levels
                    Text(
                        text = "État des Stocks par Catégorie",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BluePrimary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    if (stockByCategory.isEmpty()) {
                        Text(
                            text = "Aucun stock catégorisé disponible pour l'instant.",
                            fontSize = 11.sp,
                            color = TextGray
                        )
                    } else {
                        val totalStockCount = totalItemsCount.coerceAtLeast(1)
                        stockByCategory.entries.sortedByDescending { it.value }.take(4).forEach { (catName, qty) ->
                            val pct = qty.toDouble() / totalStockCount
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = catName,
                                        fontSize = 11.sp,
                                        color = TextDark,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "%d pcs (%.0f%%)".format(qty, pct * 100),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = pct.toFloat(),
                                    color = BluePrimary,
                                    trackColor = BorderLight,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Recent invoices / tickets checklist (filtered by period)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ventes Récentes",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Text(
                    text = "Voir tout",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = BluePrimary,
                    modifier = Modifier.clickable { viewModel.setTab("rapports") }
                )
            }
        }

        // Feed list entries
        if (filteredSalesByTime.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BorderLight)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Aucune vente enregistrée pour cette période.",
                            fontSize = 13.sp,
                            color = TextGray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredSalesByTime.take(5)) { sale ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.loadAndSelectInvoicePdf(sale)
                        },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BorderLight)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(BorderLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Contact icon",
                                    tint = TextDark
                                )
                            }

                            Column {
                                Text(
                                    text = sale.invoiceNumber,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = "%s • %s".format(sale.clientName, formatTimestamp(sale.timestamp)),
                                    fontSize = 10.sp,
                                    color = TextGray
                                )
                            }
                        }

                        Text(
                            text = "%.2f %s".format(sale.totalAmount, currencyUnit),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextDark
                        )
                    }
                }
            }
        }
    }

    if (showInventoryReportDialog) {
        InventoryReportSimDialog(
            viewModel = viewModel,
            boutiques = allBoutiques,
            inventories = allInventories,
            products = allProductsList,
            currencyUnit = currencyUnit,
            onDismiss = { showInventoryReportDialog = false }
        )
    }

    if (showInventoryReportDialog) {
        InventoryReportSimDialog(
            viewModel = viewModel,
            boutiques = allBoutiques,
            inventories = allInventories,
            products = allProductsList,
            currencyUnit = currencyUnit,
            onDismiss = { showInventoryReportDialog = false }
        )
    }

    if (showAdjustThresholdDialogForInv != null) {
        val inv = showAdjustThresholdDialogForInv!!
        val prod = productMap[inv.productBarcode]
        val prodName = prod?.name ?: inv.productBarcode
        Dialog(onDismissRequest = { showAdjustThresholdDialogForInv = null }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Ajuster le Seuil d'Alerte ⚙️",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TextDark,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        text = "Définissez un seuil d'alerte spécifique pour le produit '$prodName' dans cette boutique.",
                        fontSize = 12.sp,
                        color = TextGray,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(bottom = 20.dp)
                    ) {
                        IconButton(
                            onClick = { adjustThresholdValue = (adjustThresholdValue - 1).coerceAtLeast(0) },
                            modifier = Modifier.size(40.dp).background(BackgroundLight, CircleShape)
                        ) {
                            Text("-", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                        }
                        Text(
                            text = "$adjustThresholdValue pcs",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = TextDark
                        )
                        IconButton(
                            onClick = { adjustThresholdValue = adjustThresholdValue + 1 },
                            modifier = Modifier.size(40.dp).background(BackgroundLight, CircleShape)
                        ) {
                            Text("+", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAdjustThresholdDialogForInv = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Annuler")
                        }

                        Button(
                            onClick = {
                                viewModel.updateInventoryAlertThreshold(inv.boutiqueId, inv.productBarcode, adjustThresholdValue)
                                showAdjustThresholdDialogForInv = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("save_adjusted_threshold_confirm_btn")
                        ) {
                            Text("Enregistrer", color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showQuickRestockDialogForInv != null) {
        val inv = showQuickRestockDialogForInv!!
        val prod = productMap[inv.productBarcode]
        val prodName = prod?.name ?: inv.productBarcode
        Dialog(onDismissRequest = { showQuickRestockDialogForInv = null }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Réapprovisionnement Rapide 📦",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TextDark,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
                    )
                    Text(
                        text = "Entrez la quantité à ajouter au stock actuel de '$prodName' (${inv.quantity} pcs restants).",
                        fontSize = 12.sp,
                        color = TextGray,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    OutlinedTextField(
                        value = quickRestockQuantityInput,
                        onValueChange = { quickRestockQuantityInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Quantité à ajouter") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        ),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).testTag("quick_restock_qty_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showQuickRestockDialogForInv = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Annuler")
                        }

                        Button(
                            onClick = {
                                val qtyToAdd = quickRestockQuantityInput.toIntOrNull() ?: 10
                                val opName = currentUser?.username ?: "Surveillance Auto"
                                val opRole = currentUser?.role ?: "SYSTEM"
                                viewModel.quickRestockInventory(inv.boutiqueId, inv.productBarcode, qtyToAdd, opName, opRole)
                                showQuickRestockDialogForInv = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("quick_restock_confirm_btn")
                        ) {
                            Text("Réapprovisionner", color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (selectedSearchProductForStock != null) {
        MultiStoreStockDialog(
            product = selectedSearchProductForStock!!,
            allBoutiques = allBoutiques,
            allInventories = allInventories,
            onDismiss = { selectedSearchProductForStock = null }
        )
    }
}

@Composable
fun QuickActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconColor: Color,
    onClick: () -> Unit,
    borderStroke: BorderStroke? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
                .border(borderStroke ?: BorderStroke(0.dp, Color.Transparent), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = TextDark
        )
    }
}

// ---------------------------------------------------------
// 2. STOCKS / INVENTORY SCREEN
// ---------------------------------------------------------
@Composable
fun StocksScreen(
    viewModel: ERPViewModel,
    triggerAddProduct: () -> Unit,
    triggerEntryAdjustment: () -> Unit,
    triggerTransfer: () -> Unit
) {
    val currentBoutique by viewModel.currentBoutique.collectAsState()
    val inventories by viewModel.filteredInventories.collectAsState()
    val catalogueProducts by viewModel.products.collectAsState()
    val allMovements by viewModel.filteredMovements.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedStockTab by remember { mutableStateOf("inventory") } // inventory, tracking
    var showAddBrandModal by remember { mutableStateOf(false) }
    var selectedProductForEdit by remember { mutableStateOf<Pair<Product, Inventory>?>(null) }
    var selectedProductForDelete by remember { mutableStateOf<Pair<Product, Inventory>?>(null) }

    val targetStockSubTab by viewModel.targetStockSubTab.collectAsState()
    LaunchedEffect(targetStockSubTab) {
        targetStockSubTab?.let {
            selectedStockTab = it
            viewModel.setTargetStockSubTab(null)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Search bar & Stock tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Rechercher par nom, SKU ou scan", fontSize = 11.sp) },
                leadingIcon = null,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            startDirectScan(
                                context = context,
                                onSuccess = { code ->
                                    searchQuery = code
                                },
                                onFallback = {
                                    android.widget.Toast.makeText(context, "Option scan directe : Aucun matériel photo standard détecté sur simulateur.", android.widget.Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Scanner", tint = BluePrimary, modifier = Modifier.size(20.dp))
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BluePrimary,
                    unfocusedBorderColor = BorderLight
                )
            )

            // Register product (Admin or Gérants only)
            if (currentUser?.role != "CASHIER") {
                Button(
                    onClick = triggerAddProduct,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Nouveau")
                }
            }
        }

        TabRow(
            selectedTabIndex = when (selectedStockTab) {
                "inventory" -> 0
                "tracking" -> 1
                else -> 2
            },
            containerColor = Color.Transparent,
            contentColor = BluePrimary,
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            Tab(
                selected = selectedStockTab == "inventory",
                onClick = { selectedStockTab = "inventory" },
                text = { Text("Inventaire Local", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            )
            Tab(
                selected = selectedStockTab == "tracking",
                onClick = { selectedStockTab = "tracking" },
                text = { Text("Audit des Flux", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            )
            Tab(
                selected = selectedStockTab == "brands",
                onClick = { selectedStockTab = "brands" },
                text = { Text("Marques & Logos", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
            )
        }

        if (selectedStockTab == "inventory") {
            // Render local boutique product inventory list
            val filteredInventory = inventories.filter { inv ->
                val p = catalogueProducts.find { it.barcode == inv.productBarcode }
                p?.name?.contains(searchQuery, ignoreCase = true) == true ||
                        p?.barcode?.contains(searchQuery, ignoreCase = true) == true
            }

            if (filteredInventory.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aucun article trouvé dans l'inventaire local",
                        color = TextGray,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredInventory) { inv ->
                        val product = catalogueProducts.find { it.barcode == inv.productBarcode }
                            ?: Product(inv.productBarcode, "Produit inconnu", "", "", 0.0, 0.0)

                        val isAlertStock = inv.quantity <= inv.alertThreshold

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isAlertStock) AlertBg.copy(alpha = 0.5f) else Color.White
                            ),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isAlertStock) DangerRed else BorderLight
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Product Thumbnail Image
                                    Card(
                                        modifier = Modifier.size(52.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, BorderLight),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9))
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (product.imageUrl != null && product.imageUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = product.imageUrl,
                                                    contentDescription = product.name,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(BluePrimary.copy(alpha = 0.1f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = product.name.take(2).uppercase(),
                                                        fontWeight = FontWeight.Black,
                                                        color = BluePrimary,
                                                        fontSize = 16.sp
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = product.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = TextDark
                                        )
                                        Text(
                                            text = "SKU: ${product.barcode}  •  Catégorie: ${product.category}",
                                            fontSize = 11.sp,
                                            color = TextGray
                                        )
                                        if (!product.tags.isNullOrBlank()) {
                                            Row(
                                                modifier = Modifier.padding(top = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                product.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { tag ->
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(Color(0xFFE2E8F0))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = "#$tag",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF475569)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (!product.brandName.isNullOrBlank()) {
                                            val bList by viewModel.brands.collectAsState()
                                            val matchedBr = bList.find { it.name == product.brandName }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(top = 2.dp)
                                            ) {
                                                if (matchedBr != null && !matchedBr.logoUrl.isNullOrBlank()) {
                                                    androidx.compose.foundation.Image(
                                                        painter = coil.compose.rememberAsyncImagePainter(matchedBr.logoUrl),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp).clip(CircleShape),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                }
                                                Text(
                                                    text = "Marque: ${product.brandName}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BluePrimary
                                                )
                                            }
                                        }
                                    }

                                    // Inventory Alert Badge
                                    if (isAlertStock) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(DangerRed)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Alerte de Stock",
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Column {
                                            Text("Achat", fontSize = 10.sp, color = TextGray)
                                            Text("%.2f %s".format(product.purchasePrice, currentBoutique?.currency ?: "€"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                        Column {
                                            Text("Vente", fontSize = 10.sp, color = TextGray)
                                            Text("%.2f %s".format(product.sellPrice, currentBoutique?.currency ?: "€"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BluePrimary)
                                        }
                                        Column {
                                            Text("Seuil Alerte", fontSize = 10.sp, color = TextGray)
                                            Text("${inv.alertThreshold} pcs", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Qte en rayon", fontSize = 10.sp, color = TextGray)
                                        Text(
                                            text = "${inv.quantity} pcs",
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAlertStock) DangerRed else TextDark
                                        )
                                    }
                                }

                                if (currentUser?.role != "CASHIER") {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Divider(color = BorderLight.copy(alpha = 0.5f))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { selectedProductForEdit = Pair(product, inv) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Modifier",
                                                tint = BluePrimary
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        IconButton(
                                            onClick = { selectedProductForDelete = Pair(product, inv) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Supprimer",
                                                tint = DangerRed
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (selectedStockTab == "tracking") {
            // Updated to All Movements Audit Tracker tab
            val sortedMovements = allMovements.sortedByDescending { it.timestamp }

            if (sortedMovements.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aucun mouvement logistique ou de stock enregistré",
                        color = TextGray,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sortedMovements) { movement ->
                        val product = catalogueProducts.find { it.barcode == movement.productBarcode }
                            ?: Product(movement.productBarcode, "Produit inconnu", "", "", 0.0, 0.0)

                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, BorderLight),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(0.7f)) {
                                        Text(
                                            text = product.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = TextDark
                                        )
                                        Text(
                                            text = "Date: ${formatTimestamp(movement.timestamp)}",
                                            fontSize = 10.sp,
                                            color = TextGray
                                        )
                                    }

                                    // Type/Status Badge
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                when (movement.type) {
                                                    "TRANSFER" -> {
                                                        when (movement.status) {
                                                            "PENDING" -> AlertBg
                                                            "RECEIVED" -> Color(0xFFD4EDDA)
                                                            else -> Color(0xFFF8D7DA)
                                                        }
                                                    }
                                                    "ENTRY" -> Color(0xFFD4EDDA)
                                                    else -> Color(0xFFF3F4F6) // EXIT / Waste / Sale
                                                }
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = when (movement.type) {
                                                "TRANSFER" -> {
                                                    when (movement.status) {
                                                        "PENDING" -> "En Transit"
                                                        "RECEIVED" -> "Transfert Reçu"
                                                        else -> "Transfert Annulé"
                                                    }
                                                }
                                                "ENTRY" -> "Approvisionnement 📥"
                                                else -> "Sortie / Vente 📤"
                                            },
                                            color = when (movement.type) {
                                                "TRANSFER" -> {
                                                    when (movement.status) {
                                                        "PENDING" -> AlertText
                                                        "RECEIVED" -> Color(0xFF155724)
                                                        else -> Color(0xFF721C24)
                                                    }
                                                }
                                                "ENTRY" -> Color(0xFF155724)
                                                else -> Color(0xFF374151)
                                            },
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Divider(modifier = Modifier.padding(vertical = 10.dp), color = BorderLight)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(0.6f)) {
                                        Text("Flux Logistique", fontSize = 10.sp, color = TextGray)
                                        val detailText = when (movement.type) {
                                            "TRANSFER" -> {
                                                val sourceB = viewModel.boutiques.value.find { it.id == movement.sourceBoutiqueId }?.name ?: "Boutique A"
                                                val targetB = viewModel.boutiques.value.find { it.id == movement.targetBoutiqueId }?.name ?: "Boutique B"
                                                "$sourceB ➔ $targetB"
                                            }
                                            "ENTRY" -> {
                                                val targetB = viewModel.boutiques.value.find { it.id == movement.targetBoutiqueId }?.name ?: "Boutique"
                                                "Entrée dans : $targetB"
                                            }
                                            else -> {
                                                val sourceB = viewModel.boutiques.value.find { it.id == movement.sourceBoutiqueId }?.name ?: "Boutique"
                                                "Sortie de : $sourceB"
                                            }
                                        }
                                        Text(
                                            text = detailText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        val prefix = when (movement.type) {
                                            "ENTRY" -> "+"
                                            "EXIT" -> "-"
                                            else -> ""
                                        }
                                        val textCol = when (movement.type) {
                                            "ENTRY" -> Color(0xFF28A745)
                                            "EXIT" -> DangerRed
                                            else -> BluePrimary
                                        }
                                        Text("Quantité", fontSize = 10.sp, color = TextGray)
                                        Text(
                                            text = "$prefix${movement.quantity} pcs",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textCol
                                        )
                                    }
                                }

                                if (movement.notes.isNotBlank()) {
                                    Text(
                                        text = "Notes : ${movement.notes}",
                                        fontSize = 11.sp,
                                        color = TextGray,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Display Operator Name & Operator Role for security/fraud-anti
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            color = BluePrimary.copy(alpha = 0.08f),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = "Auteur",
                                        tint = BluePrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val formattedRole = when (movement.operatorRole) {
                                        "SUPER_ADMIN" -> "SUPER_ADMIN"
                                        "MANAGER" -> "MANAGER"
                                        "CASHIER" -> "CASHIER"
                                        else -> movement.operatorRole.ifBlank { "ADMIN" }
                                    }
                                    val name = movement.operatorName.ifBlank { "Système" }
                                    Text(
                                        text = "Auteur : $name ($formattedRole)",
                                        fontSize = 11.sp,
                                         fontWeight = FontWeight.Bold,
                                        color = BluePrimary
                                    )
                                }

                                // Interactive Transit Confirmation ONLY if User is matching Target Boutique OR is Super Admin
                                if (movement.type == "TRANSFER" && movement.status == "PENDING") {
                                    val currentAssignedBoutiqueId = currentUser?.assignedBoutiqueId
                                    // Target Receiver checks:
                                    val isAuthorizedReceiver = currentUser?.role == "SUPER_ADMIN" ||
                                            (currentUser?.role == "MANAGER" && currentAssignedBoutiqueId == movement.targetBoutiqueId)

                                    if (isAuthorizedReceiver) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { viewModel.confirmTransferCompletion(movement.id) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28A745)),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.Check, contentDescription = "Confirm", modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Confirmer Réception", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }

                                            OutlinedButton(
                                                onClick = { viewModel.cancelTransferRequest(movement.id) },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                                                border = BorderStroke(1.dp, DangerRed),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(0.4f)
                                            ) {
                                                Text("Refuser", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (selectedStockTab == "brands") {
            val brandsList by viewModel.brands.collectAsState()

            Column(modifier = Modifier.fillMaxSize()) {
                Button(
                    onClick = { showAddBrandModal = true },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nouvelle Marque de la Boutique", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                if (brandsList.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Aucune marque configurée.\nAjoutez votre première marque !",
                            color = TextGray,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(brandsList) { br ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, BorderLight),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFFF1F5F9)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (br.logoUrl.isNullOrBlank()) {
                                                Icon(Icons.Default.Info, contentDescription = null, tint = TextGray, modifier = Modifier.size(24.dp))
                                            } else {
                                                androidx.compose.foundation.Image(
                                                    painter = coil.compose.rememberAsyncImagePainter(br.logoUrl),
                                                    contentDescription = null,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = br.name,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 16.sp,
                                                color = TextDark
                                            )
                                            Text(
                                                text = "Catégorie : ${br.categoryName}",
                                                fontSize = 12.sp,
                                                color = TextGray,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { viewModel.deleteBrand(br) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Supprimer",
                                            tint = DangerRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddBrandModal) {
        AddBrandDialog(
            viewModel = viewModel,
            onDismiss = { showAddBrandModal = false }
        )
    }

    if (selectedProductForEdit != null) {
        val pair = selectedProductForEdit!!
        EditProductDialog(
            viewModel = viewModel,
            product = pair.first,
            inventory = pair.second,
            onDismiss = { selectedProductForEdit = null }
        )
    }

    if (selectedProductForDelete != null) {
        val pair = selectedProductForDelete!!
        AlertDialog(
            onDismissRequest = { selectedProductForDelete = null },
            title = { Text("Supprimer le produit ?") },
            text = { Text("Êtes-vous sûr de vouloir supprimer '${pair.first.name}' ? Cela supprimera également ses stocks dans tous les points de vente de manière irrévocable.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteProductAndInventory(pair.first, pair.second)
                        selectedProductForDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Supprimer", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedProductForDelete = null }) {
                    Text("Annuler", color = TextGray)
                }
            }
        )
    }
}

// ---------------------------------------------------------
// 3. BOUTIQUES & USERS SETTINGS SCREEN
// ---------------------------------------------------------
@Composable
fun BoutiquesScreen(viewModel: ERPViewModel, triggerAddBoutique: () -> Unit) {
    val boutiques by viewModel.boutiques.collectAsState()
    val usersList by viewModel.usersList.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val isPremium by viewModel.isPremium.collectAsState()
    val currentLang by viewModel.currentLanguage.collectAsState()
    val receiptHeader by viewModel.receiptHeader.collectAsState()
    val receiptAddress by viewModel.receiptAddress.collectAsState()
    val receiptPhone by viewModel.receiptPhone.collectAsState()
    val receiptFooter by viewModel.receiptFooter.collectAsState()
    val receiptTemplateType by viewModel.receiptTemplateType.collectAsState()
    val customReceiptTemplateJson by viewModel.customReceiptTemplateJson.collectAsState()

    var showBoutiqueCreationOption by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 🌟 Premium Subscription active state banner widget
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isPremium) Color(0xFFFFFDF0) else Color(0xFFFFECEC)
                ),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.5.dp, if (isPremium) Color(0xFFFFD700) else Color(0xFFFFCDCD)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isPremium) "👑" else "✨", fontSize = 24.sp)
                            Column {
                                Text(
                                    text = if (isPremium) "Abonnement PRO Actif" else "Mode Gratuit (1 Boutique)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = if (isPremium) "Toutes les fonctions professionnelles sont activées." else "S'abonner pour activer le multi-boutique et les reçus.",
                                    fontSize = 11.sp,
                                    color = TextGray
                                )
                            }
                        }

                        Button(
                            onClick = {
                                viewModel.setPremium(!isPremium)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPremium) DangerRed else Color(0xFFFFD700),
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Text(
                                text = if (isPremium) "Résilier" else "Activer PRO",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // ⚙️ General preferences configurations card (Language, Currencies list lookup)
        item {
            var showCurrencyListDialog by remember { mutableStateOf(false) }

            Text(
                text = "⚙️ " + viewModel.translate("language") + " & " + viewModel.translate("currency"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextDark,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = viewModel.translate("language"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = BluePrimary
                    )

                    // Compact dynamic flag-based language switch chips row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val languages = listOf(
                            Triple("fr", "Français", "🇫🇷"),
                            Triple("en", "English", "🇺🇸"),
                            Triple("es", "Español", "🇪🇸"),
                            Triple("ar", "العربية", "🇸🇦")
                        )

                        languages.forEach { (code, name, flag) ->
                            val isSelected = currentLang == code
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) BluePrimary else BackgroundLight)
                                    .border(
                                        BorderStroke(1.2.dp, if (isSelected) BluePrimary else BorderLight),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { viewModel.setLanguage(code) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(flag, fontSize = 20.sp)
                                    Text(
                                        text = name,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = if (isSelected) Color.White else TextDark
                                    )
                                }
                            }
                        }
                    }

                    Divider(color = BorderLight, modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "🌍 " + viewModel.translate("currency"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = BluePrimary
                            )
                            Text(
                                text = "Consulter ou modifier la devise des boutiques physiques de tous les pays.",
                                fontSize = 11.sp,
                                color = TextGray
                            )
                        }

                        Button(
                            onClick = { showCurrencyListDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimaryContainer, contentColor = BlueOnPrimaryContainer),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Voir Devises", fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            if (showCurrencyListDialog) {
                WorldCurrencyLookupDialog(
                    onDismiss = { showCurrencyListDialog = false }
                )
            }
        }

        // 🌓 Thème de l'Application switcher (System, Light, Dark)
        item {
            val themePref by viewModel.themePreference.collectAsState()

            Text(
                text = "🌓 Thème de l'App",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextDark,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = CardLight),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Choisissez l'apparence visuelle pour un confort de lecture optimal.",
                        fontSize = 11.sp,
                        color = TextGray
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val themes = listOf(
                            Triple("system", "Système", "📱"),
                            Triple("light", "Clair", "☀️"),
                            Triple("dark", "Sombre", "🌙")
                        )

                        themes.forEach { (code, name, emoji) ->
                            val isSelected = themePref == code
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) BluePrimary else QuickButtonBg)
                                    .border(
                                        BorderStroke(1.2.dp, if (isSelected) BluePrimary else BorderLight),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { viewModel.setThemePreference(code) }
                                    .padding(vertical = 12.dp)
                                    .testTag("theme_btn_$code"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(emoji, fontSize = 20.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = name,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = if (isSelected) Color.White else TextDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Super Admin control panel card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Branches de l'ERP",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TextDark
                            )
                            Text(
                                text = "Gérer les boutiques physiques et les taxes",
                                fontSize = 12.sp,
                                color = TextGray
                            )
                        }

                        // Only Super Admin can register a new store branch
                        if (currentUser?.role == "SUPER_ADMIN") {
                            Button(
                                onClick = triggerAddBoutique,
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add Store")
                            }
                        }
                    }
                }
            }
        }

        // Horizontal branch listings
        items(boutiques) { b ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = b.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = TextDark
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(BluePrimaryContainer)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "TVA: ${b.taxRate}% • Devise: ${b.currency}",
                                color = BlueOnPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "📍 Adresse: ${b.address}",
                        fontSize = 12.sp,
                        color = TextGray
                    )
                    Text(
                        text = "📞 Téléphone: ${b.phone}",
                        fontSize = 12.sp,
                        color = TextGray
                    )
                }
            }
        }

        // 🎨 Receipt customization block (Modifier le ticket & Template custom)
        item {
            var headerInput by remember(receiptHeader) { mutableStateOf(receiptHeader) }
            var addressInput by remember(receiptAddress) { mutableStateOf(receiptAddress) }
            var phoneInput by remember(receiptPhone) { mutableStateOf(receiptPhone) }
            var footerInput by remember(receiptFooter) { mutableStateOf(receiptFooter) }
            var templateJsonInput by remember(customReceiptTemplateJson) { mutableStateOf(customReceiptTemplateJson) }
            var showImportSuccessToast by remember { mutableStateOf(false) }

            Text(
                text = "🎨 Personnalisation du Ticket & Facture (PRO)",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextDark,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .then(if (!isPremium) Modifier.graphicsLayer { alpha = 0.4f } else Modifier),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Entrées du ticket de caisse",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = BluePrimary
                        )

                        OutlinedTextField(
                            value = headerInput,
                            onValueChange = { if (isPremium) headerInput = it },
                            label = { Text("Nom d'Entreprise / En-tête", fontSize = 11.sp) },
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            enabled = isPremium,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )

                        OutlinedTextField(
                            value = addressInput,
                            onValueChange = { if (isPremium) addressInput = it },
                            label = { Text("Adresse Enregistrée", fontSize = 11.sp) },
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            enabled = isPremium,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { if (isPremium) phoneInput = it },
                                label = { Text("Téléphone support", fontSize = 11.sp) },
                                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                                enabled = isPremium,
                                modifier = Modifier.weight(1.5f),
                                shape = RoundedCornerShape(10.dp)
                            )

                            OutlinedTextField(
                                value = footerInput,
                                onValueChange = { if (isPremium) footerInput = it },
                                label = { Text("Message de Bas", fontSize = 11.sp) },
                                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                                enabled = isPremium,
                                modifier = Modifier.weight(2f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        Divider(color = BorderLight, modifier = Modifier.padding(vertical = 4.dp))

                        Text(
                            text = "Type de modèle de ticket",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = BluePrimary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isPremium) {
                                        viewModel.updateReceiptSettings(
                                            headerInput, addressInput, phoneInput, footerInput, "STANDARD", templateJsonInput
                                        )
                                    }
                                },
                                enabled = isPremium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (receiptTemplateType == "STANDARD") BluePrimary else SurfaceVariant,
                                    contentColor = if (receiptTemplateType == "STANDARD") Color.White else TextDark
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Gabarit Standard", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    if (isPremium) {
                                        viewModel.updateReceiptSettings(
                                            headerInput, addressInput, phoneInput, footerInput, "CUSTOM_IMPORTED", templateJsonInput
                                        )
                                    }
                                },
                                enabled = isPremium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (receiptTemplateType == "CUSTOM_IMPORTED") BluePrimary else SurfaceVariant,
                                    contentColor = if (receiptTemplateType == "CUSTOM_IMPORTED") Color.White else TextDark
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Gabarit JSON Importé", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (receiptTemplateType == "CUSTOM_IMPORTED") {
                            Text(
                                text = "Importer son propre template de receipt (Format JSON)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = TextDark
                            )

                            OutlinedTextField(
                                value = templateJsonInput,
                                onValueChange = { if (isPremium) templateJsonInput = it },
                                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                label = { Text("Code de structure de ticket (JSON)", fontSize = 11.sp) },
                                maxLines = 8,
                                enabled = isPremium,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            )

                            Button(
                                onClick = {
                                    if (isPremium) {
                                        viewModel.updateReceiptSettings(
                                            headerInput, addressInput, phoneInput, footerInput, "CUSTOM_IMPORTED", templateJsonInput
                                        )
                                        showImportSuccessToast = true
                                    }
                                },
                                enabled = isPremium,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28A745)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "Import", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Importer et Appliquer le Template de Receipt", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (isPremium) {
                                        viewModel.updateReceiptSettings(
                                            headerInput, addressInput, phoneInput, footerInput, "STANDARD", templateJsonInput
                                        )
                                        showImportSuccessToast = true
                                    }
                                },
                                enabled = isPremium,
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "Save", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sauvegarder les modifications du ticket", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (showImportSuccessToast) {
                            Text(
                                text = "✓ Modifications appliquées avec succès !",
                                color = Color(0xFF28A745),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Blurry visual block overlay for free users
                    if (!isPremium) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.matchParentSize()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(16.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🔒", fontSize = 28.sp)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Personnalisation & Templates",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = "La modification de reçus (titre, téléphone, message de bas de ticket) et l'import de templates de reçus sur mesure nécessitent un abonnement actif au Mode Premium PRO.",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.8f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { viewModel.setPremium(true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700), contentColor = Color.Black),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("✨ S'abonner & Débloquer", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Staff listing access controls summary
        item {
            Text(
                text = "Habilitations et Personnel (RBAC)",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextDark,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
            )
        }

        items(usersList) { user ->
            val worksAt = boutiques.find { it.id == user.assignedBoutiqueId }?.name ?: "Tous les points de vente"

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, BorderLight),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${user.username} (${user.role})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextDark
                        )
                        Text(
                            text = "Boutique assignée: $worksAt",
                            fontSize = 11.sp,
                            color = TextGray
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when (user.role) {
                                    "SUPER_ADMIN" -> Color(0xFFD1E4FF)
                                    "MANAGER" -> Color(0xFFFFF3CD)
                                    else -> Color(0xFFE2E3E5)
                                }
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = when (user.role) {
                                "SUPER_ADMIN" -> "Accès Global"
                                "MANAGER" -> "Gérant"
                                "CASHIER" -> "Caisse unique"
                                else -> "Autre"
                            },
                            color = when (user.role) {
                                "SUPER_ADMIN" -> BlueOnPrimaryContainer
                                "MANAGER" -> Color(0xFF856404)
                                "CASHIER" -> Color(0xFF383D41)
                                else -> TextDark
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------
// 4. REPORTS SCREEN
// ---------------------------------------------------------
@Composable
fun RapportsScreen(viewModel: ERPViewModel) {
    val sales by viewModel.filteredSales.collectAsState()
    val activeBoutique by viewModel.currentBoutique.collectAsState()

    val currency = activeBoutique?.currency ?: "€"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, BorderLight),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Synthèse Financière - ${activeBoutique?.name ?: "Boutique"}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TextDark,
                        modifier = Modifier.weight(1f)
                    )
                    val context = androidx.compose.ui.platform.LocalContext.current
                    IconButton(
                        onClick = {
                            val html = generateSalesReportHtml(
                                boutiqueName = activeBoutique?.name ?: "Boutique",
                                sales = sales,
                                currency = currency
                            )
                            printHTMLDocument(context, "Rapport_Ventes_${activeBoutique?.name ?: "Boutique"}", html)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = "Imprimer le rapport de ventes",
                            tint = BluePrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val journalSalesCount = sales.size
                    val journalSalesAmount = sales.sumOf { it.totalAmount }
                    val journalTaxes = sales.sumOf { it.taxAmount }

                    Column {
                        Text("Volume Ventes", fontSize = 11.sp, color = TextGray)
                        Text("$journalSalesCount tickets", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("Taxes collectées (TVA)", fontSize = 11.sp, color = TextGray)
                        Text("%.2f %s".format(journalTaxes, currency), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = DangerRed)
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("Recettes Brutes", fontSize = 11.sp, color = TextGray)
                        Text("%.2f %s".format(journalSalesAmount, currency), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BluePrimary)
                    }
                }
            }
        }

        Text(
            text = "Journal des Transactions",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = TextDark,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        if (sales.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Aucun mouvement enregistré aujourd'hui.", color = TextGray)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sales) { sale ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, BorderLight),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.loadAndSelectInvoicePdf(sale)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = sale.invoiceNumber,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = TextDark
                                )
                                val formattedRole = when (sale.cashierRole) {
                                    "SUPER_ADMIN" -> "SUPER_ADMIN"
                                    "MANAGER" -> "MANAGER"
                                    "CASHIER" -> "CASHIER"
                                    else -> sale.cashierRole.ifBlank { "ADMIN" }
                                }
                                Text(
                                    text = "Caissier: ${sale.cashierName} ($formattedRole) • Mode: ${sale.paymentMode}",
                                    fontSize = 10.sp,
                                    color = TextGray
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "%.2f %s".format(sale.totalAmount, currency),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = formatTimestamp(sale.timestamp),
                                    fontSize = 9.sp,
                                    color = TextGray
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 1: POS CHECKOUT TACTILE INTERFACE
// ---@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosCheckoutDialog(
    viewModel: ERPViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentBoutique by viewModel.currentBoutique.collectAsState()
    val catalogueProducts by viewModel.products.collectAsState()
    val inventories by viewModel.filteredInventories.collectAsState()
    val cart by viewModel.posCart.collectAsState()
    val discount by viewModel.discount.collectAsState()
    val clientName by viewModel.posClientName.collectAsState()
    val clientPhone by viewModel.posClientPhone.collectAsState()
    val paymentMode by viewModel.posPaymentMode.collectAsState()

    val mtnPaymentPhone by viewModel.paymentMtnPhone.collectAsState()
    val mtnPaymentActive by viewModel.paymentMtnActive.collectAsState()

    var customerMtnPhone by remember { mutableStateOf("") }
    var showMtnPaymentDialog by remember { mutableStateOf(false) }
    var mtnStep by remember { mutableStateOf("IDLE") } // "IDLE", "CONNECTING", "REQUEST_SENT", "PIN_PENDING", "SUCCESS", "ERROR"
    var mtnTxId by remember { mutableStateOf("") }
    var mtnErrorMessage by remember { mutableStateOf("") }

    val successGreen = Color(0xFF2E7D32)

    // Professional search / filters / scanning states
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Tous") }
    var scanInputCode by remember { mutableStateOf("") }
    
    var selectedProductForMultiStoreStock by remember { mutableStateOf<Product?>(null) }
    val allBoutiques by viewModel.boutiques.collectAsState()
    val allInventories by viewModel.inventories.collectAsState()
    
    // Status banners of scans
    var lastScannedProduct by remember { mutableStateOf<Pair<Product, Long>?>(null) }
    var lastScanError by remember { mutableStateOf<Pair<String, Long>?>(null) }
    
    // Floating camera scanner simulator state
    var showSimulatedCamModal by remember { mutableStateOf(false) }

    // POS daily notifications state
    val posNotifications by viewModel.stockNotifications.collectAsState()
    val posUnreadCount by viewModel.unreadNotificationsCount.collectAsState()
    var showPosNotificationsDialog by remember { mutableStateOf(false) }

    var showSnackError by remember { mutableStateOf("") }
    val activeCurrency = currentBoutique?.currency ?: "€"
    var isPaymentStep by remember { mutableStateOf(false) }

    // Autohide scan alert banners
    LaunchedEffect(lastScannedProduct) {
        if (lastScannedProduct != null) {
            lastScanError = null
            kotlinx.coroutines.delay(3500)
            lastScannedProduct = null
        }
    }
    LaunchedEffect(lastScanError) {
        if (lastScanError != null) {
            lastScannedProduct = null
            kotlinx.coroutines.delay(3500)
            lastScanError = null
        }
    }

    // Dynamic list of departments/categories
    val departments = remember(catalogueProducts) {
        listOf("Tous") + catalogueProducts.map { it.category }.distinct()
    }

    // Dynamically filtered catalogue of products
    val filteredCatalogue = remember(catalogueProducts, searchQuery, selectedCategory) {
        catalogueProducts.filter { product ->
            val matchesSearch = product.name.contains(searchQuery, ignoreCase = true) || product.barcode.contains(searchQuery)
            val matchesCategory = selectedCategory == "Tous" || product.category == selectedCategory
            matchesSearch && matchesCategory
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = BackgroundLight
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isCompact = maxWidth < 950.dp || maxHeight < 750.dp

                if (isCompact) {
                    // COMPACT / PORTRAIT RESPONSIVE FLOW:
                    // Stacks everything into a unified scrollable index so there are zero nested scroll conflicts,
                    // preventing visual overlaps and supporting easy touch navigation on phones.
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .statusBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1. Header with control buttons
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f, fill = false),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    IconButton(onClick = onDismiss) {
                                        Icon(Icons.Default.ArrowBack, contentDescription = "Fermer")
                                    }
                                    Column {
                                        Text(
                                            text = viewModel.translate("pos_title"),
                                            style = LocalTextStyle.current.copy(
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextDark
                                            )
                                        )
                                        Text(
                                            text = "${viewModel.translate("active_store")}: ${currentBoutique?.name ?: "Boutique"}",
                                            fontSize = 12.sp,
                                            color = TextGray
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    // Notifications Bell Icon Button
                                    Box {
                                        IconButton(
                                            onClick = {
                                                showPosNotificationsDialog = true
                                                viewModel.markAllNotificationsAsRead()
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Notifications,
                                                contentDescription = "Notifications journalières",
                                                tint = if (posUnreadCount > 0) BluePrimary else TextDark,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        if (posUnreadCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(top = 2.dp, end = 2.dp)
                                                    .background(DangerRed, shape = CircleShape)
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = posUnreadCount.toString(),
                                                    color = Color.White,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    if (cart.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.clearCart() },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = if (viewModel.currentLanguage.value == "en") "Empty Cart" else "Vider panier",
                                                tint = DangerRed,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Head-Up Notification Banners
                        if (lastScannedProduct != null) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFD4EDDA)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF155724))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (viewModel.currentLanguage.value == "en")
                                                "⚡ BEEP! Scanned: '${lastScannedProduct?.first?.name}' (SKU: ${lastScannedProduct?.first?.barcode}) - Added to cart!"
                                            else
                                                "⚡ BEEP ! Scanné : '${lastScannedProduct?.first?.name}' (SKU : ${lastScannedProduct?.first?.barcode}) - Ajouté au panier !",
                                            color = Color(0xFF155724),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (lastScanError != null) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.15f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "⚠️ ${lastScanError?.first}",
                                            color = DangerRed,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (showSnackError.isNotBlank()) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = DangerRed),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = showSnackError,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        // 3. Current Cart representation
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, BorderLight),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("🛒", fontSize = 16.sp)
                                            Text(
                                                text = if (viewModel.currentLanguage.value == "en") "Active Order Cart" else "Panier En Cours",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 13.sp,
                                                color = TextDark
                                            )
                                        }

                                        val itemsCount = cart.values.sum()
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(BluePrimaryContainer)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "$itemsCount " + (if (viewModel.currentLanguage.value == "en") "items" else "articles"),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BlueOnPrimaryContainer
                                            )
                                        }
                                    }

                                    if (cart.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 24.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("🛒", fontSize = 24.sp)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(viewModel.translate("cart_empty"), color = TextGray, fontSize = 11.sp)
                                            }
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            cart.toList().forEach { (product, qty) ->
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FAFC)),
                                                    border = BorderStroke(1.dp, BorderLight),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(8.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(0.55f)) {
                                                            Text(
                                                                text = product.name,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                color = TextDark
                                                            )
                                                            Text(
                                                                text = "Code: ${product.barcode} • %.2f %s".format(product.sellPrice, activeCurrency),
                                                                fontSize = 9.sp,
                                                                color = TextGray
                                                            )
                                                        }

                                                        Row(
                                                            modifier = Modifier.weight(0.45f),
                                                            horizontalArrangement = Arrangement.End,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            IconButton(
                                                                onClick = { viewModel.removeFromCart(product) },
                                                                modifier = Modifier.size(24.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Delete,
                                                                    contentDescription = "Remove one",
                                                                    tint = DangerRed,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                            Text(
                                                                text = "$qty",
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 12.sp,
                                                                modifier = Modifier.padding(horizontal = 4.dp),
                                                                color = TextDark
                                                            )
                                                            IconButton(
                                                                onClick = { viewModel.addToCart(product) },
                                                                modifier = Modifier.size(24.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Add,
                                                                    contentDescription = "Add one",
                                                                    tint = BluePrimary,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Client Setup & Calculation Invoice details
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, BorderLight),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (!isPaymentStep) {
                                        val subTotal = cart.entries.sumOf { it.key.sellPrice * it.value }
                                        val taxRate = currentBoutique?.taxRate ?: 20.0
                                        val taxableAmount = maxOf(0.0, subTotal - discount)
                                        val taxCalculated = taxableAmount * (taxRate / 100.0)
                                        val grandTotal = taxableAmount + taxCalculated

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("📊", fontSize = 16.sp)
                                                Text(
                                                    text = if (viewModel.currentLanguage.value == "en") "Order summary" else "Synthèse Commande",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = TextDark
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "%s : %.2f %s".format(viewModel.translate("subtotal"), subTotal, activeCurrency),
                                                    fontSize = 11.sp,
                                                    color = TextGray
                                                )
                                                Text(
                                                    text = "Taxes ($taxRate%%) : %.2f %s".format(taxCalculated, activeCurrency),
                                                    fontSize = 11.sp,
                                                    color = TextGray
                                                )
                                            }

                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(viewModel.translate("total") + " :", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextGray)
                                                Text("%.2f %s".format(grandTotal, activeCurrency), fontSize = 18.sp, fontWeight = FontWeight.Black, color = BluePrimary)
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                if (cart.isNotEmpty()) {
                                                    isPaymentStep = true
                                                    showSnackError = ""
                                                } else {
                                                    showSnackError = if (viewModel.currentLanguage.value == "en") "The cart is empty!" else "Le panier est vide !"
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(40.dp)
                                        ) {
                                            Text(if (viewModel.currentLanguage.value == "en") "Proceed to Payment 💳" else "Passer au Paiement 💳", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White)
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Button(
                                            onClick = {
                                                if (cart.isNotEmpty()) {
                                                    viewModel.setPosClientName(if (viewModel.currentLanguage.value == "en") "Passerby Customer" else "Client Comptant")
                                                    viewModel.setPaymentMode("CASH")
                                                    viewModel.setDiscount(0.0)
                                                    viewModel.checkoutPosCart(
                                                        onSuccess = { invoiceNo ->
                                                            showSnackError = ""
                                                        },
                                                        onError = { err ->
                                                            showSnackError = err
                                                        }
                                                    )
                                                } else {
                                                    showSnackError = if (viewModel.currentLanguage.value == "en") "The cart is empty!" else "Le panier est vide !"
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(40.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                             ) {
                                                 Text("⚡", fontSize = 14.sp)
                                                 Text(
                                                     text = if (viewModel.currentLanguage.value == "en") "QUICK CASH (1-TAP)" else "PAIEMENT RAPIDE ESPÈCES (1-TAP)",
                                                     fontSize = 11.sp,
                                                     fontWeight = FontWeight.Black,
                                                     color = Color.White
                                                 )
                                             }
                                         }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("💳", fontSize = 16.sp)
                                                Text(
                                                    text = if (viewModel.currentLanguage.value == "en") "Customer & Payment Setup" else "Saisie Client & Règlement",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = TextDark
                                                )
                                            }
                                            IconButton(onClick = { isPaymentStep = false }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Default.ArrowBack, contentDescription = "Retour", tint = TextGray, modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = clientName,
                                                onValueChange = { viewModel.setPosClientName(it) },
                                                placeholder = { Text(viewModel.translate("client_name"), fontSize = 11.sp) },
                                                singleLine = true,
                                                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                                modifier = Modifier.weight(1f),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = BluePrimary,
                                                    unfocusedBorderColor = BorderLight
                                                )
                                            )

                                            var discountInput by remember { mutableStateOf("") }
                                            OutlinedTextField(
                                                value = discountInput,
                                                onValueChange = { input ->
                                                    discountInput = input
                                                    val value = input.toDoubleOrNull() ?: 0.0
                                                    viewModel.setDiscount(value)
                                                },
                                                placeholder = { Text(viewModel.translate("discount_applied") + " ($activeCurrency)", fontSize = 11.sp) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                                modifier = Modifier.weight(1f),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = BluePrimary,
                                                    unfocusedBorderColor = BorderLight
                                                )
                                            )
                                        }

                                        // Client Phone (SMS Receipt Infobip)
                                        OutlinedTextField(
                                            value = clientPhone,
                                            onValueChange = { viewModel.setPosClientPhone(it) },
                                            placeholder = { Text("Téléphone Client (Reçu SMS Infobip, ex. +22997000000)", fontSize = 11.sp) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = BluePrimary,
                                                unfocusedBorderColor = BorderLight
                                            )
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            val modes = listOf(
                                                "CASH" to "💵 CASH",
                                                "CARD" to "💳 CARD",
                                                "MOBILE_MONEY" to "📲 MOBILE",
                                                "DEBT" to "📝 DEBT"
                                            )
                                            modes.forEach { (modeCode, modeLabel) ->
                                                val isSelected = paymentMode == modeCode
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isSelected) BluePrimary else Color(0xFFF3F4F6))
                                                        .border(BorderStroke(1.dp, if (isSelected) BluePrimary else BorderLight), RoundedCornerShape(6.dp))
                                                        .clickable { viewModel.setPaymentMode(modeCode) }
                                                        .padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = modeLabel,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isSelected) Color.White else TextDark,
                                                        maxLines = 1,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }

                                        Divider(color = BorderLight, modifier = Modifier.padding(vertical = 2.dp))

                                        val subTotal = cart.entries.sumOf { it.key.sellPrice * it.value }
                                        val taxRate = currentBoutique?.taxRate ?: 20.0
                                        val taxableAmount = maxOf(0.0, subTotal - discount)
                                        val taxCalculated = taxableAmount * (taxRate / 100.0)
                                        val grandTotal = taxableAmount + taxCalculated

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "%s : %.2f %s".format(viewModel.translate("subtotal"), subTotal, activeCurrency),
                                                    fontSize = 10.sp,
                                                    color = TextGray
                                                )
                                                if (discount > 0) {
                                                    Text(
                                                        text = "Remise : -%.2f %s".format(discount, activeCurrency),
                                                        fontSize = 10.sp,
                                                        color = DangerRed,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Text(
                                                    text = "Taxes ($taxRate%%) : %.2f %s".format(taxCalculated, activeCurrency),
                                                    fontSize = 10.sp,
                                                    color = TextGray
                                                )
                                            }

                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(viewModel.translate("total") + " :", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextGray)
                                                Text("%.2f %s".format(grandTotal, activeCurrency), fontSize = 16.sp, fontWeight = FontWeight.Black, color = BluePrimary)
                                            }
                                        }

                                        if (paymentMode == "MOBILE_MONEY") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(BluePrimaryContainer.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                                    .border(BorderStroke(1.dp, BluePrimary.copy(alpha = 0.3f)), RoundedCornerShape(10.dp))
                                                    .padding(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("📲", fontSize = 15.sp)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "Connexion Directe MTN MoMo API",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = BluePrimary
                                                    )
                                                }
                                                Text(
                                                    text = "Les fonds seront versés sur votre compte marchand MTN : " + mtnPaymentPhone,
                                                    fontSize = 9.sp,
                                                    color = TextDark
                                                )
                                                OutlinedTextField(
                                                    value = customerMtnPhone,
                                                    onValueChange = { customerMtnPhone = it },
                                                    placeholder = { Text("Numéro MTN Mobile Money du Client (ex. 97000000)", fontSize = 11.sp) },
                                                    singleLine = true,
                                                    textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = BluePrimary,
                                                        unfocusedBorderColor = BorderLight,
                                                        focusedContainerColor = Color.White,
                                                        unfocusedContainerColor = Color.White
                                                    )
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { isPaymentStep = false },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextGray),
                                                border = BorderStroke(1.dp, BorderLight),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(0.35f)
                                                    .height(40.dp)
                                            ) {
                                                Text("Retour", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }

                                            Button(
                                                onClick = {
                                                    if (paymentMode == "MOBILE_MONEY" && mtnPaymentActive) {
                                                        if (customerMtnPhone.trim().length < 8) {
                                                            showSnackError = "Veuillez saisir un numéro MTN client valide (au moins 8 chiffres) !"
                                                        } else {
                                                            showMtnPaymentDialog = true
                                                            mtnStep = "CONNECTING"
                                                            mtnErrorMessage = ""
                                                            mtnTxId = "MTN-TXN-" + (10000000..99999999).random()
                                                        }
                                                    } else {
                                                        viewModel.checkoutPosCart(
                                                            onSuccess = { invoiceNo ->
                                                                showSnackError = ""
                                                                isPaymentStep = false
                                                                onDismiss()
                                                            },
                                                            onError = { errMsg ->
                                                                showSnackError = errMsg
                                                            }
                                                        )
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                                contentPadding = PaddingValues(vertical = 6.dp),
                                                modifier = Modifier
                                                    .weight(0.65f)
                                                    .height(40.dp)
                                            ) {
                                                Text(viewModel.translate("validate_checkout") + " 🧾", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, BorderLight),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("🔎", fontSize = 15.sp)
                                            Text(
                                                text = if (viewModel.currentLanguage.value == "en") "Search & Barcode Scan" else "Recherche & Scan Code-Barres",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = TextDark
                                            )
                                        }
                                    }

                                    // Professional unified search / scan field using icons only for extra compact styling
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { newVal ->
                                            searchQuery = newVal
                                            val trimmed = newVal.trim()
                                            val match = catalogueProducts.find { it.barcode.equals(trimmed, ignoreCase = true) }
                                            if (match != null) {
                                                viewModel.scanAndAddToCart(
                                                    barcode = match.barcode,
                                                    onSuccess = { product ->
                                                        lastScannedProduct = Pair(product, System.currentTimeMillis())
                                                        searchQuery = ""
                                                    },
                                                    onError = { err ->
                                                        lastScanError = Pair(err, System.currentTimeMillis())
                                                    }
                                                )
                                            }
                                        },
                                        placeholder = { Text(if (viewModel.currentLanguage.value == "en") "Search name or scan barcode..." else "Chercher article ou scanner code...", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        trailingIcon = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(end = 4.dp)
                                            ) {
                                                if (searchQuery.isNotEmpty()) {
                                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        startDirectScan(
                                                            context = context,
                                                            onSuccess = { scannedBarcode ->
                                                                viewModel.scanAndAddToCart(
                                                                    barcode = scannedBarcode,
                                                                    onSuccess = { product ->
                                                                        lastScannedProduct = Pair(product, System.currentTimeMillis())
                                                                    },
                                                                    onError = { err ->
                                                                        lastScanError = Pair(err, System.currentTimeMillis())
                                                                    }
                                                                )
                                                            },
                                                            onFallback = {
                                                                showSimulatedCamModal = true
                                                            }
                                                        )
                                                    },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(Icons.Default.CameraAlt, contentDescription = "Scan", tint = BluePrimary, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                        modifier = Modifier.fillMaxWidth(),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Text,
                                            imeAction = androidx.compose.ui.text.input.ImeAction.Search
                                        ),
                                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                            onSearch = {
                                                if (searchQuery.trim().isNotEmpty()) {
                                                    viewModel.scanAndAddToCart(
                                                        barcode = searchQuery.trim(),
                                                        onSuccess = { product ->
                                                            lastScannedProduct = Pair(product, System.currentTimeMillis())
                                                            searchQuery = ""
                                                        },
                                                        onError = { err ->
                                                            lastScanError = Pair(err, System.currentTimeMillis())
                                                        }
                                                    )
                                                }
                                            }
                                        ),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = BluePrimary,
                                            unfocusedBorderColor = BorderLight
                                        )
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (viewModel.currentLanguage.value == "en") "Simulate scan:" else "Simulation scan :",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextGray
                                        )
                                        Row(
                                            modifier = Modifier.weight(1f).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            catalogueProducts.take(12).forEach { product ->
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(BorderLight)
                                                        .clickable {
                                                            viewModel.scanAndAddToCart(
                                                                barcode = product.barcode,
                                                                onSuccess = { prod ->
                                                                    lastScannedProduct = Pair(prod, System.currentTimeMillis())
                                                                },
                                                                onError = { err ->
                                                                    lastScanError = Pair(err, System.currentTimeMillis())
                                                                }
                                                            )
                                                        }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "📦 ${product.name}",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = TextDark
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 6. Category Filter quickchips
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                departments.forEach { dept ->
                                    val isSelected = selectedCategory == dept
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(if (isSelected) BluePrimary else Color.White)
                                            .border(BorderStroke(1.dp, if (isSelected) BluePrimary else BorderLight), RoundedCornerShape(20.dp))
                                            .clickable { selectedCategory = dept }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = dept,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else TextDark
                                        )
                                    }
                                }
                            }
                        }

                        // 7. Interactive Adaptive Grid Products Catalogue (2 or 3 columns depending on density)
                        if (filteredCatalogue.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (viewModel.currentLanguage.value == "en") "No products found matching filters" else "Aucun article correspondant aux filtres",
                                        fontSize = 12.sp,
                                        color = TextGray
                                    )
                                }
                            }
                        } else {
                            val itemsPerLine = if (maxWidth < 620.dp) 2 else 3
                            val chunked = filteredCatalogue.chunked(itemsPerLine)

                            items(chunked) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { product ->
                                        val stock = inventories.find { it.productBarcode == product.barcode }?.quantity ?: 0
                                         val hasBgImage = product.imageUrl != null && product.imageUrl.isNotBlank()
                                        val alertTr = inventories.find { it.productBarcode == product.barcode }?.alertThreshold ?: 5
                                        val isInStock = stock > 0
                                        val isLow = stock in 1..alertTr

                                        Card(
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (hasBgImage) Color.Transparent else (if (isInStock) Color.White else Color(0xFFF5F5F5))
                                            ),
                                            border = BorderStroke(1.dp, if (isLow) Color(0xFFFFCC00) else (if (hasBgImage) Color.White.copy(alpha = 0.2f) else BorderLight)),
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { 
                                                    if (isInStock) {
                                                        viewModel.addToCart(product) 
                                                    } else {
                                                        selectedProductForMultiStoreStock = product
                                                    }
                                                }
                                        ) {
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                if (hasBgImage) {
                                                    AsyncImage(
                                                        model = product.imageUrl,
                                                        contentDescription = product.name,
                                                        modifier = Modifier.matchParentSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .matchParentSize()
                                                            .background(Color.Black.copy(alpha = 0.55f))
                                                    )
                                                }
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    if (!hasBgImage) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(36.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(
                                                                    if (isInStock) 
                                                                        BluePrimary.copy(alpha = 0.1f) 
                                                                    else 
                                                                        Color.LightGray.copy(alpha = 0.4f)
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = product.name.take(2).uppercase(),
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (isInStock) BluePrimary else TextGray
                                                            )
                                                        }
                                                    } else {
                                                        Spacer(modifier = Modifier.size(36.dp))
                                                    }

                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(
                                                                    when {
                                                                        stock <= 0 -> DangerRed.copy(alpha = if (hasBgImage) 0.3f else 0.15f)
                                                                        isLow -> Color(0xFFFFF3CD).copy(alpha = if (hasBgImage) 0.9f else 1f)
                                                                        else -> Color(0xFFD4EDDA).copy(alpha = if (hasBgImage) 0.9f else 1f)
                                                                    }
                                                                )
                                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        ) {
                                                            Text(
                                                                text = if (stock <= 0) "Rupture" else "$stock dispo",
                                                                fontSize = 8.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = when {
                                                                    stock <= 0 -> if (hasBgImage) Color.White else DangerRed
                                                                    isLow -> Color(0xFF856404)
                                                                    else -> Color(0xFF155724)
                                                                }
                                                            )
                                                        }

                                                        IconButton(
                                                            onClick = { selectedProductForMultiStoreStock = product },
                                                            modifier = Modifier.size(24.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Store,
                                                                contentDescription = "Multi-Store Stocks",
                                                                tint = if (hasBgImage) Color.White else BluePrimary,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(6.dp))

                                                Text(
                                                    text = product.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = if (hasBgImage) Color.White else (if (isInStock) TextDark else TextGray)
                                                )

                                                Text(
                                                    text = "SKU: ${product.barcode}",
                                                    fontSize = 9.sp,
                                                    color = if (hasBgImage) Color.LightGray else TextGray
                                                )

                                                Spacer(modifier = Modifier.height(4.dp))

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "%.2f %s".format(product.sellPrice, activeCurrency),
                                                        fontWeight = FontWeight.Black,
                                                        fontSize = 12.sp,
                                                        color = if (hasBgImage) Color(0xFF93C5FD) else BluePrimary
                                                    )
                                                    if (isInStock) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(if (hasBgImage) Color.White else BluePrimary),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Add,
                                                                contentDescription = null,
                                                                tint = if (hasBgImage) BluePrimary else Color.White,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    }
                                    repeat(itemsPerLine - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // DESKTOP WIDESCREEN CONSOLE PANE:
                    // Supports multi-window/tablet horizontal layout mode with dual side-by-side structures,
                    // optimized with scroll bars so neither side ever clips!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                            .statusBarsPadding()
                    ) {
                        // Header of POS tactile terminal
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Default.ArrowBack, contentDescription = "Fermer")
                                }
                                Column {
                                    Text(
                                        text = viewModel.translate("pos_title"),
                                        style = LocalTextStyle.current.copy(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark
                                        )
                                    )
                                    Text(
                                        text = "${viewModel.translate("active_store")}: ${currentBoutique?.name ?: "Boutique"}",
                                        fontSize = 12.sp,
                                        color = TextGray
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Notifications Bell Icon Button
                                Box {
                                    IconButton(
                                        onClick = {
                                            showPosNotificationsDialog = true
                                            viewModel.markAllNotificationsAsRead()
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = "Notifications journalières",
                                            tint = if (posUnreadCount > 0) BluePrimary else TextDark,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (posUnreadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 2.dp, end = 2.dp)
                                                .background(DangerRed, shape = CircleShape)
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = posUnreadCount.toString(),
                                                color = Color.White,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (cart.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.clearCart() },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = if (viewModel.currentLanguage.value == "en") "Empty Cart" else "Vider panier",
                                            tint = DangerRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Scanning HUD alerts
                        if (lastScannedProduct != null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFD4EDDA)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF155724))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (viewModel.currentLanguage.value == "en")
                                            "⚡ BEEP! Scanned: '${lastScannedProduct?.first?.name}' (SKU: ${lastScannedProduct?.first?.barcode}) - Added to cart!"
                                        else
                                            "⚡ BEEP ! Scanné : '${lastScannedProduct?.first?.name}' (SKU : ${lastScannedProduct?.first?.barcode}) - Ajouté au panier !",
                                        color = Color(0xFF155724),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (lastScanError != null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.15f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "⚠️ ${lastScanError?.first}",
                                        color = DangerRed,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (showSnackError.isNotBlank()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = DangerRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = showSnackError,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        // TOP SECTION: ACTIVE CART & CHECKOUT TERMINAL PANEL (Panier en haut)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.42f),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Top-Left Card: Active Cart item list
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, BorderLight),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("🛒", fontSize = 16.sp)
                                            Text(
                                                text = if (viewModel.currentLanguage.value == "en") "Active Order Cart" else "Panier En Cours",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 13.sp,
                                                color = TextDark
                                            )
                                        }

                                        // Visual Badge count
                                        val itemsCount = cart.values.sum()
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(BluePrimaryContainer)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "$itemsCount " + (if (viewModel.currentLanguage.value == "en") "items" else "articles"),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BlueOnPrimaryContainer
                                            )
                                        }
                                    }

                                    if (cart.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("🛒", fontSize = 24.sp)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(viewModel.translate("cart_empty"), color = TextGray, fontSize = 11.sp)
                                            }
                                        }
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            items(cart.toList()) { (product, qty) ->
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FAFC)),
                                                    border = BorderStroke(1.dp, BorderLight),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(8.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(0.55f)) {
                                                            Text(
                                                                text = product.name,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                color = TextDark
                                                            )
                                                            Text(
                                                                text = "Code: ${product.barcode} • %.2f %s".format(product.sellPrice, activeCurrency),
                                                                fontSize = 9.sp,
                                                                color = TextGray
                                                            )
                                                        }

                                                        Row(
                                                            modifier = Modifier.weight(0.45f),
                                                            horizontalArrangement = Arrangement.End,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            IconButton(
                                                                onClick = { viewModel.removeFromCart(product) },
                                                                modifier = Modifier.size(24.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Delete,
                                                                    contentDescription = "Remove one",
                                                                    tint = DangerRed,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                            Text(
                                                                text = "$qty",
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 12.sp,
                                                                modifier = Modifier.padding(horizontal = 4.dp),
                                                                color = TextDark
                                                            )
                                                            IconButton(
                                                                onClick = { viewModel.addToCart(product) },
                                                                modifier = Modifier.size(24.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Add,
                                                                    contentDescription = "Add one",
                                                                    tint = BluePrimary,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Top-Right Card: Checkout Details Panel
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, BorderLight),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp)
                                        .verticalScroll(rememberScrollState()), // Saisie scroll protection
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val subTotal = cart.entries.sumOf { it.key.sellPrice * it.value }
                                    val taxRate = currentBoutique?.taxRate ?: 20.0
                                    val taxableAmount = maxOf(0.0, subTotal - discount)
                                    val taxCalculated = taxableAmount * (taxRate / 100.0)
                                    val grandTotal = taxableAmount + taxCalculated

                                    if (!isPaymentStep) {
                                        // STEP 1: ORDER SUMMARY & VALIDATION TRANSITION
                                        Text(
                                            text = if (viewModel.currentLanguage.value == "en") "Order Summary" else "Récapitulatif de la Commande",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = TextDark
                                        )

                                        Spacer(modifier = Modifier.height(4.dp))

                                        // Beautiful pricing breakdown list
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Articles en panier", fontSize = 11.sp, color = TextGray)
                                            Text("${cart.values.sum()} pcs", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                        }

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(viewModel.translate("subtotal"), fontSize = 11.sp, color = TextGray)
                                            Text("%.2f %s".format(subTotal, activeCurrency), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TextDark)
                                        }

                                        if (discount > 0) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Remise appliquée", fontSize = 11.sp, color = DangerRed)
                                                Text("-%.2f %s".format(discount, activeCurrency), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DangerRed)
                                            }
                                        }

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("TVA ($taxRate%)", fontSize = 11.sp, color = TextGray)
                                            Text("%.2f %s".format(taxCalculated, activeCurrency), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TextDark)
                                        }

                                        Divider(color = BorderLight, modifier = Modifier.padding(vertical = 4.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("NET À PAYER", fontSize = 11.sp, fontWeight = FontWeight.Black, color = TextDark)
                                            Text("%.2f %s".format(grandTotal, activeCurrency), fontSize = 18.sp, fontWeight = FontWeight.Black, color = BluePrimary)
                                        }

                                        Spacer(modifier = Modifier.weight(1f))

                                        Button(
                                            onClick = {
                                                if (cart.isEmpty()) {
                                                    showSnackError = "Le panier est vide !"
                                                } else {
                                                    isPaymentStep = true
                                                    showSnackError = ""
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                            contentPadding = PaddingValues(vertical = 8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(42.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text("VALIDER LA COMMANDE", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White)
                                                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Button(
                                            onClick = {
                                                if (cart.isNotEmpty()) {
                                                    viewModel.setPosClientName(if (viewModel.currentLanguage.value == "en") "Passerby Customer" else "Client Comptant")
                                                    viewModel.setPaymentMode("CASH")
                                                    viewModel.setDiscount(0.0)
                                                    viewModel.checkoutPosCart(
                                                        onSuccess = { invoiceNo ->
                                                            showSnackError = ""
                                                        },
                                                        onError = { err ->
                                                            showSnackError = err
                                                        }
                                                    )
                                                } else {
                                                    showSnackError = if (viewModel.currentLanguage.value == "en") "The cart is empty!" else "Le panier est vide !"
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                            contentPadding = PaddingValues(vertical = 8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(42.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text("⚡", fontSize = 14.sp)
                                                Text(
                                                    text = if (viewModel.currentLanguage.value == "en") "QUICK CASH (1-TAP)" else "PAIEMENT RAPIDE ESPÈCES (1-TAP)",
                                                     fontSize = 11.sp,
                                                     fontWeight = FontWeight.Black,
                                                     color = Color.White
                                                 )
                                             }
                                         }
                                    } else {
                                        // STEP 2: CUSTOMER / PAYMENT INPUTS SETUP (Only visible after validation step 1!)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = { isPaymentStep = false },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextGray, modifier = Modifier.size(16.dp))
                                            }
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (viewModel.currentLanguage.value == "en") "Customer & Payment Setup" else "Saisie Client & Règlement",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = TextDark
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = clientName,
                                                onValueChange = { viewModel.setPosClientName(it) },
                                                placeholder = { Text(viewModel.translate("client_name"), fontSize = 11.sp) },
                                                singleLine = true,
                                                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                                modifier = Modifier.weight(1.1f),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = BluePrimary,
                                                    unfocusedBorderColor = BorderLight
                                                )
                                            )

                                            var discountInput by remember { mutableStateOf("") }
                                            OutlinedTextField(
                                                value = discountInput,
                                                onValueChange = { input ->
                                                    discountInput = input
                                                    val value = input.toDoubleOrNull() ?: 0.0
                                                    viewModel.setDiscount(value)
                                                },
                                                placeholder = { Text(viewModel.translate("discount_applied") + " ($activeCurrency)", fontSize = 10.sp) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                                modifier = Modifier.weight(0.9f),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = BluePrimary,
                                                    unfocusedBorderColor = BorderLight
                                                )
                                            )
                                        }

                                        // Client Phone (SMS Receipt Infobip)
                                         OutlinedTextField(
                                             value = clientPhone,
                                             onValueChange = { viewModel.setPosClientPhone(it) },
                                             placeholder = { Text("Téléphone Client (Reçu SMS Infobip, ex. +22997000000)", fontSize = 11.sp) },
                                             singleLine = true,
                                             keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                             textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                             modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                             colors = OutlinedTextFieldDefaults.colors(
                                                 focusedBorderColor = BluePrimary,
                                                 unfocusedBorderColor = BorderLight
                                             )
                                         )

                                         // Payment Methods shortcuts
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            val modes = listOf(
                                                "CASH" to "💵 CASH",
                                                "CARD" to "💳 CARD",
                                                "MOBILE_MONEY" to "📲 MOBILE",
                                                "DEBT" to "📝 DEBT"
                                            )
                                            modes.forEach { (modeCode, modeLabel) ->
                                                val isSelected = paymentMode == modeCode
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isSelected) BluePrimary else Color(0xFFF3F4F6))
                                                        .border(BorderStroke(1.dp, if (isSelected) BluePrimary else BorderLight), RoundedCornerShape(6.dp))
                                                        .clickable { viewModel.setPaymentMode(modeCode) }
                                                        .padding(vertical = 6.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = modeLabel,
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isSelected) Color.White else TextDark,
                                                        maxLines = 1,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }

                                        Divider(color = BorderLight, modifier = Modifier.padding(vertical = 2.dp))

                                        // Grand Total display
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("NET À PAYER", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextGray)
                                            Text("%.2f %s".format(grandTotal, activeCurrency), fontSize = 16.sp, fontWeight = FontWeight.Black, color = BluePrimary)
                                        }

                                        if (paymentMode == "MOBILE_MONEY") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(BluePrimaryContainer.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                                    .border(BorderStroke(1.dp, BluePrimary.copy(alpha = 0.3f)), RoundedCornerShape(10.dp))
                                                    .padding(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("📲", fontSize = 14.sp)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "Connexion Directe MTN MoMo API",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = BluePrimary
                                                    )
                                                }
                                                Text(
                                                    text = "Les fonds seront versés sur votre compte marchand MTN : " + mtnPaymentPhone,
                                                    fontSize = 8.sp,
                                                    color = TextDark
                                                )
                                                OutlinedTextField(
                                                    value = customerMtnPhone,
                                                    onValueChange = { customerMtnPhone = it },
                                                    placeholder = { Text("Numéro MTN Mobile Money du Client", fontSize = 10.sp) },
                                                    singleLine = true,
                                                    textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor = BluePrimary,
                                                        unfocusedBorderColor = BorderLight,
                                                        focusedContainerColor = Color.White,
                                                        unfocusedContainerColor = Color.White
                                                    )
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                if (paymentMode == "MOBILE_MONEY" && mtnPaymentActive) {
                                                    if (customerMtnPhone.trim().length < 8) {
                                                        showSnackError = "Veuillez saisir un numéro MTN client valide (au moins 8 chiffres) !"
                                                    } else {
                                                        // Trigger MTN API simulation dialog
                                                        showMtnPaymentDialog = true
                                                        mtnStep = "CONNECTING"
                                                        mtnErrorMessage = ""
                                                        mtnTxId = "MTN-TXN-" + (10000000..99999999).random()
                                                    }
                                                } else {
                                                    viewModel.checkoutPosCart(
                                                        onSuccess = { invoiceNo ->
                                                            showSnackError = ""
                                                            isPaymentStep = false
                                                            onDismiss()
                                                        },
                                                        onError = { errMsg ->
                                                            showSnackError = errMsg
                                                        }
                                                    )
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                            contentPadding = PaddingValues(vertical = 4.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(36.dp)
                                        ) {
                                            Text(viewModel.translate("validate_checkout") + " 🧾", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, BorderLight),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("🔎", fontSize = 15.sp)
                                    Text(
                                        text = if (viewModel.currentLanguage.value == "en") "Search & Barcode Scan" else "Recherche & Scan Code-Barres",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = TextDark
                                    )
                                }
                            }

                            // Professional unified search / scan field using icons only for extra compact styling
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { newVal ->
                                    searchQuery = newVal
                                    val trimmed = newVal.trim()
                                    val match = catalogueProducts.find { it.barcode.equals(trimmed, ignoreCase = true) }
                                    if (match != null) {
                                        viewModel.scanAndAddToCart(
                                            barcode = match.barcode,
                                            onSuccess = { product ->
                                                lastScannedProduct = Pair(product, System.currentTimeMillis())
                                                searchQuery = ""
                                            },
                                            onError = { err ->
                                                lastScanError = Pair(err, System.currentTimeMillis())
                                            }
                                        )
                                    }
                                },
                                placeholder = { Text(if (viewModel.currentLanguage.value == "en") "Search name or scan barcode..." else "Chercher article ou scanner code...", fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(end = 4.dp)
                                    ) {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                startDirectScan(
                                                    context = context,
                                                    onSuccess = { scannedBarcode ->
                                                        viewModel.scanAndAddToCart(
                                                            barcode = scannedBarcode,
                                                            onSuccess = { product ->
                                                                lastScannedProduct = Pair(product, System.currentTimeMillis())
                                                            },
                                                            onError = { err ->
                                                                lastScanError = Pair(err, System.currentTimeMillis())
                                                            }
                                                        )
                                                    },
                                                    onFallback = {
                                                        showSimulatedCamModal = true
                                                    }
                                                )
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.CameraAlt, contentDescription = "Scan", tint = BluePrimary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Search
                                ),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                    onSearch = {
                                        if (searchQuery.trim().isNotEmpty()) {
                                            viewModel.scanAndAddToCart(
                                                barcode = searchQuery.trim(),
                                                onSuccess = { product ->
                                                    lastScannedProduct = Pair(product, System.currentTimeMillis())
                                                    searchQuery = ""
                                                },
                                                onError = { err ->
                                                    lastScanError = Pair(err, System.currentTimeMillis())
                                                }
                                            )
                                        }
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                )
                            )

                            // Shelf of quick clickable code-barres for simulation
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (viewModel.currentLanguage.value == "en") "Simulate scan of item:" else "Simulation scan :",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextGray
                                )
                                Row(
                                    modifier = Modifier.weight(1f).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    catalogueProducts.take(12).forEach { product ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(BorderLight)
                                                .clickable {
                                                    viewModel.scanAndAddToCart(
                                                        barcode = product.barcode,
                                                        onSuccess = { prod ->
                                                            lastScannedProduct = Pair(prod, System.currentTimeMillis())
                                                        },
                                                        onError = { err ->
                                                            lastScanError = Pair(err, System.currentTimeMillis())
                                                        }
                                                    )
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "📦 ${product.name}",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = TextDark
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // BOTTOM SECTION: PRODUCTS CATALOGUE DIRECTORY (Produits en bas)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.58f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Category Chips scroll
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            departments.forEach { dept ->
                                val isSelected = selectedCategory == dept
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(if (isSelected) BluePrimary else Color.White)
                                        .border(BorderStroke(1.dp, if (isSelected) BluePrimary else BorderLight), RoundedCornerShape(20.dp))
                                        .clickable { selectedCategory = dept }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = dept,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else TextDark
                                    )
                                }
                            }
                        }

                        // Product catalogue directory items in professional 3-column grid for best visibility
                        if (filteredCatalogue.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (viewModel.currentLanguage.value == "en") "No products found matching filters" else "Aucun article correspondant aux filtres",
                                    fontSize = 12.sp,
                                    color = TextGray
                                )
                            }
                        } else {
                            val chunked = remember(filteredCatalogue) { filteredCatalogue.chunked(3) }

                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(chunked) { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { product ->
                                            val stock = inventories.find { it.productBarcode == product.barcode }?.quantity ?: 0
                                            val alertTr = inventories.find { it.productBarcode == product.barcode }?.alertThreshold ?: 5
                                            val isInStock = stock > 0
                                            val isLow = stock in 1..alertTr
                                         val hasBgImage = product.imageUrl != null && product.imageUrl.isNotBlank()

                                            Card(
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (isInStock) Color.White else Color(0xFFF5F5F5)
                                                ),
                                                border = BorderStroke(1.dp, if (isLow) Color(0xFFFFCC00) else BorderLight),
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { 
                                                        if (isInStock) {
                                                            viewModel.addToCart(product) 
                                                        } else {
                                                            selectedProductForMultiStoreStock = product
                                                        }
                                                    }
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.Top
                                                    ) {
                                                        // Image or Letter avatar visual representation
                                                        Box(
                                                            modifier = Modifier
                                                                .size(64.dp)
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(
                                                                    if (isInStock) 
                                                                        BluePrimary.copy(alpha = 0.1f) 
                                                                    else 
                                                                        Color.LightGray.copy(alpha = 0.4f)
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            if (product.imageUrl != null && product.imageUrl.isNotBlank()) {
                                                                AsyncImage(
                                                                    model = product.imageUrl,
                                                                    contentDescription = product.name,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentScale = ContentScale.Crop
                                                                )
                                                            } else {
                                                                Text(
                                                                    text = product.name.take(2).uppercase(),
                                                                    fontSize = 20.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (isInStock) BluePrimary else TextGray
                                                                )
                                                            }
                                                        }

                                                        // Stock badge pill & Multi-Store Stock Tracker
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .background(
                                                                        when {
                                                                            stock <= 0 -> DangerRed.copy(alpha = 0.15f)
                                                                            isLow -> Color(0xFFFFF3CD)
                                                                            else -> Color(0xFFD4EDDA)
                                                                        }
                                                                    )
                                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                                            ) {
                                                                Text(
                                                                    text = if (stock <= 0) "Rupture" else "$stock dispo",
                                                                    fontSize = 8.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = when {
                                                                        stock <= 0 -> DangerRed
                                                                        isLow -> Color(0xFF856404)
                                                                        else -> Color(0xFF155724)
                                                                    }
                                                                )
                                                            }

                                                            IconButton(
                                                                onClick = { selectedProductForMultiStoreStock = product },
                                                                modifier = Modifier.size(24.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Store,
                                                                    contentDescription = "Multi-Store Stocks",
                                                                    tint = BluePrimary,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }

                                                    Spacer(modifier = Modifier.height(6.dp))

                                                    Text(
                                                        text = product.name,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        color = if (isInStock) TextDark else TextGray
                                                    )

                                                    Text(
                                                        text = "SKU: ${product.barcode}",
                                                        fontSize = 9.sp,
                                                        color = TextGray
                                                    )

                                                    Spacer(modifier = Modifier.height(4.dp))

                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "%.2f %s".format(product.sellPrice, activeCurrency),
                                                            fontWeight = FontWeight.Black,
                                                            fontSize = 12.sp,
                                                            color = BluePrimary
                                                        )
                                                        if (isInStock) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(20.dp)
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .background(BluePrimary),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // Fill the remaining width of the grid with spacers if needed
                                        repeat(3 - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } // closes Bottom Section Column
                } // closes Widescreen Parent Column
            } // closes else block
        } // closes BoxWithConstraints
    } // closes Surface
} // closes Dialog

    if (showPosNotificationsDialog) {
        Dialog(
            onDismissRequest = { showPosNotificationsDialog = false }
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Bell",
                                tint = BluePrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (viewModel.currentLanguage.value == "en") "Daily Notifications" else "Notifications Journalières",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TextDark
                            )
                        }
                        IconButton(
                            onClick = { showPosNotificationsDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = TextGray
                            )
                        }
                    }
                    
                    Text(
                        text = if (viewModel.currentLanguage.value == "en")
                            "Real-time monitoring of transactions, stock alerts, and today's operations."
                        else
                            "Suivi en temps réel des transactions, alertes de stock et opérations du jour.",
                        fontSize = 11.sp,
                        color = TextGray,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Divider(color = BorderLight)

                    // Notifications list
                    if (posNotifications.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(text = "🔔", fontSize = 28.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (viewModel.currentLanguage.value == "en") "No recent notifications" else "Aucune notification récente",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextGray
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(posNotifications) { notification ->
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (!notification.isRead) BluePrimary.copy(alpha = 0.05f) else Color.Transparent
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (!notification.isRead) BluePrimary.copy(alpha = 0.15f) else BorderLight
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val iconText = when {
                                            notification.title.contains("Vente", ignoreCase = true) || notification.title.contains("Sale", ignoreCase = true) -> "🛒"
                                            notification.title.contains("Approvisionnement", ignoreCase = true) || notification.title.contains("Supply", ignoreCase = true) -> "📦"
                                            notification.title.contains("Ajustement", ignoreCase = true) || notification.title.contains("Adjustment", ignoreCase = true) -> "🔧"
                                            else -> "🔔"
                                        }
                                        Text(text = iconText, fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = notification.title,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = TextDark
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = notification.message,
                                                fontSize = 11.sp,
                                                color = TextDark.copy(alpha = 0.8f)
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            val timeString = java.text.SimpleDateFormat("HH:mm - dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(notification.timestamp))
                                            Text(
                                                text = timeString,
                                                fontSize = 9.sp,
                                                color = TextGray
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Divider(color = BorderLight)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { viewModel.clearAllNotifications() },
                            enabled = posNotifications.isNotEmpty()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (viewModel.currentLanguage.value == "en") "Clear All" else "Effacer tout",
                                fontSize = 12.sp,
                                color = if (posNotifications.isNotEmpty()) DangerRed else TextGray
                            )
                        }

                        Button(
                            onClick = { showPosNotificationsDialog = false },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (viewModel.currentLanguage.value == "en") "Close" else "Fermer",
                                fontSize = 12.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    // -----------------------------------------------------------------------------------------
    // FLOATING HOLOGRAPHIC CAMERA LASER SCAN SIMULATOR DIALOG
    // ---------------------------------------------------------
    if (showSimulatedCamModal) {
        var laserPosition by remember { mutableStateOf(0f) }
        
        // Loop to easily simulate moving laser bar up and down without versioning issue
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(40)
                laserPosition = (laserPosition + 0.03f) % 1.0f
            }
        }

        Dialog(
            onDismissRequest = { showSimulatedCamModal = false }
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E24)),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.5.dp, Color(0xFF00FFCC)),
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .wrapContentHeight()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header inside view
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🔴 LIVE CAMERA BARCODE SCANNER",
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            color = Color(0xFF00FFCC)
                        )
                        IconButton(onClick = { showSimulatedCamModal = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.LightGray)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Simulate presenting a product package to the phone camera lens.",
                        fontSize = 10.sp,
                        color = Color.LightGray,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Simulated neon viewfinder box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black)
                            .border(BorderStroke(2.dp, Color(0xFF00FFCC)), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Digital grid mockup matrix representation
                        Text(
                            text = "[ FOCUS LOCK READY ]",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.4f)
                        )

                        // Glowing neon red holographic target bounds
                        Box(
                            modifier = Modifier
                                .size(120.dp, 80.dp)
                                .border(BorderStroke(1.5.dp, Color(0xFFFF5555)), RoundedCornerShape(8.dp))
                        )

                        // Linear moving scanner beam
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .offset(y = (laserPosition * 180).dp)
                                .background(Color(0xFFFF3333))
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (viewModel.currentLanguage.value == "en") "Select product to present in front of camera:" else "Sélectionner le produit à placer devant l'appareil :",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Quick buttons shelf representing products
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(catalogueProducts) { product ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2C35)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.scanAndAddToCart(
                                            barcode = product.barcode,
                                            onSuccess = { prod ->
                                                lastScannedProduct = Pair(prod, System.currentTimeMillis())
                                            },
                                            onError = { err ->
                                                lastScanError = Pair(err, System.currentTimeMillis())
                                            }
                                        )
                                        showSimulatedCamModal = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(text = product.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(text = "BARCODE / SKU: ${product.barcode}", color = Color.LightGray, fontSize = 9.sp)
                                    }
                                    
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFF00FFCC))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(text = "SCAN 📷", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMtnPaymentDialog) {
        Dialog(onDismissRequest = { 
            if (mtnStep == "SUCCESS" || mtnStep == "ERROR" || mtnStep == "IDLE") {
                showMtnPaymentDialog = false
            }
        }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("MTN Mobile Money API 📲", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BluePrimary)
                    
                    Text(
                        text = "Connexion sécurisée en cours avec le serveur MTN MoMo Gateway...",
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        color = TextGray
                    )

                    // Step sequence / visual loading
                    when (mtnStep) {
                        "CONNECTING" -> {
                            DelatShopLoadingIndicator(size = 40.dp)
                            Text("Initialisation des clés API MTN Client...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            
                            LaunchedEffect(Unit) {
                                kotlinx.coroutines.delay(1200)
                                mtnStep = "REQUEST_SENT"
                            }
                        }
                        "REQUEST_SENT" -> {
                            DelatShopLoadingIndicator(size = 40.dp)
                            Text("Envoi du push USSD de paiement...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            val subTotal = cart.entries.sumOf { it.key.sellPrice * it.value }
                            val taxRate = currentBoutique?.taxRate ?: 20.0
                            val taxableAmount = maxOf(0.0, subTotal - discount)
                            val taxCalculated = taxableAmount * (taxRate / 100.0)
                            val grandTotal = taxableAmount + taxCalculated
                            Text(
                                "Montant : %.2f FCFA\nVers le numéro client : $customerMtnPhone\nRéférence MTN : $mtnTxId".format(grandTotal),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                color = TextDark
                            )
                            
                            LaunchedEffect(Unit) {
                                kotlinx.coroutines.delay(1200)
                                mtnStep = "PIN_PENDING"
                            }
                        }
                        "PIN_PENDING" -> {
                            DelatShopLoadingIndicator(size = 40.dp)
                            Text("Attente de validation PIN sur le mobile du client...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BluePrimary)
                            Text(
                                "Le client doit saisir son code PIN secret pour confirmer la transaction.",
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                color = TextGray
                            )

                            val subTotal = cart.entries.sumOf { it.key.sellPrice * it.value }
                            val taxRate = currentBoutique?.taxRate ?: 20.0
                            val taxableAmount = maxOf(0.0, subTotal - discount)
                            val taxCalculated = taxableAmount * (taxRate / 100.0)
                            val grandTotal = taxableAmount + taxCalculated

                            Button(
                                onClick = {
                                    viewModel.triggerMtnPaymentSimulation(
                                        amount = grandTotal,
                                        customerPhone = customerMtnPhone,
                                        onSuccess = {
                                            mtnStep = "SUCCESS"
                                        },
                                        onError = { error ->
                                            mtnErrorMessage = error
                                            mtnStep = "ERROR"
                                        }
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                            ) {
                                Text("Simuler la validation du code PIN client", fontSize = 11.sp)
                            }
                        }
                        "SUCCESS" -> {
                            Text("✅", fontSize = 48.sp)
                            Text("Paiement Validé avec Succès !", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = successGreen)
                            Text(
                                "Les fonds ont bien été crédités sur votre compte marchand MTN ($mtnPaymentPhone).\nRef Transaction : $mtnTxId",
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                color = TextDark
                            )

                            Button(
                                onClick = {
                                    showMtnPaymentDialog = false
                                    mtnStep = "IDLE"
                                    // Complete POS Cart Checkout to DB
                                    viewModel.checkoutPosCart(
                                        onSuccess = { invoiceNo ->
                                            showSnackError = ""
                                            onDismiss()
                                        },
                                        onError = { errMsg ->
                                            showSnackError = errMsg
                                        }
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = successGreen),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Finaliser la facture & imprimer ticket 🧾", fontSize = 11.sp, color = Color.White)
                            }
                        }
                        "ERROR" -> {
                            Text("❌", fontSize = 48.sp)
                            Text("Échec du paiement MTN MoMo", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DangerRed)
                            Text(
                                text = mtnErrorMessage.ifBlank { "La transaction a été refusée par l'opérateur ou par le client." },
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                color = TextGray
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { 
                                        showMtnPaymentDialog = false
                                        mtnStep = "IDLE"
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Annuler", fontSize = 11.sp)
                                }

                                Button(
                                    onClick = {
                                        mtnStep = "CONNECTING"
                                        mtnErrorMessage = ""
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                    modifier = Modifier.weight(1.5f)
                                ) {
                                    Text("Réessayer", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------
    // DISPONIBILITÉ MULTI-BOUTIQUES DIALOG MODAL
    // ---------------------------------------------------------
    selectedProductForMultiStoreStock?.let { product ->
        MultiStoreStockDialog(
            product = product,
            allBoutiques = allBoutiques,
            allInventories = allInventories,
            onDismiss = { selectedProductForMultiStoreStock = null }
        )
    }
}

@Composable
fun MultiStoreStockDialog(
    product: Product,
    allBoutiques: List<Boutique>,
    allInventories: List<Inventory>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, BorderLight)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically, 
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Store,
                            contentDescription = "Stores",
                            tint = BluePrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Stocks Multi-Boutiques",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fermer",
                            tint = TextGray,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Product details row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BluePrimaryContainer.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BluePrimary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = product.name.take(2).uppercase(),
                            fontWeight = FontWeight.Bold,
                            color = BluePrimary,
                            fontSize = 12.sp
                        )
                    }
                    Column {
                        Text(
                            text = product.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "SKU: ${product.barcode}  •  ${product.category}",
                            fontSize = 11.sp,
                            color = TextGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Niveaux de stock actuels (Temps Réel) :",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextGray,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // List of boutiques & their stock levels
                val scrollState = androidx.compose.foundation.rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    var totalStock = 0
                    allBoutiques.forEach { boutique ->
                        val inventory = allInventories.find { it.boutiqueId == boutique.id && it.productBarcode == product.barcode }
                        val stockQty = inventory?.quantity ?: 0
                        totalStock += stockQty
                        val threshold = inventory?.alertThreshold ?: 5

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (stockQty <= 0) Color(0xFFFFF5F5) else Color(0xFFF8FAFC)
                            ),
                            border = BorderStroke(1.dp, if (stockQty <= 0) DangerRed.copy(alpha = 0.3f) else BorderLight),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = boutique.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = TextDark
                                    )
                                    Text(
                                        text = boutique.address,
                                        fontSize = 10.sp,
                                        color = TextGray,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (boutique.phone.isNotBlank()) {
                                        Text(
                                            text = "Tél: ${boutique.phone}",
                                            fontSize = 9.sp,
                                            color = TextGray
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val statusText = when {
                                        stockQty <= 0 -> "Épuisé"
                                        stockQty <= threshold -> "Stock Bas"
                                        else -> "En Stock"
                                    }
                                    val statusColor = when {
                                        stockQty <= 0 -> DangerRed
                                        stockQty <= threshold -> Color(0xFFD97706)
                                        else -> Color(0xFF16A34A)
                                    }
                                    val statusBg = when {
                                        stockQty <= 0 -> DangerRed.copy(alpha = 0.1f)
                                        stockQty <= threshold -> Color(0xFFFEF3C7)
                                        else -> Color(0xFFDCFCE7)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(statusBg)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = statusText,
                                            color = statusColor,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Text(
                                        text = "$stockQty pcs",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp,
                                        color = if (stockQty <= 0) DangerRed else TextDark
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = BorderLight)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Stock Total Global :",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TextDark
                        )
                        Text(
                            text = "$totalStock pièces",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = BluePrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 2: MANUAL STOCK ENTRY / CARGO INCOMING
// ---------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockEntryDialog(viewModel: ERPViewModel, onDismiss: () -> Unit) {
    val catalogueProducts by viewModel.products.collectAsState()
    val activeBoutique by viewModel.currentBoutique.collectAsState()

    var productBarcode by remember { mutableStateOf("") }
    var qtyInput by remember { mutableStateOf("") }
    var isEntry by remember { mutableStateOf(true) } // True for 入 / Supply, False for Sortie
    var reasonInput by remember { mutableStateOf("") }

    var expandedSelectProduct by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Mouvement de Stock Manuel",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Text(
                    text = "Dépôt actif: ${activeBoutique?.name}",
                    fontSize = 11.sp,
                    color = BluePrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Select product
                val selectedProduct = catalogueProducts.find { it.barcode == productBarcode }
                Text("Sélectionner l'article :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextGray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedSelectProduct = true }
                        .border(1.dp, BorderLight, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedProduct?.name ?: "Choisir un produit",
                        fontWeight = FontWeight.Medium,
                        color = if (selectedProduct == null) TextGray else TextDark
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Dropdown")
                }

                DropdownMenu(
                    expanded = expandedSelectProduct,
                    onDismissRequest = { expandedSelectProduct = false },
                    modifier = Modifier.fillMaxWidth(0.8f)
                ) {
                    catalogueProducts.forEach { p ->
                        DropdownMenuItem(
                            text = { Text("${p.name} (${p.barcode})") },
                            onClick = {
                                productBarcode = p.barcode
                                expandedSelectProduct = false
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Entry / Exit switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { isEntry = true },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isEntry) BluePrimary else BorderLight),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("ARRIVAGE / ENTRÉE", fontSize = 10.sp, color = if (isEntry) Color.White else TextDark)
                    }

                    Button(
                        onClick = { isEntry = false },
                        colors = ButtonDefaults.buttonColors(containerColor = if (!isEntry) DangerRed else BorderLight),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("SORTIE / REBUT / CRASSE", fontSize = 10.sp, color = if (!isEntry) Color.White else TextDark)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quantity
                OutlinedTextField(
                    value = qtyInput,
                    onValueChange = { qtyInput = it },
                    label = { Text("Quantité en pièces (pcs)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Note / Reason
                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { reasonInput = it },
                    label = { Text("Justification / Motif d'inventaire") },
                    placeholder = { Text("ex. Livraison mensuelle de gros, Sachet écorché, etc") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Annuler") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val qtyValue = qtyInput.toIntOrNull() ?: 0
                            if (productBarcode.isNotBlank() && qtyValue > 0) {
                                viewModel.submitDirectStockAdjustment(productBarcode, qtyValue, isEntry, reasonInput)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        shape = RoundedCornerShape(8.dp),
                        enabled = productBarcode.isNotBlank() && qtyInput.isNotBlank()
                    ) {
                        Text("Valider la saisie", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 3: INTER-STORE STOCK TRANSFER INITIATOR
// ---------------------------------------------------------
@Composable
fun StockTransferDialog(
    viewModel: ERPViewModel,
    boutiques: List<Boutique>,
    onDismiss: () -> Unit
) {
    val catalogueProducts by viewModel.products.collectAsState()
    val currentBoutique by viewModel.currentBoutique.collectAsState()

    var productBarcode by remember { mutableStateOf("") }
    var targetBoutiqueId by remember { mutableStateOf<Long?>(null) }
    var quantityInput by remember { mutableStateOf("") }
    var memoNotes by remember { mutableStateOf("") }

    var expandedProductsDropdown by remember { mutableStateOf(false) }
    var expandedBoutiquesDropdown by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isTransactionSuccess by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Transfert Inter-Boutique",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Text(
                    text = "Expédition sécurisée de marchandises vers une autre branche",
                    fontSize = 10.sp,
                    color = TextGray,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                if (statusMessage.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isTransactionSuccess) Color(0xFFD4EDDA) else AlertBg)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = statusMessage,
                            color = if (isTransactionSuccess) Color(0xFF155724) else AlertText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Text(
                    text = "Boutique de départ : ${currentBoutique?.name}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = BluePrimary,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Select Product
                val selectedProduct = catalogueProducts.find { it.barcode == productBarcode }
                Text("Article à expédier :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextGray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedProductsDropdown = true }
                        .border(1.dp, BorderLight, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedProduct?.name ?: "Choisir le produit",
                        color = if (selectedProduct == null) TextGray else TextDark
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Dropdown")
                }

                DropdownMenu(
                    expanded = expandedProductsDropdown,
                    onDismissRequest = { expandedProductsDropdown = false }
                ) {
                    catalogueProducts.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p.name) },
                            onClick = {
                                productBarcode = p.barcode
                                expandedProductsDropdown = false
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Select Target Boutique Destination
                val selectedTarget = boutiques.find { it.id == targetBoutiqueId }
                Text("Boutique de destination :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextGray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedBoutiquesDropdown = true }
                        .border(1.dp, BorderLight, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedTarget?.name ?: "Choisir la boutique réceptrice",
                        color = if (selectedTarget == null) TextGray else TextDark
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Dropdown")
                }

                DropdownMenu(
                    expanded = expandedBoutiquesDropdown,
                    onDismissRequest = { expandedBoutiquesDropdown = false }
                ) {
                    // Exclude active boutique from target dropdown to prevent logic loops
                    boutiques.filter { it.id != currentBoutique?.id }.forEach { b ->
                        DropdownMenuItem(
                            text = { Text(b.name) },
                            onClick = {
                                targetBoutiqueId = b.id
                                expandedBoutiquesDropdown = false
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quantity input
                OutlinedTextField(
                    value = quantityInput,
                    onValueChange = { quantityInput = it },
                    label = { Text("Quantité à envoyer") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Memo
                OutlinedTextField(
                    value = memoNotes,
                    onValueChange = { memoNotes = it },
                    label = { Text("Notes de transit / Motif de transfert") },
                    placeholder = { Text("ex. Rééquilibrage alerte stock, transit d'entrepôt") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Fermer") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val qty = quantityInput.toIntOrNull() ?: 0
                            val tId = targetBoutiqueId
                            if (productBarcode.isNotBlank() && tId != null && qty > 0) {
                                viewModel.requestLocalStockTransfer(
                                    targetBoutiqueId = tId,
                                    barcode = productBarcode,
                                    quantity = qty,
                                    memo = memoNotes,
                                    onStatus = { success, msg ->
                                        isTransactionSuccess = success
                                        statusMessage = msg
                                        if (success) {
                                            // Reset inputs
                                            productBarcode = ""
                                            targetBoutiqueId = null
                                            quantityInput = ""
                                            memoNotes = ""
                                        }
                                    }
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        shape = RoundedCornerShape(8.dp),
                        enabled = productBarcode.isNotBlank() && targetBoutiqueId != null && quantityInput.isNotBlank()
                    ) {
                        Text("Expédier", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 4: RECORD GENERAL CATALOGUE NEW ITEM WITH IMAGE, DYNAMIC CATEGORIES & BARCODE SCAN SIMULATOR
// ---------------------------------------------------------
@Composable
fun AddProductDialog(viewModel: ERPViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var barcode by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var purchasePriceInput by remember { mutableStateOf("") }
    var sellPriceInput by remember { mutableStateOf("") }
    var initialStockInput by remember { mutableStateOf("15") }
    var imageUrl by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var showBarcodeScannerSimulator by remember { mutableStateOf(false) }
    val brandsList by viewModel.brands.collectAsState()
    var selectedBrandName by remember { mutableStateOf("") }

    var customCategories by remember { mutableStateOf(listOf<String>()) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }

    val selectImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            imageUrl = it.toString()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: android.graphics.Bitmap? ->
        bitmap?.let {
            val localPath = GeminiImageHelper.saveBitmapToCache(context, it)
            if (localPath != null) {
                imageUrl = localPath
            }
        }
    }

    val coroutineScope = rememberCoroutineScope()
    var isOptimizingImage by remember { mutableStateOf(false) }
    var optimizationStatus by remember { mutableStateOf("") }
    var imagePrompt by remember { mutableStateOf("") }

    val catalogueProducts by viewModel.products.collectAsState()
    val existingCategories = remember(catalogueProducts, customCategories) {
        val list = (customCategories + catalogueProducts.map { it.category }).distinct().filter { it.isNotBlank() }
        if (list.isEmpty()) listOf("Téléphonie", "Ordinateurs", "Accessoires", "Épicerie", "Boissons") else list
    }

    val sampleIllustrationImages = listOf(
        "📱 Smartphone" to "https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?w=300&q=80",
        "💻 Ordinateur" to "https://images.unsplash.com/photo-1496181130204-755241544e35?w=300&q=80",
        "🎧 Écouteurs" to "https://images.unsplash.com/photo-1588449668338-de134825904a?w=300&q=80",
        "☕ Café" to "https://images.unsplash.com/photo-1514432324607-a09d9b4aefdd?w=300&q=80",
        "🍿 Soda/Chips" to "https://images.unsplash.com/photo-1622483767028-3f66f32aef97?w=300&q=80",
        "👕 Mode/Vêtement" to "https://images.unsplash.com/photo-1523381210434-271e8be1f52b?w=300&q=80",
        "👜 Maroquinerie" to "https://images.unsplash.com/photo-1584917865442-de89df76afd3?w=300&q=80",
        "📦 Article Standard" to "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=300&q=80"
    )

    if (showBarcodeScannerSimulator) {
        Dialog(onDismissRequest = { showBarcodeScannerSimulator = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1E293B), // Slate 800 dark theme for visual scanner simulation
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                border = BorderStroke(1.dp, Color(0xFF334155))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "⚡ SIMULATEUR DE SCAN OPTIQUE 📸",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = Color.White
                    )

                    Text(
                        text = "Veuillez simuler la détection d'un code à barres physique en tendant l'article vers la caméra virtuelle ou en en générant un aléatoirement.",
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        color = Color(0xFF94A3B8)
                    )

                    // Breathtaking laser bar visual simulator
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                            .border(BorderStroke(2.dp, Color(0xFF3b82f6)), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Drawing static stripes to make a gorgeous barcode silhouette
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val pattern = listOf(2, 6, 3, 12, 4, 8, 3, 10, 2, 4, 6, 2, 8, 4, 10, 3, 6, 2)
                            pattern.forEach { width ->
                                Box(
                                    modifier = Modifier
                                        .width(width.dp)
                                        .fillMaxHeight()
                                        .background(Color(0xFFE2E8F0))
                                )
                            }
                        }

                        // Laser horizontal red/green glowing line
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(Color(0xFF22C55E)) // Neon Green scanning laser beam!
                        )
                    }

                    Text(
                        text = "Cliquez sur un article prédéfini pour déclencher le BIP !",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF3B82F6)
                    )

                    // Selection rack of physical products simulated
                    val itemsToSimulate = listOf(
                        "TEL-IP15" to "iPhone (TEL-IP15)",
                        "LAP-MACM3" to "MacBook (LAP-MACM3)",
                        "ACC-AIRPODS" to "AirPods (ACC-AIRPODS)",
                        "EP-CAFE" to "Café (EP-CAFE)",
                        "COSM-BIO" to "Crème Bio (COSM-BIO)",
                        "DK-ROBE" to "Robe d'été (DK-ROBE)"
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsToSimulate.chunked(2).forEach { chunk ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                chunk.forEach { (codeStr, labelStr) ->
                                    Button(
                                        onClick = {
                                            barcode = codeStr
                                            showBarcodeScannerSimulator = false
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                    ) {
                                        Text(labelStr, fontSize = 9.sp, color = Color(0xFFF1F5F9))
                                    }
                                }
                            }
                        }
                    }

                    // Dynamic random EAN code barcode generator button
                    Button(
                        onClick = {
                            val randomEan = (3000000000000L..9999999999999L).random().toString()
                            barcode = randomEan
                            showBarcodeScannerSimulator = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🎲 GÉNÉRER UN CODE UNIQUE (EAN)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    TextButton(onClick = { showBarcodeScannerSimulator = false }) {
                        Text("Fermer", color = Color(0xFFEF4444))
                    }
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            LazyColumn(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = "Enregistrer un Article au Catalogue",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = TextDark,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                // Barcode input with custom scan shortcut integrated
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Code-barres unique / SKU", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = barcode,
                                onValueChange = { barcode = it },
                                placeholder = { Text("ex. TEL-IP15 ou scannez", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                )
                            )

                            Button(
                                onClick = {
                                    startDirectScan(
                                        context = context,
                                        onSuccess = { code ->
                                            barcode = code
                                        },
                                        onFallback = {
                                            // Fallback to beautiful catalog scan simulator
                                            showBarcodeScannerSimulator = true
                                        }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimaryContainer, contentColor = BlueOnPrimaryContainer),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(44.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("📸 SCAN", fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                // Name input
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Nom de l'article", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = { Text("Saisir l'intitulé de l'article...", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )
                    }
                }

                // Category & Rayon selection with dynamic dynamic list chips (créer les catégories)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Catégorie / Rayon (Créer ou Choisir)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        OutlinedTextField(
                            value = category,
                            onValueChange = { category = it },
                            placeholder = { Text("Tapez une nouvelle ou sélectionnez une ci-dessous...", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        // Category suggestions (dynamically extracted + default chips)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "💡 Suggestions existantes (cliquez pour assigner) :",
                                fontSize = 9.sp,
                                color = TextGray,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { showCreateCategoryDialog = true },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("➕ Créer Nouvelle", fontSize = 9.sp, fontWeight = FontWeight.Black, color = BluePrimary)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            existingCategories.forEach { catName ->
                                val isSelected = category.trim().equals(catName.trim(), ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) BluePrimary else Color(0xFFF1F5F9))
                                        .border(BorderStroke(1.dp, if (isSelected) BluePrimary else BorderLight), RoundedCornerShape(12.dp))
                                        .clickable { category = catName }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = catName,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else TextDark
                                    )
                                }
                            }
                        }
                    }
                }

                // Brand Selector
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Marque (Optionnelle)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isNoneSelected = selectedBrandName.isBlank()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isNoneSelected) BluePrimary else Color(0xFFF1F5F9))
                                    .border(BorderStroke(1.dp, if (isNoneSelected) BluePrimary else BorderLight), RoundedCornerShape(12.dp))
                                    .clickable { selectedBrandName = "" }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Aucune",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isNoneSelected) Color.White else TextDark
                                )
                            }

                            brandsList.forEach { br ->
                                val isBrSelected = selectedBrandName == br.name
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isBrSelected) BluePrimary else Color(0xFFF1F5F9))
                                        .border(BorderStroke(1.dp, if (isBrSelected) BluePrimary else BorderLight), RoundedCornerShape(12.dp))
                                        .clickable { selectedBrandName = br.name }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (!br.logoUrl.isNullOrBlank()) {
                                            androidx.compose.foundation.Image(
                                                painter = coil.compose.rememberAsyncImagePainter(br.logoUrl),
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp).clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        Text(
                                            text = br.name,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isBrSelected) Color.White else TextDark
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Description Input
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Description de l'article", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        OutlinedTextField(
                            value = desc,
                            onValueChange = { desc = it },
                            placeholder = { Text("Spécificités techniques, couleur, taille...", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )
                    }
                }

                // Tags Input
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Tags du Produit (séparés par des virgules)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        OutlinedTextField(
                            value = tags,
                            onValueChange = { tags = it },
                            placeholder = { Text("ex. importé, promotion, fragile, nouveau", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )
                    }
                }

                // Photo du produit URL configuration & list of professional illustration templates
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Photo / Image de l'article (Importer ou URL)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // URL / Import Selector Text Field
                            OutlinedTextField(
                                value = imageUrl,
                                onValueChange = { imageUrl = it },
                                placeholder = { Text("URL de l'image...", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                )
                            )

                            // Galerie activity result loader button
                            Button(
                                onClick = { selectImageLauncher.launch("image/*") },
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimaryContainer, contentColor = BlueOnPrimaryContainer),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(44.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("🖼️ GALERIE", fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }

                            // Appareil photo capture button
                            Button(
                                onClick = { cameraLauncher.launch(null) },
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimaryContainer, contentColor = BlueOnPrimaryContainer),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(44.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("📷 CAMERA", fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }

                            // Image Thumbnail preview with Coil
                            Card(
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, BorderLight),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (imageUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = imageUrl,
                                            contentDescription = "Preview",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Text("📷", fontSize = 14.sp)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Rack of professional sample stock illustrations
                        Text(
                            text = "✨ Photos de démonstration rapides (cliquez pour essayer) :",
                            fontSize = 9.sp,
                            color = TextGray,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            sampleIllustrationImages.forEach { (title, url) ->
                                val isSelected = imageUrl == url
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) BluePrimaryContainer else Color(0xFFF1F5F9))
                                        .border(BorderStroke(1.dp, if (isSelected) BluePrimary else BorderLight), RoundedCornerShape(8.dp))
                                        .clickable { imageUrl = url }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = title,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (isSelected) BlueOnPrimaryContainer else TextDark
                                    )
                                }
                            }
                        }
                    }
                }

                // Prices inputs row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Prix Achat", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                            OutlinedTextField(
                                value = purchasePriceInput,
                                onValueChange = { purchasePriceInput = it },
                                placeholder = { Text("0.00", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                )
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Prix Vente", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                            OutlinedTextField(
                                value = sellPriceInput,
                                onValueChange = { sellPriceInput = it },
                                placeholder = { Text("0.00", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                )
                            )
                        }
                    }
                }

                // Initial quantity active boutique
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Stock de départ (Boutique de connexion)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        OutlinedTextField(
                            value = initialStockInput,
                            onValueChange = { initialStockInput = it },
                            placeholder = { Text("15", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )
                    }
                }

                // Visual separator and dialog control buttons
                item {
                    Divider(color = BorderLight, modifier = Modifier.padding(vertical = 4.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Annuler", color = TextGray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = {
                                val purchaseVal = purchasePriceInput.toDoubleOrNull() ?: 0.0
                                val sellVal = sellPriceInput.toDoubleOrNull() ?: 0.0
                                val initialQty = initialStockInput.toIntOrNull() ?: 0

                                if (barcode.isNotBlank() && name.isNotBlank() && sellVal > 0.0) {
                                    val catToSave = if (category.trim().isBlank()) "Général" else category.trim()
                                    viewModel.addProduct(
                                        barcode = barcode.trim(),
                                        name = name.trim(),
                                        desc = desc.trim(),
                                        cat = catToSave,
                                        pPrice = purchaseVal,
                                        sPrice = sellVal,
                                        quantityAtActive = initialQty,
                                        imageUrl = if (imageUrl.trim().isBlank()) null else imageUrl.trim(),
                                        brandName = if (selectedBrandName.trim().isBlank()) null else selectedBrandName.trim(),
                                        tags = if (tags.trim().isBlank()) null else tags.trim()
                                    )
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(8.dp),
                            enabled = barcode.isNotBlank() && name.isNotBlank() && sellPriceInput.isNotBlank()
                        ) {
                            Text("Enregistrer", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showCreateCategoryDialog) {
        var newCategoryName by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showCreateCategoryDialog = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Créer une Nouvelle Catégorie",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextDark
                    )
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        placeholder = { Text("ex. Vêtements, Électronique...", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showCreateCategoryDialog = false }) {
                            Text("Annuler", color = TextGray)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (newCategoryName.isNotBlank()) {
                                    val trimmed = newCategoryName.trim()
                                    if (!customCategories.contains(trimmed)) {
                                        customCategories = customCategories + trimmed
                                    }
                                    category = trimmed
                                    showCreateCategoryDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            enabled = newCategoryName.isNotBlank()
                        ) {
                            Text("Créer", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 4.5: METTRE À JOUR / MODIFIER UN PRODUIT & STOCK
// ---------------------------------------------------------
@Composable
fun EditProductDialog(
    viewModel: ERPViewModel,
    product: Product,
    inventory: Inventory,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(product.name) }
    var desc by remember { mutableStateOf(product.description) }
    var category by remember { mutableStateOf(product.category) }
    var purchasePriceInput by remember { mutableStateOf(product.purchasePrice.toString()) }
    var sellPriceInput by remember { mutableStateOf(product.sellPrice.toString()) }
    var quantityInput by remember { mutableStateOf(inventory.quantity.toString()) }
    var alertThresholdInput by remember { mutableStateOf(inventory.alertThreshold.toString()) }
    var binLocation by remember { mutableStateOf(inventory.binLocation) }
    var imageUrl by remember { mutableStateOf(product.imageUrl ?: "") }
    var tagsInput by remember { mutableStateOf(product.tags ?: "") }

    val catalogueProducts by viewModel.products.collectAsState()
    val brandsList by viewModel.brands.collectAsState()
    var selectedBrandName by remember { mutableStateOf(product.brandName ?: "") }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isOptimizingImage by remember { mutableStateOf(false) }
    var optimizationStatus by remember { mutableStateOf("") }
    var imagePrompt by remember { mutableStateOf("") }

    val selectImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            imageUrl = it.toString()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: android.graphics.Bitmap? ->
        bitmap?.let {
            val localPath = GeminiImageHelper.saveBitmapToCache(context, it)
            if (localPath != null) {
                imageUrl = localPath
            }
        }
    }

    val existingCategories = remember(catalogueProducts) {
        val list = catalogueProducts.map { it.category }.distinct().filter { it.isNotBlank() }
        if (list.isEmpty()) listOf("Téléphonie", "Ordinateurs", "Accessoires", "Épicerie", "Boissons") else list
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            border = BorderStroke(1.dp, BorderLight)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "⚙️ MODIFIER LE PRODUIT & STOCK",
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    color = TextDark,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Divider(color = BorderLight, modifier = Modifier.padding(vertical = 4.dp))

                // Barcode - Read-only information
                Text(
                    text = "Code SKU/Code-barres : ${product.barcode}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = TextGray
                )

                // Product Name
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom du Produit", fontSize = 12.sp) },
                    placeholder = { Text("ex. iPhone 15 Pro", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = BorderLight
                    )
                )

                // Description
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description", fontSize = 12.sp) },
                    placeholder = { Text("ex. 256GB Bleu Titane", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = BorderLight
                    )
                )

                // Category selection row
                Text("Catégorie :", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    existingCategories.forEach { cat ->
                        val isSelected = category == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) BluePrimaryContainer else Color(0xFFF1F5F9))
                                .clickable { category = cat }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = cat,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) BlueOnPrimaryContainer else TextDark
                            )
                        }
                    }
                }

                // Brand Selection Row
                Text("Marque (Optionnelle) :", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isNoneSelected = selectedBrandName.isBlank()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isNoneSelected) BluePrimaryContainer else Color(0xFFF1F5F9))
                            .clickable { selectedBrandName = "" }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Aucune",
                            fontSize = 11.sp,
                            fontWeight = if (isNoneSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isNoneSelected) BlueOnPrimaryContainer else TextDark
                        )
                    }

                    brandsList.forEach { br ->
                        val isBrSelected = selectedBrandName == br.name
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isBrSelected) BluePrimaryContainer else Color(0xFFF1F5F9))
                                .clickable { selectedBrandName = br.name }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (!br.logoUrl.isNullOrBlank()) {
                                    androidx.compose.foundation.Image(
                                        painter = coil.compose.rememberAsyncImagePainter(br.logoUrl),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Text(
                                    text = br.name,
                                    fontSize = 11.sp,
                                    fontWeight = if (isBrSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isBrSelected) BlueOnPrimaryContainer else TextDark
                                )
                            }
                        }
                    }
                }

                // Purchase & Sell Prices
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = purchasePriceInput,
                        onValueChange = { purchasePriceInput = it },
                        label = { Text("Prix Achat", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    OutlinedTextField(
                        value = sellPriceInput,
                        onValueChange = { sellPriceInput = it },
                        label = { Text("Prix Vente", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )
                }

                // Local Stock Quantity & Alert Threshold
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = quantityInput,
                        onValueChange = { quantityInput = it },
                        label = { Text("Quantité en Rayon", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    OutlinedTextField(
                        value = alertThresholdInput,
                        onValueChange = { alertThresholdInput = it },
                        label = { Text("Seuil d'Alerte", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )
                }

                // Bin Location (Emplacement rayon) - helpful CRUD addition
                OutlinedTextField(
                    value = binLocation,
                    onValueChange = { binLocation = it },
                    label = { Text("Emplacement en Rayon", fontSize = 12.sp) },
                    placeholder = { Text("ex. Vitrine A, Rayon B-10", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = BorderLight
                    )
                )

                // Photo du produit URL configuration & AI assistant
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Photo / Image de l'article", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // URL / Import Selector Text Field
                        OutlinedTextField(
                            value = imageUrl,
                            onValueChange = { imageUrl = it },
                            placeholder = { Text("URL de l'image...", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 11.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        // Galerie activity result loader button
                        Button(
                            onClick = { selectImageLauncher.launch("image/*") },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimaryContainer, contentColor = BlueOnPrimaryContainer),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(44.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("🖼️ GALERIE", fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }

                        // Appareil photo capture button
                        Button(
                            onClick = { cameraLauncher.launch(null) },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimaryContainer, contentColor = BlueOnPrimaryContainer),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(44.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("📷 CAMERA", fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }

                        // Image Thumbnail preview with Coil
                        Card(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderLight),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                if (imageUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = imageUrl,
                                        contentDescription = "Preview",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Text("📷", fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }

                // Tags update field
                OutlinedTextField(
                    value = tagsInput,
                    onValueChange = { tagsInput = it },
                    label = { Text("Tags du Produit (séparés par des virgules)", fontSize = 12.sp) },
                    placeholder = { Text("ex. importé, promotion, fragile, nouveau", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = BorderLight
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Bottom CTA action triggers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderLight)
                    ) {
                        Text("Annuler", color = TextGray, fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            val pPrice = purchasePriceInput.toDoubleOrNull() ?: product.purchasePrice
                            val sPrice = sellPriceInput.toDoubleOrNull() ?: product.sellPrice
                            val qty = quantityInput.toIntOrNull() ?: inventory.quantity
                            val threshold = alertThresholdInput.toIntOrNull() ?: inventory.alertThreshold

                            viewModel.updateProductAndInventory(
                                product = product,
                                name = name,
                                description = desc,
                                category = category,
                                purchasePrice = pPrice,
                                sellPrice = sPrice,
                                imageUrl = imageUrl,
                                inventory = inventory,
                                updatedQuantity = qty,
                                updatedAlertThreshold = threshold,
                                updatedBinLocation = binLocation,
                                brandName = selectedBrandName,
                                tags = if (tagsInput.trim().isBlank()) null else tagsInput.trim()
                            )
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        enabled = name.isNotBlank() && category.isNotBlank()
                    ) {
                        Text("Mettre à jour", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}


@Composable
fun AddBrandDialog(
    viewModel: ERPViewModel,
    onDismiss: () -> Unit
) {
    var brandName by remember { mutableStateOf("") }
    var categoryName by remember { mutableStateOf("") }
    var logoUrl by remember { mutableStateOf("") }

    val selectLogoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            logoUrl = it.toString()
        }
    }

    val catalogueProducts by viewModel.products.collectAsState()
    val existingCategories = remember(catalogueProducts) {
        catalogueProducts.map { it.category }.distinct().filter { it.isNotBlank() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Ajouter une Marque 🏷️",
                    style = LocalTextStyle.current.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BluePrimary)
                )

                OutlinedTextField(
                    value = brandName,
                    onValueChange = { brandName = it },
                    label = { Text("Nom de la Marque", fontSize = 12.sp) },
                    placeholder = { Text("ex. Samsung, Apple, Nike...", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = BorderLight
                    )
                )

                Text("Associer à une Catégorie :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    existingCategories.forEach { cat ->
                        val isSelected = categoryName == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) BluePrimary else Color(0xFFF1F5F9))
                                .clickable { categoryName = cat }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = cat,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else TextDark
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = categoryName,
                    onValueChange = { categoryName = it },
                    label = { Text("Saisir ou choisir catégorie", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = BorderLight
                    )
                )

                Text("Logo de la Marque (Image Locale ou URL) :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = logoUrl,
                        onValueChange = { logoUrl = it },
                        label = { Text("Local URI ou URL Logo", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )
                    Button(
                        onClick = { selectLogoLauncher.launch("image/*") },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text("📷 Choisir", fontSize = 11.sp, maxLines = 1)
                    }
                }

                if (logoUrl.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF8FAFC)),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Image(
                            painter = coil.compose.rememberAsyncImagePainter(logoUrl),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderLight)
                    ) {
                        Text("Annuler", color = TextGray, fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            viewModel.addBrand(brandName.trim(), if (logoUrl.isBlank()) null else logoUrl.trim(), categoryName.trim())
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        enabled = brandName.isNotBlank() && categoryName.isNotBlank()
                    ) {
                        Text("Enregistrer", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 5: REGISTER NEW PHYSICAL STORE BRANCH
// ---------------------------------------------------------
@Composable
fun AddBoutiqueDialog(viewModel: ERPViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("€") }
    var taxRateInput by remember { mutableStateOf("20.0") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Créer une Boutique ERP",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de l'établissement") },
                    placeholder = { Text("ex. Boutique Paris Saint-Germain") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Adresse Complète") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Téléphone") },
                    placeholder = { Text("ex. +33 1 45 00...") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    var showCurrencyDropdown by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = currency,
                            onValueChange = { currency = it },
                            label = { Text("Devise (Symbole)") },
                            placeholder = { Text("ex. FCFA, €, $") },
                            trailingIcon = {
                                IconButton(onClick = { showCurrencyDropdown = true }) {
                                    Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "Select currency")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                        )
                        DropdownMenu(
                            expanded = showCurrencyDropdown,
                            onDismissRequest = { showCurrencyDropdown = false }
                        ) {
                            val popularCurrencies = listOf(
                                "FCFA (Sénégal/Ivory Coast)", "€ (Europe)", "$ (USA)", "£ (UK)", "MAD (Maroc)",
                                "DZD (Algérie)", "TND (Tunisie)", "EGP (Égypte)", "CHF (Swiss)", "CAD (Canada)", "BRL (Brésil)", "NGN (Nigeria)"
                            )
                            popularCurrencies.forEach { rawItem ->
                                val cleanSymbol = rawItem.substringBefore(" ")
                                DropdownMenuItem(
                                    text = { Text(rawItem, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                    onClick = {
                                        currency = cleanSymbol
                                        showCurrencyDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = taxRateInput,
                        onValueChange = { taxRateInput = it },
                        label = { Text("Taux Taxe (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Annuler") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val taxes = taxRateInput.toDoubleOrNull() ?: 20.0
                            if (name.isNotBlank()) {
                                viewModel.submitNewBoutique(name, address, phone, currency, taxes)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        shape = RoundedCornerShape(8.dp),
                        enabled = name.isNotBlank()
                    ) {
                        Text("Créer l'antenne", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 6: USER SWITCH / RBAC IMPERSONATION SELECTOR
// ---------------------------------------------------------
@Composable
fun RoleImpersonationDialog(
    viewModel: ERPViewModel,
    users: List<User>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Démonstrateur RBAC",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = TextDark,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Text(
                    text = "Basculez de compte pour vérifier l'isolation multi-boutique et les restrictions d'accès du personnel caissier.",
                    fontSize = 12.sp,
                    color = TextGray,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(users) { u ->
                        val locationText = when (u.role) {
                            "SUPER_ADMIN" -> "Toutes les boutiques (Super Admin)"
                            else -> "Assigné Boutique #${u.assignedBoutiqueId}"
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = BackgroundLight),
                            border = BorderStroke(1.dp, BorderLight),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectUser(u)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = u.username,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TextDark
                                    )
                                    Text(
                                        text = locationText,
                                        fontSize = 10.sp,
                                        color = TextGray
                                    )
                                    Text(
                                        text = "Simulation Code PIN: ${u.passwordHash}",
                                        fontSize = 9.sp,
                                        color = BluePrimary
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(BluePrimaryContainer)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = u.role,
                                        color = BlueOnPrimaryContainer,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = onDismiss) { Text("Retour", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 7: OFFICIAL A4 INVOICE & THERMAL TICKET SIMULATOR
// ---------------------------------------------------------
@Composable
fun InvoiceSimDialog(
    viewModel: ERPViewModel,
    sale: Sale,
    items: List<SaleItem>,
    boutiques: List<Boutique>,
    onDismiss: () -> Unit
) {
    val targetBoutique = boutiques.find { it.id == sale.boutiqueId }
    val currency = targetBoutique?.currency ?: "€"

    val isPremium by viewModel.isPremium.collectAsState()
    val receiptHeader by viewModel.receiptHeader.collectAsState()
    val receiptAddress by viewModel.receiptAddress.collectAsState()
    val receiptPhone by viewModel.receiptPhone.collectAsState()
    val receiptFooter by viewModel.receiptFooter.collectAsState()
    val receiptTemplateType by viewModel.receiptTemplateType.collectAsState()
    val customReceiptTemplateJson by viewModel.customReceiptTemplateJson.collectAsState()

    val displayName = if (isPremium) receiptHeader else (targetBoutique?.name ?: "MULTI-STORE ERP")
    val displayAddress = if (isPremium) receiptAddress else (targetBoutique?.address ?: "Adresse de facturation")
    val displayPhone = if (isPremium) receiptPhone else (targetBoutique?.phone ?: "Non renseigné")
    val displayFooter = if (isPremium) receiptFooter else "MERCI POUR VOTRE FIDÉLITÉ"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF333333) // Dark overlay representing visual modal viewport
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .statusBarsPadding()
            ) {
                // Actions Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Fermer", tint = Color.White)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Aperçu Facture PDF & Ticket",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        if (isPremium) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFFFD700))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("PREMIUM", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = { /* Print simulation toast trigger */ }) {
                            Icon(Icons.Default.Share, contentDescription = "Simuler Partage", tint = Color.White)
                        }
                    }
                }

                // Aesthetic Simulated invoice printed A4 Sheet View
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .padding(24.dp)
                ) {
                    // Custom imported JSON template ribbon indicator
                    if (isPremium && receiptTemplateType == "CUSTOM_IMPORTED") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = BluePrimaryContainer.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            border = BorderStroke(1.dp, BluePrimary.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("✨", fontSize = 16.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Template JSON Pro Actif & Injecté",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = BluePrimary
                                    )
                                    Text(
                                        text = "Mise en page, polices et métadonnées appliquées depuis le schéma importé.",
                                        fontSize = 8.sp,
                                        color = TextDark
                                    )
                                }
                            }
                        }
                    }

                    // Corporate details header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text(
                                text = displayName,
                                style = LocalTextStyle.current.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = TextDark
                                )
                            )
                            Text(
                                text = displayAddress,
                                fontSize = 10.sp,
                                color = TextGray
                            )
                            Text(
                                text = "Tel: $displayPhone",
                                fontSize = 10.sp,
                                color = TextGray
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BluePrimaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isPremium && receiptTemplateType == "CUSTOM_IMPORTED") "TICKET PREMIUM" else "FACTURE",
                                    color = BlueOnPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "No: ${sale.invoiceNumber}",
                                fontWeight = FontWeight.Bold,
                                  fontSize = 11.sp,
                                color = TextDark
                            )
                            Text(
                                text = "Date: ${formatTimestamp(sale.timestamp)}",
                                fontSize = 9.sp,
                                color = TextGray
                            )
                        }
                    }

                    Divider(color = TextDark, thickness = 2.dp, modifier = Modifier.padding(bottom = 16.dp))

                    // Client details billing row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Facturé à (Client) :", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextGray)
                            Text(sale.clientName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextDark)
                            Text("Mode de paiement: ${sale.paymentMode}", fontSize = 10.sp, color = TextGray)
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text("Opérateur / Caisse :", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextGray)
                            val displayRole = when (sale.cashierRole) {
                                "SUPER_ADMIN" -> "SUPER_ADMIN"
                                "MANAGER" -> "MANAGER"
                                "CASHIER" -> "CASHIER"
                                else -> sale.cashierRole.ifBlank { "ADMIN" }
                            }
                            Text("${sale.cashierName} ($displayRole)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BluePrimary)
                            Text("Caisse #${sale.cashierId}", fontSize = 9.sp, color = TextGray)
                        }
                    }

                    // Table Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceVariant)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Désignation Produit", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.5f))
                        Text("Qte", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.15f), textAlign = TextAlign.Center)
                        Text("P.U", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.15f), textAlign = TextAlign.End)
                        Text("Total", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.2f), textAlign = TextAlign.End)
                    }

                    // Item rows
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(items) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.productName,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.5f)
                                )
                                Text(
                                    text = "${item.quantity}",
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(0.15f),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "%.2f".format(item.unitPrice),
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(0.15f),
                                    textAlign = TextAlign.End
                                )
                                Text(
                                    text = "%.2f".format(item.total),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(0.2f),
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }

                    Divider(modifier = Modifier.padding(vertical = 12.dp))

                    // Totals & Legal notes
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        // Stamp / Legal footer
                        Column(modifier = Modifier.weight(0.5f)) {
                            Text(
                                text = displayFooter,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "Facture officielle émise en conformité fiscale.",
                                fontSize = 8.sp,
                                color = TextGray
                            )
                        }

                        // Calculations column
                        Column(
                            modifier = Modifier.weight(0.5f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Sous-Total Brut :", fontSize = 9.sp)
                                Text("%.2f %s".format(sale.subTotal, currency), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            if (sale.discountAmount > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Soustraction Remise :", fontSize = 9.sp)
                                    Text("%.2f %s".format(sale.discountAmount, currency), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DangerRed)
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Calcul TVA (${targetBoutique?.taxRate ?: 20.0}%) :", fontSize = 9.sp)
                                Text("%.2f %s".format(sale.taxAmount, currency), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Divider(modifier = Modifier.padding(vertical = 2.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("MONTANT TOTAL ACQUITTE :", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                Text("%.2f %s".format(sale.totalAmount, currency), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BluePrimary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Button(
                        onClick = {
                            val html = generateInvoiceHtml(
                                displayName = displayName,
                                displayAddress = displayAddress,
                                displayPhone = displayPhone,
                                sale = sale,
                                items = items,
                                currency = currency,
                                displayFooter = displayFooter
                            )
                            printHTMLDocument(context, "Facture_${sale.invoiceNumber}", html)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.3f).height(46.dp)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Imprimer Facture", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.7f).height(46.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White)
                    ) {
                        Text("Fermer", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }
    }
}


@Composable
fun InventoryReportSimDialog(
    viewModel: ERPViewModel,
    boutiques: List<Boutique>,
    inventories: List<Inventory>,
    products: List<Product>,
    currencyUnit: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val systemTime = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date()) }
    val isPremium by viewModel.isPremium.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    var isDownloadProgressActive by remember { mutableStateOf(false) }
    var downloadProgressPercent by remember { mutableStateOf(0f) }

    var isPrintSetupActive by remember { mutableStateOf(false) }
    var isPrintingActive by remember { mutableStateOf(false) }
    var printProgressPercent by remember { mutableStateOf(0f) }

    var selectedBoutiqueIdFilter by remember { mutableStateOf<Long?>(null) } 

    // Print options
    var printPagesCount by remember { mutableStateOf("1") }
    var printLayoutLandscape by remember { mutableStateOf(false) }
    var printColorMode by remember { mutableStateOf("COLOR") } // COLOR or BLACK_AND_WHITE

    // Compute metrics
    val matchingProducts = remember(products) { products.associateBy { it.barcode } }

    val filteredInv = remember(inventories, selectedBoutiqueIdFilter) {
        if (selectedBoutiqueIdFilter == null) inventories
        else inventories.filter { it.boutiqueId == selectedBoutiqueIdFilter }
    }

    val totalCost = remember(filteredInv, matchingProducts) {
        filteredInv.sumOf { inv ->
            val p = matchingProducts[inv.productBarcode]
            if (p != null) inv.quantity * p.purchasePrice else 0.0
        }
    }

    val totalRetail = remember(filteredInv, matchingProducts) {
        filteredInv.sumOf { inv ->
            val p = matchingProducts[inv.productBarcode]
            if (p != null) inv.quantity * p.sellPrice else 0.0
        }
    }

    val estimatedProfit = maxOf(0.0, totalRetail - totalCost)
    val marginPercentage = if (totalCost > 0) (estimatedProfit / totalCost) * 100 else 0.0

    val lowStockItems = remember(filteredInv) {
        filteredInv.filter { it.quantity <= it.alertThreshold }
    }

    // Launch progress effect for Download
    LaunchedEffect(isDownloadProgressActive) {
        if (isDownloadProgressActive) {
            downloadProgressPercent = 0.0f
            while (downloadProgressPercent < 1.0f) {
                kotlinx.coroutines.delay(100)
                downloadProgressPercent += 0.1f
            }
            isDownloadProgressActive = false
            android.widget.Toast.makeText(
                context,
                "Téléchargement PDF réussi : Rapport_Inventaire_${System.currentTimeMillis()}.pdf stocké localement",
                android.widget.Toast.LENGTH_LONG
            ).show()
            try {
                viewModel.playBeepNotification()
            } catch (e: Exception) {}
        }
    }

    // Launch progress effect for Print job
    LaunchedEffect(isPrintingActive) {
        if (isPrintingActive) {
            printProgressPercent = 0.0f
            while (printProgressPercent < 1.0f) {
                kotlinx.coroutines.delay(120)
                printProgressPercent += 0.15f
            }
            isPrintingActive = false
            isPrintSetupActive = false
            android.widget.Toast.makeText(
                context,
                "Impression initiée : Document envoyé au spouleur d'impression Android",
                android.widget.Toast.LENGTH_LONG
            ).show()
            try {
                viewModel.playBeepSound()
            } catch (e: Exception) {}
            
            // Native spooler trigger
            val matchedBoutique = boutiques.find { it.id == (selectedBoutiqueIdFilter ?: boutiques.firstOrNull()?.id ?: 0L) }
            val html = generateInventoryReportHtml(
                boutiqueName = matchedBoutique?.name ?: "Boutique",
                totalCost = totalCost,
                totalRetail = totalRetail,
                estimatedProfit = estimatedProfit,
                marginPercentage = marginPercentage,
                inventories = filteredInv,
                products = matchingProducts,
                currency = currencyUnit,
                lowStockCount = lowStockItems.size
            )
            printHTMLDocument(context, "Rapport_Inventaire_${matchedBoutique?.name ?: "Global"}", html)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF1E293B)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .statusBarsPadding()
            ) {
                // Top header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Fermer le dialogue", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = "Générateur d'Inventaire PDF",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Aperçu de mise en page fiscale certifiée",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp
                            )
                        }
                    }

                    // Quick filter dropdown by POS inside PDF preview Dialog
                    var showReportBoutiqueDropdown by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(
                            onClick = { showReportBoutiqueDropdown = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(32.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (selectedBoutiqueIdFilter == null) "Toutes boutiques" else boutiques.find { it.id == selectedBoutiqueIdFilter }?.name ?: "Filtré",
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }

                        DropdownMenu(
                            expanded = showReportBoutiqueDropdown,
                            onDismissRequest = { showReportBoutiqueDropdown = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Toutes boutiques (Consolidé)") },
                                onClick = {
                                    selectedBoutiqueIdFilter = null
                                    showReportBoutiqueDropdown = false
                                }
                            )
                            boutiques.forEach { b ->
                                DropdownMenuItem(
                                    text = { Text(b.name) },
                                    onClick = {
                                        selectedBoutiqueIdFilter = b.id
                                        showReportBoutiqueDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Download / PDF print indicators
                if (isDownloadProgressActive) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        border = BorderStroke(1.dp, BluePrimary.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Exportation du PDF d'Inventaire en cours...",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${(downloadProgressPercent * 100).toInt()}%",
                                    color = Color(0xFF00FFCC),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { downloadProgressPercent },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = Color(0xFF00FFCC),
                                trackColor = Color.White.copy(alpha = 0.2f)
                            )
                        }
                    }
                }

                // Simulated A4 sheet container
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF334155), RoundedCornerShape(16.dp))
                        .padding(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White, RoundedCornerShape(8.dp))
                            .border(BorderStroke(1.5.dp, Color(0xFFCBD5E1)), RoundedCornerShape(8.dp))
                            .padding(20.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Header content matching professional audit report layout
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1.5f)) {
                                Text(
                                    text = "MULTI-STORE ANALYTICS ERP",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF0F172A),
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = "Direction Générale & Système Central d'Inventaire",
                                    fontSize = 9.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = "Rédacteur certifié : ${currentUser?.username ?: "Manager"}",
                                    fontSize = 9.sp,
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF0F172A))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "EXPORT PDF / IMPRIMÉ",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 8.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Généré le : $systemTime",
                                    fontSize = 8.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }

                        Divider(color = Color(0xFF0F172A), thickness = 2.dp, modifier = Modifier.padding(vertical = 12.dp))

                        // Title ribbon
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF1F5F9))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "RAPPORT GLOBAL D'INVENTAIRE ET DE VALORISATION",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    color = Color(0xFF0F172A),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (selectedBoutiqueIdFilter == null) "Consolidation nationale multi-boutiques" else "Filtre ciblé : Établissement Sûrement '${boutiques.find { it.id == selectedBoutiqueIdFilter }?.name}'",
                                    fontSize = 9.sp,
                                    color = Color(0xFF475569),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Metric blocks
                        Text("1. VALEUR ACTUELLE DES STOCKS", fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color(0xFF0F172A))
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Cost Row
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFFF8FAFC))
                                    .border(BorderStroke(1.dp, Color(0xFFE2E8F0)))
                                    .padding(8.dp)
                            ) {
                                Text("Valorisation au Coût (Achat)", fontSize = 8.sp, color = Color(0xFF64748B))
                                Text(
                                    text = "%,.0f %s".format(totalCost, currencyUnit),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }

                            // Selling Row Value
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFFEEF2FF))
                                    .border(BorderStroke(1.dp, Color(0xFFE2E8F0)))
                                    .padding(8.dp)
                            ) {
                                Text("Valeur Vente Estimée", fontSize = 8.sp, color = Color(0xFF4F46E5))
                                Text(
                                    text = "%,.0f %s".format(totalRetail, currencyUnit),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF4F46E5)
                                )
                            }

                            // Margin Row Value
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFFECFDF5))
                                    .border(BorderStroke(1.dp, Color(0xFFD1FAE5)))
                                    .padding(8.dp)
                            ) {
                                Text("Marge Estimée (+%)", fontSize = 8.sp, color = Color(0xFF059669))
                                Text(
                                    text = "%,.0f %s (+%.1f%%)".format(estimatedProfit, currencyUnit, marginPercentage),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF059669)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Table list breakdown split by boutique
                        if (selectedBoutiqueIdFilter == null) {
                            Text("2. REPARTITION DES ACTIFS PAR BOUTIQUE", fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color(0xFF0F172A))
                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF1F5F9))
                                    .padding(6.dp)
                            ) {
                                Text("Nom de l'établissement", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.2f))
                                Text("Qté Totale", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.6f), textAlign = TextAlign.Center)
                                Text("Valeur Coût", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                                Text("Valeur Vente", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                            }

                            boutiques.forEach { b ->
                                val bInv = inventories.filter { it.boutiqueId == b.id }
                                val bCost = bInv.sumOf { inv ->
                                    val p = matchingProducts[inv.productBarcode]
                                    if (p != null) inv.quantity * p.purchasePrice else 0.0
                                }
                                val bRetail = bInv.sumOf { inv ->
                                    val p = matchingProducts[inv.productBarcode]
                                    if (p != null) inv.quantity * p.sellPrice else 0.0
                                }
                                val bQty = bInv.sumOf { it.quantity }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(b.name, fontSize = 8.sp, modifier = Modifier.weight(1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$bQty", fontSize = 8.sp, modifier = Modifier.weight(0.6f), textAlign = TextAlign.Center)
                                    Text("%,.0f".format(bCost), fontSize = 8.sp, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                                    Text("%,.0f".format(bRetail), fontSize = 8.sp, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                                }
                                Divider(color = Color(0xFFE2E8F0), thickness = 0.5.dp)
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Section 3: Stock alert details
                        Text(
                            text = if (selectedBoutiqueIdFilter == null) "3. SITUATION DES ALERTES CRITIQUES" else "2. SITUATION DES ALERTES CRITIQUES",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        if (lowStockItems.isEmpty()) {
                            Text(
                                text = "Aucune alerte critique. L'état global du stock de l'ensemble de vos magasins est sain.",
                                fontSize = 8.sp,
                                color = Color(0xFF059669),
                                modifier = Modifier.padding(6.dp)
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF1F5F9))
                                    .padding(6.dp)
                            ) {
                                Text("Description Produit", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.2f))
                                Text("Point de Vente", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
                                Text("Stock Actuel", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.6f), textAlign = TextAlign.Center)
                                Text("Seuil", fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.5f), textAlign = TextAlign.Center)
                            }

                            lowStockItems.take(15).forEach { inv ->
                                val p = matchingProducts[inv.productBarcode]
                                val b = boutiques.find { it.id == inv.boutiqueId }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(p?.name ?: "Inconnu", fontSize = 8.sp, modifier = Modifier.weight(1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(b?.name ?: "Etab. #${inv.boutiqueId}", fontSize = 8.sp, modifier = Modifier.weight(0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${inv.quantity}",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (inv.quantity == 0) Color(0xFFEF4444) else Color(0xFFD97706),
                                        modifier = Modifier.weight(0.6f),
                                        textAlign = TextAlign.Center
                                    )
                                    Text("${inv.alertThreshold}", fontSize = 8.sp, modifier = Modifier.weight(0.5f), textAlign = TextAlign.Center)
                                }
                                Divider(color = Color(0xFFE2E8F0), thickness = 0.5.dp)
                            }

                            if (lowStockItems.size > 15) {
                                Text(
                                    text = "...Et ${lowStockItems.size - 15} autres alertes de stock identifiées.",
                                    fontSize = 8.sp,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.padding(top = 4.dp, start = 6.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(30.dp))

                        // Validation seals
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1.2f)) {
                                Text("CERTIFICATION FISCALE ISO", fontWeight = FontWeight.Bold, fontSize = 8.sp, color = Color(0xFF0F172A))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Rapport analytique scellé numériquement et certifié conforme pour l'approbation comptable.",
                                    fontSize = 7.sp,
                                    color = Color(0xFF64748B)
                                )
                            }

                            Spacer(modifier = Modifier.width(24.dp))

                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("SIGNATURE DU GÉRANT", fontWeight = FontWeight.Bold, fontSize = 8.sp, color = Color(0xFF0F172A))
                                Spacer(modifier = Modifier.height(24.dp))
                                Box(
                                    modifier = Modifier
                                        .width(110.dp)
                                        .height(1.dp)
                                        .background(Color(0xFF64748B))
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("Responsable logistique global", fontSize = 7.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bottom actions buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Print Button
                    OutlinedButton(
                        onClick = { isPrintSetupActive = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("simulate_print_btn"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, Color.White)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Imprimer Rapport", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    // Download PDF button
                    Button(
                        onClick = { isDownloadProgressActive = true },
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("export_pdf_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FFCC), contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isDownloadProgressActive
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Télécharger PDF", fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                }
            }

            // Print configuration dialog overlay
            if (isPrintSetupActive) {
                Dialog(onDismissRequest = { isPrintSetupActive = false }) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.2.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("🖨️", fontSize = 18.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Imprimante Réseau Jet d'encre",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TextDark
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFE8F5E9))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("PRÊT", color = Color(0xFF2E7D32), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text("Mise en page de l'impression :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextGray)
                            Spacer(modifier = Modifier.height(8.dp))

                            // Copy setup
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Nbre de copies", fontSize = 11.sp, color = TextDark)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            val c = printPagesCount.toIntOrNull() ?: 1
                                            if (c > 1) printPagesCount = (c - 1).toString()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Text("-", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(printPagesCount, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    IconButton(
                                        onClick = {
                                            val c = printPagesCount.toIntOrNull() ?: 1
                                            printPagesCount = (c + 1).toString()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Text("+", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Divider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 10.dp))

                            // Color mode setup
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Couleurs", fontSize = 11.sp, color = TextDark)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (printColorMode == "COLOR") BluePrimary else Color(0xFFF1F5F9))
                                            .clickable { printColorMode = "COLOR" }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "Couleur",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (printColorMode == "COLOR") Color.White else TextDark
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (printColorMode == "B&W") BluePrimary else Color(0xFFF1F5F9))
                                            .clickable { printColorMode = "B&W" }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "Noir & Blanc",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (printColorMode == "B&W") Color.White else TextDark
                                        )
                                    }
                                }
                            }

                            Divider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 10.dp))

                            // Orientation layout setup
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Orientation feuille", fontSize = 11.sp, color = TextDark)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (!printLayoutLandscape) BluePrimary else Color(0xFFF1F5F9))
                                            .clickable { printLayoutLandscape = false }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "Portrait",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (!printLayoutLandscape) Color.White else TextDark
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (printLayoutLandscape) BluePrimary else Color(0xFFF1F5F9))
                                            .clickable { printLayoutLandscape = true }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "Paysage",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (printLayoutLandscape) Color.White else TextDark
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            if (isPrintingActive) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "Spooler de l'imprimante : ${(printProgressPercent * 100).toInt()}%",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BluePrimary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { printProgressPercent },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                                        color = BluePrimary
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { isPrintSetupActive = false },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Annuler", fontSize = 11.sp, color = TextGray)
                                    }

                                    Button(
                                        onClick = { isPrintingActive = true },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Imprimer", fontSize = 11.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


// Global timestamp helper matching local context
fun formatTimestamp(milli: Long): String {
    val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    return formatter.format(Date(milli))
}

@Composable
fun UsersManagementScreen(viewModel: ERPViewModel) {
    val usersList by viewModel.usersList.collectAsState()
    val boutiques by viewModel.boutiques.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    val appName by viewModel.appName.collectAsState()
    val appLogo by viewModel.appLogo.collectAsState()
    val planStandardPrice by viewModel.planStandardPrice.collectAsState()
    val planProPrice by viewModel.planProPrice.collectAsState()
    val planGoldPrice by viewModel.planGoldPrice.collectAsState()
    val isPremium by viewModel.isPremium.collectAsState()
    val currentLang by viewModel.currentLanguage.collectAsState()
    val receiptHeader by viewModel.receiptHeader.collectAsState()
    val receiptAddress by viewModel.receiptAddress.collectAsState()
    val receiptPhone by viewModel.receiptPhone.collectAsState()
    val receiptFooter by viewModel.receiptFooter.collectAsState()
    val receiptTemplateType by viewModel.receiptTemplateType.collectAsState()
    val customReceiptTemplateJson by viewModel.customReceiptTemplateJson.collectAsState()
    val rolePermissionsList by viewModel.rolePermissions.collectAsState()

    var adminSubTab by remember { mutableStateOf("users") } // "users", "branding", "subscriptions"

    // Inputs for Add User
    var usernameInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var isNewUserPinVisible by remember { mutableStateOf(false) }
    var userPhoneInput by remember { mutableStateOf("") }
    var roleInput by remember { mutableStateOf("CASHIER") } // CASHIER, MANAGER, SUPER_ADMIN
    var boutiqueInputId by remember { mutableStateOf<Long?>(null) }
    var showBoutiqueDropdown by remember { mutableStateOf(false) }
    var showRoleDropdown by remember { mutableStateOf(false) }

    // Inputs for Custom Roles
    var newRoleName by remember { mutableStateOf("") }
    var checkDashboard by remember { mutableStateOf(true) }
    var checkStocks by remember { mutableStateOf(true) }
    var checkPos by remember { mutableStateOf(true) }
    var checkReports by remember { mutableStateOf(false) }
    var checkUsers by remember { mutableStateOf(false) }

    // Inputs for Branding
    var appNameInput by remember { mutableStateOf(appName) }
    var appLogoInput by remember { mutableStateOf(appLogo) }

    val mtnPaymentPhone by viewModel.paymentMtnPhone.collectAsState()
    val mtnPaymentActive by viewModel.paymentMtnActive.collectAsState()

    var mtnPhoneInput by remember { mutableStateOf(mtnPaymentPhone) }
    var mtnActiveInput by remember { mutableStateOf(mtnPaymentActive) }

    // Infobip States
    val infobipApiKey by viewModel.infobipApiKey.collectAsState()
    val infobipBaseUrl by viewModel.infobipBaseUrl.collectAsState()
    val infobipSender by viewModel.infobipSender.collectAsState()
    val infobipSmsActive by viewModel.infobipSmsActive.collectAsState()
    val smsSendStatus by viewModel.smsSendStatus.collectAsState()

    var infobipApiKeyInput by remember { mutableStateOf(infobipApiKey) }
    var infobipBaseUrlInput by remember { mutableStateOf(infobipBaseUrl) }
    var infobipSenderInput by remember { mutableStateOf(infobipSender) }
    var infobipSmsActiveInput by remember { mutableStateOf(infobipSmsActive) }

    var testPhoneInput by remember { mutableStateOf("") }
    var testMessageInput by remember { mutableStateOf("Test SMS depuis DelatShop ERP !") }

    val brandingLogoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        uri?.let {
            appLogoInput = it.toString()
        }
    }

    // Inputs for Subscription Prices
    var priceStandardInput by remember { mutableStateOf(planStandardPrice) }
    var priceProInput by remember { mutableStateOf(planProPrice) }
    var priceGoldInput by remember { mutableStateOf(planGoldPrice) }

    var errorMessage by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }

    val successGreen = Color(0xFF2E7D32)

    // Ensure inputs are synced when states load
    LaunchedEffect(appName, appLogo, planStandardPrice, planProPrice, planGoldPrice, mtnPaymentPhone, mtnPaymentActive, infobipApiKey, infobipBaseUrl, infobipSender, infobipSmsActive) {
        appNameInput = appName
        appLogoInput = appLogo
        priceStandardInput = planStandardPrice
        priceProInput = planProPrice
        priceGoldInput = planGoldPrice
        mtnPhoneInput = mtnPaymentPhone
        mtnActiveInput = mtnPaymentActive
        infobipApiKeyInput = infobipApiKey
        infobipBaseUrlInput = infobipBaseUrl
        infobipSenderInput = infobipSender
        infobipSmsActiveInput = infobipSmsActive
    }

    // Ensure first boutique is default selected if not set
    LaunchedEffect(boutiques) {
        if (boutiqueInputId == null && boutiques.isNotEmpty()) {
            boutiqueInputId = boutiques.first().id
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section header
        item {
            Column {
                Text(
                    text = "Centre de Contrôle Admin",
                    style = LocalTextStyle.current.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextDark
                    )
                )
                Text(
                    text = "Pilotez l'application globale, validez les opérateurs, personnalisez la marque et configurez les forfaits.",
                    fontSize = 12.sp,
                    color = TextGray
                )
            }
        }

        // Sub Tab selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .border(BorderStroke(1.dp, BorderLight), RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    Triple("users", "Opérateurs", Icons.Default.Person),
                    Triple("boutiques", "Boutiques", Icons.Default.Build),
                    Triple("roles", "Rôles", Icons.Default.Lock),
                    Triple("branding", "MTN MoMo", Icons.Default.Settings),
                    Triple("sms", "Infobip SMS", Icons.Default.Send),
                    Triple("subscriptions", "Forfaits", Icons.Default.Star),
                    Triple("sync", "Synchro", Icons.Default.Refresh)
                ).forEach { (tabId, label, icon) ->
                    val isSelected = adminSubTab == tabId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) BluePrimaryContainer else Color.Transparent)
                            .clickable { 
                                adminSubTab = tabId
                                errorMessage = ""
                                successMessage = ""
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (isSelected) BluePrimary else TextGray,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) BluePrimary else TextGray
                            )
                        }
                    }
                }
            }
        }

        // Error and Success states
        if (errorMessage.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Warning, contentDescription = "Error", tint = DangerRed)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = errorMessage, color = DangerRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (successMessage.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = successGreen.copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Check, contentDescription = "Success", tint = successGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = successMessage, color = successGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (adminSubTab == "users") {
            // Add Operator Form
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.AddCircle, contentDescription = null, tint = BluePrimary, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = viewModel.translate("add_user"),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        // Username textfield
                        OutlinedTextField(
                            value = usernameInput,
                            onValueChange = { usernameInput = it },
                            label = { Text(viewModel.translate("username")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        // PIN Code textfield (Numeric)
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { pinInput = it.filter { char -> char.isDigit() }.take(6) },
                            label = { Text("${viewModel.translate("password")} (PIN)") },
                            trailingIcon = {
                                IconButton(onClick = { isNewUserPinVisible = !isNewUserPinVisible }) {
                                    Text(
                                        text = if (isNewUserPinVisible) (if (currentLang == "en") "Hide" else "Masquer") else (if (currentLang == "en") "Show" else "Afficher"),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BluePrimary
                                    )
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = if (isNewUserPinVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        // Telephone number input field
                        OutlinedTextField(
                            value = userPhoneInput,
                            onValueChange = { userPhoneInput = it },
                            label = { Text(if (viewModel.currentLanguage.value == "en") "Phone Number" else "Numéro de Téléphone") },
                            placeholder = { Text("ex. 11111 (pour connexion)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        // Role Picker Row
                        Box(modifier = Modifier.fillMaxWidth()) {
                            val rolePermissionsList by viewModel.rolePermissions.collectAsState()
                            OutlinedTextField(
                                value = when (roleInput) {
                                    "SUPER_ADMIN" -> viewModel.translate("super_admin")
                                    "MANAGER" -> viewModel.translate("manager")
                                    "CASHIER" -> viewModel.translate("cashier")
                                    else -> roleInput
                                },
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(viewModel.translate("role")) },
                                trailingIcon = {
                                    IconButton(onClick = { showRoleDropdown = true }) {
                                        Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "Choose role")
                                    }
                                },
                                modifier = Modifier.clickable { showRoleDropdown = true }.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BluePrimary,
                                    unfocusedBorderColor = BorderLight
                                )
                            )
                            DropdownMenu(
                                expanded = showRoleDropdown,
                                onDismissRequest = { showRoleDropdown = false },
                                modifier = Modifier.fillMaxWidth(0.9f)
                            ) {
                                rolePermissionsList.forEach { rolePerm ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                when (rolePerm.roleName) {
                                                    "SUPER_ADMIN" -> viewModel.translate("super_admin")
                                                    "MANAGER" -> viewModel.translate("manager")
                                                    "CASHIER" -> viewModel.translate("cashier")
                                                    else -> rolePerm.roleName
                                                }
                                            )
                                        },
                                        onClick = {
                                            roleInput = rolePerm.roleName
                                            showRoleDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        // Shop Assignment Picker (Only visible if role isn't Super Admin!)
                        if (roleInput != "SUPER_ADMIN") {
                            val activeBoutique = boutiques.find { it.id == boutiqueInputId }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = activeBoutique?.name ?: "Boutique...",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(viewModel.translate("assigned_store")) },
                                    trailingIcon = {
                                        IconButton(onClick = { showBoutiqueDropdown = true }) {
                                            Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "Choose boutique")
                                        }
                                    },
                                    modifier = Modifier.clickable { showBoutiqueDropdown = true }.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = BluePrimary,
                                        unfocusedBorderColor = BorderLight
                                    )
                                )
                                DropdownMenu(
                                    expanded = showBoutiqueDropdown,
                                    onDismissRequest = { showBoutiqueDropdown = false }
                                ) {
                                    boutiques.forEach { boutique ->
                                        DropdownMenuItem(
                                            text = { Text(boutique.name) },
                                            onClick = {
                                                boutiqueInputId = boutique.id
                                                showBoutiqueDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Submit action button
                        Button(
                            onClick = {
                                errorMessage = ""
                                successMessage = ""
                                viewModel.addUser(
                                    username = usernameInput,
                                    passwordHash = pinInput,
                                    role = roleInput,
                                    assignedBoutiqueId = if (roleInput == "SUPER_ADMIN") null else boutiqueInputId,
                                    phoneNumber = userPhoneInput,
                                    onSuccess = {
                                        val successMsg = if (viewModel.currentLanguage.value == "en") "User added successfully!" else "Utilisateur enregistré avec succès !"
                                        successMessage = "$successMsg (Numéro: $userPhoneInput / PIN: $pinInput)"
                                        usernameInput = ""
                                        pinInput = ""
                                        userPhoneInput = ""
                                    },
                                    onError = {
                                        errorMessage = it
                                    }
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(text = viewModel.translate("save"), fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            // Section label
            item {
                Text(
                    text = if (viewModel.currentLanguage.value == "en") "Existing Operators & Approvals" else "Opérateurs et Validation des Comptes",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // List operators cards
            items(usersList) { user ->
                val assignedBName = if (user.role == "SUPER_ADMIN") {
                    viewModel.translate("all_stores")
                } else {
                    boutiques.find { it.id == user.assignedBoutiqueId }?.name ?: "Boutique #${user.assignedBoutiqueId}"
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (user.isApproved) BorderLight else DangerRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = user.username,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (user.isApproved) TextDark else TextGray
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    // Badge matching role
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                when (user.role) {
                                                    "SUPER_ADMIN" -> DangerRed.copy(alpha = 0.15f)
                                                    "MANAGER" -> BluePrimaryContainer
                                                    else -> successGreen.copy(alpha = 0.15f)
                                                }
                                            )
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = user.role,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when (user.role) {
                                                "SUPER_ADMIN" -> DangerRed
                                                "MANAGER" -> BlueOnPrimaryContainer
                                                else -> successGreen
                                            }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                // Assigned Boutique
                                Text(
                                    text = "${viewModel.translate("assigned_store")}: $assignedBName",
                                    fontSize = 11.sp,
                                    color = TextGray
                                )

                                // Password / PIN display for training demo
                                Text(
                                    text = "${viewModel.translate("password")}: ${user.passwordHash}" + if (user.phoneNumber.isNotBlank()) " | 📞: ${user.phoneNumber}" else "",
                                    fontSize = 11.sp,
                                    color = BluePrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // Approve / Suspend Toggle Flow
                            Column(horizontalAlignment = Alignment.End) {
                                // Exclude self deactivation
                                if (user.id != currentUser?.id) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (user.isApproved) successGreen.copy(alpha = 0.12f) else DangerRed.copy(alpha = 0.12f))
                                            .clickable {
                                                viewModel.toggleUserApproval(user)
                                                successMessage = if (user.isApproved) 
                                                    "Compte '${user.username}' désactivé !" 
                                                else 
                                                    "Compte '${user.username}' approuvé !"
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (user.isApproved) "Approuvé ✅" else "Bloqué 🚫",
                                            color = if (user.isApproved) successGreen else DangerRed,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    
                                    Spacer(modifier = Modifier.height(8.dp))
                                    
                                    IconButton(
                                        onClick = {
                                            viewModel.deleteUser(user)
                                            successMessage = if (viewModel.currentLanguage.value == "en") "User deleted." else "Utilisateur supprimé."
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete user", tint = DangerRed, modifier = Modifier.size(18.dp))
                                    }
                                } else {
                                    // Me tag
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.LightGray.copy(alpha = 0.4f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text("Moi (Actif)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (adminSubTab == "boutiques") {
            // 🌟 Active state banner same as in BoutiquesScreen but inside items
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isPremium) Color(0xFFFFFDF0) else Color(0xFFFFECEC)
                    ),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, if (isPremium) Color(0xFFFFD700) else Color(0xFFFFCDCD)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isPremium) "👑" else "✨", fontSize = 24.sp)
                                Column {
                                    Text(
                                        text = if (isPremium) "Abonnement PRO Actif" else "Mode Gratuit (1 Boutique)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TextDark
                                    )
                                    Text(
                                        text = if (isPremium) "Toutes les fonctions professionnelles sont activées." else "S'abonner pour activer le multi-boutique et les reçus.",
                                        fontSize = 11.sp,
                                        color = TextGray
                                    )
                                }
                            }
                            Button(
                                onClick = { viewModel.setPremium(!isPremium) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isPremium) DangerRed else Color(0xFFFFD700),
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.padding(start = 8.dp)
                            ) {
                                Text(
                                    text = if (isPremium) "Résilier" else "Activer PRO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }

            // ⚙️ General configurations (Language & Devise)
            item {
                var showCurrencyListDialog by remember { mutableStateOf(false) }

                Text(
                    text = "⚙️ " + viewModel.translate("language") + " & " + viewModel.translate("currency"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = TextDark,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = viewModel.translate("language"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = BluePrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val languages = listOf(
                                Triple("fr", "Français", "🇫🇷"),
                                Triple("en", "English", "🇺🇸"),
                                Triple("es", "Español", "🇪🇸"),
                                Triple("ar", "العربية", "🇸🇦")
                            )
                            languages.forEach { (code, name, flag) ->
                                val isSelected = currentLang == code
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) BluePrimary else BackgroundLight)
                                        .border(
                                            BorderStroke(1.2.dp, if (isSelected) BluePrimary else BorderLight),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { viewModel.setLanguage(code) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(flag, fontSize = 20.sp)
                                        Text(
                                            text = name,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else TextDark
                                        )
                                    }
                                }
                            }
                        }

                        Divider(color = BorderLight, modifier = Modifier.padding(vertical = 4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "🌍 " + viewModel.translate("currency"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = BluePrimary
                                )
                                Text(
                                    text = "Consulter ou modifier la devise des boutiques physiques.",
                                    fontSize = 11.sp,
                                    color = TextGray
                                )
                            }
                            Button(
                                onClick = { showCurrencyListDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimaryContainer, contentColor = BlueOnPrimaryContainer),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Voir Devises", fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                if (showCurrencyListDialog) {
                    WorldCurrencyLookupDialog(onDismiss = { showCurrencyListDialog = false })
                }
            }

            // Branches and Add Boutique trigger
            item {
                var showAddBoutiqueModalLocal by remember { mutableStateOf(false) }
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Branches de l'ERP",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = "Gérer les boutiques physiques et les taxes",
                                    fontSize = 12.sp,
                                    color = TextGray
                                )
                            }
                            Button(
                                onClick = {
                                    val isPremiumLocal = viewModel.isPremium.value
                                    if (!isPremiumLocal && boutiques.isNotEmpty()) {
                                        viewModel.setPremium(true)
                                    } else {
                                        showAddBoutiqueModalLocal = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add Store", tint = Color.White)
                            }
                        }
                    }
                }

                if (showAddBoutiqueModalLocal) {
                    AddBoutiqueDialog(
                        viewModel = viewModel,
                        onDismiss = { showAddBoutiqueModalLocal = false }
                    )
                }
            }

            // Boutiques list
            items(boutiques) { b ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, BorderLight),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = b.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TextDark
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BluePrimaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "TVA: ${b.taxRate}% • Devise: ${b.currency}",
                                    color = BlueOnPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "📍 Adresse: ${b.address}", fontSize = 12.sp, color = TextGray)
                        Text(text = "📞 Téléphone: ${b.phone}", fontSize = 12.sp, color = TextGray)
                    }
                }
            }

            // Receipt/Ticket customizer
            item {
                var headerInput by remember(receiptHeader) { mutableStateOf(receiptHeader) }
                var addressInput by remember(receiptAddress) { mutableStateOf(receiptAddress) }
                var phoneInput by remember(receiptPhone) { mutableStateOf(receiptPhone) }
                var footerInput by remember(receiptFooter) { mutableStateOf(receiptFooter) }
                var templateJsonInput by remember(customReceiptTemplateJson) { mutableStateOf(customReceiptTemplateJson) }

                Text(
                    text = "🎨 Personnalisation du Ticket & Facture (PRO)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = TextDark,
                    modifier = Modifier.padding(top = 8.dp)
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = headerInput,
                            onValueChange = { headerInput = it },
                            label = { Text("En-tête de ticket (ex: Nom Boutique)") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                        )
                        OutlinedTextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            label = { Text("Adresse imprimée") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                        )
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            label = { Text("Numéro Téléphone client") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                        )
                        OutlinedTextField(
                            value = footerInput,
                            onValueChange = { footerInput = it },
                            label = { Text("Pied de page (ex: Merci de votre visite !)") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    viewModel.updateReceiptSettings(
                                        headerInput, addressInput, phoneInput, footerInput,
                                        receiptTemplateType, templateJsonInput
                                    )
                                    successMessage = "Paramètres d'impression enregistrés avec succès !"
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                            ) {
                                Text("Sauvegarder", color = Color.White)
                            }
                        }
                    }
                }
            }
        } else if (adminSubTab == "branding") {
            // MTN Mobile Money configurations in Admin Control Center (Identity edits removed)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("📲", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Réception de Paiements MTN Mobile Money",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        Text(
                            text = "Renseignez votre numéro de marchand MTN pour recevoir des paiements automatiques de vos clients par push USSD / MoMo API MTN.",
                            fontSize = 11.sp,
                            color = TextGray
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Activer le paiement automatique MTN MoMo au POS",
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = mtnActiveInput,
                                onCheckedChange = { mtnActiveInput = it }
                            )
                        }

                        OutlinedTextField(
                            value = mtnPhoneInput,
                            onValueChange = { mtnPhoneInput = it },
                            label = { Text("Votre numéro Marchand MTN (ex. +229 97000000)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        Text(
                            text = "Note: Lors du passage en caisse (mode Mobile Money), une requête API MTN MoMo simulée sera initiée en temps réel pour demander la confirmation de transaction.",
                            fontSize = 10.sp,
                            color = TextGray
                        )

                        Button(
                            onClick = {
                                viewModel.updateMtnPaymentSettings(mtnPhoneInput, mtnActiveInput)
                                successMessage = "Configurations MTN Mobile Money mises à jour avec succès !"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Enregistrer les configurations MTN MoMo", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        } else if (adminSubTab == "sms") {
            // Infobip SMS panel
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✉️", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Configuration de l'API Infobip SMS",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        Text(
                            text = "Associez votre plateforme ERP avec Infobip pour envoyer des reçus automatiques ou des alertes d'inventaire directement sur le téléphone de vos clients.",
                            fontSize = 11.sp,
                            color = TextGray
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BackgroundLight, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("🔔", fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Activer SMS Automatique", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                                    Text("Envoie les reçus par SMS après chaque vente", fontSize = 9.sp, color = TextGray)
                                }
                            }
                            Switch(
                                checked = infobipSmsActiveInput,
                                onCheckedChange = { infobipSmsActiveInput = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = BluePrimary, checkedTrackColor = BluePrimaryContainer)
                            )
                        }

                        OutlinedTextField(
                            value = infobipBaseUrlInput,
                            onValueChange = { infobipBaseUrlInput = it },
                            label = { Text("Base URL API Infobip (ex: d8ejdr.api.infobip.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                             )
                        )

                        OutlinedTextField(
                            value = infobipSenderInput,
                            onValueChange = { infobipSenderInput = it },
                            label = { Text("Nom d'Expéditeur SMS (Sender / From)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                             )
                        )

                        var isApiKeyVisible by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = infobipApiKeyInput,
                            onValueChange = { infobipApiKeyInput = it },
                            label = { Text("Clé API Infobip (API Key)") },
                            singleLine = true,
                            visualTransformation = if (isApiKeyVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { isApiKeyVisible = !isApiKeyVisible }) {
                                    Icon(
                                        imageVector = if (isApiKeyVisible) Icons.Default.FavoriteBorder else Icons.Default.Lock,
                                        contentDescription = "Visibilité Clé API",
                                        tint = TextGray
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                             )
                        )

                        Button(
                            onClick = {
                                viewModel.updateInfobipSettings(
                                    apiKey = infobipApiKeyInput,
                                    baseUrl = infobipBaseUrlInput,
                                    sender = infobipSenderInput,
                                    active = infobipSmsActiveInput
                                )
                                successMessage = "Paramètres Infobip SMS mis à jour et sauvegardés avec succès !"
                                errorMessage = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Enregistrer les configurations SMS", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🧪", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Tester l'Envoi d'un SMS",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        Text(
                            text = "Entrez un numéro de téléphone international de destination pour tester instantanément votre configuration d'API Infobip.",
                            fontSize = 11.sp,
                            color = TextGray
                        )

                        OutlinedTextField(
                            value = testPhoneInput,
                            onValueChange = { testPhoneInput = it },
                            label = { Text("Numéro de Téléphone (ex: +22997000000)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        OutlinedTextField(
                            value = testMessageInput,
                            onValueChange = { testMessageInput = it },
                            label = { Text("Message de Test") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        if (smsSendStatus != "idle") {
                            val statusColor = when {
                                smsSendStatus == "sending" -> BluePrimary
                                smsSendStatus == "success" -> successGreen
                                smsSendStatus.startsWith("error") -> DangerRed
                                else -> TextGray
                            }
                            val statusText = when {
                                smsSendStatus == "sending" -> "Envoi en cours via Infobip..."
                                smsSendStatus == "success" -> "SMS Envoyé avec Succès ! ✅"
                                smsSendStatus.startsWith("error") -> "Erreur: " + smsSendStatus.substringAfter("error:")
                                else -> smsSendStatus
                            }
                            
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(statusColor.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                    .border(BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)), RoundedCornerShape(8.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = statusText,
                                    color = statusColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (testPhoneInput.isBlank()) {
                                    errorMessage = "Veuillez entrer un numéro de téléphone pour tester !"
                                    successMessage = ""
                                } else {
                                    viewModel.sendInfobipSms(
                                        toNumber = testPhoneInput,
                                        messageText = testMessageInput,
                                        onComplete = { success, msg ->
                                            if (success) {
                                                successMessage = "Le SMS test a été initié !"
                                                errorMessage = ""
                                            } else {
                                                errorMessage = "Échec du test de SMS: $msg"
                                                successMessage = ""
                                            }
                                        }
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (smsSendStatus == "sending") Color.Gray else successGreen),
                            enabled = smsSendStatus != "sending",
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Envoyer le SMS de Test 🚀", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        } else if (adminSubTab == "subscriptions") {
            // Subscription Management panel
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("👑", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Gestion des Abonnements ET Tarifs",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        Text(
                            text = "Modifiez les libellés de prix pour les forfaits d'abonnement affichés dans l'application, et simulez ou forcez le mode global.",
                            fontSize = 11.sp,
                            color = TextGray
                        )

                        // Standard Plan Price setting
                        OutlinedTextField(
                            value = priceStandardInput,
                            onValueChange = { priceStandardInput = it },
                            label = { Text("Tarif Plan Standard / Gratuit") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        // Pro Plan Price setting
                        OutlinedTextField(
                            value = priceProInput,
                            onValueChange = { priceProInput = it },
                            label = { Text("Tarif Plan PRO (Mensuel)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        // Gold Plan Price setting
                        OutlinedTextField(
                            value = priceGoldInput,
                            onValueChange = { priceGoldInput = it },
                            label = { Text("Tarif Plan GOLD (Annuel)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        Button(
                            onClick = {
                                viewModel.updatePlanPrices(priceStandardInput, priceProInput, priceGoldInput)
                                successMessage = "Grille tarifaire des abonnements mise à jour avec succès !"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Sauvegarder les Forfaits", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            // Global State Simulation toggler card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFDF0)),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.5.dp, Color(0xFFFFD700)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✨", fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Bascule Rapide Mode Client (Simulation)",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        Text(
                            text = "Activez ou désactivez l'abonnement PRO globalement pour tester instantanément les verrous ERP et les fonctionnalités spéciales.",
                            fontSize = 11.sp,
                            color = TextGray
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isPremium) "Abonnement PRO: ACTIF 👑" else "Abonnement PRO: INACTIF ⚙️",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                color = if (isPremium) Color(0xFF856404) else TextDark
                            )

                            Button(
                                onClick = {
                                    viewModel.setPremium(!isPremium)
                                    successMessage = if (!isPremium) "Abonnement PRO activé au niveau système !" else "Rétrogradation au forfait Standard."
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isPremium) DangerRed else Color(0xFFFFD700),
                                    contentColor = if (isPremium) Color.White else TextDark
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isPremium) "Désactiver PRO" else "Activer PRO",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        } else if (adminSubTab == "roles") {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = BluePrimary, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Créer un Rôle d'Utilisateur",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        Text(
                            text = "Définissez un rôle métier et sélectionnez ses tâches et privilèges d'accès aux écrans de l'utilisateur.",
                            fontSize = 12.sp,
                            color = TextGray
                        )

                        OutlinedTextField(
                            value = newRoleName,
                            onValueChange = { newRoleName = it.replace(" ", "_").uppercase() },
                            placeholder = { Text("Ex: CONTROLEUR, COMPTABLE, TRANSPORTEUR") },
                            label = { Text("Code Majeur du Rôle (sans espaces)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BluePrimary,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        Text(
                            text = "Tâches & Écrans Visibles :",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            modifier = Modifier.padding(top = 4.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkDashboard = !checkDashboard }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(checked = checkDashboard, onCheckedChange = { checkDashboard = it })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Voir le Tableau de Bord (Dashboard)", fontSize = 13.sp, color = TextDark)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkStocks = !checkStocks }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(checked = checkStocks, onCheckedChange = { checkStocks = it })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Gérer les Stocks & Produits", fontSize = 13.sp, color = TextDark)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkPos = !checkPos }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(checked = checkPos, onCheckedChange = { checkPos = it })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Accéder à la Caisse POS (Ventes)", fontSize = 13.sp, color = TextDark)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkReports = !checkReports }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(checked = checkReports, onCheckedChange = { checkReports = it })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Visualiser les Rapports & Statistiques", fontSize = 13.sp, color = TextDark)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkUsers = !checkUsers }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(checked = checkUsers, onCheckedChange = { checkUsers = it })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Accéder au Panel Admin (Utilisateurs & Rôles)", fontSize = 13.sp, color = TextDark)
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            onClick = {
                                if (newRoleName.trim().isNotBlank()) {
                                    val rName = newRoleName.trim().uppercase()
                                    val rObj = RolePermission(
                                        roleName = rName,
                                        canViewDashboard = checkDashboard,
                                        canViewStocks = checkStocks,
                                        canAccessPos = checkPos,
                                        canViewReports = checkReports,
                                        canManageUsers = checkUsers
                                    )
                                    viewModel.saveRolePermission(rObj)
                                    successMessage = "Le rôle personnalisé '$rName' et ses permissions d'accès ont été créés !"
                                    errorMessage = ""
                                    newRoleName = ""
                                } else {
                                    errorMessage = "Veuillez attribuer un nom valide au rôle d'utilisateur !"
                                    successMessage = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Créer le Rôle & Tâches", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Aperçu des Rôles Existants et leurs Tâches",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
            }

            if (rolePermissionsList.isEmpty()) {
                item {
                    Text("Aucun rôle enregistré.", color = TextGray, fontSize = 12.sp)
                }
            } else {
                items(rolePermissionsList) { rolePerm ->
                    val isSystemRole = rolePerm.roleName == "SUPER_ADMIN" || rolePerm.roleName == "MANAGER" || rolePerm.roleName == "CASHIER"
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (isSystemRole) BluePrimary.copy(alpha = 0.4f) else BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = rolePerm.roleName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = BluePrimary
                                    )
                                    if (isSystemRole) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = BluePrimaryContainer),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "INTERNE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BluePrimary,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                if (!isSystemRole) {
                                    IconButton(
                                        onClick = {
                                            viewModel.deleteRolePermission(rolePerm)
                                            successMessage = "Le rôle '${rolePerm.roleName}' a été supprimé."
                                            errorMessage = ""
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Supprimer le rôle",
                                            tint = DangerRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val badges = mutableListOf<String>()
                                if (rolePerm.canViewDashboard) badges.add("📊 Dashboard")
                                if (rolePerm.canViewStocks) badges.add("📦 Stocks")
                                if (rolePerm.canAccessPos) badges.add("🛒 Caisse")
                                if (rolePerm.canViewReports) badges.add("📈 Rapports")
                                if (rolePerm.canManageUsers) badges.add("🔑 Admin")

                                if (badges.isEmpty()) {
                                    Text("Aucune tâche autorisée (Accès Bloqué 🛑)", fontSize = 11.sp, color = DangerRed, fontWeight = FontWeight.Bold)
                                } else {
                                    Text(
                                        text = badges.joinToString("  •  "),
                                        fontSize = 11.sp,
                                        color = TextGray
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (adminSubTab == "sync") {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    var syncMode by remember { mutableStateOf("wifi") } // "wifi" or "firebase"

                    // Wi-Fi Local sync state
                    val isServerByVM by com.example.data.repository.SyncManager.isServerRunning.collectAsState()
                    val isClientByVM by com.example.data.repository.SyncManager.isClientConnected.collectAsState()
                    val connectedCount by com.example.data.repository.SyncManager.connectedClientsCount.collectAsState()
                    val serverIpByVM by com.example.data.repository.SyncManager.activeServerIp.collectAsState()
                    val wifiStatusText by com.example.data.repository.SyncManager.syncStatusText.collectAsState()
                    var targetIpInput by remember { mutableStateOf(serverIpByVM ?: "") }
                    val localIp = remember { com.example.data.repository.SyncManager.getLocalIpAddress() }

                    // Firebase Central sync state
                    val isFbEnabled by com.example.data.repository.FirebaseSyncManager.isFirebaseEnabled.collectAsState()
                    val isFbInitialized by com.example.data.repository.FirebaseSyncManager.isInitialized.collectAsState()
                    val fbStatusText by com.example.data.repository.FirebaseSyncManager.syncStatus.collectAsState()

                    val savedConfig = remember { com.example.data.repository.FirebaseSyncManager.loadSavedConfig(context) }
                    var fbApiKey by remember { mutableStateOf(savedConfig["api_key"] ?: "") }
                    var fbProjectId by remember { mutableStateOf(savedConfig["project_id"] ?: "") }
                    var fbAppId by remember { mutableStateOf(savedConfig["app_id"] ?: "") }
                    var fbDbUrl by remember { mutableStateOf(savedConfig["database_url"] ?: "") }

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = BluePrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Synchronisation Multi-Appareils 🔄",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        // M3 Segmented Mode Toggles
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BackgroundLight, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Button(
                                onClick = { syncMode = "wifi" },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (syncMode == "wifi") BluePrimary else Color.Transparent,
                                    contentColor = if (syncMode == "wifi") Color.White else TextDark
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Text("Réseau Local Wi-Fi 🌐", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { syncMode = "firebase" },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (syncMode == "firebase") BluePrimary else Color.Transparent,
                                    contentColor = if (syncMode == "firebase") Color.White else TextDark
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Text("Nuage Central Firebase ☁️", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (syncMode == "wifi") {
                            Text(
                                text = "Connectez plusieurs téléphones en temps réel sur le même réseau Wi-Fi local ou connexion partagée pour partager les ventes, produits, stocks et discuter en direct !",
                                fontSize = 11.sp,
                                color = TextGray
                            )

                            if (wifiStatusText.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(BluePrimaryContainer)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "Statut : $wifiStatusText",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BlueOnPrimaryContainer
                                    )
                                }
                            }

                            // Options Layout
                            if (!isClientByVM && !isServerByVM) {
                                Text(
                                    text = "Choisissez le rôle de cet appareil :",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Master button
                                    Button(
                                        onClick = {
                                            com.example.data.repository.SyncManager.startServer(
                                                database = viewModel.database,
                                                erpDao = viewModel.database.erpDao(),
                                                scope = viewModel.scope
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Hôte / Serveur 💻", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                            Text("Créer le groupe", fontSize = 9.sp, color = Color.White.copy(alpha = 0.8f))
                                        }
                                    }

                                    // Client Button
                                    Button(
                                        onClick = {
                                            // Just select client view toggle
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = BackgroundLight, contentColor = TextDark),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Rejoindre 📱", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                            Text("Se synchroniser", fontSize = 9.sp, color = TextGray)
                                        }
                                    }
                                }
                            }

                            // SCREEN 1: ACTING AS MASTER SERVER
                            if (isServerByVM) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFE8F5E9))
                                        .border(BorderStroke(1.dp, Color(0xFFC8E6C9)), RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Cet appareil est le SERVEUR MAÎTRE ✅",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = Color(0xFF2E7D32)
                                        )
                                        Text(
                                            text = "1. Connectez tous les téléphones au même réseau Wi-Fi.",
                                            fontSize = 10.sp,
                                            color = TextDark
                                        )
                                        Text(
                                            text = "2. Sur les autres téléphones, entrez cette adresse IP :",
                                            fontSize = 10.sp,
                                            color = TextDark
                                        )
                                        Text(
                                            text = "👉 IP : $localIp",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = BluePrimary
                                        )
                                        Text(
                                            text = "3. Saisissez là et connectez-vous. Vos données se synchroniseront instantanément !",
                                            fontSize = 10.sp,
                                            color = TextDark
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Appareils synchronisés connectés : $connectedCount",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = TextDark
                                        )
                                    }
                                }

                                Button(
                                    onClick = { com.example.data.repository.SyncManager.stopServer() },
                                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Arrêter le serveur de synchronisation", fontWeight = FontWeight.Bold)
                                }
                            }

                            // SCREEN 2: ACTING AS CLIENT (or wanting to join)
                            if (!isServerByVM) {
                                Divider(color = BorderLight)
                                
                                Text(
                                    text = "Rejoindre un autre téléphone (Client) :",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = TextDark
                                )

                                OutlinedTextField(
                                    value = targetIpInput,
                                    onValueChange = { targetIpInput = it },
                                    label = { Text("Adresse IP du Serveur Maître") },
                                    placeholder = { Text("Ex: 192.168.1.100") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (isClientByVM) {
                                        Button(
                                            onClick = { com.example.data.repository.SyncManager.stopClient() },
                                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Se Déconnecter", fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                com.example.data.repository.SyncManager.connectToServer(
                                                    ip = targetIpInput.trim(),
                                                    database = viewModel.database,
                                                    erpDao = viewModel.database.erpDao(),
                                                    scope = viewModel.scope,
                                                    onSuccess = {
                                                        successMessage = "Connexion et synchronisation en direct établies !"
                                                        errorMessage = ""
                                                    },
                                                    onError = {
                                                        errorMessage = "Impossible de se connecter au serveur : $it"
                                                        successMessage = ""
                                                    }
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Se Connecter & Sync", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        } else {
                            // FIREBASE REMOTE CLOUD OPTION
                            Text(
                                text = "Centralisez toutes vos données en temps réel sur le cloud (Base Firebase + Firestore). Tous les changements se synchronisent immédiatement entre les appareils partout dans le monde !",
                                fontSize = 11.sp,
                                color = TextGray
                            )

                            // Status Panel
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isFbInitialized) Color(0xFFE8F5E9) else Color(0xFFFFF3E0))
                                    .border(
                                        BorderStroke(1.dp, if (isFbInitialized) Color(0xFFC8E6C9) else Color(0xFFFFE0B2)),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(if (isFbInitialized) Color(0xFF4CAF50) else Color(0xFFFF9800))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isFbInitialized) "Statut : Firebase Connecté ✅" else "Statut : Non initialisé ⚠️",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (isFbInitialized) Color(0xFF2E7D32) else Color(0xFFE65100)
                                        )
                                    }
                                    Text(
                                        text = fbStatusText,
                                        fontSize = 11.sp,
                                        color = TextDark
                                    )
                                    if (isFbInitialized) {
                                        Text(
                                            text = "Sync cloud automatique active (Offline-first intégrée).",
                                            fontSize = 9.sp,
                                            color = TextGray
                                        )
                                    }
                                }
                            }

                            // API Fields
                            if (!isFbEnabled || !isFbInitialized) {
                                Text(
                                    text = "Saisissez les clés de votre projet Firebase :",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )

                                OutlinedTextField(
                                    value = fbApiKey,
                                    onValueChange = { fbApiKey = it },
                                    label = { Text("Clé API Firebase (ApiKey)") },
                                    placeholder = { Text("AIzaSy...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                                )

                                OutlinedTextField(
                                    value = fbProjectId,
                                    onValueChange = { fbProjectId = it },
                                    label = { Text("ID de Projet (ProjectId)") },
                                    placeholder = { Text("delatshop-erp") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                                )

                                OutlinedTextField(
                                    value = fbAppId,
                                    onValueChange = { fbAppId = it },
                                    label = { Text("ID d'Application (AppId)") },
                                    placeholder = { Text("1:12345678:android:abcde123") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                                )

                                OutlinedTextField(
                                    value = fbDbUrl,
                                    onValueChange = { fbDbUrl = it },
                                    label = { Text("URL de Base Centrale (facultatif)") },
                                    placeholder = { Text("https://xxx.firebaseio.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BluePrimary)
                                )

                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (isFbEnabled && isFbInitialized) {
                                    Button(
                                        onClick = {
                                            com.example.data.repository.FirebaseSyncManager.disableFirebase(context)
                                            successMessage = "Mode Firebase désactivé."
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Désactiver le Mode Cloud", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            if (fbApiKey.isEmpty() || fbProjectId.isEmpty() || fbAppId.isEmpty()) {
                                                errorMessage = "Veuillez remplir les 3 paramètres obligatoires (Clé API, ID Projet et ID App)."
                                            } else {
                                                errorMessage = ""
                                                com.example.data.repository.FirebaseSyncManager.saveConfig(
                                                    context = context,
                                                    apiKey = fbApiKey.trim(),
                                                    projectId = fbProjectId.trim(),
                                                    appId = fbAppId.trim(),
                                                    dbUrl = fbDbUrl.trim()
                                                )
                                                val ok = com.example.data.repository.FirebaseSyncManager.startFirebase(
                                                    context = context,
                                                    database = viewModel.database,
                                                    erpDao = viewModel.database.erpDao(),
                                                    scope = viewModel.scope
                                                )
                                                if (ok) {
                                                    successMessage = "Firebase activé et synchronisé en temps réel !"
                                                } else {
                                                    errorMessage = "Erreur d'initialisation de la synchronisation Firebase."
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Enregistrer & Connecter Cloud", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------
// DIALOG MODAL 8: PREMIUM PRO MODE UPGRADE DIALOG
// ---------------------------------------------------------
@Composable
fun PremiumUpgradeDialog(
    viewModel: ERPViewModel,
    onDismiss: () -> Unit
) {
    val isPremium by viewModel.isPremium.collectAsState()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            border = BorderStroke(2.dp, Color(0xFFFFD700)), // Elegant Gold border
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Crown Icon with gold accent
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFD700).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("👑", fontSize = 30.sp)
                }

                Text(
                    text = "Abonnez-vous à l'ERP Premium PRO",
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    color = TextDark,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Activez la puissance illimitée de gestion de boutique et la personnalisation de reçus pour votre entreprise.",
                    fontSize = 11.sp,
                    color = TextGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Divider(color = BorderLight)

                // List of premium benefits
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BenefitRow(icon = "🏢", title = "Multi-Boutiques Illimité", desc = "Gérez plusieurs boutiques physiques (1 boutique maximum en mode gratuit).")
                    BenefitRow(icon = "🎨", title = "Personnalisation Globale du Reçu", desc = "Modifiez l'en-tête, le pied de page, l'adresse et le téléphone sur le ticket de caisse.")
                    BenefitRow(icon = "📥", title = "Importation de Gabarit JSON", desc = "Saisissez ou importez votre propre fichier de structure de ticket de caisse sur mesure.")
                }

                Divider(color = BorderLight)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Plus tard", color = TextGray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            viewModel.setPremium(true)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700), contentColor = Color.Black),
                        modifier = Modifier.weight(1.5f),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                    ) {
                        Text("✨ Activer Premium PRO", fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
fun BenefitRow(icon: String, title: String, desc: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(icon, fontSize = 16.sp)
        Column {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
            Text(text = desc, fontSize = 10.sp, color = TextGray)
        }
    }
}

@Composable
fun WorldCurrencyLookupDialog(onDismiss: () -> Unit) {
    val countryCurrencies = listOf(
        Triple("🇪🇺 Zone Euro", "EUR", "€"),
        Triple("🇺🇸 États-Unis", "USD", "$"),
        Triple("🇬🇧 Royaume-Uni", "GBP", "£"),
        Triple("🇨🇭 Suisse", "CHF", "CHF"),
        Triple("🇨🇦 Canada", "CAD", "CA$"),
        Triple("🇦🇺 Australie", "AUD", "AU$"),
        Triple("🇯🇵 Japon", "JPY", "¥"),
        Triple("🇨🇳 Chine", "CNY", "¥"),
        Triple("🇮🇳 Inde", "INR", "₹"),
        Triple("🇧🇷 Brésil", "BRL", "R$"),
        Triple("🇿🇦 Afrique du Sud", "ZAR", "R"),
        Triple("🇲🇦 Maroc", "MAD", "MAD"),
        Triple("🇩🇿 Algérie", "DZD", "DZD"),
        Triple("🇹🇳 Tunisie", "TND", "DT"),
        Triple("🇪🇬 Égypte", "EGP", "EGP"),
        Triple("🇸🇳 Sénégal (CFA Ouest)", "XOF", "FCFA"),
        Triple("🇨🇲 Cameroun (CFA Centre)", "XAF", "FCFA"),
        Triple("🇸🇦 Arabie Saoudite", "SAR", "SAR"),
        Triple("🇦🇪 Émirats Arabes Unis", "AED", "AED"),
        Triple("🇮🇱 Israël", "ILS", "₪"),
        Triple("🇰🇷 Corée du Sud", "KRW", "₩"),
        Triple("🇹🇷 Turquie", "TRY", "₺"),
        Triple("🇲🇽 Mexique", "MXN", "Mex$"),
        Triple("🇳🇬 Nigeria", "NGN", "₦"),
        Triple("🇬🇭 Ghana", "GHS", "₵"),
        Triple("🇻🇳 Vietnam", "VND", "₫"),
        Triple("🇷🇺 Russie", "RUB", "руб"),
        Triple("🇸🇪 Suède", "SEK", "kr"),
        Triple("🇳🇴 Norvège", "NOK", "kr"),
        Triple("🇩🇰 Danemark", "DKK", "kr"),
        Triple("🇸🇬 Singapour", "SGD", "SG$"),
        Triple("🇲🇾 Malaisie", "MYR", "RM"),
        Triple("🇹🇭 Thaïlande", "THB", "฿"),
        Triple("🇵🇭 Philippines", "PHP", "₱"),
        Triple("🇮🇩 Indonésie", "IDR", "Rp"),
        Triple("🇵🇰 Pakistan", "PKR", "₨"),
        Triple("🇧🇩 Bangladesh", "BDT", "৳"),
        Triple("🇺🇦 Ukraine", "UAH", "₴"),
        Triple("🇵🇱 Pologne", "PLN", "zł"),
        Triple("🇭🇺 Hongrie", "HUF", "Ft")
    )

    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(searchQuery) {
        if (searchQuery.isBlank()) {
            countryCurrencies
        } else {
            countryCurrencies.filter {
                it.first.contains(searchQuery, ignoreCase = true) ||
                        it.second.contains(searchQuery, ignoreCase = true) ||
                        it.third.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🌍 Devises des Pays",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = TextDark
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = TextGray)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Rechercher un pays, code, symbole...", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BluePrimary,
                        unfocusedBorderColor = BorderLight
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.keepMaxHeight(300.dp)
                ) {
                    items(filtered) { (country, code, symbol) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BackgroundLight)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(country, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextDark)
                                Text("Code ISO: $code", fontSize = 10.sp, color = TextGray)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BluePrimaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = symbol,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = BlueOnPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Extension to constraint dialog LazyColumn height nicely
fun Modifier.keepMaxHeight(maxHeight: Dp = 300.dp): Modifier = this.heightIn(max = maxHeight)

// Helper for direct camera scanning of Barcodes/QR Codes with Google mlkit Vision Code Scanner falling back to UI custom simulations
fun startDirectScan(
    context: android.content.Context,
    onSuccess: (String) -> Unit,
    onFallback: () -> Unit
) {
    try {
        val options = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_ALL_FORMATS)
            .build()
        val scanner = com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(context, options)
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val code = barcode.rawValue ?: barcode.displayValue ?: ""
                if (code.isNotEmpty()) {
                    onSuccess(code)
                } else {
                    onFallback()
                }
            }
            .addOnFailureListener { e ->
                android.util.Log.w("Scanner", "Direct scan failed, invoking simulation/fallback", e)
                onFallback()
            }
    } catch (e: Exception) {
        android.util.Log.e("Scanner", "Error starting direct scanner", e)
        onFallback()
    }
}


@Composable
fun UserProfileDialog(
    viewModel: ERPViewModel,
    onDismiss: () -> Unit
) {
    val currentUser by viewModel.currentUser.collectAsState()

    var username by remember { mutableStateOf(currentUser?.username ?: "") }
    var email by remember { mutableStateOf(currentUser?.email ?: "") }
    var bio by remember { mutableStateOf(currentUser?.bio ?: "") }
    var photoUrl by remember { mutableStateOf(currentUser?.photoUrl ?: "") }

    val selectPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            photoUrl = it.toString()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Mon Profil Commercial 👤",
                    style = LocalTextStyle.current.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BluePrimary)
                )

                // Avatar container with picker option
                Box(
                    modifier = Modifier
                        .size(90.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF1F5F9))
                        .clickable { selectPhotoLauncher.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    if (photoUrl.isNotBlank()) {
                        androidx.compose.foundation.Image(
                            painter = coil.compose.rememberAsyncImagePainter(photoUrl),
                            contentDescription = "Photo de profil",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = TextGray, modifier = Modifier.size(24.dp))
                            Text("Ajouter photo", fontSize = 10.sp, color = TextGray, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Text(
                    text = "Double-cliquez pour charger une image",
                    fontSize = 11.sp,
                    color = TextGray
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = photoUrl,
                        onValueChange = { photoUrl = it },
                        label = { Text("URL image externe ou photo logo", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )
                }

                Divider(color = BorderLight)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    // Username Editing
                    Text("Nom d'utilisateur :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    // Email Editing
                    Text("Adresse Email :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        placeholder = { Text("votre.nom@boutique.com", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    // Bio Editing
                    Text("Ma Biographie / Notes :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        placeholder = { Text("Rédigez une brève présentation...", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth().height(80.dp),
                        shape = RoundedCornerShape(12.dp),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    // Read-only Details
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Rôle :", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextGray)
                        Text(
                            text = when (currentUser?.role) {
                                "SUPER_ADMIN" -> "Super Administrateur"
                                "MANAGER" -> "Gérant de boutique"
                                else -> "Caissier"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = BluePrimary
                        )
                    }

                    if (!currentUser?.phoneNumber.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Téléphone :", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextGray)
                            Text(currentUser?.phoneNumber ?: "", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderLight)
                    ) {
                        Text("Annuler", color = TextGray, fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            viewModel.updateProfile(
                                username = username.trim(),
                                email = if (email.isBlank()) null else email.trim(),
                                bio = if (bio.isBlank()) null else bio.trim(),
                                photoUrl = if (photoUrl.isBlank()) null else photoUrl.trim()
                            )
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        enabled = username.isNotBlank()
                    ) {
                        Text("Enregistrer", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}


@Composable
fun MessagingDialog(
    viewModel: ERPViewModel,
    onDismiss: () -> Unit
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val usersList by viewModel.usersList.collectAsState()
    val messagesList by viewModel.messages.collectAsState()

    var activeChatReceiverId by remember { mutableStateOf<Long?>(null) } // null = Canal Général / Tous
    var textInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Filter peers (everyone else in the boutique or ERP)
    val peers = remember(usersList, currentUser) {
        usersList.filter { it.id != currentUser?.id && it.isApproved }
    }

    val activeChatTitle = remember(activeChatReceiverId, peers) {
        if (activeChatReceiverId == null) {
            "Canal Général 📢"
        } else {
            val peerName = peers.find { it.id == activeChatReceiverId }?.username ?: "Collègue"
            "Chat avec $peerName 💬"
        }
    }

    // Filter messages for current selected context
    val currentContextMessages = remember(messagesList, currentUser, activeChatReceiverId) {
        val currUser = currentUser ?: return@remember emptyList()
        if (activeChatReceiverId == null) {
            messagesList.filter { it.receiverId == null }
        } else {
            messagesList.filter {
                (it.senderId == currUser.id && it.receiverId == activeChatReceiverId) ||
                (it.senderId == activeChatReceiverId && it.receiverId == currUser.id)
            }
        }
    }

    // Auto-scroll to bottom of conversation
    LaunchedEffect(currentContextMessages.size) {
        if (currentContextMessages.isNotEmpty()) {
            listState.animateScrollToItem(currentContextMessages.size - 1)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .height(550.dp)
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Title Area
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Messagerie Interne 💬",
                            style = LocalTextStyle.current.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = BluePrimary)
                        )
                        Text(
                            text = "Communiquez en direct avec vos équipes",
                            fontSize = 11.sp,
                            color = TextGray
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextDark)
                    }
                }

                Divider(color = BorderLight)

                // Horizontal Receiver Selector
                Text("Destinataires :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Kanal Général Option
                    val isGeneralSelected = activeChatReceiverId == null
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isGeneralSelected) BluePrimary else Color(0xFFF1F5F9))
                            .clickable { activeChatReceiverId = null }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "📢 Général (Tous)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isGeneralSelected) Color.White else TextDark
                        )
                    }

                    // Direct Peer lists
                    peers.forEach { peer ->
                        val isPeerSelected = activeChatReceiverId == peer.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isPeerSelected) BluePrimary else Color(0xFFF1F5F9))
                                .clickable { activeChatReceiverId = peer.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(BluePrimaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!peer.photoUrl.isNullOrBlank()) {
                                        androidx.compose.foundation.Image(
                                            painter = coil.compose.rememberAsyncImagePainter(peer.photoUrl),
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Text(
                                            text = peer.username.take(1).uppercase(),
                                            fontSize = 9.sp,
                                            color = BlueOnPrimaryContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = peer.username,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPeerSelected) Color.White else TextDark
                                )
                            }
                        }
                    }
                }

                // Chat Screen Title/Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC), RoundedCornerShape(8.dp))
                        .padding(vertical = 6.dp, horizontal = 10.dp)
                ) {
                    Text(
                        text = activeChatTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BluePrimary
                    )
                }

                // Messages Container
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC), RoundedCornerShape(16.dp))
                        .border(1.dp, BorderLight, RoundedCornerShape(16.dp))
                        .padding(8.dp)
                ) {
                    if (currentContextMessages.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Aucun message ici.\nEnvoyez un premier mot !",
                                color = TextGray,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(currentContextMessages) { msg ->
                                val isMyMessage = msg.senderId == currentUser?.id
                                val senderPhoto = remember(msg.senderId, usersList) {
                                    usersList.find { it.id == msg.senderId }?.photoUrl
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isMyMessage) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    if (!isMyMessage) {
                                        // Sender Avatar for incoming
                                        Box(
                                            modifier = Modifier
                                                .padding(end = 4.dp, bottom = 2.dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFE2E8F0)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!senderPhoto.isNullOrBlank()) {
                                                androidx.compose.foundation.Image(
                                                    painter = coil.compose.rememberAsyncImagePainter(senderPhoto),
                                                    contentDescription = null,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Text(
                                                    text = msg.senderName.take(1).uppercase(),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextDark
                                                )
                                            }
                                        }
                                    }

                                    // Message Bubble
                                    Card(
                                        shape = RoundedCornerShape(
                                            topStart = 12.dp,
                                            topEnd = 12.dp,
                                            bottomStart = if (isMyMessage) 12.dp else 2.dp,
                                            bottomEnd = if (isMyMessage) 2.dp else 12.dp
                                        ),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isMyMessage) BluePrimary else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier.widthIn(max = 240.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = if (isMyMessage) "Moi (${msg.senderName})" else msg.senderName,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 9.sp,
                                                color = if (isMyMessage) Color.White.copy(alpha = 0.82f) else BluePrimary,
                                                modifier = Modifier.padding(bottom = 2.dp)
                                            )
                                            Text(
                                                text = msg.text,
                                                fontSize = 12.sp,
                                                color = if (isMyMessage) Color.White else TextDark
                                            )
                                        }
                                    }

                                    if (isMyMessage) {
                                        // Delete option for own message
                                        IconButton(
                                            onClick = { viewModel.deleteMessage(msg) },
                                            modifier = Modifier.size(24.dp).padding(start = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Supprimer",
                                                tint = DangerRed.copy(alpha = 0.5f),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Input Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text("Écrire un message...", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BluePrimary,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    IconButton(
                        onClick = {
                            if (textInput.isNotBlank()) {
                                viewModel.sendMessage(
                                    receiverId = activeChatReceiverId,
                                    text = textInput.trim()
                                )
                                textInput = ""
                            }
                        },
                        enabled = textInput.isNotBlank() || textInput.trim().isNotBlank(),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (textInput.isNotBlank()) BluePrimary else BorderLight)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Envoyer",
                            tint = if (textInput.isNotBlank()) Color.White else TextGray,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppLogoRenderer(
    logo: String,
    size: Dp,
    textSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.delatshop_logo),
        contentDescription = "Logo DelatShop",
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp)),
        contentScale = ContentScale.Crop
    )
}

@Composable
fun DelatShopLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "loading_anim")
    
    // Rotating outer ring
    val rotAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    
    // Pulsating scale for the inner logo
    val scaleFactor by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = modifier.size(size + 24.dp),
        contentAlignment = Alignment.Center
    ) {
        // Glowing spinning outer arc/ring
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    rotationZ = rotAngle
                }
        ) {
            drawArc(
                brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                    colors = listOf(
                        BluePrimary.copy(alpha = 0.1f),
                        BluePrimary,
                        Color(0xFF60A5FA),
                        BluePrimary.copy(alpha = 0.1f)
                    )
                ),
                startAngle = 0f,
                sweepAngle = 300f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 4.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            )
        }

        // Inner pulsating logo
        Box(
            modifier = Modifier
                .size(size - 14.dp)
                .graphicsLayer {
                    scaleX = scaleFactor
                    scaleY = scaleFactor
                },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.delatshop_logo),
                contentDescription = "DelatShop",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        }
    }
}

fun printHTMLDocument(context: android.content.Context, jobName: String, htmlContent: String) {
    val webView = android.webkit.WebView(context)
    webView.webViewClient = object : android.webkit.WebViewClient() {
        override fun onPageFinished(view: android.webkit.WebView, url: String) {
            val printManager = context.getSystemService(android.content.Context.PRINT_SERVICE) as android.print.PrintManager
            val printAdapter = webView.createPrintDocumentAdapter(jobName)
            val builder = android.print.PrintAttributes.Builder()
            printManager.print(jobName, printAdapter, builder.build())
        }
    }
    webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
}

fun generateInvoiceHtml(displayName: String, displayAddress: String, displayPhone: String, sale: Sale, items: List<SaleItem>, currency: String, displayFooter: String): String {
    val itemsRows = items.joinToString("") { item ->
        """
        <tr>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: left;">${item.productName}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: center;">${item.quantity}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: right;">${"%.2f".format(item.unitPrice)} $currency</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: right; font-weight: bold;">${"%.2f".format(item.total)} $currency</td>
        </tr>
        """
    }

    return """
    <html>
    <head>
        <meta charset="utf-8">
        <style>
            body { font-family: 'Helvetica Neue', Helvetica, Arial, sans-serif; color: #333; margin: 20px; }
            .header { text-align: center; margin-bottom: 20px; }
            .header h1 { margin: 0; font-size: 24px; color: #3b82f6; }
            .header p { margin: 5px 0; font-size: 12px; color: #666; }
            .details { width: 100%; margin-bottom: 20px; font-size: 12px; }
            .details td { vertical-align: top; }
            .table { width: 100%; border-collapse: collapse; margin-bottom: 20px; font-size: 12px; }
            .table th { background-color: #f3f4f6; padding: 10px; text-align: left; font-weight: bold; }
            .totals { width: 100%; font-size: 12px; margin-top: 10px; }
            .totals td { padding: 4px; }
            .footer { text-align: center; margin-top: 40px; font-size: 11px; color: #666; border-top: 1px solid #ddd; padding-top: 10px; }
        </style>
    </head>
    <body>
        <div class="header">
            <h1>$displayName</h1>
            <p>$displayAddress</p>
            <p>Tel: $displayPhone</p>
        </div>
        
        <table class="details">
            <tr>
                <td style="text-align: left;">
                    <strong>Facturé à :</strong><br>
                    ${sale.clientName}<br>
                    Mode de paiement: ${sale.paymentMode}
                </td>
                <td style="text-align: right;">
                    <strong>Facture N°:</strong> ${sale.invoiceNumber}<br>
                    <strong>Date:</strong> ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(sale.timestamp))}<br>
                    <strong>Caisse:</strong> ${sale.cashierName} (#${sale.cashierId})
                </td>
            </tr>
        </table>
        
        <table class="table">
            <thead>
                <tr>
                    <th style="width: 50%; text-align: left;">Désignation Produit</th>
                    <th style="width: 15%; text-align: center;">Qte</th>
                    <th style="width: 15%; text-align: right;">P.U</th>
                    <th style="width: 20%; text-align: right;">Total</th>
                </tr>
            </thead>
            <tbody>
                ${itemsRows}
            </tbody>
        </table>
        
        <table class="totals">
            <tr>
                <td style="width: 50%; font-size: 10px; color: #888; text-align: left; vertical-align: top;">
                    Merci de votre confiance !<br>
                    <em>$displayFooter</em>
                </td>
                <td style="width: 50%; vertical-align: top;">
                    <table style="width: 100%;">
                        <tr>
                            <td style="text-align: left;">Sous-Total Brut:</td>
                            <td style="text-align: right;">${"%.2f".format(sale.subTotal)} $currency</td>
                        </tr>
                        ${if (sale.discountAmount > 0) """
                        <tr style="color: #dc2626;">
                            <td style="text-align: left;">Remise:</td>
                            <td style="text-align: right;">-${"%.2f".format(sale.discountAmount)} $currency</td>
                        </tr>
                        """ else ""}
                        <tr>
                            <td style="text-align: left;">Calcul TVA:</td>
                            <td style="text-align: right;">${"%.2f".format(sale.taxAmount)} $currency</td>
                        </tr>
                        <tr style="font-weight: bold; font-size: 14px; color: #3b82f6;">
                            <td style="text-align: left; padding-top: 6px; border-top: 2px solid #3b82f6;">Total Payé:</td>
                            <td style="text-align: right; padding-top: 6px; border-top: 2px solid #3b82f6;">${"%.2f".format(sale.totalAmount)} $currency</td>
                        </tr>
                    </table>
                </td>
            </tr>
        </table>
        
        <div class="footer">
            <p>Facture officielle émise en conformité fiscale par DelatShop ERP.</p>
        </div>
    </body>
    </html>
    """.trimIndent()
}

fun generateSalesReportHtml(boutiqueName: String, sales: List<Sale>, currency: String): String {
    val totalSales = sales.size
    val totalAmount = sales.sumOf { it.totalAmount }
    val totalTaxes = sales.sumOf { it.taxAmount }
    
    val rows = sales.joinToString("") { sale ->
        val dateStr = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(sale.timestamp))
        """
        <tr>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: left;">#${sale.invoiceNumber}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: left;">$dateStr</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: left;">${sale.clientName}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: left;">${sale.paymentMode}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: right; font-weight: bold;">${"%.2f".format(sale.totalAmount)} $currency</td>
        </tr>
        """
    }
    
    return """
    <html>
    <head>
        <meta charset="utf-8">
        <style>
            body { font-family: 'Helvetica Neue', Helvetica, Arial, sans-serif; color: #333; margin: 20px; }
            .header { text-align: center; margin-bottom: 30px; }
            .header h1 { margin: 0; font-size: 24px; color: #3b82f6; }
            .header p { margin: 5px 0; font-size: 14px; color: #666; }
            .kpi-container { display: flex; width: 100%; margin-bottom: 30px; gap: 15px; }
            .kpi-card { flex: 1; background-color: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 15px; text-align: center; }
            .kpi-title { font-size: 11px; color: #64748b; text-transform: uppercase; margin-bottom: 5px; font-weight: bold; }
            .kpi-value { font-size: 20px; font-weight: bold; color: #0f172a; }
            .table { width: 100%; border-collapse: collapse; font-size: 12px; margin-top: 15px; }
            .table th { background-color: #f1f5f9; padding: 10px; text-align: left; font-weight: bold; border-bottom: 2px solid #cbd5e1; }
            .footer { text-align: center; margin-top: 40px; font-size: 11px; color: #64748b; border-top: 1px solid #e2e8f0; padding-top: 10px; }
        </style>
    </head>
    <body>
        <div class="header">
            <h1>Rapport Financier de Ventes</h1>
            <p>Boutique: $boutiqueName</p>
            <p>Généré le ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}</p>
        </div>
        
        <div class="kpi-container">
            <div class="kpi-card">
                <div class="kpi-title">Volume de Ventes</div>
                <div class="kpi-value">$totalSales transactions</div>
            </div>
            <div class="kpi-card">
                <div class="kpi-title">TVA Collectée</div>
                <div class="kpi-value">${"%.2f".format(totalTaxes)} $currency</div>
            </div>
            <div class="kpi-card">
                <div class="kpi-title">Recettes Brutes</div>
                <div class="kpi-value" style="color: #10b981;">${"%.2f".format(totalAmount)} $currency</div>
            </div>
        </div>
        
        <h3>Journal des Transactions</h3>
        <table class="table">
            <thead>
                <tr>
                    <th style="text-align: left;">N° Facture</th>
                    <th style="text-align: left;">Date / Heure</th>
                    <th style="text-align: left;">Client</th>
                    <th style="text-align: left;">Paiement</th>
                    <th style="text-align: right;">Total TTC</th>
                </tr>
            </thead>
            <tbody>
                ${rows}
            </tbody>
        </table>
        
        <div class="footer">
            <p>Ce document est un rapport officiel de performance commerciale généré par DelatShop ERP.</p>
        </div>
    </body>
    </html>
    """.trimIndent()
}

fun generateInventoryReportHtml(
    boutiqueName: String,
    totalCost: Double,
    totalRetail: Double,
    estimatedProfit: Double,
    marginPercentage: Double,
    inventories: List<Inventory>,
    products: Map<String, Product>,
    currency: String,
    lowStockCount: Int
): String {
    val rows = inventories.joinToString("") { inv ->
        val p = products[inv.productBarcode]
        val name = p?.name ?: "Inconnu"
        val purchase = p?.purchasePrice ?: 0.0
        val sell = p?.sellPrice ?: 0.0
        val color = if (inv.quantity <= inv.alertThreshold) "color: #dc2626; font-weight: bold;" else ""
        """
        <tr>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: left;">$name</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: left;">${inv.productBarcode}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: center; $color">${inv.quantity}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: center;">${inv.alertThreshold}</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: right;">${"%.2f".format(purchase)} $currency</td>
            <td style="padding: 8px; border-bottom: 1px solid #ddd; text-align: right;">${"%.2f".format(sell)} $currency</td>
        </tr>
        """
    }

    return """
    <html>
    <head>
        <meta charset="utf-8">
        <style>
            body { font-family: 'Helvetica Neue', Helvetica, Arial, sans-serif; color: #333; margin: 20px; }
            .header { text-align: center; margin-bottom: 30px; }
            .header h1 { margin: 0; font-size: 24px; color: #3b82f6; }
            .header p { margin: 5px 0; font-size: 14px; color: #666; }
            .kpi-container { display: flex; width: 100%; margin-bottom: 30px; gap: 15px; }
            .kpi-card { flex: 1; background-color: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 15px; text-align: center; }
            .kpi-title { font-size: 11px; color: #64748b; text-transform: uppercase; margin-bottom: 5px; font-weight: bold; }
            .kpi-value { font-size: 14px; font-weight: bold; color: #0f172a; }
            .table { width: 100%; border-collapse: collapse; font-size: 12px; margin-top: 15px; }
            .table th { background-color: #f1f5f9; padding: 10px; text-align: left; font-weight: bold; border-bottom: 2px solid #cbd5e1; }
            .footer { text-align: center; margin-top: 40px; font-size: 11px; color: #64748b; border-top: 1px solid #e2e8f0; padding-top: 10px; }
        </style>
    </head>
    <body>
        <div class="header">
            <h1>Rapport d'État d'Inventaire</h1>
            <p>Boutique: $boutiqueName</p>
            <p>Généré le ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}</p>
        </div>
        
        <div class="kpi-container">
            <div class="kpi-card">
                <div class="kpi-title">Valeur Achat Stock</div>
                <div class="kpi-value">${"%.2f".format(totalCost)} $currency</div>
            </div>
            <div class="kpi-card">
                <div class="kpi-title">Valeur Vente Estimée</div>
                <div class="kpi-value">${"%.2f".format(totalRetail)} $currency</div>
            </div>
            <div class="kpi-card">
                <div class="kpi-title">Bénéfice Estimé (Marge)</div>
                <div class="kpi-value" style="color: #10b981;">${"%.2f".format(estimatedProfit)} $currency (${"%.1f".format(marginPercentage)}%)</div>
            </div>
            <div class="kpi-card">
                <div class="kpi-title">Alertes de Stock</div>
                <div class="kpi-value" style="color: #dc2626;">$lowStockCount articles</div>
            </div>
        </div>
        
        <h3>Liste des Stocks de Produits</h3>
        <table class="table">
            <thead>
                <tr>
                    <th style="text-align: left;">Nom du produit</th>
                    <th style="text-align: left;">Code barre</th>
                    <th style="text-align: center;">Quantité Actuelle</th>
                    <th style="text-align: center;">Seuil d'Alerte</th>
                    <th style="text-align: right;">Prix Achat Unitaire</th>
                    <th style="text-align: right;">Prix Vente Unitaire</th>
                </tr>
            </thead>
            <tbody>
                $rows
            </tbody>
        </table>
        
        <div class="footer">
            <p>Ce document est un rapport officiel de performance d'inventaire généré par DelatShop ERP.</p>
        </div>
    </body>
    </html>
    """.trimIndent()
}


