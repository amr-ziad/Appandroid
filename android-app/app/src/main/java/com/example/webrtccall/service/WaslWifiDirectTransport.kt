package com.example.webrtccall.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WifiDirectPeerItem(
    val deviceName: String,
    val deviceAddress: String,
    val statusLabel: String
)

/**
 * Android built-in Wi-Fi Direct (WifiP2pManager) peer discovery engine for Wasl Offline Mesh.
 * Enables direct phone-to-phone discovery (150-200m range) without any router or Hotspot.
 */
object WaslWifiDirectTransport {

    private const val TAG = "WaslWifiDirect"

    private var manager: WifiP2pManager? = null
    private var channel: WifiP2pManager.Channel? = null
    private var receiver: BroadcastReceiver? = null
    private var appContext: Context? = null

    private val _peers = MutableStateFlow<List<WifiDirectPeerItem>>(emptyList())
    val peers: StateFlow<List<WifiDirectPeerItem>> = _peers.asStateFlow()

    private val _status = MutableStateFlow("غير نشط")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _connectedGroupOwnerIp = MutableStateFlow<String?>(null)
    val connectedGroupOwnerIp: StateFlow<String?> = _connectedGroupOwnerIp.asStateFlow()

    private var onGroupOwnerConnected: ((String) -> Unit)? = null

    fun hasPermissions(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun start(context: Context, onPeerIpReady: ((String) -> Unit)? = null) {
        val ctx = context.applicationContext
        appContext = ctx
        onGroupOwnerConnected = onPeerIpReady
        if (!hasPermissions(ctx)) {
            _status.value = "يلزم إذن الأجهزة القريبة"
            return
        }
        runCatching {
            val mgr = ctx.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager ?: run {
                _status.value = "غير مدعوم على هذا الجهاز"
                return
            }
            val ch = mgr.initialize(ctx, Looper.getMainLooper(), null)
            manager = mgr
            channel = ch

            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            }
            val rcv = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    when (intent?.action) {
                        WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                            mgr.requestPeers(ch) { list ->
                                val items = list.deviceList.map { d ->
                                    WifiDirectPeerItem(
                                        deviceName = d.deviceName.ifBlank { "جهاز Wi-Fi Direct" },
                                        deviceAddress = d.deviceAddress.orEmpty(),
                                        statusLabel = mapStatus(d.status)
                                    )
                                }
                                _peers.value = items
                            }
                        }
                        WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                            mgr.requestConnectionInfo(ch) { info ->
                                val ownerIp = info?.groupOwnerAddress?.hostAddress
                                if (info?.groupFormed == true && !ownerIp.isNullOrBlank()) {
                                    _connectedGroupOwnerIp.value = ownerIp
                                    _status.value = if (info.isGroupOwner) {
                                        "متصل Wi-Fi Direct (مضيف ✓)"
                                    } else {
                                        "متصل Wi-Fi Direct ($ownerIp ✓)"
                                    }
                                    if (!info.isGroupOwner) {
                                        onGroupOwnerConnected?.invoke(ownerIp)
                                    }
                                } else {
                                    _connectedGroupOwnerIp.value = null
                                }
                            }
                        }
                        WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                            val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                            if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED) {
                                _status.value = "الواي فاي مغلق"
                            }
                        }
                    }
                }
            }
            receiver = rcv
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(rcv, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                ctx.registerReceiver(rcv, filter)
            }

            mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _status.value = "يبحث عبر Wi-Fi Direct ✓"
                }
                override fun onFailure(reason: Int) {
                    _status.value = "Wi-Fi Direct غير متاح حاليًا"
                    Log.w(TAG, "Wi-Fi Direct discoverPeers failed: $reason")
                }
            })
        }.onFailure {
            _status.value = "تعذّر تشغيل Wi-Fi Direct"
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(deviceAddress: String) {
        val mgr = manager ?: return
        val ch = channel ?: return
        val ctx = appContext ?: return
        if (!hasPermissions(ctx) || deviceAddress.isBlank()) return
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
        }
        _status.value = "جارٍ الربط عبر Wi-Fi Direct..."
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _status.value = "تم إرسال طلب الربط Wi-Fi Direct ✓"
            }
            override fun onFailure(reason: Int) {
                _status.value = "تعذّر الربط عبر Wi-Fi Direct ($reason)"
                Log.w(TAG, "Wi-Fi Direct connect failed: $reason")
            }
        })
    }

    fun stop() {
        runCatching {
            val mgr = manager
            val ch = channel
            if (mgr != null && ch != null) {
                mgr.stopPeerDiscovery(ch, null)
            }
        }
        runCatching {
            receiver?.let { appContext?.unregisterReceiver(it) }
        }
        receiver = null
        channel = null
        manager = null
        onGroupOwnerConnected = null
        _connectedGroupOwnerIp.value = null
        _peers.value = emptyList()
        _status.value = "غير نشط"
    }

    private fun mapStatus(status: Int): String = when (status) {
        WifiP2pDevice.CONNECTED -> "متصل"
        WifiP2pDevice.INVITED -> "مدعو"
        WifiP2pDevice.AVAILABLE -> "متاح قريبًا"
        else -> "غير متاح"
    }
}
