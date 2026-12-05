package com.ppatalk.app

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal data class PpaStatusTag(
    val type: String,
    val emoji: String,
    val label: String,
    val detail: String = ""
) {
    fun displayText(): String = if (type == "FEELING") "$emoji $label" else "$emoji $label $detail".trim()
}

private data class FeelingChoice(val emoji: String, val label: String)
private data class ActivityChoice(val emoji: String, val label: String, val hint: String, val presets: List<FeelingChoice> = emptyList())

private val ppaFeelings = listOf(
    FeelingChoice("😜","crazy"), FeelingChoice("😊","blissful"), FeelingChoice("😛","silly"),
    FeelingChoice("🙂","wonderful"), FeelingChoice("😄","amused"), FeelingChoice("😌","positive"),
    FeelingChoice("🌷","hopeful"), FeelingChoice("😴","tired"), FeelingChoice("😏","proud"),
    FeelingChoice("🤔","thoughtful"), FeelingChoice("🙂","nostalgic"), FeelingChoice("😌","grateful"),
    FeelingChoice("😁","fantastic"), FeelingChoice("🎉","festive"), FeelingChoice("😎","cool"),
    FeelingChoice("😌","relaxed"), FeelingChoice("😄","joyful"), FeelingChoice("😞","alone"),
    FeelingChoice("😠","angry"), FeelingChoice("😆","OK")
)
private val ppaActivities = listOf(
    ActivityChoice("🎉","Celebrating","What are you celebrating?", listOf(
        FeelingChoice("🎂","birthday"), FeelingChoice("💍","engagement"), FeelingChoice("💞","anniversary"),
        FeelingChoice("💒","wedding"), FeelingChoice("🎓","graduation"), FeelingChoice("🪔","Diwali"),
        FeelingChoice("🎊","new year"), FeelingChoice("🏆","success")
    )),
    ActivityChoice("🕶️","Watching","What are you watching?"),
    ActivityChoice("🍩","Eating","What are you eating?"),
    ActivityChoice("🥤","Drinking","What are you drinking?"),
    ActivityChoice("✈️","Traveling to","Where are you going?"),
    ActivityChoice("🎧","Listening to","What are you listening to?"),
    ActivityChoice("🔎","Looking for","What are you looking for?"),
    ActivityChoice("📖","Reading","What are you reading?"),
    ActivityChoice("🎮","Playing","What are you playing?"),
    ActivityChoice("💗","Supporting","Who or what are you supporting?")
)

@Composable
internal fun FeelingActivityPickerDialog(
    current: PpaStatusTag?,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onSelected: (PpaStatusTag) -> Unit
) {
    var tab by remember { mutableStateOf("Feelings") }
    var query by remember { mutableStateOf("") }
    var activity by remember { mutableStateOf<ActivityChoice?>(null) }
    var detail by remember { mutableStateOf("") }
    val blue = Color(0xFF0866FF)
    val filteredFeelings = ppaFeelings.filter { it.label.contains(query.trim(), true) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(horizontal = 30.dp),
            shape = RoundedCornerShape(30.dp),
            color = Color(0xFFF0EBF3),
            tonalElevation = 2.dp
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp)) {
                Text(
                    if (activity == null) if (tab == "Feelings") "How are you feeling?" else "What are you doing?"
                    else activity!!.label + "...",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF172033),
                    modifier = Modifier.padding(top = 2.dp, bottom = 18.dp)
                )
                if (activity == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("Feelings", "Activities").forEach { option ->
                            val selected = tab == option
                            Surface(
                                onClick = { tab = option; query = "" },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) Color(0xFFE6DDF5) else Color.Transparent,
                                border = if (selected) null else BorderStroke(1.dp, Color(0xFFD7DCE3))
                            ) {
                                Text(option, modifier = Modifier.padding(horizontal = 17.dp, vertical = 11.dp),
                                    color = if (selected) Color(0xFF263047) else Color(0xFF667085),
                                    fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
                        singleLine = true, placeholder = { Text("Search") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = Color(0xFFF5F5F7),
                            focusedContainerColor = Color(0xFFF5F5F7),
                            unfocusedBorderColor = Color(0xFFD7DCE3),
                            focusedBorderColor = blue
                        )
                    )
                    if (tab == "Feelings") {
                        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(filteredFeelings, key = { it.label }) { item ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelected(PpaStatusTag("FEELING", item.emoji, item.label)); }
                                        .padding(vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.emoji, modifier = Modifier.width(56.dp), style = MaterialTheme.typography.headlineSmall)
                                    Text(item.label, color = Color(0xFF626B78), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            if (filteredFeelings.isEmpty() && query.isNotBlank()) item {
                                Row(Modifier.fillMaxWidth().clickable {
                                    onSelected(PpaStatusTag("FEELING", "😊", query.trim()))
                                }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("😊", Modifier.width(56.dp), style = MaterialTheme.typography.headlineSmall)
                                    Text("Use \"$query\"", color = Color(0xFF626B78))
                                }
                            }
                        }
                    } else {
                        val filtered = ppaActivities.filter { it.label.contains(query.trim(), true) }
                        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(filtered, key = { it.label }) { item ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { activity = item; detail = ""; query = "" }
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.emoji, Modifier.width(56.dp), style = MaterialTheme.typography.headlineSmall)
                                    Text(item.label, color = Color(0xFF626B78), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                } else {
                    val selectedActivity = activity!!
                    OutlinedTextField(
                        value = detail, onValueChange = { detail = it },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        singleLine = true, placeholder = { Text(selectedActivity.hint) },
                        shape = RoundedCornerShape(8.dp)
                    )
                    LazyColumn(Modifier.weight(1f)) {
                        items(selectedActivity.presets.filter { it.label.contains(detail.trim(), true) }, key = { it.label }) { preset ->
                            Row(Modifier.fillMaxWidth().clickable {
                                onSelected(PpaStatusTag("ACTIVITY", preset.emoji, selectedActivity.label, preset.label))
                            }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(preset.emoji, Modifier.width(56.dp), style = MaterialTheme.typography.headlineSmall)
                                Text(preset.label, color = Color(0xFF626B78), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    Button(
                        onClick = { if (detail.isNotBlank()) onSelected(PpaStatusTag("ACTIVITY", selectedActivity.emoji, selectedActivity.label, detail.trim())) },
                        enabled = detail.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = blue)
                    ) { Text("Done") }
                }
                if (activity == null) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) { Text("Close", color = Color(0xFF315DAA), fontWeight = FontWeight.SemiBold) }
                        TextButton(onClick = onClear) { Text("Clear", color = Color(0xFF315DAA), fontWeight = FontWeight.SemiBold) }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { activity = null; detail = "" }) { Text("Back", color = Color(0xFF315DAA)) }
                        TextButton(onClick = onDismiss) { Text("Close", color = Color(0xFF315DAA)) }
                    }
                }
            }
        }
    }
}
