package com.kithnest.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kithnest.app.data.DateText
import com.kithnest.app.data.DiaryRepository
import com.kithnest.app.data.LocalDevice

@Composable
fun PersonDetailScreen(repo: DiaryRepository, nav: Navigator, personId: Long, modifier: Modifier = Modifier) {
    val person by remember(personId) { repo.person(personId) }.collectAsState(null)
    val tags by remember(personId) { repo.tagsFor(personId) }.collectAsState(emptyList())
    val dates by remember(personId) { repo.datesFor(personId) }.collectAsState(emptyList())
    val meetings by remember(personId) { repo.meetingsFor(personId) }.collectAsState(emptyList())
    val fields by remember(personId) { repo.fieldsFor(personId) }.collectAsState(emptyList())
    val gifts by remember(personId) { repo.giftsFor(personId) }.collectAsState(emptyList())
    val links by remember(personId) { repo.linksFor(personId) }.collectAsState(emptyList())

    var dialog by remember { mutableStateOf<DetailDialog?>(null) }
    val p = person ?: return

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { nav.pop() }) { Text("← Back") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { nav.push(Screen.Edit(p.id)) }) { Text("Edit") }
                TextButton(onClick = { dialog = DetailDialog.ConfirmDelete }) { Text("Delete") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.name, p.avatarEmoji, p.avatarColor.toInt(), size = 72.dp, photo = p.avatarPhoto)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(p.name, style = MaterialTheme.typography.headlineSmall)
                    p.nickname?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium) }
                }
            }
            Button(onClick = { dialog = DetailDialog.BeforeYouMeet }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("Before you meet: quick summary")
            }
            if (LocalDevice.current.avatar3d != null) {
                OutlinedButton(onClick = { nav.push(Screen.Avatar3D(p.id)) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (p.avatar3d == null) "Create 3D avatar" else "Edit 3D avatar")
                }
            }
            if (tags.isNotEmpty()) {
                LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tags, key = { it.id }) { AssistChip(onClick = {}, label = { Text(it.name) }) }
                }
            }
            Spacer(Modifier.height(8.dp))
            InfoLine("Birthday", p.birthday?.let(DateText::pretty))
            InfoLine("Height", p.heightCm?.let { "$it cm" })
            InfoLine("Met at", p.metWhere)
            InfoLine("Met on", p.metOn?.let(DateText::pretty))
            InfoLine("Phone / social", p.phone)
            InfoLine("Likes", p.likes)
            InfoLine("Dislikes", p.dislikes)
            InfoLine("Notes", p.notes)
            InfoLine("Keep in touch", p.checkInDays?.let { "Nudge me after $it days without meeting" })
            fields.forEach { f -> InfoLine(f.label, f.value_, onDelete = { repo.deleteField(f.id) }) }
            TextButton(onClick = { dialog = DetailDialog.AddField }) { Text("+ Add a custom field") }
        }

        item { Section("Important dates") { dialog = DetailDialog.AddDate } }
        items(dates, key = { "d${it.id}" }) { d ->
            InfoLine(d.label, DateText.pretty(d.date), onDelete = { repo.deleteDate(d.id) })
        }

        item { Section("Gift ideas") { dialog = DetailDialog.AddGift } }
        items(gifts, key = { "g${it.id}" }) { g ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = g.given == 1L, onCheckedChange = { repo.setGiftGiven(g.id, it) })
                Text(
                    if (g.given == 1L) "${g.text} (given)" else g.text,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { repo.deleteGift(g.id) }) { Text("✕") }
            }
        }

        item { Section("Family and friends") { dialog = DetailDialog.AddLink } }
        items(links, key = { "l${it.id}" }) { l ->
            val text = if (l.outgoing) "${l.label.replaceFirstChar { it.uppercase() }}: ${l.linkedName}"
            else "${p.name} is ${l.linkedName}'s ${l.label}"
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { nav.push(Screen.Detail(l.linkedId)) }, modifier = Modifier.weight(1f)) {
                    Text(text, modifier = Modifier.fillMaxWidth())
                }
                TextButton(onClick = { repo.deleteLink(l.id) }) { Text("✕") }
            }
        }

        item { Section("Times we met") { dialog = DetailDialog.AddMeeting } }
        if (meetings.isEmpty()) item { Text("Add a note after you meet, so next time you remember what you talked about.") }
        items(meetings, key = { "m${it.id}" }) { m ->
            InfoLine(DateText.pretty(m.date), m.text, onDelete = { repo.deleteMeeting(m.id) })
        }
        item { Spacer(Modifier.height(48.dp)) }
    }

    when (dialog) {
        DetailDialog.AddDate -> TwoFieldDialog(
            title = "Add important date", firstLabel = "What (e.g. Anniversary, Exam)",
            secondLabel = "Date: YYYY-MM-DD or MM-DD",
            validateSecond = { DateText.isValid(DateText.normalize(it)) },
            onDismiss = { dialog = null },
            onSave = { label, date -> repo.addDate(p.id, label, date); dialog = null },
        )
        DetailDialog.AddField -> TwoFieldDialog(
            title = "Add custom field", firstLabel = "Field (e.g. Favourite food)", secondLabel = "Value",
            onDismiss = { dialog = null },
            onSave = { label, value -> repo.addField(p.id, label, value); dialog = null },
        )
        DetailDialog.AddMeeting -> MeetingDialog(
            onDismiss = { dialog = null },
            onSave = { text -> repo.addMeeting(p.id, text); dialog = null },
        )
        DetailDialog.AddGift -> TwoFieldDialog(
            title = "Gift idea", firstLabel = "Idea (e.g. the book she mentioned)", secondLabel = "Note (optional)",
            validateSecond = { true },
            onDismiss = { dialog = null },
            onSave = { idea, note -> repo.addGift(p.id, if (note.isBlank()) idea else "$idea – $note"); dialog = null },
        )
        DetailDialog.AddLink -> LinkDialog(
            repo = repo, personId = p.id, personName = p.name,
            onDismiss = { dialog = null },
            onSave = { otherId, label -> repo.addLink(p.id, otherId, label); dialog = null },
        )
        DetailDialog.BeforeYouMeet -> BeforeYouMeetDialog(
            repo = repo, person = p, tags = tags.map { it.name }, dates = dates, gifts = gifts, links = links,
            onDismiss = { dialog = null },
        )
        DetailDialog.ConfirmDelete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("This removes everything you saved about them. It can't be undone.") },
            confirmButton = { TextButton(onClick = { dialog = null; nav.pop(); repo.deletePerson(p.id) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        null -> Unit
    }
}

private enum class DetailDialog { AddDate, AddField, AddMeeting, AddGift, AddLink, BeforeYouMeet, ConfirmDelete }

@Composable
private fun Section(title: String, onAdd: () -> Unit) {
    Column {
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onAdd) { Text("+ Add") }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String?, onDelete: (() -> Unit)? = null) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        if (onDelete != null) TextButton(onClick = onDelete) { Text("✕") }
    }
}

@Composable
private fun TwoFieldDialog(
    title: String,
    firstLabel: String,
    secondLabel: String,
    validateSecond: (String) -> Boolean = { it.isNotBlank() },
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it }, label = { Text(firstLabel) }, singleLine = true)
                OutlinedTextField(b, { b = it }, label = { Text(secondLabel) }, singleLine = true,
                    isError = b.isNotBlank() && !validateSecond(b))
            }
        },
        confirmButton = {
            TextButton(enabled = a.isNotBlank() && validateSecond(b), onClick = { onSave(a, b) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MeetingDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    val device = LocalDevice.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("We met today") },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, label = { Text("What did you talk about?") }, minLines = 3)
                if (device.canDictate) {
                    TextButton(enabled = !listening, onClick = {
                        listening = true
                        device.dictate { spoken ->
                            listening = false
                            if (!spoken.isNullOrBlank()) text = (text.trimEnd() + " " + spoken).trim()
                        }
                    }) { Text(if (listening) "Listening…" else "🎤 Speak (stays on your phone)") }
                }
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
