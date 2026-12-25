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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import coil.compose.AsyncImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import java.util.UUID
import kotlinx.coroutines.delay

private val LiveBlue = Color(0xFF2457D6)
private val LiveOrange = Color(0xFFF27A21)

@Composable
private fun ProfileShortcut(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = LiveBlue, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LiveArenaScreen(
    uid: String,
    modifier: Modifier = Modifier,
    onLiveRoomActive: (Boolean) -> Unit = {},
    onFullscreenChanged: (Boolean) -> Unit = {},
    onCoinCheckout: (Map<*, *>) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppForeground by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> isAppForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        isAppForeground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val functions = remember { FirebaseFunctions.getInstance("asia-south1") }
    fun liveArenaError(error: Exception, fallback: String): String {
        if (error is FirebaseFunctionsException && error.code == FirebaseFunctionsException.Code.NOT_FOUND) {
            return "Live ID service is not available on Firebase yet. Deploy the PPA CONNECT Firebase Functions, then try again."
        }
        return error.localizedMessage ?: fallback
    }
    var registered by remember { mutableStateOf<Boolean?>(null) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var ownLiveId by remember { mutableStateOf("") }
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
    var discoverSearch by remember { mutableStateOf("") }
    var discoverFilter by remember { mutableStateOf("All") }
    var activeRoomId by remember { mutableStateOf<String?>(null) }
    DisposableEffect(activeRoomId) {
        onLiveRoomActive(activeRoomId != null)
        onDispose {
            if (activeRoomId != null) onLiveRoomActive(false)
        }
    }
    var activeServerUrl by remember { mutableStateOf("") }
    var activeToken by remember { mutableStateOf("") }
    var activeIsHost by remember { mutableStateOf(false) }
    var activeHostUid by remember { mutableStateOf("") }
    var activeRoomTitle by remember { mutableStateOf("") }
    var activeBattleId by remember { mutableStateOf("") }
    var activeBattleOpponentUid by remember { mutableStateOf("") }
    var activeBattleMode by remember { mutableStateOf("battle") }
    var activeBattleHostAUid by remember { mutableStateOf("") }
    var activeBattleHostBUid by remember { mutableStateOf("") }
    var walletCoins by remember { mutableStateOf(0) }
    var walletDiamonds by remember { mutableStateOf(0) }
    var walletLoading by remember { mutableStateOf(false) }
    var walletMessage by remember { mutableStateOf("") }
    var walletTransactions by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var walletHistoryLoading by remember { mutableStateOf(false) }
    var walletHistoryMessage by remember { mutableStateOf("") }
    var walletHistoryFilter by remember { mutableStateOf("All") }
    var starterCoinOfferAvailable by remember { mutableStateOf(true) }
    var starterCoinOfferLoading by remember { mutableStateOf(false) }
    var battleOpponentUid by remember { mutableStateOf("") }
    var battleOpponentLiveId by remember { mutableStateOf("") }
    var battleTopic by remember { mutableStateOf("") }
    var battleMode by remember { mutableStateOf("battle") }
    var battleId by remember { mutableStateOf("") }
    var battleStatus by remember { mutableStateOf("none") }
    var battleBusy by remember { mutableStateOf(false) }
    var battleInvitations by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var battleInvitationsLoading by remember { mutableStateOf(false) }
    var battleInvitationMessage by remember { mutableStateOf("") }
    var battleHistoryFilter by remember { mutableStateOf("All") }
    var giftCatalog by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var giftsLoading by remember { mutableStateOf(false) }
    var giftMessage by remember { mutableStateOf("") }
    var creatorAnalytics by remember { mutableStateOf<Map<*, *>?>(null) }
    var creatorAnalyticsLoading by remember { mutableStateOf(false) }
    var creatorAnalyticsMessage by remember { mutableStateOf("") }
    var leaderboard by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var leaderboardLoading by remember { mutableStateOf(false) }
    var leaderboardMessage by remember { mutableStateOf("") }
    var isLiveArenaAdmin by remember { mutableStateOf(false) }
    var activeCanPublish by remember { mutableStateOf(false) }
    var guestInvitations by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var guestInvitationsLoading by remember { mutableStateOf(false) }
    var guestInvitationMessage by remember { mutableStateOf("") }
    var guestInvitationBusyId by remember { mutableStateOf("") }
    var showDeleteRoomDialog by remember { mutableStateOf(false) }
    var deletingRoomId by remember { mutableStateOf("") }

    fun refreshGiftCatalog() {
        if (registered != true || giftsLoading) return
        giftsLoading = true
        functions.getHttpsCallable("getLiveArenaGiftCatalog").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                giftCatalog = (data?.get("gifts") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                giftsLoading = false
            }
            .addOnFailureListener { error ->
                giftsLoading = false
                giftMessage = error.localizedMessage ?: "Gift catalog could not be loaded."
            }
    }

    fun connectToLiveRoom(
        roomId: String, roomTitle: String, host: Boolean, hostUid: String = uid,
        battleIdForRoom: String = "", battleOpponentForRoom: String = "", battleModeForRoom: String = "battle",
        battleHostAForRoom: String = "", battleHostBForRoom: String = ""
    ) {
        if (busy || roomId.isBlank()) return
        busy = true
        message = if (host) "Starting your Live camera…" else "Joining Live room…"
        val joinPayload = hashMapOf("roomId" to roomId, "idempotencyKey" to UUID.randomUUID().toString())
        val beginJoin = {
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
                            activeCanPublish = host || (data?.get("role") as? String) == "guest"
                            activeHostUid = hostUid
                            activeBattleId = battleIdForRoom
                            activeBattleOpponentUid = battleOpponentForRoom
                            activeBattleMode = battleModeForRoom
                            activeBattleHostAUid = battleHostAForRoom
                            activeBattleHostBUid = battleHostBForRoom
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
        if (host) {
            functions.getHttpsCallable("activateLiveArenaRoom").call(hashMapOf("roomId" to roomId))
                .addOnSuccessListener { beginJoin() }
                .addOnFailureListener { error ->
                    busy = false
                    message = error.localizedMessage ?: "Could not start this Live room."
                }
        } else beginJoin()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) photoUri = uri
    }

    fun refreshRooms() {
        if (registered != true || roomsLoading) return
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

    fun refreshWallet() {
        if (registered != true || walletLoading) return
        walletLoading = true
        walletMessage = ""
        functions.getHttpsCallable("getLiveArenaWallet").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                walletCoins = (data?.get("coins") as? Number)?.toInt() ?: 0
                walletDiamonds = (data?.get("diamonds") as? Number)?.toInt() ?: 0
                walletLoading = false
            }
            .addOnFailureListener { error ->
                walletLoading = false
                walletMessage = error.localizedMessage ?: "Wallet balance could not be loaded."
            }
    }

    LaunchedEffect(section, registered) {
        if (section in listOf("Wallet", "Profile") && registered == true) refreshWallet()
        if (section in listOf("Wallet", "Profile") && registered == true && !starterCoinOfferLoading) {
            starterCoinOfferLoading = true
            functions.getHttpsCallable("getLiveArenaCoinOfferStatus").call()
                .addOnSuccessListener { result ->
                    val data = result.data as? Map<*, *>
                    starterCoinOfferAvailable = data?.get("starterOfferAvailable") as? Boolean ?: false
                    starterCoinOfferLoading = false
                }
                .addOnFailureListener { error ->
                    starterCoinOfferLoading = false
                    walletMessage = error.localizedMessage ?: "Coin offers could not be loaded."
                }
        }
    }

    fun refreshWalletHistory() {
        if (registered != true || walletHistoryLoading) return
        walletHistoryLoading = true
        walletHistoryMessage = ""
        functions.getHttpsCallable("listLiveArenaWalletTransactions").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                walletTransactions = (data?.get("transactions") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                walletHistoryLoading = false
            }
            .addOnFailureListener { error ->
                walletHistoryLoading = false
                walletHistoryMessage = error.localizedMessage ?: "Wallet history could not be loaded."
            }
    }

    fun refreshCreatorAnalytics() {
        if (registered != true || creatorAnalyticsLoading) return
        creatorAnalyticsLoading = true
        creatorAnalyticsMessage = ""
        functions.getHttpsCallable("getLiveArenaCreatorAnalytics").call()
            .addOnSuccessListener { result ->
                creatorAnalytics = result.data as? Map<*, *>
                creatorAnalyticsLoading = false
            }
            .addOnFailureListener { error ->
                creatorAnalyticsLoading = false
                creatorAnalyticsMessage = error.localizedMessage ?: "Creator analytics could not be loaded."
            }
    }

    fun refreshLeaderboard() {
        if (registered != true || leaderboardLoading) return
        leaderboardLoading = true
        leaderboardMessage = ""
        functions.getHttpsCallable("getLiveArenaLeaderboard").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                leaderboard = (data?.get("leaderboard") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                leaderboardLoading = false
            }
            .addOnFailureListener { error ->
                leaderboardLoading = false
                leaderboardMessage = error.localizedMessage ?: "Leaderboard could not be loaded."
            }
    }

    fun refreshGuestInvitations() {
        if (registered != true || guestInvitationsLoading) return
        guestInvitationsLoading = true
        guestInvitationMessage = ""
        functions.getHttpsCallable("listLiveArenaGuestInvitations").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                guestInvitations = (data?.get("invitations") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                guestInvitationsLoading = false
                guestInvitationMessage = ""
            }
            .addOnFailureListener { error ->
                guestInvitationsLoading = false
                guestInvitationMessage = error.localizedMessage ?: "Guest invitations could not be loaded."
            }
    }

    fun refreshBattleInvitations() {
        if (registered != true || battleInvitationsLoading) return
        battleInvitationsLoading = true
        battleInvitationMessage = ""
        functions.getHttpsCallable("listLiveArenaBattles").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                battleInvitations = (data?.get("battles") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                battleInvitationsLoading = false
                battleInvitationMessage = ""
            }
            .addOnFailureListener { error ->
                battleInvitationsLoading = false
                battleInvitationMessage = error.localizedMessage ?: "Battle invitations could not be loaded."
            }
    }

    LaunchedEffect(section, registered, isAppForeground) {
        if (registered == true && section == "Battle") {
            if (isAppForeground) refreshBattleInvitations()
            while (true) {
                delay(5_000)
                if (isAppForeground) refreshBattleInvitations()
            }
        }
    }

    fun clearLiveRoom() {
        activeRoomId = null
        activeServerUrl = ""
        activeToken = ""
        activeIsHost = false
        activeCanPublish = false
        activeHostUid = ""
        activeRoomTitle = ""
        activeBattleId = ""
        activeBattleOpponentUid = ""
        activeBattleMode = "battle"
        activeBattleHostAUid = ""
        activeBattleHostBUid = ""
        busy = false
        refreshRooms()
    }

    LaunchedEffect(uid) {
        FirebaseAuth.getInstance().currentUser?.getIdToken(false)
            ?.addOnSuccessListener { tokenResult -> isLiveArenaAdmin = tokenResult.claims["admin"] == true }
        functions.getHttpsCallable("getLiveArenaUserProfile").call()
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                registered = data?.get("registered") as? Boolean ?: false
                val profile = data?.get("profile") as? Map<*, *>
                if (profile != null) {
                    name = profile["name"] as? String ?: ""
                    ownLiveId = profile["liveId"] as? String ?: ""
                    gender = profile["gender"] as? String ?: "other"
                }
                loading = false
                if (registered == true) refreshRooms()
            }
            .addOnFailureListener {
                registered = false
                loading = false
                message = liveArenaError(it, "Could not check Live ID.")
            }
    }

    LaunchedEffect(section, registered, isAppForeground) {
        if (section == "Wallet" && registered == true && isAppForeground) {
            refreshWallet()
            refreshWalletHistory()
            while (true) {
                delay(60_000)
                if (isAppForeground) {
                    refreshWallet()
                    refreshWalletHistory()
                }
            }
        }
    }
    LaunchedEffect(section, registered, isAppForeground) {
        if (section in listOf("Discover", "Profile") && registered == true) {
            if (isAppForeground) {
                if (section in listOf("Discover", "Go Live")) refreshRooms()
                refreshGuestInvitations()
            }
            while (true) {
                delay(15_000)
                if (isAppForeground) {
                    if (section in listOf("Discover", "Go Live")) refreshRooms()
                    refreshGuestInvitations()
                }
            }
        }
    }
    LaunchedEffect(section, registered) {
        if (section == "Analytics" && registered == true) refreshCreatorAnalytics()
    }
    LaunchedEffect(section, registered) {
        if (section == "Leaderboard" && registered == true) {
            refreshLeaderboard()
            while (true) {
                delay(30_000)
                refreshLeaderboard()
            }
        }
    }
    LaunchedEffect(section, registered) {
        if (section == "Battle" && registered == true) {
            refreshGiftCatalog()
            refreshBattleInvitations()
        }
    }

    if (activeRoomId != null && activeToken.isNotBlank()) {
        LiveArenaVideoRoom(
            serverUrl = activeServerUrl,
            token = activeToken,
            isHost = activeIsHost,
            canPublish = activeCanPublish,
            title = activeRoomTitle,
            roomId = activeRoomId.orEmpty(),
            creatorUid = activeHostUid,
            battleId = activeBattleId,
            isBattleRoom = activeBattleId.isNotBlank(),
            battleOpponentUid = activeBattleOpponentUid,
            battleMode = activeBattleMode,
            battleHostAUid = activeBattleHostAUid,
            battleHostBUid = activeBattleHostBUid,
            onBattleEnded = { clearLiveRoom() },
            onFullscreenChanged = onFullscreenChanged,
            onGiftSent = {
                refreshWallet()
                refreshWalletHistory()
            },
            onExit = {
                val roomId = activeRoomId
                if (activeIsHost && roomId != null) {
                    busy = true
                    functions.getHttpsCallable("endLiveArenaRoom").call(hashMapOf("roomId" to roomId))
                        .addOnCompleteListener { clearLiveRoom() }
                } else if (roomId != null) {
                    busy = true
                    functions.getHttpsCallable("leaveLiveArenaRoom").call(hashMapOf("roomId" to roomId))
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
                Column(Modifier.weight(1f)) {
                    Text("Live Arena", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                    Text("Go live. Connect. Compete. Earn.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { refreshRooms() }, enabled = !roomsLoading) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh live streams")
                }
                IconButton(onClick = { section = "Profile"; refreshGuestInvitations() }) {
                    Icon(Icons.Default.AccountCircle, contentDescription = "Live Arena profile",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                }
            }
        }
        if (registered == true) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE83E70)),
                        onClick = { section = "Go Live"; showRoomDialog = true }
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 17.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Videocam, contentDescription = null, tint = Color.White,
                                modifier = Modifier.size(27.dp))
                            Text("Go Live", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Apna stream shuru karo", color = Color.White.copy(alpha = .9f),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF5941C8)),
                        onClick = { section = "Discover" }
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 17.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White,
                                modifier = Modifier.size(27.dp))
                            Text("Watch", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Live streams dekho", color = Color.White.copy(alpha = .9f),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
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
                        Text("Gender", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("male" to "Male", "female" to "Female", "other" to "Other").forEach { (v, label) ->
                                FilterChip(gender == v, { gender = v }, label = { Text(label) })
                            }
                        }
                        if (photoUri != null) {
                            AsyncImage(
                                model = photoUri,
                                contentDescription = "Live profile photo preview",
                                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                        OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.AddPhotoAlternate, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (photoUri == null) "Add profile photo (optional)" else "Change profile photo")
                        }
                        Button(
                            enabled = !busy,
                            onClick = {
                                if (name.trim().length < 2) message = "Enter a display name."
                                else {
                                    busy = true
                                    fun registerProfile(profilePhotoUrl: String?) {
                                        val payload = hashMapOf(
                                            "name" to name.trim(),
                                            "gender" to gender
                                        )
                                        if (!profilePhotoUrl.isNullOrBlank()) payload["profilePhotoUrl"] = profilePhotoUrl
                                        functions.getHttpsCallable("registerLiveArenaUser").call(payload)
                                            .addOnSuccessListener {
                                                registered = true
                                                busy = false
                                                message = "Live ID created successfully."
                                                functions.getHttpsCallable("getLiveArenaUserProfile").call()
                                                    .addOnSuccessListener { profileResult ->
                                                        val profileData = profileResult.data as? Map<*, *>
                                                        val liveProfile = profileData?.get("profile") as? Map<*, *>
                                                        ownLiveId = liveProfile?.get("liveId") as? String ?: ""
                                                    }
                                                refreshRooms()
                                            }
                                            .addOnFailureListener {
                                                busy = false
                                                message = liveArenaError(it, "Live ID registration failed.")
                                            }
                                    }
                                    val selectedPhoto = photoUri
                                    if (selectedPhoto == null) {
                                        registerProfile(null)
                                    } else {
                                        val photoRef = FirebaseStorage.getInstance().reference
                                            .child("profile_photos/" + uid + "/live_arena_" + System.currentTimeMillis() + ".jpg")
                                        photoRef.putFile(selectedPhoto)
                                            .continueWithTask { task ->
                                                if (!task.isSuccessful) throw (task.exception ?: IllegalStateException("Photo upload failed."))
                                                photoRef.downloadUrl
                                            }
                                            .addOnSuccessListener { url -> registerProfile(url.toString()) }
                                            .addOnFailureListener {
                                                busy = false
                                                message = it.localizedMessage ?: "Photo upload failed."
                                            }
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
                    val profileSections = listOf("Profile", "Wallet", "Analytics", "Leaderboard", "KYC & Withdrawal")
                    val tabs = if (section in profileSections) profileSections
                        else listOf("Discover", "Go Live", "Battle", "Private") + if (isLiveArenaAdmin) listOf("Admin Reports") else emptyList()
                    tabs.forEach { tab ->
                        FilterChip(section == tab, { section = tab }, label = { Text(if (tab == "Profile") "Overview" else tab) })
                    }
                }
            }
            when (section) {
                "Profile" -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name.ifBlank { "Live Arena Creator" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text(if (ownLiveId.isNotBlank()) "PPA Live ID: $ownLiveId" else "PPA CONNECT Creator",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(shape = RoundedCornerShape(24.dp), color = LiveBlue.copy(alpha = 0.12f)) {
                                Text("★ Creator", modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    color = LiveBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(name.ifBlank { "Live Arena Creator" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        if (ownLiveId.isNotBlank()) Text("PPA Live ID: $ownLiveId", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (walletLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text("🪙 Coins", style = MaterialTheme.typography.bodySmall)
                                            Text(walletCoins.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text("💎 Diamonds", style = MaterialTheme.typography.bodySmall)
                                            Text(walletDiamonds.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                if (walletMessage.isNotBlank()) Text(walletMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                ProfileShortcut(Icons.Default.AccountBalanceWallet, "Wallet", "View wallet details") {
                                    refreshWallet(); section = "Wallet"
                                }
                                ProfileShortcut(Icons.Default.ShoppingCart, "Coin Purchase", "Buy coins in easy steps") {
                                    refreshWallet(); section = "Wallet"
                                }
                                ProfileShortcut(Icons.Default.ReceiptLong, "Transaction History", "View all transactions") {
                                    refreshWallet(); section = "Wallet"
                                }
                            }
                        }
                    }
                    item {
                        ProfileShortcut(Icons.Default.Insights, "Creator Analytics", "Track your performance") {
                            section = "Analytics"; refreshCreatorAnalytics()
                        }
                    }
                    item {
                        ProfileShortcut(Icons.Default.EmojiEvents, "Leaderboard", "See top creators") {
                            section = "Leaderboard"; refreshLeaderboard()
                        }
                    }
                    item {
                        ProfileShortcut(Icons.Default.VerifiedUser, "KYC & Withdrawal", "Verify and withdraw Diamonds") {
                            section = "KYC & Withdrawal"
                        }
                    }
                    item {
                        ProfileShortcut(Icons.Default.PlayCircle, "PPA Live ID", if (ownLiveId.isNotBlank()) "Your Live ID: $ownLiveId" else "Your creator Live ID") {
                            message = if (ownLiveId.isNotBlank()) "PPA Live ID: $ownLiveId" else "Live ID is not assigned yet."
                        }
                    }

                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Insights, null, tint = LiveOrange)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Creator Analytics", fontWeight = FontWeight.SemiBold)
                                    Text("Live time, viewers and gift performance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Default.ChevronRight, null)
                            }
                        }
                    }
                    item {
                        Card(onClick = { section = "Leaderboard"; refreshLeaderboard() }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.EmojiEvents, null, tint = LiveOrange)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Leaderboard", fontWeight = FontWeight.SemiBold)
                                    Text("Creator rankings and Diamonds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Default.ChevronRight, null)
                            }
                        }
                    }
                    item {
                        Card(onClick = { section = "KYC & Withdrawal" }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VerifiedUser, null, tint = LiveOrange)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("KYC & Withdrawal", fontWeight = FontWeight.SemiBold)
                                    Text("KYC status, Diamond payout and withdrawal rules", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Default.ChevronRight, null)
                            }
                        }
                    }
            if (ownLiveId.isNotBlank()) item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Your PPA Live ID", fontWeight = FontWeight.SemiBold)
                            Text(ownLiveId, color = LiveOrange, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            Text("Share this ID so creators can invite you as a guest.", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { android.content.ClipData.newPlainText("PPA Live ID", ownLiveId).let { clip ->
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(clip)
                            message = "Live ID copied."
                        } }) { Icon(Icons.Default.ContentCopy, "Copy Live ID") }
                    }
                }
            }

                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Guest invitations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { refreshGuestInvitations() }, enabled = !guestInvitationsLoading) { Icon(Icons.Default.Refresh, "Refresh invitations") }
                                }
                                if (guestInvitationsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (guestInvitations.isEmpty() && !guestInvitationsLoading) Text("No pending guest invitations.")
                                guestInvitations.forEach { invitation ->
                                    val invitationId = invitation["invitationId"] as? String ?: ""
                                    val roomId = invitation["roomId"] as? String ?: ""
                                    val hostUid = invitation["hostUid"] as? String ?: ""
                                    Text((invitation["hostName"] as? String ?: "Creator") + " invited you to " +
                                        (invitation["roomTitle"] as? String ?: "Live"))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(enabled = !busy && invitationId.isNotBlank() && guestInvitationBusyId.isBlank(), onClick = {
                                            guestInvitationBusyId = invitationId
                                            guestInvitationMessage = ""
                                            functions.getHttpsCallable("respondToLiveArenaGuestInvite")
                                                .call(hashMapOf("invitationId" to invitationId, "decision" to "accept"))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    guestInvitationBusyId = ""
                                                    if (data?.get("success") == true) {
                                                        guestInvitationMessage = ""
                                                        guestInvitations = guestInvitations.filterNot { it["invitationId"] == invitationId }
                                                        connectToLiveRoom(roomId, invitation["roomTitle"] as? String ?: "Live", false, hostUid)
                                                    } else {
                                                        guestInvitations = guestInvitations.filterNot { it["invitationId"] == invitationId }
                                                        guestInvitationMessage = "This invitation has expired."
                                                    }
                                                }
                                                .addOnFailureListener { error ->
                                                    guestInvitationBusyId = ""
                                                    guestInvitationMessage = error.localizedMessage ?: "Could not accept invitation."
                                                }
                                        }) { Text(if (guestInvitationBusyId == invitationId) "Joining…" else "Accept & Join") }
                                        OutlinedButton(enabled = invitationId.isNotBlank() && guestInvitationBusyId.isBlank(), onClick = {
                                            guestInvitationBusyId = invitationId
                                            guestInvitationMessage = ""
                                            functions.getHttpsCallable("respondToLiveArenaGuestInvite")
                                                .call(hashMapOf("invitationId" to invitationId, "decision" to "decline"))
                                                .addOnSuccessListener { result ->
                                                    guestInvitationBusyId = ""
                                                    guestInvitations = guestInvitations.filterNot { it["invitationId"] == invitationId }
                                                    val data = result.data as? Map<*, *>
                                                    if (data?.get("success") != true) guestInvitationMessage = "This invitation has expired."
                                                    else guestInvitationMessage = ""
                                                }
                                                .addOnFailureListener { error ->
                                                    guestInvitationBusyId = ""
                                                    guestInvitationMessage = error.localizedMessage ?: "Could not decline invitation."
                                                }
                                        }) { Text(if (guestInvitationBusyId == invitationId) "Please wait…" else "Decline") }
                                    }
                                }
                                if (guestInvitationMessage.isNotBlank()) Text(guestInvitationMessage, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                }
                "Admin Reports" -> item { LiveArenaAdminReportsScreen() }
                "Discover" -> {
                    val visibleRooms = rooms.filter { room ->
                        (room["hostUid"] as? String) != uid && run {
                        val query = discoverSearch.trim()
                        val roomBattleId = room["battleId"] as? String ?: ""
                        val roomBattleMode = room["battleMode"] as? String ?: "battle"
                        val roomType = if (roomBattleId.isNotBlank()) {
                            if (roomBattleMode == "debate") "Debate" else "Battle"
                        } else "Live"
                        val searchable = ((room["hostName"] as? String).orEmpty() + " " +
                            (room["title"] as? String).orEmpty() + " " + roomType)
                        val matchesQuery = query.isBlank() || searchable.contains(query, ignoreCase = true)
                        val roomVisibility = room["visibility"] as? String ?: if (room["locked"] == true) "private" else "public"
                        val matchesFilter = when (discoverFilter) {
                            "Public" -> roomVisibility == "public"
                            "Private" -> roomVisibility == "private"
                            "Battle" -> roomBattleId.isNotBlank() && roomBattleMode != "debate"
                            "Debate" -> roomBattleId.isNotBlank() && roomBattleMode == "debate"
                            else -> true
                        }
                        matchesQuery && matchesFilter
                        }
                    }.let { filtered ->
                        if (discoverFilter == "Popular") filtered.sortedByDescending {
                            (it["viewerCount"] as? Number)?.toInt() ?: 0
                        } else filtered
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Live now", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { refreshRooms() }, enabled = !roomsLoading) { Icon(Icons.Default.Refresh, "Refresh") }
                        }
                        OutlinedTextField(
                            value = discoverSearch,
                            onValueChange = { discoverSearch = it.take(60) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Search creator or Live title") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (discoverSearch.isNotBlank()) IconButton(onClick = { discoverSearch = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            listOf("All", "Public", "Private", "Popular", "Battle", "Debate").forEach { filter ->
                                FilterChip(
                                    selected = discoverFilter == filter,
                                    onClick = { discoverFilter = filter },
                                    label = { Text(filter) }
                                )
                            }
                        }
                        if (roomsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (rooms.isEmpty()) EmptyLiveCard(Icons.Default.LiveTv, "No creators are live right now", "Live rooms will appear here.")
                        else if (visibleRooms.isEmpty()) Text("No Live rooms match this search or filter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(visibleRooms.chunked(2)) { pair ->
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
                                        val cardBattleId = room["battleId"] as? String ?: ""
                                        if (cardBattleId.isNotBlank()) {
                                            Text(
                                                if ((room["battleMode"] as? String) == "debate") "DEBATE LIVE" else "BATTLE LIVE",
                                                color = LiveOrange,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            )
                                        }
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
                                                else {
                                                    val battleRoomId = room["battleId"] as? String ?: ""
                                                    val battleHostA = room["battleHostAUid"] as? String ?: ""
                                                    val battleHostB = room["battleHostBUid"] as? String ?: ""
                                                    val battleRecipient = when (uid) {
                                                        battleHostA -> battleHostB
                                                        battleHostB -> battleHostA
                                                        else -> battleHostA
                                                    }
                                                    connectToLiveRoom(
                                                        roomId,
                                                        room["title"] as? String ?: "Live",
                                                        (room["hostUid"] as? String) == uid,
                                                        room["hostUid"] as? String ?: "",
                                                        battleRoomId,
                                                        battleRecipient,
                                                        room["battleMode"] as? String ?: "battle",
                                                        battleHostA,
                                                        battleHostB
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text(if (busy) "Please wait…" else "Join") }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                "Go Live" -> item {
                    val myRoom = rooms.firstOrNull { (it["hostUid"] as? String) == uid }
                    if (myRoom != null) {
                        val roomId = myRoom["roomId"] as? String ?: ""
                        val roomTitle = myRoom["title"] as? String ?: "My Live Room"
                        val roomIsLive = (myRoom["status"] as? String) == "live"
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.FiberManualRecord, null, tint = if (roomIsLive) Color.Red else Color.Gray, modifier = Modifier.size(11.dp))
                                    Text(if (roomIsLive) " YOUR ROOM • LIVE" else " YOUR ROOM • OFFLINE",
                                        color = if (roomIsLive) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                }
                                Text(roomTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(if (roomIsLive) "Your stream is live now." else "Your room is saved. It stays offline until you press Go Live.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(onClick = {
                                    if (roomId.isNotBlank()) connectToLiveRoom(roomId, roomTitle, true, uid)
                                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (busy) "Please wait…" else if (roomIsLive) "Open my Live room" else "Go Live")
                                }
                                if (!roomIsLive) OutlinedButton(onClick = {
                                    deletingRoomId = roomId
                                    showDeleteRoomDialog = true
                                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Delete room") }
                            }
                        }
                    } else {
                        EmptyLiveCard(Icons.Default.Videocam, "Go Live", "Create your Live room once. It will remain saved and offline until you start streaming.")
                        Button(onClick = { showRoomDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Create room") }
                    }
                }
                "Battle" -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EmptyLiveCard(Icons.Default.EmojiEvents, "Live Battle & Debate", "Invite another registered Live creator by Live ID. Gifts sent during an active battle add to the recipient's score.")
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Battle invitations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { refreshBattleInvitations() }, enabled = !battleInvitationsLoading) {
                                        Icon(Icons.Default.Refresh, "Refresh battle invitations")
                                    }
                                }
                                if (battleInvitationsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (battleInvitationMessage.isNotBlank()) {
                                    Text(battleInvitationMessage, color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                val incomingInvites = battleInvitations.filter {
                                    it["hostBUid"] == uid && it["status"] == "pending"
                                }
                                val otherBattles = battleInvitations.filter {
                                    it["status"] != "pending" || it["hostBUid"] != uid
                                }
                                if (incomingInvites.isEmpty()) {
                                    Text("No incoming battle invitations.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                incomingInvites.forEach { invite ->
                                    val inviteId = invite["battleId"] as? String ?: ""
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(invite["topic"] as? String ?: "Battle invitation", fontWeight = FontWeight.SemiBold)
                                        Text("From: " + (invite["hostAUid"] as? String ?: "PPA CONNECT creator"), style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(enabled = !battleBusy && inviteId.isNotBlank(), onClick = {
                                                battleBusy = true
                                                functions.getHttpsCallable("respondToLiveArenaBattle")
                                                    .call(hashMapOf("battleId" to inviteId, "response" to "accept"))
                                                    .addOnSuccessListener {
                                                        battleId = inviteId
                                                        battleOpponentUid = invite["hostAUid"] as? String ?: ""
                                                        battleTopic = invite["topic"] as? String ?: ""
                                                        battleMode = invite["mode"] as? String ?: "battle"
                                                        battleStatus = "accepted"
                                                        battleBusy = false
                                                        battleInvitationMessage = ""
                                                        refreshBattleInvitations()
                                                    }
                                                    .addOnFailureListener { error ->
                                                        battleBusy = false
                                                        battleInvitationMessage = error.localizedMessage ?: "Could not accept invitation."
                                                    }
                                            }) { Text("Accept") }
                                            OutlinedButton(enabled = !battleBusy && inviteId.isNotBlank(), onClick = {
                                                battleBusy = true
                                                functions.getHttpsCallable("respondToLiveArenaBattle")
                                                    .call(hashMapOf("battleId" to inviteId, "response" to "reject"))
                                                    .addOnSuccessListener {
                                                        battleBusy = false
                                                        battleInvitationMessage = ""
                                                        refreshBattleInvitations()
                                                    }
                                                    .addOnFailureListener { error ->
                                                        battleBusy = false
                                                        battleInvitationMessage = error.localizedMessage ?: "Could not reject invitation."
                                                    }
                                            }) { Text("Reject") }
                                        }
                                    }
                                    HorizontalDivider()
                                }
                                Text("Battle history", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    listOf("All", "Live", "Accepted", "Completed").forEach { filter ->
                                        FilterChip(
                                            selected = battleHistoryFilter == filter,
                                            onClick = { battleHistoryFilter = filter },
                                            label = { Text(filter) }
                                        )
                                    }
                                }
                                val filteredBattles = otherBattles.filter { battle ->
                                    when (battleHistoryFilter) {
                                        "Live" -> battle["status"] == "live"
                                        "Accepted" -> battle["status"] == "accepted"
                                        "Completed" -> battle["status"] == "ended"
                                        else -> true
                                    }
                                }
                                if (filteredBattles.isEmpty()) {
                                    Text(
                                        when (battleHistoryFilter) {
                                            "Live" -> "No live battles right now."
                                            "Accepted" -> "No accepted battles waiting to start."
                                            "Completed" -> "No completed battle results yet."
                                            else -> "Your battle history will appear here."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                filteredBattles.take(20).forEach { battle ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        val listedStatus = battle["status"] as? String ?: "unknown"
                                        val listedWinnerUid = battle["winnerUid"] as? String
                                        val listedResult = if (listedStatus == "ended") {
                                            when (listedWinnerUid) {
                                                uid -> "You won"
                                                null, "" -> "Draw"
                                                else -> "You lost"
                                            }
                                        } else null
                                        val scoreA = (battle["scoreA"] as? Number)?.toInt() ?: 0
                                        val scoreB = (battle["scoreB"] as? Number)?.toInt() ?: 0
                                        Text(
                                            (battle["topic"] as? String ?: "Battle") + " · " +
                                                listedStatus.replaceFirstChar { it.uppercase() },
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Score $scoreA - $scoreB" + (listedResult?.let { " · $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (listedResult == "You won") LiveBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val listedBattleId = battle["battleId"] as? String ?: ""
                                        val listedRoomId = battle["roomId"] as? String ?: ""
                                        if (battle["hostAUid"] == uid && battle["status"] == "accepted") {
                                            TextButton(onClick = {
                                                battleId = listedBattleId
                                                battleOpponentUid = battle["hostBUid"] as? String ?: ""
                                                battleTopic = battle["topic"] as? String ?: ""
                                                battleMode = battle["mode"] as? String ?: "battle"
                                                battleStatus = "accepted"
                                                giftMessage = "Accepted invitation selected. You can start the battle."
                                            }) { Text("Select to start") }
                                        }
                                        if (battle["hostBUid"] == uid && battle["status"] == "live" && listedRoomId.isNotBlank()) {
                                            TextButton(enabled = !busy, onClick = {
                                                battleId = listedBattleId
                                                battleOpponentUid = battle["hostAUid"] as? String ?: ""
                                                battleTopic = battle["topic"] as? String ?: ""
                                                battleMode = battle["mode"] as? String ?: "battle"
                                                battleStatus = "live"
                                                connectToLiveRoom(listedRoomId, if (battleMode == "debate") "Debate: $battleTopic" else "Battle: $battleTopic", false,
                                                    battleOpponentUid, battleId, battleOpponentUid, battleMode,
                                                    battle["hostAUid"] as? String ?: "", battle["hostBUid"] as? String ?: "")
                                            }) { Text("Join Battle Live") }
                                        }
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Create a 1v1 session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = battleMode == "battle", onClick = { battleMode = "battle" }, label = { Text("Battle") })
                                    FilterChip(selected = battleMode == "debate", onClick = { battleMode = "debate" }, label = { Text("Debate") })
                                }
                                Text(if (battleMode == "debate") "Debate: two speakers alternate 60-second turns. Gifts contribute to the final score." else "Battle: gifts sent by viewers and participants contribute to the score.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedTextField(
                                    value = battleOpponentLiveId,
                                    onValueChange = { battleOpponentLiveId = it.trim().uppercase().take(11) },
                                    label = { Text("Opponent PPA Live ID") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    enabled = battleStatus == "none" || battleStatus == "ended"
                                )
                                OutlinedTextField(
                                    value = battleTopic,
                                    onValueChange = { battleTopic = it.take(160) },
                                    label = { Text("Battle / debate topic") },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = battleStatus == "none" || battleStatus == "ended"
                                )
                                if (battleId.isNotBlank()) {
                                    Text("Battle ID: $battleId", style = MaterialTheme.typography.bodySmall)
                                    Text("Status: $battleStatus", fontWeight = FontWeight.SemiBold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        enabled = !battleBusy && Regex("^PPA[0-9A-F]{8}$").matches(battleOpponentLiveId) && battleTopic.isNotBlank() &&
                                            (battleStatus == "none" || battleStatus == "ended"),
                                        onClick = {
                                            battleBusy = true
                                            giftMessage = ""
                                            functions.getHttpsCallable("createLiveArenaBattle")
                                                .call(hashMapOf("opponentLiveId" to battleOpponentLiveId.trim().uppercase(), "topic" to battleTopic.trim(), "mode" to battleMode))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    battleId = data?.get("battleId") as? String ?: ""
                                                    battleOpponentUid = data?.get("opponentUid") as? String ?: ""
                                                    battleStatus = data?.get("status") as? String ?: "pending"
                                                    battleBusy = false
                                                    giftMessage = if (battleId.isBlank()) "Battle ID was not returned." else "Battle invitation created."
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Could not create battle."
                                                }
                                        }
                                    ) { Text("Create invite") }
                                    Button(
                                        enabled = !battleBusy && battleId.isNotBlank() && battleStatus == "accepted",
                                        onClick = {
                                            battleBusy = true
                                            functions.getHttpsCallable("startLiveArenaBattle")
                                                .call(hashMapOf("battleId" to battleId))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    val roomId = data?.get("roomId") as? String ?: ""
                                                    battleStatus = "live"
                                                    battleBusy = false
                                                    if (roomId.isBlank()) {
                                                        giftMessage = "Battle started, but the shared video room ID was not returned."
                                                    } else {
                                                        giftMessage = "Connecting both creators to the same Battle Live room…"
                                                        connectToLiveRoom(roomId, if (battleMode == "debate") "Debate: $battleTopic" else "Battle: $battleTopic", true, uid, battleId, battleOpponentUid, battleMode, uid, battleOpponentUid)
                                                    }
                                                    refreshBattleInvitations()
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Could not start battle."
                                                }
                                        }
                                    ) { Text("Start") }
                                    OutlinedButton(
                                        enabled = !battleBusy && battleId.isNotBlank() && battleStatus == "live",
                                        onClick = {
                                            battleBusy = true
                                            functions.getHttpsCallable("endLiveArenaBattle")
                                                .call(hashMapOf("battleId" to battleId))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    battleStatus = "ended"
                                                    val scoreA = (data?.get("scoreA") as? Number)?.toInt() ?: 0
                                                    val scoreB = (data?.get("scoreB") as? Number)?.toInt() ?: 0
                                                    giftMessage = "Battle ended. Final score: $scoreA - $scoreB"
                                                    battleBusy = false
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Could not end battle."
                                                }
                                        }
                                    ) { Text("End") }
                                }
                                if (battleBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (giftMessage.isNotBlank()) Text(giftMessage, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Gift catalog", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { refreshGiftCatalog() }, enabled = !giftsLoading) { Icon(Icons.Default.Refresh, "Refresh gifts") }
                        }
                        if (giftsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (giftCatalog.isEmpty()) Text("No active gifts are available yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        giftCatalog.forEach { gift ->
                            val giftId = gift["giftId"] as? String ?: ""
                            val giftName = gift["name"] as? String ?: "Gift"
                            val price = (gift["coinPrice"] as? Number)?.toInt() ?: 0
                            Card(Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(giftName, fontWeight = FontWeight.Bold)
                                        Text("$price coins", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Button(
                                        enabled = !battleBusy && battleStatus == "live" && battleId.isNotBlank() &&
                                            battleOpponentUid.isNotBlank() && giftId.isNotBlank(),
                                        onClick = {
                                            battleBusy = true
                                            giftMessage = ""
                                            functions.getHttpsCallable("sendLiveArenaGift")
                                                .call(hashMapOf(
                                                    "receiverUid" to battleOpponentUid,
                                                    "giftId" to giftId,
                                                    "quantity" to 1,
                                                    "battleId" to battleId,
                                                    "idempotencyKey" to UUID.randomUUID().toString()
                                                ))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    val spent = (data?.get("coinsSpent") as? Number)?.toInt() ?: 0
                                                    val left = (data?.get("coinsLeft") as? Number)?.toInt()
                                                    giftMessage = if (data?.get("duplicate") == true) "Gift request already processed."
                                                        else "Gift sent. $spent coins spent" + (left?.let { ", $it coins left." } ?: ".")
                                                    battleBusy = false
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Gift could not be sent."
                                                }
                                        }
                                    ) { Text("Send") }
                                }
                            }
                        }
                        Text("Gift sending requires an active battle and sufficient purchased coins. Buy Coins from your Wallet.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                "Private" -> {
                    val privateRooms = rooms.filter { room ->
                        (room["visibility"] as? String ?: if (room["locked"] == true) "private" else "public") == "private"
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Private Live Rooms", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Discover locked rooms and their entry requirements.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { refreshRooms() }, enabled = !roomsLoading) {
                                Icon(Icons.Default.Refresh, "Refresh private rooms")
                            }
                        }
                    }
                    if (roomsLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (!roomsLoading && privateRooms.isEmpty()) {
                        item { EmptyLiveCard(Icons.Default.Lock, "No private rooms live", "When a creator starts a private Live room, it will appear here with its entry coin requirement.") }
                    }
                    items(privateRooms) { room ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(room["hostName"] as? String ?: "Creator", fontWeight = FontWeight.Bold)
                                    Text(room["title"] as? String ?: "Private Live", style = MaterialTheme.typography.bodyMedium)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Default.Lock, contentDescription = "Private room", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                        Text("Private", style = MaterialTheme.typography.labelMedium)
                                        Text("• " + ((room["entryCoins"] as? Number)?.toInt() ?: 0) + " entry coins", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(((room["viewerCount"] as? Number)?.toInt() ?: 0).toString() + " watching", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(enabled = !busy, onClick = {
                                    val privateRoomId = room["roomId"] as? String
                                    if (privateRoomId.isNullOrBlank()) message = "This private room is missing its ID. Refresh and try again."
                                    else connectToLiveRoom(privateRoomId, room["title"] as? String ?: "Private Live",
                                        (room["hostUid"] as? String) == uid, room["hostUid"] as? String ?: "")
                                }) { Text(if (busy) "Please wait…" else "Open") }
                            }
                        }
                    }
                }
                "Analytics" -> {
                    item { Text("Creator Analytics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Creator Analytics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Gift performance and Live streaming activity • last 7 days and all time",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { refreshCreatorAnalytics() }, enabled = !creatorAnalyticsLoading) {
                                Icon(Icons.Default.Refresh, "Refresh creator analytics")
                            }
                        }
                        if (creatorAnalyticsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (creatorAnalyticsMessage.isNotBlank()) Text(creatorAnalyticsMessage, color = MaterialTheme.colorScheme.error)
                        creatorAnalytics?.let { stats ->
                            val allDiamonds = (stats["diamondsAllTime"] as? Number)?.toLong() ?: 0L
                            val weekDiamonds = (stats["diamonds7d"] as? Number)?.toLong() ?: 0L
                            val allGifts = (stats["giftsReceivedAllTime"] as? Number)?.toInt() ?: 0
                            val weekGifts = (stats["giftsReceived7d"] as? Number)?.toInt() ?: 0
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Diamonds • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(weekDiamonds.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Gifts • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(weekGifts.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time diamonds", style = MaterialTheme.typography.bodySmall)
                                            Text(allDiamonds.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time gifts", style = MaterialTheme.typography.bodySmall)
                                            Text(allGifts.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                val sessions7d = (stats["liveSessions7d"] as? Number)?.toInt() ?: 0
                                val minutes7d = (stats["liveMinutes7d"] as? Number)?.toInt() ?: 0
                                val sessionsAll = (stats["liveSessionsAllTime"] as? Number)?.toInt() ?: 0
                                val minutesAll = (stats["liveMinutesAllTime"] as? Number)?.toInt() ?: 0
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Live sessions • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(sessions7d.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Streaming • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(minutes7d.toString() + " min", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time Live sessions", style = MaterialTheme.typography.bodySmall)
                                            Text(sessionsAll.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time streaming", style = MaterialTheme.typography.bodySmall)
                                            Text(minutesAll.toString() + " min", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                }
                            }
                            if (stats["mayBePartial"] == true) {
                                Text("Showing the latest 500 eligible ledger entries; older gift totals may be incomplete.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (stats["roomsMayBePartial"] == true) {
                                Text("Live session totals use the latest 200 room records and may be incomplete.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (creatorAnalytics == null && !creatorAnalyticsLoading && creatorAnalyticsMessage.isBlank()) {
                            EmptyLiveCard(Icons.Default.Insights, "No gift analytics yet", "Your received-gift statistics will appear here when viewers send eligible gifts.")
                        }
                        Text("Analytics show received creator diamonds, not withdrawable cash. Withdrawals remain disabled until payment and KYC onboarding.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                "Leaderboard" -> {
                    item { Text("Creator Leaderboard", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Creator Leaderboard", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Creator diamond balances • refreshes every 30 seconds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { refreshLeaderboard() }, enabled = !leaderboardLoading) {
                                Icon(Icons.Default.Refresh, "Refresh leaderboard")
                            }
                        }
                        if (leaderboardLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (leaderboardMessage.isNotBlank()) Text(leaderboardMessage, color = MaterialTheme.colorScheme.error)
                        if (!leaderboardLoading && leaderboard.isEmpty() && leaderboardMessage.isBlank()) {
                            EmptyLiveCard(Icons.Default.EmojiEvents, "No leaderboard entries yet", "Creator rankings will appear after eligible gifts are received.")
                        }
                    }
                    items(leaderboard) { entry ->
                        val rank = (entry["rank"] as? Number)?.toInt() ?: 0
                        val creatorName = entry["name"] as? String ?: "Live Creator"
                        val photoUrl = entry["profilePhotoUrl"] as? String ?: ""
                        val diamonds = (entry["diamonds"] as? Number)?.toInt() ?: 0
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (rank in 1..3) listOf("🥇", "🥈", "🥉")[rank - 1] else "#$rank",
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(10.dp))
                                if (photoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = photoUrl,
                                        contentDescription = creatorName,
                                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(50)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(Icons.Default.AccountCircle, contentDescription = creatorName,
                                        modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(creatorName, fontWeight = FontWeight.SemiBold)
                                    Text("Live Arena creator", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("$diamonds diamonds", fontWeight = FontWeight.Bold, color = LiveOrange)
                            }
                        }
                    }
                }
                "KYC & Withdrawal" -> {
                    item {
                        Text("Creator KYC & Withdrawal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("KYC Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Verification", modifier = Modifier.weight(1f))
                                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                        Text("Not enabled yet", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Text("KYC submission is not enabled yet. When withdrawal KYC opens, age and legal identity will be checked at that stage only. Your Live display name does not need to match your legal KYC name.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Divider()
                                Text("Withdrawals", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Minimum withdrawal: 1,000 Diamonds")
                                Text("Diamond payout rate is based on each individual withdrawal request.")
                                Text("1–10,000 Diamonds: Creator ₹30 / 100 • App ₹42 / 100")
                                Text("10,001–1,00,000 Diamonds: Creator ₹35 / 100 • App ₹37 / 100")
                                Text("Above 1,00,000 Diamonds: Creator ₹40 / 100 • App ₹32 / 100")
                                Text("No additional withdrawal fee.")
                                Text("Withdrawal requests require completed payment-provider, business and KYC onboarding, followed by Admin Approval.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedButton(onClick = { message = "KYC and withdrawals will open after payment and business onboarding is enabled." },
                                    enabled = false, modifier = Modifier.fillMaxWidth()) {
                                    Text("KYC verification / Withdraw")
                                }
                            }
                        }
                    }
                }
                "Wallet" -> {
                    item { Text("Creator Wallet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccountBalanceWallet, null, tint = LiveOrange, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Creator Wallet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { refreshWallet() }, enabled = !walletLoading) { Icon(Icons.Default.Refresh, "Refresh wallet") }
                            }
                            if (walletLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("Purchased Coins", style = MaterialTheme.typography.bodySmall)
                                        Text(walletCoins.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("Received Diamonds", style = MaterialTheme.typography.bodySmall)
                                        Text(walletDiamonds.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (walletMessage.isNotBlank()) Text(walletMessage, color = MaterialTheme.colorScheme.error)
                            Text("Buy Coins", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Choose a package. Razorpay Test Mode checkout will open; Coins are credited only after server-side payment verification.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (starterCoinOfferLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            val coinPackages = listOf(49 to 49, 99 to 100, 479 to 500, 949 to 1000, 4599 to 5000)
                            coinPackages.filter { (rupees, _) -> rupees != 49 || starterCoinOfferAvailable }.forEach { (rupees, coins) ->
                                OutlinedButton(
                                    onClick = {
                                        if (busy) return@OutlinedButton
                                        busy = true
                                        walletMessage = ""
                                        functions.getHttpsCallable("createLiveArenaCoinOrder")
                                            .call(mapOf("amountRupees" to rupees))
                                            .addOnSuccessListener { result ->
                                                busy = false
                                                val order = result.data as? Map<*, *>
                                                if (order == null) {
                                                    walletMessage = "Could not prepare payment checkout."
                                                } else {
                                                    onCoinCheckout(order)
                                                }
                                            }
                                            .addOnFailureListener { error ->
                                                busy = false
                                                walletMessage = liveArenaError(error, "Could not create Coin purchase order.")
                                            }
                                    },
                                    enabled = !busy && !(rupees == 49 && starterCoinOfferLoading),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (rupees == 49) "Buy $coins Coins  •  ₹$rupees  •  New Users Only" else "Buy $coins Coins  •  ₹$rupees")
                                }
                            }
                            OutlinedButton(onClick = {
                                refreshWallet()
                                refreshWalletHistory()
                            }, enabled = !walletLoading && !walletHistoryLoading, modifier = Modifier.fillMaxWidth()) { Text("Refresh balance & history") }
                            Divider()
                            Text("Recent Transactions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Showing up to 30 latest wallet movements.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("All", "Coins", "Diamonds", "Gifts").forEach { filter ->
                                    FilterChip(
                                        selected = walletHistoryFilter == filter,
                                        onClick = { walletHistoryFilter = filter },
                                        label = { Text(filter) }
                                    )
                                }
                            }
                            if (walletHistoryLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (walletHistoryMessage.isNotBlank()) {
                                Text(walletHistoryMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            val filteredWalletTransactions = walletTransactions.filter { transaction ->
                                val currency = (transaction["currency"] as? String ?: "").lowercase()
                                val type = (transaction["type"] as? String ?: "").lowercase()
                                when (walletHistoryFilter) {
                                    "Coins" -> currency == "coin" || currency == "coins"
                                    "Diamonds" -> currency == "diamond" || currency == "diamonds"
                                    "Gifts" -> type.contains("gift")
                                    else -> true
                                }
                            }
                            if (!walletHistoryLoading && filteredWalletTransactions.isEmpty() && walletHistoryMessage.isBlank()) {
                                Text(
                                    if (walletTransactions.isEmpty()) "No wallet transactions yet." else "No " + walletHistoryFilter.lowercase() + " transactions in this history.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            filteredWalletTransactions.forEach { transaction ->
                                val type = transaction["type"] as? String ?: "wallet_update"
                                val currency = transaction["currency"] as? String ?: ""
                                val delta = (transaction["delta"] as? Number)?.toInt() ?: 0
                                val createdAt = (transaction["createdAt"] as? String)?.replace("T", " ")?.take(16) ?: "Date unavailable"
                                val label = when (type) {
                                    "gift_sent" -> "Gift sent"
                                    "gift_received" -> "Gift received"
                                    else -> type.replace('_', ' ').replaceFirstChar { it.uppercase() }
                                }
                                val balanceAfter = (transaction["balanceAfter"] as? Number)?.toInt()
                                val sign = if (delta > 0) "+" else ""
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(label, fontWeight = FontWeight.SemiBold)
                                        Text(createdAt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (balanceAfter != null) {
                                            Text("Balance after: $balanceAfter $currency",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text("$sign$delta $currency",
                                        fontWeight = FontWeight.Bold,
                                        color = if (delta >= 0) Color(0xFF16834A) else MaterialTheme.colorScheme.error)
                                }
                                Divider()
                            }
                        }
                    }
                    }
                }
            }
        }
        if (message.isNotBlank()) item { Text(message, color = LiveBlue) }
    }
    }

    if (showDeleteRoomDialog) {
        AlertDialog(
            onDismissRequest = { if (!busy) showDeleteRoomDialog = false },
            title = { Text("Delete Live room?") },
            text = { Text("This permanently deletes your saved offline room. You can create another room later.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    functions.getHttpsCallable("deleteLiveArenaRoom").call(hashMapOf("roomId" to deletingRoomId))
                        .addOnSuccessListener {
                            busy = false
                            showDeleteRoomDialog = false
                            deletingRoomId = ""
                            message = "Live room deleted."
                            refreshRooms()
                        }
                        .addOnFailureListener { error ->
                            busy = false
                            message = error.localizedMessage ?: "Could not delete Live room."
                        }
                }) { Text(if (busy) "Deleting…" else "Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteRoomDialog = false }) { Text("Cancel") }
            }
        )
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
                                    message = "Your Live room is saved and currently Offline. Press Go Live when you are ready."
                                    section = "Go Live"
                                    refreshRooms()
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
}            if (ownLiveId.isNotBlank()) item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Your PPA Live ID", fontWeight = FontWeight.SemiBold)
                            Text(ownLiveId, color = LiveOrange, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            Text("Share this ID so creators can invite you as a guest.", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { android.content.ClipData.newPlainText("PPA Live ID", ownLiveId).let { clip ->
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(clip)
                            message = "Live ID copied."
                        } }) { Icon(Icons.Default.ContentCopy, "Copy Live ID") }
                    }
                }
            }

                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Guest invitations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { refreshGuestInvitations() }, enabled = !guestInvitationsLoading) { Icon(Icons.Default.Refresh, "Refresh invitations") }
                                }
                                if (guestInvitationsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (guestInvitations.isEmpty() && !guestInvitationsLoading) Text("No pending guest invitations.")
                                guestInvitations.forEach { invitation ->
                                    val invitationId = invitation["invitationId"] as? String ?: ""
                                    val roomId = invitation["roomId"] as? String ?: ""
                                    val hostUid = invitation["hostUid"] as? String ?: ""
                                    Text((invitation["hostName"] as? String ?: "Creator") + " invited you to " +
                                        (invitation["roomTitle"] as? String ?: "Live"))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(enabled = !busy && invitationId.isNotBlank() && guestInvitationBusyId.isBlank(), onClick = {
                                            guestInvitationBusyId = invitationId
                                            guestInvitationMessage = ""
                                            functions.getHttpsCallable("respondToLiveArenaGuestInvite")
                                                .call(hashMapOf("invitationId" to invitationId, "decision" to "accept"))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    guestInvitationBusyId = ""
                                                    if (data?.get("success") == true) {
                                                        guestInvitationMessage = ""
                                                        guestInvitations = guestInvitations.filterNot { it["invitationId"] == invitationId }
                                                        connectToLiveRoom(roomId, invitation["roomTitle"] as? String ?: "Live", false, hostUid)
                                                    } else {
                                                        guestInvitations = guestInvitations.filterNot { it["invitationId"] == invitationId }
                                                        guestInvitationMessage = "This invitation has expired."
                                                    }
                                                }
                                                .addOnFailureListener { error ->
                                                    guestInvitationBusyId = ""
                                                    guestInvitationMessage = error.localizedMessage ?: "Could not accept invitation."
                                                }
                                        }) { Text(if (guestInvitationBusyId == invitationId) "Joining…" else "Accept & Join") }
                                        OutlinedButton(enabled = invitationId.isNotBlank() && guestInvitationBusyId.isBlank(), onClick = {
                                            guestInvitationBusyId = invitationId
                                            guestInvitationMessage = ""
                                            functions.getHttpsCallable("respondToLiveArenaGuestInvite")
                                                .call(hashMapOf("invitationId" to invitationId, "decision" to "decline"))
                                                .addOnSuccessListener { result ->
                                                    guestInvitationBusyId = ""
                                                    guestInvitations = guestInvitations.filterNot { it["invitationId"] == invitationId }
                                                    val data = result.data as? Map<*, *>
                                                    if (data?.get("success") != true) guestInvitationMessage = "This invitation has expired."
                                                    else guestInvitationMessage = ""
                                                }
                                                .addOnFailureListener { error ->
                                                    guestInvitationBusyId = ""
                                                    guestInvitationMessage = error.localizedMessage ?: "Could not decline invitation."
                                                }
                                        }) { Text(if (guestInvitationBusyId == invitationId) "Please wait…" else "Decline") }
                                    }
                                }
                                if (guestInvitationMessage.isNotBlank()) Text(guestInvitationMessage, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                }
                "Admin Reports" -> item { LiveArenaAdminReportsScreen() }
                "Discover" -> {
                    val visibleRooms = rooms.filter { room ->
                        (room["hostUid"] as? String) != uid && run {
                        val query = discoverSearch.trim()
                        val roomBattleId = room["battleId"] as? String ?: ""
                        val roomBattleMode = room["battleMode"] as? String ?: "battle"
                        val roomType = if (roomBattleId.isNotBlank()) {
                            if (roomBattleMode == "debate") "Debate" else "Battle"
                        } else "Live"
                        val searchable = ((room["hostName"] as? String).orEmpty() + " " +
                            (room["title"] as? String).orEmpty() + " " + roomType)
                        val matchesQuery = query.isBlank() || searchable.contains(query, ignoreCase = true)
                        val roomVisibility = room["visibility"] as? String ?: if (room["locked"] == true) "private" else "public"
                        val matchesFilter = when (discoverFilter) {
                            "Public" -> roomVisibility == "public"
                            "Private" -> roomVisibility == "private"
                            "Battle" -> roomBattleId.isNotBlank() && roomBattleMode != "debate"
                            "Debate" -> roomBattleId.isNotBlank() && roomBattleMode == "debate"
                            else -> true
                        }
                        matchesQuery && matchesFilter
                        }
                    }.let { filtered ->
                        if (discoverFilter == "Popular") filtered.sortedByDescending {
                            (it["viewerCount"] as? Number)?.toInt() ?: 0
                        } else filtered
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Live now", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { refreshRooms() }, enabled = !roomsLoading) { Icon(Icons.Default.Refresh, "Refresh") }
                        }
                        OutlinedTextField(
                            value = discoverSearch,
                            onValueChange = { discoverSearch = it.take(60) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Search creator or Live title") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (discoverSearch.isNotBlank()) IconButton(onClick = { discoverSearch = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            listOf("All", "Public", "Private", "Popular", "Battle", "Debate").forEach { filter ->
                                FilterChip(
                                    selected = discoverFilter == filter,
                                    onClick = { discoverFilter = filter },
                                    label = { Text(filter) }
                                )
                            }
                        }
                        if (roomsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (rooms.isEmpty()) EmptyLiveCard(Icons.Default.LiveTv, "No creators are live right now", "Live rooms will appear here.")
                        else if (visibleRooms.isEmpty()) Text("No Live rooms match this search or filter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(visibleRooms.chunked(2)) { pair ->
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
                                        val cardBattleId = room["battleId"] as? String ?: ""
                                        if (cardBattleId.isNotBlank()) {
                                            Text(
                                                if ((room["battleMode"] as? String) == "debate") "DEBATE LIVE" else "BATTLE LIVE",
                                                color = LiveOrange,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            )
                                        }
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
                                                else {
                                                    val battleRoomId = room["battleId"] as? String ?: ""
                                                    val battleHostA = room["battleHostAUid"] as? String ?: ""
                                                    val battleHostB = room["battleHostBUid"] as? String ?: ""
                                                    val battleRecipient = when (uid) {
                                                        battleHostA -> battleHostB
                                                        battleHostB -> battleHostA
                                                        else -> battleHostA
                                                    }
                                                    connectToLiveRoom(
                                                        roomId,
                                                        room["title"] as? String ?: "Live",
                                                        (room["hostUid"] as? String) == uid,
                                                        room["hostUid"] as? String ?: "",
                                                        battleRoomId,
                                                        battleRecipient,
                                                        room["battleMode"] as? String ?: "battle",
                                                        battleHostA,
                                                        battleHostB
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text(if (busy) "Please wait…" else "Join") }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                "Go Live" -> item {
                    val myRoom = rooms.firstOrNull { (it["hostUid"] as? String) == uid }
                    if (myRoom != null) {
                        val roomId = myRoom["roomId"] as? String ?: ""
                        val roomTitle = myRoom["title"] as? String ?: "My Live Room"
                        val roomIsLive = (myRoom["status"] as? String) == "live"
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.FiberManualRecord, null, tint = if (roomIsLive) Color.Red else Color.Gray, modifier = Modifier.size(11.dp))
                                    Text(if (roomIsLive) " YOUR ROOM • LIVE" else " YOUR ROOM • OFFLINE",
                                        color = if (roomIsLive) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                }
                                Text(roomTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(if (roomIsLive) "Your stream is live now." else "Your room is saved. It stays offline until you press Go Live.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(onClick = {
                                    if (roomId.isNotBlank()) connectToLiveRoom(roomId, roomTitle, true, uid)
                                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (busy) "Please wait…" else if (roomIsLive) "Open my Live room" else "Go Live")
                                }
                                if (!roomIsLive) OutlinedButton(onClick = {
                                    deletingRoomId = roomId
                                    showDeleteRoomDialog = true
                                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Delete room") }
                            }
                        }
                    } else {
                        EmptyLiveCard(Icons.Default.Videocam, "Go Live", "Create your Live room once. It will remain saved and offline until you start streaming.")
                        Button(onClick = { showRoomDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Create room") }
                    }
                }
                "Battle" -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EmptyLiveCard(Icons.Default.EmojiEvents, "Live Battle & Debate", "Invite another registered Live creator by Live ID. Gifts sent during an active battle add to the recipient's score.")
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Battle invitations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { refreshBattleInvitations() }, enabled = !battleInvitationsLoading) {
                                        Icon(Icons.Default.Refresh, "Refresh battle invitations")
                                    }
                                }
                                if (battleInvitationsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (battleInvitationMessage.isNotBlank()) {
                                    Text(battleInvitationMessage, color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                val incomingInvites = battleInvitations.filter {
                                    it["hostBUid"] == uid && it["status"] == "pending"
                                }
                                val otherBattles = battleInvitations.filter {
                                    it["status"] != "pending" || it["hostBUid"] != uid
                                }
                                if (incomingInvites.isEmpty()) {
                                    Text("No incoming battle invitations.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                incomingInvites.forEach { invite ->
                                    val inviteId = invite["battleId"] as? String ?: ""
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(invite["topic"] as? String ?: "Battle invitation", fontWeight = FontWeight.SemiBold)
                                        Text("From: " + (invite["hostAUid"] as? String ?: "PPA CONNECT creator"), style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(enabled = !battleBusy && inviteId.isNotBlank(), onClick = {
                                                battleBusy = true
                                                functions.getHttpsCallable("respondToLiveArenaBattle")
                                                    .call(hashMapOf("battleId" to inviteId, "response" to "accept"))
                                                    .addOnSuccessListener {
                                                        battleId = inviteId
                                                        battleOpponentUid = invite["hostAUid"] as? String ?: ""
                                                        battleTopic = invite["topic"] as? String ?: ""
                                                        battleMode = invite["mode"] as? String ?: "battle"
                                                        battleStatus = "accepted"
                                                        battleBusy = false
                                                        battleInvitationMessage = ""
                                                        refreshBattleInvitations()
                                                    }
                                                    .addOnFailureListener { error ->
                                                        battleBusy = false
                                                        battleInvitationMessage = error.localizedMessage ?: "Could not accept invitation."
                                                    }
                                            }) { Text("Accept") }
                                            OutlinedButton(enabled = !battleBusy && inviteId.isNotBlank(), onClick = {
                                                battleBusy = true
                                                functions.getHttpsCallable("respondToLiveArenaBattle")
                                                    .call(hashMapOf("battleId" to inviteId, "response" to "reject"))
                                                    .addOnSuccessListener {
                                                        battleBusy = false
                                                        battleInvitationMessage = ""
                                                        refreshBattleInvitations()
                                                    }
                                                    .addOnFailureListener { error ->
                                                        battleBusy = false
                                                        battleInvitationMessage = error.localizedMessage ?: "Could not reject invitation."
                                                    }
                                            }) { Text("Reject") }
                                        }
                                    }
                                    HorizontalDivider()
                                }
                                Text("Battle history", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    listOf("All", "Live", "Accepted", "Completed").forEach { filter ->
                                        FilterChip(
                                            selected = battleHistoryFilter == filter,
                                            onClick = { battleHistoryFilter = filter },
                                            label = { Text(filter) }
                                        )
                                    }
                                }
                                val filteredBattles = otherBattles.filter { battle ->
                                    when (battleHistoryFilter) {
                                        "Live" -> battle["status"] == "live"
                                        "Accepted" -> battle["status"] == "accepted"
                                        "Completed" -> battle["status"] == "ended"
                                        else -> true
                                    }
                                }
                                if (filteredBattles.isEmpty()) {
                                    Text(
                                        when (battleHistoryFilter) {
                                            "Live" -> "No live battles right now."
                                            "Accepted" -> "No accepted battles waiting to start."
                                            "Completed" -> "No completed battle results yet."
                                            else -> "Your battle history will appear here."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                filteredBattles.take(20).forEach { battle ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        val listedStatus = battle["status"] as? String ?: "unknown"
                                        val listedWinnerUid = battle["winnerUid"] as? String
                                        val listedResult = if (listedStatus == "ended") {
                                            when (listedWinnerUid) {
                                                uid -> "You won"
                                                null, "" -> "Draw"
                                                else -> "You lost"
                                            }
                                        } else null
                                        val scoreA = (battle["scoreA"] as? Number)?.toInt() ?: 0
                                        val scoreB = (battle["scoreB"] as? Number)?.toInt() ?: 0
                                        Text(
                                            (battle["topic"] as? String ?: "Battle") + " · " +
                                                listedStatus.replaceFirstChar { it.uppercase() },
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Score $scoreA - $scoreB" + (listedResult?.let { " · $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (listedResult == "You won") LiveBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val listedBattleId = battle["battleId"] as? String ?: ""
                                        val listedRoomId = battle["roomId"] as? String ?: ""
                                        if (battle["hostAUid"] == uid && battle["status"] == "accepted") {
                                            TextButton(onClick = {
                                                battleId = listedBattleId
                                                battleOpponentUid = battle["hostBUid"] as? String ?: ""
                                                battleTopic = battle["topic"] as? String ?: ""
                                                battleMode = battle["mode"] as? String ?: "battle"
                                                battleStatus = "accepted"
                                                giftMessage = "Accepted invitation selected. You can start the battle."
                                            }) { Text("Select to start") }
                                        }
                                        if (battle["hostBUid"] == uid && battle["status"] == "live" && listedRoomId.isNotBlank()) {
                                            TextButton(enabled = !busy, onClick = {
                                                battleId = listedBattleId
                                                battleOpponentUid = battle["hostAUid"] as? String ?: ""
                                                battleTopic = battle["topic"] as? String ?: ""
                                                battleMode = battle["mode"] as? String ?: "battle"
                                                battleStatus = "live"
                                                connectToLiveRoom(listedRoomId, if (battleMode == "debate") "Debate: $battleTopic" else "Battle: $battleTopic", false,
                                                    battleOpponentUid, battleId, battleOpponentUid, battleMode,
                                                    battle["hostAUid"] as? String ?: "", battle["hostBUid"] as? String ?: "")
                                            }) { Text("Join Battle Live") }
                                        }
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Create a 1v1 session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = battleMode == "battle", onClick = { battleMode = "battle" }, label = { Text("Battle") })
                                    FilterChip(selected = battleMode == "debate", onClick = { battleMode = "debate" }, label = { Text("Debate") })
                                }
                                Text(if (battleMode == "debate") "Debate: two speakers alternate 60-second turns. Gifts contribute to the final score." else "Battle: gifts sent by viewers and participants contribute to the score.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedTextField(
                                    value = battleOpponentLiveId,
                                    onValueChange = { battleOpponentLiveId = it.trim().uppercase().take(11) },
                                    label = { Text("Opponent PPA Live ID") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    enabled = battleStatus == "none" || battleStatus == "ended"
                                )
                                OutlinedTextField(
                                    value = battleTopic,
                                    onValueChange = { battleTopic = it.take(160) },
                                    label = { Text("Battle / debate topic") },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = battleStatus == "none" || battleStatus == "ended"
                                )
                                if (battleId.isNotBlank()) {
                                    Text("Battle ID: $battleId", style = MaterialTheme.typography.bodySmall)
                                    Text("Status: $battleStatus", fontWeight = FontWeight.SemiBold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        enabled = !battleBusy && Regex("^PPA[0-9A-F]{8}$").matches(battleOpponentLiveId) && battleTopic.isNotBlank() &&
                                            (battleStatus == "none" || battleStatus == "ended"),
                                        onClick = {
                                            battleBusy = true
                                            giftMessage = ""
                                            functions.getHttpsCallable("createLiveArenaBattle")
                                                .call(hashMapOf("opponentLiveId" to battleOpponentLiveId.trim().uppercase(), "topic" to battleTopic.trim(), "mode" to battleMode))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    battleId = data?.get("battleId") as? String ?: ""
                                                    battleOpponentUid = data?.get("opponentUid") as? String ?: ""
                                                    battleStatus = data?.get("status") as? String ?: "pending"
                                                    battleBusy = false
                                                    giftMessage = if (battleId.isBlank()) "Battle ID was not returned." else "Battle invitation created."
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Could not create battle."
                                                }
                                        }
                                    ) { Text("Create invite") }
                                    Button(
                                        enabled = !battleBusy && battleId.isNotBlank() && battleStatus == "accepted",
                                        onClick = {
                                            battleBusy = true
                                            functions.getHttpsCallable("startLiveArenaBattle")
                                                .call(hashMapOf("battleId" to battleId))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    val roomId = data?.get("roomId") as? String ?: ""
                                                    battleStatus = "live"
                                                    battleBusy = false
                                                    if (roomId.isBlank()) {
                                                        giftMessage = "Battle started, but the shared video room ID was not returned."
                                                    } else {
                                                        giftMessage = "Connecting both creators to the same Battle Live room…"
                                                        connectToLiveRoom(roomId, if (battleMode == "debate") "Debate: $battleTopic" else "Battle: $battleTopic", true, uid, battleId, battleOpponentUid, battleMode, uid, battleOpponentUid)
                                                    }
                                                    refreshBattleInvitations()
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Could not start battle."
                                                }
                                        }
                                    ) { Text("Start") }
                                    OutlinedButton(
                                        enabled = !battleBusy && battleId.isNotBlank() && battleStatus == "live",
                                        onClick = {
                                            battleBusy = true
                                            functions.getHttpsCallable("endLiveArenaBattle")
                                                .call(hashMapOf("battleId" to battleId))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    battleStatus = "ended"
                                                    val scoreA = (data?.get("scoreA") as? Number)?.toInt() ?: 0
                                                    val scoreB = (data?.get("scoreB") as? Number)?.toInt() ?: 0
                                                    giftMessage = "Battle ended. Final score: $scoreA - $scoreB"
                                                    battleBusy = false
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Could not end battle."
                                                }
                                        }
                                    ) { Text("End") }
                                }
                                if (battleBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if (giftMessage.isNotBlank()) Text(giftMessage, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Gift catalog", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { refreshGiftCatalog() }, enabled = !giftsLoading) { Icon(Icons.Default.Refresh, "Refresh gifts") }
                        }
                        if (giftsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (giftCatalog.isEmpty()) Text("No active gifts are available yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        giftCatalog.forEach { gift ->
                            val giftId = gift["giftId"] as? String ?: ""
                            val giftName = gift["name"] as? String ?: "Gift"
                            val price = (gift["coinPrice"] as? Number)?.toInt() ?: 0
                            Card(Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(giftName, fontWeight = FontWeight.Bold)
                                        Text("$price coins", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Button(
                                        enabled = !battleBusy && battleStatus == "live" && battleId.isNotBlank() &&
                                            battleOpponentUid.isNotBlank() && giftId.isNotBlank(),
                                        onClick = {
                                            battleBusy = true
                                            giftMessage = ""
                                            functions.getHttpsCallable("sendLiveArenaGift")
                                                .call(hashMapOf(
                                                    "receiverUid" to battleOpponentUid,
                                                    "giftId" to giftId,
                                                    "quantity" to 1,
                                                    "battleId" to battleId,
                                                    "idempotencyKey" to UUID.randomUUID().toString()
                                                ))
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    val spent = (data?.get("coinsSpent") as? Number)?.toInt() ?: 0
                                                    val left = (data?.get("coinsLeft") as? Number)?.toInt()
                                                    giftMessage = if (data?.get("duplicate") == true) "Gift request already processed."
                                                        else "Gift sent. $spent coins spent" + (left?.let { ", $it coins left." } ?: ".")
                                                    battleBusy = false
                                                }
                                                .addOnFailureListener { error ->
                                                    battleBusy = false
                                                    giftMessage = error.localizedMessage ?: "Gift could not be sent."
                                                }
                                        }
                                    ) { Text("Send") }
                                }
                            }
                        }
                        Text("Gift sending requires an active battle and sufficient purchased coins. Buy Coins from your Wallet.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                "Private" -> {
                    val privateRooms = rooms.filter { room ->
                        (room["visibility"] as? String ?: if (room["locked"] == true) "private" else "public") == "private"
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Private Live Rooms", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Discover locked rooms and their entry requirements.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { refreshRooms() }, enabled = !roomsLoading) {
                                Icon(Icons.Default.Refresh, "Refresh private rooms")
                            }
                        }
                    }
                    if (roomsLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (!roomsLoading && privateRooms.isEmpty()) {
                        item { EmptyLiveCard(Icons.Default.Lock, "No private rooms live", "When a creator starts a private Live room, it will appear here with its entry coin requirement.") }
                    }
                    items(privateRooms) { room ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(room["hostName"] as? String ?: "Creator", fontWeight = FontWeight.Bold)
                                    Text(room["title"] as? String ?: "Private Live", style = MaterialTheme.typography.bodyMedium)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Default.Lock, contentDescription = "Private room", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                        Text("Private", style = MaterialTheme.typography.labelMedium)
                                        Text("• " + ((room["entryCoins"] as? Number)?.toInt() ?: 0) + " entry coins", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(((room["viewerCount"] as? Number)?.toInt() ?: 0).toString() + " watching", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(enabled = !busy, onClick = {
                                    val privateRoomId = room["roomId"] as? String
                                    if (privateRoomId.isNullOrBlank()) message = "This private room is missing its ID. Refresh and try again."
                                    else connectToLiveRoom(privateRoomId, room["title"] as? String ?: "Private Live",
                                        (room["hostUid"] as? String) == uid, room["hostUid"] as? String ?: "")
                                }) { Text(if (busy) "Please wait…" else "Open") }
                            }
                        }
                    }
                }
                "Analytics" -> {
                    item { Text("Creator Analytics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Creator Analytics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Gift performance and Live streaming activity • last 7 days and all time",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { refreshCreatorAnalytics() }, enabled = !creatorAnalyticsLoading) {
                                Icon(Icons.Default.Refresh, "Refresh creator analytics")
                            }
                        }
                        if (creatorAnalyticsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (creatorAnalyticsMessage.isNotBlank()) Text(creatorAnalyticsMessage, color = MaterialTheme.colorScheme.error)
                        creatorAnalytics?.let { stats ->
                            val allDiamonds = (stats["diamondsAllTime"] as? Number)?.toLong() ?: 0L
                            val weekDiamonds = (stats["diamonds7d"] as? Number)?.toLong() ?: 0L
                            val allGifts = (stats["giftsReceivedAllTime"] as? Number)?.toInt() ?: 0
                            val weekGifts = (stats["giftsReceived7d"] as? Number)?.toInt() ?: 0
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Diamonds • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(weekDiamonds.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Gifts • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(weekGifts.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time diamonds", style = MaterialTheme.typography.bodySmall)
                                            Text(allDiamonds.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time gifts", style = MaterialTheme.typography.bodySmall)
                                            Text(allGifts.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                val sessions7d = (stats["liveSessions7d"] as? Number)?.toInt() ?: 0
                                val minutes7d = (stats["liveMinutes7d"] as? Number)?.toInt() ?: 0
                                val sessionsAll = (stats["liveSessionsAllTime"] as? Number)?.toInt() ?: 0
                                val minutesAll = (stats["liveMinutesAllTime"] as? Number)?.toInt() ?: 0
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Live sessions • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(sessions7d.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("Streaming • 7 days", style = MaterialTheme.typography.bodySmall)
                                            Text(minutes7d.toString() + " min", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time Live sessions", style = MaterialTheme.typography.bodySmall)
                                            Text(sessionsAll.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text("All-time streaming", style = MaterialTheme.typography.bodySmall)
                                            Text(minutesAll.toString() + " min", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LiveOrange)
                                        }
                                    }
                                }
                            }
                            if (stats["mayBePartial"] == true) {
                                Text("Showing the latest 500 eligible ledger entries; older gift totals may be incomplete.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (stats["roomsMayBePartial"] == true) {
                                Text("Live session totals use the latest 200 room records and may be incomplete.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (creatorAnalytics == null && !creatorAnalyticsLoading && creatorAnalyticsMessage.isBlank()) {
                            EmptyLiveCard(Icons.Default.Insights, "No gift analytics yet", "Your received-gift statistics will appear here when viewers send eligible gifts.")
                        }
                        Text("Analytics show received creator diamonds, not withdrawable cash. Withdrawals remain disabled until payment and KYC onboarding.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                "Leaderboard" -> {
                    item { Text("Creator Leaderboard", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Creator Leaderboard", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Creator diamond balances • refreshes every 30 seconds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { refreshLeaderboard() }, enabled = !leaderboardLoading) {
                                Icon(Icons.Default.Refresh, "Refresh leaderboard")
                            }
                        }
                        if (leaderboardLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (leaderboardMessage.isNotBlank()) Text(leaderboardMessage, color = MaterialTheme.colorScheme.error)
                        if (!leaderboardLoading && leaderboard.isEmpty() && leaderboardMessage.isBlank()) {
                            EmptyLiveCard(Icons.Default.EmojiEvents, "No leaderboard entries yet", "Creator rankings will appear after eligible gifts are received.")
                        }
                    }
                    items(leaderboard) { entry ->
                        val rank = (entry["rank"] as? Number)?.toInt() ?: 0
                        val creatorName = entry["name"] as? String ?: "Live Creator"
                        val photoUrl = entry["profilePhotoUrl"] as? String ?: ""
                        val diamonds = (entry["diamonds"] as? Number)?.toInt() ?: 0
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (rank in 1..3) listOf("🥇", "🥈", "🥉")[rank - 1] else "#$rank",
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(10.dp))
                                if (photoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = photoUrl,
                                        contentDescription = creatorName,
                                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(50)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(Icons.Default.AccountCircle, contentDescription = creatorName,
                                        modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(creatorName, fontWeight = FontWeight.SemiBold)
                                    Text("Live Arena creator", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("$diamonds diamonds", fontWeight = FontWeight.Bold, color = LiveOrange)
                            }
                        }
                    }
                }
                "KYC & Withdrawal" -> {
                    item {
                        Text("Creator KYC & Withdrawal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("KYC Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Verification", modifier = Modifier.weight(1f))
                                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                        Text("Not enabled yet", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Text("KYC submission is not enabled yet. When withdrawal KYC opens, age and legal identity will be checked at that stage only. Your Live display name does not need to match your legal KYC name.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Divider()
                                Text("Withdrawals", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Minimum withdrawal: 1,000 Diamonds")
                                Text("Diamond payout rate is based on each individual withdrawal request.")
                                Text("1–10,000 Diamonds: Creator ₹30 / 100 • App ₹42 / 100")
                                Text("10,001–1,00,000 Diamonds: Creator ₹35 / 100 • App ₹37 / 100")
                                Text("Above 1,00,000 Diamonds: Creator ₹40 / 100 • App ₹32 / 100")
                                Text("No additional withdrawal fee.")
                                Text("Withdrawal requests require completed payment-provider, business and KYC onboarding, followed by Admin Approval.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedButton(onClick = { message = "KYC and withdrawals will open after payment and business onboarding is enabled." },
                                    enabled = false, modifier = Modifier.fillMaxWidth()) {
                                    Text("KYC verification / Withdraw")
                                }
                            }
                        }
                    }
                }
                "Wallet" -> {
                    item { Text("Creator Wallet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccountBalanceWallet, null, tint = LiveOrange, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Creator Wallet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { refreshWallet() }, enabled = !walletLoading) { Icon(Icons.Default.Refresh, "Refresh wallet") }
                            }
                            if (walletLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("Purchased Coins", style = MaterialTheme.typography.bodySmall)
                                        Text(walletCoins.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("Received Diamonds", style = MaterialTheme.typography.bodySmall)
                                        Text(walletDiamonds.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (walletMessage.isNotBlank()) Text(walletMessage, color = MaterialTheme.colorScheme.error)
                            Text("Buy Coins", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Choose a package. Razorpay Test Mode checkout will open; Coins are credited only after server-side payment verification.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (starterCoinOfferLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            val coinPackages = listOf(49 to 49, 99 to 100, 479 to 500, 949 to 1000, 4599 to 5000)
                            coinPackages.filter { (rupees, _) -> rupees != 49 || starterCoinOfferAvailable }.forEach { (rupees, coins) ->
                                OutlinedButton(
                                    onClick = {
                                        if (busy) return@OutlinedButton
                                        busy = true
                                        walletMessage = ""
                                        functions.getHttpsCallable("createLiveArenaCoinOrder")
                                            .call(mapOf("amountRupees" to rupees))
                                            .addOnSuccessListener { result ->
                                                busy = false
                                                val order = result.data as? Map<*, *>
                                                if (order == null) {
                                                    walletMessage = "Could not prepare payment checkout."
                                                } else {
                                                    onCoinCheckout(order)
                                                }
                                            }
                                            .addOnFailureListener { error ->
                                                busy = false
                                                walletMessage = liveArenaError(error, "Could not create Coin purchase order.")
                                            }
                                    },
                                    enabled = !busy && !(rupees == 49 && starterCoinOfferLoading),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (rupees == 49) "Buy $coins Coins  •  ₹$rupees  •  New Users Only" else "Buy $coins Coins  •  ₹$rupees")
                                }
                            }
                            OutlinedButton(onClick = {
                                refreshWallet()
                                refreshWalletHistory()
                            }, enabled = !walletLoading && !walletHistoryLoading, modifier = Modifier.fillMaxWidth()) { Text("Refresh balance & history") }
                            Divider()
                            Text("Recent Transactions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Showing up to 30 latest wallet movements.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("All", "Coins", "Diamonds", "Gifts").forEach { filter ->
                                    FilterChip(
                                        selected = walletHistoryFilter == filter,
                                        onClick = { walletHistoryFilter = filter },
                                        label = { Text(filter) }
                                    )
                                }
                            }
                            if (walletHistoryLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (walletHistoryMessage.isNotBlank()) {
                                Text(walletHistoryMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            val filteredWalletTransactions = walletTransactions.filter { transaction ->
                                val currency = (transaction["currency"] as? String ?: "").lowercase()
                                val type = (transaction["type"] as? String ?: "").lowercase()
                                when (walletHistoryFilter) {
                                    "Coins" -> currency == "coin" || currency == "coins"
                                    "Diamonds" -> currency == "diamond" || currency == "diamonds"
                                    "Gifts" -> type.contains("gift")
                                    else -> true
                                }
                            }
                            if (!walletHistoryLoading && filteredWalletTransactions.isEmpty() && walletHistoryMessage.isBlank()) {
                                Text(
                                    if (walletTransactions.isEmpty()) "No wallet transactions yet." else "No " + walletHistoryFilter.lowercase() + " transactions in this history.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            filteredWalletTransactions.forEach { transaction ->
                                val type = transaction["type"] as? String ?: "wallet_update"
                                val currency = transaction["currency"] as? String ?: ""
                                val delta = (transaction["delta"] as? Number)?.toInt() ?: 0
                                val createdAt = (transaction["createdAt"] as? String)?.replace("T", " ")?.take(16) ?: "Date unavailable"
                                val label = when (type) {
                                    "gift_sent" -> "Gift sent"
                                    "gift_received" -> "Gift received"
                                    else -> type.replace('_', ' ').replaceFirstChar { it.uppercase() }
                                }
                                val balanceAfter = (transaction["balanceAfter"] as? Number)?.toInt()
                                val sign = if (delta > 0) "+" else ""
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(label, fontWeight = FontWeight.SemiBold)
                                        Text(createdAt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (balanceAfter != null) {
                                            Text("Balance after: $balanceAfter $currency",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text("$sign$delta $currency",
                                        fontWeight = FontWeight.Bold,
                                        color = if (delta >= 0) Color(0xFF16834A) else MaterialTheme.colorScheme.error)
                                }
                                Divider()
                            }
                        }
                    }
                    }
                }
            }
        }
        if (message.isNotBlank()) item { Text(message, color = LiveBlue) }
    }
    }

    if (showDeleteRoomDialog) {
        AlertDialog(
            onDismissRequest = { if (!busy) showDeleteRoomDialog = false },
            title = { Text("Delete Live room?") },
            text = { Text("This permanently deletes your saved offline room. You can create another room later.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    functions.getHttpsCallable("deleteLiveArenaRoom").call(hashMapOf("roomId" to deletingRoomId))
                        .addOnSuccessListener {
                            busy = false
                            showDeleteRoomDialog = false
                            deletingRoomId = ""
                            message = "Live room deleted."
                            refreshRooms()
                        }
                        .addOnFailureListener { error ->
                            busy = false
                            message = error.localizedMessage ?: "Could not delete Live room."
                        }
                }) { Text(if (busy) "Deleting…" else "Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteRoomDialog = false }) { Text("Cancel") }
            }
        )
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
                                    message = "Your Live room is saved and currently Offline. Press Go Live when you are ready."
                                    section = "Go Live"
                                    refreshRooms()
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
