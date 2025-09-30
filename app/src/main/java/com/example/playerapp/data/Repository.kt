package com.example.playerapp.f2.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import com.example.playerapp.f2.utils.getIsoTimestamp
import com.example.playerapp.f2.data.DefaultAsset

//const val BASE_URL = "http://localhost:4000/api"
const val BASE_URL = "https://relieved-sparrow-fairly.ngrok-free.app/api"

object Repository {
    private val client = OkHttpClient()
    
    // Callback to track API call states
    var onApiCallStateChanged: ((Boolean) -> Unit)? = null
    
    private fun notifyApiCallStarted() {
        Handler(Looper.getMainLooper()).post {
            onApiCallStateChanged?.invoke(true)
        }
    }
    
    private fun notifyApiCallFinished() {
        Handler(Looper.getMainLooper()).post {
            onApiCallStateChanged?.invoke(false)
        }
    }

    fun registerScreen(
        machineId: String,
        screenId: String,
        resolution: String,
        os: String,
        appVersion: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        notifyApiCallStarted()
        val mediaType = "application/json".toMediaType()

        val body = """{
        "machineId":"$machineId",
        "screenId":"$screenId",
        "resolution":"$resolution",
        "os":"$os",
        "appVersion":"$appVersion"
    }""".trimIndent().toRequestBody(mediaType)

        val request = Request.Builder()
            .url("$BASE_URL/players/register")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                notifyApiCallFinished()
                Handler(Looper.getMainLooper()).post {
                    onResult(false, "Failed: ${e.message}")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                notifyApiCallFinished()
                response.use {
                    if (!response.isSuccessful) {
                        Handler(Looper.getMainLooper()).post {
                            onResult(false, "Server error: ${response.code}")
                        }
                        return
                    }
                    Handler(Looper.getMainLooper()).post {
                        onResult(true, null)
                    }
                }
            }
        })
    }

    fun fetchAssets(context: Context, screenId: String, onResult: (List<Asset>?, String?) -> Unit) {
        fetchAssetsWithRetry(context, screenId, 0, 3, onResult)
    }

    private fun fetchAssetsWithRetry(
        context: Context, 
        screenId: String, 
        attempt: Int, 
        maxRetries: Int, 
        onResult: (List<Asset>?, String?) -> Unit
    ) {
        notifyApiCallStarted()
        val url = "$BASE_URL/assets/$screenId"
        println("DEBUG: Repository.fetchAssets - URL: $url (attempt ${attempt + 1}/$maxRetries)")
        
        val request = Request.Builder()
            .url(url)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                notifyApiCallFinished()
                println("DEBUG: Repository.fetchAssets - Network failure: ${e.message}")
                
                // Try cached assets first
                val cached = loadAssetsFromFile(context)
                if (cached.isNotEmpty()) {
                    println("DEBUG: Repository.fetchAssets - Using cached assets: ${cached.size}")
                    Handler(Looper.getMainLooper()).post {
                        onResult(cached, null)
                    }
                    return
                }
                
                // If no cached assets and we have retries left, try again
                if (attempt < maxRetries - 1) {
                    println("DEBUG: Repository.fetchAssets - Retrying in ${(attempt + 1) * 2000}ms...")
                    Handler(Looper.getMainLooper()).postDelayed({
                        fetchAssetsWithRetry(context, screenId, attempt + 1, maxRetries, onResult)
                    }, (attempt + 1) * 2000L)
                } else {
                    println("DEBUG: Repository.fetchAssets - All attempts failed, no cached assets")
                    Handler(Looper.getMainLooper()).post {
                        onResult(null, "Failed to connect after $maxRetries attempts")
                    }
                }
            }

            override fun onResponse(call: Call, response: Response) {
                notifyApiCallFinished()
                println("DEBUG: Repository.fetchAssets - Response code: ${response.code}")
                response.use {
                    if (!response.isSuccessful) {
                        println("DEBUG: Repository.fetchAssets - Server error: ${response.code}")
                        
                        // Try cached assets on server error
                        val cached = loadAssetsFromFile(context)
                        if (cached.isNotEmpty()) {
                            println("DEBUG: Repository.fetchAssets - Using cached assets due to server error")
                            Handler(Looper.getMainLooper()).post {
                                onResult(cached, null)
                            }
                            return
                        }
                        
                        // If no cached assets and we have retries left, try again
                        if (attempt < maxRetries - 1) {
                            println("DEBUG: Repository.fetchAssets - Retrying due to server error...")
                            Handler(Looper.getMainLooper()).postDelayed({
                                fetchAssetsWithRetry(context, screenId, attempt + 1, maxRetries, onResult)
                            }, (attempt + 1) * 2000L)
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                onResult(null, "Server error: ${response.code}")
                            }
                        }
                        return
                    }

                    val body = response.body?.string()
                    println("DEBUG: Repository.fetchAssets - Response body length: ${body?.length}")
                    if (body.isNullOrBlank()) {
                        println("DEBUG: Repository.fetchAssets - Empty response body")
                        
                        // Try cached assets on empty response
                        val cached = loadAssetsFromFile(context)
                        if (cached.isNotEmpty()) {
                            println("DEBUG: Repository.fetchAssets - Using cached assets due to empty response")
                            Handler(Looper.getMainLooper()).post {
                                onResult(cached, null)
                            }
                            return
                        }
                        
                        Handler(Looper.getMainLooper()).post {
                            onResult(null, "Empty response")
                        }
                        return
                    }

                    try {
                        println("DEBUG: Repository.fetchAssets - Parsing JSON response")
                        val arr = JSONArray(body)
                        println("DEBUG: Repository.fetchAssets - JSON array length: ${arr.length()}")
                        val list = mutableListOf<Asset>()
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val url = obj.optString("asset_url", "")
                            val slotNum = if (obj.has("slot_number")) obj.optInt("slot_number", 0) else obj.optInt("slotNumber", 0)
                            if (url.isBlank()) continue

                            // Download to local storage with retry
                            val localFile = File(context.filesDir, "asset-${slotNum}")
                            if (!localFile.exists()) {
                                downloadAssetWithRetry(url, localFile, 3)
                            }

                            val finalUrl = if (localFile.exists()) localFile.absolutePath else url
                            // Preserve original remote URL for live preview while using local path for playback
                            list.add(Asset(finalUrl, slotNum, originalUrl = url))
                        }

                        saveAssetsToFile(context, list)
                        Handler(Looper.getMainLooper()).post {
                            if (list.isNotEmpty()) {
                                println("DEBUG: Repository.fetchAssets - Successfully parsed ${list.size} assets")
                                onResult(list, null)
                            } else {
                                println("DEBUG: Repository.fetchAssets - No valid assets found")
                                onResult(null, "No valid assets")
                            }
                        }
                    } catch (e: Exception) {
                        println("DEBUG: Repository.fetchAssets - Parse error: ${e.message}")
                        
                        // Try cached assets on parse error
                        val cached = loadAssetsFromFile(context)
                        if (cached.isNotEmpty()) {
                            println("DEBUG: Repository.fetchAssets - Using cached assets due to parse error")
                            Handler(Looper.getMainLooper()).post {
                                onResult(cached, null)
                            }
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                onResult(null, "Parse error: ${e.message}")
                            }
                        }
                    }
                }
            }
        })
    }

    private fun downloadAssetWithRetry(url: String, localFile: File, maxRetries: Int) {
        var attempt = 0
        while (attempt < maxRetries) {
            try {
                attempt++
                println("DEBUG: Repository.downloadAsset - Downloading $url (attempt $attempt/$maxRetries)")
                
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("HTTP ${resp.code}")
                    }
                    val sink = localFile.outputStream()
                    resp.body?.byteStream()?.copyTo(sink)
                    sink.flush()
                    sink.close()
                }
                
                println("DEBUG: Repository.downloadAsset - Successfully downloaded to ${localFile.absolutePath}")
                return
            } catch (ex: Exception) {
                println("DEBUG: Repository.downloadAsset - Download attempt $attempt failed: ${ex.message}")
                if (attempt < maxRetries) {
                    Thread.sleep((attempt * 1000).toLong())
                }
            }
        }
        println("DEBUG: Repository.downloadAsset - All download attempts failed for $url")
    }

    fun saveAssetsToFile(context: Context, assets: List<Asset>) {
        val file = File(context.filesDir, "assets.json")
        val json = JSONArray()
        for (asset in assets) {
            val obj = JSONObject()
            obj.put("assetUrl", asset.assetUrl)
            obj.put("slot_number", asset.slotNumber)
            if (asset.originalUrl != null) {
                obj.put("originalUrl", asset.originalUrl)
            }
            json.put(obj)
        }
        file.writeText(json.toString())
    }

    fun loadAssetsFromFile(context: Context): List<Asset> {
        val file = File(context.filesDir, "assets.json")
        if (!file.exists()) return emptyList()
        val text = file.readText()
        val arr = JSONArray(text)
        val list = mutableListOf<Asset>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val url = obj.optString("assetUrl", "")
            val slotNum = obj.optInt("slot_number", 0)
            val original = if (obj.has("originalUrl")) obj.optString("originalUrl", null) else null
            if (url.isNotBlank()) list.add(Asset(url, slotNum, originalUrl = original))
        }
        return list
    }

    fun trackPlay(screenId: String, url: String) {
        notifyApiCallStarted()
        val mediaType = "application/json".toMediaType()
        val body = """{
            "screen_id":"$screenId",
            "asset_url":"$url",
            "played_at":"${getIsoTimestamp()}"
        }""".toRequestBody(mediaType)

        val request = Request.Builder()
            .url("$BASE_URL/track-play")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                notifyApiCallFinished()
            }
            override fun onResponse(call: Call, response: Response) { 
                notifyApiCallFinished()
                response.close() 
            }
        })
    }

    fun updatePlayerStatus(machineId: String, onResult: (Boolean, String?) -> Unit) {
        notifyApiCallStarted()
        val mediaType = "application/json".toMediaType()
        val body = """{
            "machineId":"$machineId"
        }""".toRequestBody(mediaType)

        val request = Request.Builder()
            .url("$BASE_URL/players/update-status")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                notifyApiCallFinished()
                Handler(Looper.getMainLooper()).post {
                    onResult(false, "Failed: ${e.message}")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                notifyApiCallFinished()
                response.use {
                    if (!response.isSuccessful) {
                        Handler(Looper.getMainLooper()).post {
                            onResult(false, "Server error: ${response.code}")
                        }
                        return
                    }
                    Handler(Looper.getMainLooper()).post {
                        onResult(true, null)
                    }
                }
            }
        })
    }

    fun getDefaultAsset(context: Context, onResult: (DefaultAsset?, String?) -> Unit) {
        getDefaultAssetWithRetry(context, 0, 3, onResult)
    }

    fun checkDefaultAssetUpdate(context: Context, lastUpdate: String?, onResult: (DefaultAsset?, Boolean, String?) -> Unit) {
        checkDefaultAssetUpdateWithRetry(context, lastUpdate, 0, 3, onResult)
    }

    private fun getDefaultAssetWithRetry(
        context: Context, 
        attempt: Int, 
        maxRetries: Int, 
        onResult: (DefaultAsset?, String?) -> Unit
    ) {
        notifyApiCallStarted()
        val request = Request.Builder()
            .url("$BASE_URL/default-asset")
            .build()

        println("DEBUG: Repository.getDefaultAsset - Attempt ${attempt + 1}/$maxRetries")

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                notifyApiCallFinished()
                println("DEBUG: Repository.getDefaultAsset - Network failure: ${e.message}")
                
                // Check if we have a cached default asset
                val localFile = File(context.filesDir, "default-asset")
                if (localFile.exists()) {
                    println("DEBUG: Repository.getDefaultAsset - Using cached default asset")
                    // Try to create a default asset from cached file
                    val cachedAsset = DefaultAsset(
                        id = -1,
                        assetUrl = localFile.absolutePath,
                        assetName = "Cached Default Asset",
                        assetType = "image",
                        duration = 10,
                        isActive = true
                    )
                    Handler(Looper.getMainLooper()).post {
                        onResult(cachedAsset, null)
                    }
                    return
                }
                
                // If no cached asset and we have retries left, try again
                if (attempt < maxRetries - 1) {
                    println("DEBUG: Repository.getDefaultAsset - Retrying in ${(attempt + 1) * 2000}ms...")
                    Handler(Looper.getMainLooper()).postDelayed({
                        getDefaultAssetWithRetry(context, attempt + 1, maxRetries, onResult)
                    }, (attempt + 1) * 2000L)
                } else {
                    Handler(Looper.getMainLooper()).post {
                        onResult(null, "Failed: ${e.message}")
                    }
                }
            }

            override fun onResponse(call: Call, response: Response) {
                notifyApiCallFinished()
                response.use {
                    if (!response.isSuccessful) {
                        println("DEBUG: Repository.getDefaultAsset - Server error: ${response.code}")
                        
                        // Check if we have a cached default asset
                        val localFile = File(context.filesDir, "default-asset")
                        if (localFile.exists()) {
                            println("DEBUG: Repository.getDefaultAsset - Using cached default asset due to server error")
                            val cachedAsset = DefaultAsset(
                                id = -1,
                                assetUrl = localFile.absolutePath,
                                assetName = "Cached Default Asset",
                                assetType = "image",
                                duration = 10,
                                isActive = true
                            )
                            Handler(Looper.getMainLooper()).post {
                                onResult(cachedAsset, null)
                            }
                            return
                        }
                        
                        Handler(Looper.getMainLooper()).post {
                            onResult(null, "Server error: ${response.code}")
                        }
                        return
                    }

                    val body = response.body?.string()
                    if (body.isNullOrBlank()) {
                        println("DEBUG: Repository.getDefaultAsset - Empty response body")
                        
                        // Check if we have a cached default asset
                        val localFile = File(context.filesDir, "default-asset")
                        if (localFile.exists()) {
                            println("DEBUG: Repository.getDefaultAsset - Using cached default asset due to empty response")
                            val cachedAsset = DefaultAsset(
                                id = -1,
                                assetUrl = localFile.absolutePath,
                                assetName = "Cached Default Asset",
                                assetType = "image",
                                duration = 10,
                                isActive = true
                            )
                            Handler(Looper.getMainLooper()).post {
                                onResult(cachedAsset, null)
                            }
                            return
                        }
                        
                        Handler(Looper.getMainLooper()).post {
                            onResult(null, "Empty response")
                        }
                        return
                    }

                    try {
                        val json = JSONObject(body)
                        if (json.getBoolean("success")) {
                            val assetObj = json.getJSONObject("defaultAsset")
                            val asset = DefaultAsset(
                                id = assetObj.getInt("id"),
                                assetUrl = assetObj.getString("assetUrl"),
                                assetName = assetObj.optString("assetName", null),
                                assetType = assetObj.getString("assetType"),
                                duration = assetObj.getInt("duration"),
                                isActive = assetObj.getBoolean("isActive")
                            )
                            
                            // Download default asset with retry
                            val localFile = File(context.filesDir, "default-asset")
                            if (!localFile.exists()) {
                                downloadAssetWithRetry(asset.assetUrl, localFile, 3)
                            }
                            
                            Handler(Looper.getMainLooper()).post {
                                onResult(asset, null)
                            }
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                onResult(null, "No default asset found")
                            }
                        }
                    } catch (e: Exception) {
                        println("DEBUG: Repository.getDefaultAsset - Parse error: ${e.message}")
                        
                        // Check if we have a cached default asset
                        val localFile = File(context.filesDir, "default-asset")
                        if (localFile.exists()) {
                            println("DEBUG: Repository.getDefaultAsset - Using cached default asset due to parse error")
                            val cachedAsset = DefaultAsset(
                                id = -1,
                                assetUrl = localFile.absolutePath,
                                assetName = "Cached Default Asset",
                                assetType = "image",
                                duration = 10,
                                isActive = true
                            )
                            Handler(Looper.getMainLooper()).post {
                                onResult(cachedAsset, null)
                            }
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                onResult(null, "Parse error: ${e.message}")
                            }
                        }
                    }
                }
            }
        })
    }

    private fun checkDefaultAssetUpdateWithRetry(
        context: Context,
        lastUpdate: String?,
        attempt: Int,
        maxRetries: Int,
        onResult: (DefaultAsset?, Boolean, String?) -> Unit
    ) {
        notifyApiCallStarted()
        val url = if (lastUpdate != null) {
            "$BASE_URL/default-asset/check-update?lastUpdate=${java.net.URLEncoder.encode(lastUpdate, "UTF-8")}"
        } else {
            "$BASE_URL/default-asset/check-update"
        }
        
        val request = Request.Builder()
            .url(url)
            .build()

        println("DEBUG: Repository.checkDefaultAssetUpdate - URL: $url (attempt ${attempt + 1}/$maxRetries)")

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                notifyApiCallFinished()
                println("DEBUG: Repository.checkDefaultAssetUpdate - Network failure: ${e.message}")
                
                // Check if we have a cached default asset
                val localFile = File(context.filesDir, "default-asset")
                if (localFile.exists()) {
                    println("DEBUG: Repository.checkDefaultAssetUpdate - Using cached default asset")
                    val cachedAsset = DefaultAsset(
                        id = -1,
                        assetUrl = localFile.absolutePath,
                        assetName = "Cached Default Asset",
                        assetType = "image",
                        duration = 10,
                        isActive = true
                    )
                    Handler(Looper.getMainLooper()).post {
                        onResult(cachedAsset, false, null)
                    }
                    return
                }
                
                // If no cached asset and we have retries left, try again
                if (attempt < maxRetries - 1) {
                    println("DEBUG: Repository.checkDefaultAssetUpdate - Retrying in ${(attempt + 1) * 2000}ms...")
                    Handler(Looper.getMainLooper()).postDelayed({
                        checkDefaultAssetUpdateWithRetry(context, lastUpdate, attempt + 1, maxRetries, onResult)
                    }, (attempt + 1) * 2000L)
                } else {
                    Handler(Looper.getMainLooper()).post {
                        onResult(null, false, "Failed: ${e.message}")
                    }
                }
            }

            override fun onResponse(call: Call, response: Response) {
                notifyApiCallFinished()
                response.use {
                    if (!response.isSuccessful) {
                        println("DEBUG: Repository.checkDefaultAssetUpdate - Server error: ${response.code}")
                        
                        // Check if we have a cached default asset
                        val localFile = File(context.filesDir, "default-asset")
                        if (localFile.exists()) {
                            println("DEBUG: Repository.checkDefaultAssetUpdate - Using cached default asset due to server error")
                            val cachedAsset = DefaultAsset(
                                id = -1,
                                assetUrl = localFile.absolutePath,
                                assetName = "Cached Default Asset",
                                assetType = "image",
                                duration = 10,
                                isActive = true
                            )
                            Handler(Looper.getMainLooper()).post {
                                onResult(cachedAsset, false, null)
                            }
                            return
                        }
                        
                        Handler(Looper.getMainLooper()).post {
                            onResult(null, false, "Server error: ${response.code}")
                        }
                        return
                    }

                    val body = response.body?.string()
                    if (body.isNullOrBlank()) {
                        println("DEBUG: Repository.checkDefaultAssetUpdate - Empty response body")
                        
                        // Check if we have a cached default asset
                        val localFile = File(context.filesDir, "default-asset")
                        if (localFile.exists()) {
                            println("DEBUG: Repository.checkDefaultAssetUpdate - Using cached default asset due to empty response")
                            val cachedAsset = DefaultAsset(
                                id = -1,
                                assetUrl = localFile.absolutePath,
                                assetName = "Cached Default Asset",
                                assetType = "image",
                                duration = 10,
                                isActive = true
                            )
                            Handler(Looper.getMainLooper()).post {
                                onResult(cachedAsset, false, null)
                            }
                            return
                        }
                        
                        Handler(Looper.getMainLooper()).post {
                            onResult(null, false, "Empty response")
                        }
                        return
                    }

                    try {
                        val json = JSONObject(body)
                        if (json.getBoolean("success")) {
                            val hasUpdate = json.getBoolean("hasUpdate")
                            
                            if (hasUpdate && json.has("defaultAsset")) {
                                val assetObj = json.getJSONObject("defaultAsset")
                                val asset = DefaultAsset(
                                    id = assetObj.getInt("id"),
                                    assetUrl = assetObj.getString("assetUrl"),
                                    assetName = assetObj.optString("assetName", null),
                                    assetType = assetObj.getString("assetType"),
                                    duration = assetObj.getInt("duration"),
                                    isActive = assetObj.getBoolean("isActive")
                                )
                                
                                // Download updated default asset
                                val localFile = File(context.filesDir, "default-asset")
                                downloadAssetWithRetry(asset.assetUrl, localFile, 3)
                                
                                Handler(Looper.getMainLooper()).post {
                                    onResult(asset, true, null)
                                }
                            } else {
                                // No update available, use cached asset
                                val localFile = File(context.filesDir, "default-asset")
                                if (localFile.exists()) {
                                    val cachedAsset = DefaultAsset(
                                        id = -1,
                                        assetUrl = localFile.absolutePath,
                                        assetName = "Cached Default Asset",
                                        assetType = "image",
                                        duration = 10,
                                        isActive = true
                                    )
                                    Handler(Looper.getMainLooper()).post {
                                        onResult(cachedAsset, false, null)
                                    }
                                } else {
                                    Handler(Looper.getMainLooper()).post {
                                        onResult(null, false, "No default asset available")
                                    }
                                }
                            }
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                onResult(null, false, "No default asset found")
                            }
                        }
                    } catch (e: Exception) {
                        println("DEBUG: Repository.checkDefaultAssetUpdate - Parse error: ${e.message}")
                        
                        // Check if we have a cached default asset
                        val localFile = File(context.filesDir, "default-asset")
                        if (localFile.exists()) {
                            println("DEBUG: Repository.checkDefaultAssetUpdate - Using cached default asset due to parse error")
                            val cachedAsset = DefaultAsset(
                                id = -1,
                                assetUrl = localFile.absolutePath,
                                assetName = "Cached Default Asset",
                                assetType = "image",
                                duration = 10,
                                isActive = true
                            )
                            Handler(Looper.getMainLooper()).post {
                                onResult(cachedAsset, false, null)
                            }
                        } else {
                            Handler(Looper.getMainLooper()).post {
                                onResult(null, false, "Parse error: ${e.message}")
                            }
                        }
                    }
                }
            }
        })
    }
}
