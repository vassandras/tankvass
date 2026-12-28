package hu.maus145.dashboard.firmware

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

data class UsbSerialDeviceInfo(
    val deviceId: Int,
    val name: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean
)

/**
 * 100% offline USB-OTG STK500v1 (Optiboot) Arduino Uno/Nano flasher Dispatchers.IO szálon.
 * Támogatja a gyári CDC-ACM (ATmega16U2), CH340 (0x1A86) és FTDI (0x0403) USB-UART hidakat.
 */
class Stk500v1Flasher(private val context: Context) {

    companion object {
        const val ACTION_USB_PERMISSION = "hu.maus145.dashboard.USB_PERMISSION"
        private const val STK_OK = 0x10
        private const val STK_INSYNC = 0x14
        private const val CRC_EOP = 0x20
        private const val STK_GET_SYNC = 0x30
        private const val STK_ENTER_PROGMODE = 0x50
        private const val STK_LEAVE_PROGMODE = 0x51
        private const val STK_LOAD_ADDRESS = 0x55
        private const val STK_PROG_PAGE = 0x64
    }

    private fun usbManager(): UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    fun listConnectedUsbDevices(): List<UsbSerialDeviceInfo> {
        val manager = usbManager() ?: return emptyList()
        return manager.deviceList.values.map { dev ->
            UsbSerialDeviceInfo(
                deviceId = dev.deviceId,
                name = dev.productName ?: "Arduino USB (${String.format("%04X:%04X", dev.vendorId, dev.productId)})",
                vendorId = dev.vendorId,
                productId = dev.productId,
                hasPermission = manager.hasPermission(dev)
            )
        }
    }

    fun requestUsbPermission(deviceId: Int) {
        val manager = usbManager() ?: return
        val dev = manager.deviceList.values.firstOrNull { it.deviceId == deviceId } ?: return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION).setPackage(context.packageName), flags)
        manager.requestPermission(dev, pi)
    }

    suspend fun awaitUsbPermission(deviceId: Int, timeoutMs: Long = 25000L): Boolean {
        val manager = usbManager() ?: return false
        val dev = manager.deviceList.values.firstOrNull { it.deviceId == deviceId } ?: return false
        if (manager.hasPermission(dev)) return true

        val deferred = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == ACTION_USB_PERMISSION) {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    deferred.complete(granted || manager.hasPermission(dev))
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        return try {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            val pi = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION).setPackage(context.packageName), flags)
            manager.requestPermission(dev, pi)
            withTimeoutOrNull(timeoutMs) { deferred.await() } ?: manager.hasPermission(dev)
        } finally {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            }
        }
    }

    suspend fun flashHexAutoBaud(
        deviceId: Int,
        hexContent: String,
        onProgress: (percent: Int, status: String) -> Unit
    ): Result<Unit> {
        onProgress(2, "Automatikus bootloader felismerés (115200 bps)…")
        val firstTry = flashHex(deviceId, hexContent, 115200, onProgress)
        if (firstTry.isSuccess) return firstTry
        val err = firstTry.exceptionOrNull()
        if (err is SecurityException) return firstTry
        onProgress(3, "115200 bps nem válaszolt — régi Nano bootloader próba (57600 bps)…")
        return flashHex(deviceId, hexContent, 57600, onProgress)
    }

    suspend fun flashHex(
        deviceId: Int,
        hexContent: String,
        baudRate: Int,
        onProgress: (percent: Int, status: String) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val pages = IntelHexParser.parseToPages(hexContent).getOrElse { err ->
            return@withContext Result.failure(err)
        }
        val manager = usbManager()
            ?: return@withContext Result.failure(IllegalStateException("USB Host nem érhető el ezen az eszközön."))
        val device = manager.deviceList.values.firstOrNull { it.deviceId == deviceId }
            ?: return@withContext Result.failure(IllegalStateException("A kiválasztott USB eszköz nincs csatlakoztatva."))

        if (!manager.hasPermission(device)) {
            onProgress(1, "USB-OTG jogosultság kérése…")
            val granted = awaitUsbPermission(deviceId)
            if (!granted) {
                return@withContext Result.failure(SecurityException("USB-OTG jogosultság megtagadva vagy időtúllépés."))
            }
        }

        val (usbInterface, inEp, outEp) = findBulkEndpoints(device)
            ?: return@withContext Result.failure(IllegalStateException("Nem található USB soros adatvégpont az eszközön."))

        val conn = manager.openDevice(device)
            ?: return@withContext Result.failure(IOException("Nem sikerült megnyitni az USB kapcsolatot."))

        try {
            if (!conn.claimInterface(usbInterface, true)) {
                throw IOException("USB interfész foglalása sikertelen.")
            }

            onProgress(5, "USB-UART inicializálása ($baudRate bps) & Arduino reset…")
            configureUsbUart(conn, device.vendorId, baudRate)
            pulseDtrRtsReset(conn, device.vendorId)
            delay(260L)

            onProgress(12, "Optiboot / STK500v1 szinkronizálás…")
            syncWithBootloader(conn, inEp, outEp)

            sendAndExpectInSyncOk(conn, inEp, outEp, byteArrayOf(STK_ENTER_PROGMODE.toByte(), CRC_EOP.toByte()))

            pages.forEachIndexed { idx, page ->
                val addrLow = (page.wordAddress and 0xFF).toByte()
                val addrHigh = ((page.wordAddress shr 8) and 0xFF).toByte()
                sendAndExpectInSyncOk(
                    conn, inEp, outEp,
                    byteArrayOf(STK_LOAD_ADDRESS.toByte(), addrLow, addrHigh, CRC_EOP.toByte())
                )

                val sizeHigh = ((page.data.size shr 8) and 0xFF).toByte()
                val sizeLow = (page.data.size and 0xFF).toByte()
                val pkt = ByteArray(5 + page.data.size)
                pkt[0] = STK_PROG_PAGE.toByte()
                pkt[1] = sizeHigh
                pkt[2] = sizeLow
                pkt[3] = 'F'.code.toByte()
                System.arraycopy(page.data, 0, pkt, 4, page.data.size)
                pkt[pkt.lastIndex] = CRC_EOP.toByte()

                sendAndExpectInSyncOk(conn, inEp, outEp, pkt)
                val pct = 15 + ((idx + 1) * 80 / pages.size)
                onProgress(pct, "Flash írás: ${idx + 1} / ${pages.size} lap…")
            }

            sendAndExpectInSyncOk(conn, inEp, outEp, byteArrayOf(STK_LEAVE_PROGMODE.toByte(), CRC_EOP.toByte()))
            onProgress(100, "Sikeres telepítés! Arduino újraindul (${pages.size} lap írva).")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                conn.releaseInterface(usbInterface)
            } catch (_: Exception) {
                // Interface release best-effort
            }
            conn.close()
        }
    }

    private fun findBulkEndpoints(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint>? {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) inEp = ep
                    else if (ep.direction == UsbConstants.USB_DIR_OUT) outEp = ep
                }
            }
            if (inEp != null && outEp != null) return Triple(intf, inEp, outEp)
        }
        return null
    }

    private fun configureUsbUart(conn: UsbDeviceConnection, vendorId: Int, baudRate: Int) {
        when (vendorId) {
            0x1A86 -> { // CH340
                conn.controlTransfer(0x40, 0xA1, 0, 0, null, 0, 500)
                val factor = if (baudRate == 57600) 0x9882 else 0xCCF2 // 57600 vs 115200
                conn.controlTransfer(0x40, 0x9A, 0x1312, factor, null, 0, 500)
            }
            0x0403 -> { // FTDI
                val divisor = 3000000 / baudRate
                conn.controlTransfer(0x40, 0x03, divisor, 0, null, 0, 500)
            }
            0x10C4 -> { // Silicon Labs CP210x
                conn.controlTransfer(0x41, 0x00, 0x01, 0, null, 0, 500) // UART enable
                val baudBuf = byteArrayOf(
                    (baudRate and 0xFF).toByte(),
                    ((baudRate shr 8) and 0xFF).toByte(),
                    ((baudRate shr 16) and 0xFF).toByte(),
                    ((baudRate shr 24) and 0xFF).toByte()
                )
                conn.controlTransfer(0x41, 0x1E, 0, 0, baudBuf, baudBuf.size, 500)
            }
            else -> { // CDC ACM (Uno R3 / gyári Nano)
                val lineCoding = byteArrayOf(
                    (baudRate and 0xFF).toByte(),
                    ((baudRate shr 8) and 0xFF).toByte(),
                    ((baudRate shr 16) and 0xFF).toByte(),
                    ((baudRate shr 24) and 0xFF).toByte(),
                    0x00, 0x00, 0x08
                )
                conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, lineCoding.size, 500)
            }
        }
    }

    private suspend fun pulseDtrRtsReset(conn: UsbDeviceConnection, vendorId: Int) {
        if (vendorId == 0x0403) {
            conn.controlTransfer(0x40, 0x01, 0x0300, 0, null, 0, 300)
            delay(60L)
            conn.controlTransfer(0x40, 0x01, 0x0303, 0, null, 0, 300)
        } else {
            conn.controlTransfer(0x21, 0x22, 0x00, 0, null, 0, 300)
            delay(60L)
            conn.controlTransfer(0x21, 0x22, 0x03, 0, null, 0, 300)
        }
    }

    private fun syncWithBootloader(conn: UsbDeviceConnection, inEp: UsbEndpoint, outEp: UsbEndpoint) {
        val cmd = byteArrayOf(STK_GET_SYNC.toByte(), CRC_EOP.toByte())
        repeat(6) {
            try {
                sendAndExpectInSyncOk(conn, inEp, outEp, cmd)
                return
            } catch (_: IOException) {
                // Retry sync up to 6 times
            }
        }
        throw IOException("Bootloader nem válaszol (ellenőrizd az 115200 vs. 57600 bps sebességet!).")
    }

    private fun sendAndExpectInSyncOk(
        conn: UsbDeviceConnection,
        inEp: UsbEndpoint,
        outEp: UsbEndpoint,
        payload: ByteArray
    ) {
        val written = conn.bulkTransfer(outEp, payload, payload.size, 1000)
        if (written != payload.size) throw IOException("USB írási hiba ($written/${payload.size})")
        val resp = ByteArray(8)
        val read = conn.bulkTransfer(inEp, resp, resp.size, 1000)
        if (read < 2 || (resp[0].toInt() and 0xFF) != STK_INSYNC || (resp[1].toInt() and 0xFF) != STK_OK) {
            throw IOException("STK500v1 szinkronhiba (olvasott=$read)")
        }
    }
}
