package com.example.playerapp.f2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.playerapp.f2.data.Asset
import com.example.playerapp.f2.data.Repository
import com.example.playerapp.f2.data.DefaultAsset
import com.example.playerapp.f2.data.SocketManager
import com.example.playerapp.f2.utils.isOnline
import kotlinx.coroutines.delay
import java.util.*
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun PlayerScreen(screenId: String) {
    val context = LocalContext.current
    var online by remember { mutableStateOf(isOnline(context)) }
    var assets by remember { mutableStateOf<List<Asset>>(emptyList()) }
    var defaultAsset by remember { mutableStateOf<DefaultAsset?>(null) }
    var currentAsset by remember { mutableStateOf<Asset?>(null) }
    var index by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    
    // BMI Modal state
    var showBMIModal by remember { mutableStateOf(false) }
    var bmiData by remember { mutableStateOf<Map<String, Any>?>(null) }
    
    val socketManager = remember { SocketManager() }
    val coroutineScope = rememberCoroutineScope()

    // -------------------------------
    // Setup default asset (load from local or download if needed)
    fun setupDefaultAsset() {
        // First try to load from local storage
        val localFile = File(context.filesDir, "default-asset")
        if (localFile.exists()) {
            println("DEBUG: Found cached default asset, loading from local storage")
            val cachedAsset = DefaultAsset(
                id = -1,
                assetUrl = localFile.absolutePath,
                assetName = "Cached Default Asset",
                assetType = "image",
                duration = 10,
                isActive = true
            )
            defaultAsset = cachedAsset
            loading = false
            return
        }

        // If no local asset and online, try to fetch from server
        if (online) {
            println("DEBUG: No local default asset found, fetching from server...")
            Repository.getDefaultAsset(context) { default, err ->
                println("DEBUG: Default asset callback received - asset: $default, error: $err")
                if (default != null) {
                    defaultAsset = default
                    println("DEBUG: Default asset loaded: ${default.assetUrl}")
                } else {
                    println("DEBUG: No default asset loaded, error: $err")
                }
                loading = false
            }
        } else {
            println("DEBUG: Offline and no local default asset available")
            loading = false
        }
    }

    // -------------------------------
    // Check for default asset updates
    fun checkDefaultAssetUpdate() {
        if (!online) return
        
        val localFile = File(context.filesDir, "default-asset")
        val lastUpdate = if (localFile.exists()) {
            // Get file modification time as last update
            java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.getDefault())
                .format(java.util.Date(localFile.lastModified()))
        } else {
            null
        }
        
        Repository.checkDefaultAssetUpdate(context, lastUpdate) { asset, hasUpdate, err ->
            if (asset != null) {
                if (hasUpdate) {
                    println("DEBUG: Default asset updated successfully")
                } else {
                    println("DEBUG: Default asset is up to date")
                }
                defaultAsset = asset
            } else {
                println("DEBUG: Default asset update check failed: $err")
            }
        }
    }
    



    // Debug logging
    LaunchedEffect(Unit) {
        println("DEBUG: PlayerScreen initialized with screenId: $screenId")
        println("DEBUG: Online status: $online")
    }

    // Load assets and default asset on startup
    LaunchedEffect(Unit) {
        loading = true
        error = null
        println("DEBUG: Starting asset fetch for screenId: $screenId, online: $online")
        
        // Connect to Socket.IO
        socketManager.connect()
        socketManager.joinPlayer(screenId, screenId)
        // Emit initial online status for live preview
        socketManager.emitPlayerStatus(screenId, screenId, "online")
        
        // Set up BMI data listener
        socketManager.onBMIDataReceived { data ->
            println("DEBUG: BMI data received: $data")
            bmiData = data
            showBMIModal = true
        }
        
        // Set up payment success listener
        socketManager.onPaymentSuccess { data ->
            println("DEBUG: Payment success received: $data")
            bmiData = data
            showBMIModal = true
        }
        
        // Set up progress start listener
        socketManager.onProgressStart { data ->
            println("DEBUG: Progress start received: $data")
            bmiData = data
            showBMIModal = true
        }
        
        // Set up fortune ready listener
        socketManager.onFortuneReady { data ->
            println("DEBUG: Fortune ready received: $data")
            bmiData = data
            showBMIModal = true
        }
        
        // Fetch regular assets
        Repository.fetchAssets(context, screenId) { list, err ->
            println("DEBUG: Assets callback received - list size: ${list?.size}, error: $err")
            if (!list.isNullOrEmpty()) {
                assets = list
                error = null
                println("DEBUG: Assets loaded successfully: ${list.size} assets")
                list.forEachIndexed { index, asset ->
                    println("DEBUG: Asset $index: ${asset.assetUrl} (slot: ${asset.slotNumber})")
                }
            } else {
                assets = emptyList()
                error = err ?: "No content assigned"
                println("DEBUG: No assets loaded, error: $error")
            }
        }
        
        // Setup default asset (load from local or download if needed)
        setupDefaultAsset()
    }

    // Enhanced asset playback with duration and default asset support
    LaunchedEffect(assets, defaultAsset) {
        if (assets.isNotEmpty() || defaultAsset != null) {
            println("DEBUG: Starting enhanced asset playback")
            var assetIndex = 0
            var loopCount = 0
            
            while (true) {
                val allAssets = assets.toMutableList()
                
                // Add default asset after every 8 regular assets
                val currentDefaultAsset = defaultAsset
                if (currentDefaultAsset != null && (assetIndex + 1) % 9 == 0) {
                    val localDefaultPath = if (File(context.filesDir, "default-asset").exists()) {
                        File(context.filesDir, "default-asset").absolutePath
                    } else {
                        currentDefaultAsset.assetUrl
                    }
                    val defaultAssetData = Asset(
                        assetUrl = localDefaultPath,
                        slotNumber = -1, // Special slot for default asset
                        originalUrl = currentDefaultAsset.assetUrl
                    )
                    allAssets.add(defaultAssetData)
                }
                
                if (allAssets.isNotEmpty()) {
                    val currentIndex = assetIndex % allAssets.size
                    val asset = allAssets[currentIndex]
                    
                    currentAsset = asset
                    isPlaying = true
                    index = currentIndex
                    
                    // Emit Socket.IO status
                    socketManager.emitAssetPlaying(screenId, screenId, asset, true)
                    socketManager.emitPlayerStatus(screenId, screenId, "online")
                    Repository.trackPlay(screenId, asset.assetUrl)
                    
                    println("DEBUG: Playing asset $currentIndex: ${asset.assetUrl}")
                    
                    // Get duration (default 10 seconds)
                    val duration = if (asset.slotNumber == -1 && currentDefaultAsset != null) {
                        currentDefaultAsset.duration * 1000L
                    } else {
                        10000L // Default 10 seconds
                    }
                    
                    delay(duration)
                    
                    // Emit stop status
                    socketManager.emitAssetPlaying(screenId, screenId, asset, false)
                    socketManager.emitPlayerStatus(screenId, screenId, "online")
                    isPlaying = false
                    
                    assetIndex++
                } else {
                    delay(10000) // Wait if no assets
                }
            }
        }
    }
    
    // Periodic status updates and default asset checks
    LaunchedEffect(Unit) {
        while (true) {
            delay(30000) // Update every 30 seconds
            Repository.updatePlayerStatus(screenId) { ok, err ->
                println("DEBUG: Status update: $ok, $err")
            }
        }
    }
    
    // Check for default asset updates every 5 minutes
    LaunchedEffect(Unit) {
        while (true) {
            delay(300000) // Check every 5 minutes
            if (online) {
                checkDefaultAssetUpdate()
            }
        }
    }



    // UI
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        when {
            loading -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    // App name at top-right corner
                    Text(
                        text = "Adscape BMI F2",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                    )
                    
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        Text("Fetching assets...", color = Color.White, fontSize = 18.sp)
                        Text("Screen ID: $screenId", color = Color.Gray, fontSize = 14.sp)
                        Text("Online: $online", color = Color.Gray, fontSize = 14.sp)
                    }
                }
            }

            error != null -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    // App name at top-right corner
                    Text(
                        text = "Adscape BMI F2",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                    )
                    
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text("Device ID: $screenId", color = Color.White, fontSize = 28.sp)
                        Spacer(Modifier.height(16.dp))
                        Text(error!!, color = Color.Gray, fontSize = 20.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Online: $online", color = Color.Gray, fontSize = 14.sp)
                    }
                }
            }

            currentAsset != null -> {
                AssetDisplay(currentAsset!!)
            }
            
            assets.isNotEmpty() -> {
                val asset = assets.getOrNull(index)
                if (asset != null) {
                    AssetDisplay(asset)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Asset Error", color = Color.White, fontSize = 20.sp)
                        Text("No asset available", color = Color.Gray, fontSize = 14.sp)
                    }
                }

                Text("BMI F2", color = Color.White, fontSize = 20.sp)
            }
            
            else -> {
                // Show nothing - just black screen when no assets
                // This replaces the StaticImageDisplay
            }
        }
        
        // BMI Modal
        BMIModal(
            isVisible = showBMIModal,
            bmiData = bmiData,
            onDismiss = {
                showBMIModal = false
                bmiData = null
            }
        )
    }
}

@Composable
fun AssetDisplay(asset: Asset) {
    // Check asset type safely before calling Composables
    val isVideo = asset.assetUrl.lowercase(Locale.ROOT).endsWith(".mp4")

    if (isVideo) {
        VideoPlayer(asset.assetUrl, Modifier.fillMaxSize())
    } else {
        AsyncImage(
            model = asset.assetUrl,
            contentDescription = "Asset ${asset.slotNumber}",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}
