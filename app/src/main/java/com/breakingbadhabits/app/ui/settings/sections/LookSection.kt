package com.breakingbadhabits.app.ui.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breakingbadhabits.app.data.settings.PopupStyle
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.settings.SettingsViewModel
import com.breakingbadhabits.app.ui.theme.AppTheme
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.paletteFor

/** Look: the theme and the XP popup style. Look-only; nothing in the game depends on them. */
@Composable
fun LookSection(vm: SettingsViewModel) {
    val popupStyle by vm.popupStyle.collectAsStateWithLifecycle()

    SystemPanel(Modifier.fillMaxWidth(), title = "THEME") {
        AppTheme.entries.forEach { theme ->
            val selected = Bbh.theme == theme
            val p = paletteFor(theme)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .border(1.dp, if (selected) Bbh.Crystal else Bbh.Outline, RoundedCornerShape(8.dp))
                    .clickable { vm.setTheme(theme) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf(p.background, p.surfaceHigh, p.elementGreen, p.crystal).forEach {
                        Box(Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)).background(it))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(theme.label + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold)
                    Text(theme.blurb, color = Bbh.TextDim, fontSize = 12.sp)
                }
            }
        }
    }

    SystemPanel(Modifier.fillMaxWidth(), title = "XP POPUPS") {
        PopupStyle.entries.forEach { style ->
            val selected = popupStyle == style
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .border(1.dp, if (selected) Bbh.Crystal else Bbh.Outline, RoundedCornerShape(8.dp))
                    .clickable { vm.setPopupStyle(style) }.padding(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(style.label + if (selected) "  ✓" else "", fontWeight = FontWeight.Bold)
                    Text(style.blurb, color = Bbh.TextDim, fontSize = 12.sp)
                }
            }
        }
    }
}
