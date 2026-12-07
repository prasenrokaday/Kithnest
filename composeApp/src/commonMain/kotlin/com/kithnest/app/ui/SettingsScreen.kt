package com.kithnest.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kithnest.app.data.LocalDevice

private enum class Ask { SetPin, SetDecoy, Export, Import }

@Composable
fun SettingsScreen(nav: Navigator, modifier: Modifier = Modifier) {
    val device = LocalDevice.current
    val lock = device.lock
    var reminders by remember { mutableStateOf(device.remindersOn) }
    var pinOn by remember { mutableStateOf(lock?.pinEnabled ?: true) }
    var decoyOn by remember { mutableStateOf(lock?.decoyEnabled ?: false) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = { nav.pop() }) { Text("← Back") }
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        Heading("Reminders")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Birthdays, important dates and keep-in-touch nudges", modifier = Modifier.weight(1f))
            Switch(checked = reminders, onCheckedChange = { want -> device.setReminders(want) { reminders = it } })
        }
        Small("Checked once a day on your phone. Lock-screen notifications don't show names.")

        if (lock != null) {
            Heading("App lock")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use a Kithnest PIN instead of fingerprint", modifier = Modifier.weight(1f))
                Switch(checked = pinOn, onCheckedChange = { on ->
                    if (on) ask = Ask.SetPin else { lock.setPin(null); lock.setDecoyPin(null); pinOn = false; decoyOn = false }
                })
            }
            if (pinOn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Decoy PIN (opens an empty diary)", modifier = Modifier.weight(1f))
                    Switch(checked = decoyOn, onCheckedChange = { on ->
                        if (on) ask = Ask.SetDecoy else { lock.setDecoyPin(null); decoyOn = false }
                    })
                }
                Small("If someone makes you open the app, enter the decoy PIN. It opens a separate, harmless diary and nothing shows that your real one exists.")
            }
        }

        Heading("Backup")
        Small("Makes one file protected by a password you choose. Save it to your Drive, a USB stick or your computer to move to a new phone. Without the password the file is unreadable, and Kithnest can't recover a forgotten password.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ask = Ask.Export }) { Text("Save backup") }
            OutlinedButton(onClick = { ask = Ask.Import }) { Text("Restore backup") }
        }

        Heading("Privacy")
        Small("Kithnest has no internet permission. Everything you save is encrypted on this phone and never leaves it unless you save a backup file yourself.")
        Spacer(Modifier.height(48.dp))
    }

    when (ask) {
        Ask.SetPin -> SecretDialog("Choose a Kithnest PIN", "4 to 8 digits", numeric = true, confirm = true,
            onDismiss = { ask = null }) { lock?.setPin(it); pinOn = true; ask = null }
        Ask.SetDecoy -> SecretDialog("Choose a decoy PIN", "Must differ from your real PIN", numeric = true, confirm = true,
            onDismiss = { ask = null }) { lock?.setDecoyPin(it); decoyOn = true; ask = null }
        Ask.Export -> SecretDialog("Backup password", "At least 8 characters", numeric = false, confirm = true,
            onDismiss = { ask = null }) { pw -> ask = null; device.exportBackup(pw) { message = it } }
        Ask.Import -> SecretDialog("Password of the backup", "This replaces everything in Kithnest now", numeric = false, confirm = false,
            onDismiss = { ask = null }) { pw -> ask = null; device.importBackup(pw) { message = it } }
        null -> Unit
    }

    message?.let {
        AlertDialog(onDismissRequest = { message = null }, text = { Text(it) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } })
    }
}

@Composable
private fun Heading(text: String) {
    Spacer(Modifier.height(20.dp))
    HorizontalDivider()
    Spacer(Modifier.height(8.dp))
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Small(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
}

/** Asks for a PIN or password, optionally twice to avoid typos. */
@Composable
private fun SecretDialog(
    title: String,
    hint: String,
    numeric: Boolean,
    confirm: Boolean,
    onDismiss: () -> Unit,
    onOk: (String) -> Unit,
) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val valid = if (numeric) a.length in 4..8 && a.all(Char::isDigit) else a.length >= 8 || !confirm && a.isNotEmpty()
    val matches = !confirm || a == b
    val kb = KeyboardOptions(keyboardType = if (numeric) KeyboardType.NumberPassword else KeyboardType.Password)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hint, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(a, { a = it }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = kb, label = { Text(if (numeric) "PIN" else "Password") }, modifier = Modifier.fillMaxWidth())
                if (confirm) OutlinedTextField(b, { b = it }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = kb, label = { Text("Type it again") }, isError = b.isNotEmpty() && !matches,
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = valid && matches, onClick = { onOk(a) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
