package com.ppatalk.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class PpaStatusTag(
    val type: String,
    val emoji: String,
    val label: String,
    val detail: String = ""
) {
    fun displayText(): String =
        if (type == "FEELING") "$emoji $label" else "$emoji $label $detail".trim()
}

private data class FeelingChoice(val emoji: String, val label: String)
private data class ActivityChoice(
    val emoji: String,
    val label: String,
    val hint: String,
    val presets: List<FeelingChoice> = emptyList()
)

private val ppaFeelings = listOf(
    FeelingChoice("🙂", "happy"), FeelingChoice("😇", "blessed"),
    FeelingChoice("🥰", "loved"), FeelingChoice("😔", "sad"),
    FeelingChoice("🥰", "lovely"), FeelingChoice("😃", "thankful"),
    FeelingChoice("🤩", "excited"), FeelingChoice("🥰", "in love"),
    FeelingChoice("😜", "crazy"), FeelingChoice("😃", "grateful"),
    FeelingChoice("😊", "blissful"), FeelingChoice("😁", "fantastic"),
    FeelingChoice("😛", "silly"), FeelingChoice("🎉", "festive"),
    FeelingChoice("🙂", "wonderful"), FeelingChoice("😎", "cool"),
    FeelingChoice("😄", "amused"), FeelingChoice("😌", "relaxed"),
    FeelingChoice("😌", "positive"), FeelingChoice("😌", "chill"),
    FeelingChoice("🌷", "hopeful"), FeelingChoice("😄", "joyful"),
    FeelingChoice("😴", "tired"), FeelingChoice("😏", "proud"),
    FeelingChoice("🤔", "thoughtful"), FeelingChoice("😞", "alone"),
    FeelingChoice("😠", "angry"), FeelingChoice("😆", "OK")
)

private val ppaActivities = listOf(
    ActivityChoice("🎉", "Celebrating", "What are you celebrating?", listOf(
        FeelingChoice("🎂", "birthday"), FeelingChoice("💍", "engagement"),
        FeelingChoice("💞", "anniversary"), FeelingChoice("💒", "wedding"),
        FeelingChoice("🎓", "graduation"), FeelingChoice("🪔", "Diwali"),
        FeelingChoice("🎊", "new year"), FeelingChoice("🏆", "success")
    )),
    ActivityChoice("🕶️", "Watching", "What are you watching?"),
    ActivityChoice("🍩", "Eating", "What are you eating?"),
    ActivityChoice("🥤", "Drinking", "What are you drinking?"),
    ActivityChoice("✈️", "Traveling to", "Where are you going?"),
    ActivityChoice("🎧", "Listening to", "What are you listening to?"),
    ActivityChoice("🔎", "Looking for", "What are you looking for?"),
    ActivityChoice("📖", "Reading", "What are you reading?"),
    ActivityChoice("🎮", "Playing", "What are you playing?"),
    ActivityChoice("💗", "Supporting", "Who or what are you supporting?")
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
    val muted = Color(0xFF68717D)

    BackHandler(enabled = true) {
        if (activity != null) {
            activity = null
            detail = ""
        } else onDismiss()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (activity != null) {
                        activity = null
                        detail = ""
                    } else onDismiss()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = when {
                        activity != null -> activity!!.label
                        tab == "Feelings" -> "How are you feeling?"
                        else -> "What are you doing?"
                    },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(color = Color(0xFFD9DDE3))

            if (activity == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 18.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Feelings", "Activities").forEach { option ->
                        val selected = tab == option
                        Surface(
                            onClick = { tab = option; query = "" },
                            shape = RoundedCornerShape(28.dp),
                            color = if (selected) Color(0xFFE1EEFF) else Color.Transparent
                        ) {
                            Text(
                                option,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                                color = if (selected) Color(0xFF1769B5) else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    singleLine = true,
                    placeholder = { Text("Search") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF9AA1AA)) },
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color(0xFFF0F2F5),
                        focusedContainerColor = Color(0xFFF0F2F5),
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = blue
                    )
                )
                if (tab == "Feelings") {
                    val filtered = ppaFeelings.filter { it.label.contains(query.trim(), ignoreCase = true) }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        items(filtered, key = { it.label }) { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = 76.dp)
                                    .clickable { onSelected(PpaStatusTag("FEELING", item.emoji, item.label)) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.emoji, style = MaterialTheme.typography.headlineMedium)
                                Spacer(Modifier.width(12.dp))
                                Text(item.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                } else {
                    val filtered = ppaActivities.filter { it.label.contains(query.trim(), ignoreCase = true) }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
                    ) {
                        items(filtered, key = { it.label }) { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp)
                                    .clickable { activity = item; detail = "" }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.emoji, style = MaterialTheme.typography.headlineMedium)
                                Spacer(Modifier.width(12.dp))
                                Text(item.label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            } else {
                val selectedActivity = activity!!
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    singleLine = true,
                    placeholder = { Text(selectedActivity.hint) },
                    shape = RoundedCornerShape(12.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    items(selectedActivity.presets.filter { it.label.contains(detail.trim(), true) }, key = { it.label }) { preset ->
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
                                .clickable {
                                    onSelected(PpaStatusTag("ACTIVITY", preset.emoji, selectedActivity.label, preset.label))
                                }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preset.emoji, style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.width(10.dp))
                            Text(preset.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Button(
                    onClick = {
                        if (detail.isNotBlank()) onSelected(PpaStatusTag("ACTIVITY", selectedActivity.emoji, selectedActivity.label, detail.trim()))
                    },
                    enabled = detail.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = blue)
                ) { Text("Done") }
            }

            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Close", color = blue) }
                TextButton(onClick = onClear) { Text("Clear", color = blue) }
            }
        }
    }
}
