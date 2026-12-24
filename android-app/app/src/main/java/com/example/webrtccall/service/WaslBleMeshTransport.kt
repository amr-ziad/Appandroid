package com.example.webrtccall.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class BleNearbyDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val isLoraBridge: Boolean,
    val recipientHash: String = "",
    val isClassicBt: Boolean = false,
    val hasWaslApp: Boolean = false,
    val isProbingWasl: Boolean = false,
    val estimatedMeters: Float = 0f,
    val lastSeenMillis: Long = System.currentTimeMillis()
)

/**
 * Dual-purpose Bluetooth Low Energy transport for Wasl Offline Mesh:
 * 1) BLE Peer Discovery (Wasl Service UUID) — discovers nearby Wasl phones without Wi-Fi.
 * 2) LoRa / Meshtastic BLE GATT Bridge (Nordic UART Service NUS) — connects to Heltec V3 /
 *    LILYGO T-Beam / RAK LoRa radios to relay encrypted Wasl Mesh packets 5-30 km off-grid!
 */
object WaslBleMeshTransport {

    private const val TAG = "WaslBleMesh"

    // Wasl Mesh BLE discovery + GATT + Classic Bluetooth RFCOMM UUIDs (works on Android 6-15 & Galaxy J6!)
    val WASL_MESH_UUID: UUID = UUID.fromString("a7e40001-7761-736c-6d65-736800000001")
    val WASL_MESH_RX_CHAR_UUID: UUID = UUID.fromString("a7e40002-7761-736c-6d65-736800000001")
    val WASL_CLASSIC_RFCOMM_UUID: UUID = UUID.fromString("a7e40003-7761-736c-6d65-736800000001")
    private const val WASL_BLE_MFG_ID = 0x5753 // "WS" manufacturer data tag for compact hash + name

    // Standard Nordic UART Service (NUS) used by LoRa BLE bridges (Heltec / T-Beam / RAK)
    val LORA_NUS_SERVICE_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    private val LORA_NUS_RX_CHAR_UUID: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    private val LORA_NUS_TX_CHAR_UUID: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private val _blePeers = MutableStateFlow<List<BleNearbyDevice>>(emptyList())
    val blePeers: StateFlow<List<BleNearbyDevice>> = _blePeers.asStateFlow()

    private val _connectedLoraName = MutableStateFlow<String?>(null)
    val connectedLoraName: StateFlow<String?> = _connectedLoraName.asStateFlow()

    private val _bleStatus = MutableStateFlow("غير نشط")
    val bleStatus: StateFlow<String> = _bleStatus.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(true)
    val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

    private val _isLocationEnabled = MutableStateFlow(true)
    val isLocationEnabled: StateFlow<Boolean> = _isLocationEnabled.asStateFlow()

    private var hardwareStateReceiver: BroadcastReceiver? = null
    private var onAutoResumeBtCallback: (() -> Unit)? = null

    private var activeAdapter: BluetoothAdapter? = null
    private var activeContext: Context? = null
    private var scanCallback: ScanCallback? = null
    private var advertiseCallback: AdvertiseCallback? = null
    private var gattServer: BluetoothGattServer? = null
    private var classicServerSocket: BluetoothServerSocket? = null
    private var classicServerJob: Job? = null
    private var classicDiscoveryReceiver: BroadcastReceiver? = null
    private var sdpUuidReceiver: BroadcastReceiver? = null
    private val btScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loraGatt: BluetoothGatt? = null
    private var loraRxChar: BluetoothGattCharacteristic? = null
    private var onIncomingFrame: ((String) -> Unit)? = null
    private var onBlePeerFound: ((BleNearbyDevice) -> Unit)? = null
    private val rxLineBuffer = StringBuilder()
    private val perPeerBleRxBuffers = ConcurrentHashMap<String, StringBuilder>()
    private val blePeerTxLastMillis = ConcurrentHashMap<String, Long>()

    fun hasBlePermissions(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isLocationEnabledForLegacyScan(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return true
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@runCatching true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lm.isLocationEnabled
            } else {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        }.getOrDefault(true)
    }

    /**
     * Real-Time Hardware State Watcher:
     * Instantly detects when Bluetooth or GPS/Location is turned ON or OFF and notifies the UI
     * + auto-restarts BLE/RFCOMM discovery the millisecond Bluetooth turns back ON!
     */
    fun startHardwareStateWatcher(context: Context, onBluetoothTurnedOn: (() -> Unit)? = null) {
        val ctx = context.applicationContext
        if (onBluetoothTurnedOn != null) onAutoResumeBtCallback = onBluetoothTurnedOn
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btOn = bm?.adapter?.isEnabled == true
        _isBluetoothEnabled.value = btOn
        _isLocationEnabled.value = isLocationEnabledForLegacyScan(ctx)
        if (!btOn) {
            _bleStatus.value = "البلوتوث مغلق — فعّله للتواصل القريب"
        }
        if (hardwareStateReceiver != null) return
        val rcv = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                        when (state) {
                            BluetoothAdapter.STATE_ON -> {
                                _isBluetoothEnabled.value = true
                                _bleStatus.value = "تم تشغيل البلوتوث — جارٍ التنشيط..."
                                onAutoResumeBtCallback?.invoke()
                            }
                            BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> {
                                _isBluetoothEnabled.value = false
                                _blePeers.value = emptyList()
                                _bleStatus.value = "البلوتوث مغلق — فعّله للتواصل القريب"
                            }
                        }
                    }
                    LocationManager.PROVIDERS_CHANGED_ACTION -> {
                        val locOn = isLocationEnabledForLegacyScan(ctx)
                        _isLocationEnabled.value = locOn
                        if (locOn && _isBluetoothEnabled.value) {
                            onAutoResumeBtCallback?.invoke()
                        }
                    }
                }
            }
        }
        hardwareStateReceiver = rcv
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(rcv, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                ctx.registerReceiver(rcv, filter)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        context: Context,
        myRecipientHashHex: String = "",
        myDisplayName: String = "",
        onPeerDiscovered: ((BleNearbyDevice) -> Unit)? = null,
        onFrameReceived: (String) -> Unit
    ) {
        onIncomingFrame = onFrameReceived
        onBlePeerFound = onPeerDiscovered
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _bleStatus.value = "البلوتوث مغلق"
            return
        }
        if (!hasBlePermissions(context)) {
            _bleStatus.value = "يلزم إذن البلوتوث / الموقع"
            return
        }
        activeAdapter = adapter
        activeContext = context.applicationContext
        _bleStatus.value = "يبحث عبر البلوتوث (BLE + كلاسيكي)..."

        // 0a. Start Universal Classic Bluetooth RFCOMM Server + load already-paired devices
        //     (NOTE: We do NOT auto-call adapter.startDiscovery() here because 12s Classic Inquiry
        //      starves the BLE scanner on Galaxy J6 / Exynos 7870 combo chips!)
        startClassicBluetoothServerAndPairedPeers(context.applicationContext, adapter)

        // 0b. Start BLE GATT Server so nearby Wasl phones can push encrypted Mesh frames with ZERO Wi-Fi!
        runCatching {
            val server = bm.openGattServer(context.applicationContext, object : BluetoothGattServerCallback() {
                override fun onCharacteristicWriteRequest(
                    device: BluetoothDevice?,
                    requestId: Int,
                    characteristic: BluetoothGattCharacteristic?,
                    preparedWrite: Boolean,
                    responseNeeded: Boolean,
                    offset: Int,
                    value: ByteArray?
                ) {
                    if (characteristic?.uuid == WASL_MESH_RX_CHAR_UUID && value != null) {
                        val addr = device?.address ?: "ble_unknown"
                        val chunk = String(value, Charsets.UTF_8)
                        val buf = perPeerBleRxBuffers.getOrPut(addr) { StringBuilder() }
                        synchronized(buf) {
                            buf.append(chunk)
                            if (buf.length > 65_536) buf.clear()
                            while (true) {
                                val nl = buf.indexOf("\n")
                                if (nl < 0) break
                                val line = buf.substring(0, nl).trim()
                                buf.delete(0, nl + 1)
                                if (line.isNotBlank()) onIncomingFrame?.invoke(line)
                            }
                        }
                    }
                    if (responseNeeded && device != null) {
                        runCatching { gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null) }
                    }
                }
            })
            if (server != null) {
                val service = BluetoothGattService(WASL_MESH_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
                val rxChar = BluetoothGattCharacteristic(
                    WASL_MESH_RX_CHAR_UUID,
                    BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                    BluetoothGattCharacteristic.PERMISSION_WRITE
                )
                service.addCharacteristic(rxChar)
                server.addService(service)
                gattServer = server
            }
        }.onFailure {
            Log.w(TAG, "BLE GATT server init skipped: ${it.message}")
        }

        // 1. Start BLE Advertiser:
        //    - Primary packet: ONLY 128-bit WASL_MESH_UUID (21 bytes <= 31-byte BLE legacy limit!)
        //    - Scan Response: Manufacturer Data 0x5753 = [8-byte hash + up to 14-byte UTF-8 name] (<= 26 bytes!)
        runCatching {
            val canAdv = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
            val advertiser = adapter.bluetoothLeAdvertiser
            if (canAdv && advertiser != null) {
                val settings = AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                    .setConnectable(true)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                    .build()
                val advertiseData = AdvertiseData.Builder()
                    .addServiceUuid(ParcelUuid(WASL_MESH_UUID))
                    .setIncludeDeviceName(false)
                    .build()
                val hashBytes = hexToBytes8(myRecipientHashHex) ?: ByteArray(8)
                val nameBytes = safeUtf8Prefix(myDisplayName.trim(), 14)
                val mfgPayload = hashBytes + nameBytes
                val scanResponse = AdvertiseData.Builder()
                    .addManufacturerData(WASL_BLE_MFG_ID, mfgPayload)
                    .setIncludeDeviceName(false)
                    .build()
                val cb = object : AdvertiseCallback() {
                    override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                        _bleStatus.value = "بلوتوث نشط (BLE + كلاسيكي ✓)"
                        Log.d(TAG, "BLE Mesh advertising active")
                    }
                    override fun onStartFailure(errorCode: Int) {
                        _bleStatus.value = "بلوتوث كلاسيكي + مسح BLE ✓"
                        Log.w(TAG, "BLE advertise fallback to classic: $errorCode")
                    }
                }
                advertiseCallback = cb
                advertiser.startAdvertising(settings, advertiseData, scanResponse, cb)
            } else {
                // Galaxy J6 & devices without BLE Peripheral hardware automatically run Classic Bluetooth RFCOMM + BLE Scan!
                _bleStatus.value = "بلوتوث كلاسيكي + مسح BLE ✓ (توافق شامل)"
            }
        }

        // 2. Start Unfiltered Software-Matched BLE Scanner (bypasses Samsung/Xiaomi/MediaTek 128-bit ScanFilter bugs!)
        runCatching {
            val scanner = adapter.bluetoothLeScanner ?: return@runCatching
            val scanSettings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            val handleResult: (ScanResult) -> Unit = { result ->
                val dev = result.device
                val addr = dev?.address
                val record = result.scanRecord
                if (!addr.isNullOrBlank() && record != null) {
                    val uuids = record.serviceUuids.orEmpty().map { it.uuid }
                    val mfgData = record.getManufacturerSpecificData(WASL_BLE_MFG_ID)
                    val isWasl = WASL_MESH_UUID in uuids || mfgData != null
                    val isLora = LORA_NUS_SERVICE_UUID in uuids ||
                        (dev.name?.contains("LoRa", ignoreCase = true) == true) ||
                        (dev.name?.contains("Meshtastic", ignoreCase = true) == true) ||
                        (dev.name?.contains("Heltec", ignoreCase = true) == true)
                    if (isWasl || isLora) {
                        val peerHash = if (mfgData != null && mfgData.size >= 8) {
                            mfgData.take(8).joinToString("") { "%02x".format(it) }
                        } else {
                            ""
                        }
                        val embeddedName = if (mfgData != null && mfgData.size > 8) {
                            runCatching { String(mfgData.copyOfRange(8, mfgData.size), Charsets.UTF_8).trim() }.getOrDefault("")
                        } else {
                            ""
                        }
                        val label = embeddedName.ifBlank {
                            dev.name?.takeIf { it.isNotBlank() }
                                ?: if (isLora) "جهاز LoRa ($addr)"
                                else if (peerHash.length >= 6 && peerHash != "0000000000000000") "مستخدم وَصل (${peerHash.take(6)})"
                                else "هاتف وَصل قريب (BLE)"
                        }
                        val now = System.currentTimeMillis()
                        val cleanHash = if (peerHash == "0000000000000000") "" else peerHash
                        val distM = estimateDistanceMeters(result.rssi)
                        val item = BleNearbyDevice(
                            address = addr,
                            name = label,
                            rssi = result.rssi,
                            isLoraBridge = isLora,
                            recipientHash = cleanHash,
                            isClassicBt = false,
                            hasWaslApp = isWasl,
                            isProbingWasl = false,
                            estimatedMeters = distM,
                            lastSeenMillis = now
                        )
                        _blePeers.update { list ->
                            list.filterNot { it.address == addr || (now - it.lastSeenMillis) > 45_000L } + item
                        }
                        onBlePeerFound?.invoke(item)
                    }
                }
            }
            val cb = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult?) {
                    if (result != null) handleResult(result)
                }
                override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                    results?.forEach { handleResult(it) }
                }
                override fun onScanFailed(errorCode: Int) {
                    _bleStatus.value = "فشل مسح BLE (كود $errorCode — فعّل الموقع والبلوتوث)"
                    Log.w(TAG, "BLE scan onScanFailed: $errorCode")
                }
            }
            scanCallback = cb
            scanner.startScan(null, scanSettings, cb)
        }.onFailure {
            _bleStatus.value = "تعذّر مسح BLE: ${it.message}"
            Log.w(TAG, "BLE scan failed: ${it.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToLoraBridge(context: Context, deviceAddress: String) {
        if (!hasBlePermissions(context)) return
        val dev: BluetoothDevice = activeAdapter?.getRemoteDevice(deviceAddress) ?: return
        disconnectLora()
        _bleStatus.value = "جارٍ الربط بجهاز LoRa..."
        loraGatt = dev.connectGatt(context.applicationContext, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    _connectedLoraName.value = dev.name ?: "جسر LoRa ($deviceAddress)"
                    _bleStatus.value = "متصل بجسر LoRa ✓"
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    _connectedLoraName.value = null
                    loraRxChar = null
                    _bleStatus.value = "انقطع الاتصال بجسر LoRa"
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val svc = gatt.getService(LORA_NUS_SERVICE_UUID) ?: return
                loraRxChar = svc.getCharacteristic(LORA_NUS_RX_CHAR_UUID)
                val txChar = svc.getCharacteristic(LORA_NUS_TX_CHAR_UUID) ?: return
                gatt.setCharacteristicNotification(txChar, true)
                txChar.getDescriptor(CCCD_UUID)?.let { desc ->
                    @Suppress("DEPRECATION")
                    desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(desc)
                }
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                val chunk = characteristic.value?.toString(Charsets.UTF_8) ?: return
                rxLineBuffer.append(chunk)
                while (true) {
                    val nl = rxLineBuffer.indexOf("\n")
                    if (nl < 0) break
                    val line = rxLineBuffer.substring(0, nl).trim()
                    rxLineBuffer.delete(0, nl + 1)
                    if (line.isNotBlank()) onIncomingFrame?.invoke(line)
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun sendFrameOverLora(frame: String): Boolean {
        val gatt = loraGatt ?: return false
        val rx = loraRxChar ?: return false
        return runCatching {
            val bytes = "$frame\n".toByteArray(Charsets.UTF_8)
            // Chunk to 20-byte BLE MTU packets safely
            var offset = 0
            while (offset < bytes.size) {
                val end = minOf(offset + 20, bytes.size)
                val slice = bytes.copyOfRange(offset, end)
                @Suppress("DEPRECATION")
                rx.value = slice
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(rx)
                offset = end
            }
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun disconnectLora() {
        runCatching { loraGatt?.disconnect() }
        runCatching { loraGatt?.close() }
        loraGatt = null
        loraRxChar = null
        _connectedLoraName.value = null
    }

    @SuppressLint("MissingPermission")
    private fun startClassicBluetoothServerAndPairedPeers(ctx: Context, adapter: BluetoothAdapter) {
        // 1. Insecure RFCOMM Server Socket (works on Galaxy J6 / Bluetooth 2.1 - 5.4 without pairing PIN!)
        classicServerJob?.cancel()
        classicServerJob = btScope.launch {
            runCatching {
                val server = adapter.listenUsingInsecureRfcommWithServiceRecord("WaslOfflineMesh", WASL_CLASSIC_RFCOMM_UUID)
                classicServerSocket = server
                while (isActive) {
                    val sock = server.accept() ?: break
                    launch {
                        runCatching {
                            sock.use { s ->
                                BufferedReader(InputStreamReader(s.inputStream, Charsets.UTF_8)).use { reader ->
                                    var line = reader.readLine()
                                    while (line != null) {
                                        if (line.isNotBlank()) onIncomingFrame?.invoke(line.trim())
                                        line = reader.readLine()
                                    }
                                }
                            }
                        }
                    }
                }
            }.onFailure {
                Log.d(TAG, "Classic BT RFCOMM server stopped: ${it.message}")
            }
        }

        // 2. Register SDP UUID receiver so Classic BT devices (like Galaxy J6) are verified for WASL_CLASSIC_RFCOMM_UUID!
        runCatching {
            sdpUuidReceiver?.let { ctx.unregisterReceiver(it) }
            val uuidRcv = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    if (intent?.action == BluetoothDevice.ACTION_UUID) {
                        @Suppress("DEPRECATION")
                        val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
                        val addr = dev.address ?: return
                        @Suppress("DEPRECATION")
                        val parcelUuids = intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID)
                        val hasWasl = parcelUuids?.any { (it as? ParcelUuid)?.uuid == WASL_CLASSIC_RFCOMM_UUID } == true
                        _blePeers.update { list ->
                            list.map { p ->
                                if (p.address == addr) p.copy(hasWaslApp = p.hasWaslApp || hasWasl, isProbingWasl = false)
                                else p
                            }
                        }
                    }
                }
            }
            sdpUuidReceiver = uuidRcv
            val f = IntentFilter(BluetoothDevice.ACTION_UUID)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(uuidRcv, f, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                ctx.registerReceiver(uuidRcv, f)
            }
        }

        // 3. Include paired (bonded) Android phones immediately & probe SDP for Wasl presence
        runCatching {
            val now = System.currentTimeMillis()
            adapter.bondedDevices.orEmpty().forEach { dev ->
                val addr = dev.address ?: return@forEach
                val name = dev.name?.takeIf { it.isNotBlank() } ?: "جهاز مقترن ($addr)"
                val cachedHasWasl = dev.uuids?.any { it.uuid == WASL_CLASSIC_RFCOMM_UUID } == true
                if (!cachedHasWasl) {
                    runCatching { dev.fetchUuidsWithSdp() }
                }
                val item = BleNearbyDevice(
                    address = addr,
                    name = name,
                    rssi = -60,
                    isLoraBridge = false,
                    recipientHash = "",
                    isClassicBt = true,
                    hasWaslApp = cachedHasWasl,
                    isProbingWasl = !cachedHasWasl,
                    estimatedMeters = estimateDistanceMeters(-60),
                    lastSeenMillis = now
                )
                _blePeers.update { list ->
                    if (list.any { it.address == addr }) list else list + item
                }
            }
        }
    }

    /**
     * Manual 1-tap Classic Bluetooth Discovery for legacy devices (like Galaxy J6) when unpaired.
     */
    @SuppressLint("MissingPermission")
    fun triggerLegacyClassicDiscovery(context: Context) {
        val ctx = context.applicationContext
        val adapter = activeAdapter ?: return
        if (!hasBlePermissions(ctx)) return
        runCatching {
            classicDiscoveryReceiver?.let { ctx.unregisterReceiver(it) }
            val rcv = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    if (intent?.action == BluetoothDevice.ACTION_FOUND) {
                        @Suppress("DEPRECATION")
                        val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
                        val addr = dev.address ?: return
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, (-65).toShort()).toInt()
                        val name = dev.name?.takeIf { it.isNotBlank() } ?: "هاتف قريب ($addr)"
                        val cachedHasWasl = dev.uuids?.any { it.uuid == WASL_CLASSIC_RFCOMM_UUID } == true
                        if (!cachedHasWasl) {
                            runCatching { dev.fetchUuidsWithSdp() }
                        }
                        val now = System.currentTimeMillis()
                        val item = BleNearbyDevice(
                            address = addr,
                            name = name,
                            rssi = rssi,
                            isLoraBridge = false,
                            recipientHash = "",
                            isClassicBt = true,
                            hasWaslApp = cachedHasWasl,
                            isProbingWasl = !cachedHasWasl,
                            estimatedMeters = estimateDistanceMeters(rssi),
                            lastSeenMillis = now
                        )
                        _blePeers.update { list ->
                            val existing = list.firstOrNull { it.address == addr }
                            if (existing != null && !existing.isClassicBt) list
                            else list.filterNot { it.address == addr } + item
                        }
                        onBlePeerFound?.invoke(item)
                    }
                }
            }
            classicDiscoveryReceiver = rcv
            val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(rcv, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                ctx.registerReceiver(rcv, filter)
            }
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
            _bleStatus.value = "يبحث بالبلوتوث الكلاسيكي (12 ثانية)..."
        }
    }

    /**
     * Sends an encrypted Mesh frame to a specific Bluetooth device:
     * - Classic BT peer -> Insecure RFCOMM Socket (with retry)
     * - BLE peer -> High-MTU (512B) Sequential GATT Write Queue (waits for onCharacteristicWrite!)
     */
    @SuppressLint("MissingPermission")
    fun sendFrameToSpecificBtPeer(deviceAddress: String, frame: String) {
        val ctx = activeContext ?: return
        val adapter = activeAdapter ?: return
        if (!hasBlePermissions(ctx) || deviceAddress.isBlank()) return
        val peerInfo = _blePeers.value.firstOrNull { it.address == deviceAddress }
        if (peerInfo?.isClassicBt == true) {
            sendFrameOverClassicRfcomm(adapter, deviceAddress, frame)
        } else {
            // BLE Random MAC: NEVER waste 6s on Classic RFCOMM — go straight to Sequential MTU-512 BLE GATT!
            writeFrameViaBleGattSequential(ctx, adapter, deviceAddress, frame)
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendFrameOverClassicRfcomm(adapter: BluetoothAdapter, deviceAddress: String, frame: String) {
        btScope.launch {
            for (attempt in 1..2) {
                val ok = runCatching {
                    val dev = adapter.getRemoteDevice(deviceAddress)
                    if (adapter.isDiscovering) {
                        adapter.cancelDiscovery()
                        Thread.sleep(150L)
                    }
                    dev.createInsecureRfcommSocketToServiceRecord(WASL_CLASSIC_RFCOMM_UUID).use { sock ->
                        sock.connect()
                        OutputStreamWriter(sock.outputStream, Charsets.UTF_8).use { w ->
                            w.write(frame)
                            w.write("\n")
                            w.flush()
                        }
                        Thread.sleep(120L)
                    }
                    true
                }.getOrDefault(false)
                if (ok) break
                Thread.sleep(250L)
            }
        }
    }

    /**
     * Reliable Sequential BLE GATT Writer:
     * 1) Requests MTU = 512 (so most encrypted messages fit in 1-2 packets instead of 25!)
     * 2) Writes chunk N ONLY after onCharacteristicWrite confirms chunk N-1 (ZERO dropped chunks!)
     */
    @SuppressLint("MissingPermission")
    private fun writeFrameViaBleGattSequential(ctx: Context, adapter: BluetoothAdapter, deviceAddress: String, frame: String) {
        val bytes = "$frame\n".toByteArray(Charsets.UTF_8)
        runCatching {
            val dev = adapter.getRemoteDevice(deviceAddress)
            dev.connectGatt(ctx, false, object : BluetoothGattCallback() {
                private var negotiatedChunkSize = 20
                private var offset = 0
                private var rxChar: BluetoothGattCharacteristic? = null

                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        if (!gatt.requestMtu(512)) {
                            gatt.discoverServices()
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        runCatching { gatt.close() }
                    }
                }

                override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                    negotiatedChunkSize = (mtu - 3).coerceIn(20, 500)
                    gatt.discoverServices()
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    val rx = gatt.getService(WASL_MESH_UUID)?.getCharacteristic(WASL_MESH_RX_CHAR_UUID)
                    if (rx == null) {
                        runCatching { gatt.disconnect(); gatt.close() }
                        return
                    }
                    rxChar = rx
                    rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    writeNextChunk(gatt)
                }

                override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS && offset < bytes.size) {
                        writeNextChunk(gatt)
                    } else {
                        runCatching { gatt.disconnect(); gatt.close() }
                    }
                }

                private fun writeNextChunk(gatt: BluetoothGatt) {
                    val rx = rxChar ?: return
                    if (offset >= bytes.size) {
                        runCatching { gatt.disconnect(); gatt.close() }
                        return
                    }
                    val end = minOf(offset + negotiatedChunkSize, bytes.size)
                    val slice = bytes.copyOfRange(offset, end)
                    offset = end
                    @Suppress("DEPRECATION")
                    rx.value = slice
                    @Suppress("DEPRECATION")
                    val started = gatt.writeCharacteristic(rx)
                    if (!started) {
                        runCatching { gatt.disconnect(); gatt.close() }
                    }
                }
            }, BluetoothDevice.TRANSPORT_LE)
        }
    }

    /**
     * True Wi-Fi-less Bluetooth Mesh transfer: pushes encrypted Mesh frames to nearby peers over
     * BOTH Classic Bluetooth RFCOMM (paired/legacy) AND Sequential High-MTU BLE GATT!
     */
    @SuppressLint("MissingPermission")
    fun broadcastFrameOverBlePeers(frame: String) {
        val ctx = activeContext ?: return
        val adapter = activeAdapter ?: return
        if (!hasBlePermissions(ctx)) return
        val now = System.currentTimeMillis()
        val targets = _blePeers.value
            .filter { !it.isLoraBridge && (now - it.lastSeenMillis) <= 90_000L }
            .sortedByDescending { it.rssi }
            .take(4)

        targets.forEach { peer ->
            val lastTx = blePeerTxLastMillis[peer.address] ?: 0L
            if (now - lastTx < 700L) return@forEach
            blePeerTxLastMillis[peer.address] = now

            if (peer.isClassicBt) {
                sendFrameOverClassicRfcomm(adapter, peer.address, frame)
            } else if (frame.length <= 4096) {
                writeFrameViaBleGattSequential(ctx, adapter, peer.address, frame)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        runCatching { scanCallback?.let { activeAdapter?.bluetoothLeScanner?.stopScan(it) } }
        runCatching { advertiseCallback?.let { activeAdapter?.bluetoothLeAdvertiser?.stopAdvertising(it) } }
        runCatching { if (activeAdapter?.isDiscovering == true) activeAdapter?.cancelDiscovery() }
        runCatching { classicDiscoveryReceiver?.let { activeContext?.unregisterReceiver(it) } }
        runCatching { sdpUuidReceiver?.let { activeContext?.unregisterReceiver(it) } }
        classicDiscoveryReceiver = null
        sdpUuidReceiver = null
        classicServerJob?.cancel(); classicServerJob = null
        runCatching { classicServerSocket?.close() }; classicServerSocket = null
        runCatching { gattServer?.close() }
        gattServer = null
        perPeerBleRxBuffers.clear()
        blePeerTxLastMillis.clear()
        scanCallback = null
        advertiseCallback = null
        disconnectLora()
        _blePeers.value = emptyList()
        _bleStatus.value = "غير نشط"
    }

    /**
     * Log-Distance Path Loss Model for realistic indoor/outdoor distance estimation in meters:
     * d = 10 ^ ((txPower - rssi) / (10 * n)), txPower = -59 dBm at 1m, n = 2.4.
     */
    fun estimateDistanceMeters(rssi: Int, txPowerDbm: Int = -59, pathLossExponent: Double = 2.4): Float {
        if (rssi >= 0 || rssi < -115) return 0f
        val exp = (txPowerDbm - rssi).toDouble() / (10.0 * pathLossExponent)
        val meters = Math.pow(10.0, exp).toFloat()
        return meters.coerceIn(0.5f, 60f)
    }

    private fun safeUtf8Prefix(text: String, maxBytes: Int): ByteArray {
        val sb = StringBuilder()
        var used = 0
        for (ch in text) {
            val len = ch.toString().toByteArray(Charsets.UTF_8).size
            if (used + len > maxBytes) break
            sb.append(ch)
            used += len
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun hexToBytes8(hex: String): ByteArray? {
        val clean = hex.trim()
        if (clean.length != 16) return null
        return runCatching {
            ByteArray(8) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        }.getOrNull()
    }
}
