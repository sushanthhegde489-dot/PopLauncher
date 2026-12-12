package com.sushanth.poplauncher.widgets.builtin

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Picker tab listing PopLauncher's own widgets, each available in Nothing or Standard style. */
@Composable
fun BuiltinWidgetPickerContent(
    query: String,
    onSelected: (BuiltinWidgetType, BuiltinWidgetStyle, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var style by rememberSaveable { mutableStateOf(BuiltinWidgetStyle.NOTHING) }
    var onHome by rememberSaveable { mutableStateOf(false) }
    val q = query.trim().lowercase()
    val types = BuiltinWidgetType.entries.filter {
        !it.hiddenFromPicker
    }.filter {
        q.isBlank() || it.label.lowercase().contains(q) || it.description.lowercase().contains(q)
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Two compact rows: label on the left, choices on the right.
        item(key = "style", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PickerOptionRow("Style") {
                    BuiltinWidgetStyle.entries.forEach { s ->
                        FilterChip(selected = style == s, onClick = { style = s }, label = { Text(s.label.removeSuffix(" style")) })
                    }
                }
                PickerOptionRow("Place on") {
                    FilterChip(selected = onHome, onClick = { onHome = true }, label = { Text("Home screen") })
                    FilterChip(selected = !onHome, onClick = { onHome = false }, label = { Text("Widget page") })
                }
            }
        }
        items(types, key = { it.name }) { type ->
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClickLabel = "Add ${type.label}") { onSelected(type, style, onHome) }
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BuiltinWidgetCard(style = style, modifier = Modifier.fillMaxWidth().aspectRatio(1.35f)) {
                    // Label on top, value at the bottom, like the real widget.
                    Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxSize()) {
                        WidgetLabel(type.label)
                        WidgetValue(sampleValue(type), height = 26.dp)
                    }
                }
                Text(type.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    type.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun PickerOptionRow(label: String, chips: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(72.dp)
        )
        chips()
    }
}

private fun sampleValue(type: BuiltinWidgetType): String = when (type) {
    BuiltinWidgetType.AWAY_TIME -> "3H 20M"
    BuiltinWidgetType.BATTERY -> "87%"
    BuiltinWidgetType.COLLECTOR -> "24 PICS"
    BuiltinWidgetType.COMPASS -> "NE 42°"
    BuiltinWidgetType.COUNTDOWN -> "64"
    BuiltinWidgetType.MUSIC -> "PLAY"
    BuiltinWidgetType.PEDOMETER -> "6248"
    BuiltinWidgetType.PHOTOS -> "PHOTO"
    BuiltinWidgetType.QUICK_LOOK -> "TUE 24°"
    BuiltinWidgetType.QUICK_SETTINGS -> "ON"
    BuiltinWidgetType.RECORDER -> "REC"
    BuiltinWidgetType.SCREEN_TIME -> "2H 14M"
    BuiltinWidgetType.WEATHER -> "24°"
}
