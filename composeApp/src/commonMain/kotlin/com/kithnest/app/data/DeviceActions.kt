package com.kithnest.app.data

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Things only the phone itself can do (camera roll, contacts, microphone, files, notifications).
 * The Android app supplies the real implementation; an iPhone version will supply its own.
 * Nothing here uses the internet.
 */
interface DeviceActions {
    /** Lets the user pick a photo; returns a small JPEG (about 512 px), or null if cancelled. */
    fun pickPhoto(onResult: (ByteArray?) -> Unit)

    /** Reads the phone's contacts after asking permission; null if permission was refused. */
    fun readContacts(onResult: (List<PhoneContact>?) -> Unit)

    /** True when this phone can turn speech into text without the internet. */
    val canDictate: Boolean

    /** Listens once and returns the words spoken, or null. */
    fun dictate(onResult: (String?) -> Unit)

    /** Saves a password-protected backup file wherever the user chooses. Result is a message to show. */
    fun exportBackup(password: String, onDone: (String) -> Unit)

    /** Restores from a backup file the user picks. Replaces what's in the app now. */
    fun importBackup(password: String, onDone: (String) -> Unit)

    val remindersOn: Boolean
    fun setReminders(on: Boolean, onDone: (Boolean) -> Unit)

    /** Draws 3D avatars, or null if this device can't. */
    val avatar3d: Avatar3DRenderer?

    /** App PIN and decoy PIN controls. Null inside the decoy diary, so it can't reveal itself. */
    val lock: LockSettings?
}

interface LockSettings {
    val pinEnabled: Boolean
    val decoyEnabled: Boolean
    fun setPin(pin: String?)
    fun setDecoyPin(pin: String?)
}

val LocalDevice = staticCompositionLocalOf<DeviceActions> { error("DeviceActions not provided") }
