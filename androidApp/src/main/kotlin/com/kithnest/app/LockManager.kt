package com.kithnest.app

import android.content.Context
import android.util.Base64
import com.kithnest.app.data.Diary
import com.kithnest.app.data.LockSettings
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Optional Kithnest PIN and decoy PIN. Only salted, slow hashes (PBKDF2) are stored, never the PINs.
 * With no PIN set, the app unlocks with the phone's fingerprint / face / screen lock instead.
 */
class LockManager(context: Context) : LockSettings {
    private val prefs = context.getSharedPreferences("lock", Context.MODE_PRIVATE)

    override val pinEnabled: Boolean get() = prefs.contains(REAL)
    override val decoyEnabled: Boolean get() = prefs.contains(DECOY)

    override fun setPin(pin: String?) {
        if (pin == null) prefs.edit().remove(REAL).remove(DECOY).apply()
        else prefs.edit().putString(REAL, hash(pin)).apply()
    }

    override fun setDecoyPin(pin: String?) {
        if (pin == null || matches(REAL, pin)) prefs.edit().remove(DECOY).apply()
        else prefs.edit().putString(DECOY, hash(pin)).apply()
    }

    /** Which diary this PIN opens, or null if it's wrong. */
    fun check(pin: String): Diary? = when {
        matches(REAL, pin) -> Diary.Real
        matches(DECOY, pin) -> Diary.Decoy
        else -> null
    }

    private fun matches(key: String, pin: String): Boolean {
        val stored = prefs.getString(key, null) ?: return false
        val (salt, expected) = stored.split(":").map { Base64.decode(it, Base64.NO_WRAP) }
        return MessageDigest.isEqual(derive(pin, salt), expected)
    }

    private fun hash(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + Base64.encodeToString(derive(pin, salt), Base64.NO_WRAP)
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)).encoded

    private companion object {
        const val REAL = "pin"
        const val DECOY = "pin2"
    }
}
