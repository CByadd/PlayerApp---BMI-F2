package com.example.playerapp.f2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun BMIModal(
    isVisible: Boolean,
    bmiData: Map<String, Any>?,
    onDismiss: () -> Unit
) {
    if (isVisible && bmiData != null) {
        var showWaiting by remember { mutableStateOf(true) } // Start with waiting screen
        var showBMI by remember { mutableStateOf(false) }
        var showProgress by remember { mutableStateOf(false) }
        var showFortune by remember { mutableStateOf(false) }
        var isPaymentSuccess by remember { mutableStateOf(false) }
        var isProgressStart by remember { mutableStateOf(false) }
        var isFortuneReady by remember { mutableStateOf(false) }
        var progressValue by remember { mutableStateOf(0f) }
        
        // New flow: Waiting -> BMI -> Fortune+QR
        LaunchedEffect(bmiData) {
            // Check if this is initial BMI data (not from sync events)
            val isInitialData = bmiData.containsKey("bmiId") && !bmiData.containsKey("user") && !bmiData.containsKey("fortuneMessage")
            val isFortuneReady = bmiData.containsKey("fortuneMessage")
            
            // Always start with the new flow for F2
            if (isInitialData || (!isFortuneReady && bmiData.containsKey("bmiId"))) {
                // Step 1: Show waiting screen
                showWaiting = true
                delay(3000) // Wait 3 seconds
                showWaiting = false
                
                // Step 2: Show BMI data
                showBMI = true
                delay(5000) // Show BMI for 5 seconds
                showBMI = false
                
                // Step 3: Show Fortune Cookie with QR code
                showFortune = true
                delay(10000) // Show fortune for 10 seconds
                showFortune = false
                onDismiss() // Close modal after fortune
            } else if (isFortuneReady) {
                // Handle sync events (keep existing logic for backward compatibility)
                showFortune = true
                delay(10000)
                showFortune = false
                onDismiss()
            }
        }
        
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.White
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                showWaiting -> "Processing "
                                showBMI -> "BMI Analysis Complete"
                                showProgress -> "Analyzing Your Health"
                                showFortune -> "Your Fortune Cookie"
                                else -> "BMI Data Received"
                            },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Text(
                                text = "×",
                                fontSize = 24.sp,
                                color = Color.Gray
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    if (showWaiting) {
                        // Waiting screen
                        Text(
                            text = "Loading",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = Color(0xFF667eea)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Please wait while we process...",
                            fontSize = 14.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    } else if (showProgress) {
                        // Progress bar screen
                        Text(
                            text = "Analyzing Your Health Data",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Black
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        LinearProgressIndicator(
                            progress = progressValue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = Color(0xFF667eea),
                            trackColor = Color(0xFFE0E0E0)
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "Generating personalized insights...",
                            fontSize = 14.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Text(
                            text = "${(progressValue * 100).toInt()}%",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF667eea)
                        )
                    } else if (showFortune) {
                        // Fortune cookie screen
                        val fortuneMessage = bmiData["fortuneMessage"] as? String ?: "Your health journey is just beginning!"
                        
                        Text(
                            text = "🍪",
                            fontSize = 48.sp
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "Your Fortune Cookie",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Black
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFFFFF8E1)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = fortuneMessage,
                                fontSize = 16.sp,
                                color = Color(0xFF8D6E63),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "Thank you for using our BMI service!",
                            fontSize = 14.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // QR Code section
                        Text(
                            text = "Scan to continue on web:",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Black,
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Generate QR code for web URL
                        val webUrl = bmiData["webUrl"] as? String ?: ""
                        if (webUrl.isNotEmpty()) {
                            val qrBitmap = remember(webUrl) { 
                                try {
                                    val writer = QRCodeWriter()
                                    val bitMatrix = writer.encode(webUrl, BarcodeFormat.QR_CODE, 200, 200)
                                    val width = bitMatrix.width
                                    val height = bitMatrix.height
                                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)

                                    for (x in 0 until width) {
                                        for (y in 0 until height) {
                                            bitmap.setPixel(x, y, if (bitMatrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                                        }
                                    }
                                    bitmap
                                } catch (e: Exception) {
                                    null
                                }
                            }
                            
                            if (qrBitmap != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "QR Code",
                                    modifier = Modifier.size(150.dp)
                                )
                            } else {
                                Text(
                                    text = "QR Code Error",
                                    fontSize = 12.sp,
                                    color = Color.Red
                                )
                            }
                        }
                    } else if (showBMI) {
                        // BMI display
                        val bmi = bmiData["bmi"] as? Double ?: 0.0
                        val category = bmiData["category"] as? String ?: ""
                        val user = bmiData["user"] as? Map<String, Any>
                        
                        Text(
                            text = "Your BMI Result",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Black
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = String.format("%.1f", bmi),
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                bmi < 18.5 -> Color(0xFF2196F3) // Blue for underweight
                                bmi < 25 -> Color(0xFF4CAF50) // Green for normal
                                bmi < 30 -> Color(0xFFFF9800) // Orange for overweight
                                else -> Color(0xFFF44336) // Red for obese
                            }
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Text(
                            text = category,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Gray
                        )
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        // Data details
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFFF5F5F5)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp)
                            ) {
                                DataRow(
                                    label = "Height",
                                    value = "${bmiData["height"] as? Double ?: 0.0} cm"
                                )
                                DataRow(
                                    label = "Weight",
                                    value = "${bmiData["weight"] as? Double ?: 0.0} kg"
                                )
                                if (user != null) {
                                    DataRow(
                                        label = "User",
                                        value = user["name"] as? String ?: "N/A"
                                    )
                                    DataRow(
                                        label = "Mobile",
                                        value = user["mobile"] as? String ?: "N/A"
                                    )
                                }
                                DataRow(
                                    label = "Timestamp",
                                    value = formatTimestamp(bmiData["timestamp"] as? String)
                                )
                            }
                        }
                    } else {
                        // QR-only display (original behavior)
                        val webUrl = bmiData["webUrl"] as? String
                        if (!webUrl.isNullOrBlank()) {
                            Text(
                                text = "Scan to open on phone",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.Gray
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            val qrSize = 512
                            val qrBitmap = remember(webUrl) { generateQrBitmap(webUrl, qrSize, qrSize) }
                            if (qrBitmap != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "BMI QR",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(220.dp)
                                )
                            } else {
                                Text("Failed to generate QR", color = Color(0xFFB00020))
                            }
                        } else {
                            Text(
                                text = "Waiting for QR...",
                                fontSize = 16.sp,
                                color = Color.Gray
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    
                    // Close button
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF667eea)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Close",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

private fun generateQrBitmap(text: String, width: Int, height: Int): Bitmap? {
    return try {
        val hints = hashMapOf<EncodeHintType, Any>().apply {
            put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
            put(EncodeHintType.MARGIN, 1)
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
        }
        val bitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, width, height, hints)
        val pixels = IntArray(width * height)
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix[x, y]) black else white
            }
        }
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    } catch (e: Exception) {
        null
    }
}

@Composable
private fun DataRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = Color.Gray,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 14.sp,
            color = Color.Black,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatTimestamp(timestamp: String?): String {
    return try {
        val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
        val outputFormat = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
        val date = inputFormat.parse(timestamp ?: "")
        outputFormat.format(date ?: Date())
    } catch (e: Exception) {
        timestamp ?: "N/A"
    }
}