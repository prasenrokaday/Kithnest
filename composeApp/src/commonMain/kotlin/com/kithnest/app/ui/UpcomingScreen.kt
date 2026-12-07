package com.kithnest.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kithnest.app.data.DateText
import com.kithnest.app.data.DiaryRepository

@Composable
fun UpcomingScreen(repo: DiaryRepository, nav: Navigator, modifier: Modifier = Modifier) {
    val upcoming by remember { repo.upcoming() }.collectAsState(emptyList())
    Column(modifier.fillMaxSize()) {
        Text("Upcoming dates", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp))
        if (upcoming.isEmpty()) {
            Text("Birthdays and important dates you add will show here.", modifier = Modifier.padding(24.dp))
        }
        LazyColumn {
            items(upcoming) { u ->
                Row(Modifier.fillMaxWidth().clickable { nav.push(Screen.Detail(u.personId)) }.padding(16.dp, 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("${u.personName} · ${u.label}", style = MaterialTheme.typography.titleMedium)
                        Text(DateText.pretty(u.date), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        when (val d = u.daysAway) { 0 -> "Today 🎉"; 1 -> "Tomorrow"; else -> "in $d days" },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                HorizontalDivider()
            }
        }
    }
}
