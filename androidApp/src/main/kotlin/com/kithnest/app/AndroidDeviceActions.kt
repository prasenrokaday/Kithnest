package com.kithnest.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.kithnest.app.data.Backup
import com.kithnest.app.data.DeviceActions
import com.kithnest.app.data.LockSettings
import com.kithnest.app.data.OpenDiary
import com.kithnest.app.data.PhoneContact
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

/**
 * The Android side of [DeviceActions]. Must be created in the activity's onCreate,
 * because Android requires result launchers to be registered before the screen starts.
 */
class AndroidDeviceActions(
    private val activity: FragmentActivity,
    private val currentDiary: () -> OpenDiary?,
    private val lockManager: LockManager,
    private val isDecoy: () -> Boolean,
) : DeviceActions {

    /** True while another app (photo picker, file picker) is on screen for us, so we don't re-lock. */
    var busy = false
        private set

    private var onPhoto: ((ByteArray?) -> Unit)? = null
    private var onContacts: ((List<PhoneContact>?) -> Unit)? = null
    private var onPermission: ((Boolean) -> Unit)? = null
    private var pendingPassword: String? = null
    private var onBackupDone: ((String) -> Unit)? = null

    private val photoLauncher = activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        busy = false
        val cb = onPhoto.also { onPhoto = null } ?: return@registerForActivityResult
        cb(uri?.let { runCatching { shrinkPhoto(it) }.getOrNull() })
    }

    private val permissionLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        onPermission.also { onPermission = null }?.invoke(ok)
    }

    private val exportLauncher = activity.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> busy = false; uri?.let { finishExport(it) } ?: clearBackup() }

    private val importLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        busy = false
        uri?.let { finishImport(it) } ?: clearBackup()
    }

    // Photos ------------------------------------------------------------------

    override fun pickPhoto(onResult: (ByteArray?) -> Unit) {
        onPhoto = onResult
        busy = true
        photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    /** Scales the picture down to at most 512 px and stores it as JPEG (about 30–60 KB). */
    private fun shrinkPhoto(uri: Uri): ByteArray? {
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 512 && bounds.outHeight / (sample * 2) >= 512) sample *= 2
        val bmp = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val scaled = if (side > 512) Bitmap.createScaledBitmap(square, 512, 512, true) else square
        return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    // Contacts ----------------------------------------------------------------

    override fun readContacts(onResult: (List<PhoneContact>?) -> Unit) {
        withPermission(Manifest.permission.READ_CONTACTS) { ok ->
            if (!ok) { onResult(null); return@withPermission }
            onContacts = onResult
            Thread {
                val list = runCatching { queryContacts() }.getOrDefault(emptyList())
                activity.runOnUiThread { onContacts.also { onContacts = null }?.invoke(list) }
            }.start()
        }
    }

    private fun queryContacts(): List<PhoneContact> {
        val names = linkedMapOf<String, String>()
        val phones = mutableMapOf<String, String>()
        val birthdays = mutableMapOf<String, String>()
        val r = activity.contentResolver
        r.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            null, null, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY + " COLLATE NOCASE",
        )?.use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0) ?: continue
                val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                names[key] = name
            }
        }
        r.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.LOOKUP_KEY, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2),
            "${ContactsContract.Data.MIMETYPE} IN (?, ?)",
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
            ),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0) ?: continue
                val value = c.getString(2) ?: continue
                when (c.getString(1)) {
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> phones.putIfAbsent(key, value)
                    ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE ->
                        if (c.getInt(3) == ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY) birthdays[key] = value.take(10)
                }
            }
        }
        return names.map { (key, name) -> PhoneContact(key, name, phones[key], birthdays[key]) }
    }

    // Voice notes ---------------------------------------------------------------

    override val canDictate: Boolean
        get() = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)

    /** Uses Android's on-device recogniser only, so the audio never leaves the phone. */
    override fun dictate(onResult: (String?) -> Unit) {
        if (Build.VERSION.SDK_INT < 31) { onResult(null); return }
        withPermission(Manifest.permission.RECORD_AUDIO) { ok ->
            if (!ok) { onResult(null); return@withPermission }
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity)
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    recognizer.destroy(); onResult(text)
                }
                override fun onError(error: Int) { recognizer.destroy(); onResult(null) }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recognizer.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
            )
        }
    }

    // Backup --------------------------------------------------------------------

    override fun exportBackup(password: String, onDone: (String) -> Unit) {
        pendingPassword = password; onBackupDone = onDone
        busy = true
        exportLauncher.launch("kithnest-backup-${LocalDate.now()}.kith")
    }

    override fun importBackup(password: String, onDone: (String) -> Unit) {
        pendingPassword = password; onBackupDone = onDone
        busy = true
        importLauncher.launch(arrayOf("*/*"))
    }

    private fun finishExport(uri: Uri) {
        val pw = pendingPassword ?: return
        val done = onBackupDone ?: return
        clearBackup()
        val open = currentDiary() ?: return done("The diary isn't open.")
        val tmp = File(activity.cacheDir, "backup.tmp")
        val result = runCatching {
            Backup.export(open, tmp, pw)
            activity.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                ?: error("Couldn't write the file.")
        }
        tmp.delete()
        done(result.fold({ "Backup saved. Keep the password safe: it can't be recovered." }, { "Backup failed: ${it.message}" }))
    }

    private fun finishImport(uri: Uri) {
        val pw = pendingPassword ?: return
        val done = onBackupDone ?: return
        clearBackup()
        val open = currentDiary() ?: return done("The diary isn't open.")
        val tmp = File(activity.cacheDir, "restore.tmp")
        val result = runCatching {
            activity.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                ?: error("Couldn't read the file.")
            Backup.import(open, tmp, pw)
        }
        tmp.delete()
        done(result.fold({ "Backup restored." }, { "Couldn't restore. Check the password and that this is a Kithnest backup." }))
    }

    private fun clearBackup() { pendingPassword = null; onBackupDone = null }

    // Reminders -----------------------------------------------------------------

    override val remindersOn: Boolean get() = Reminders.isOn(activity)

    override fun setReminders(on: Boolean, onDone: (Boolean) -> Unit) {
        if (!on) { Reminders.setOn(activity, false); onDone(false); return }
        val enable = { Reminders.setOn(activity, true); onDone(true) }
        if (Build.VERSION.SDK_INT >= 33) {
            withPermission(Manifest.permission.POST_NOTIFICATIONS) { ok ->
                if (ok) enable() else onDone(false)
            }
        } else enable()
    }

    // 3D avatars --------------------------------------------------------------

    override val avatar3d: com.kithnest.app.data.Avatar3DRenderer = FilamentAvatarRenderer()

    // Lock ----------------------------------------------------------------------

    override val lock: LockSettings? get() = if (isDecoy()) null else lockManager

    // Helpers -------------------------------------------------------------------

    private fun withPermission(permission: String, then: (Boolean) -> Unit) {
        if (ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED) {
            then(true)
        } else {
            onPermission = then
            permissionLauncher.launch(permission)
        }
    }
}
