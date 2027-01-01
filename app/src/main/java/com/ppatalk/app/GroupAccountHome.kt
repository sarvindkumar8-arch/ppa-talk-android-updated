package com.ppatalk.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Dedicated identity home for an owned Group account.
 *
 * Group accounts share the signed-in user's Firebase session, but their published
 * posts are queried by accountType/accountId so the group identity is not confused
 * with the owner's personal profile.
 */
@Composable
internal fun GroupAccountHome(
    groupId: String,
    initialGroup: Map<String, Any?>,
    modifier: Modifier = Modifier
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var group by remember(groupId) { mutableStateOf(initialGroup) }
    var posts by remember(groupId) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var loadingPosts by remember(groupId) { mutableStateOf(true) }
    var loadError by remember(groupId) { mutableStateOf("") }

    DisposableEffect(groupId) {
        val registration = db.collection("groups").document(groupId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    loadError = error.localizedMessage ?: "Group details could not be refreshed."
                } else if (snapshot != null && snapshot.exists()) {
                    group = (snapshot.data ?: emptyMap()).plus("id" to snapshot.id)
                }
            }
        onDispose { registration.remove() }
    }

    LaunchedEffect(groupId) {
        loadingPosts = true
        loadError = ""
        db.collection("posts")
            .whereEqualTo("accountType", "group")
            .whereEqualTo("accountId", groupId)
            .limit(40)
            .get()
            .addOnSuccessListener { snapshot ->
                posts = snapshot.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    data.plus("id" to doc.id)
                }.sortedByDescending { row ->
                    (row["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L
                }
                loadingPosts = false
            }
            .addOnFailureListener { error ->
                loadError = error.localizedMessage ?: "Group posts could not be loaded."
                loadingPosts = false
            }
    }

    val name = group["name"]?.toString()?.takeIf { it.isNotBlank() } ?: "Group"
    val description = group["description"]?.toString().orEmpty()
    val members = group["memberIds"] as? List<*> ?: emptyList<Any>()
    val admins = group["adminIds"] as? List<*> ?: emptyList<Any>()
    val ownerUid = group["ownerUid"]?.toString().orEmpty()
    val visibility = group["visibility"]?.toString()?.takeIf { it.isNotBlank() } ?: "public"

    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.size(68.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Groups,
                                    contentDescription = "Group account",
                                    modifier = Modifier.size(38.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(
                            Modifier.weight(1f).padding(start = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Group account", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                            Text("${members.size} members · ${visibility.replaceFirstChar { it.uppercase() }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (description.isNotBlank()) {
                        Text(description, style = MaterialTheme.typography.bodyMedium)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Group identity is active", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Posts created from Home are published under $name, not your personal profile.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Owner: ${if (ownerUid.isBlank()) "Not available" else if (ownerUid in admins) "Group owner" else "Group admin"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text("Group posts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                }
            }
            if (loadingPosts) {
                item {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            if (loadError.isNotBlank()) {
                item {
                    Text(loadError, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            if (!loadingPosts && posts.isEmpty() && loadError.isBlank()) {
                item {
                    Text(
                        "No posts have been shared by this group yet.",
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(posts, key = { it["id"].toString() }) { post ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(name, fontWeight = FontWeight.Bold)
                        val body = post["text"]?.toString().orEmpty()
                        if (body.isNotBlank()) Text(body)
                        val mediaUrl = post["mediaUrl"]?.toString().orEmpty()
                        val mediaType = post["mediaType"]?.toString().orEmpty()
                        if (mediaUrl.startsWith("https://") && mediaType.startsWith("image/")) {
                            AsyncImage(
                                model = mediaUrl,
                                contentDescription = "Group post media",
                                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else if (mediaUrl.startsWith("https://") && mediaType.startsWith("video/")) {
                            Text("Video post", color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
