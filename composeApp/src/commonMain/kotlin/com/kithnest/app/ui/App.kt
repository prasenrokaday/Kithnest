package com.kithnest.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.kithnest.app.data.DeviceActions
import com.kithnest.app.data.DiaryRepository
import com.kithnest.app.data.LocalDevice

@Composable
fun App(repo: DiaryRepository, nav: Navigator, device: DeviceActions, darkTheme: Boolean) {
    CompositionLocalProvider(LocalDevice provides device) {
    MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        val screen = nav.current
        val showTabs = screen == Screen.People || screen == Screen.Upcoming
        Scaffold(
            bottomBar = {
                if (showTabs) NavigationBar {
                    NavigationBarItem(
                        selected = screen == Screen.People, onClick = { nav.tab(Screen.People) },
                        icon = { Text("👥") }, label = { Text("People") },
                    )
                    NavigationBarItem(
                        selected = screen == Screen.Upcoming, onClick = { nav.tab(Screen.Upcoming) },
                        icon = { Text("🎂") }, label = { Text("Upcoming") },
                    )
                }
            },
        ) { padding ->
            val m = Modifier.padding(padding)
            when (screen) {
                Screen.People -> PeopleListScreen(repo, nav, m)
                Screen.Upcoming -> UpcomingScreen(repo, nav, m)
                is Screen.Detail -> PersonDetailScreen(repo, nav, screen.personId, m)
                is Screen.Edit -> PersonEditScreen(repo, nav, screen.personId, m)
                Screen.Settings -> SettingsScreen(nav, m)
                is Screen.Avatar3D -> Avatar3DScreen(repo, nav, screen.personId, m)
            }
        }
    }
    }
}
