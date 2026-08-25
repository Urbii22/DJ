package com.diego.dj.feature.settings

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel

@Composable
fun SettingsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(DjDimens.pagePadding),
    ) {
        DjPanel(modifier = Modifier.fillMaxWidth(), borderColor = DjPalette.deckA.copy(alpha = 0.28f)) {
            Text("AUDIO ROUTE", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(10.dp))
            SettingLine(Icons.Filled.Headphones, "Active output", "No confirmed route", DjPalette.warning)
            SettingLine(Icons.Filled.Bluetooth, "Bluetooth", "Not connected", DjPalette.textSecondary)
            HorizontalDivider(color = DjPalette.divider, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggle("Low-latency mode", "Available after route validation", checked = false, enabled = false)
            SettingToggle("Haptic feedback", "Available when preferences are persisted", checked = false, enabled = false)
        }
    }
}

@Composable
private fun SettingLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, accent: androidx.compose.ui.graphics.Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(value, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SettingToggle(label: String, description: String, checked: Boolean, enabled: Boolean) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(description, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
