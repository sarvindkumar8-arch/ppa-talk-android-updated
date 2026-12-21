package com.ppatalk.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID

private val LiveBlue = Color(0xFF2457D6)
private val LiveOrange = Color(0xFFF27A21)

@Composable
fun LiveArenaScreen(uid: String, modifier: Modifier = Modifier) {
    val functions = remember { FirebaseFunctions.getInstance("asia-south1") }
    var registered by remember { mutableStateOf<Boolean?>(null) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("other") }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var section by remember { mutableStateOf("Discover") }
    var title by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf("public") }
    var fee by remember { mutableStateOf("49") }
    var showRoomDialog by remember { mutableStateOf(false) }
    var rooms by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var roomsLoading by remember { mutableStateOf(false) }
    var activeRoomId by remember { mutableStateOf<String?>(null) }
    var activeServerUrl by remember { mutableStateOf("") }
    var activeToken by remember { mutableStateOf("") }
    var activeIsHost by remember { mutableStateOf(false) }
    var activeRoomTitle by remember { mutableStateOf("") }

    fun connectToLiveRoom(roomId: String, roomTitle: String, host: Boolean) {
        if (busy || roomId.isBlank()) return
        busy = true
        message = if (host) "Starting your Live camera…" else "Joining Live room…"
        val joinPayload = hashMapOf("roomId" to roomId, "idempotencyKey" to UUID.randomUUID().toString())
        functions.getHttpsCallable("joinLiveArenaRoom").call(joinPayload)
            .addOnSuccessListener {
                functions.getHttpsCallable("createLiveArenaLiveKitToken").call(hashMapOf("roomId" to roomId))
                    .addOnSuccessListener { tokenResult ->
                        val data = tokenResult.data as? Map<*, *>
                        val server = data?.get("serverUrl") as? String
                        val token = data?.get("token") as? String
                        if (server.isNullOrBlank() || token.isNullOrBlank()) {
                            busy = false
                            message = "Live connection details were incomplete. Please try again."
                        } else {
                            activeRoomId = roomId
                            activeRoomTitle = roomTitle
                            activeIsHost = host
                            activeServerUrl = server
                            activeToken = token
                            busy = false
                            message = ""
                        }
                    }
                    .addOnFailureListener { error ->
                        busy = false
                        message = error.localizedMessage ?: "Could not create a secure Live connection."
                    }
            }
            .addOnFailureListener { error ->
                busy = false
                message = error.localizedMessage ?: "Could not join this Live room."
            }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) photoUri = uri
    }

    fun refreshRooms() {
        if (registered != true) return
        roomsLoading = true
        functions.getHttpsCallable("listLiveArenaRooms").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                rooms = (data?.get("rooms") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                roomsLoading = false
            }
            .addOnFailureListener {
                roomsLoading = false
                message = it.localizedMessage ?: "Live rooms could not be loaded."
            }
    }

    fun clearLiveRoom() {
        activeRoomId = null
        activeServerUrl = ""
        activeToken = ""
        activeIsHost = false
        activeRoomTitle = ""
        busy = false
        refreshRooms()
    }

    LaunchedEffect(uid) {
        functions.getHttpsCallable("getLiveArenaUserProfile").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                registered = data?.get("registered") as? Boolean ?: false
                val profile = data?.get("profile") as? Map<*, *>
                if (profile != null) {
                    name = profile["name"] as? String ?: ""
                    age = (profile["age"] as? Number)?.toInt()?.toString() ?: ""
                    gender = profile["gender"] as? String ?: "other"
                }
                loading = false
                if (registered == true) refreshRooms()
            }
            .addOnFailureListener {
                registered = false
                loading = false
                message = it.localizedMessage ?: "Could not check Live ID."
            }
    }

    if (activeRoomId != null && activeToken.isNotBlank()) {
        LiveArenaVideoRoom(
            serverUrl = activeServerUrl,
            token = activeToken,
            isHost = activeIsHost,
            title = activeRoomTitle,
            onExit = {
                val roomId = activeRoomId
                if (activeIsHost && roomId != null) {
                    busy = true
                    functions.getHttpsCallable("endLiveArenaRoom").call(hashMapOf("roomId" to roomId))
                        .addOnCompleteListener { clearLiveRoom() }
                } else {
                    clearLiveRoom()
                }
            }
        )
    } else {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Sensors, null, tint = LiveOrange, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("LIVE ARENA", color = LiveBlue, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("Go live. Connect. Compete. Earn.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (loading || registered == null) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        } else if (registered == false) {
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Create your Live ID", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Linked to your existing PPA CONNECT account. No separate password or age verification at signup.")
                        OutlinedTextField(name, { name = it.take(60) }, label = { Text("Live display name") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(age, { age = it.filter(Char::isDigit).take(3) }, label = { Text("Age") }, modifier = Modifier.fillMaxWidth())
                        Text("Gender", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("male" to "Male", "female" to "Female", "other" to "Other").forEach { (v, label) ->
                                FilterChip(gender == v, { gender = v }, label = { Text(label) })
                            }
                        }
                        OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.AddPhotoAlternate, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (photoUri == null) "Choose profile photo" else "Photo selected")
                        }
                        Button(
                            enabled = !busy,
                            onClick = {
                                val ageValue = age.toIntOrNull()
                                if (name.trim().length < 2) message = "Enter a display name."
                                else if (ageValue == null || ageValue !in 1..120) message = "Enter a valid age from 1 to 120."
                                else if (photoUri == null) message = "Choose a profile photo."
                                else {
                                    busy = true
                                    val photoRef = FirebaseStorage.getInstance().reference
                                        .child("profile_photos/" + uid + "/live_arena_" + System.currentTimeMillis() + ".jpg")
                                    photoRef.putFile(photoUri!!)
                                        .continueWithTask { task ->
                                            if (!task.isSuccessful) throw (task.exception ?: IllegalStateException("Photo upload failed."))
                                            photoRef.downloadUrl
                                        }
                                        .addOnSuccessListener { url ->
                                            val payload = hashMapOf(
                                                "name" to name.trim(), "age" to ageValue,
                                                "gender" to gender, "profilePhotoUrl" to url.toString()
                                            )
                                            functions.getHttpsCallable("registerLiveArenaUser").call(payload)
                                                .addOnSuccessListener {
                                                    registered = true
                                                    busy = false
                                                    message = "Live ID created successfully."
                                                    refreshRooms()
                                                }
                                                .addOnFailureListener {
                                                    busy = false
                                                    message = it.localizedMessage ?: "Live ID registration failed."
                                                }
                                        }
                                        .addOnFailureListener {
                                            busy = false
                                            message = it.localizedMessage ?: "Photo upload failed."
                                        }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = LiveBlue)
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            else Text("Create Live ID")
                        }
                        Text("18+ verification is required only during withdrawal KYC. Your Live display name may differ from your legal KYC name.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Discover", "Go Live", "Battle", "Private", "Wallet").forEach {
                        FilterChip(section == it, { section = it }, label = { Text(it) })
                    }
                }
            }
            when (section) {
                "Discover" -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Live now", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { refreshRooms() }, enabled = !roomsLoading) { Icon(Icons.Default.Refresh, "Refresh") }
                        }
                        if (roomsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (rooms.isEmpty()) EmptyLiveCard(Icons.Default.LiveTv, "No creators are live right now", "Live rooms will appear here.")
                    }
                    items(rooms.chunked(2)) { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { room ->
                                Card(Modifier.weight(1f)) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.FiberManualRecord, null, tint = Color.Red, modifier = Modifier.size(10.dp))
                                            Text(" LIVE", color = Color.Red, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            Spacer(Modifier.weight(1f))
                                            Icon(Icons.Default.Groups, null, modifier = Modifier.size(14.dp))
                                            Text(" " + ((room["viewerCount"] as? Number)?.toInt() ?: 0))
                                        }
                                        Text(room["hostName"] as? String ?: "Creator", fontWeight = FontWeight.Bold)
                                        Text(room["title"] as? String ?: "Live", style = MaterialTheme.typography.bodySmall)
                                        if (room["locked"] == true) {
                                            Icon(Icons.Default.Lock, "Private room")
                                            Text(((room["entryCoins"] as? Number)?.toInt() ?: 0).toString() + " coins")
                                        }
                                        OutlinedButton(
                                            enabled = !busy,
                                            onClick = {
                                                val roomId = room["roomId"] as? String
                                                if (roomId.isNullOrBlank()) message = "This Live room is missing its ID. Refresh and try again."
                                                else connectToLiveRoom(
                                                    roomId,
                                                    room["title"] as? String ?: "Live",
                                                    (room["hostUid"] as? String) == uid
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text(if (busy) "Please wait…" else "Open") }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                "Go Live" -> item {
                    EmptyLiveCard(Icons.Default.Videocam, "Creator Go Live", "Create a public or private room and start your camera stream.")
                    Button(onClick = { showRoomDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Set up Live Room") }
                }
                "Battle" -> item { EmptyLiveCard(Icons.Default.EmojiEvents, "Battle & Debate", "Battle invitation and debate controls are the next feature batch.") }
                "Private" -> item { EmptyLiveCard(Icons.Default.Lock, "Private rooms", "Private rooms display a lock and entry coin requirement.") }
                "Wallet" -> item { EmptyLiveCard(Icons.Default.AccountBalanceWallet, "Creator Wallet", "Top-ups and payouts remain disabled until payment and KYC onboarding is complete.") }
            }
        }
        if (message.isNotBlank()) item { Text(message, color = LiveBlue) }
    }
    }

    if (showRoomDialog) {
        AlertDialog(
            onDismissRequest = { if (!busy) showRoomDialog = false },
            title = { Text("Set up Live Room") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(title, { title = it.take(100) }, label = { Text("Live title") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(visibility == "public", { visibility = "public" }, label = { Text("Public") })
                        FilterChip(visibility == "private", { visibility = "private" }, label = { Text("Private") })
                    }
                    if (visibility == "private") OutlinedTextField(fee, { fee = it.filter(Char::isDigit).take(6) }, label = { Text("Entry fee (coins)") })
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val amount = if (visibility == "private") fee.toIntOrNull() else 0
                    if (title.isBlank()) message = "Enter a Live title."
                    else if (amount == null || (visibility == "private" && amount !in 1..100000)) message = "Enter a private entry fee from 1 to 100000 coins."
                    else {
                        busy = true
                        val payload = hashMapOf("title" to title.trim(), "visibility" to visibility, "entryCoins" to amount)
                        functions.getHttpsCallable("startLiveArenaRoom").call(payload)
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                val roomId = data?.get("roomId") as? String
                                showRoomDialog = false
                                if (roomId.isNullOrBlank()) {
                                    busy = false
                                    message = "Room was created but its ID was not returned. Refresh Discover."
                                    section = "Discover"
                                    refreshRooms()
                                } else {
                                    busy = false
                                    connectToLiveRoom(roomId, title.trim(), true)
                                }
                            }
                            .addOnFailureListener {
                                busy = false
                                message = it.localizedMessage ?: "Could not create Live room."
                            }
                    }
                }) { Text(if (busy) "Please wait…" else "Create room") }
            },
            dismissButton = { TextButton(onClick = { showRoomDialog = false }) { Text("Cancel") } }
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
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
