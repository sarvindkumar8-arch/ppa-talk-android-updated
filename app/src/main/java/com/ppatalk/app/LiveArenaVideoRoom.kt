package com.ppatalk.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.auth.FirebaseAuth
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.util.UUID
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.livekit.android.compose.local.RoomScope
import io.livekit.android.compose.state.rememberTracks
import io.livekit.android.compose.state.rememberConnectionState
import io.livekit.android.compose.ui.RendererType
import io.livekit.android.compose.ui.VideoTrackView
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.RemoteTrackPublication
import io.livekit.android.room.track.VideoQuality
import io.livekit.android.room.track.Track



@SuppressLint("NewApi")
@Composable
internal fun LiveArenaVideoRoom(
    serverUrl: String,
    token: String,
    isHost: Boolean,
    canPublish: Boolean = isHost,
    title: String,
    roomId: String,
    creatorUid: String,
    battleId: String = "",
    isBattleRoom: Boolean = false,
    battleOpponentUid: String = "",
    battleMode: String = "battle",
    battleHostAUid: String = "",
    battleHostBUid: String = "",
    onBattleEnded: () -> Unit = {},
    onGiftSent: () -> Unit = {},
    onFullscreenChanged: (Boolean) -> Unit = {},
    onExit: () -> Unit
) {
    val context = LocalContext.current
    // Samsung Galaxy M23 (m23xq) Android 14 reports an invalid AHardwareBuffer
    // height when LiveKit's default TextureView renderer is attached to HWUI.
    // Use SurfaceView on this affected device family; keep the flexible TextureView
    // renderer on other devices to preserve their existing composition behavior.
    val liveVideoRendererType = if (
        Build.MANUFACTURER.equals("samsung", ignoreCase = true) &&
        (Build.DEVICE.equals("m23xq", ignoreCase = true) ||
            Build.MODEL.contains("M236", ignoreCase = true))
    ) RendererType.Surface else RendererType.Texture
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppForeground by remember(roomId) { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    var creatorStopRequested by remember(roomId) { mutableStateOf(false) }
    var roomOfflineAt by remember(roomId) { mutableStateOf<Long?>(null) }
    val liveRoomFunctions = remember { FirebaseFunctions.getInstance("asia-south1") }
    DisposableEffect(lifecycleOwner, roomId, isHost) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_STOP -> {
                    isAppForeground = false
                    // Best-effort server cleanup when the creator leaves the app.
                    // Viewer backgrounding must never terminate someone else's Live.
                    if (isHost && !creatorStopRequested) {
                        creatorStopRequested = true
                        liveRoomFunctions.getHttpsCallable("endLiveArenaRoom")
                            .call(hashMapOf("roomId" to roomId))
                            .addOnCompleteListener { onExit() }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> isAppForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        isAppForeground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(roomId, isHost, isAppForeground) {
        if (!isHost && isAppForeground) {
            while (roomOfflineAt == null) {
                liveRoomFunctions.getHttpsCallable("getLiveArenaRoomStatus")
                    .call(hashMapOf("roomId" to roomId))
                    .addOnSuccessListener { result ->
                        val data = result.data as? Map<*, *>
                        if ((data?.get("status") as? String) != "live") {
                            roomOfflineAt = (data?.get("endedAt") as? Number)?.toLong() ?: System.currentTimeMillis()
                        }
                    }
                delay(2000)
            }
        }
    }
    var permissionGranted by remember(canPublish) {
        mutableStateOf(
            !canPublish || (
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            )
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val functions = remember { FirebaseFunctions.getInstance("asia-south1") }
    var liveConnectionError by remember(roomId) { mutableStateOf("") }
    var reconnectAttempt by remember(roomId) { mutableStateOf(0) }
    var automaticReconnectAttempts by remember(roomId) { mutableStateOf(0) }
    var isRejoiningLive by remember(roomId) { mutableStateOf(false) }
    var networkAvailable by remember(roomId) { mutableStateOf(true) }
    var connectionToken by remember(roomId, token) { mutableStateOf(token) }
    var connectionServerUrl by remember(roomId, serverUrl) { mutableStateOf(serverUrl) }
    var refreshingConnectionToken by remember(roomId) { mutableStateOf(false) }

    fun reconnectWithFreshToken() {
        if (refreshingConnectionToken || !networkAvailable) return
        refreshingConnectionToken = true
        isRejoiningLive = true
        functions.getHttpsCallable("createLiveArenaLiveKitToken")
            .call(hashMapOf("roomId" to roomId))
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                val freshUrl = data?.get("serverUrl") as? String
                val freshToken = data?.get("token") as? String
                if (freshUrl.isNullOrBlank() || freshToken.isNullOrBlank()) {
                    liveConnectionError = "Live reconnect could not get a fresh secure token. Please try again."
                    isRejoiningLive = false
                } else {
                    connectionServerUrl = freshUrl
                    connectionToken = freshToken
                    reconnectAttempt += 1
                    liveConnectionError = ""
                }
                refreshingConnectionToken = false
            }
            .addOnFailureListener { error ->
                liveConnectionError = error.localizedMessage ?: "Could not refresh the secure Live connection."
                isRejoiningLive = false
                refreshingConnectionToken = false
            }
    }

    DisposableEffect(context, roomId) {
        val connectivity = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                networkAvailable = false
                isRejoiningLive = false
                liveConnectionError = "Internet connection lost. Live will reconnect when network returns."
            }
            override fun onAvailable(network: Network) {
                val wasUnavailable = !networkAvailable
                networkAvailable = true
                if (wasUnavailable) {
                    automaticReconnectAttempts = 0
                    liveConnectionError = "Internet restored. Rejoining Live…"
                    reconnectWithFreshToken()
                }
            }
        }
        try {
            connectivity?.activeNetwork?.let { active ->
                networkAvailable = connectivity.getNetworkCapabilities(active)
                    ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
            connectivity?.registerDefaultNetworkCallback(callback)
        } catch (error: Exception) {
            android.util.Log.w("LiveArena", "Could not monitor network changes", error)
        }
        onDispose {
            try { connectivity?.unregisterNetworkCallback(callback) } catch (_: Exception) { }
        }
    }
    LaunchedEffect(reconnectAttempt, isRejoiningLive) {
        if (isRejoiningLive) {
            delay(8000)
            isRejoiningLive = false
            if (liveConnectionError.startsWith("Internet restored.") || liveConnectionError == "Rejoining Live…") {
                liveConnectionError = ""
            }
        }
    }
    var chatMessages by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var chatText by remember { mutableStateOf("") }
    var chatBusy by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf("") }
    var mutedViewerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var blockedViewerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var chatVisible by remember { mutableStateOf(true) }
    var immersiveVideo by remember(roomId) { mutableStateOf(false) }
    var showResolutionMenu by remember(roomId) { mutableStateOf(false) }
    var selectedVideoResolution by remember(roomId) { mutableStateOf("Auto") }
    var immersiveControlsVisible by remember(roomId) { mutableStateOf(false) }
    val hostActivity = remember(context) {
        var current: Context = context
        while (current is ContextWrapper && current !is Activity) current = current.baseContext
        current as? Activity
    }
    DisposableEffect(immersiveVideo, hostActivity) {
        val window = hostActivity?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val previousCutoutMode = window?.attributes?.layoutInDisplayCutoutMode
        if (immersiveVideo) {
            window?.let {
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(it, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    it.attributes = it.attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.let {
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(it, true)
                it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && previousCutoutMode != null) {
                    it.attributes = it.attributes.apply { layoutInDisplayCutoutMode = previousCutoutMode }
                }
            }
        }
    }
    DisposableEffect(immersiveVideo, roomId) {
        onFullscreenChanged(immersiveVideo)
        onDispose { onFullscreenChanged(false) }
    }
    val liveOverlayChatState = rememberLazyListState()
    var creatorCoinBalance by remember(roomId) { mutableIntStateOf(0) }
    var creatorCoinBalanceLoading by remember(roomId) { mutableStateOf(false) }
    LaunchedEffect(roomId, isHost, isAppForeground) {
        if (isHost && isAppForeground) {
            while (true) {
                if (!creatorCoinBalanceLoading) {
                    creatorCoinBalanceLoading = true
                    liveRoomFunctions.getHttpsCallable("getLiveArenaWallet").call()
                        .addOnSuccessListener { result ->
                            val data = result.data as? Map<*, *>
                            creatorCoinBalance = (data?.get("coins") as? Number)?.toInt() ?: creatorCoinBalance
                            creatorCoinBalanceLoading = false
                        }
                        .addOnFailureListener { creatorCoinBalanceLoading = false }
                }
                delay(30_000)
            }
        }
    }
    var showControlPanel by remember(roomId) { mutableStateOf(false) }
    var activeLivePanel by remember(roomId) { mutableStateOf("more") }
    var isMicMuted by remember(roomId) { mutableStateOf(false) }
    var isCameraHidden by remember(roomId) { mutableStateOf(false) }
    var giftCatalog by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var giftBusy by remember { mutableStateOf(false) }
    var liveGiftBalance by remember(roomId) { mutableIntStateOf(0) }
    var liveGiftBalanceLoading by remember(roomId) { mutableStateOf(false) }
    var giftQuantity by remember { mutableStateOf(1) }
    var giftQuantityCustomText by remember { mutableStateOf("") }
    var giftQuantityCustomMode by remember { mutableStateOf(false) }
    var selectedGiftId by remember(roomId) { mutableStateOf("") }
    var selectedGiftName by remember(roomId) { mutableStateOf("") }
    var selectedGiftPrice by remember(roomId) { mutableStateOf(0) }
    var battleGiftRecipientUid by remember(battleId) {
        mutableStateOf(battleOpponentUid.takeIf { it.isNotBlank() } ?: battleHostAUid)
    }
    var showGiftConfirm by remember { mutableStateOf(false) }
    var giftMessage by remember { mutableStateOf("") }
    var battleScoreText by remember(battleId) { mutableStateOf("0 - 0") }
    var battleEndBusy by remember { mutableStateOf(false) }
    var battleEndMessage by remember { mutableStateOf("") }
    var battleEndResult by remember { mutableStateOf("") }
    var debateCurrentTurnUid by remember(battleId) { mutableStateOf("") }
    var debateTurnNumber by remember(battleId) { mutableStateOf(0) }
    var debateTurnEndsAt by remember(battleId) { mutableStateOf(0L) }
    var debateRemainingSeconds by remember(battleId) { mutableStateOf(0L) }
    var debateTurnBusy by remember(battleId) { mutableStateOf(false) }
    var debateTurnMessage by remember(battleId) { mutableStateOf("") }
    var viewerCount by remember(roomId) { mutableStateOf(0) }
    var roomTitleEdit by remember(roomId) { mutableStateOf(title) }
    var roomVisibility by remember(roomId) { mutableStateOf("public") }
    var roomEntryFee by remember(roomId) { mutableStateOf("49") }
    var settingsBusy by remember(roomId) { mutableStateOf(false) }
    var settingsMessage by remember(roomId) { mutableStateOf("") }
    var taskTitle by remember(roomId) { mutableStateOf("") }
    var taskDescription by remember(roomId) { mutableStateOf("") }
    var taskTarget by remember(roomId) { mutableStateOf("100") }
    var taskBusy by remember(roomId) { mutableStateOf(false) }
    var liveTask by remember(roomId) { mutableStateOf<Map<*, *>?>(null) }
    var taskHistory by remember(roomId) { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var taskHistoryLoading by remember(roomId) { mutableStateOf(false) }
    var showTaskHistory by remember(roomId) { mutableStateOf(false) }
    var taskMessage by remember(roomId) { mutableStateOf("") }
    var selectedViewer by remember(roomId) { mutableStateOf<Map<*, *>?>(null) }
    var selectedViewerProfile by remember(roomId) { mutableStateOf<Map<*, *>?>(null) }
    var viewerProfileLoading by remember(roomId) { mutableStateOf(false) }
    var viewerActionBusy by remember(roomId) { mutableStateOf(false) }
    var viewerActionMessage by remember(roomId) { mutableStateOf("") }
    var reportTargetUid by remember { mutableStateOf("") }
    var reportMessageId by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("Spam") }
    var reportDetails by remember { mutableStateOf("") }
    var reportBusy by remember { mutableStateOf(false) }
    var reportFeedback by remember { mutableStateOf("") }
    var pollQuestion by remember(roomId) { mutableStateOf("") }
    var pollOptionA by remember(roomId) { mutableStateOf("") }
    var pollOptionB by remember(roomId) { mutableStateOf("") }
    var pollOptionC by remember(roomId) { mutableStateOf("") }
    var pollOptionD by remember(roomId) { mutableStateOf("") }
    var pollBusy by remember(roomId) { mutableStateOf(false) }
    var pollMessage by remember(roomId) { mutableStateOf("") }
    var guestLiveIdInput by remember(roomId) { mutableStateOf("") }
    var guestInviteBusy by remember(roomId) { mutableStateOf(false) }
    var guestInviteMessage by remember(roomId) { mutableStateOf("") }
    var liveGuests by remember(roomId) { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var liveGuestsMessage by remember(roomId) { mutableStateOf("") }
    var removingGuestUid by remember(roomId) { mutableStateOf("") }
    var livePolls by remember(roomId) { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var livePollsLoading by remember(roomId) { mutableStateOf(false) }
    var battleRefreshLoading by remember(battleId) { mutableStateOf(false) }
    var moderationRefreshLoading by remember(roomId) { mutableStateOf(false) }
    var taskRefreshLoading by remember(roomId) { mutableStateOf(false) }
    var chatRefreshLoading by remember(roomId) { mutableStateOf(false) }
    var audienceRefreshLoading by remember(roomId) { mutableStateOf(false) }
    var guestListRefreshLoading by remember(roomId) { mutableStateOf(false) }
    var giftActivity by remember(roomId) { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var giftActivityLoading by remember(roomId) { mutableStateOf(false) }
    var giftActivityMessage by remember(roomId) { mutableStateOf("") }
    fun refreshGiftActivity() {
        if (giftActivityLoading) return
        giftActivityLoading = true
        functions.getHttpsCallable("listLiveArenaRoomGiftActivity").call(hashMapOf("roomId" to roomId))
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                giftActivity = (data?.get("activity") as? List<*>)?.filterIsInstance<Map<*, *>>() ?: emptyList()
                giftActivityMessage = ""
                giftActivityLoading = false
            }
            .addOnFailureListener { error ->
                giftActivityMessage = error.localizedMessage ?: "Gift activity could not be loaded."
                giftActivityLoading = false
            }
    }
    fun refreshLivePolls() {
        if (livePollsLoading) return
        livePollsLoading = true
        functions.getHttpsCallable("listLiveArenaPolls").call(hashMapOf("roomId" to roomId))
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                livePolls = (data?.get("polls") as? List<*>)?.filterIsInstance<Map<*, *>>() ?: emptyList()
                livePollsLoading = false
            }
            .addOnFailureListener { livePollsLoading = false }
    }

    fun refreshSelectedViewerProfile(targetUid: String, onComplete: (() -> Unit)? = null) {
        viewerProfileLoading = true
        functions.getHttpsCallable("getLiveArenaViewerProfile")
            .call(hashMapOf("roomId" to roomId, "targetUid" to targetUid))
            .addOnSuccessListener { result ->
                selectedViewerProfile = result.data as? Map<*, *>
                viewerProfileLoading = false
                onComplete?.invoke()
            }
            .addOnFailureListener { error ->
                viewerProfileLoading = false
                viewerActionMessage = error.localizedMessage ?: "Viewer profile could not be refreshed."
                onComplete?.invoke()
            }
    }

    fun moderateSelectedViewer(action: String, successMessage: String) {
        val targetUid = selectedViewer?.get("uid") as? String ?: return
        viewerActionBusy = true
        viewerActionMessage = ""
        functions.getHttpsCallable("moderateLiveArenaViewer")
            .call(hashMapOf("roomId" to roomId, "targetUid" to targetUid, "action" to action))
            .addOnSuccessListener {
                when (action) {
                    "block" -> blockedViewerIds = blockedViewerIds + targetUid
                    "unblock" -> blockedViewerIds = blockedViewerIds - targetUid
                    "mute" -> mutedViewerIds = mutedViewerIds + targetUid
                    "unmute" -> mutedViewerIds = mutedViewerIds - targetUid
                }
                viewerActionMessage = successMessage
                refreshSelectedViewerProfile(targetUid) { viewerActionBusy = false }
            }
            .addOnFailureListener { error ->
                viewerActionBusy = false
                viewerActionMessage = error.localizedMessage ?: "Viewer action failed."
            }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted = result[Manifest.permission.CAMERA] == true &&
            result[Manifest.permission.RECORD_AUDIO] == true
        permissionDenied = !permissionGranted
    }

    // Ask for camera and microphone as soon as the host enters the Live room.
    // Without this launch, the screen remains stuck on "Requesting..." forever.
    LaunchedEffect(roomId, canPublish) {
        if (canPublish && !permissionGranted) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    LaunchedEffect(roomId, isHost) {
        if (isHost) {
            while (true) {
                if (isAppForeground && !guestListRefreshLoading) {
                    guestListRefreshLoading = true
                    functions.getHttpsCallable("listLiveArenaGuests")
                        .call(hashMapOf("roomId" to roomId))
                        .addOnSuccessListener { result ->
                            val data = result.data as? Map<*, *>
                            liveGuests = (data?.get("guests") as? List<*>)?.filterIsInstance<Map<*, *>>() ?: emptyList()
                            liveGuestsMessage = ""
                            guestListRefreshLoading = false
                        }
                        .addOnFailureListener { error ->
                            val detail = error.localizedMessage.orEmpty()
                            // Guest roster is auxiliary; a missing optional endpoint must
                            // never cover the live video with a raw NOT_FOUND message.
                            if (detail.equals("NOT_FOUND", ignoreCase = true) ||
                                detail.contains("not found", ignoreCase = true)) {
                                liveGuestsMessage = ""
                                android.util.Log.w("LiveArena", "Guest roster unavailable for room $roomId", error)
                            } else {
                                liveGuestsMessage = detail.ifBlank { "Guest list could not be refreshed." }
                            }
                            guestListRefreshLoading = false
                        }
                }
                delay(15000)
            }
        }
    }

    LaunchedEffect(roomId) {
        while (true) {
            if (isAppForeground) {
                refreshLivePolls()
                refreshGiftActivity()
            }
            delay(5000)
        }
    }

    LaunchedEffect(roomId) {
        while (true) {
            if (isAppForeground && !audienceRefreshLoading) {
                audienceRefreshLoading = true
                functions.getHttpsCallable("getLiveArenaRoomAudience")
                    .call(hashMapOf("roomId" to roomId))
                    .addOnSuccessListener { result ->
                        val data = result.data as? Map<*, *>
                        viewerCount = (data?.get("viewerCount") as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
                        audienceRefreshLoading = false
                    }
                    .addOnFailureListener { audienceRefreshLoading = false }
            }
            delay(5000)
        }
    }

    LaunchedEffect(battleId) {
        if (battleId.isNotBlank()) {
            while (true) {
                if (isAppForeground && !battleRefreshLoading) {
                    battleRefreshLoading = true
                    functions.getHttpsCallable("listLiveArenaBattles").call()
                    .addOnSuccessListener { result ->
                        val data = result.data as? Map<*, *>
                        val battles = data?.get("battles") as? List<*>
                        val current = battles.orEmpty().mapNotNull { it as? Map<*, *> }
                            .firstOrNull { it["battleId"] == battleId }
                        if (current != null) {
                            val scoreA = (current["scoreA"] as? Number)?.toInt() ?: 0
                            val scoreB = (current["scoreB"] as? Number)?.toInt() ?: 0
                            battleScoreText = "$scoreA - $scoreB"
                            if (current["status"] == "ended" && battleEndResult.isBlank()) {
                                val winnerUid = current["winnerUid"] as? String
                                val myUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
                                val outcome = when (winnerUid) {
                                    myUid -> "You won!"
                                    null, "" -> "It's a draw!"
                                    else -> "You lost."
                                }
                                battleEndResult = "$outcome  Final score: $scoreA - $scoreB"
                                battleEndMessage = "Battle ended by a participant."
                            }
                            if (battleMode == "debate") {
                                debateCurrentTurnUid = current["currentTurnUid"] as? String ?: ""
                                debateTurnNumber = (current["turnNumber"] as? Number)?.toInt() ?: 0
                                debateTurnEndsAt = (current["turnEndsAt"] as? Number)?.toLong() ?: 0L
                            }
                        }
                        battleRefreshLoading = false
                    }
                    .addOnFailureListener { battleRefreshLoading = false }
                }
                delay(5000)
            }
        }
    }

    LaunchedEffect(debateTurnEndsAt, battleMode) {
        if (battleMode == "debate" && debateTurnEndsAt > 0L) {
            while (true) {
                debateRemainingSeconds = ((debateTurnEndsAt - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L
                if (debateRemainingSeconds == 0L) break
                delay(1000)
            }
        }
    }

    // Advance a timed-out debate turn automatically. The server's expected turn
    // number makes simultaneous requests from both participants safe.
    LaunchedEffect(debateTurnEndsAt, debateTurnNumber, battleMode, battleId) {
        if (battleMode == "debate" && battleId.isNotBlank() &&
            debateTurnNumber > 0 && debateTurnEndsAt > 0L) {
            val waitMillis = (debateTurnEndsAt - System.currentTimeMillis()).coerceAtLeast(0L)
            delay(waitMillis)
            if (debateTurnEndsAt <= System.currentTimeMillis()) {
                functions.getHttpsCallable("passLiveArenaDebateTurn")
                    .call(hashMapOf("battleId" to battleId, "expectedTurnNumber" to debateTurnNumber))
                    .addOnSuccessListener { result ->
                        val data = result.data as? Map<*, *>
                        if (((data?.get("turnNumber") as? Number)?.toInt() ?: 0) >= debateTurnNumber) {
                            debateCurrentTurnUid = data?.get("currentTurnUid") as? String ?: debateCurrentTurnUid
                            debateTurnNumber = (data?.get("turnNumber") as? Number)?.toInt() ?: debateTurnNumber
                            debateTurnEndsAt = (data?.get("turnEndsAt") as? Number)?.toLong() ?: debateTurnEndsAt
                        }
                    }
            }
        }
    }

    // Retry transient LiveKit failures automatically, but keep retries bounded
    // so a bad token/server outage does not create an endless reconnect loop.
    LaunchedEffect(roomId, liveConnectionError, automaticReconnectAttempts) {
        if (liveConnectionError.isNotBlank() && automaticReconnectAttempts < 3) {
            delay(2500)
            if (liveConnectionError.isNotBlank()) {
                automaticReconnectAttempts += 1
                liveConnectionError = "Connection lost. Reconnecting (${automaticReconnectAttempts}/3)…"
                reconnectWithFreshToken()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        if (roomOfflineAt != null && !isHost) {
            Box(Modifier.fillMaxSize().background(Color(0xFF10131A)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)) {
                    Text("OFFLINE", color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.headlineMedium)
                    Text("This Live has ended.", color = Color.White)
                    val offlineTime = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                        .format(java.util.Date(roomOfflineAt ?: System.currentTimeMillis()))
                    Text("Ended at $offlineTime", color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onExit) { Text("Back to Discover") }
                }
            }
        } else {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (isBattleRoom) {
                val myUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
                val isBattleParticipant = myUid.isNotBlank() &&
                    (myUid == battleHostAUid || myUid == battleHostBUid)
                Text("Score  $battleScoreText", color = Color(0xFFFFC46B), style = MaterialTheme.typography.labelLarge)
                if (battleMode == "debate") {
                    val myTurn = isBattleParticipant && debateCurrentTurnUid == myUid
                    Column(horizontalAlignment = Alignment.End) {
                        val turnLabel = when {
                            !isBattleParticipant -> "Audience · Turn $debateTurnNumber"
                            myTurn -> "Turn $debateTurnNumber · Your turn"
                            else -> "Turn $debateTurnNumber · Opponent speaking"
                        }
                        Text(turnLabel, color = Color.White, style = MaterialTheme.typography.labelSmall)
                        Text(if (debateRemainingSeconds > 0) "${debateRemainingSeconds}s" else "Time up", color = Color(0xFFFFC46B), style = MaterialTheme.typography.labelSmall)
                        if (isBattleParticipant) {
                            TextButton(enabled = !debateTurnBusy && battleId.isNotBlank() && (myTurn || debateRemainingSeconds == 0L), onClick = {
                                debateTurnBusy = true
                                debateTurnMessage = ""
                                functions.getHttpsCallable("passLiveArenaDebateTurn").call(hashMapOf(
                                    "battleId" to battleId, "expectedTurnNumber" to debateTurnNumber
                                ))
                                    .addOnSuccessListener { result ->
                                        val data = result.data as? Map<*, *>
                                        debateCurrentTurnUid = data?.get("currentTurnUid") as? String ?: ""
                                        debateTurnNumber = (data?.get("turnNumber") as? Number)?.toInt() ?: debateTurnNumber + 1
                                        debateTurnEndsAt = (data?.get("turnEndsAt") as? Number)?.toLong() ?: 0L
                                        debateTurnBusy = false
                                    }
                                    .addOnFailureListener { error ->
                                        debateTurnBusy = false
                                        debateTurnMessage = error.localizedMessage ?: "Could not pass debate turn."
                                    }
                            }) { Text(if (debateTurnBusy) "Passing…" else "Pass turn", color = Color(0xFFFFC46B)) }
                        }
                    }
                }
                if (isBattleParticipant) {
                    TextButton(enabled = !battleEndBusy, onClick = {
                        battleEndBusy = true
                        battleEndMessage = ""
                        functions.getHttpsCallable("endLiveArenaBattle")
                            .call(hashMapOf("battleId" to battleId))
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                val scoreA = (data?.get("scoreA") as? Number)?.toInt() ?: 0
                                val scoreB = (data?.get("scoreB") as? Number)?.toInt() ?: 0
                                val winnerUid = data?.get("winnerUid") as? String
                                val outcome = when (winnerUid) {
                                    myUid -> "You won!"
                                    null, "" -> "It's a draw!"
                                    else -> "You lost."
                                }
                                battleEndResult = "$outcome  Final score: $scoreA - $scoreB"
                                battleEndBusy = false
                            }
                            .addOnFailureListener { error ->
                                battleEndBusy = false
                                battleEndMessage = error.localizedMessage ?: "Could not end battle."
                            }
                    }) { Text(if (battleEndBusy) "Ending…" else "End Battle", color = Color(0xFFFFC46B)) }
                } else {
                    Text("Live audience", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                }
            }
            IconButton(onClick = onExit) { Icon(Icons.Default.Close, contentDescription = "Leave Live", tint = Color.White) }
        }
        if (battleEndMessage.isNotBlank()) {
            Text(battleEndMessage, color = Color(0xFFFFC46B), modifier = Modifier.padding(horizontal = 12.dp))
        }
        if (battleEndResult.isNotBlank()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    .background(Color(0xEE17263A), shape = RoundedCornerShape(12.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("BATTLE RESULT", color = Color(0xFFFFC46B), fontWeight = FontWeight.Bold)
                Text(battleEndResult, color = Color.White, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onBattleEnded) { Text("Close result", color = Color.White) }
            }
        }
        if (debateTurnMessage.isNotBlank()) {
            Text(debateTurnMessage, color = Color(0xFFFFC46B), modifier = Modifier.padding(horizontal = 12.dp))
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
            key(reconnectAttempt, connectionToken, connectionServerUrl) {
            RoomScope(
                url = connectionServerUrl,
                token = connectionToken,
                audio = canPublish,
                video = canPublish,
                connect = true,
                onError = { _, error ->
                    android.util.Log.e("LiveArena", "LiveKit room error", error)
                    isRejoiningLive = false
                    liveConnectionError = error?.localizedMessage ?: "Live connection interrupted. Check your internet and reconnect."
                }
            ) { room ->
                // Hosts must render their own locally-published camera track too; viewers render subscribed remote tracks.
                val tracks by rememberTracks(onlySubscribed = !isHost)
                LaunchedEffect(roomId, isHost) {
                    if (isHost && !isBattleRoom) {
                        functions.getHttpsCallable("getLiveArenaRoomSettings")
                            .call(hashMapOf("roomId" to roomId))
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                val visibility = data?.get("visibility") as? String
                                val entryCoins = (data?.get("entryCoins") as? Number)?.toInt()
                                if (visibility == "public" || visibility == "private") roomVisibility = visibility
                                if (entryCoins != null && entryCoins >= 0) roomEntryFee = entryCoins.toString()
                            }
                            .addOnFailureListener { error ->
                                settingsMessage = error.localizedMessage ?: "Could not load current Live settings."
                            }
                    } else {
                        functions.getHttpsCallable("getLiveArenaGiftCatalog").call()
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                giftCatalog = (data?.get("gifts") as? List<*>)?.mapNotNull { it as? Map<*, *> }?.take(10) ?: emptyList()
                                giftCatalog.firstOrNull()?.let { firstGift ->
                                    if (selectedGiftId.isBlank()) {
                                        selectedGiftId = firstGift["giftId"] as? String ?: ""
                                        selectedGiftName = firstGift["name"] as? String ?: "Gift"
                                        selectedGiftPrice = (firstGift["coinPrice"] as? Number)?.toInt() ?: 0
                                    }
                                }
                            }
                            .addOnFailureListener { error ->
                                giftMessage = error.localizedMessage ?: "Gift catalog unavailable."
                            }
                    }
                }
                LaunchedEffect(roomId, isHost) {
                    if (isHost) {
                        while (true) {
                            if (isAppForeground && !moderationRefreshLoading) {
                                moderationRefreshLoading = true
                                functions.getHttpsCallable("listLiveArenaModeration")
                                .call(hashMapOf("roomId" to roomId))
                                .addOnSuccessListener { result ->
                                    val data = result.data as? Map<*, *>
                                    val members = data?.get("members") as? List<*>
                                    val muted = mutableSetOf<String>()
                                    val blocked = mutableSetOf<String>()
                                    members.orEmpty().forEach { item ->
                                        val member = item as? Map<*, *> ?: return@forEach
                                        val memberUid = member["uid"] as? String ?: return@forEach
                                        when (member["status"] as? String) {
                                            "muted" -> muted.add(memberUid)
                                            "blocked" -> blocked.add(memberUid)
                                        }
                                    }
                                    mutedViewerIds = muted
                                    blockedViewerIds = blocked
                                    moderationRefreshLoading = false
                                }
                                .addOnFailureListener { error ->
                                    chatError = error.localizedMessage ?: "Moderation status could not be refreshed."
                                    moderationRefreshLoading = false
                                }
                            }
                            delay(5000)
                        }
                    }
                }
    fun refreshTaskHistory() {
        if (taskHistoryLoading) return
        taskHistoryLoading = true
        functions.getHttpsCallable("listLiveArenaTaskHistory")
            .call(hashMapOf("roomId" to roomId))
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                taskHistory = (data?.get("tasks") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                taskHistoryLoading = false
            }
            .addOnFailureListener { error ->
                taskHistoryLoading = false
                taskMessage = error.localizedMessage ?: "Task history could not be loaded."
            }
    }

                LaunchedEffect(roomId) {
                    while (true) {
                        if (isAppForeground && !taskRefreshLoading) {
                            taskRefreshLoading = true
                            functions.getHttpsCallable("getLiveArenaTask")
                            .call(hashMapOf("roomId" to roomId))
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                liveTask = data?.get("task") as? Map<*, *>
                                taskRefreshLoading = false
                            }
                            .addOnFailureListener { error ->
                                taskMessage = error.localizedMessage ?: "Live task could not be refreshed."
                                taskRefreshLoading = false
                            }
                        }
                        delay(4000)
                    }
                }
                LaunchedEffect(roomId) {
                    while (true) {
                        if (isAppForeground && !chatRefreshLoading) {
                            chatRefreshLoading = true
                            functions.getHttpsCallable("listLiveArenaChatMessages")
                            .call(hashMapOf("roomId" to roomId))
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                chatMessages = (data?.get("messages") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                                chatRefreshLoading = false
                            }
                            .addOnFailureListener { error ->
                                chatError = error.localizedMessage ?: "Live chat could not be refreshed."
                                chatRefreshLoading = false
                            }
                        }
                        delay(3000)
                    }
                }
                val connectionState by rememberConnectionState(room)
                val roomIsConnected = connectionState.name == "CONNECTED"
                val scope = rememberCoroutineScope()
                Box(Modifier.fillMaxSize().background(Color.Transparent)
                    .clickable { if (immersiveVideo) immersiveControlsVisible = !immersiveControlsVisible }) {
                    Box(Modifier.fillMaxSize().background(Color.Transparent)) {
                        if (tracks.isEmpty()) {
                            Column(
                                Modifier.fillMaxSize().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                Text(
                                    if (!roomIsConnected) "Connecting to Live Arena…"
                                    else if (isHost) "Starting your camera…"
                                    else "Waiting for the creator's video…",
                                    color = Color.White,
                                    modifier = Modifier.padding(top = 14.dp)
                                )
                            }
                        } else {
                            Column(Modifier.fillMaxSize().background(Color.Transparent)) {
                                tracks.forEach { track ->
                                    VideoTrackView(
                                        trackReference = track,
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        rendererType = liveVideoRendererType
                                    )
                                }
                            }
                        }
                    liveTask?.takeIf { (it["status"] as? String) == "active" }?.let { task ->
                        val target = (task["targetCoins"] as? Number)?.toInt() ?: 0
                        val progress = (task["progressCoins"] as? Number)?.toInt() ?: 0
                        val ratio = if (target > 0) (progress.toFloat() / target).coerceIn(0f, 1f) else 0f
                        Column(
                            Modifier.align(Alignment.TopCenter).padding(top = 92.dp, start = 54.dp, end = 54.dp)
                                .fillMaxWidth().background(Color(0xCC34270F), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp).zIndex(18f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("🎯 " + (task["title"] as? String ?: "Live Challenge"),
                                    color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("$progress / $target", color = Color(0xFFFFD27A), style = MaterialTheme.typography.labelSmall)
                            }
                            LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                        if ((!immersiveVideo || immersiveControlsVisible) && liveConnectionError.isNotBlank()) {
                            Row(
                                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                                    .background(Color(0xCC5A1D1D)).padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(liveConnectionError, color = Color.White, modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall)
                                TextButton(
                                    enabled = networkAvailable,
                                    onClick = {
                                        automaticReconnectAttempts = 0
                                        liveConnectionError = "Rejoining Live…"
                                        reconnectWithFreshToken()
                                    }
                                ) { Text("Reconnect", color = Color(0xFFFFC46B)) }
                            }
                        }
                        if ((!immersiveVideo || immersiveControlsVisible) && chatVisible && chatMessages.isNotEmpty()) {
                            LaunchedEffect(chatMessages.size) {
                                liveOverlayChatState.animateScrollToItem(0)
                            }
                            LazyColumn(
                                state = liveOverlayChatState,
                                reverseLayout = true,
                                modifier = Modifier.align(Alignment.BottomStart)
                                    .fillMaxWidth(0.76f)
                                    .heightIn(max = 320.dp)
                                    .padding(start = 10.dp, end = 6.dp, bottom = 76.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                items(chatMessages.reversed()) { chat ->
                                    val sender = chat["displayName"] as? String
                                        ?: chat["name"] as? String ?: "Viewer"
                                    val message = chat["text"] as? String ?: ""
                                    if (message.isNotBlank()) {
                                        Column(
                                            Modifier.fillMaxWidth()
                                                .padding(horizontal = 9.dp, vertical = 5.dp)
                                        ) {
                                            Text(sender, color = Color(0xFFFFC46B),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold)
                                            Text(message, color = Color.Black,
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!immersiveVideo || immersiveControlsVisible) Row(
                        Modifier.align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 42.dp)
                            .zIndex(20f)
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                            .heightIn(min = 58.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Box(
                                Modifier.padding(horizontal = 2.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    if (roomIsConnected) "🔴 LIVE" else when (connectionState.name) {
                                        "CONNECTING" -> "CONNECTING…"
                                        "RECONNECTING" -> "RECONNECTING…"
                                        else -> "NOT LIVE"
                                    },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Text(
                                "👥 $viewerCount viewers",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelMedium
                            )
                            if (isHost) {
                                Text(
                                    "💎 $creatorCoinBalance",
                                    color = Color(0xFFFFD27A),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    if (!immersiveVideo || immersiveControlsVisible) {
                        Column(
                            Modifier.align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(top = 48.dp, end = 8.dp)
                                .zIndex(35f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Button(
                                onClick = onExit,
                                modifier = Modifier.height(34.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFD32F2F), contentColor = Color.White
                                )
                            ) {
                                Text("LEAVE", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                Icon(Icons.Default.Close, contentDescription = "Leave Live",
                                    modifier = Modifier.padding(start = 3.dp).size(16.dp))
                            }
                            Box {
                                TextButton(
                                    onClick = { showResolutionMenu = true },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("HD $selectedVideoResolution", color = Color.White,
                                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                }
                                DropdownMenu(
                                    expanded = showResolutionMenu,
                                    onDismissRequest = { showResolutionMenu = false }
                                ) {
                                    listOf("Auto", "1080p", "720p", "360p").forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option) },
                                            onClick = {
                                                selectedVideoResolution = option
                                                showResolutionMenu = false
                                                val quality = when (option) {
                                                    "1080p" -> VideoQuality.HIGH
                                                    "720p" -> VideoQuality.MEDIUM
                                                    "360p" -> VideoQuality.LOW
                                                    else -> VideoQuality.HIGH
                                                }
                                                room.remoteParticipants.values.forEach { participant ->
                                                    participant.trackPublications.values
                                                        .filterIsInstance<RemoteTrackPublication>()
                                                        .forEach { publication ->
                                                            runCatching { publication.setVideoQuality(quality) }
                                                        }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { immersiveVideo = true },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Text("⛶", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (!immersiveVideo || immersiveControlsVisible) Row(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().horizontalScroll(rememberScrollState())
                            .padding(horizontal = 5.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isHost) {
                            OutlinedTextField(
                                value = chatText,
                                onValueChange = { chatText = it.take(500) },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Message…", color = Color(0xFFBDBDBD)) },
                                enabled = !chatBusy,
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.White.copy(alpha = 0.6f),
                                    cursorColor = Color.White,
                                    focusedBorderColor = Color(0xFF4D8DFF),
                                    unfocusedBorderColor = Color(0xFF777777)
                                )
                            )
                            IconButton(
                                enabled = !chatBusy && chatText.isNotBlank(),
                                onClick = {
                                    val outgoing = chatText.trim()
                                    if (outgoing.isNotEmpty()) {
                                        chatBusy = true
                                        functions.getHttpsCallable("sendLiveArenaChatMessage")
                                            .call(hashMapOf("roomId" to roomId, "text" to outgoing))
                                            .addOnSuccessListener {
                                                chatText = ""
                                                chatError = ""
                                                chatBusy = false
                                                chatVisible = true
                                            }
                                            .addOnFailureListener { error ->
                                                chatError = error.localizedMessage ?: "Message was not sent."
                                                chatBusy = false
                                            }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send message", tint = Color.White)
                            }
                        } else {
                            OutlinedTextField(
                                value = chatText,
                                onValueChange = { chatText = it.take(500) },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Message…", color = Color(0xFFBDBDBD)) },
                                enabled = !chatBusy,
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.White.copy(alpha = 0.6f),
                                    cursorColor = Color.White,
                                    focusedBorderColor = Color(0xFF4D8DFF),
                                    unfocusedBorderColor = Color(0xFF777777)
                                )
                            )
                            IconButton(
                                enabled = !chatBusy && chatText.isNotBlank(),
                                onClick = {
                                    val outgoing = chatText.trim()
                                    if (outgoing.isNotEmpty()) {
                                        chatBusy = true
                                        functions.getHttpsCallable("sendLiveArenaChatMessage")
                                            .call(hashMapOf("roomId" to roomId, "text" to outgoing))
                                            .addOnSuccessListener {
                                                chatText = ""
                                                chatError = ""
                                                chatBusy = false
                                                chatVisible = true
                                            }
                                            .addOnFailureListener { error ->
                                                chatError = error.localizedMessage ?: "Message was not sent."
                                                chatBusy = false
                                            }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send message", tint = Color.White)
                            }
                        }
                    }
                    if (!immersiveVideo || immersiveControlsVisible) {
                        Column(
                            Modifier.align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 6.dp, bottom = 66.dp)
                                .zIndex(25f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            if (isHost) {
                                IconButton(onClick = { activeLivePanel = "more"; showControlPanel = !showControlPanel }) {
                                    Icon(Icons.Default.MoreHoriz, contentDescription = "More Live controls", tint = Color.White)
                                }
                                IconButton(onClick = { activeLivePanel = "tasks"; showControlPanel = true }) {
                                    Icon(Icons.Default.Assignment, contentDescription = "Live tasks", tint = Color.White)
                                }
                                IconButton(onClick = { activeLivePanel = "polls"; showControlPanel = true; refreshLivePolls() }) {
                                    Icon(Icons.Default.Poll, contentDescription = "Live polls", tint = Color.White)
                                }
                                IconButton(onClick = {
                                    activeLivePanel = "moderation"
                                    showControlPanel = true
                                }) {
                                    Icon(Icons.Default.MicOff, contentDescription = "Live moderation", tint = Color.White)
                                }
                                IconButton(onClick = { activeLivePanel = "settings"; showControlPanel = true }) {
                                    Icon(Icons.Default.Settings, contentDescription = "Live settings", tint = Color.White)
                                }
                                IconButton(onClick = { activeLivePanel = "guests"; showControlPanel = true }) {
                                    Icon(Icons.Default.Group, contentDescription = "Guests and audience", tint = Color.White)
                                }
                                if (canPublish) {
                                    IconButton(onClick = {
                                        val cameraTrack = room.localParticipant
                                            .getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack
                                        if (cameraTrack != null) {
                                            runCatching { cameraTrack.switchCamera() }
                                                .onFailure { liveConnectionError = it.localizedMessage ?: "Could not switch camera." }
                                        } else liveConnectionError = "Camera is not ready yet."
                                    }) {
                                        Icon(Icons.Default.FlipCameraAndroid, contentDescription = "Switch camera", tint = Color.White)
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            val changed = room.localParticipant.setMicrophoneEnabled(isMicMuted)
                                            if (changed) isMicMuted = !isMicMuted
                                            else liveConnectionError = "Could not change microphone state."
                                        }
                                    }) {
                                        Icon(if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                            contentDescription = if (isMicMuted) "Unmute microphone" else "Mute microphone",
                                            tint = if (isMicMuted) Color(0xFFFF8A80) else Color.White)
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            val changed = room.localParticipant.setCameraEnabled(isCameraHidden)
                                            if (changed) isCameraHidden = !isCameraHidden
                                            else liveConnectionError = "Could not change camera state."
                                        }
                                    }) {
                                        Icon(if (isCameraHidden) Icons.Default.VideocamOff else Icons.Default.Videocam,
                                            contentDescription = if (isCameraHidden) "Turn camera on" else "Turn camera off",
                                            tint = if (isCameraHidden) Color(0xFFFF8A80) else Color.White)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        showControlPanel = true
                                        giftQuantity = 1
                                        giftQuantityCustomMode = false
                                        giftQuantityCustomText = ""
                                        if (giftCatalog.isNotEmpty() && selectedGiftId.isBlank()) {
                                            val firstGift = giftCatalog.first()
                                            selectedGiftId = firstGift["giftId"] as? String ?: ""
                                            selectedGiftName = firstGift["name"] as? String ?: "Gift"
                                            selectedGiftPrice = (firstGift["coinPrice"] as? Number)?.toInt() ?: 0
                                        }
                                        if (giftCatalog.isEmpty()) {
                                            functions.getHttpsCallable("getLiveArenaGiftCatalog").call()
                                                .addOnSuccessListener { result ->
                                                    val data = result.data as? Map<*, *>
                                                    giftCatalog = (data?.get("gifts") as? List<*>)?.mapNotNull { it as? Map<*, *> }?.take(10) ?: emptyList()
                                                    giftCatalog.firstOrNull()?.let { firstGift ->
                                                        if (selectedGiftId.isBlank()) {
                                                            selectedGiftId = firstGift["giftId"] as? String ?: ""
                                                            selectedGiftName = firstGift["name"] as? String ?: "Gift"
                                                            selectedGiftPrice = (firstGift["coinPrice"] as? Number)?.toInt() ?: 0
                                                        }
                                                    }
                                                }
                                                .addOnFailureListener { error -> giftMessage = error.localizedMessage ?: "Gift catalog unavailable." }
                                        }
                                        liveGiftBalanceLoading = true
                                        functions.getHttpsCallable("getLiveArenaWallet").call()
                                            .addOnSuccessListener { result ->
                                                val data = result.data as? Map<*, *>
                                                liveGiftBalance = (data?.get("coins") as? Number)?.toInt() ?: 0
                                                liveGiftBalanceLoading = false
                                            }
                                            .addOnFailureListener { error ->
                                                liveGiftBalanceLoading = false
                                                giftMessage = error.localizedMessage ?: "Wallet balance could not be loaded."
                                            }
                                    },
                                    modifier = Modifier.height(42.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFFF3D71), contentColor = Color.White
                                    )
                                ) {
                                    Icon(Icons.Default.CardGiftcard, contentDescription = "Gift", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if ((!immersiveVideo || immersiveControlsVisible) && showControlPanel && !isHost) {
                        Column(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .heightIn(max = 390.dp)
                                .navigationBarsPadding()
                                .background(Color(0xFF17142A), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Gift chuno", color = Color.White, fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp, modifier = Modifier.weight(1f))
                                Text(
                                    if (liveGiftBalanceLoading) "🪙 …" else "🪙 $liveGiftBalance",
                                    color = Color(0xFFFFD27A), fontWeight = FontWeight.SemiBold, fontSize = 15.sp
                                )
                                IconButton(onClick = { showControlPanel = false }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Close gifts", tint = Color.White)
                                }
                            }
                            if (liveGiftBalanceLoading) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                    CircularProgressIndicator(Modifier.size(20.dp), color = Color(0xFFFF3D71), strokeWidth = 2.dp)
                                }
                            } else if (giftCatalog.isEmpty()) {
                                Text(giftMessage.ifBlank { "Gifts are loading. Please try again." },
                                    color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                            } else {
                                giftCatalog.take(10).chunked(5).forEach { giftRow ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        giftRow.forEach { gift ->
                                            val giftId = gift["giftId"] as? String ?: ""
                                            val giftName = gift["name"] as? String ?: "Gift"
                                            val price = (gift["coinPrice"] as? Number)?.toInt() ?: 0
                                            val emoji = when (giftName.lowercase()) {
                                                "rose" -> "🌹"
                                                "lolly", "lollipop" -> "🍭"
                                                "choco", "chocolate" -> "🍫"
                                                "heart" -> "❤️"
                                                "star" -> "⭐"
                                                "cake" -> "🎂"
                                                "teddy" -> "🧸"
                                                "crown" -> "👑"
                                                "champion", "trophy" -> "🏆"
                                                "diamond" -> "💎"
                                                "car" -> "🏎️"
                                                "rocket" -> "🚀"
                                                else -> "🎁"
                                            }
                                            val affordable = liveGiftBalance >= price
                                            Card(
                                                modifier = Modifier.weight(1f).height(76.dp)
                                                    .clickable(enabled = !giftBusy && giftId.isNotBlank()) {
                                                        selectedGiftId = giftId
                                                        selectedGiftName = giftName
                                                        selectedGiftPrice = price
                                                        giftQuantity = 1
                                                        giftMessage = ""
                                                    },
                                                colors = CardDefaults.cardColors(containerColor = if (selectedGiftId == giftId)
                                                    Color(0xFF30203B) else Color(0xFF252041)),
                                                border = if (selectedGiftId == giftId)
                                                    BorderStroke(2.dp, Color(0xFFFF3D71)) else null,
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center) {
                                                    Text(emoji, fontSize = 25.sp)
                                                    Text("🪙$price", color = if (affordable) Color(0xFFD7D1EA) else Color(0xFFFF8A80),
                                                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                        repeat(5 - giftRow.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                            Button(
                                onClick = { showGiftConfirm = true },
                                enabled = !giftBusy && !liveGiftBalanceLoading && selectedGiftId.isNotBlank() &&
                                    liveGiftBalance >= selectedGiftPrice &&
                                    (if (isBattleRoom) battleGiftRecipientUid.isNotBlank() &&
                                        battleGiftRecipientUid in listOf(battleHostAUid, battleHostBUid)
                                     else creatorUid.isNotBlank()),
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFF3D71), contentColor = Color.White
                                )
                            ) {
                                Text(if (giftBusy) "Sending…" else "Send", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            }
                            if (giftMessage.isNotBlank()) {
                                Text(giftMessage, color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if ((!immersiveVideo || immersiveControlsVisible) && showControlPanel && isHost) {
                        Column(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 560.dp)
                                .padding(bottom = 54.dp)
                                .imePadding()
                                .verticalScroll(rememberScrollState())
                                .background(Color(0xFF181818)).padding(8.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when (activeLivePanel) {
                                        "guests" -> "LIVE GUESTS"
                                        "settings" -> "LIVE SETTINGS"
                                        "polls" -> "LIVE POLLS"
                                        "moderation" -> "LIVE MODERATION"
                                        "tasks" -> "LIVE TASKS"
                                        else -> "LIVE CONTROLS"
                                    }, color = Color.White, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { showControlPanel = false; activeLivePanel = "more" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close controls", tint = Color.White)
                                }
                            }
                    if (isHost) {
                        Column(
                            Modifier.fillMaxWidth().background(Color(0xFF202020)).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                    if (activeLivePanel == "guests") {
                            Text("Live guests", color = Color.White, fontWeight = FontWeight.Bold)
                            if (liveGuests.isEmpty()) {
                                Text("No active guest invitations or guests yet.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                            } else {
                                liveGuests.forEach { guest ->
                                    val guestName = guest["name"] as? String ?: "Live Creator"
                                    val guestStatus = guest["status"] as? String ?: "invited"
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(guestName, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                            Text(if (guestStatus == "accepted") "Guest accepted" else "Invitation pending",
                                                color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                        }
                                        OutlinedButton(
                                            enabled = removingGuestUid.isBlank(),
                                            onClick = {
                                                removingGuestUid = guest["uid"] as? String ?: ""
                                                val guestUid = removingGuestUid
                                                functions.getHttpsCallable("removeLiveArenaGuest")
                                                    .call(hashMapOf("roomId" to roomId, "guestUid" to guestUid))
                                                    .addOnSuccessListener {
                                                        liveGuests = liveGuests.filterNot { (it["uid"] as? String) == guestUid }
                                                        liveGuestsMessage = if (guestStatus == "accepted") "Guest removed from Live." else "Invitation cancelled."
                                                        removingGuestUid = ""
                                                    }
                                                    .addOnFailureListener { error ->
                                                        liveGuestsMessage = error.localizedMessage ?: "Could not update guest invitation."
                                                        removingGuestUid = ""
                                                    }
                                            }
                                        ) {
                                            Text(
                                                if (removingGuestUid == (guest["uid"] as? String)) "Updating…"
                                                else if (guestStatus == "accepted") "Remove" else "Cancel"
                                            )
                                        }
                                    }
                                }
                            }
                            if (liveGuestsMessage.isNotBlank()) {
                                Text(liveGuestsMessage, color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Invite a Live guest", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = guestLiveIdInput, onValueChange = { guestLiveIdInput = it.trim().uppercase().take(11) },
                                label = { Text("Creator PPA Live ID") }, placeholder = { Text("PPA1234ABCD") },
                                modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Button(enabled = !guestInviteBusy && guestLiveIdInput.matches(Regex("^PPA[0-9A-F]{8}$")),
                                onClick = {
                                    guestInviteBusy = true
                                    guestInviteMessage = ""
                                    functions.getHttpsCallable("inviteLiveArenaGuest")
                                        .call(hashMapOf("roomId" to roomId, "guestLiveId" to guestLiveIdInput))
                                        .addOnSuccessListener { result ->
                                            val data = result.data as? Map<*, *>
                                            guestInviteMessage = "Invitation sent to " + (data?.get("guestName") as? String ?: "creator") + "."
                                            guestLiveIdInput = ""
                                            guestInviteBusy = false
                                        }
                                        .addOnFailureListener { error ->
                                            guestInviteMessage = error.localizedMessage ?: "Guest invitation failed."
                                            guestInviteBusy = false
                                        }
                                }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (guestInviteBusy) "Sending invitation…" else "Invite guest")
                            }
                            if (guestInviteMessage.isNotBlank()) Text(guestInviteMessage, color = Color(0xFFFFC46B))
                    }
                    if (activeLivePanel == "moderation") {
                        Text("Viewer moderation", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Manage viewers muted or blocked in this Live room.", color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(
                            enabled = !moderationRefreshLoading,
                            onClick = {
                                moderationRefreshLoading = true
                                functions.getHttpsCallable("listLiveArenaModeration")
                                    .call(hashMapOf("roomId" to roomId))
                                    .addOnSuccessListener { result ->
                                        val data = result.data as? Map<*, *>
                                        val members = data?.get("members") as? List<*>
                                        val muted = mutableSetOf<String>()
                                        val blocked = mutableSetOf<String>()
                                        members.orEmpty().forEach { item ->
                                            val member = item as? Map<*, *> ?: return@forEach
                                            val uid = member["uid"] as? String ?: return@forEach
                                            when (member["status"] as? String) {
                                                "muted" -> muted.add(uid)
                                                "blocked" -> blocked.add(uid)
                                            }
                                        }
                                        mutedViewerIds = muted
                                        blockedViewerIds = blocked
                                        moderationRefreshLoading = false
                                    }
                                    .addOnFailureListener { error ->
                                        chatError = error.localizedMessage ?: "Moderation list could not be refreshed."
                                        moderationRefreshLoading = false
                                    }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (moderationRefreshLoading) "Refreshing…" else "Refresh moderation list") }
                        if (mutedViewerIds.isEmpty() && blockedViewerIds.isEmpty()) {
                            Text("No viewers are currently muted or blocked.", color = Color.LightGray,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        mutedViewerIds.sorted().forEach { targetUid ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Muted viewer", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(targetUid, color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = {
                                    functions.getHttpsCallable("moderateLiveArenaViewer")
                                        .call(hashMapOf("roomId" to roomId, "targetUid" to targetUid, "action" to "unmute"))
                                        .addOnSuccessListener { mutedViewerIds = mutedViewerIds - targetUid }
                                        .addOnFailureListener { error ->
                                            chatError = error.localizedMessage ?: "Could not unmute viewer."
                                        }
                                }) { Text("Unmute") }
                            }
                        }
                        blockedViewerIds.sorted().forEach { targetUid ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Blocked viewer", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(targetUid, color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = {
                                    functions.getHttpsCallable("moderateLiveArenaViewer")
                                        .call(hashMapOf("roomId" to roomId, "targetUid" to targetUid, "action" to "unblock"))
                                        .addOnSuccessListener { blockedViewerIds = blockedViewerIds - targetUid }
                                        .addOnFailureListener { error ->
                                            chatError = error.localizedMessage ?: "Could not unblock viewer."
                                        }
                                }) { Text("Unblock") }
                            }
                        }
                        if (chatError.isNotBlank()) Text(chatError, color = Color(0xFFFF8A80),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (activeLivePanel == "settings") {
                            Text("Live room name", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),
                                value = roomTitleEdit,
                                onValueChange = { roomTitleEdit = it.take(100) },
                                label = { Text("Live name") },
                                placeholder = { Text("Enter your Live room name") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Text("Live access settings", color = Color.White, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                androidx.compose.material3.FilterChip(
                                    selected = roomVisibility == "public",
                                    onClick = { roomVisibility = "public"; roomEntryFee = "0" },
                                    label = { Text("Public") }
                                )
                                androidx.compose.material3.FilterChip(
                                    selected = roomVisibility == "private",
                                    onClick = { roomVisibility = "private"; if ((roomEntryFee.toIntOrNull() ?: 0) < 1) roomEntryFee = "49" },
                                    label = { Text("Private") }
                                )
                            }
                            if (roomVisibility == "private") {
                                OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),
                                    value = roomEntryFee,
                                    onValueChange = { roomEntryFee = it.filter(Char::isDigit).take(6) },
                                    label = { Text("Coins") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                            }
                            Button(
                                enabled = !settingsBusy && roomTitleEdit.trim().length >= 3 &&
                                    (roomVisibility == "public" || (roomEntryFee.toIntOrNull() ?: 0) in 1..100000),
                                onClick = {
                                    settingsBusy = true
                                    settingsMessage = ""
                                    val amount = if (roomVisibility == "public") 0 else roomEntryFee.toIntOrNull() ?: 0
                                    functions.getHttpsCallable("updateLiveArenaRoomSettings")
                                        .call(hashMapOf("roomId" to roomId, "title" to roomTitleEdit.trim(),
                                            "visibility" to roomVisibility, "entryCoins" to amount))
                                        .addOnSuccessListener {
                                            settingsBusy = false
                                            settingsMessage = "Live name and access settings updated."
                                        }
                                        .addOnFailureListener { error ->
                                            settingsBusy = false
                                            settingsMessage = error.localizedMessage ?: "Could not update Live settings."
                                        }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (settingsBusy) "Updating…" else "Update Live access") }
                            if (settingsMessage.isNotBlank()) Text(settingsMessage, color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (isHost) {
                    if (activeLivePanel == "polls") {
                            Text("Live Audience Poll", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = pollQuestion, onValueChange = { pollQuestion = it.take(180) },
                                label = { Text("Poll question") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = pollOptionA, onValueChange = { pollOptionA = it.take(60) },
                                label = { Text("Option 1") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = pollOptionB, onValueChange = { pollOptionB = it.take(60) },
                                label = { Text("Option 2") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            val draftPollOptions = listOf(pollOptionA, pollOptionB)
                                .map { it.trim() }
                            val pollOptionsAreValid = draftPollOptions.all { it.isNotBlank() } &&
                                draftPollOptions.map { it.lowercase() }.distinct().size == 2
                            Button(enabled = !pollBusy && pollQuestion.trim().length >= 5 && pollOptionsAreValid,
                                onClick = {
                                    pollBusy = true
                                    pollMessage = ""
                                    functions.getHttpsCallable("createLiveArenaPoll").call(hashMapOf(
                                        "roomId" to roomId, "question" to pollQuestion.trim(),
                                        "options" to draftPollOptions
                                    )).addOnSuccessListener {
                                        pollBusy = false
                                        pollQuestion = ""; pollOptionA = ""; pollOptionB = ""
                                        pollOptionC = ""; pollOptionD = ""
                                        pollMessage = "Poll published."
                                        refreshLivePolls()
                                    }.addOnFailureListener { error ->
                                        pollBusy = false
                                        pollMessage = error.localizedMessage ?: "Could not publish poll."
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (pollBusy) "Publishing…" else "Publish poll")
                            }

                            if (pollMessage.isNotBlank()) Text(pollMessage, color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall)
                    }
                    if (activeLivePanel == "tasks") {
                            Text("Live Task / Challenge", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = taskTitle, onValueChange = { taskTitle = it.take(80) },
                                label = { Text("Task title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = taskDescription, onValueChange = { taskDescription = it.take(240) },
                                label = { Text("Description / target") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = taskTarget, onValueChange = { taskTarget = it.filter(Char::isDigit).take(7) },
                                label = { Text("Gift coin target") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Button(enabled = !taskBusy && taskTitle.isNotBlank() && taskDescription.isNotBlank() &&
                                (taskTarget.toIntOrNull() ?: 0) in 1..1000000, onClick = {
                                taskBusy = true
                                functions.getHttpsCallable("updateLiveArenaTask")
                                    .call(hashMapOf("roomId" to roomId, "title" to taskTitle.trim(),
                                        "description" to taskDescription.trim(), "targetCoins" to (taskTarget.toIntOrNull() ?: 0)))
                                    .addOnSuccessListener {
                                        taskBusy = false
                                        taskMessage = "Task started. Viewer gifts will count toward its target."
                                        if (showTaskHistory) refreshTaskHistory()
                                    }
                                    .addOnFailureListener { error ->
                                        taskBusy = false
                                        taskMessage = error.localizedMessage ?: "Could not start Live task."
                                    }
                            }, modifier = Modifier.fillMaxWidth()) { Text(if (taskBusy) "Starting task…" else "Start / Replace Task") }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(enabled = !taskBusy && !taskHistoryLoading, onClick = {
                                    showTaskHistory = !showTaskHistory
                                    if (showTaskHistory) refreshTaskHistory()
                                }) { Text(if (showTaskHistory) "Hide task history" else "View task history", color = Color(0xFF9FC5FF)) }
                                Spacer(Modifier.weight(1f))
                                if (taskHistoryLoading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            }
                            if (showTaskHistory) {
                                if (taskHistory.isEmpty() && !taskHistoryLoading) Text("No completed or ended tasks yet.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                taskHistory.take(20).forEach { historyItem ->
                                    val historyTarget = (historyItem["targetCoins"] as? Number)?.toInt() ?: 0
                                    val historyProgress = (historyItem["progressCoins"] as? Number)?.toInt() ?: 0
                                    Column(Modifier.fillMaxWidth().background(Color(0xFF303030), RoundedCornerShape(8.dp)).padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(historyItem["title"] as? String ?: "Live task", color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text(historyItem["description"] as? String ?: "", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                        val reason = (historyItem["endedReason"] as? String)?.replace('_', ' ')
                                        Text("$historyProgress / $historyTarget coins • " + (historyItem["status"] as? String ?: "ended") + (reason?.let { " • $it" } ?: ""), color = Color(0xFFFFD27A), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            if (liveTask?.get("status") as? String == "active") {
                                TextButton(enabled = !taskBusy, onClick = {
                                    taskBusy = true
                                    functions.getHttpsCallable("endLiveArenaTask")
                                        .call(hashMapOf("roomId" to roomId))
                                        .addOnSuccessListener {
                                            taskBusy = false
                                            taskMessage = "Live task ended."
                                            liveTask = liveTask?.toMutableMap()?.apply { put("status", "ended") }
                                            if (showTaskHistory) refreshTaskHistory()
                                        }
                                        .addOnFailureListener { error ->
                                            taskBusy = false
                                            taskMessage = error.localizedMessage ?: "Could not end Live task."
                                        }
                                }) { Text("End current task", color = Color(0xFFFFC46B)) }
                            }
                            if (taskMessage.isNotBlank()) Text(taskMessage, color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    }
                    if (!isHost || !showControlPanel) {
                    if (!isHost || !showControlPanel) {
                    liveTask?.let { task ->
                        val target = (task["targetCoins"] as? Number)?.toInt() ?: 0
                        val progress = (task["progressCoins"] as? Number)?.toInt() ?: 0
                        val progressRatio = if (target > 0) (progress.toFloat() / target).coerceIn(0f, 1f) else 0f
                        val progressPercent = (progressRatio * 100).toInt()
                        val taskStatus = task["status"] as? String ?: "active"
                        Column(Modifier.fillMaxWidth().background(Color(0xFF3A2B13), RoundedCornerShape(10.dp)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("🎯 " + (task["title"] as? String ?: "Live Challenge"), color = Color.White,
                                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(if (taskStatus == "completed") "GOAL REACHED" else taskStatus.uppercase(),
                                    color = if (taskStatus == "completed") Color(0xFF9FE3A5) else Color(0xFFFFD27A),
                                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            Text(task["description"] as? String ?: "", color = Color.White)
                            Text("$progress / $target gift coins • $progressPercent%",
                                color = Color(0xFFFFD27A), style = MaterialTheme.typography.bodySmall)
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { progressRatio },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(if (taskStatus == "active") "Send gifts to help complete this creator challenge."
                                else "This Live challenge has ended.",
                                color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    }
                    if (!isHost || !showControlPanel) {
                    }
                    if (!isHost || !showControlPanel) {
                    if (giftActivity.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().background(Color(0xFF252525)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Recent Live Gifts", color = Color.White, fontWeight = FontWeight.Bold)
                            giftActivity.take(8).forEach { gift ->
                                val quantity = (gift["quantity"] as? Number)?.toInt() ?: 1
                                val coins = (gift["coins"] as? Number)?.toInt() ?: 0
                                Text("🎁 ${gift["senderName"] ?: "Viewer"} sent ${gift["giftName"] ?: "a gift"} ×$quantity to ${gift["receiverName"] ?: "Creator"} • $coins coins",
                                    color = Color.White, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    }
                    if (!isHost || !showControlPanel) {
                    }
                    if (!isHost || !showControlPanel) {
                    Column(Modifier.fillMaxWidth().background(Color(0xFF242424), RoundedCornerShape(10.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Audience Polls", color = Color.White, fontWeight = FontWeight.Bold)
                        if (livePolls.isEmpty()) {
                            Text("No poll is live yet. The creator can publish one for the audience.",
                                color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        }
                        livePolls.forEach { poll ->
                            val pollId = poll["pollId"] as? String ?: ""
                            val question = poll["question"] as? String ?: "Live poll"
                            val options = poll["options"] as? List<*> ?: emptyList<Any>()
                            val counts = poll["counts"] as? List<*> ?: emptyList<Any>()
                            val total = (poll["totalVotes"] as? Number)?.toInt() ?: 0
                            val myVote = (poll["myVote"] as? Number)?.toInt()
                            val pollOpen = poll["status"] == "open"
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(question, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(if (pollOpen) "LIVE" else "CLOSED",
                                    color = if (pollOpen) Color(0xFF9FE3A5) else Color.LightGray,
                                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                if (isHost && pollOpen) {
                                    TextButton(enabled = !pollBusy, onClick = {
                                        pollBusy = true
                                        functions.getHttpsCallable("closeLiveArenaPoll").call(hashMapOf(
                                            "roomId" to roomId, "pollId" to pollId
                                        )).addOnSuccessListener {
                                            pollBusy = false
                                            pollMessage = "Poll closed."
                                            refreshLivePolls()
                                        }.addOnFailureListener { error ->
                                            pollBusy = false
                                            pollMessage = error.localizedMessage ?: "Could not close poll."
                                        }
                                    }) { Text("Close", color = Color(0xFFFFC46B)) }
                                }
                            }
                            options.forEachIndexed { index, option ->
                                val count = (counts.getOrNull(index) as? Number)?.toInt() ?: 0
                                val percent = if (total > 0) count * 100 / total else 0
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(enabled = !isHost && myVote == null && pollOpen && !pollBusy,
                                            onClick = {
                                                pollBusy = true
                                                pollMessage = ""
                                                functions.getHttpsCallable("voteLiveArenaPoll").call(hashMapOf(
                                                    "roomId" to roomId, "pollId" to pollId, "optionIndex" to index
                                                )).addOnSuccessListener { result ->
                                                    val response = result.data as? Map<*, *>
                                                    val updatedCounts = response?.get("counts") as? List<*>
                                                    val updatedTotal = (response?.get("totalVotes") as? Number)?.toInt() ?: total + 1
                                                    livePolls = livePolls.map { current ->
                                                        if (current["pollId"] == pollId) {
                                                            val updatedPoll = current.entries.associate { it.key to it.value }.toMutableMap()
                                                            updatedPoll["myVote"] = index
                                                            if (updatedCounts != null) updatedPoll["counts"] = updatedCounts
                                                            updatedPoll["totalVotes"] = updatedTotal
                                                            updatedPoll
                                                        } else current
                                                    }
                                                    pollBusy = false
                                                    pollMessage = "Your vote has been submitted."
                                                    refreshLivePolls()
                                                }.addOnFailureListener { error ->
                                                    pollBusy = false
                                                    pollMessage = error.localizedMessage ?: "Vote could not be submitted."
                                                }
                                            }) {
                                            Text((option as? String ?: "Option") + if (myVote == index) " ✓" else "",
                                                color = if (myVote == index) Color(0xFFFFD27A) else Color.White)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Text("$count votes • $percent%", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                    }
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { if (total > 0) (count.toFloat() / total).coerceIn(0f, 1f) else 0f },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            Text(when {
                                myVote != null -> "You voted • $total total votes"
                                !pollOpen -> "$total total votes • Poll closed"
                                isHost -> "$total total votes • Waiting for audience"
                                else -> "$total total votes • Select one option to vote"
                            }, color = Color(0xFFFFD27A), style = MaterialTheme.typography.bodySmall)
                        }
                        if (pollMessage.isNotBlank()) Text(pollMessage, color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall)
                    }

                    if (!isHost || isBattleRoom) {
                        if (isBattleRoom && battleHostAUid.isNotBlank() && battleHostBUid.isNotBlank()) {
                            Row(
                                Modifier.fillMaxWidth().background(Color(0xFF202020)).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Gift to", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                androidx.compose.material3.FilterChip(
                                    selected = battleGiftRecipientUid == battleHostAUid,
                                    onClick = { battleGiftRecipientUid = battleHostAUid },
                                    enabled = !giftBusy,
                                    label = { Text("Creator 1") }
                                )
                                androidx.compose.material3.FilterChip(
                                    selected = battleGiftRecipientUid == battleHostBUid,
                                    onClick = { battleGiftRecipientUid = battleHostBUid },
                                    enabled = !giftBusy,
                                    label = { Text("Creator 2") }
                                )
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth().background(Color(0xFF202020)).padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Choose a gift", color = Color.White, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f))
                                Text(
                                    if (liveGiftBalanceLoading) "Checking coins…" else "🪙 $liveGiftBalance",
                                    color = Color(0xFFFFD27A), fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (giftCatalog.isEmpty()) {
                                Text("Gifts unavailable", color = Color.LightGray)
                            } else {
                                giftCatalog.chunked(5).forEach { giftRow ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        giftRow.forEach { gift ->
                                            val giftId = gift["giftId"] as? String ?: ""
                                            val giftName = gift["name"] as? String ?: "Gift"
                                            val price = (gift["coinPrice"] as? Number)?.toInt() ?: 0
                                            val giftEmoji = when (giftName.lowercase()) {
                                                "rose" -> "🌹"
                                                "lolly", "lollipop" -> "🍭"
                                                "choco", "chocolate" -> "🍫"
                                                "heart" -> "❤️"
                                                "star" -> "⭐"
                                                "cake" -> "🎂"
                                                "teddy" -> "🧸"
                                                "crown" -> "👑"
                                                "car" -> "🏎️"
                                                "rocket" -> "🚀"
                                                else -> "🎁"
                                            }
                                            val affordable = liveGiftBalance >= price
                                            Card(
                                                modifier = Modifier.weight(1f).clickable(enabled = !giftBusy && affordable && giftId.isNotBlank()) {
                                                    selectedGiftId = giftId
                                                    selectedGiftName = giftName
                                                    selectedGiftPrice = price
                                                    giftMessage = ""
                                                },
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (selectedGiftId == giftId) Color(0xFF633047)
                                                        else Color(0xFF29243B)
                                                ),
                                                border = if (selectedGiftId == giftId)
                                                    androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF3D71)) else null
                                            ) {
                                                Column(Modifier.fillMaxWidth().padding(vertical = 7.dp, horizontal = 2.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(giftEmoji, fontSize = 23.sp)
                                                    Text(giftName, color = Color.White, fontSize = 10.sp, maxLines = 1)
                                                    Text("🪙$price", color = if (affordable) Color(0xFFFFD27A) else Color(0xFFFF8A80),
                                                        fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                        repeat(5 - giftRow.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                            Text("Quantity", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf(1, 3, 5, 10, 15, 20, 25, 30, 50, 100, 500, 1000).forEach { quantity ->
                                    androidx.compose.material3.FilterChip(
                                        selected = !giftQuantityCustomMode && giftQuantity == quantity,
                                        onClick = {
                                            giftQuantity = quantity
                                            giftQuantityCustomMode = false
                                            giftQuantityCustomText = ""
                                        },
                                        enabled = !giftBusy,
                                        label = { Text(quantity.toString()) }
                                    )
                                }
                                OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),
                                    value = giftQuantityCustomText,
                                    onValueChange = { value ->
                                        val digits = value.filter { it.isDigit() }.take(4)
                                        giftQuantityCustomText = digits
                                        giftQuantityCustomMode = true
                                        val parsed = digits.toIntOrNull()
                                        if (parsed != null && parsed in 1..1000) giftQuantity = parsed
                                    },
                                    modifier = Modifier.width(112.dp),
                                    enabled = !giftBusy,
                                    singleLine = true,
                                    label = { Text("Custom") },
                                    placeholder = { Text("1–1000") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().background(Color(0xFF202020)).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (selectedGiftId.isBlank()) "Select a gift" else "$selectedGiftName × $giftQuantity",
                                    color = Color.White, fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (selectedGiftId.isBlank()) "Choose a gift above before sending"
                                    else "Total: ${selectedGiftPrice.toLong() * giftQuantity} coins",
                                    color = Color(0xFFFFC46B), style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Button(
                                enabled = !giftBusy && selectedGiftId.isNotBlank() &&
                                    (!giftQuantityCustomMode || (giftQuantityCustomText.toIntOrNull() in 1..1000)) &&
                                    (if (isBattleRoom) battleGiftRecipientUid.isNotBlank() &&
                                        battleGiftRecipientUid in listOf(battleHostAUid, battleHostBUid)
                                     else creatorUid.isNotBlank()),
                                onClick = { showGiftConfirm = true }
                            ) { Text("Send gift") }
                        }
                        if (giftBusy || giftMessage.isNotBlank()) {
                            Text(if (giftBusy) "Sending gift…" else giftMessage,
                                color = if (giftBusy) Color.White else Color(0xFFFFC46B),
                                modifier = Modifier.fillMaxWidth().background(Color(0xFF202020)).padding(horizontal = 10.dp, vertical = 3.dp))
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().background(Color(0xFF202020), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color(0xFFFFC46B), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Live Gift Activity", color = Color.White, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f))
                            if (giftActivityLoading) {
                                CircularProgressIndicator(Modifier.size(15.dp), color = Color(0xFFFFC46B), strokeWidth = 2.dp)
                            } else {
                                TextButton(onClick = { refreshGiftActivity() }) {
                                    Text("Refresh", color = Color(0xFFFFC46B), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (giftActivity.isNotEmpty()) {
                            giftActivity.take(5).forEach { entry ->
                                val sender = entry["senderName"] as? String ?: "Viewer"
                                val receiver = entry["receiverName"] as? String ?: "Creator"
                                val giftName = entry["giftName"] as? String ?: "Gift"
                                val quantity = (entry["quantity"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
                                val coins = (entry["coins"] as? Number)?.toInt() ?: 0
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("$sender → $receiver", color = Color.White, style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold)
                                        Text("$giftName × $quantity", color = Color(0xFFFFD27A), style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("$coins coins", color = Color(0xFFFFC46B), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else if (giftActivityMessage.isNotBlank()) {
                            Text(giftActivityMessage, color = Color(0xFFFFA3A3), style = MaterialTheme.typography.bodySmall)
                        } else if (giftActivityLoading) {
                            Text("Loading recent gifts…", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("No gifts yet. Recent viewer gifts will appear here for everyone in this Live room.",
                                color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    }
                    }
                    if (!isHost || !showControlPanel) {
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
                                        Text(sender, color = Color(0xFFFFC46B), fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable(enabled = isHost && senderUid.isNotBlank() && senderUid != creatorUid) {
                                                selectedViewer = chat
                                                selectedViewerProfile = null
                                                viewerProfileLoading = false
                                                viewerActionMessage = ""
                                                refreshSelectedViewerProfile(senderUid)
                                            })
                                        Text(chat["text"] as? String ?: "", color = Color.White)
                                    }
                                    if (senderUid.isNotBlank() && senderUid != creatorUid) {
                                        TextButton(onClick = {
                                            reportTargetUid = senderUid
                                            reportMessageId = chat["messageId"] as? String ?: chat["id"] as? String
                                            reportReason = "Spam"
                                            reportDetails = ""
                                            reportFeedback = ""
                                        }) { Text("Report", color = Color(0xFFFF8A80)) }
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
                if (showGiftConfirm && selectedGiftId.isNotBlank()) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { if (!giftBusy) showGiftConfirm = false },
                        title = { Text("Confirm gift") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("$selectedGiftName × $giftQuantity")
                                Text("Total cost: ${selectedGiftPrice.toLong() * giftQuantity} coins")
                                Text("This amount will be deducted from your coin wallet.")
                            }
                        },
                        confirmButton = {
                            Button(enabled = !giftBusy, onClick = {
                                giftBusy = true
                                giftMessage = ""
                                functions.getHttpsCallable("sendLiveArenaGift")
                                    .call(hashMapOf(
                                        "receiverUid" to if (isBattleRoom) battleGiftRecipientUid else creatorUid,
                                        "giftId" to selectedGiftId,
                                        "quantity" to giftQuantity,
                                        "idempotencyKey" to UUID.randomUUID().toString(),
                                        "roomId" to roomId,
                                        "battleId" to battleId
                                    ))
                                    .addOnSuccessListener { result ->
                                        val data = result.data as? Map<*, *>
                                        val spent = (data?.get("coinsSpent") as? Number)?.toInt() ?: 0
                                        if (data?.get("duplicate") != true) liveGiftBalance = (liveGiftBalance - spent).coerceAtLeast(0)
                                        giftMessage = if (data?.get("duplicate") == true) "Gift already processed."
                                            else "Sent $giftQuantity × $selectedGiftName • $spent coins"
                                        giftBusy = false
                                        showGiftConfirm = false
                                        refreshGiftActivity()
                                        onGiftSent()
                                    }
                                    .addOnFailureListener { error ->
                                        giftMessage = error.localizedMessage ?: "Gift could not be sent."
                                        giftBusy = false
                                        showGiftConfirm = false
                                    }
                            }) { Text(if (giftBusy) "Sending…" else "Confirm & send") }
                        },
                        dismissButton = {
                            TextButton(enabled = !giftBusy, onClick = { showGiftConfirm = false }) { Text("Cancel") }
                        }
                    )
                }
                if (selectedViewer != null) {
                    val viewer = selectedViewer!!
                    val viewerUid = viewer["uid"] as? String ?: ""
                    val viewerData = selectedViewerProfile ?: emptyMap<Any, Any>()
                    val viewerName = viewerData["name"] as? String ?: viewer["displayName"] as? String ?: "Viewer"
                    val viewerLiveId = viewerData["liveId"] as? String ?: "Not available"
                    val viewerPhoto = viewerData["profilePhotoUrl"] as? String ?: ""
                    val viewerStatus = viewerData["moderationStatus"] as? String ?: "active"
                    val viewerInRoom = viewerData["activeInRoom"] as? Boolean ?: false
                    val canManageViewer = viewerData["canManageViewers"] == true
                    val canModerateViewerChat = viewerData["canModerateChat"] == true
                    val viewerIsHost = viewerData["isHost"] == true
                    val viewerBlocked = viewerStatus == "blocked"
                    val viewerMuted = viewerStatus == "muted"
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { if (!viewerActionBusy) { selectedViewer = null; selectedViewerProfile = null } },
                        title = { Text("Viewer Profile") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (viewerPhoto.startsWith("https://")) {
                                        AsyncImage(
                                            model = viewerPhoto,
                                            contentDescription = "Viewer profile photo",
                                            modifier = Modifier.size(64.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(viewerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("PPA Live ID: $viewerLiveId", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Text(if (viewerInRoom) "Status: In this Live" else "Status: Not in this Live",
                                    color = if (viewerInRoom) Color(0xFF80D89A) else Color.LightGray)
                                Text("Moderation: " + viewerStatus.replaceFirstChar { it.uppercase() },
                                    color = if (viewerBlocked || viewerStatus == "removed") Color(0xFFFF8A80) else Color.White)
                                if (viewerProfileLoading) CircularProgressIndicator()
                                if (viewerActionMessage.isNotBlank()) Text(viewerActionMessage, color = MaterialTheme.colorScheme.error)
                            }
                        },
                        confirmButton = {
                            Column(horizontalAlignment = Alignment.End) {
                                if (viewerIsHost && viewerInRoom && !viewerBlocked && viewerStatus != "removed") {
                                    TextButton(enabled = !viewerActionBusy && !viewerProfileLoading && viewerUid.isNotBlank(),
                                        onClick = {
                                            viewerActionBusy = true
                                            viewerActionMessage = ""
                                            functions.getHttpsCallable("inviteLiveArenaGuest")
                                                .call(hashMapOf("roomId" to roomId, "guestLiveId" to viewerLiveId))
                                                .addOnSuccessListener {
                                                    viewerActionBusy = false
                                                    viewerActionMessage = "Guest invitation sent."
                                                }
                                                .addOnFailureListener { error ->
                                                    viewerActionBusy = false
                                                    viewerActionMessage = error.localizedMessage ?: "Invitation could not be sent."
                                                }
                                        }) { Text(if (viewerActionBusy) "Please wait…" else "Invite as Guest") }
                                }
                                if (canModerateViewerChat && viewerInRoom && !viewerBlocked && viewerStatus != "removed") {
                                    TextButton(enabled = !viewerActionBusy && !viewerProfileLoading,
                                        onClick = {
                                            moderateSelectedViewer(
                                                if (viewerMuted) "unmute" else "mute",
                                                if (viewerMuted) "Viewer unmuted." else "Viewer muted."
                                            )
                                        }) { Text(if (viewerMuted) "Unmute Chat" else "Mute Chat") }
                                }
                                if (canManageViewer) {
                                    TextButton(enabled = !viewerActionBusy && !viewerProfileLoading && viewerUid.isNotBlank(),
                                        onClick = {
                                            moderateSelectedViewer(
                                                if (viewerBlocked) "unblock" else "block",
                                                if (viewerBlocked) "Viewer unblocked." else "Viewer blocked."
                                            )
                                        }) { Text(if (viewerBlocked) "Unblock User" else "Block User") }
                                    if (viewerInRoom && !viewerBlocked && viewerStatus != "removed") {
                                        TextButton(enabled = !viewerActionBusy && !viewerProfileLoading && viewerUid.isNotBlank(),
                                            onClick = { moderateSelectedViewer("remove", "Viewer removed from this Live.") }
                                        ) { Text("Remove from Live") }
                                    }
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(enabled = !viewerActionBusy, onClick = {
                                selectedViewer = null
                                selectedViewerProfile = null
                                viewerActionMessage = ""
                            }) { Text("Close") }
                        }
                    )
                }
                if (reportTargetUid.isNotBlank()) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { if (!reportBusy) reportTargetUid = "" },
                        title = { Text("Report Live content") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Choose a reason. The report is sent privately to PPA moderation.")
                                listOf("Spam", "Harassment or bullying", "Hate speech", "Inappropriate content", "Threats or violence", "Other").forEach { reason ->
                                    androidx.compose.material3.FilterChip(selected = reportReason == reason, onClick = { reportReason = reason }, label = { Text(reason) })
                                }
                                OutlinedTextField(
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    disabledTextColor = Color.LightGray,
                                    cursorColor = Color(0xFF64A5FF),
                                    focusedContainerColor = Color(0xFF202020),
                                    unfocusedContainerColor = Color(0xFF202020),
                                    focusedLabelColor = Color(0xFF90B8FF),
                                    unfocusedLabelColor = Color(0xFFCCCCCC),
                                    focusedPlaceholderColor = Color(0xFFBDBDBD),
                                    unfocusedPlaceholderColor = Color(0xFFBDBDBD)
                                ),value = reportDetails, onValueChange = { reportDetails = it.take(500) },
                                    label = { Text("Additional details (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4)
                                if (reportFeedback.isNotBlank()) Text(reportFeedback, color = Color(0xFFB3261E))
                            }
                        },
                        confirmButton = {
                            Button(enabled = !reportBusy, onClick = {
                                reportBusy = true
                                reportFeedback = ""
                                val payload = hashMapOf<String, Any>("roomId" to roomId, "targetUid" to reportTargetUid,
                                    "reason" to reportReason, "details" to reportDetails.trim())
                                reportMessageId?.let { payload["messageId"] = it }
                                functions.getHttpsCallable("reportLiveArenaContent").call(payload)
                                    .addOnSuccessListener {
                                        reportBusy = false
                                        reportTargetUid = ""
                                        chatError = "Report submitted. Thank you for helping keep Live Arena safe."
                                    }
                                    .addOnFailureListener { error ->
                                        reportBusy = false
                                        reportFeedback = error.localizedMessage ?: "Report could not be submitted."
                                    }
                            }) { Text(if (reportBusy) "Submitting…" else "Submit report") }
                        },
                        dismissButton = { TextButton(enabled = !reportBusy, onClick = { reportTargetUid = "" }) { Text("Cancel") } }
                    )
                }
            }
        }
        }
    }
}
}
}
