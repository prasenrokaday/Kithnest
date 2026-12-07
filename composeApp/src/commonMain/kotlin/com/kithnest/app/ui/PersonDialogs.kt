package com.kithnest.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kithnest.app.data.DateText
import com.kithnest.app.data.DiaryRepository
import com.kithnest.app.data.PersonLink
import com.kithnest.app.data.daysSince
import com.kithnest.app.data.daysUntilNext
import com.kithnest.app.db.GiftIdea
import com.kithnest.app.db.ImportantDate
import com.kithnest.app.db.Person

/** Link this person to someone else already in Kithnest: "<name>'s <label> is <other>". */
@Composable
fun LinkDialog(
    repo: DiaryRepository,
    personId: Long,
    personName: String,
    onDismiss: () -> Unit,
    onSave: (otherId: Long, label: String) -> Unit,
) {
    val everyone by remember { repo.people("", null) }.collectAsState(emptyList())
    var label by remember { mutableStateOf("") }
    var other by remember { mutableStateOf<Person?>(null) }
    var filter by remember { mutableStateOf("") }
    val choices = everyone.filter { it.id != personId && it.name.contains(filter, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link $personName to…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { label = it }, singleLine = true,
                    label = { Text("$personName's … (e.g. wife, brother, boss)") })
                if (other == null) {
                    OutlinedTextField(filter, { filter = it }, singleLine = true, label = { Text("Find person") })
                    LazyColumn(Modifier.heightIn(max = 240.dp)) {
                        items(choices, key = { it.id }) { c ->
                            Text(c.name, modifier = Modifier.fillMaxWidth().clickable { other = c }.padding(vertical = 10.dp))
                        }
                    }
                    if (everyone.size <= 1) Text("Add the other person first, then link them here.")
                } else {
                    Text("$personName's ${label.ifBlank { "…" }} is ${other!!.name}", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { other = null }) { Text("Choose someone else") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = other != null && label.isNotBlank(), onClick = { onSave(other!!.id, label) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Everything worth remembering on one screen, for a quick look before you see them. */
@Composable
fun BeforeYouMeetDialog(
    repo: DiaryRepository,
    person: Person,
    tags: List<String>,
    dates: List<ImportantDate>,
    gifts: List<GiftIdea>,
    links: List<PersonLink>,
    onDismiss: () -> Unit,
) {
    val last = remember(person.id) { repo.lastMeeting(person.id) }
    val nextDates = buildList {
        person.birthday?.takeIf { DateText.isValid(it) }?.let { add("Birthday" to it) }
        dates.forEach { add(it.label to it.date) }
    }.filter { DateText.isValid(it.second) }.sortedBy { daysUntilNext(it.second) }.take(3)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Before you meet ${person.nickname ?: person.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Fact("Last time", last?.let { "${DateText.pretty(it.date)} (${daysSince(it.date)} days ago): ${it.text}" }
                    ?: "You haven't logged a meeting yet.")
                if (nextDates.isNotEmpty()) Fact("Coming up", nextDates.joinToString("\n") { (label, d) ->
                    val days = daysUntilNext(d)
                    "$label: ${DateText.pretty(d)} (" + when (days) { 0 -> "today!"; 1 -> "tomorrow"; else -> "in $days days" } + ")"
                })
                person.likes?.let { Fact("Likes", it) }
                person.dislikes?.let { Fact("Avoid", it) }
                gifts.filter { it.given == 0L }.takeIf { it.isNotEmpty() }?.let { g -> Fact("Gift ideas", g.joinToString("\n") { "• ${it.text}" }) }
                if (links.isNotEmpty()) Fact("Their people", links.joinToString("\n") {
                    if (it.outgoing) "${it.label}: ${it.linkedName}" else "${it.linkedName}'s ${it.label}"
                })
                if (tags.isNotEmpty()) Fact("Tags", tags.joinToString(", "))
                person.notes?.let { Fact("Notes", it) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
