package com.example.cinemaclient.ui.booking

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.cinemaclient.data.model.TicketInfo
import com.example.cinemaclient.util.QrCodeHelper
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun TicketInfo.qrPayload() = "TICKET:$ticketNumber|QR:$qrCode"

/** Saves a ticket as a PNG at a location selected in the Android file picker. */
@Composable
internal fun rememberTicketQrDownload(): (TicketInfo) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingPayload by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val payload = pendingPayload
        pendingPayload = null
        if (uri != null && payload != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    try {
                        val bitmap = QrCodeHelper.generateQrBitmap(payload) ?: return@withContext false
                        context.contentResolver.openOutputStream(uri, "w")?.use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        } == true
                    } catch (_: IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                }
                val message = if (saved) "QR-код сохранён" else "Не удалось сохранить QR-код"
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    return { ticket ->
        if (pendingPayload == null) {
            pendingPayload = ticket.qrPayload()
            launcher.launch("${ticket.ticketNumber}.png")
        }
    }
}
