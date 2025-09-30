package com.example.playerapp.f2.data

data class Asset(
    val assetUrl: String, 
    val slotNumber: Int,
    val originalUrl: String? = null // Store original Cloudinary URL for live preview
)
