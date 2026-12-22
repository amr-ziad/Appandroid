package com.example.webrtccall.security

import android.content.Context
import android.util.Base64
import org.json.JSONObject

/**
 * Hardware-encrypted persistent session store for Signal-style Double Ratchet V4 states.
 * All root keys, chain keys, and ephemeral ratchet keys are encrypted at rest via AndroidKeyStore AES-256-GCM.
 */
class WaslDoubleRatchetStore(context: Context) {

    private val prefs: android.content.SharedPreferences =
        EncryptedPrefsWrapper(context.applicationContext, "wasl_double_ratchet_sessions")

    fun saveSession(peerKey: String, state: WaslDoubleRatchetEngine.RatchetState) {
        val obj = JSONObject().apply {
            put("rk", Base64.encodeToString(state.rootKey, Base64.NO_WRAP))
            state.sendChainKey?.let { put("sck", Base64.encodeToString(it, Base64.NO_WRAP)) }
            state.recvChainKey?.let { put("rck", Base64.encodeToString(it, Base64.NO_WRAP)) }
            put("myPriv", Base64.encodeToString(state.myDhPrivateKeyBytes, Base64.NO_WRAP))
            put("myPub", Base64.encodeToString(state.myDhPublicKeyBytes, Base64.NO_WRAP))
            state.peerDhPublicKeyBytes?.let { put("peerPub", Base64.encodeToString(it, Base64.NO_WRAP)) }
            put("sn", state.sendMessageNumber)
            put("rn", state.recvMessageNumber)
        }
        prefs.edit().putString("dr_$peerKey", obj.toString()).apply()
    }

    fun loadSession(peerKey: String): WaslDoubleRatchetEngine.RatchetState? {
        val raw = prefs.getString("dr_$peerKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            WaslDoubleRatchetEngine.RatchetState(
                rootKey = Base64.decode(obj.getString("rk"), Base64.NO_WRAP),
                sendChainKey = obj.optString("sck").takeIf { it.isNotBlank() }?.let { Base64.decode(it, Base64.NO_WRAP) },
                recvChainKey = obj.optString("rck").takeIf { it.isNotBlank() }?.let { Base64.decode(it, Base64.NO_WRAP) },
                myDhPrivateKeyBytes = Base64.decode(obj.getString("myPriv"), Base64.NO_WRAP),
                myDhPublicKeyBytes = Base64.decode(obj.getString("myPub"), Base64.NO_WRAP),
                peerDhPublicKeyBytes = obj.optString("peerPub").takeIf { it.isNotBlank() }?.let { Base64.decode(it, Base64.NO_WRAP) },
                sendMessageNumber = obj.optInt("sn", 0),
                recvMessageNumber = obj.optInt("rn", 0)
            )
        }.getOrNull()
    }

    fun deleteSession(peerKey: String) {
        prefs.edit().remove("dr_$peerKey").apply()
    }
}
