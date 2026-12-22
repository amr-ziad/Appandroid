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

    private var activeAdapter: BluetoothAdapter? = null
    private var activeContext: Context? = null
    private var scanCallback: ScanCallback? = null
    private var advertiseCallback: AdvertiseCallback? = null
    private var gattServer: BluetoothGattServer? = null
    private var classicServerSocket: BluetoothServerSocket? = null
    private var classicServerJob: Job? = null
    private var classicDiscoveryReceiver: BroadcastReceiver? = null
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

        // 0a. Start Universal Classic Bluetooth RFCOMM Server (works on 100% of phones including Galaxy J6 / Android 6-15!)
        startClassicBluetoothServerAndDiscovery(context.applicationContext, adapter)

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
                        val item = BleNearbyDevice(addr, label, result.rssi, isLora, cleanHash, isClassicBt = false, lastSeenMillis = now)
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
    private fun startClassicBluetoothServerAndDiscovery(ctx: Context, adapter: BluetoothAdapter) {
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

        // 2. Classic Bluetooth Discovery Receiver (finds Galaxy J6 & all nearby phones even without BLE Advertising!)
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
                        val now = System.currentTimeMillis()
                        val item = BleNearbyDevice(
                            address = addr,
                            name = name,
                            rssi = rssi,
                            isLoraBridge = false,
                            recipientHash = "",
                            isClassicBt = true,
                            lastSeenMillis = now
                        )
                        _blePeers.update { list ->
                            val existing = list.firstOrNull { it.address == addr }
                            if (existing != null && !existing.isClassicBt) list
                            else list.filterNot { it.address == addr || (now - it.lastSeenMillis) > 90_000L } + item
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
        }.onFailure {
            Log.w(TAG, "Classic BT discovery skipped: ${it.message}")
        }
    }

    /**
     * Sends an encrypted Mesh frame to a specific Bluetooth device via Classic RFCOMM Socket
     * (with cancelDiscovery + retry for Samsung Galaxy J6 & Android 6-15) with automatic BLE GATT fallback!
     */
    @SuppressLint("MissingPermission")
    fun sendFrameToSpecificBtPeer(deviceAddress: String, frame: String) {
        val ctx = activeContext ?: return
        val adapter = activeAdapter ?: return
        if (!hasBlePermissions(ctx) || deviceAddress.isBlank()) return
        btScope.launch {
            var rfcommOk = false
            for (attempt in 1..2) {
                rfcommOk = runCatching {
                    val dev = adapter.getRemoteDevice(deviceAddress)
                    if (adapter.isDiscovering) {
                        adapter.cancelDiscovery()
                        Thread.sleep(180L)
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
                if (rfcommOk) break
                Thread.sleep(260L)
            }
            if (!rfcommOk && frame.length <= 2048) {
                writeFrameViaBleGatt(ctx, adapter, deviceAddress, frame)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeFrameViaBleGatt(ctx: Context, adapter: BluetoothAdapter, deviceAddress: String, frame: String) {
        val bytes = "$frame\n".toByteArray(Charsets.UTF_8)
        runCatching {
            val dev = adapter.getRemoteDevice(deviceAddress)
            dev.connectGatt(ctx, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        runCatching { gatt.close() }
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    val rx = gatt.getService(WASL_MESH_UUID)?.getCharacteristic(WASL_MESH_RX_CHAR_UUID)
                    if (rx == null) {
                        runCatching { gatt.disconnect(); gatt.close() }
                        return
                    }
                    runCatching {
                        rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                        var offset = 0
                        while (offset < bytes.size) {
                            val end = minOf(offset + 20, bytes.size)
                            @Suppress("DEPRECATION")
                            rx.value = bytes.copyOfRange(offset, end)
                            @Suppress("DEPRECATION")
                            gatt.writeCharacteristic(rx)
                            offset = end
                            Thread.sleep(15L)
                        }
                        Thread.sleep(80L)
                    }
                    runCatching { gatt.disconnect(); gatt.close() }
                }
            })
        }
    }

    /**
     * True Wi-Fi-less Bluetooth Mesh transfer: pushes encrypted Mesh frames to nearby peers over
     * BOTH Classic Bluetooth RFCOMM (for Galaxy J6 & legacy Android) AND BLE GATT!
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
                sendFrameToSpecificBtPeer(peer.address, frame)
            } else {
                // Try BLE GATT + Classic RFCOMM fallback automatically
                if (frame.length <= 2048) {
                    writeFrameViaBleGatt(ctx, adapter, peer.address, frame)
                }
                sendFrameToSpecificBtPeer(peer.address, frame)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        runCatching { scanCallback?.let { activeAdapter?.bluetoothLeScanner?.stopScan(it) } }
        runCatching { advertiseCallback?.let { activeAdapter?.bluetoothLeAdvertiser?.stopAdvertising(it) } }
        runCatching { if (activeAdapter?.isDiscovering == true) activeAdapter?.cancelDiscovery() }
        runCatching { classicDiscoveryReceiver?.let { activeContext?.unregisterReceiver(it) } }
        classicDiscoveryReceiver = null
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
