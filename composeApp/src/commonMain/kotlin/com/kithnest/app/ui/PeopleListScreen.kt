package com.kithnest.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kithnest.app.data.DiaryRepository
import com.kithnest.app.data.PersonDraft

@Composable
fun PeopleListScreen(repo: DiaryRepository, nav: Navigator, modifier: Modifier = Modifier) {
    var search by rememberSaveable { mutableStateOf("") }
    var tagFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var showQuickAdd by remember { mutableStateOf(false) }

    val people by remember(search, tagFilter) { repo.people(search, tagFilter) }.collectAsState(emptyList())
    val tags by remember { repo.allTags() }.collectAsState(emptyList())

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Text("People", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it; tagFilter = null },
                placeholder = { Text("Search names, notes, tags…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            if (tags.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tags, key = { it.id }) { tag ->
                        FilterChip(
                            selected = tagFilter == tag.id,
                            onClick = { tagFilter = if (tagFilter == tag.id) null else tag.id; search = "" },
                            label = { Text(tag.name) },
                        )
                    }
                }
            }
            if (people.isEmpty()) {
                Text(
                    if (search.isBlank() && tagFilter == null) "No one here yet. Tap “Add person” to remember someone you met."
                    else "No matches.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(people, key = { it.id }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.push(Screen.Detail(p.id)) }.padding(16.dp, 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(p.name, p.avatarEmoji, p.avatarColor.toInt())
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            val sub = listOfNotNull(p.nickname, p.metWhere?.let { "met at $it" }).joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { showQuickAdd = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Text("+ Add person") }
    }

    if (showQuickAdd) QuickAddDialog(
        onDismiss = { showQuickAdd = false },
        onSave = { name, where, tag ->
            val id = repo.savePerson(PersonDraft(name = name, metWhere = where, tags = listOfNotNull(tag.ifBlank { null }), avatarColor = name.length))
            showQuickAdd = false
            nav.push(Screen.Detail(id))
        },
        onMoreDetails = { showQuickAdd = false; nav.push(Screen.Edit(null)) },
    )
}

/** Save someone in seconds: just a name, where you met, and one tag. */
@Composable
private fun QuickAddDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit, onMoreDetails: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var where by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick add") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(where, { where = it }, label = { Text("Where you met") }, singleLine = true)
                OutlinedTextField(tag, { tag = it }, label = { Text("Tag (e.g. gym, college)") }, singleLine = true)
                TextButton(onClick = onMoreDetails) { Text("Add more details instead") }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name, where, tag) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
