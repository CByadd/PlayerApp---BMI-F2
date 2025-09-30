package com.example.playerapp.f2.data

import android.util.Log
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.net.URISyntaxException

class SocketManager {
    private var socket: Socket? = null
    private var isConnected = false
    private var pendingJoinMachineId: String? = null
    private var pendingJoinScreenId: String? = null
    
    fun connect(serverUrl: String = BASE_URL.replace("/api", "")) {
        try {
            val options = IO.Options().apply {
                forceNew = true
                reconnection = true
                timeout = 20000
                extraHeaders = mapOf("ngrok-skip-browser-warning" to listOf("true"))
            }
            
            socket = IO.socket(serverUrl, options)
            
            socket?.on(Socket.EVENT_CONNECT) {
                Log.d("SocketManager", "Connected to server: $serverUrl")
                isConnected = true
                // Auto-join if we have pending join info
                val m = pendingJoinMachineId
                val s = pendingJoinScreenId
                if (!m.isNullOrBlank() && !s.isNullOrBlank()) {
                    internalJoin(m, s)
                }
            }
            
            socket?.on(Socket.EVENT_DISCONNECT) {
                Log.d("SocketManager", "Disconnected from server")
                isConnected = false
            }
            
            socket?.on(Socket.EVENT_CONNECT_ERROR) { args ->
                Log.e("SocketManager", "Connection error: ${args.joinToString()}")
                isConnected = false
            }
            
            socket?.connect()
            
        } catch (e: URISyntaxException) {
            Log.e("SocketManager", "Invalid server URL: $serverUrl", e)
        }
    }
    
    fun joinPlayer(machineId: String, screenId: String) {
        pendingJoinMachineId = machineId
        pendingJoinScreenId = screenId
        if (isConnected) {
            internalJoin(machineId, screenId)
        } else {
            Log.d("SocketManager", "Queued join until connect: machineId=$machineId screenId=$screenId")
        }
    }

    private fun internalJoin(machineId: String, screenId: String) {
        val data = JSONObject().apply {
            put("machineId", machineId)
            put("screenId", screenId)
            put("type", "android")
        }
        socket?.emit("player-join", data)
        Log.d("SocketManager", "Joined as player: machineId=$machineId screenId=$screenId")
    }
    
    fun emitAssetPlaying(machineId: String, screenId: String, asset: Asset, isPlaying: Boolean) {
        if (isConnected) {
            val data = JSONObject().apply {
                put("machineId", machineId)
                put("screenId", screenId.toInt())
                put("currentAsset", JSONObject().apply {
                    put("id", asset.slotNumber.toString())
                    put("name", "Slot ${asset.slotNumber}")
                    put("url", asset.originalUrl ?: asset.assetUrl) // Use original URL for live preview
                    put("type", if (asset.assetUrl.lowercase().endsWith(".mp4")) "video" else "image")
                })
                put("isPlaying", isPlaying)
                put("timestamp", System.currentTimeMillis())
            }
            socket?.emit("asset-playing", data)
            Log.d("SocketManager", "Asset playing: ${asset.originalUrl ?: asset.assetUrl}")
        }
    }
    
    fun emitPlayerStatus(machineId: String, screenId: String, status: String) {
        if (isConnected) {
            val data = JSONObject().apply {
                put("machineId", machineId)
                put("screenId", screenId)
                put("status", status)
            }
            socket?.emit("player-status", data)
            Log.d("SocketManager", "Player status: $status")
        }
    }
    
    fun disconnect() {
        socket?.disconnect()
        socket = null
        isConnected = false
        Log.d("SocketManager", "Disconnected from server")
    }
    
    fun isConnected(): Boolean = isConnected
    
    fun onBMIDataReceived(callback: (Map<String, Any>) -> Unit) {
        socket?.on("bmi-data-received") { args ->
            try {
                val obj = args.firstOrNull()
                if (obj is JSONObject) {
                    val map = jsonObjectToMap(obj)
                    callback(map)
                } else if (obj is Map<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    callback(obj as Map<String, Any>)
                } else {
                    Log.w("SocketManager", "Unexpected BMI payload type: ${obj?.javaClass?.name}")
                }
            } catch (e: Exception) {
                Log.e("SocketManager", "Error parsing BMI data: ${e.message}")
            }
        }
    }

    fun onPaymentSuccess(callback: (Map<String, Any>) -> Unit) {
        socket?.on("payment-success") { args ->
            try {
                val obj = args.firstOrNull()
                if (obj is JSONObject) {
                    val map = jsonObjectToMap(obj)
                    callback(map)
                } else if (obj is Map<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    callback(obj as Map<String, Any>)
                } else {
                    Log.w("SocketManager", "Unexpected payment payload type: ${obj?.javaClass?.name}")
                }
            } catch (e: Exception) {
                Log.e("SocketManager", "Error parsing payment data: ${e.message}")
            }
        }
    }

    fun onProgressStart(callback: (Map<String, Any>) -> Unit) {
        socket?.on("progress-start") { args ->
            try {
                val obj = args.firstOrNull()
                if (obj is JSONObject) {
                    val map = jsonObjectToMap(obj)
                    callback(map)
                } else if (obj is Map<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    callback(obj as Map<String, Any>)
                } else {
                    Log.w("SocketManager", "Unexpected progress payload type: ${obj?.javaClass?.name}")
                }
            } catch (e: Exception) {
                Log.e("SocketManager", "Error parsing progress data: ${e.message}")
            }
        }
    }

    fun onFortuneReady(callback: (Map<String, Any>) -> Unit) {
        socket?.on("fortune-ready") { args ->
            try {
                val obj = args.firstOrNull()
                if (obj is JSONObject) {
                    val map = jsonObjectToMap(obj)
                    callback(map)
                } else if (obj is Map<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    callback(obj as Map<String, Any>)
                } else {
                    Log.w("SocketManager", "Unexpected fortune payload type: ${obj?.javaClass?.name}")
                }
            } catch (e: Exception) {
                Log.e("SocketManager", "Error parsing fortune data: ${e.message}")
            }
        }
    }

    private fun jsonObjectToMap(json: JSONObject): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.get(key)
            map[key] = value
        }
        return map
    }
}


