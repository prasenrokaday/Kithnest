package com.kithnest.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kithnest.app.data.DateText
import com.kithnest.app.data.DiaryRepository
import com.kithnest.app.data.LocalDevice
import com.kithnest.app.data.PersonDraft
import kotlinx.coroutines.flow.first

private val EmojiChoices = listOf("", "😀", "😎", "🥰", "🤓", "🧑‍🎓", "💼", "🏋️", "🎸", "⚽", "🌸", "☕")

@Composable
fun PersonEditScreen(repo: DiaryRepository, nav: Navigator, personId: Long?, modifier: Modifier = Modifier) {
    var draft by remember(personId) { mutableStateOf(PersonDraft()) }
    var tagsText by remember(personId) { mutableStateOf("") }
    var loaded by remember(personId) { mutableStateOf(personId == null) }
    var photo by remember(personId) { mutableStateOf<ByteArray?>(null) }
    var photoChanged by remember(personId) { mutableStateOf(false) }
    val device = LocalDevice.current

    LaunchedEffect(personId) {
        if (personId != null) {
            val p = repo.person(personId).first()
            val tags = repo.tagsFor(personId).first()
            if (p != null) {
                draft = PersonDraft.from(p, tags)
                photo = p.avatarPhoto
                tagsText = tags.joinToString(", ") { it.name }
            }
            loaded = true
        }
    }
    if (!loaded) return

    val birthdayOk = draft.birthday.isBlank() || DateText.isValid(DateText.normalize(draft.birthday))
    val metOnOk = draft.metOn.isBlank() || DateText.isValid(DateText.normalize(draft.metOn))
    val canSave = draft.name.isNotBlank() && birthdayOk && metOnOk

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { nav.pop() }) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Button(enabled = canSave, onClick = {
                val saved = draft.copy(
                    birthday = if (draft.birthday.isBlank()) "" else DateText.normalize(draft.birthday),
                    metOn = if (draft.metOn.isBlank()) "" else DateText.normalize(draft.metOn),
                    tags = tagsText.split(","),
                )
                val id = repo.savePerson(saved)
                if (photoChanged) repo.setPhoto(id, photo)
                if (personId == null) nav.replace(Screen.Detail(id)) else nav.pop()
            }) { Text("Save") }
        }

        Text(if (personId == null) "New person" else "Edit person", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(draft.name, draft.avatarEmoji, draft.avatarColor, size = 64.dp, photo = photo)
            Spacer(Modifier.width(12.dp))
            Column {
                TextButton(onClick = { device.pickPhoto { bytes -> if (bytes != null) { photo = bytes; photoChanged = true } } }) {
                    Text("Choose photo")
                }
                if (photo != null) TextButton(onClick = { photo = null; photoChanged = true }) { Text("Remove photo") }
            }
        }
        Text("Avatar", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            AvatarColors.forEachIndexed { i, c ->
                Swatch(c, selected = draft.avatarColor == i) { draft = draft.copy(avatarColor = i) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            EmojiChoices.forEach { e ->
                TextButton(onClick = { draft = draft.copy(avatarEmoji = e) }) { Text(e.ifEmpty { "Aa" }) }
            }
        }

        Field("Name *", draft.name) { draft = draft.copy(name = it) }
        Field("Nickname", draft.nickname) { draft = draft.copy(nickname = it) }
        Field("Birthday (YYYY-MM-DD or MM-DD)", draft.birthday, isError = !birthdayOk) { draft = draft.copy(birthday = it) }
        Field("Height (cm)", draft.heightCm, keyboard = KeyboardType.Number) {
            draft = draft.copy(heightCm = it.filter(Char::isDigit).take(3))
        }
        Field("Where you met", draft.metWhere) { draft = draft.copy(metWhere = it) }
        Field("When you met (YYYY-MM-DD)", draft.metOn, isError = !metOnOk) { draft = draft.copy(metOn = it) }
        Field("Phone / social handle", draft.phone) { draft = draft.copy(phone = it) }
        Field("Likes", draft.likes) { draft = draft.copy(likes = it) }
        Field("Dislikes", draft.dislikes) { draft = draft.copy(dislikes = it) }
        Field("Nudge me if we haven't met in … days (e.g. 60)", draft.checkInDays, keyboard = KeyboardType.Number) {
            draft = draft.copy(checkInDays = it.filter(Char::isDigit).take(4))
        }
        Field("Tags, separated by commas (e.g. gym, college)", tagsText) { tagsText = it }
        Field("Notes", draft.notes, singleLine = false) { draft = draft.copy(notes = it) }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    isError: Boolean = false,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = isError,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp)
            .background(color, CircleShape)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
            .clickable(onClick = onClick),
    )
}
