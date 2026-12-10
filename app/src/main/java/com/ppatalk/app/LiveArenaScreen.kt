package com.ppatalk.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LiveBlue = Color(0xFF2457D6)
private val LiveOrange = Color(0xFFF27A21)

@Composable
fun LiveArenaScreen(uid: String, modifier: Modifier = Modifier) {
    var section by remember { mutableStateOf("Discover") }
    var showCreateRoom by remember { mutableStateOf(false) }
    var roomTitle by remember { mutableStateOf("") }
    var roomMode by remember { mutableStateOf("Public") }
    var entryPrice by remember { mutableStateOf("49") }
    var notice by remember { mutableStateOf("") }

    val sections = listOf("Discover", "Go Live", "Battle", "Private", "Wallet")
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFE7E2)) {
                    Icon(Icons.Default.Sensors, null, tint = Color(0xFFE53935),
                        modifier = Modifier.padding(11.dp).size(25.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("LIVE ARENA", color = LiveBlue, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("Go live. Connect. Compete. Earn.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(color = Color(0xFFFFE8E5), shape = RoundedCornerShape(30.dp)) {
                    Text("PHASE 5", color = Color(0xFFC62828), fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 10.sp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                sections.forEach { tab ->
                    FilterChip(selected = section == tab, onClick = { section = tab },
                        label = { Text(tab, maxLines = 1) })
                }
            }
        }
        item {
            when (section) {
                "Discover" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.fillMaxWidth().background(
                        Brush.linearGradient(listOf(Color(0xFF173B83), Color(0xFF6B35A8))),
                        RoundedCornerShape(22.dp)).padding(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Your stage is waiting", color = Color.White,
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Start a public live, host a private room or challenge creators in a live battle.",
                                color = Color.White.copy(alpha = .88f))
                            Button(onClick = { section = "Go Live" },
                                colors = ButtonDefaults.buttonColors(containerColor = LiveOrange)) {
                                Icon(Icons.Default.Videocam, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Start a Live")
                            }
                        }
                    }
                    Text("Explore Live", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    EmptyLiveCard(Icons.Default.LiveTv, "Live creators will appear here",
                        "Public live discovery will be connected to the live-stream service.")
                    EmptyLiveCard(Icons.Default.Groups, "Private rooms",
                        "Join creator-hosted rooms after secure entry payment is enabled.")
                    EmptyLiveCard(Icons.Default.EmojiEvents, "Live battles",
                        "1v1 and 2v2 battles, debate rooms and scoreboards are planned here.")
                }
                "Go Live" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Start broadcasting", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    EmptyLiveCard(Icons.Default.Public, "Public Live",
                        "Free entry for viewers. Live chat, reactions, moderators, follows and gifts.")
                    EmptyLiveCard(Icons.Default.Lock, "Private Paid Live",
                        "Set an entry fee or invite-only access. Viewers must confirm payment before entry.")
                    Button(onClick = { showCreateRoom = true }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = LiveBlue)) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Set up Live Room")
                    }
                    Text("Streaming and room creation will activate after the approved streaming backend is connected.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                "Battle" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Battle & Debate", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    EmptyLiveCard(Icons.Default.SportsMma, "1 vs 1 Battle",
                        "Invite another creator, set a round timer and compare gift points.")
                    EmptyLiveCard(Icons.Default.Groups, "2 vs 2 Team Battle",
                        "Two creator teams compete with a shared scoreboard.")
                    EmptyLiveCard(Icons.Default.RecordVoiceOver, "Debate Room",
                        "Host a moderated debate with speaker requests, audience reactions and reporting.")
                }
                "Private" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Private Rooms", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    EmptyLiveCard(Icons.Default.VpnKey, "Paid entry or invite-only",
                        "Creators choose a room price; invite-only rooms do not appear in public discovery.")
                    EmptyLiveCard(Icons.Default.SwapHoriz, "Switch room access",
                        "Public-to-private changes require viewer notice and explicit consent. No viewer is charged automatically.")
                    Text("No private rooms are available yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                "Wallet" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Creator Wallet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Card(colors = CardDefaults.cardColors(containerColor = LiveBlue)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Text("Available earnings", color = Color.White.copy(alpha = .8f))
                            Text("₹ —", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Wallet activates after payment verification and payout setup.",
                                color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    EmptyLiveCard(Icons.Default.AccountBalanceWallet, "Coins & gifts",
                        "Purchased coins, received gifts, pending earnings and platform commission.")
                    EmptyLiveCard(Icons.Default.History, "Transaction history",
                        "Every top-up, gift, refund and payout will have a server-verified record.")
                    EmptyLiveCard(Icons.Default.Payments, "Withdraw earnings",
                        "Bank/UPI payout will require creator verification and compliant payout setup.")
                }
            }
        }
        if (notice.isNotBlank()) item { Text(notice, color = LiveBlue) }
    }

    if (showCreateRoom) {
        AlertDialog(
            onDismissRequest = { showCreateRoom = false },
            title = { Text("Set up Live Room") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = roomTitle, onValueChange = { roomTitle = it },
                        label = { Text("Room title") }, singleLine = true)
                    Text("Access type", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = roomMode == "Public", onClick = { roomMode = "Public" },
                            label = { Text("Public") })
                        FilterChip(selected = roomMode == "Private", onClick = { roomMode = "Private" },
                            label = { Text("Private") })
                    }
                    if (roomMode == "Private") OutlinedTextField(value = entryPrice,
                        onValueChange = { entryPrice = it.filter(Char::isDigit).take(5) },
                        label = { Text("Proposed entry price (₹)") }, singleLine = true)
                    Text("This is a setup preview only. Live streaming and payment are not activated yet.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    notice = if (roomTitle.isBlank()) "Enter a room title to continue."
                    else "Room setup saved as a preview. Backend activation is still required."
                    showCreateRoom = false
                }) { Text("Save setup") }
            },
            dismissButton = { TextButton(onClick = { showCreateRoom = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EmptyLiveCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(13.dp), color = LiveBlue.copy(alpha = .10f)) {
                Icon(icon, null, tint = LiveBlue, modifier = Modifier.padding(11.dp).size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(detail, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
