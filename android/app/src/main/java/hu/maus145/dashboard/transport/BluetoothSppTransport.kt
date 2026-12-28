package hu.maus145.dashboard.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import hu.maus145.dashboard.protocol.TelemetryParser
import hu.maus145.dashboard.protocol.TelemetrySnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID

/**
 * Valódi HC-05 Bluetooth Classic SPP (RFCOMM 9600 bps) transzport Dispatchers.IO szálon (R08).
 * Tartalmazza a HC-05 klónokhoz szükséges insecure fallbackot is (VF-05).
 */
class BluetoothSppTransport(
    private val context: Context,
    private val scope: CoroutineScope
) : TankTransport {

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val _health = MutableStateFlow(
        ConnectionHealth(
            mode = TransportMode.HC05_LIVE,
            status = ConnectionStatus.DISCONNECTED,
            deviceLabel = "HC-05 nincs csatlakoztatva"
        )
    )
    override val health: StateFlow<ConnectionHealth> = _health.asStateFlow()

    private val _telemetry = MutableStateFlow(
        TelemetrySnapshot(1500, 1500, 1500, 1500, 1500, 1500, 0f, 0f, 25, 1, 0)
    )
    override val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()

    private val _uartLog = MutableStateFlow<List<String>>(emptyList())
    override val uartLog: StateFlow<List<String>> = _uartLog.asStateFlow()

    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var readerJob: Job? = null
    private var ageWatcherJob: Job? = null
    private var lastPacketTimeMs: Long = System.currentTimeMillis()

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): Result<List<PairedBluetoothDevice>> = runCatching {
        val adapter = bluetoothAdapter()
            ?: throw IllegalStateException("Bluetooth adapter nem érhető el.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("A Bluetooth ki van kapcsolva.")
        }
        adapter.bondedDevices.map { dev ->
            PairedBluetoothDevice(
                name = dev.name ?: "Ismeretlen eszköz",
                address = dev.address
            )
        }.sortedBy { it.name }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(deviceAddress: String?): Result<Unit> = withContext(Dispatchers.IO) {
        if (deviceAddress.isNullOrBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Nincs megadva HC-05 MAC-cím."))
        }
        disconnect()

        _health.value = ConnectionHealth(
            mode = TransportMode.HC05_LIVE,
            status = ConnectionStatus.CONNECTING,
            deviceLabel = "Csatlakozás: $deviceAddress"
        )

        try {
            val adapter = bluetoothAdapter()
                ?: throw IllegalStateException("Bluetooth adapter nem érhető el.")
            val device = adapter.getRemoteDevice(deviceAddress)

            val activeSocket = try {
                device.createRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
            } catch (primaryEx: IOException) {
                appendLog("ERR: Biztonságos SPP sikertelen (${primaryEx.message}), insecure próba…")
                device.createInsecureRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
            }

            socket = activeSocket
            outputStream = activeSocket.outputStream
            lastPacketTimeMs = System.currentTimeMillis()
            _telemetry.update { it.copy(estopActive = null, stopReason = null) } // Előző kapcsolat visszaigazolása nem érvényes

            _health.value = ConnectionHealth(
                mode = TransportMode.HC05_LIVE,
                status = ConnectionStatus.CONNECTED,
                deviceLabel = "${device.name ?: "HC-05"} ($deviceAddress)",
                lastPacketAgeMs = 0L
            )
            appendLog("HC-05 csatlakozva: $deviceAddress (9600 bps)")
            startReaderLoop(activeSocket)
            startAgeWatcher()
            Result.success(Unit)
        } catch (se: SecurityException) {
            val msg = "Hiányzó Bluetooth jogosultság: ${se.message ?: "SecurityException"}"
            _health.value = ConnectionHealth(
                mode = TransportMode.HC05_LIVE,
                status = ConnectionStatus.ERROR,
                deviceLabel = "Jogosultsági hiba",
                lastError = msg
            )
            appendLog("ERR: $msg")
            Result.failure(se)
        } catch (io: IOException) {
            val msg = "HC-05 kapcsolódási hiba: ${io.message ?: "IOException"}"
            _health.value = ConnectionHealth(
                mode = TransportMode.HC05_LIVE,
                status = ConnectionStatus.ERROR,
                deviceLabel = "Kapcsolódási hiba",
                lastError = msg
            )
            appendLog("ERR: $msg")
            Result.failure(io)
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        readerJob?.cancel()
        ageWatcherJob?.cancel()
        readerJob = null
        ageWatcherJob = null
        try {
            outputStream?.close()
        } catch (e: IOException) {
            appendLog("WARN: Kimeneti stream lezárási hiba: ${e.message}")
        }
        try {
            socket?.close()
        } catch (e: IOException) {
            appendLog("WARN: Socket lezárási hiba: ${e.message}")
        }
        outputStream = null
        socket = null
        _health.value = ConnectionHealth(
            mode = TransportMode.HC05_LIVE,
            status = ConnectionStatus.DISCONNECTED,
            deviceLabel = "HC-05 bontva"
        )
    }

    override suspend fun sendFrame(frame: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        val out = outputStream
        if (out == null || _health.value.status != ConnectionStatus.CONNECTED) {
            return@withContext Result.failure(IllegalStateException("Nincs aktív HC-05 kapcsolat."))
        }
        return@withContext try {
            out.write(frame)
            out.flush()
            appendLog("TX: ${frame.joinToString(",") { (it.toInt() and 0xFF).toString() }}")
            Result.success(Unit)
        } catch (io: IOException) {
            val msg = "HC-05 írási hiba: ${io.message ?: "IOException"}"
            _health.update { it.copy(status = ConnectionStatus.ERROR, lastError = msg) }
            appendLog("ERR: $msg")
            Result.failure(io)
        }
    }

    override fun clearUartLog() {
        _uartLog.value = emptyList()
    }

    private fun startReaderLoop(activeSocket: BluetoothSocket) {
        readerJob = scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(activeSocket.inputStream, Charsets.US_ASCII))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val parsed = TelemetryParser.parseLine(line)
                    if (parsed != null) {
                        lastPacketTimeMs = System.currentTimeMillis()
                        _telemetry.value = parsed
                        _health.update { it.copy(lastPacketAgeMs = 0L, lastError = null) }
                    } else if (line.isNotBlank()) {
                        appendLog("DROP: $line")
                    }
                }
            } catch (io: IOException) {
                val msg = "HC-05 kapcsolat megszakadt: ${io.message ?: "IOException"}"
                _health.update { it.copy(status = ConnectionStatus.ERROR, lastError = msg) }
                appendLog("ERR: $msg")
            }
        }
    }

    private fun startAgeWatcher() {
        ageWatcherJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(100L)
                val age = (System.currentTimeMillis() - lastPacketTimeMs).coerceAtLeast(0L)
                _health.update {
                    if (it.status == ConnectionStatus.CONNECTED) it.copy(lastPacketAgeMs = age) else it
                }
                if (age > 1500L && _health.value.status == ConnectionStatus.CONNECTED) {
                    appendLog("WARN: HC-05 > 1500 ms csend — elárvult socket lezárása.")
                    disconnect()
                    break
                }
            }
        }
    }

    private fun appendLog(entry: String) {
        _uartLog.update { (it + entry).takeLast(60) }
    }
}
