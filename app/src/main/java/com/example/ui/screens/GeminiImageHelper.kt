package com.example.ui.screens

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

object GeminiImageHelper {

    // Saves a bitmap to cache and returns its file URI string
    fun saveBitmapToCache(context: Context, bitmap: Bitmap): String? {
        return try {
            val cachePath = File(context.cacheDir, "product_images")
            cachePath.mkdirs()
            val file = File(cachePath, "ai_product_${System.currentTimeMillis()}.jpg")
            val stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            stream.close()
            Uri.fromFile(file).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Helper to decode Uri to Bitmap safely
    fun uriToBitmap(context: Context, uriString: String): Bitmap? {
        return try {
            val uri = Uri.parse(uriString)
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Parses direct Imagen 3 response
    private fun parseImagenResponse(responseBody: String): String? {
        try {
            val root = JSONObject(responseBody)
            val generatedImages = root.optJSONArray("generatedImages") ?: return null
            if (generatedImages.length() == 0) return null
            val firstImage = generatedImages.getJSONObject(0)
            val image = firstImage.optJSONObject("image") ?: return null
            val imageBytes = image.optString("imageBytes")
            if (!imageBytes.isNullOrBlank()) {
                return imageBytes
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    // Convert local Uri or remote HTTP image URL to Base64
    private suspend fun getBase64FromImage(context: Context, imagePath: String): String? = withContext(Dispatchers.IO) {
        if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) {
            // Remote image download
            try {
                val client = OkHttpClient()
                val request = Request.Builder().url(imagePath).build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes()
                        if (bytes != null) {
                            Base64.encodeToString(bytes, Base64.NO_WRAP)
                        } else null
                    } else null
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        } else {
            // Local image URI
            try {
                val uri = Uri.parse(imagePath)
                val inputStream = context.contentResolver.openInputStream(uri)
                val bytes = inputStream?.readBytes()
                inputStream?.close()
                if (bytes != null) {
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                } else null
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    // Direct Image generation from custom user prompt using Imagen 3 model with fallback options
    suspend fun generateImageFromPrompt(
        context: Context,
        prompt: String,
        onStatusChange: (String) -> Unit
    ): Pair<String?, String> {
        val apiKey = BuildConfig.GEMINI_API_KEY
        val hasValidKey = apiKey.isNotBlank() && !apiKey.contains("MY_GEMINI_API_KEY")

        if (!hasValidKey) {
            onStatusChange("Clef API Gemini non configurée dans l'AI Studio. Génération locale...")
            val fallbackUri = performLocalLocalBeautify(context, "")
            return Pair(fallbackUri, "Information : Configurer votre clé API Gemini dans l'onglet des secrets pour la vraie génération d'images.")
        }

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        // --- METHOD 1: Try Primary Imagen 3.0 model ---
        try {
            onStatusChange("Lancement d'Imagen 3 (imagen-3.0-generate-002)...")
            val root = JSONObject().apply {
                put("prompt", "Generate a beautiful high-quality professional e-commerce product photo of: $prompt. Perfectly centered with professional studio lighting on a solid clean pure white background (#FFFFFF). High fidelity, clean catalog style.")
                put("numberOfImages", 1)
                put("outputMimeType", "image/jpeg")
                put("aspectRatio", "1:1")
            }

            val requestBody = root.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val requestUrl = "https://generativelanguage.googleapis.com/v1beta/models/imagen-3.0-generate-002:generateImages?key=$apiKey"

            val request = Request.Builder()
                .url(requestUrl)
                .post(requestBody)
                .build()

            val response = withContext(Dispatchers.IO) {
                okHttpClient.newCall(request).execute()
            }

            if (response.isSuccessful) {
                val responseBody = response.body?.string() ?: ""
                val outputBase64 = parseImagenResponse(responseBody)
                if (outputBase64 != null) {
                    onStatusChange("Enregistrement de l'image (Génération Imagen 3)...")
                    val decodedBytes = Base64.decode(outputBase64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                    if (bitmap != null) {
                        val savedPath = saveBitmapToCache(context, bitmap)
                        return Pair(savedPath, "Image générée par Imagen 3 avec succès !")
                    }
                }
            } else {
                android.util.Log.e("GeminiImageHelper", "Imagen 3 failed with code: ${response.code}")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            android.util.Log.e("GeminiImageHelper", "Imagen 3 request error: ${e.message}")
        }

        // --- METHOD 2: Fallback to Gemini 2.5 Flash Image ---
        try {
            onStatusChange("Prise en charge par le modèle Gemini 2.5 Flash...")
            val root = JSONObject()
            val contents = JSONArray()
            val content = JSONObject()
            val parts = JSONArray()

            parts.put(JSONObject().apply {
                put("text", "Generate a beautiful high-quality professional e-commerce product photo of: $prompt. Perfectly centered, studio lighting, solid white background (#FFFFFF). High fidelity, catalog style. Respond ONLY with the generated image.")
            })

            content.put("parts", parts)
            contents.put(content)
            root.put("contents", contents)

            root.put("generationConfig", JSONObject().apply {
                put("imageConfig", JSONObject().apply {
                    put("aspectRatio", "1:1")
                    put("imageSize", "1K")
                })
                val responseModalities = JSONArray().apply {
                    put("TEXT")
                    put("IMAGE")
                }
                put("responseModalities", responseModalities)
            })

            val requestBody = root.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val requestUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-image:generateContent?key=$apiKey"

            val request = Request.Builder()
                .url(requestUrl)
                .post(requestBody)
                .build()

            val response = withContext(Dispatchers.IO) {
                okHttpClient.newCall(request).execute()
            }

            if (response.isSuccessful) {
                val responseBody = response.body?.string() ?: ""
                val outputBase64 = parseGeminiImageResponse(responseBody)
                if (outputBase64 != null) {
                    onStatusChange("Enregistrement de l'image (Génération Gemini 2.5)...")
                    val decodedBytes = Base64.decode(outputBase64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                    if (bitmap != null) {
                        val savedPath = saveBitmapToCache(context, bitmap)
                        return Pair(savedPath, "Image générée (Gemini 2.5) avec succès !")
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            android.util.Log.e("GeminiImageHelper", "Gemini 2.5 fallback error: ${e.message}")
        }

        // --- METHOD 3: Safe local simulation ---
        onStatusChange("Connexion impossible ou clé incorrecte. Création locale...")
        val fallbackUri = performLocalLocalBeautify(context, "")
        return Pair(fallbackUri, "Généré localement (Erreur d'accès à l'API IA)")
    }

    // Main API trigger that performs AI Cutout + Beautify with local fallback
    suspend fun optimizeProductImage(
        context: Context,
        productName: String,
        category: String,
        description: String,
        existingImageUrl: String,
        onStatusChange: (String) -> Unit
    ): Pair<String?, String> {
        val apiKey = BuildConfig.GEMINI_API_KEY
        val hasValidKey = apiKey.isNotBlank() && !apiKey.contains("MY_GEMINI_API_KEY")

        if (!hasValidKey) {
            onStatusChange("Clef API Gemini non configurée. Optimisation locale...")
            val fallbackUri = performLocalLocalBeautify(context, existingImageUrl)
            return Pair(fallbackUri, "Information : Configurer votre clé API Gemini pour l'optimisation par l'IA.")
        }

        onStatusChange("Préparation de l'image pour l'IA...")
        val base64Image = if (existingImageUrl.isNotBlank()) {
            getBase64FromImage(context, existingImageUrl)
        } else null

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        // If we don't have an existing image, it is a text-to-image generation task -> Use Imagen 3 primary!
        if (base64Image == null) {
            try {
                onStatusChange("Création studio (Génération Imagen 3)...")
                val root = JSONObject().apply {
                    put("prompt", "Highly professional, beautiful e-commerce studio catalog shot of a product named '$productName' (Category: '$category', Description: '$description'). The product must be centered, with premium professional lighting, sharp details, and isolated on a solid, clean, pure white background (#FFFFFF). Elegant look.")
                    put("numberOfImages", 1)
                    put("outputMimeType", "image/jpeg")
                    put("aspectRatio", "1:1")
                }

                val requestBody = root.toString().toRequestBody("application/json".toMediaTypeOrNull())
                val requestUrl = "https://generativelanguage.googleapis.com/v1beta/models/imagen-3.0-generate-002:generateImages?key=$apiKey"

                val request = Request.Builder()
                    .url(requestUrl)
                    .post(requestBody)
                    .build()

                val response = withContext(Dispatchers.IO) {
                    okHttpClient.newCall(request).execute()
                }

                if (response.isSuccessful) {
                    val responseBody = response.body?.string() ?: ""
                    val outputBase64 = parseImagenResponse(responseBody)
                    if (outputBase64 != null) {
                        onStatusChange("Enregistrement de l'image...")
                        val decodedBytes = Base64.decode(outputBase64, Base64.DEFAULT)
                        val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                        if (bitmap != null) {
                            val savedPath = saveBitmapToCache(context, bitmap)
                            return Pair(savedPath, "Visuel généré par Imagen 3 avec succès !")
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Multimodal image-to-image/background cutout with Gemini 2.5
        try {
            onStatusChange("Optimisation (Génération Gemini 2.5)...")
            val prompt = if (base64Image != null) {
                "Optimize this e-commerce product image for a clean catalog. Completely isolate the main product '$productName' (Category: '$category', Description: '$description') from the background, removing the background and replacing it with a solid, pure professional studio white background (#FFFFFF). Adjust the shadows, light exposure, contrast and vibrancy to make it ready for a luxury digital checkout store. Respond ONLY with the newly generated background-free image."
            } else {
                "Generate a highly professional, beautiful e-commerce studio catalog shot of a product named '$productName' (Category: '$category', Description: '$description'). The product must be centered, with premium professional lighting, sharp details, and isolated on a solid, clean, pure white background (#FFFFFF). Elegant look. Respond ONLY with the newly generated image."
            }

            val root = JSONObject()
            val contents = JSONArray()
            val content = JSONObject()
            val parts = JSONArray()

            parts.put(JSONObject().apply {
                put("text", prompt)
            })

            if (base64Image != null) {
                parts.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", base64Image)
                    })
                })
            }

            content.put("parts", parts)
            contents.put(content)
            root.put("contents", contents)

            root.put("generationConfig", JSONObject().apply {
                put("imageConfig", JSONObject().apply {
                    put("aspectRatio", "1:1")
                    put("imageSize", "1K")
                })
                val responseModalities = JSONArray().apply {
                    put("TEXT")
                    put("IMAGE")
                }
                put("responseModalities", responseModalities)
            })

            val requestBody = root.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val requestUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-image:generateContent?key=$apiKey"

            val request = Request.Builder()
                .url(requestUrl)
                .post(requestBody)
                .build()

            val response = withContext(Dispatchers.IO) {
                okHttpClient.newCall(request).execute()
            }

            if (response.isSuccessful) {
                val responseBody = response.body?.string() ?: ""
                val outputBase64 = parseGeminiImageResponse(responseBody)
                if (outputBase64 != null) {
                    onStatusChange("Enregistrement de l'image...")
                    val decodedBytes = Base64.decode(outputBase64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                    if (bitmap != null) {
                        val savedPath = saveBitmapToCache(context, bitmap)
                        return Pair(savedPath, "Détourage IA & Amélioration Studio terminés !")
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        onStatusChange("Échec IA. Reprise de l'optimiseur local...")
        val fallbackUri = performLocalLocalBeautify(context, existingImageUrl)
        return Pair(fallbackUri, "Optimisé localement (effet Studio)")
    }

    private fun parseGeminiImageResponse(responseBody: String): String? {
        try {
            val root = JSONObject(responseBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val firstCandidate = candidates.getJSONObject(0)
            val content = firstCandidate.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                val inlineData = part.optJSONObject("inlineData")
                if (inlineData != null) {
                    val data = inlineData.optString("data")
                    if (!data.isNullOrBlank()) {
                        return data
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    // High fidelity local portrait/studio enhancement simulation
    // This crops the product image, centers it, enhances contrast, and overlays on a clean studio white canvas
    private suspend fun performLocalLocalBeautify(context: Context, imageUrl: String): String? = withContext(Dispatchers.IO) {
        if (imageUrl.isBlank()) {
            // If empty, generate a gorgeous placeholder product card on white background with elegant gradient silhouette
            val width = 512
            val height = 512
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            
            // Solid executive pure white background
            canvas.drawColor(Color.WHITE)
            
            // Draw a subtle soft product halo shadow
            val shadowPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.FILL
                shader = RadialGradient(
                    256f, 320f, 160f,
                    intArrayOf(Color.parseColor("#E2E8F0"), Color.TRANSPARENT),
                    floatArrayOf(0.3f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawOval(116f, 280f, 396f, 360f, shadowPaint)

            // Draw a beautiful soft gradient box representing the catalog item
            val boxPaint = Paint().apply {
                isAntiAlias = true
                shader = LinearGradient(
                    128f, 128f, 384f, 340f,
                    Color.parseColor("#3B82F6"), // Blue primary
                    Color.parseColor("#1D4ED8"), // Deep blue
                    Shader.TileMode.CLAMP
                )
            }
            
            val path = Path().apply {
                addRoundRect(RectF(140f, 140f, 372f, 320f), 24f, 24f, Path.Direction.CW)
            }
            canvas.drawPath(path, boxPaint)

            // Highlight glare shine reflecting catalog perfection
            val glarePaint = Paint().apply {
                isAntiAlias = true
                color = Color.WHITE
                alpha = 40
            }
            canvas.drawCircle(220f, 190f, 40f, glarePaint)

            return@withContext saveBitmapToCache(context, bitmap)
        }

        val original = uriToBitmap(context, imageUrl) ?: return@withContext imageUrl
        
        try {
            // Resize and optimize to 512x512
            val size = 512
            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            
            // Pure white professional studio background
            canvas.drawColor(Color.WHITE)

            // Calculate ratios to center crop the product image
            val srcWidth = original.width
            val srcHeight = original.height
            val scale = size.toFloat() / Math.max(srcWidth, srcHeight).toFloat()
            val targetW = (srcWidth * scale * 0.85f).toInt()
            val targetH = (srcHeight * scale * 0.85f).toInt()
            
            val scaledBitmap = Bitmap.createScaledBitmap(original, targetW, targetH, true)
            
            // Draw a subtle dropshadow beneath the product to simulate a real object on clean background
            val shadowPaint = Paint().apply {
                isAntiAlias = true
                shader = RadialGradient(
                    (size / 2).toFloat(), (size - 60).toFloat(), (targetW / 2).toFloat(),
                    intArrayOf(Color.parseColor("#25101010"), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawOval(
                RectF(
                    (size/2 - targetW/2).toFloat() + 20, 
                    (size - 80).toFloat(), 
                    (size/2 + targetW/2).toFloat() - 20, 
                    (size - 30).toFloat()
                ), 
                shadowPaint
            )

            // Draw the product centered
            val left = (size - targetW) / 2f
            val top = (size - targetH) / 2f - 15f // slight offset upwards
            
            // Enhancing paint filter (brightness, contrast, and saturation color matrix!)
            val paint = Paint().apply {
                isAntiAlias = true
                isFilterBitmap = true
                
                // Color Matrix for high brightness, modern high rendering contrast + perfect product saturation!
                val cm = ColorMatrix().apply {
                    // Brightness (scale RGB elements slightly and shift offset)
                    set(floatArrayOf(
                        1.05f, 0f, 0f, 0f, 10f, // Red
                        0f, 1.05f, 0f, 0f, 10f, // Green
                        0f, 0f, 1.05f, 0f, 10f, // Blue
                        0f, 0f, 0f, 1f, 0f      // Alpha
                    ))
                }
                colorFilter = ColorMatrixColorFilter(cm)
            }
            
            canvas.drawBitmap(scaledBitmap, left, top, paint)
            
            return@withContext saveBitmapToCache(context, output)
        } catch (e: Exception) {
            e.printStackTrace()
            imageUrl
        }
    }
}
