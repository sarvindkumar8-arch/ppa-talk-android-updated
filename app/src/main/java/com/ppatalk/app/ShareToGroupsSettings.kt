package com.ppatalk.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareToGroupsSettingsDialog(
    enabled: Boolean,
    frequency: String,
    onDismiss: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onFrequencySave: (String) -> Unit
) {
    var showFrequency by remember { mutableStateOf(false) }
    var selectedFrequency by remember(frequency) { mutableStateOf(frequency) }
    val blue = Color(0xFF0866FF)
    val gray = Color(0xFF65676B)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.White,
            shape = RoundedCornerShape(0.dp)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text("Share to groups", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = Color(0xFFDADDE1))
                Text(
                    "Choose to share your posts to the groups you are a member of.",
                    color = gray, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(18.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Enable share to groups", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (enabled) "Enabled" else "Off", color = gray)
                    }
                    Switch(checked = enabled, onCheckedChange = onEnabledChange)
                }
                HorizontalDivider(color = Color(0xFFE4E6EB))
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = enabled) { showFrequency = true }
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Set sharing frequency", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (frequency == "ALWAYS") "Share always" else "Share once", color = gray)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
                HorizontalDivider(color = Color(0xFFE4E6EB))
                Column(Modifier.padding(18.dp)) {
                    Text("Audience", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Your post is shared only to groups you belong to. Each group's privacy and membership rules still apply.",
                        color = gray, style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }

    if (showFrequency) {
        ModalBottomSheet(
            onDismissRequest = { showFrequency = false },
            containerColor = Color(0xFFF1F2F6)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text(
                    "Set sharing frequency",
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))
                listOf(
                    "ALWAYS" to ("Share always" to "Automatically share this and future posts to your groups."),
                    "ONCE" to ("Share once" to "Only share the next post to your groups.")
                ).forEach { (value, copy) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { selectedFrequency = value }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(copy.first, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(copy.second, color = gray, style = MaterialTheme.typography.bodyMedium)
                        }
                        RadioButton(selected = selectedFrequency == value, onClick = { selectedFrequency = value })
                    }
                }
                Button(
                    onClick = { onFrequencySave(selectedFrequency); showFrequency = false },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = blue)
                ) { Text("Save") }
            }
        }
    }
}
