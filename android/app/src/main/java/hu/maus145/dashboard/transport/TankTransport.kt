package hu.maus145.dashboard.transport

import hu.maus145.dashboard.protocol.TelemetrySnapshot
import kotlinx.coroutines.flow.StateFlow

enum class TransportMode {
    SIMULATOR,
    HC05_LIVE
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class PairedBluetoothDevice(
    val name: String,
    val address: String
)

data class ConnectionHealth(
    val mode: TransportMode = TransportMode.SIMULATOR,
    val status: ConnectionStatus = ConnectionStatus.CONNECTED,
    val deviceLabel: String = "Szimulátor 60 FPS",
    val lastPacketAgeMs: Long = 0L,
    val lastError: String? = null
) {
    val isStaleWarning: Boolean
        get() = mode == TransportMode.HC05_LIVE &&
            status == ConnectionStatus.CONNECTED &&
            lastPacketAgeMs > 500L

    val isConnectionLost: Boolean
        get() = mode == TransportMode.HC05_LIVE &&
            status == ConnectionStatus.CONNECTED &&
            lastPacketAgeMs > 1500L
}

interface TankTransport {
    val health: StateFlow<ConnectionHealth>
    val telemetry: StateFlow<TelemetrySnapshot>
    val uartLog: StateFlow<List<String>>

    suspend fun connect(deviceAddress: String? = null): Result<Unit>
    suspend fun disconnect()
    suspend fun sendFrame(frame: ByteArray): Result<Unit>
    fun clearUartLog()
}
