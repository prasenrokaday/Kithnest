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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.kithnest.app.data.AndroidDatabase
import com.kithnest.app.data.DiaryRepository
import com.kithnest.app.ui.App
import com.kithnest.app.ui.Navigator

class MainActivity : FragmentActivity() {
    private val unlocked = mutableStateOf(false)
    private var authInProgress = false
    private val nav = Navigator()
    private val repo by lazy { DiaryRepository(AndroidDatabase.open(this)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Hide the app's content from screenshots and the recent-apps preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()

        setContent {
            if (unlocked.value) {
                BackHandler(enabled = nav.canGoBack) { nav.pop() }
                App(repo, nav, darkTheme = isSystemInDarkTheme())
            } else {
                LockedScreen(onUnlock = ::authenticate)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!unlocked.value && !authInProgress) authenticate()
    }

    override fun onStop() {
        super.onStop()
        // Lock again whenever the app leaves the screen.
        if (!isChangingConfigurations && !authInProgress) unlocked.value = false
    }

    private fun authenticate() {
        val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            // The phone has no screen lock set up, so there is nothing to check against.
            unlocked.value = true
            return
        }
        authInProgress = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authInProgress = false
                    unlocked.value = true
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

@androidx.compose.runtime.Composable
private fun LockedScreen(onUnlock: () -> Unit) {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("🔒 Kithnest is locked", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onUnlock) { Text("Unlock") }
            }
        }
    }
}
