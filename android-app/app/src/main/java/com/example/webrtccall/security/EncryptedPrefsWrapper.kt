package com.example.webrtccall.security

import android.content.Context
import android.content.SharedPreferences

/**
 * Transparent Hardware-Backed Encrypted SharedPreferences Wrapper for Wasl.
 * Encrypts all String values and StringSet elements at rest using AndroidKeyStore AES-256-GCM
 * via DeviceCryptoManager, with zero external dependencies and seamless migration of legacy values.
 */
class EncryptedPrefsWrapper(
    context: Context,
    prefsName: String
) : SharedPreferences {

    private val delegate = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val crypto = DeviceCryptoManager(context.applicationContext)

    override fun getAll(): MutableMap<String, *> = delegate.all

    override fun getString(key: String?, defValue: String?): String? {
        val raw = delegate.getString(key, null) ?: return defValue
        return crypto.decryptLocalString(raw)
    }

    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
        val rawSet = delegate.getStringSet(key, null) ?: return defValues
        return rawSet.map { crypto.decryptLocalString(it) }.toMutableSet()
    }

    override fun getInt(key: String?, defValue: Int): Int = delegate.getInt(key, defValue)

    override fun getLong(key: String?, defValue: Long): Long = delegate.getLong(key, defValue)

    override fun getFloat(key: String?, defValue: Float): Float = delegate.getFloat(key, defValue)

    override fun getBoolean(key: String?, defValue: Boolean): Boolean = delegate.getBoolean(key, defValue)

    override fun contains(key: String?): Boolean = delegate.contains(key)

    override fun edit(): SharedPreferences.Editor = EncryptedEditor(delegate.edit(), crypto)

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        delegate.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        delegate.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private class EncryptedEditor(
        private val inner: SharedPreferences.Editor,
        private val crypto: DeviceCryptoManager
    ) : SharedPreferences.Editor {

        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
            if (value == null) inner.remove(key)
            else inner.putString(key, crypto.encryptLocalString(value))
            return this
        }

        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
            if (values == null) inner.remove(key)
            else inner.putStringSet(key, values.map { crypto.encryptLocalString(it) }.toSet())
            return this
        }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
            inner.putInt(key, value)
            return this
        }

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
            inner.putLong(key, value)
            return this
        }

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
            inner.putFloat(key, value)
            return this
        }

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
            inner.putBoolean(key, value)
            return this
        }

        override fun remove(key: String?): SharedPreferences.Editor {
            inner.remove(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            inner.clear()
            return this
        }

        override fun commit(): Boolean = inner.commit()

        override fun apply() = inner.apply()
    }
}
