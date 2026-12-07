package com.kithnest.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.kithnest.app.data.AndroidDatabase
import com.kithnest.app.data.Diary
import com.kithnest.app.data.OpenDiary
import com.kithnest.app.ui.App
import com.kithnest.app.ui.Navigator

class MainActivity : FragmentActivity() {
    private val diary = mutableStateOf<OpenDiary?>(null)
    private var nav = Navigator()
    private var authInProgress = false
    private lateinit var lockManager: LockManager
    private lateinit var device: AndroidDeviceActions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Hide the app's content from screenshots and the recent-apps preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        lockManager = LockManager(this)
        device = AndroidDeviceActions(this, { diary.value }, lockManager, { diary.value?.diary == Diary.Decoy })

        setContent {
            val open = diary.value
            if (open != null) {
                BackHandler(enabled = nav.canGoBack) { nav.pop() }
                App(open.repo, nav, device, darkTheme = isSystemInDarkTheme())
            } else if (lockManager.pinEnabled) {
                PinPad(onPin = { pin -> lockManager.check(pin)?.let { unlock(it); true } ?: false })
            } else {
                LockedScreen(onUnlock = ::authenticate)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (diary.value == null && !authInProgress && !lockManager.pinEnabled) authenticate()
    }

    override fun onStop() {
        super.onStop()
        // Lock again whenever the app leaves the screen (but not for our own pickers or the unlock prompt).
        if (!isChangingConfigurations && !authInProgress && !device.busy) lock()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!isChangingConfigurations) lock()
    }

    private fun unlock(which: Diary) {
        nav = Navigator()
        diary.value = AndroidDatabase.open(this, which)
    }

    private fun lock() {
        diary.value?.close()
        diary.value = null
    }

    private fun authenticate() {
        val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            // The phone has no screen lock set up, so there is nothing to check against.
            unlock(Diary.Real)
            return
        }
        authInProgress = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authInProgress = false
                    unlock(Diary.Real)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authInProgress = false
                }
            })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Kithnest")
                .setAllowedAuthenticators(allowed)
                .build()
        )
    }
}

@Composable
private fun KithnestTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun LockedScreen(onUnlock: () -> Unit) {
    KithnestTheme {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🔒 Kithnest is locked", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onUnlock) { Text("Unlock") }
        }
    }
}

/** Kithnest's own PIN screen. [onPin] returns false for a wrong PIN. */
@Composable
private fun PinPad(onPin: (String) -> Boolean) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    KithnestTheme {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Enter PIN", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Text(if (pin.isEmpty()) " " else "●".repeat(pin.length), style = MaterialTheme.typography.headlineMedium)
            Text(if (wrong) "Wrong PIN" else " ", color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { key ->
                        FilledTonalButton(
                            modifier = Modifier.size(76.dp),
                            onClick = {
                                wrong = false
                                when (key) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "OK" -> { if (!onPin(pin)) wrong = true; pin = "" }
                                    else -> if (pin.length < 8) pin += key
                                }
                            },
                        ) { Text(key, style = MaterialTheme.typography.titleLarge) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
