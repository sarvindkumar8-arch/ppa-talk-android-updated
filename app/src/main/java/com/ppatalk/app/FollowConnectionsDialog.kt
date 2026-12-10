package com.ppatalk.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import coil.compose.AsyncImage
import com.google.firebase.firestore.FirebaseFirestore

private data class FollowListPerson(val uid: String, val name: String, val photoUrl: String)

@Composable
fun FollowConnectionsDialog(currentUid: String, listType: String, onDismiss: () -> Unit) {
    var people by remember(currentUid, listType) { mutableStateOf<List<FollowListPerson>>(emptyList()) }
    var loading by remember(currentUid, listType) { mutableStateOf(true) }
    var error by remember(currentUid, listType) { mutableStateOf("") }
    val db = remember { FirebaseFirestore.getInstance() }
    DisposableEffect(currentUid, listType) {
        val registration = db.collection("users").document(currentUid).collection(listType)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    error = exception.localizedMessage ?: "Could not load connections."
                    loading = false
                } else if (snapshot != null) {
                    val ids = snapshot.documents.map { it.id }
                    if (ids.isEmpty()) {
                        people = emptyList()
                        loading = false
                    } else {
                        var completed = 0
                        val results = mutableListOf<FollowListPerson>()
                        ids.forEach { personUid ->
                            db.collection("publicProfiles").document(personUid).get()
                                .addOnSuccessListener { profile ->
                                    results.add(FollowListPerson(personUid,
                                        profile.getString("displayName") ?: "PPA CONNECT user",
                                        profile.getString("photoUrl").orEmpty()))
                                    completed++
                                    if (completed == ids.size) {
                                        people = results.sortedBy { it.name.lowercase() }
                                        loading = false
                                    }
                                }
                                .addOnFailureListener {
                                    completed++
                                    if (completed == ids.size) {
                                        people = results.sortedBy { it.name.lowercase() }
                                        loading = false
                                    }
                                }
                        }
                    }
                }
            }
        onDispose { registration.remove() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (listType == "followers") "Followers" else "Following") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                if (loading) Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                if (!loading && people.isEmpty() && error.isBlank()) Text("No connections yet.")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(people, key = { it.uid }) { person ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (person.photoUrl.isNotBlank()) {
                                AsyncImage(model = person.photoUrl, contentDescription = null,
                                    modifier = Modifier.size(38.dp).clip(CircleShape))
                            } else Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(person.name, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
