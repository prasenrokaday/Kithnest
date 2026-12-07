package com.kithnest.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.kithnest.app.data.Avatar3D
import com.kithnest.app.data.Avatar3DController
import com.kithnest.app.data.DiaryRepository
import com.kithnest.app.data.LocalDevice
import kotlinx.coroutines.flow.first

/** Build a 3D look-alike: body, skin, hair, outfit. Drag the figure to turn it, pinch to zoom. */
@Composable
fun Avatar3DScreen(repo: DiaryRepository, nav: Navigator, personId: Long, modifier: Modifier = Modifier) {
    val renderer = LocalDevice.current.avatar3d
    var spec by remember(personId) { mutableStateOf(Avatar3D()) }
    var name by remember(personId) { mutableStateOf("") }
    val controller = remember { Avatar3DController() }

    LaunchedEffect(personId) {
        repo.person(personId).first()?.let { p ->
            name = p.name
            Avatar3D.decode(p.avatar3d)?.let { spec = it }
        }
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { nav.pop() }) { Text("Cancel") }
            Text("3D avatar for $name", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Button(onClick = {
                repo.setAvatar3d(personId, spec, controller.snapshot?.invoke())
                nav.pop()
            }) { Text("Save") }
        }

        Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFFFFF1E2))) {
            if (renderer != null) renderer.View(spec, controller, Modifier.fillMaxSize())
            else Text("3D isn't available on this device.", modifier = Modifier.align(Alignment.Center))
            Text("Drag to turn · pinch to zoom", style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
        }

        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)) {
            Label("Body")
            Chips(Avatar3D.Bodies, spec.body) { spec = spec.copy(body = it, beard = spec.beard && it == "m") }

            Label("Skin")
            Swatches(Avatar3D.SkinTones.map { it.toColor(base = Color(0xFFF6D6BE)) }, spec.skin) { spec = spec.copy(skin = it) }

            Label("Hair")
            Chips(Avatar3D.HairStyles, spec.hair) { spec = spec.copy(hair = it) }

            Label("Hair colour")
            Swatches(Avatar3D.HairColors.map { it.toColor(base = Color.White) }, spec.hairColor) { spec = spec.copy(hairColor = it) }

            Label("Outfit")
            Chips(Avatar3D.Outfits, spec.outfit) { spec = spec.copy(outfit = it) }

            Toggle("Hood", spec.hood) { spec = spec.copy(hood = it) }
            Toggle("Shoulder pads", spec.shoulders) { spec = spec.copy(shoulders = it) }
            if (spec.body == "m") Toggle("Beard", spec.beard) { spec = spec.copy(beard = it) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
}

@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            FilterChip(selected = key == selected, onClick = { onPick(key) }, label = { Text(label) })
        }
    }
}

@Composable
private fun Swatches(colors: List<Color>, selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEachIndexed { i, c ->
            Box(
                Modifier.size(36.dp).background(c, CircleShape)
                    .then(if (i == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                    .clickable { onPick(i) },
            )
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

private fun FloatArray.toColor(base: Color) = Color(base.red * this[0], base.green * this[1], base.blue * this[2])
