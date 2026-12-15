package com.kuttybot.app.robot

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.kuttybot.app.data.Settings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.min

/** LOCKED = the robot belongs to another phone and our owner code was wrong. */
enum class Conn { OFF, SCANNING, CONNECTING, CONNECTED, LOCKED }

data class FoundRobot(val address: String, val name: String, val rssi: Int)

sealed class OtaResult {
    object Ok : OtaResult()
    object NotSupported : OtaResult()
    data class Failed(val why: String) : OtaResult()
}

/**
 * BLE link to the ESP32 (Nordic-UART style service, text commands).
 * Finds robots by service UUID, proves ownership with an owner code, reconnects by itself,
 * and can update the robot's firmware over the air.
 */
@SuppressLint("MissingPermission")
class RobotBle(private val ctx: Context, private val settings: Settings) {
    companion object {
        val SVC: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val RX: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        val TX: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        val OTA: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val RETRY_MS = longArrayOf(1500, 3000, 5000, 10_000, 20_000, 30_000, 60_000, 60_000)
    }

    private val _conn = MutableStateFlow(Conn.OFF)
    val conn: StateFlow<Conn> = _conn
    private val _telem = MutableStateFlow(Telemetry())
    val telem: StateFlow<Telemetry> = _telem
    private val _reply = MutableStateFlow("")
    val reply: StateFlow<String> = _reply
    private val _info = MutableStateFlow<RobotInfo?>(null)
    val info: StateFlow<RobotInfo?> = _info
    private val _found = MutableStateFlow<List<FoundRobot>>(emptyList())
    val found: StateFlow<List<FoundRobot>> = _found
    private val _picking = MutableStateFlow(false)
    val picking: StateFlow<Boolean> = _picking
    /** Robot runs firmware 1.x (no owner code, no OTA). It works, but should be updated over USB once. */
    private val _legacy = MutableStateFlow(false)
    val legacy: StateFlow<Boolean> = _legacy
    /** The user wants a link (drives the foreground service). */
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active
    private val _ota = MutableStateFlow<Float?>(null)
    val otaProgress: StateFlow<Float?> = _ota
    private val lines = MutableSharedFlow<String>(extraBufferCapacity = 64)
    /** Every line from the robot as an event (unlike [reply], a repeat of the same text still arrives). */
    val incoming: SharedFlow<String> get() = lines

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val main = Handler(Looper.getMainLooper())
    private val adapter = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var otaChar: BluetoothGattCharacteristic? = null
    @Volatile private var mtu = 23
    @Volatile private var address: String? = null
    @Volatile private var authed = false
    private var pendingCode: String? = null
    private var lockedAddress: String? = null
    private var retries = 0
    private val devices = HashMap<String, BluetoothDevice>()
    private val names = HashMap<String, String>()
    private var pickCb: ScanCallback? = null
    private var findCb: ScanCallback? = null

    private val queue = Channel<String>(Channel.BUFFERED)
    private val gattLock = Mutex()
    @Volatile private var writeAck: CompletableDeferred<Boolean>? = null

    init {
        scope.launch {
            for (cmd in queue) {
                val c = rx ?: continue
                if (_conn.value != Conn.CONNECTED || _ota.value != null) continue
                write(c, cmd.toByteArray(), ack = !cmd.startsWith("D,"))
            }
        }
    }

    val isReady: Boolean get() = adapter?.isEnabled == true
    val hasSavedRobot: Boolean get() = settings.lastRobot != null
    val canUpdateOverAir: Boolean get() = otaChar != null && !_legacy.value
    val robotName: String get() = settings.lastRobotName
    val currentAddress: String? get() = address
    /** Owner code of the saved robot, to type into a second phone. */
    fun ownerCode(): String? = settings.lastRobot?.let { settings.ownerCode(it) }

    // ---------------- finding robots ----------------
    private fun scanFilters() = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SVC)).build())
    private fun scanSettings() = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()

    private fun remember(r: ScanResult) {
        val addr = r.device.address
        val name = r.scanRecord?.deviceName ?: runCatching { r.device.name }.getOrNull() ?: "KuttyBot"
        synchronized(devices) { devices[addr] = r.device; names[addr] = name }
        val list = _found.value.filter { it.address != addr } + FoundRobot(addr, name, r.rssi)
        _found.value = list.sortedByDescending { it.rssi }
    }

    private val stopPickRunnable = Runnable { stopPicker() }

    /** Scan for 10 s and list every robot nearby (robot picker). */
    fun startPicker() {
        try {
            val a = adapter ?: return
            if (!a.isEnabled) return
            val scanner = a.bluetoothLeScanner ?: return
            stopPicker()
            _found.value = emptyList()
            val cb = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) = remember(result)
                override fun onBatchScanResults(results: MutableList<ScanResult>) { results.forEach { remember(it) } }
                override fun onScanFailed(errorCode: Int) { _picking.value = false }
            }
            pickCb = cb
            scanner.startScan(scanFilters(), scanSettings(), cb)
            _picking.value = true
            main.removeCallbacks(stopPickRunnable)
            main.postDelayed(stopPickRunnable, 10_000)
        } catch (e: SecurityException) { _picking.value = false }
    }

    fun stopPicker() {
        val cb = pickCb ?: run { _picking.value = false; return }
        try { adapter?.bluetoothLeScanner?.stopScan(cb) } catch (e: Exception) { }
        pickCb = null
        _picking.value = false
    }

    // ---------------- connecting ----------------
    /** Connect to a robot by address (default: the last one). Scans for it first if needed. */
    fun connect(addr: String? = settings.lastRobot) {
        val target = addr ?: return
        try { connectInner(target) } catch (e: SecurityException) { _conn.value = Conn.OFF; _reply.value = "Bluetooth permission" }
    }

    private fun connectInner(target: String) {
        val a = adapter ?: return
        if (!a.isEnabled) { _conn.value = Conn.OFF; return }
        if (address == target && (_conn.value == Conn.CONNECTED || _conn.value == Conn.CONNECTING || _conn.value == Conn.SCANNING)) return
        if (gatt != null) closeGatt()
        stopPicker(); stopFind()
        _active.value = true
        address = target
        val known = synchronized(devices) { devices[target] }
        if (known != null) { open(known); return }
        val scanner = a.bluetoothLeScanner ?: return
        _conn.value = Conn.SCANNING
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (result.device.address != target) return
                remember(result)
                stopFind()
                if (_conn.value == Conn.SCANNING) open(result.device)
            }
            override fun onScanFailed(errorCode: Int) { _conn.value = Conn.OFF; scheduleRetry() }
        }
        findCb = cb
        scanner.startScan(scanFilters(), scanSettings(), cb)
        main.removeCallbacks(findTimeout)
        main.postDelayed(findTimeout, 12_000)
    }

    private val findTimeout = Runnable {
        if (_conn.value == Conn.SCANNING) { stopFind(); _conn.value = Conn.OFF; scheduleRetry() }
    }

    private fun stopFind() {
        main.removeCallbacks(findTimeout)
        val cb = findCb ?: return
        try { adapter?.bluetoothLeScanner?.stopScan(cb) } catch (e: Exception) { }
        findCb = null
    }

    private fun scheduleRetry() {
        if (!_active.value) return
        if (retries >= RETRY_MS.size) { _active.value = false; return }   // robot is off: stop trying
        val wait = RETRY_MS[retries++]
        main.postDelayed({ if (_active.value && _conn.value == Conn.OFF) connect(address) }, wait)
    }

    private val linkTimeout = Runnable {
        if (_conn.value == Conn.CONNECTING) { closeGatt(); _conn.value = Conn.OFF; scheduleRetry() }
    }

    private fun open(device: BluetoothDevice) {
        _conn.value = Conn.CONNECTING
        authed = false; _legacy.value = false; _info.value = null; otaChar = null; mtu = 23
        try { gatt = device.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE) } catch (e: SecurityException) { _conn.value = Conn.OFF; return }
        main.removeCallbacks(linkTimeout)
        main.postDelayed(linkTimeout, 15_000)
    }

    private fun closeGatt() {
        try { gatt?.disconnect(); gatt?.close() } catch (e: SecurityException) { }
        gatt = null; rx = null; otaChar = null; authed = false
        writeAck?.complete(false)
    }

    fun disconnect() {
        _active.value = false
        main.removeCallbacksAndMessages(null)
        stopPicker(); stopFind()
        closeGatt()
        _conn.value = Conn.OFF
    }

    /** Forget the saved robot (and our owner code for it). */
    fun forget() {
        val addr = settings.lastRobot
        disconnect()
        if (addr != null) settings.forgetOwnerCode(addr)
        settings.lastRobot = null
    }

    /** Robot said our code is wrong: try the code the owner gave us. */
    fun unlock(code: String) {
        val addr = lockedAddress ?: return
        settings.setOwnerCode(addr, code)
        lockedAddress = null
        _conn.value = Conn.OFF
        retries = 0
        connect(addr)
    }

    fun dismissLock() { lockedAddress = null; if (_conn.value == Conn.LOCKED) _conn.value = Conn.OFF }

    // ---------------- commands ----------------
    /** Fire-and-forget command. Drive commands go without ACK so they never pile up. */
    fun send(cmd: String) { queue.trySend(cmd) }
    fun drive(speed: Float, turn: Float) = send(Protocol.drive(speed, turn))
    fun trick(name: String) = send("K,$name")

    private suspend fun write(c: BluetoothGattCharacteristic, bytes: ByteArray, ack: Boolean): Boolean = gattLock.withLock {
        val g = gatt ?: return@withLock false
        val type = if (ack) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val done = CompletableDeferred<Boolean>()
        writeAck = done
        val started = try {
            if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, bytes, type) == BluetoothStatusCodes.SUCCESS
            else legacyWrite(g, c, bytes, type)
        } catch (e: SecurityException) { false }
        if (!started) { writeAck = null; delay(20); return@withLock false }
        if (ack) withTimeoutOrNull(2000) { done.await() } ?: false
        else { withTimeoutOrNull(60) { done.await() }; true }
    }

    // ---------------- firmware update ----------------
    suspend fun updateFirmware(bin: ByteArray): OtaResult {
        val c = otaChar ?: return OtaResult.NotSupported
        val r = rx ?: return OtaResult.Failed("not connected")
        if (_conn.value != Conn.CONNECTED || _legacy.value) return OtaResult.NotSupported
        _ota.value = 0f
        try {
            try { gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) } catch (e: SecurityException) { }
            val md5 = MessageDigest.getInstance("MD5").digest(bin).joinToString("") { "%02x".format(it) }
            val ready = awaitLine({ it.startsWith("R,ota,") }, 15_000) { write(r, "U,${bin.size},$md5".toByteArray(), true) }
            if (ready != "R,ota,ready") return OtaResult.Failed(ready ?: "no answer")
            val chunk = (mtu - 3).coerceIn(20, 244)
            var off = 0
            while (off < bin.size) {
                if (_conn.value != Conn.CONNECTED) return OtaResult.Failed("link lost")
                val end = min(off + chunk, bin.size)
                if (!write(c, bin.copyOfRange(off, end), true)) {
                    write(r, "U,ABORT".toByteArray(), true)
                    return OtaResult.Failed("write failed at $off")
                }
                off = end
                _ota.value = off.toFloat() / bin.size
            }
            val done = awaitLine({ it.startsWith("R,ota,") }, 30_000) { write(r, "U,END".toByteArray(), true) }
            return if (done == "R,ota,ok") OtaResult.Ok else OtaResult.Failed(done ?: "no answer")
        } finally {
            _ota.value = null
            try { gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED) } catch (e: Exception) { }
        }
    }

    private suspend fun awaitLine(match: (String) -> Boolean, timeoutMs: Long, send: suspend () -> Unit): String? = coroutineScope {
        val waiter = async(start = CoroutineStart.UNDISPATCHED) { withTimeoutOrNull(timeoutMs) { lines.first(match) } }
        send()
        waiter.await()
    }

    // ---------------- GATT callbacks ----------------
    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                main.post { try { g.requestMtu(185) } catch (e: SecurityException) { } }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                try { g.close() } catch (e: SecurityException) { }
                if (gatt == g) { gatt = null; rx = null; otaChar = null }
                authed = false
                writeAck?.complete(false)
                main.removeCallbacks(linkTimeout)
                if (_conn.value != Conn.LOCKED) _conn.value = Conn.OFF
                scheduleRetry()
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, status: Int) {
            mtu = if (status == BluetoothGatt.GATT_SUCCESS) newMtu else 23
            main.post { try { g.discoverServices() } catch (e: SecurityException) { } }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val svc = g.getService(SVC) ?: run { try { g.disconnect() } catch (e: SecurityException) { }; return }
            rx = svc.getCharacteristic(RX)
            otaChar = svc.getCharacteristic(OTA)   // null on firmware 1.x
            val tx = svc.getCharacteristic(TX) ?: return
            try {
                g.setCharacteristicNotification(tx, true)
                val d = tx.getDescriptor(CCCD) ?: return
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                else legacyDescriptor(g, d)
            } catch (e: SecurityException) { }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            startAuth()
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            writeAck?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            handle(String(value))
        }

        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) { val v = c.value ?: return; handle(String(v)) }
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, bytes: ByteArray, type: Int): Boolean {
        c.writeType = type
        c.value = bytes
        return g.writeCharacteristic(c)
    }

    @Suppress("DEPRECATION")
    private fun legacyDescriptor(g: BluetoothGatt, d: BluetoothGattDescriptor) {
        d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        g.writeDescriptor(d)
    }

    // ---------------- owner code ----------------
    private fun startAuth() {
        val addr = address ?: return
        // Save a new code BEFORE sending it: if the robot accepts it but its answer is lost (link drop,
        // app closed), the phone still has the code next time instead of looking like a stranger.
        val code = settings.ownerCode(addr) ?: Protocol.newOwnerCode().also { settings.setOwnerCode(addr, it) }
        pendingCode = code
        scope.launch { rx?.let { write(it, "H,$code".toByteArray(), true) } }
    }

    private fun linkUp(addr: String) {
        authed = true
        retries = 0
        main.removeCallbacks(linkTimeout)
        settings.lastRobot = addr
        settings.lastRobotName = synchronized(devices) { names[addr] } ?: settings.lastRobotName
        _conn.value = Conn.CONNECTED
        send("Q")
    }

    private fun handle(raw: String) {
        val line = raw.trim()
        if (line.isEmpty()) return
        lines.tryEmit(line)
        val addr = address
        when {
            line.startsWith("T,") -> {
                Protocol.parseTelemetry(line, System.currentTimeMillis())?.let { _telem.value = it }
                // firmware 1.x streams telemetry without asking for a code
                if (!authed && _conn.value == Conn.CONNECTING && addr != null) { _legacy.value = true; linkUp(addr) }
            }
            line.startsWith("I,") -> { _info.value = Protocol.parseInfo(line); _reply.value = line }
            line.startsWith("R,auth,ok") -> if (addr != null) {
                pendingCode?.let { settings.setOwnerCode(addr, it) }
                linkUp(addr)
            }
            line == "R,auth,fail" || line == "R,auth,locked" -> {
                _active.value = false
                lockedAddress = addr
                _conn.value = Conn.LOCKED
            }
            line == "R,auth,need" -> Unit
            else -> _reply.value = line
        }
    }
}
