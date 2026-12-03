package com.breakingbadhabits.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.core.IconCatalog

/** One icon in a rounded tile; the picked one is lit. */
@Composable
fun IconTile(icon: String, selected: Boolean, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size)
            .background(if (selected) Bbh.Surface3 else Bbh.Surface2, RoundedCornerShape(12.dp))
            .clickable(onClickLabel = "Use $icon", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(icon, fontSize = (size.value / 2).sp) }
}

/**
 * The icon picker: a search box, then icons that fit the [name], the ones already on your
 * quests, and every icon by section. Type an emoji from the keyboard into the box to use your own.
 */
@Composable
fun IconPickerPanel(
    current: String,
    name: String,
    yours: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    gridHeight: Dp = 260.dp,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val custom = IconCatalog.customIcon(query)
    val results = remember(query) { IconCatalog.search(query) }
    val fits = remember(name) { IconCatalog.suggest(name, limit = 8) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search, or type an emoji") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (custom != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(custom, selected = custom == current) { onPick(custom) }
                Text("Your own icon", style = BbhType.Caption, color = Bbh.Muted, modifier = Modifier.weight(1f))
                Button(onClick = { onPick(custom) }) { Text("Use it") }
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(52.dp),
            Modifier.fillMaxWidth().height(gridHeight),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (query.isBlank()) {
                group("Fits the name", fits, current, onPick)
                group("Yours", yours, current, onPick)
                IconCatalog.sections.forEach { s -> group(s.title, s.entries.map { it.icon }, current, onPick) }
            } else if (results.isNotEmpty()) {
                group(null, results, current, onPick)
            } else if (custom == null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "No icon by that name. Switch to your keyboard's emoji page and type any emoji to use it.",
                        style = BbhType.Caption, color = Bbh.Muted, modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** The picker in its own bottom sheet, for the quest edit screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconPickerSheet(current: String, name: String, yours: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Bbh.Surface1) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding()) {
            Text("Icon", style = BbhType.Title, color = Bbh.Text, modifier = Modifier.padding(bottom = 8.dp))
            IconPickerPanel(current = current, name = name, yours = yours, onPick = onPick, gridHeight = 360.dp)
        }
    }
}

private fun LazyGridScope.group(title: String?, icons: List<String>, current: String, onPick: (String) -> Unit) {
    if (icons.isEmpty()) return
    if (title != null) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(title, style = BbhType.Caption, color = Bbh.Muted, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
        }
    }
    items(icons) { icon -> IconTile(icon, selected = icon == current) { onPick(icon) } }
}
