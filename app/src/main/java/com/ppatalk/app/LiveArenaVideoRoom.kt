package com.ppatalk.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.livekit.android.compose.local.RoomScope
import io.livekit.android.compose.state.rememberTracks
import io.livekit.android.compose.ui.VideoTrackView

@Composable
internal fun LiveArenaVideoRoom(
    serverUrl: String,
    token: String,
    isHost: Boolean,
    title: String,
    roomId: String,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var permissionGranted by remember(isHost) {
        mutableStateOf(
            !isHost || (
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            )
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val functions = remember { FirebaseFunctions.getInstance("asia-south1") }
    var chatMessages by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var chatText by remember { mutableStateOf("") }
    var chatBusy by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf("") }
    var mutedViewerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var blockedViewerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var chatVisible by remember { mutableStateOf(true) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted = result[Manifest.permission.CAMERA] == true &&
            result[Manifest.permission.RECORD_AUDIO] == true
        permissionDenied = !permissionGranted
    }

    LaunchedEffect(isHost, permissionGranted) {
        if (isHost && !permissionGranted && !permissionDenied) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onExit) { Icon(Icons.Default.Close, contentDescription = "Leave Live", tint = Color.White) }
        }
        if (!permissionGranted) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (permissionDenied) "Camera and microphone permission are required to host a Live."
                        else "Requesting camera and microphone permission…",
                        color = Color.White
                    )
                    if (permissionDenied) Button(onClick = {
                        permissionDenied = false
                        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    }) { Text("Allow permissions") }
                }
            }
        } else {
            RoomScope(
                url = serverUrl,
                token = token,
                audio = isHost,
                video = isHost,
                connect = true,
                onError = { _, error -> android.util.Log.e("LiveArena", "LiveKit room error", error) }
            ) {
                val tracks by rememberTracks()
                LaunchedEffect(roomId) {
                    while (true) {
                        functions.getHttpsCallable("listLiveArenaChatMessages")
                            .call(hashMapOf("roomId" to roomId))
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                chatMessages = (data?.get("messages") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                            }
                            .addOnFailureListener { error ->
                                chatError = error.localizedMessage ?: "Live chat could not be refreshed."
                            }
                        delay(3000)
                    }
                }
                Column(Modifier.fillMaxSize()) {
                    if (tracks.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Color.White)
                                Text(if (isHost) "Connecting your camera to Live Arena…" else "Waiting for the creator's video…",
                                    color = Color.White, modifier = Modifier.padding(top = 12.dp))
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(tracks) { track ->
                                VideoTrackView(trackReference = track, modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp))
                            }
                        }
                    }
                    if (chatVisible) {
                    var horizontalDrag by remember { mutableStateOf(0f) }
                    Column(
                        Modifier.fillMaxWidth().background(Color(0xFF151515))
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { _, amount -> horizontalDrag += amount },
                                    onDragEnd = {
                                        if (horizontalDrag > 60f) chatVisible = false
                                        horizontalDrag = 0f
                                    }
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Live chat", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { chatVisible = false }) { Text("Hide") }
                        }
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            items(chatMessages) { chat ->
                                val sender = chat["displayName"] as? String ?: "Viewer"
                                val senderUid = chat["uid"] as? String ?: ""
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(sender, color = Color(0xFFFFC46B), fontWeight = FontWeight.SemiBold)
                                        Text(chat["text"] as? String ?: "", color = Color.White)
                                    }
                                    if (isHost && senderUid.isNotBlank()) {
                                        TextButton(onClick = {
                                            val currentlyMuted = senderUid in mutedViewerIds
                                            val action = if (currentlyMuted) "unmute" else "mute"
                                            functions.getHttpsCallable("moderateLiveArenaViewer")
                                                .call(hashMapOf("roomId" to roomId, "targetUid" to senderUid, "action" to action))
                                                .addOnSuccessListener {
                                                    mutedViewerIds = if (currentlyMuted) mutedViewerIds - senderUid else mutedViewerIds + senderUid
                                                    chatError = ""
                                                }
                                                .addOnFailureListener { chatError = it.localizedMessage ?: "Could not update viewer mute status." }
                                        }) { Text(if (senderUid in mutedViewerIds) "Unmute" else "Mute") }
                                        TextButton(onClick = {
                                            val currentlyBlocked = senderUid in blockedViewerIds
                                            val action = if (currentlyBlocked) "unblock" else "block"
                                            functions.getHttpsCallable("moderateLiveArenaViewer")
                                                .call(hashMapOf("roomId" to roomId, "targetUid" to senderUid, "action" to action))
                                                .addOnSuccessListener {
                                                    blockedViewerIds = if (currentlyBlocked) blockedViewerIds - senderUid else blockedViewerIds + senderUid
                                                    chatError = ""
                                                }
                                                .addOnFailureListener { chatError = it.localizedMessage ?: "Could not update viewer block status." }
                                        }) { Text(if (senderUid in blockedViewerIds) "Unblock" else "Block") }
                                        TextButton(onClick = {
                                            functions.getHttpsCallable("moderateLiveArenaViewer").call(hashMapOf("roomId" to roomId, "targetUid" to senderUid, "action" to "remove"))
                                                .addOnFailureListener { chatError = it.localizedMessage ?: "Could not remove viewer." }
                                        }) { Text("Remove") }
                                    }
                                }
                            }
                        }
                        if (chatError.isNotBlank()) Text(chatError, color = Color(0xFFFF8A80))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = chatText, onValueChange = { chatText = it.take(500) },
                                modifier = Modifier.weight(1f), placeholder = { Text("Say something…", color = Color.LightGray) },
                                enabled = !chatBusy, singleLine = true)
                            IconButton(enabled = !chatBusy && chatText.isNotBlank(), onClick = {
                                val outgoing = chatText.trim()
                                if (outgoing.isNotEmpty()) {
                                    chatBusy = true
                                    functions.getHttpsCallable("sendLiveArenaChatMessage")
                                        .call(hashMapOf("roomId" to roomId, "text" to outgoing))
                                        .addOnSuccessListener { chatText = ""; chatError = ""; chatBusy = false }
                                        .addOnFailureListener { chatError = it.localizedMessage ?: "Message was not sent."; chatBusy = false }
                                }
                            }) { Icon(Icons.Default.Send, "Send chat", tint = Color.White) }
                        }
                    }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().background(Color(0xFF151515)).padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Live chat hidden", color = Color.White, modifier = Modifier.weight(1f))
                            TextButton(onClick = { chatVisible = true }) { Text("Show chat") }
                        }
                    }
                }
            }
        }
    }
}
