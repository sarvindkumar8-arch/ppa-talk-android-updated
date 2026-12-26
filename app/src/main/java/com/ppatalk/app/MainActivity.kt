// PPA Talk launcher branding: supplied logo icon and white-orange-yellow slogan.
package com.ppatalk.app

import android.os.Bundle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.app.Activity
import android.net.Uri
import android.content.ContentUris
import android.provider.MediaStore
import android.Manifest
import android.media.MediaPlayer
import android.content.Intent
import android.widget.Toast
import android.widget.VideoView
import android.widget.MediaController
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Composition
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ExportException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.functions.FirebaseFunctions
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import com.google.firebase.messaging.FirebaseMessaging
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private val RoyalBlue = Color(0xFF2457D6)
private val Orange = Color(0xFFF27A21)

private data class ProfileGalleryItem(
    val id: String, val url: String, val thumbnailUrl: String,
    val type: String, val category: String, val caption: String,
    val securePath: String? = null,
    val createdAt: Long = 0L,
    val isPostRecord: Boolean = false,
    val audience: String = "public"
)

private data class LocationSuggestion(
    val title: String, val subtitle: String, val lat: Double? = null, val lng: Double? = null
)

private data class DeviceGalleryMedia(
    val uri: Uri,
    val type: String,
    val dateAdded: Long,
    val durationMs: Long = 0L
)

private fun loadDeviceGallery(context: android.content.Context): List<DeviceGalleryMedia> {
    val result = mutableListOf<DeviceGalleryMedia>()
    val collection = MediaStore.Files.getContentUri("external")
    val projection = arrayOf(
        MediaStore.Files.FileColumns._ID,
        MediaStore.Files.FileColumns.MEDIA_TYPE,
        MediaStore.Files.FileColumns.DATE_ADDED,
        MediaStore.Video.VideoColumns.DURATION
    )
    val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=?"
    val args = arrayOf(
        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
    )
    context.contentResolver.query(collection, projection, selection, args,
        "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
        val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
        val durationCol = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val kind = if (cursor.getInt(typeCol) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) "video" else "image"
            val uri = ContentUris.withAppendedId(collection, id)
            val duration = if (kind == "video" && durationCol >= 0 && !cursor.isNull(durationCol)) cursor.getLong(durationCol) else 0L
            result.add(DeviceGalleryMedia(uri, kind, cursor.getLong(dateCol), duration))
        }
    }
    return result
}

@UnstableApi
private fun exportPhotoSlideshow(
    context: android.content.Context,
    photoUris: List<Uri>,
    musicUri: Uri?,
    secondsPerPhoto: Int,
    onComplete: (Result<java.io.File>) -> Unit
) {
    if (photoUris.isEmpty()) {
        onComplete(Result.failure(IllegalArgumentException("Select at least one photo.")))
        return
    }
    val durationMs = secondsPerPhoto.coerceIn(1, 10) * 1000L
    val videoItems = photoUris.map { uri ->
        val image = MediaItem.Builder().setUri(uri).setImageDurationMs(durationMs).build()
        EditedMediaItem.Builder(image).setFrameRate(30).build()
    }
    val videoSequence = EditedMediaItemSequence.Builder(videoItems).build()
    val sequences = mutableListOf(videoSequence)
    if (musicUri != null) {
        val totalDurationMs = durationMs * photoUris.size
        val audioMediaItem = MediaItem.Builder()
            .setUri(musicUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(0)
                    .setEndPositionMs(totalDurationMs)
                    .build()
            ).build()
        val audioItem = EditedMediaItem.Builder(audioMediaItem).setRemoveVideo(true).build()
        sequences.add(EditedMediaItemSequence.Builder(listOf(audioItem)).build())
    }
    val composition = Composition.Builder(sequences).build()
    val output = java.io.File(context.cacheDir, "ppa_reel_slideshow_${System.currentTimeMillis()}.mp4")
    if (output.exists()) output.delete()
    val transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
            onComplete(if (output.exists() && output.length() > 0L) Result.success(output)
                else Result.failure(IllegalStateException("The Reel export produced an empty video.")))
        }
        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
            onComplete(Result.failure(exportException))
        }
    }).build()
    runCatching { transformer.start(composition, output.absolutePath) }
        .onFailure { onComplete(Result.failure(it)) }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
private fun exportEditedReel(context: android.content.Context, sourceUri: Uri, musicUri: Uri?, trimStartFraction: Float, trimEndFraction: Float, sourceDurationMs: Long, speed: Float, muteOriginalAudio: Boolean, onComplete: (Result<java.io.File>) -> Unit) {
    if (sourceDurationMs <= 0L) { onComplete(Result.failure(IllegalArgumentException("Video duration could not be read."))); return }
    val startMs = (sourceDurationMs * trimStartFraction.coerceIn(0f, 0.95f)).toLong()
    val endMs = (sourceDurationMs * trimEndFraction.coerceIn(0.05f, 1f)).toLong()
    if (endMs - startMs < 500L) { onComplete(Result.failure(IllegalArgumentException("Select at least 0.5 seconds."))); return }
    val playbackSpeed = speed.coerceIn(0.5f, 2f)
    val clipped = androidx.media3.common.MediaItem.Builder().setUri(sourceUri).setClippingConfiguration(androidx.media3.common.MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build()).build()
    val audioProcessor = androidx.media3.common.audio.SonicAudioProcessor().apply { setSpeed(playbackSpeed) }
    val effects = androidx.media3.transformer.Effects(
        if (muteOriginalAudio) emptyList() else listOf(audioProcessor),
        listOf(androidx.media3.effect.SpeedChangeEffect(playbackSpeed))
    )
    val editedVideo = androidx.media3.transformer.EditedMediaItem.Builder(clipped)
        .setRemoveAudio(muteOriginalAudio)
        .setEffects(effects)
        .build()
    val sequences = mutableListOf(androidx.media3.transformer.EditedMediaItemSequence.Builder(listOf(editedVideo)).build())
    if (musicUri != null) {
        val musicDuration = ((endMs - startMs) / playbackSpeed).toLong().coerceAtLeast(500L)
        val music = androidx.media3.common.MediaItem.Builder().setUri(musicUri).setClippingConfiguration(androidx.media3.common.MediaItem.ClippingConfiguration.Builder().setStartPositionMs(0).setEndPositionMs(musicDuration).build()).build()
        sequences.add(androidx.media3.transformer.EditedMediaItemSequence.Builder(listOf(androidx.media3.transformer.EditedMediaItem.Builder(music).setRemoveVideo(true).build())).build())
    }
    val composition = androidx.media3.transformer.Composition.Builder(sequences).build()
    val output = java.io.File(context.cacheDir, "ppa_reel_edited_" + System.currentTimeMillis() + ".mp4")
    if (output.exists()) output.delete()
    val transformer = androidx.media3.transformer.Transformer.Builder(context).addListener(object : androidx.media3.transformer.Transformer.Listener {
        override fun onCompleted(composition: androidx.media3.transformer.Composition, exportResult: androidx.media3.transformer.ExportResult) { onComplete(if (output.exists() && output.length() > 0L) Result.success(output) else Result.failure(IllegalStateException("Empty Reel export."))) }
        override fun onError(composition: androidx.media3.transformer.Composition, exportResult: androidx.media3.transformer.ExportResult, exportException: androidx.media3.transformer.ExportException) { onComplete(Result.failure(exportException)) }
    }).build()
    runCatching { transformer.start(composition, output.absolutePath) }.onFailure { onComplete(Result.failure(it)) }
}
@Composable
private fun rememberProfileDisplayUrl(sourceUrl: String): String {
    var resolvedUrl by remember(sourceUrl) { mutableStateOf(sourceUrl) }
    LaunchedEffect(sourceUrl) {
        resolvedUrl = ""
        val objectPath = firebaseStorageObjectPath(sourceUrl)
        if (objectPath.isNullOrBlank() ||
            !(objectPath.startsWith("profile_photos/") || objectPath.startsWith("cover_photos/"))) {
            resolvedUrl = sourceUrl
        } else {
            FirebaseStorage.getInstance().reference.child(objectPath).downloadUrl
                .addOnSuccessListener { uri -> resolvedUrl = uri.toString() }
                .addOnFailureListener { error ->
                    android.util.Log.w("PpaProfileMedia", "Could not refresh profile display URL for " + objectPath, error)
                }
        }
    }
    return resolvedUrl
}

private fun firebaseStorageObjectPath(value: String): String? {
    if (value.startsWith("profile_photos/") || value.startsWith("cover_photos/")) return value
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return null
    val segments = uri.pathSegments
    val objectIndex = segments.indexOf("o")
    if (objectIndex < 0 || objectIndex + 1 >= segments.size) return null
    return runCatching { Uri.decode(segments[objectIndex + 1]) }.getOrNull()
}

private fun persistReelDraftVideo(context: android.content.Context, source: Uri): Uri {
    val directory = java.io.File(context.filesDir, "reel_drafts").apply { if (!exists()) mkdirs() }
    val target = java.io.File(directory, "draft_video_${System.currentTimeMillis()}.mp4")
    context.contentResolver.openInputStream(source).use { input ->
        requireNotNull(input) { "Could not read the selected video." }.use { stream ->
            target.outputStream().use { output -> stream.copyTo(output) }
        }
    }
    return Uri.fromFile(target)
}

@Composable
private fun rememberSecureMediaUrl(
    mediaType: String,
    documentId: String,
    storagePath: String,
    legacyUrl: String
): String {
    val legacyObjectPath = remember(legacyUrl) { firebaseStorageObjectPath(legacyUrl).orEmpty() }
    val legacyProtectedMedia = remember(legacyObjectPath) {
        legacyObjectPath.startsWith("post_photos/") ||
            legacyObjectPath.startsWith("stories/") ||
            legacyObjectPath.startsWith("reels/")
    }
    // Older Phase 1-4 records may have only mediaUrl and no storagePath.
    // Reuse the path parsed from that legacy URL as the callable hint; the backend
    // still loads the canonical reference from Firestore and enforces ownership/audience.
    val effectiveStoragePath = remember(storagePath, legacyObjectPath) {
        storagePath.ifBlank { legacyObjectPath }
    }
    var resolvedUrl by remember(mediaType, documentId, storagePath, legacyUrl) {
        mutableStateOf(if (effectiveStoragePath.isBlank() && !legacyProtectedMedia) legacyUrl else "")
    }
    LaunchedEffect(mediaType, documentId, effectiveStoragePath, legacyUrl, legacyProtectedMedia) {
        if (documentId.isBlank() || effectiveStoragePath.isBlank()) {
            // Never expose legacy Firebase content download-token URLs. If a protected
            // legacy URL contains a valid Storage path, resolve it through the secure callable.
            resolvedUrl = if (legacyProtectedMedia) "" else legacyUrl
        } else {
            // Never fall back to a token URL when authorization fails for a path-backed record.
            resolvedUrl = "";
            val authUser = FirebaseAuth.getInstance().currentUser
            if (authUser == null) {
                resolvedUrl = "MEDIA_ERROR:No signed-in Firebase user."
            } else {
                // Force refresh before callable invocation to ensure the callable receives a current ID token.
                authUser.getIdToken(true)
                    .addOnSuccessListener {
                        FirebaseFunctions.getInstance("asia-south1")
                            .getHttpsCallable("getSecureMediaUrl")
                            .call(mapOf(
                                "mediaType" to mediaType,
                                "documentId" to documentId,
                                "objectPath" to effectiveStoragePath
                            ))
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                val secureUrl = data?.get("url") as? String
                                val serverResolvedPath = data?.get("objectPath") as? String ?: "NOT_RETURNED"
                                android.util.Log.d(
                                    "PpaSecureMedia",
                                    "Resolved post=$documentId requested=$effectiveStoragePath serverResolved=$serverResolvedPath"
                                )
                                if (!secureUrl.isNullOrBlank()) resolvedUrl = secureUrl
                                else resolvedUrl = "MEDIA_ERROR:Function returned an empty URL."
                            }
                            .addOnFailureListener { ex ->
                                android.util.Log.e("PpaSecureMedia", "Callable failed type=$mediaType post=$documentId path=$effectiveStoragePath", ex)
                                resolvedUrl = "MEDIA_ERROR:" + (ex.localizedMessage ?: ex.toString())
                            }
                    }
                    .addOnFailureListener { ex ->
                        android.util.Log.e("PpaSecureMedia", "ID token refresh failed", ex)
                        resolvedUrl = "MEDIA_ERROR:Token refresh failed: " + (ex.localizedMessage ?: ex.toString())
                    }
            }
        }
    }
    return resolvedUrl
}

@UnstableApi
class MainActivity : ComponentActivity(), PaymentResultWithDataListener {
    private var pendingPaymentType: String = "marketplace"
    private var notificationIntentState by androidx.compose.runtime.mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationIntentState = intent
    }
    fun startLiveArenaCoinCheckout(order: Map<*, *>) {
        try {
            val keyId = order["keyId"]?.toString().orEmpty()
            val orderId = order["razorpayOrderId"]?.toString().orEmpty()
            val amount = (order["amount"] as? Number)?.toInt() ?: 0
            val coins = (order["coins"] as? Number)?.toInt() ?: 0
            if (!keyId.startsWith("rzp_test_") || orderId.isBlank() || amount <= 0 || coins <= 0) {
                Toast.makeText(this, "Coin checkout details are invalid.", Toast.LENGTH_LONG).show()
                return
            }
            val options = org.json.JSONObject().apply {
                put("name", "PPA CONNECT")
                put("description", "$coins Coins")
                put("currency", "INR")
                put("amount", amount)
                put("order_id", orderId)
                put("theme", org.json.JSONObject().put("color", "#F27A21"))
                put("notes", org.json.JSONObject().put("purchase_type", "live_arena_coins"))
            }
            pendingPaymentType = "live_arena_coins"
            val checkout = com.razorpay.Checkout()
            checkout.setKeyID(keyId)
            checkout.open(this, options)
        } catch (error: Exception) {
            pendingPaymentType = "marketplace"
            android.util.Log.e("PpaLiveArenaCoins", "Could not open Razorpay checkout", error)
            Toast.makeText(this, "Could not open payment gateway. Please try again.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onPaymentSuccess(razorpayPaymentId: String?, paymentData: PaymentData) {
        val data = paymentData.data
        val orderId = data.optString("razorpay_order_id")
        val paymentId = razorpayPaymentId.orEmpty()
        val signature = data.optString("razorpay_signature")
        if (orderId.isBlank() || paymentId.isBlank() || signature.isBlank()) {
            Toast.makeText(this, "Payment response incomplete. Please check Orders before retrying.", Toast.LENGTH_LONG).show()
            return
        }
        val callableName = if (pendingPaymentType == "live_arena_coins") "verifyLiveArenaCoinPayment" else "verifyMarketplacePayment"
        FirebaseFunctions.getInstance("asia-south1")
            .getHttpsCallable(callableName)
            .call(mapOf(
                "razorpay_order_id" to orderId,
                "razorpay_payment_id" to paymentId,
                "razorpay_signature" to signature
            ))
            .addOnSuccessListener { result ->
                val payload = result.getData() as? Map<*, *>
                val status = payload?.get("status")?.toString().orEmpty()
                val verified = payload?.get("verified") == true
                val message = if (pendingPaymentType == "live_arena_coins") {
                    if (verified) "Payment verified. ${payload?.get("coins") ?: 0} Coins added to your wallet."
                    else "Payment is not yet captured. Coins have not been added."
                } else when (status) {
                    "paid" -> "Test payment verified. Marketplace order paid."
                    "refund_required" -> "Payment verified, but stock needs review. Please contact support."
                    "authorized" -> "Payment authorized; waiting for capture confirmation."
                    else -> "Payment received; verification status: $status"
                }
                pendingPaymentType = "marketplace"
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener { error ->
                android.util.Log.e("PpaPayment", "Server payment verification failed", error)
                Toast.makeText(this, "Payment submitted. Server verification is pending; do not pay again.", Toast.LENGTH_LONG).show()
                pendingPaymentType = "marketplace"
            }
    }

    override fun onPaymentError(errorCode: Int, response: String?, paymentData: PaymentData) {
        android.util.Log.w("PpaPayment", "Checkout error code=$errorCode response=$response")
        pendingPaymentType = "marketplace"
        Toast.makeText(this, "Payment not completed. You can retry from your Wallet.", Toast.LENGTH_LONG).show()
    }
    private fun createIncomingCallNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ringtone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val channel = NotificationChannel(
                "ppa_incoming_calls_v2",
                "Incoming calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Ringtone and alerts for incoming PPA Talk calls"
                setSound(ringtone, AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build())
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 500, 1000)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
            manager.createNotificationChannel(NotificationChannel(
                "ppa_general_notifications",
                "PPA Talk notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Friend requests and social activity"
                enableVibration(true)
            })
            manager.createNotificationChannel(NotificationChannel(
                "ppa_chat_messages",
                "Chat messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "New messages from your PPA Talk friends"
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Checkout.preload(applicationContext)
        // Install App Check before any Auth, Firestore, Storage, or Functions calls.
        val appCheckFactory = if (BuildConfig.DEBUG) {
            // Keep the debug-only provider out of release compilation and packaging.
            Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
                .getMethod("getInstance")
                .invoke(null) as com.google.firebase.appcheck.AppCheckProviderFactory
        } else {
            PlayIntegrityAppCheckProviderFactory.getInstance()
        }
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(appCheckFactory)
        createIncomingCallNotificationChannel()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 4102)
        }
        notificationIntentState = intent
        setContent {
            PPATalkApp(
                notificationIntent = notificationIntentState,
                onNotificationIntentConsumed = { notificationIntentState = null }
            )
        }
    }
}

@UnstableApi
@Composable
fun PPATalkApp(notificationIntent: Intent? = null, onNotificationIntentConsumed: () -> Unit = {}) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("ppa_talk_preferences", android.content.Context.MODE_PRIVATE) }
    var isDarkMode by remember { mutableStateOf(preferences.getBoolean("dark_mode", false)) }
    val auth = remember { FirebaseAuth.getInstance() }
    // Clear the Google Sign-In app session on logout so the next sign-in opens
    // Google's account chooser instead of silently reusing the last Gmail account.
    val googleSignInClient = remember(context) {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .build()
        GoogleSignIn.getClient(context, options)
    }
    var user by remember {
        mutableStateOf(auth.currentUser?.takeIf {
            it.phoneNumber != null || it.providerData.any { provider -> provider.providerId == "phone" } || it.isEmailVerified
        })
    }
    val signOutAccount: () -> Unit = {
        val isGoogleUser = auth.currentUser?.providerData?.any { it.providerId == "google.com" } == true
        if (isGoogleUser) {
            googleSignInClient.signOut().addOnCompleteListener {
                auth.signOut()
                user = null
            }
        } else {
            auth.signOut()
            user = null
        }
    }
    LaunchedEffect(user?.uid) { user?.uid?.let { rememberAccountSession(context, it) } }
    val switchAccount: (String) -> Unit = { targetUid ->
        switchRememberedAccount(context, targetUid) { error ->
            if (error != null) android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val addAnotherAccount: () -> Unit = {
        val activeUid = auth.currentUser?.uid
        if (activeUid == null) signOutAccount()
        else rememberAccountSession(context, activeUid) { saved ->
            if (saved) signOutAccount()
            else android.widget.Toast.makeText(context,
                "Could not securely save this account. Check your connection and try again.",
                android.widget.Toast.LENGTH_LONG).show()
        }
    }
    // null = checking; true = Google account still needs its first PPA CONNECT profile.
    var googleProfileNeedsSetup by remember { mutableStateOf<Boolean?>(null) }

    DisposableEffect(auth) {
        val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val current = firebaseAuth.currentUser?.takeIf {
                it.phoneNumber != null || it.providerData.any { provider -> provider.providerId == "phone" } || it.isEmailVerified
            }
            user = current
            val isGoogleUser = current?.providerData?.any { it.providerId == "google.com" } == true
            if (isGoogleUser) {
                googleProfileNeedsSetup = null
                FirebaseFirestore.getInstance().collection("publicProfiles").document(current!!.uid).get()
                    .addOnSuccessListener { profile ->
                        // A profile document marks an account that has already entered PPA CONNECT.
                        // Do not force existing Google users through first-time onboarding again.
                        googleProfileNeedsSetup = !profile.exists()
                    }
                    .addOnFailureListener {
                        // Fail closed: do not send a Google user to Home if profile status cannot be verified.
                        googleProfileNeedsSetup = true
                    }
            } else {
                googleProfileNeedsSetup = false
            }
        }
        auth.addAuthStateListener(authListener)
        onDispose {
            auth.removeAuthStateListener(authListener)
        }
    }
    val lightColors = lightColorScheme(
        primary = RoyalBlue, onPrimary = Color.White,
        secondary = Orange, onSecondary = Color.White,
        tertiary = Color(0xFF345FCB), onTertiary = Color.White,
        background = Color(0xFFF3F5F9), onBackground = Color(0xFF172033),
        surface = Color.White, onSurface = Color(0xFF172033),
        surfaceVariant = Color(0xFFE8ECF3), onSurfaceVariant = Color(0xFF667085),
        outline = Color(0xFFD5DCE7), error = Color(0xFFB3261E)
    )
    val darkColors = darkColorScheme(
        primary = Color(0xFF8AA8FF), onPrimary = Color(0xFF10265C),
        secondary = Color(0xFFFFA45C), onSecondary = Color(0xFF4A2100),
        tertiary = Color(0xFFB8C8FF), onTertiary = Color(0xFF17264A),
        background = Color(0xFF101827), onBackground = Color(0xFFF3F5FA),
        surface = Color(0xFF1B2638), onSurface = Color(0xFFF3F5FA),
        surfaceVariant = Color(0xFF29364B), onSurfaceVariant = Color(0xFFB8C2D3),
        outline = Color(0xFF46546B), error = Color(0xFFFFB4AB)
    )
    MaterialTheme(colorScheme = if (isDarkMode) darkColors else lightColors) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (user == null) {
                AuthScreen(onAuthenticated = { user = FirebaseAuth.getInstance().currentUser })
            } else if (user!!.providerData.any { it.providerId == "google.com" } && googleProfileNeedsSetup == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = RoyalBlue)
                }
            } else if (user!!.providerData.any { it.providerId == "google.com" } && googleProfileNeedsSetup == true) {
                GoogleFirstProfileSetupScreen(
                    onProfileSaved = {
                        googleProfileNeedsSetup = false
                        user = FirebaseAuth.getInstance().currentUser
                    },
                    onSignOut = { signOutAccount() }
                )
            } else {
                MainSocialApp(
                    uid = user!!.uid,
                    email = user?.email.orEmpty(),
                    displayName = user?.displayName?.takeIf { it.isNotBlank() } ?: user?.email?.substringBefore("@").orEmpty(),
                    isDarkMode = isDarkMode,
                    onThemeModeChange = { enabled -> isDarkMode = enabled; preferences.edit().putBoolean("dark_mode", enabled).apply() },
                    onSignOut = { signOutAccount() },
                    onSwitchAccount = switchAccount,
                    onAddAccount = addAnotherAccount,
                    notificationIntent = notificationIntent,
                    onNotificationIntentConsumed = onNotificationIntentConsumed
                )
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoogleFirstProfileSetupScreen(
    onProfileSaved: () -> Unit,
    onSignOut: () -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var usernameStatus by remember { mutableStateOf("Enter a username to check availability.") }
    var usernameAvailable by remember { mutableStateOf(false) }
    var checkingUsername by remember { mutableStateOf(false) }

    LaunchedEffect(username) {
        val cleanUsername = username.trim().lowercase()
        usernameAvailable = false
        if (!cleanUsername.matches(Regex("^[a-z0-9_.]{4,20}$"))) {
            checkingUsername = false
            usernameStatus = if (cleanUsername.isBlank()) "Enter a username to check availability."
                else "Use 4–20 characters: a-z, 0-9, underscore or dot."
            return@LaunchedEffect
        }
        checkingUsername = true
        usernameStatus = "Checking username..."
        kotlinx.coroutines.delay(450)
        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser == null) {
            checkingUsername = false
            usernameStatus = "Sign-in session expired. Please sign in again."
            return@LaunchedEffect
        }
        // Refresh the Google user's Firebase ID token before the Firestore read.
        currentUser.getIdToken(true)
            .addOnSuccessListener {
                FirebaseFirestore.getInstance().collection("usernameClaims")
                    .document(cleanUsername).get()
                    .addOnSuccessListener { claim ->
                        if (username.trim().lowercase() != cleanUsername) return@addOnSuccessListener
                        val ownerUid = claim.getString("uid")
                        usernameAvailable = !claim.exists() || ownerUid == currentUser.uid
                        usernameStatus = if (usernameAvailable) "Username available."
                            else "This username is already taken. Please choose another."
                        checkingUsername = false
                    }
                    .addOnFailureListener { error ->
                        if (username.trim().lowercase() == cleanUsername) {
                            usernameAvailable = false
                            usernameStatus = if (error is com.google.firebase.firestore.FirebaseFirestoreException &&
                                error.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                "Username check permission denied. Please try again or contact support."
                            } else "Could not check username. Check your connection and try again."
                            checkingUsername = false
                        }
                    }
            }
            .addOnFailureListener {
                if (username.trim().lowercase() == cleanUsername) {
                    usernameAvailable = false
                    checkingUsername = false
                    usernameStatus = "Google sign-in session could not be verified. Please sign in again."
                }
            }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.White)
            .imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text("PPA", color = Color(0xFF123B86), fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(10.dp))
            Text("CONNECT", color = Color(0xFFEF6C00), fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
        }
        Text("Create. Connect. Share.", color = Color.Black,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Text("Complete your profile", color = Color(0xFF101828),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Choose the name and username people will see on PPA CONNECT.",
            color = Color(0xFF667085), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = fullName, onValueChange = { fullName = it },
            label = { Text("Full name") }, placeholder = { Text("Enter your full name") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { value ->
                username = value.lowercase().filter { it.isLetterOrDigit() || it == '_' || it == '.' }
                message = ""
            },
            label = { Text("Username") }, placeholder = { Text("Choose a unique username") },
            prefix = { Text("@") },
            supportingText = {
                Text(usernameStatus, color = when {
                    checkingUsername -> Color(0xFF667085)
                    usernameAvailable -> Color(0xFF16803C)
                    usernameStatus.contains("taken", ignoreCase = true) ||
                        usernameStatus.contains("denied", ignoreCase = true) -> MaterialTheme.colorScheme.error
                    else -> Color(0xFF667085)
                })
            },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val cleanName = fullName.trim()
                val cleanUsername = username.trim().lowercase()
                val currentUser = FirebaseAuth.getInstance().currentUser
                if (cleanName.isBlank() || cleanName.length > 60) {
                    isError = true
                    message = "Enter your full name (1–60 characters)."
                } else if (!cleanUsername.matches(Regex("^[a-z0-9_.]{4,20}$"))) {
                    isError = true
                    message = "Username must be 4–20 characters: a-z, 0-9, _ or ."
                } else if (!usernameAvailable || checkingUsername) {
                    isError = true
                    message = "Please wait for the username availability check to finish."
                } else if (currentUser == null) {
                    isError = true
                    message = "Session expired. Please sign in again."
                } else {
                    saving = true
                    message = ""
                    isError = false
                    currentUser.getIdToken(true)
                        .addOnSuccessListener {
                            val db = FirebaseFirestore.getInstance()
                            val profileRef = db.collection("publicProfiles").document(currentUser.uid)
                            val usernameRef = db.collection("usernameClaims").document(cleanUsername)
                            val directoryRef = db.collection("profileDirectory").document(currentUser.uid)
                            val usersRef = db.collection("users").document(currentUser.uid)
                            val timestamp = com.google.firebase.firestore.FieldValue.serverTimestamp()
                            db.runTransaction { transaction ->
                                val claim = transaction.get(usernameRef)
                                val existingProfile = transaction.get(profileRef)
                                if (claim.exists() && claim.getString("uid") != currentUser.uid) {
                                    throw com.google.firebase.firestore.FirebaseFirestoreException(
                                        "Username already taken. Please choose another.",
                                        com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED
                                    )
                                }
                                val visibility = existingProfile.getString("profileVisibility") ?: "public"
                                transaction.set(usernameRef, mapOf(
                                    "uid" to currentUser.uid, "username" to cleanUsername, "createdAt" to timestamp
                                ))
                                transaction.set(profileRef, mapOf(
                                    "uid" to currentUser.uid, "displayName" to cleanName, "username" to cleanUsername,
                                    "profileVisibility" to visibility, "updatedAt" to timestamp
                                ), com.google.firebase.firestore.SetOptions.merge())
                                transaction.set(directoryRef, mapOf(
                                    "uid" to currentUser.uid, "displayName" to cleanName, "username" to cleanUsername,
                                    "profileVisibility" to visibility, "updatedAt" to timestamp
                                ), com.google.firebase.firestore.SetOptions.merge())
                                // users/{uid} rules intentionally exclude displayName; keep public name in profile docs.
                                transaction.set(usersRef, mapOf(
                                    "uid" to currentUser.uid, "email" to currentUser.email.orEmpty(),
                                    "updatedAt" to timestamp
                                ), com.google.firebase.firestore.SetOptions.merge())
                                null
                            }.addOnSuccessListener {
                                currentUser.updateProfile(
                                    com.google.firebase.auth.UserProfileChangeRequest.Builder()
                                        .setDisplayName(cleanName).build()
                                ).addOnCompleteListener {
                                    saving = false
                                    onProfileSaved()
                                }
                            }.addOnFailureListener { exception ->
                                saving = false
                                isError = true
                                val detail = exception.localizedMessage ?: "Could not save profile."
                                message = if (detail.contains("already taken", ignoreCase = true)) {
                                    usernameAvailable = false
                                    usernameStatus = "This username is already taken. Please choose another."
                                    "This username is already taken. Please choose another."
                                } else if (detail.contains("PERMISSION_DENIED", ignoreCase = true)) {
                                    "Profile save permission denied. Please contact support."
                                } else detail
                            }
                        }
                        .addOnFailureListener { exception ->
                            saving = false
                            isError = true
                            message = exception.localizedMessage ?: "Could not verify Google sign-in session."
                        }
                }
            },
            enabled = !saving && usernameAvailable && !checkingUsername,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (saving) CircularProgressIndicator(
                modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp
            ) else Text("Save and Continue")
        }
        if (message.isNotBlank()) {
            Text(message, color = if (isError) MaterialTheme.colorScheme.error else RoyalBlue,
                modifier = Modifier.padding(top = 10.dp))
        }
        TextButton(onClick = onSignOut, enabled = !saving) { Text("Sign out") }
    }
}

private fun finishPhoneSignup(
    auth: FirebaseAuth,
    credential: com.google.firebase.auth.PhoneAuthCredential,
    phoneNumber: String,
    password: String,
    displayName: String,
    onResult: (Boolean, String) -> Unit
) {
    auth.signInWithCredential(credential)
        .addOnSuccessListener {
            val payload = hashMapOf(
                "phoneNumber" to phoneNumber,
                "password" to password,
                "displayName" to displayName
            )
            FirebaseFunctions.getInstance("asia-south1")
                .getHttpsCallable("registerWithPhonePassword").call(payload)
                .addOnSuccessListener { result ->
                    val token = (result.getData() as? Map<*, *>)?.get("token") as? String
                    if (token.isNullOrBlank()) onResult(false, "Authentication server returned an invalid response.")
                    else auth.signInWithCustomToken(token)
                        .addOnSuccessListener { onResult(true, "") }
                        .addOnFailureListener { onResult(false, it.localizedMessage ?: "Mobile account sign-in failed.") }
                }
                .addOnFailureListener { onResult(false, it.localizedMessage ?: "Mobile account registration failed.") }
        }
        .addOnFailureListener { onResult(false, it.localizedMessage ?: "OTP verification failed.") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(onAuthenticated: () -> Unit) {
    var isSignUp by remember { mutableStateOf(false) }
    var usePhone by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf("+91") }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var phoneVerificationId by remember { mutableStateOf<String?>(null) }
    var phoneOtp by remember { mutableStateOf("") }
    var phoneOtpSent by remember { mutableStateOf(false) }
    var phoneResendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var phoneResetMode by remember { mutableStateOf(false) }
    var resetOtpSent by remember { mutableStateOf(false) }
    var resetPhoneVerified by remember { mutableStateOf(false) }
    var resetVerificationId by remember { mutableStateOf<String?>(null) }
    var resetOtp by remember { mutableStateOf("") }
    var resetPassword by remember { mutableStateOf("") }
    var resetConfirmPassword by remember { mutableStateOf("") }
    var resetResendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep an unverified email account signed in while the user opens the
    // verification email. When the app resumes, refresh Firebase Auth and
    // automatically enter PPA Talk once Firebase confirms the email.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val auth = FirebaseAuth.getInstance()
                val pendingUser = auth.currentUser
                if (pendingUser?.email != null && !pendingUser.isEmailVerified) {
                    pendingUser.reload().addOnSuccessListener {
                        val verifiedUser = auth.currentUser
                        if (verifiedUser?.isEmailVerified == true) {
                            val db = FirebaseFirestore.getInstance()
                            val profileRef = db.collection("publicProfiles").document(verifiedUser.uid)
                            val profileNameFromAuth = verifiedUser.displayName?.trim().takeIf { !it.isNullOrBlank() }
                                ?: "PPA Talk user"
                            val timestamp = com.google.firebase.firestore.FieldValue.serverTimestamp()
                            profileRef.get().addOnSuccessListener { existingProfile ->
                                // Preserve the user's already-saved Firestore name; Auth fallback
                                // is used only if the public profile has no nonblank name.
                                val savedName = existingProfile.getString("displayName")?.trim()
                                    .takeIf { !it.isNullOrBlank() } ?: profileNameFromAuth
                                val batch = db.batch()
                                batch.set(db.collection("users").document(verifiedUser.uid), mapOf(
                                    "uid" to verifiedUser.uid,
                                    "email" to (verifiedUser.email ?: ""),
                                    "updatedAt" to timestamp
                                ), com.google.firebase.firestore.SetOptions.merge())
                                val profileUpdates = mutableMapOf<String, Any>(
                                    "uid" to verifiedUser.uid,
                                    "updatedAt" to timestamp
                                )
                                if (existingProfile.getString("displayName").isNullOrBlank()) {
                                    profileUpdates["displayName"] = savedName
                                }
                                batch.set(profileRef, profileUpdates, com.google.firebase.firestore.SetOptions.merge())
                                batch.commit().addOnSuccessListener { onAuthenticated() }
                                    .addOnFailureListener { exception ->
                                        message = exception.localizedMessage ?: "Email verified, but profile setup failed. Please sign in again."
                                    }
                            }.addOnFailureListener { exception ->
                                message = exception.localizedMessage ?: "Could not load profile after email verification."
                            }
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val countryCodes = listOf(
        "India (+91)" to "+91", "United States (+1)" to "+1", "United Kingdom (+44)" to "+44",
        "United Arab Emirates (+971)" to "+971", "Canada (+1)" to "+1", "Australia (+61)" to "+61",
        "Saudi Arabia (+966)" to "+966", "Pakistan (+92)" to "+92", "Bangladesh (+880)" to "+880",
        "Nepal (+977)" to "+977", "Sri Lanka (+94)" to "+94", "Singapore (+65)" to "+65",
        "Malaysia (+60)" to "+60", "Germany (+49)" to "+49", "France (+33)" to "+33",
        "South Africa (+27)" to "+27", "New Zealand (+64)" to "+64", "Japan (+81)" to "+81",
        "China (+86)" to "+86", "Qatar (+974)" to "+974", "Kuwait (+965)" to "+965",
        "Oman (+968)" to "+968"
    )
    val googleSignInClient = remember(context) {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .build()
        GoogleSignIn.getClient(context, options)
    }
    val googleSignInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                    .getResult(ApiException::class.java)
                val idToken = account.idToken
                if (idToken.isNullOrBlank()) {
                    busy = false
                    message = "Google sign-in token missing. Check Firebase OAuth setup."
                } else {
                    val credential = GoogleAuthProvider.getCredential(idToken, null)
                    FirebaseAuth.getInstance().signInWithCredential(credential)
                        .addOnSuccessListener { authResult ->
                            val firebaseUser = authResult.user
                            if (firebaseUser == null) {
                                busy = false
                                message = "Google login succeeded but user details were unavailable."
                            } else {
                                // Do not block successful Firebase Authentication on a profile
                                // Firestore write. MainSocialApp safely initializes profile data
                                // after entering the app; legacy profile documents may need migration.
                                busy = false
                                onAuthenticated()
                            }
                        }
                        .addOnFailureListener { exception ->
                            busy = false
                            message = exception.localizedMessage ?: "Google authentication failed."
                        }
                }
            } catch (exception: ApiException) {
                busy = false
                message = exception.localizedMessage ?: "Google sign-in was cancelled or failed."
            }
        } else {
            busy = false
            message = "Google sign-in cancelled."
        }
    }

    val authFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedPlaceholderColor = Color(0xFF65676B),
        unfocusedPlaceholderColor = Color(0xFF65676B),
        disabledTextColor = Color(0xFF65676B),
        cursorColor = RoyalBlue,
        focusedBorderColor = RoyalBlue,
        unfocusedBorderColor = Color(0xFFCED0D4),
        focusedLabelColor = RoyalBlue,
        unfocusedLabelColor = Color(0xFF65676B),
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface
    )

    Column(
        modifier = Modifier.fillMaxSize().background(Color.White).padding(horizontal = 18.dp, vertical = 12.dp)
            .imePadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("PPA ", style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold, color = Color(0xFF123B86))
            Text("CONNECT", style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold, color = Color(0xFFF06412))
        }
        Text("Create. Connect. Share.", color = Color(0xFF101828),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(142.dp)
                .background(brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                    listOf(Color(0xFFBDE7FF), Color.White, Color(0xFFFFE0B0))),
                    shape = RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Icons.Filled.People, Icons.Filled.VideoCall, Icons.Filled.Image, Icons.Filled.Chat).forEachIndexed { index, icon ->
                    Box(modifier = Modifier.size(48.dp).background(
                        if (index % 2 == 0) Color(0xFF0788E8) else Color(0xFFF06412), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(if (isSignUp) "Create Account" else "Sign In",
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color(0xFF101828))
        Text(if (isSignUp) "Join PPA CONNECT in a few steps." else "Welcome back! Sign in to continue.",
            style = MaterialTheme.typography.bodyLarge, color = Color(0xFF101828))
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !usePhone, onClick = { usePhone = false; message = "" },
                label = { Text("Email") }, modifier = Modifier.weight(1f))
            FilterChip(selected = usePhone, onClick = { usePhone = true; message = "" },
                label = { Text("Mobile") }, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))

        if (isSignUp) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Full name") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface), colors = authFieldColors
            )
            Spacer(Modifier.height(8.dp))
        }

        if (usePhone) {
            ExposedDropdownMenuBox(
                expanded = countryMenuExpanded,
                onExpandedChange = { countryMenuExpanded = !countryMenuExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = countryCodes.firstOrNull { it.second == countryCode }?.first ?: "Country code ($countryCode)",
                    onValueChange = {}, readOnly = true, label = { Text("Country code") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenuExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth(), singleLine = true, colors = authFieldColors
                )
                ExposedDropdownMenu(expanded = countryMenuExpanded,
                    onDismissRequest = { countryMenuExpanded = false }) {
                    countryCodes.forEach { (country, code) ->
                        DropdownMenuItem(text = { Text(country) },
                            onClick = { countryCode = code; countryMenuExpanded = false })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { phoneNumber = it.filter(Char::isDigit).take(14) },
                label = { Text("Mobile number") }, placeholder = { Text("Enter mobile number") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), colors = authFieldColors
            )
        } else {
            OutlinedTextField(
                value = email, onValueChange = { email = it.trim() },
                label = { Text("Email address") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = authFieldColors
            )
        }
        Spacer(Modifier.height(8.dp))
        if (usePhone && isSignUp && phoneOtpSent) {
            Spacer(Modifier.height(8.dp))
            Text("Enter the 6-digit SMS code sent to your mobile number", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = phoneOtp, onValueChange = { phoneOtp = it.filter(Char::isDigit).take(6) },
                label = { Text("SMS OTP") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = authFieldColors
            )
        }
        // For mobile signup, reveal password only after the OTP has been sent.
        // Mobile login and email signup/login continue to show password normally.
        if (!phoneResetMode && (!usePhone || !isSignUp || phoneOtpSent)) {
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Password") },
            placeholder = { Text(if (isSignUp) "At least 8 characters" else "Enter your password") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
            visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (passwordVisible) "Hide password" else "Show password"
                    )
                }
            },
            colors = authFieldColors
        )
        }
        if (phoneResetMode && resetOtpSent) {
            OutlinedTextField(
                value = resetOtp, onValueChange = { resetOtp = it.filter(Char::isDigit).take(6) },
                label = { Text("SMS OTP") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = authFieldColors
            )
            OutlinedTextField(
                value = resetPassword, onValueChange = { resetPassword = it },
                label = { Text("New password") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), colors = authFieldColors
            )
            OutlinedTextField(
                value = resetConfirmPassword, onValueChange = { resetConfirmPassword = it },
                label = { Text("Confirm new password") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), colors = authFieldColors
            )
        }
        Spacer(Modifier.height(14.dp))

        if (phoneResetMode) {
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    message = ""
                    val fullPhone = countryCode + phoneNumber.filter(Char::isDigit)
                    if (!fullPhone.matches(Regex("^\\+[1-9]\\d{7,14}$"))) {
                        message = "Enter a valid mobile number."
                        return@Button
                    }
                    if (!resetOtpSent) {
                        val activity = context as? Activity
                        if (activity == null) {
                            message = "Unable to start phone verification on this screen."
                            return@Button
                        }
                        busy = true
                        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                            override fun onVerificationCompleted(credential: com.google.firebase.auth.PhoneAuthCredential) {
                                resetVerificationId = null
                                busy = true
                                FirebaseAuth.getInstance().signInWithCredential(credential)
                                    .addOnSuccessListener {
                                        busy = false
                                        resetPhoneVerified = true
                                        resetOtpSent = true
                                        message = "Mobile verified. Enter a new password and tap Reset Password."
                                    }
                                    .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Phone verification failed." }
                            }
                            override fun onVerificationFailed(exception: com.google.firebase.FirebaseException) {
                                busy = false
                                message = exception.localizedMessage ?: "Could not send SMS OTP."
                            }
                            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                                resetVerificationId = id
                                resetResendToken = token
                                resetOtpSent = true
                                busy = false
                                message = "OTP sent. Verify your mobile number."
                            }
                        }
                        val builder = PhoneAuthOptions.newBuilder(FirebaseAuth.getInstance())
                            .setPhoneNumber(fullPhone).setTimeout(60L, TimeUnit.SECONDS)
                            .setActivity(activity).setCallbacks(callbacks)
                        resetResendToken?.let { builder.setForceResendingToken(it) }
                        PhoneAuthProvider.verifyPhoneNumber(builder.build())
                    } else {
                        if (!resetPhoneVerified && (resetOtp.length != 6 || resetVerificationId.isNullOrBlank())) {
                            message = "Enter the 6-digit SMS OTP."
                            return@Button
                        }
                        if (resetPassword.length < 8 || resetPassword.length > 128) {
                            message = "New password must be 8 to 128 characters long."
                            return@Button
                        }
                        if (resetPassword != resetConfirmPassword) {
                            message = "New passwords do not match."
                            return@Button
                        }
                        busy = true
                        val applyPasswordReset: () -> Unit = {
                            val verifiedPhone = FirebaseAuth.getInstance().currentUser?.phoneNumber
                            if (verifiedPhone != fullPhone) {
                                FirebaseAuth.getInstance().signOut()
                                busy = false
                                message = "Verified mobile number does not match."
                            } else {
                                val payload = hashMapOf("phoneNumber" to fullPhone, "newPassword" to resetPassword)
                                FirebaseFunctions.getInstance("asia-south1")
                                    .getHttpsCallable("resetPhonePassword").call(payload)
                                    .addOnSuccessListener {
                                        busy = false
                                        resetOtpSent = false
                                        resetPhoneVerified = false
                                        resetVerificationId = null
                                        resetOtp = ""
                                        password = resetPassword
                                        resetPassword = ""
                                        resetConfirmPassword = ""
                                        phoneResetMode = false
                                        message = "Password reset successful. You are now signed in."
                                        onAuthenticated()
                                    }
                                    .addOnFailureListener { exception ->
                                        FirebaseAuth.getInstance().signOut()
                                        busy = false
                                        message = exception.localizedMessage ?: "Password reset failed."
                                    }
                            }
                        }
                        if (resetPhoneVerified) {
                            applyPasswordReset()
                        } else {
                            val credential = PhoneAuthProvider.getCredential(resetVerificationId!!, resetOtp)
                            FirebaseAuth.getInstance().signInWithCredential(credential)
                                .addOnSuccessListener { applyPasswordReset() }
                                .addOnFailureListener { exception ->
                                    busy = false
                                    message = exception.localizedMessage ?: "OTP verification failed."
                                }
                        }
                    }
                }
            ) { Text(if (busy) "Please wait..." else if (resetOtpSent) "Reset Password" else "Send OTP") }
            TextButton(onClick = {
                phoneResetMode = false
                resetOtpSent = false
                resetPhoneVerified = false
                resetVerificationId = null
                resetOtp = ""
                resetPassword = ""
                resetConfirmPassword = ""
                message = ""
            }) { Text("Back to Phone Login") }
        } else {
        Button(
            onClick = {
                message = ""
                val auth = FirebaseAuth.getInstance()
                val requirePasswordNow = !usePhone || !isSignUp || phoneOtpSent
                if (requirePasswordNow && password.length < 8) {
                    message = "Password must be at least 8 characters."
                    return@Button
                }
                if (isSignUp && name.isBlank()) {
                    message = "Enter your full name."
                    return@Button
                }
                if (usePhone) {
                    val fullPhone = countryCode + phoneNumber.filter(Char::isDigit)
                    if (!fullPhone.matches(Regex("^\\+[1-9]\\d{7,14}$"))) {
                        message = "Enter a valid mobile number."
                        return@Button
                    }
                    if (isSignUp) {
                        if (phoneOtpSent) {
                            if (phoneOtp.length != 6 || phoneVerificationId.isNullOrBlank()) {
                                message = "Enter the 6-digit SMS OTP."
                                return@Button
                            }
                            busy = true
                            val credential = PhoneAuthProvider.getCredential(phoneVerificationId!!, phoneOtp)
                            finishPhoneSignup(auth, credential, fullPhone, password, name.trim()) { success, detail ->
                                busy = false
                                if (success) onAuthenticated() else message = detail
                            }
                        } else {
                            val activity = context as? Activity
                            if (activity == null) {
                                message = "Unable to start phone verification on this screen."
                                return@Button
                            }
                            busy = true
                            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                                override fun onVerificationCompleted(credential: com.google.firebase.auth.PhoneAuthCredential) {
                                    finishPhoneSignup(auth, credential, fullPhone, password, name.trim()) { success, detail ->
                                        busy = false
                                        if (success) onAuthenticated() else message = detail
                                    }
                                }
                                override fun onVerificationFailed(exception: com.google.firebase.FirebaseException) {
                                    busy = false
                                    message = exception.localizedMessage ?: "Could not send SMS OTP. Check Firebase Phone Auth setup."
                                }
                                override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                                    phoneVerificationId = id
                                    phoneResendToken = token
                                    phoneOtpSent = true
                                    busy = false
                                    message = "OTP sent. Please verify your mobile number."
                                }
                            }
                            val optionsBuilder = PhoneAuthOptions.newBuilder(auth)
                                .setPhoneNumber(fullPhone)
                                .setTimeout(60L, TimeUnit.SECONDS)
                                .setActivity(activity)
                                .setCallbacks(callbacks)
                            phoneResendToken?.let { optionsBuilder.setForceResendingToken(it) }
                            PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
                        }
                    } else {
                        busy = true
                        val payload = hashMapOf("phoneNumber" to fullPhone, "password" to password)
                        // Verify that the installed Debug/Release App Check provider can supply a token
                        // before calling the App Check-enforced phone-login function. Never display the token.
                        FirebaseAppCheck.getInstance().getAppCheckToken(false)
                            .addOnSuccessListener { appCheckToken ->
                                if (appCheckToken.token.isBlank()) {
                                    busy = false
                                    message = "LOGIN_STAGE: App Check returned an empty token. Check this build's App Check provider."
                                } else {
                                    FirebaseFunctions.getInstance("asia-south1").getHttpsCallable("loginWithPhonePassword").call(payload)
                                        .addOnSuccessListener { result ->
                                            val data = result.getData() as? Map<*, *>
                                            val token = data?.get("token") as? String
                                            if (token.isNullOrBlank()) {
                                                busy = false
                                                message = "LOGIN_STAGE: Cloud Function succeeded but returned no custom token."
                                            } else {
                                                message = "LOGIN_STAGE: Cloud Function succeeded; Firebase token sign-in is next."
                                                auth.signInWithCustomToken(token)
                                                    .addOnSuccessListener {
                                                        busy = false
                                                        message = ""
                                                        onAuthenticated()
                                                    }
                                                    .addOnFailureListener { exception ->
                                                        busy = false
                                                        message = "LOGIN_STAGE: Firebase custom-token sign-in failed: ${exception.javaClass.simpleName}: ${exception.localizedMessage ?: "No details"}"
                                                    }
                                            }
                                        }
                                        .addOnFailureListener { exception ->
                                            busy = false
                                            val code = (exception as? com.google.firebase.functions.FirebaseFunctionsException)?.code?.name
                                                ?: exception.javaClass.simpleName
                                            message = "LOGIN_STAGE: Cloud Function call failed ($code): ${exception.localizedMessage ?: "No details"}"
                                        }
                                }
                            }
                            .addOnFailureListener { exception ->
                                busy = false
                                message = "LOGIN_STAGE: App Check token unavailable: ${exception.javaClass.simpleName}: ${exception.localizedMessage ?: "No details"}"
                            }
                    }
                } else {
                    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
                        message = "Enter a valid email address."
                        return@Button
                    }
                    busy = true
                    if (isSignUp) {
                        auth.createUserWithEmailAndPassword(email.trim(), password)
                            .addOnSuccessListener { result ->
                                val firebaseUser = result.user
                                val profileName = name.trim()
                                firebaseUser?.updateProfile(
                                    com.google.firebase.auth.UserProfileChangeRequest.Builder()
                                        .setDisplayName(profileName).build()
                                )?.addOnCompleteListener {
                                    if (firebaseUser != null) {
                                        firebaseUser.sendEmailVerification()
                                            .addOnSuccessListener {
                                                busy = false
                                                message = "Verification email sent. Link par click karein; verify hone ke baad PPA Talk app mein wapas aate hi auto login ho jayega."
                                            }
                                            .addOnFailureListener { exception ->
                                                busy = false
                                                message = exception.localizedMessage ?: "Could not send verification email. Please try again."
                                            }
                                    } else {
                                        busy = false
                                        message = "Account created, but profile setup failed."
                                    }
                                }
                            }
                            .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Sign up failed." }
                    } else {
                        auth.signInWithEmailAndPassword(email.trim(), password)
                            .addOnSuccessListener { result ->
                                val signedInUser = result.user
                                if (signedInUser == null) {
                                    busy = false
                                    message = "Login succeeded but account details were unavailable."
                                } else if (!signedInUser.isEmailVerified) {
                                    signedInUser.sendEmailVerification()
                                        .addOnCompleteListener {
                                            auth.signOut()
                                            busy = false
                                            message = "Please verify your email first. A fresh verification link has been sent."
                                        }
                                } else {
                                    // Firebase Authentication has succeeded. Do not make
                                    // login depend on a profile Firestore batch; legacy profile
                                    // documents are initialized/migrated after entering the app.
                                    busy = false
                                    onAuthenticated()
                                }
                            }
                            .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Login failed." }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (busy) "Please wait..." else if (usePhone && isSignUp && !phoneOtpSent) "Send OTP" else if (usePhone && isSignUp && phoneOtpSent) "Verify OTP & Sign Up" else if (isSignUp) "Sign Up" else "Sign In")
        }
        }

        OutlinedButton(
            onClick = {
                message = ""
                busy = true
                googleSignInLauncher.launch(googleSignInClient.signInIntent)
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Please wait..." else "Continue with Google") }

        TextButton(onClick = { isSignUp = !isSignUp; message = "" }) {
            Text(if (isSignUp) "Already have an account? Sign In" else "Don’t have an account? Create Account")
        }
        if (!isSignUp && usePhone && !phoneResetMode) {
            TextButton(enabled = !busy, onClick = {
                phoneResetMode = true
                resetOtpSent = false
                resetVerificationId = null
                resetOtp = ""
                resetPassword = ""
                resetConfirmPassword = ""
                message = "Enter your registered mobile number to reset your password."
            }) { Text("Forgot Password?") }
        }
        if (!isSignUp && !usePhone && !phoneResetMode) {
            TextButton(
                enabled = !busy,
                onClick = {
                    message = ""
                    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
                        message = "Enter your email address first."
                    } else {
                        busy = true
                        authSendPasswordReset(email.trim()) { success, detail ->
                            busy = false
                            message = detail
                        }
                    }
                }
            ) { Text("Forgot password?") }
        }
        if (message.isNotBlank()) Text(message, color = if (message.startsWith("Password reset link sent")) RoyalBlue else MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Text("Public community • Be respectful and stay safe",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(26.dp))
        Spacer(Modifier.height(8.dp))
    }
}

private fun authSendPasswordReset(email: String, onResult: (Boolean, String) -> Unit) {
    FirebaseAuth.getInstance().sendPasswordResetEmail(email)
        .addOnSuccessListener { onResult(true, "Password reset link sent to your email. Check your inbox and spam folder.") }
        .addOnFailureListener { exception -> onResult(false, exception.localizedMessage ?: "Could not send password reset email.") }
}

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainSocialApp(uid: String, email: String, displayName: String, isDarkMode: Boolean, onThemeModeChange: (Boolean) -> Unit, onSignOut: () -> Unit, onSwitchAccount: (String) -> Unit = {}, onAddAccount: () -> Unit = {}, notificationIntent: Intent? = null, onNotificationIntentConsumed: () -> Unit = {}) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var canonicalProfileName by remember(uid) { mutableStateOf(displayName) }
    DisposableEffect(uid) {
        val nameRegistration = FirebaseFirestore.getInstance().collection("publicProfiles").document(uid)
            .addSnapshotListener { snapshot, _ ->
                snapshot?.getString("displayName")?.takeIf { it.isNotBlank() }?.let {
                    canonicalProfileName = it
                }
            }
        onDispose { nameRegistration.remove() }
    }
    val effectiveDisplayName = canonicalProfileName.ifBlank { displayName }
    DisposableEffect(uid, lifecycleOwner) {
        val db = FirebaseFirestore.getInstance()
        val publicProfileRef = db.collection("publicProfiles").document(uid)
        // Existing accounts created before profile visibility was added may have no
        // visibility field. Default those legacy profiles to public exactly once.
        val directoryRef = db.collection("profileDirectory").document(uid)
        val presenceRef = db.collection("profilePresence").document(uid)
        publicProfileRef.get().addOnSuccessListener { profile ->
            if (!profile.exists()) {
                publicProfileRef.set(mapOf(
                    "uid" to uid, "displayName" to effectiveDisplayName.ifBlank { "PPA Talk user" },
                    "profileVisibility" to "public",
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                ), com.google.firebase.firestore.SetOptions.merge())
                directoryRef.set(mapOf("uid" to uid, "displayName" to effectiveDisplayName.ifBlank { "PPA Talk user" },
                    "profileVisibility" to "public",
                    "isOnline" to com.google.firebase.firestore.FieldValue.delete(),
                    "lastSeen" to com.google.firebase.firestore.FieldValue.delete(),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()),
                    com.google.firebase.firestore.SetOptions.merge())
            } else {
                if (!profile.contains("profileVisibility")) {
                    publicProfileRef.set(mapOf("profileVisibility" to "public",
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()),
                        com.google.firebase.firestore.SetOptions.merge())
                }
                // Remove legacy presence fields from the broadly readable profile documents.
                publicProfileRef.set(mapOf(
                    "isOnline" to com.google.firebase.firestore.FieldValue.delete(),
                    "lastSeen" to com.google.firebase.firestore.FieldValue.delete()
                ), com.google.firebase.firestore.SetOptions.merge())
                val isPublicProfile = (profile.getString("profileVisibility") ?: "public") == "public"
                directoryRef.set(mapOf(
                    "uid" to uid,
                    "displayName" to (profile.getString("displayName") ?: effectiveDisplayName.ifBlank { "PPA Talk user" }),
                    "username" to profile.getString("username").orEmpty(),
                    // A small display derivative is intentionally visible beside every user's name,
                    // even on private profiles. Store only its Storage object path, never a bearer URL.
                    "photoUrl" to (firebaseStorageObjectPath(profile.getString("photoUrl").orEmpty())
                        ?.takeIf { it.startsWith("profile_photos/$uid/") && !it.substringAfterLast('/').startsWith("original_") }
                        ?: com.google.firebase.firestore.FieldValue.delete()),
                    "coverPhotoUrl" to if (isPublicProfile) profile.getString("coverPhotoUrl").orEmpty()
                        else com.google.firebase.firestore.FieldValue.delete(),
                    "profileVisibility" to (profile.getString("profileVisibility") ?: "public"),
                    "isOnline" to com.google.firebase.firestore.FieldValue.delete(),
                    "lastSeen" to com.google.firebase.firestore.FieldValue.delete(),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                ), com.google.firebase.firestore.SetOptions.merge())
            }
        }
        fun setPresence(online: Boolean) {
            val presence = mapOf(
                "uid" to uid,
                "isOnline" to online,
                "lastSeen" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )
            presenceRef.set(presence, com.google.firebase.firestore.SetOptions.merge())
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> setPresence(true)
                Lifecycle.Event.ON_STOP -> setPresence(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) setPresence(true)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            setPresence(false)
        }
    }
    var selected by remember { mutableStateOf("Home") }
    var reelUploadStatus by remember { mutableStateOf("") }
    var reelUploadProgress by remember { mutableIntStateOf(0) }
    var activeChatUid by remember { mutableStateOf<String?>(null) }
    var isLiveRoomActive by remember { mutableStateOf(false) }
    var isLiveFullscreen by remember { mutableStateOf(false) }
    var activeChatName by remember { mutableStateOf("") }
    var pendingGroupNotificationId by remember { mutableStateOf<String?>(null) }
    var viewedProfileUid by remember { mutableStateOf(uid) }
    var returnToProfileAfterChat by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showAppMenuDrawer by remember { mutableStateOf(false) }
    val backStack = remember { mutableStateListOf<String>() }

    // Route notification taps after authentication and Compose state are ready.
    // This handles both a cold launch and onNewIntent when the app is already alive.
    androidx.compose.runtime.LaunchedEffect(notificationIntent, uid) {
        val tappedIntent = notificationIntent ?: return@LaunchedEffect
        val chatSenderUid = tappedIntent.getStringExtra("ppa_chat_sender_uid").orEmpty()
        val callerUid = tappedIntent.getStringExtra("ppa_caller_uid").orEmpty()
        val callId = tappedIntent.getStringExtra("ppa_call_id").orEmpty()
        val requestId = tappedIntent.getStringExtra("ppa_friend_request_id").orEmpty()
        val groupId = tappedIntent.getStringExtra("ppa_group_id").orEmpty()
        val notificationType = tappedIntent.getStringExtra("ppa_notification_type").orEmpty()
        val groupInvitationId = tappedIntent.getStringExtra("ppa_group_invitation_id").orEmpty()
        when {
            groupId.isNotBlank() -> {
                pendingGroupNotificationId = groupId
                selected = "Groups"
                activeChatUid = null
                backStack.clear()
            }
            groupInvitationId.isNotBlank() || notificationType == "group_invitation" -> {
                // The invitee is not a group member yet, so open the Groups
                // inbox rather than attempting to enter the protected group chat.
                pendingGroupNotificationId = null
                selected = "Groups"
                activeChatUid = null
                backStack.clear()
            }
            chatSenderUid.isNotBlank() -> {
                activeChatUid = chatSenderUid
                selected = "Messenger"
                backStack.clear()
                FirebaseFirestore.getInstance().collection("publicProfiles").document(chatSenderUid).get()
                    .addOnSuccessListener { profile ->
                        activeChatName = profile.getString("displayName") ?: "PPA Talk user"
                    }
            }
            callerUid.isNotBlank() && callId.isNotBlank() -> {
                activeChatUid = callerUid
                selected = "Messenger"
                backStack.clear()
                FirebaseFirestore.getInstance().collection("publicProfiles").document(callerUid).get()
                    .addOnSuccessListener { profile ->
                        activeChatName = profile.getString("displayName") ?: "PPA Talk user"
                    }
            }
            requestId.isNotBlank() || tappedIntent.getStringExtra("ppa_notification_type") == "friend_request" -> {
                selected = "Friends"
                activeChatUid = null
                backStack.clear()
            }
        }
        onNotificationIntentConsumed()
    }

    fun navigateTo(destination: String) {
        if (destination == "Menu") {
            showAppMenuDrawer = true
            return
        }
        if (selected != destination) {
            backStack.add(selected)
            selected = destination
        }
        activeChatUid = null
    }

    fun handleBack() {
        if (activeChatUid != null && selected == "Profile" && backStack.isNotEmpty()) {
            selected = backStack.removeAt(backStack.lastIndex)
        } else if (activeChatUid != null) {
            activeChatUid = null
        } else if (backStack.isNotEmpty()) {
            selected = backStack.removeAt(backStack.lastIndex)
        } else if (selected != "Home") {
            selected = "Home"
        }
    }

    BackHandler(enabled = showAppMenuDrawer) { showAppMenuDrawer = false }

    BackHandler(enabled = activeChatUid != null || selected != "Home" || backStack.isNotEmpty()) {
        handleBack()
    }

    DisposableEffect(uid) {
        val db = FirebaseFirestore.getInstance()
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            db.collection("users").document(uid)
                .collection("fcmTokens").document(token)
                .set(mapOf("token" to token, "platform" to "android",
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
        }

        // Keep an app-wide listener so an incoming call can open its chat even
        // when the receiver was on another tab when the push notification arrived.
        val incomingRegistration = db.collection("callSessions")
            .whereEqualTo("calleeUid", uid)
            .whereEqualTo("status", "ringing")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val incoming = snapshot?.documents?.firstOrNull()
                    ?: return@addSnapshotListener
                val callerUid = incoming.getString("callerUid") ?: return@addSnapshotListener
                activeChatUid = callerUid
                db.collection("publicProfiles").document(callerUid).get()
                    .addOnSuccessListener { profile ->
                        activeChatName = profile.getString("displayName") ?: "PPA Talk user"
                    }
            }
        onDispose { incomingRegistration.remove() }
    }

    Scaffold(
        modifier = Modifier.pointerInput(selected, activeChatUid, isLiveRoomActive) {
            // Keep the LiveKit room stable: horizontal swipes must not switch app tabs
            // while a creator is broadcasting or a viewer is watching a live stream.
            if (activeChatUid == null && !isLiveRoomActive) {
                val mainTabs = listOf("Home", "Friends", "Reels", "Live", "Marketplace", "Notifications", "Menu")
                var horizontalDrag = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        horizontalDrag += dragAmount
                    },
                    onDragEnd = {
                        val currentIndex = mainTabs.indexOf(selected)
                        if (currentIndex >= 0 && kotlin.math.abs(horizontalDrag) > 80f) {
                            val nextIndex = if (horizontalDrag < 0f) {
                                (currentIndex + 1).coerceAtMost(mainTabs.lastIndex)
                            } else {
                                (currentIndex - 1).coerceAtLeast(0)
                            }
                            if (nextIndex != currentIndex) navigateTo(mainTabs[nextIndex])
                        }
                        horizontalDrag = 0f
                    },
                    onDragCancel = { horizontalDrag = 0f }
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (!isLiveFullscreen && activeChatUid == null && selected !in setOf("Create", "CreatePhoto", "CreateVideo", "CreateReel")) {
                Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                if (selected != "Reels") TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = RoyalBlue,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("PPA ", color = Color(0xFF123B86), fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.headlineSmall, fontStyle = FontStyle.Italic)
                                Text("CONNECT", color = Color(0xFFF06412), fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.headlineSmall, fontStyle = FontStyle.Italic)
                            }
                            Text("Create. Connect. Share.", color = Color.Black,
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    },
                    actions = {
                        IconButton(onClick = { navigateTo("Search") }) {
                            Icon(Icons.Default.Search, contentDescription = "Search",
                                modifier = Modifier.size(27.dp))
                        }
                        IconButton(onClick = { navigateTo("Messenger") }) {
                            Surface(shape = CircleShape, color = RoyalBlue, modifier = Modifier.size(36.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Forum, contentDescription = "Messenger",
                                        tint = Color.White, modifier = Modifier.size(21.dp))
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(text = { Text("Settings") },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = { menuExpanded = false; navigateTo("Settings") })
                                DropdownMenuItem(text = { Text("Log out") },
                                    leadingIcon = { Icon(Icons.Default.Logout, contentDescription = null) },
                                    onClick = { menuExpanded = false; onSignOut() })
                            }
                        }
                    }
                )
                if (selected != "Reels") HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "Home" to Icons.Default.Home,
                        "Friends" to Icons.Default.PeopleAlt,
                        "Reels" to Icons.Default.PlayCircle,
                        "Live" to Icons.Default.Sensors,
                        "Marketplace" to Icons.Default.Storefront,
                        "Notifications" to Icons.Default.Notifications,
                        "Menu" to Icons.Default.Menu
                    ).forEach { (label, icon) ->
                        IconButton(onClick = { if (label == "Menu") showAppMenuDrawer = true else navigateTo(label) }, modifier = Modifier.weight(1f)) {
                            Icon(icon, contentDescription = label,
                                tint = if (selected == label) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(25.dp))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                }
            }
        },
    ) { padding ->
        if (activeChatUid != null && selected != "Profile") {
            ChatScreen(
                currentUid = uid,
                friendUid = activeChatUid!!,
                friendName = activeChatName,
                modifier = Modifier.padding(padding),
                onBack = {
                    activeChatUid = null
                    if (returnToProfileAfterChat) {
                        selected = "Profile"
                        returnToProfileAfterChat = false
                    }
                },
                onOpenProfile = {
                    viewedProfileUid = activeChatUid!!
                    backStack.add(selected)
                    selected = "Profile"
                }
            )
        } else when (selected) {
            "Home" -> HomeFeed(
                uid,
                Modifier.padding(padding),
                onCreatePost = { navigateTo("Create") },
                onCreatePhoto = { navigateTo("CreatePhoto") },
                onCreateVideo = { navigateTo("CreateReel") },
                onSearch = { navigateTo("Search") },
                onOpenFriends = { navigateTo("Friends") },
                onOpenProfile = { viewedProfileUid = uid; navigateTo("Profile") },
                onOpenUserProfile = { profileUid -> viewedProfileUid = profileUid; navigateTo("Profile") },
                displayName = displayName,
                reelUploadStatus = reelUploadStatus,
                reelUploadProgress = reelUploadProgress,
                onDismissReelUploadStatus = {
                    reelUploadStatus = ""
                    reelUploadProgress = 0
                }
            )
            "Saved" -> SavedReelsLibraryScreen(uid = uid, modifier = Modifier.padding(padding), onBack = { handleBack() })
            "Memories" -> UserMemoriesScreen(uid = uid, modifier = Modifier.padding(padding), onBack = { handleBack() })
            "StoryArchive" -> StoryArchiveScreen(uid = uid, modifier = Modifier.padding(padding), onBack = { handleBack() })
            "StoryHighlights" -> StoryHighlightsScreen(uid = uid, modifier = Modifier.padding(padding), onBack = { handleBack() })
            "CreatorDashboard" -> CreatorDashboardScreen(uid) { handleBack() }
            "Explore" -> ExploreScreen(uid = uid, modifier = Modifier.padding(padding), onBack = { handleBack() }, onOpenProfile = { profileUid -> viewedProfileUid = profileUid; navigateTo("Profile") })
            "ProfileSettings" -> ProfileSettingsScreen(uid = uid, modifier = Modifier.padding(padding), onBack = { handleBack() })
            "Profile" -> if (viewedProfileUid == uid) {
                ProfileScreen(uid = uid, email = email, initialName = effectiveDisplayName, modifier = Modifier.padding(padding), onOpenProfileSettings = { navigateTo("ProfileSettings") }, onOpenHighlights = { navigateTo("StoryHighlights") }, onOpenFriends = { navigateTo("Friends") })
            } else {
                PublicProfileScreen(viewedProfileUid, currentUid = uid, currentName = effectiveDisplayName, onOpenChat = { friendUid, friendName ->
                    returnToProfileAfterChat = true
                    activeChatUid = friendUid
                    activeChatName = friendName
                    selected = "Messenger"
                }, modifier = Modifier.padding(padding))
            }
            "Menu" -> Column(Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Menu", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = RoyalBlue)
                listOf("Profile", "Settings", "Search", "Explore", "Groups", "Business Pages", "Polls", "Story Archive", "Story Highlights", "Creator Dashboard").forEach { item ->
                    OutlinedButton(onClick = { navigateTo(when (item) { "Story Archive" -> "StoryArchive"; "Story Highlights" -> "StoryHighlights"; "Creator Dashboard" -> "CreatorDashboard"; "Business Pages" -> "BusinessPages"; else -> item }) }, modifier = Modifier.fillMaxWidth()) { Text(item) }
                }
                OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Log out") }
            }
            "Live" -> LiveArenaScreen(
                uid = uid,
                modifier = if (isLiveFullscreen) Modifier.fillMaxSize() else Modifier.padding(padding),
                onLiveRoomActive = { isLiveRoomActive = it },
                onFullscreenChanged = { isLiveFullscreen = it },
                onCoinCheckout = { order -> (context as? MainActivity)?.startLiveArenaCoinCheckout(order) }
            )
            "Marketplace" -> MarketplaceScreen(
                uid = uid,
                modifier = Modifier.padding(padding),
                onOpenChat = { sellerUid, sellerName ->
                    activeChatUid = sellerUid
                    activeChatName = sellerName
                    selected = "Messenger"
                }
            )
            "Search" -> FriendsScreen(uid, effectiveDisplayName, { friendUid, friendName ->
                activeChatUid = friendUid
                activeChatName = friendName
            }, Modifier.padding(padding), onOpenProfile = { profileUid ->
                viewedProfileUid = profileUid
                navigateTo("Profile")
            }, onBack = { handleBack() }, screenTitle = "Search Friends")
            "Messenger" -> MessengerScreen(uid, onOpenChat = { friendUid, friendName -> activeChatUid = friendUid; activeChatName = friendName }, modifier = Modifier.padding(padding))
            "BusinessPages" -> BusinessPagesScreen(uid = uid, modifier = Modifier.padding(padding))
            "Groups" -> GroupsScreen(
                uid = uid,
                modifier = Modifier.padding(padding),
                initialGroupId = pendingGroupNotificationId,
                onInitialGroupOpened = { pendingGroupNotificationId = null }
            )
            "Polls" -> PollsScreen(uid, Modifier.padding(padding))
            "Create" -> CreatePostScreen(uid, effectiveDisplayName, email, Modifier.padding(padding),
                onPublished = { backStack.clear(); selected = "Home" },
                onClose = { backStack.clear(); selected = "Home" })
            "CreatePhoto" -> CreatePostScreen(uid, effectiveDisplayName, email, Modifier.padding(padding), initialPicker = "image",
                onPublished = { backStack.clear(); selected = "Home" },
                onClose = { backStack.clear(); selected = "Home" })
            "CreateVideo" -> CreatePostScreen(uid, effectiveDisplayName, email, Modifier.padding(padding), initialPicker = "video",
                onPublished = { backStack.clear(); selected = "Home" },
                onClose = { backStack.clear(); selected = "Home" })
            "CreateReel" -> CreatePostScreen(
                uid, displayName, email, Modifier.padding(padding), initialPicker = "media",
                onPublished = {
                    reelUploadStatus = ""
                    reelUploadProgress = 0
                    backStack.clear()
                    selected = "Home"
                },
                onClose = {
                    reelUploadStatus = ""
                    reelUploadProgress = 0
                    backStack.clear()
                    selected = "Home"
                },
                onReelUploadProgress = { status, percent ->
                    reelUploadStatus = status
                    reelUploadProgress = percent.coerceIn(0, 100)
                    if (status.startsWith("Uploading") || status.startsWith("Saving")) {
                        backStack.clear()
                        selected = "Home"
                    }
                }
            )
            "Settings" -> SettingsScreen(isDarkMode, onThemeModeChange, Modifier.padding(padding))
            "Friends" -> FriendsScreen(uid, effectiveDisplayName, { friendUid, friendName ->
                activeChatUid = friendUid
                activeChatName = friendName
            }, Modifier.padding(padding), onOpenProfile = { profileUid ->
                viewedProfileUid = profileUid
                navigateTo("Profile")
            }, onBack = { handleBack() })
            "Reels" -> ReelsScreen(uid, Modifier.padding(padding), onOpenUserProfile = { profileUid ->
                viewedProfileUid = profileUid
                navigateTo("Profile")
            }, onCloseViewer = { handleBack() },
                onCreateReel = { navigateTo("CreateReel") },
                onSearch = { navigateTo("Search") },
                onOpenFriends = { navigateTo("Friends") },
                openStoryArchiveAction = { navigateTo("StoryArchive") },
                openStoryHighlightsAction = { navigateTo("StoryHighlights") },
                onOpenSettings = { navigateTo("Settings") },
                onSignOut = onSignOut,
                onSwitchAccount = onSwitchAccount,
                onAddAccount = onAddAccount)
            "Notifications" -> NotificationsScreen(uid, Modifier.padding(padding), onOpenFriends = { navigateTo("Friends") })
            else -> SimplePage("Notifications", "Your activity will appear here", Modifier.padding(padding))
        }
        if (showAppMenuDrawer) {
            PpaConnectMenuDrawer(
                currentUid = uid,
                onDismiss = { showAppMenuDrawer = false },
                onProfileHeaderClick = { showAppMenuDrawer = false; viewedProfileUid = uid; navigateTo("Profile") },
                onOpenProfile = { showAppMenuDrawer = false; viewedProfileUid = uid; navigateTo("Profile") },
                onOpenSettings = { showAppMenuDrawer = false; navigateTo("Settings") },
                onSearch = { showAppMenuDrawer = false; navigateTo("Search") },
                onSignOut = { showAppMenuDrawer = false; onSignOut() },
                onCreateReel = { showAppMenuDrawer = false; navigateTo("CreateReel") },
                onOpenFriends = { showAppMenuDrawer = false; navigateTo("Friends") },
                onCreatorDashboard = { showAppMenuDrawer = false; navigateTo("CreatorDashboard") },
                onAiAssistant = { showAppMenuDrawer = false; navigateTo("Reels") },
                onSaved = { showAppMenuDrawer = false; navigateTo("Saved") },
                onMemories = { showAppMenuDrawer = false; navigateTo("Memories") },
                onStoryArchive = { showAppMenuDrawer = false; navigateTo("StoryArchive") },
                onStoryHighlights = { showAppMenuDrawer = false; navigateTo("StoryHighlights") }
            )
        }
    }
}

@Composable
private fun PpaConnectMenuDrawer(
    currentUid: String,
    onDismiss: () -> Unit,
    onProfileHeaderClick: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onSearch: () -> Unit,
    onSignOut: () -> Unit,
    onCreateReel: () -> Unit,
    onOpenFriends: () -> Unit,
    onCreatorDashboard: () -> Unit,
    onAiAssistant: () -> Unit,
    onSaved: () -> Unit,
    onMemories: () -> Unit,
    onStoryArchive: () -> Unit,
    onStoryHighlights: () -> Unit
) {
    var showMore by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showSettingsPrivacy by remember { mutableStateOf(false) }
    var professionalDashboardEnabled by remember { mutableStateOf(false) }
    var professionalDashboardBusy by remember { mutableStateOf(false) }
    DisposableEffect(currentUid) {
        val ref = FirebaseFirestore.getInstance().collection("profileDirectory").document(currentUid)
        val registration = ref.addSnapshotListener { snapshot, _ ->
            professionalDashboardEnabled = snapshot?.getBoolean("professionalDashboardEnabled") == true
        }
        onDispose { registration.remove() }
    }
    val textColor = Color(0xFF1C1E21)
    val iconColor = Color(0xFF3B3F45)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable { onDismiss() })
            Column(
                Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(0.86f).widthIn(max = 360.dp)
                    .background(Color(0xFFFAFAFA)).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(Modifier.fillMaxWidth().clickable { onProfileHeaderClick() }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    UserProfileAvatar(currentUid, 44.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(FirebaseAuth.getInstance().currentUser?.displayName?.takeIf { it.isNotBlank() }
                            ?: "PPA CONNECT user", color = textColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("View your profile", color = Color(0xFF65676B), fontSize = 13.sp)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF65676B))
                }
                Text("Your shortcuts", color = textColor, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Create Reel" to Icons.Default.VideoCall, "Your profile" to Icons.Default.Person).forEach { item ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEEF0F3)).clickable {
                                if (item.first == "Create Reel") onCreateReel() else onOpenProfile()
                            }.padding(vertical = 18.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(item.second, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(28.dp))
                            Text(item.first, color = Color(0xFF65676B), fontSize = 12.sp,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                HorizontalDivider(color = Color(0xFFE4E6EB), modifier = Modifier.padding(vertical = 8.dp))
                Row(Modifier.fillMaxWidth().clickable(enabled = !professionalDashboardBusy) {
                    professionalDashboardBusy = true
                    val next = !professionalDashboardEnabled
                    run {
                        val db = FirebaseFirestore.getInstance()
                        val values = mapOf("uid" to currentUid, "professionalDashboardEnabled" to next,
                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                        db.batch().set(db.collection("publicProfiles").document(currentUid), values, com.google.firebase.firestore.SetOptions.merge())
                            .set(db.collection("profileDirectory").document(currentUid), values, com.google.firebase.firestore.SetOptions.merge())
                            .commit().addOnSuccessListener { professionalDashboardEnabled = next; professionalDashboardBusy = false }
                            .addOnFailureListener { professionalDashboardBusy = false }
                    }
                }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = iconColor, modifier = Modifier.size(23.dp))
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text("Professional dashboard", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (professionalDashboardEnabled) "On · Followers and following" else "Off · Friends profile",
                            color = Color(0xFF65676B), fontSize = 12.sp)
                    }
                    Switch(checked = professionalDashboardEnabled, onCheckedChange = { enabled ->
                        if (!professionalDashboardBusy) {
                            professionalDashboardBusy = true
                            run {
                                val db = FirebaseFirestore.getInstance()
                                val values = mapOf("uid" to currentUid, "professionalDashboardEnabled" to enabled,
                                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                                db.batch().set(db.collection("publicProfiles").document(currentUid), values, com.google.firebase.firestore.SetOptions.merge())
                                    .set(db.collection("profileDirectory").document(currentUid), values, com.google.firebase.firestore.SetOptions.merge())
                                    .commit().addOnSuccessListener { professionalDashboardEnabled = enabled; professionalDashboardBusy = false }
                                    .addOnFailureListener { professionalDashboardBusy = false }
                            }
                        }
                    }, enabled = !professionalDashboardBusy)
                }
                HorizontalDivider(color = Color(0xFFE4E6EB), modifier = Modifier.padding(vertical = 5.dp))
                val mainItems = buildList {
                    add(Triple("Friends", Icons.Default.People, onOpenFriends))
                    if (professionalDashboardEnabled) add(Triple("Creator Dashboard", Icons.Default.BarChart, onCreatorDashboard))
                    add(Triple("AI Assistant", Icons.Default.AutoAwesome, onAiAssistant))
                    add(Triple("Saved", Icons.Default.BookmarkBorder, onSaved))
                    add(Triple("Memories", Icons.Default.History, onMemories))
                    add(Triple("Story Archive", Icons.Default.Archive, onStoryArchive))
                    add(Triple("Story Highlights", Icons.Default.Collections, onStoryHighlights))
                }
                mainItems.forEach { (label, icon, action) ->
                    Row(Modifier.fillMaxWidth().clickable { action() }.padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(23.dp))
                        Text(label, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 14.dp))
                    }
                }
                if (showMore) {
                    listOf("Your profile" to onOpenProfile, "Search" to onSearch, "Create Reel" to onCreateReel)
                        .forEach { (label, action) ->
                            Row(Modifier.fillMaxWidth().clickable { action() }.padding(start = 38.dp, top = 11.dp, bottom = 11.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(label, color = textColor, fontSize = 14.sp)
                            }
                        }
                }
                TextButton(onClick = { showMore = !showMore }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showMore) "See less" else "See more", color = textColor, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = Color(0xFFE4E6EB), modifier = Modifier.padding(vertical = 8.dp))
                Row(Modifier.fillMaxWidth().clickable { showHelp = !showHelp }.padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.HelpOutline, contentDescription = null, tint = iconColor, modifier = Modifier.size(23.dp))
                    Text("Help and support", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 14.dp))
                    Spacer(Modifier.weight(1f))
                    Icon(if (showHelp) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null, tint = Color(0xFF65676B))
                }
                if (showHelp) {
                    listOf("Help center", "Report a problem").forEach { label ->
                        Text(label, color = textColor, fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().padding(start = 38.dp, top = 11.dp, bottom = 11.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { showSettingsPrivacy = !showSettingsPrivacy }
                    .padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = iconColor, modifier = Modifier.size(23.dp))
                    Text("Settings and privacy", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 14.dp))
                    Spacer(Modifier.weight(1f))
                    Icon(if (showSettingsPrivacy) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null, tint = Color(0xFF65676B))
                }
                if (showSettingsPrivacy) {
                    listOf(
                        "Profile" to Icons.Default.Person,
                        "Settings" to Icons.Default.Settings,
                        "Search" to Icons.Default.Search,
                        "Log out" to Icons.Default.Logout
                    ).forEach { (label, icon) ->
                        Row(Modifier.fillMaxWidth().clickable {
                            when (label) {
                                "Profile" -> onOpenProfile()
                                "Settings" -> onOpenSettings()
                                "Search" -> onSearch()
                                "Log out" -> onSignOut()
                            }
                        }.padding(start = 38.dp, top = 13.dp, bottom = 13.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(21.dp))
                            Text(label, color = textColor, fontSize = 14.sp,
                                modifier = Modifier.padding(start = 14.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun addProfessionalFollowerIfNeeded(
    db: FirebaseFirestore, professionalUid: String, followerUid: String, followerName: String,
    onComplete: () -> Unit
) {
    db.collection("profileDirectory").document(professionalUid).get()
        .addOnSuccessListener { profile ->
            if (profile.getBoolean("professionalDashboardEnabled") == true) {
                db.collection("followers").document(professionalUid).collection("list")
                    .document(followerUid).set(mapOf("uid" to followerUid, "displayName" to followerName,
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                    .addOnCompleteListener { onComplete() }
            } else onComplete()
        }.addOnFailureListener { onComplete() }
}

private fun sendFriendRequestSafely(
    db: FirebaseFirestore, fromUid: String, toUid: String, fromName: String, toName: String,
    onResult: (Boolean, String) -> Unit
) {
    val requestRef = db.collection("friendRequests").document(fromUid + "_" + toUid)
    requestRef.get().addOnSuccessListener { existing ->
        when (existing.getString("status")) {
            "pending" -> onResult(false, "Friend request already sent.")
            "accepted" -> onResult(false, "You are already friends.")
            "rejected" -> requestRef.update("status", "pending")
                 .addOnSuccessListener { addProfessionalFollowerIfNeeded(db, toUid, fromUid, fromName) { onResult(true, "Friend request sent again.") } }
                .addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not resend request.") }
            else -> requestRef.set(hashMapOf(
                "fromUid" to fromUid, "toUid" to toUid, "fromName" to fromName, "toName" to toName,
                "status" to "pending",
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )).addOnSuccessListener { addProfessionalFollowerIfNeeded(db, toUid, fromUid, fromName) { onResult(true, "Friend request sent.") } }
                .addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not send request.") }
        }
    }.addOnFailureListener {
        // A missing deterministic request document may be unreadable under
        // participant-only rules. Try the permitted create operation directly.
        requestRef.set(hashMapOf(
            "fromUid" to fromUid, "toUid" to toUid, "fromName" to fromName, "toName" to toName,
            "status" to "pending",
            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )).addOnSuccessListener { addProfessionalFollowerIfNeeded(db, toUid, fromUid, fromName) { onResult(true, "Friend request sent.") } }
            .addOnFailureListener { createError ->
                onResult(false, createError.localizedMessage ?: "Could not send friend request. Check Firestore rules.")
            }
    }
}

private fun cancelFriendRequestSafely(
    db: FirebaseFirestore, currentUid: String, friendUid: String,
    onResult: (Boolean, String) -> Unit
) {
    db.collection("friendRequests").document(currentUid + "_" + friendUid).delete()
        .addOnSuccessListener { onResult(true, "Friend request cancelled.") }
        .addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not cancel friend request.") }
}

private fun unfriendSafely(
    db: FirebaseFirestore, currentUid: String, friendUid: String,
    onResult: (Boolean, String) -> Unit
) {
    val forwardRequest = db.collection("friendRequests").document(currentUid + "_" + friendUid)
    val reverseRequest = db.collection("friendRequests").document(friendUid + "_" + currentUid)

    // The original request can have been sent by either friend. Read both
    // directions first, then revoke whichever accepted request actually exists.
    forwardRequest.get().addOnSuccessListener { forward ->
        reverseRequest.get().addOnSuccessListener { reverse ->
            val batch = db.batch()
            batch.delete(db.collection("friends").document(currentUid).collection("list").document(friendUid))
            batch.delete(db.collection("friends").document(friendUid).collection("list").document(currentUid))
            if (forward.exists() && forward.getString("status") == "accepted") {
                batch.update(forwardRequest, "status", "rejected")
            }
            if (reverse.exists() && reverse.getString("status") == "accepted") {
                batch.update(reverseRequest, "status", "rejected")
            }
            batch.commit()
                .addOnSuccessListener { onResult(true, "Friend removed. You can send a new friend request.") }
                .addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not remove friend. Check Firestore rules.") }
        }.addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not check friend request.") }
    }.addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not check friend request.") }
}

private fun acceptFriendRequestSafely(
    db: FirebaseFirestore, currentUid: String, friendUid: String, currentName: String, friendName: String,
    onResult: (Boolean, String) -> Unit
) {
    val requestRef = db.collection("friendRequests").document(friendUid + "_" + currentUid)
    // Use profileDirectory (signed-in readable) instead of publicProfiles:
    // the sender's profile may be private until this request is accepted.
    db.collection("profileDirectory").document(currentUid).get().addOnSuccessListener { mine ->
        db.collection("profileDirectory").document(friendUid).get().addOnSuccessListener { theirs ->
            val batch = db.batch()
            batch.update(requestRef, "status", "accepted")
            batch.set(db.collection("friends").document(currentUid).collection("list").document(friendUid),
                mapOf("uid" to friendUid, "displayName" to (theirs.getString("displayName") ?: friendName),
                    "photoUrl" to (theirs.getString("photoUrl") ?: "")))
            batch.set(db.collection("friends").document(friendUid).collection("list").document(currentUid),
                mapOf("uid" to currentUid, "displayName" to (mine.getString("displayName") ?: currentName),
                    "photoUrl" to (mine.getString("photoUrl") ?: "")))
            batch.commit().addOnSuccessListener {
                db.collection("publicProfiles").document(friendUid).get().addOnSuccessListener { senderProfile ->
                    db.collection("publicProfiles").document(currentUid).get().addOnSuccessListener { receiverProfile ->
                        val followBatch = db.batch()
                        if (senderProfile.getBoolean("professionalDashboardEnabled") == true) {
                            followBatch.set(db.collection("following").document(friendUid).collection("list").document(currentUid),
                                mapOf("uid" to currentUid, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                        }
                        if (receiverProfile.getBoolean("professionalDashboardEnabled") == true) {
                            followBatch.set(db.collection("following").document(currentUid).collection("list").document(friendUid),
                                mapOf("uid" to friendUid, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                        }
                        followBatch.commit().addOnCompleteListener {
                            onResult(true, "Friend request accepted. You are now friends.")
                        }
                    }.addOnFailureListener { onResult(true, "Friend request accepted. You are now friends.") }
                }.addOnFailureListener { onResult(true, "Friend request accepted. You are now friends.") }
            }.addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not accept request or update friend lists.") }
        }.addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not load friend's directory entry.") }
    }.addOnFailureListener { onResult(false, it.localizedMessage ?: "Could not load your directory entry.") }
}

private fun formatFeedPostTime(createdAt: Date, nowMillis: Long = System.currentTimeMillis()): String {
    val elapsedMillis = (nowMillis - createdAt.time).coerceAtLeast(0L)
    val minute = 60_000L
    val hour = 60L * minute
    val day = 24L * hour
    return when {
        elapsedMillis < minute -> "Just now"
        elapsedMillis < hour -> "${elapsedMillis / minute}m"
        elapsedMillis < day -> "${elapsedMillis / hour}h"
        else -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(createdAt)
    }
}

data class FeedPost(val id: String, val uid: String, val authorName: String, val text: String, val createdAt: Date?, val mediaUrl: String = "", val mediaType: String = "", val postType: String = "post", val storagePath: String = "", val textBackgroundStyle: String = "", val textFontFamily: String = "Sans", val textFontColor: String = "AUTO", val textShadowColor: String = "00000000", val textBold: Boolean = false, val textItalic: Boolean = false, val textSizeStyle: String = "Normal", val statusType: String = "", val statusEmoji: String = "", val statusLabel: String = "", val statusDetail: String = "", val location: String = "", val thumbnailUrl: String = "", val mediaPaths: List<String> = emptyList())

private fun ppaTextBackgroundBrush(style: String): Brush? = when (style) {
    "sunset" -> Brush.linearGradient(listOf(Color(0xFF6A00F4), Color(0xFFE100FF), Color(0xFFFF6A00)))
    "aurora" -> Brush.linearGradient(listOf(Color(0xFF00C9A7), Color(0xFF247BA0), Color(0xFF6A00F4)))
    "ocean" -> Brush.linearGradient(listOf(Color(0xFF005BEA), Color(0xFF00C6FB), Color(0xFF00D4A6)))
    "candy" -> Brush.linearGradient(listOf(Color(0xFFFF4D8D), Color(0xFFB721FF), Color(0xFF21D4FD)))
    "sunrise" -> Brush.linearGradient(listOf(Color(0xFFFF512F), Color(0xFFF09819), Color(0xFFFFD452)))
    "galaxy" -> Brush.linearGradient(listOf(Color(0xFF090979), Color(0xFF4B1B9B), Color(0xFFB5179E)))
    "floral" -> Brush.linearGradient(listOf(Color(0xFFFF9A9E), Color(0xFFFAD0C4), Color(0xFFFBC2EB)))
    "midnight" -> Brush.linearGradient(listOf(Color(0xFF141E30), Color(0xFF243B55), Color(0xFF4568DC)))
    "emerald" -> Brush.linearGradient(listOf(Color(0xFF134E5E), Color(0xFF2E8B72), Color(0xFF71B280)))
    "rose" -> Brush.linearGradient(listOf(Color(0xFF8E2DE2), Color(0xFFE94057), Color(0xFFFFA6C1)))
    "sapphire" -> Brush.linearGradient(listOf(Color(0xFF0F2027), Color(0xFF203A73), Color(0xFF2C77B8)))
    "fire" -> Brush.linearGradient(listOf(Color(0xFF8A0000), Color(0xFFFF512F), Color(0xFFF09819)))
    "lavender" -> Brush.linearGradient(listOf(Color(0xFF654EA3), Color(0xFF9B8AC4), Color(0xFFEAAFC8)))
    "graphite" -> Brush.linearGradient(listOf(Color(0xFF232526), Color(0xFF414345), Color(0xFF606C88)))
    "birthday" -> Brush.linearGradient(listOf(Color(0xFFF7B6CF), Color(0xFFFFE1D6), Color(0xFFE9C7F5)))
    "candlelight" -> Brush.linearGradient(listOf(Color(0xFF17131D), Color(0xFF50352D), Color(0xFFB87842)))
    "petals" -> Brush.linearGradient(listOf(Color(0xFFE7F0EC), Color(0xFFD4E2DC), Color(0xFFF2D7E4)))
    "sunset-pier" -> Brush.linearGradient(listOf(Color(0xFF542D58), Color(0xFFEF806F), Color(0xFFFFC69C)))
    "pastel-pop" -> Brush.linearGradient(listOf(Color(0xFFFFB6D9), Color(0xFFB9E8FF), Color(0xFFFFE6A8)))
    "silk-rose" -> Brush.linearGradient(listOf(Color(0xFF7F294B), Color(0xFFD77B9B), Color(0xFFFFD1D8)))
    "night-sky" -> Brush.linearGradient(listOf(Color(0xFF07152E), Color(0xFF152E55), Color(0xFF5A548C)))
    "cloud-nine" -> Brush.linearGradient(listOf(Color(0xFFB8D9EA), Color(0xFFE7EAF2), Color(0xFFFFDCE8)))
    "confetti" -> Brush.linearGradient(listOf(Color(0xFFFFC04D), Color(0xFFFFA64D), Color(0xFFFFD98A)))
    "heart-bokeh" -> Brush.linearGradient(listOf(Color(0xFFFFA6B8), Color(0xFFFFD1D8), Color(0xFFFF789A)))
    "watercolor" -> Brush.linearGradient(listOf(Color(0xFFB6DDEB), Color(0xFFE7C7DF), Color(0xFFFFE0B5)))
    "ice-crystal" -> Brush.linearGradient(listOf(Color(0xFFE0F7FA), Color(0xFF80DEEA), Color(0xFFB39DDB)))
    "violet-sky" -> Brush.linearGradient(listOf(Color(0xFF654EA3), Color(0xFFDA98B8), Color(0xFF5B86E5)))
    "golden-hour" -> Brush.linearGradient(listOf(Color(0xFFF6D365), Color(0xFFFDA085), Color(0xFFFFC371)))
    "deep-sea" -> Brush.linearGradient(listOf(Color(0xFF000428), Color(0xFF004E92), Color(0xFF00B4D8)))
    "soft-blush" -> Brush.linearGradient(listOf(Color(0xFFFBC2EB), Color(0xFFA6C1EE), Color(0xFFFAD0C4)))
    "neon-pop" -> Brush.linearGradient(listOf(Color(0xFFFC00FF), Color(0xFF00DBDE), Color(0xFFFFD200)))
    "forest" -> Brush.linearGradient(listOf(Color(0xFF134E5E), Color(0xFF71B280), Color(0xFF0B3D2E)))
    "smoke" -> Brush.linearGradient(listOf(Color(0xFF232526), Color(0xFF8E9EAB), Color(0xFFEEF2F3)))
    "dream" -> Brush.linearGradient(listOf(Color(0xFFA1C4FD), Color(0xFFC2E9FB), Color(0xFFFBC2EB)))
    else -> null
}

@Composable
private fun PpaStyleTileBackground(style: String, modifier: Modifier = Modifier) {
    if (style.startsWith("gradient-")) {
        val palettes = listOf(
            listOf(Color(0xFFFF6A88), Color(0xFFFFA07A), Color(0xFFFFD1C1)),
            listOf(Color(0xFF7F00FF), Color(0xFFE100FF), Color(0xFFFF6A00)),
            listOf(Color(0xFF00C9A7), Color(0xFF3A7BD5), Color(0xFF6A11CB)),
            listOf(Color(0xFF00C6FF), Color(0xFF0072FF), Color(0xFF00E5C3)),
            listOf(Color(0xFFFF00CC), Color(0xFF7B2FF7), Color(0xFF00C6FF)),
            listOf(Color(0xFFFF512F), Color(0xFFF09819), Color(0xFFFFD86F)),
            listOf(Color(0xFF240046), Color(0xFF7B2CBF), Color(0xFFE056FD)),
            listOf(Color(0xFFFFD3A5), Color(0xFFFD6585), Color(0xFFFFC3A0)),
            listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364)),
            listOf(Color(0xFF11998E), Color(0xFF38EF7D), Color(0xFFB7F8DB)),
            listOf(Color(0xFFFF416C), Color(0xFFFF4B2B), Color(0xFFFFC371)),
            listOf(Color(0xFF1D2671), Color(0xFFC33764), Color(0xFFFF7EB3)),
            listOf(Color(0xFFFF9A9E), Color(0xFFFAD0C4), Color(0xFFFBC2EB)),
            listOf(Color(0xFF89F7FE), Color(0xFF66A6FF), Color(0xFFB8C0FF)),
            listOf(Color(0xFFFC466B), Color(0xFF3F5EFB), Color(0xFF00D2FF)),
            listOf(Color(0xFFFDC830), Color(0xFFF37335), Color(0xFFFF5F6D)),
            listOf(Color(0xFF00B09B), Color(0xFF96C93D), Color(0xFFE0F7A9)),
            listOf(Color(0xFF654EA3), Color(0xFFEAafC8), Color(0xFFFFDDE1)),
            listOf(Color(0xFF232526), Color(0xFF414345), Color(0xFF8E9EAB)),
            listOf(Color(0xFFEE9CA7), Color(0xFFFFDDE1), Color(0xFFB8C6DB))
        )
        val index = (style.removePrefix("gradient-").toIntOrNull() ?: 1).minus(1).coerceIn(palettes.indices)
        Canvas(modifier) { drawRect(brush = Brush.linearGradient(palettes[index], start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(size.width, size.height))) }
        return
    }
    val image = ImageBitmap.imageResource(R.drawable.ppa_style_backgrounds)
    val index = when (style) {
        "birthday-photo" -> 0; "candle-photo" -> 1; "petals-photo" -> 2; "flower-mist" -> 3; "sunset-pier-photo" -> 4
        "pastel-shapes" -> 5; "silk-blue" -> 6; "watercolor-paper" -> 7; "silk-rose-photo" -> 8; "night-dunes" -> 9
        "floral-marble" -> 10; "clouds" -> 11; "wave-coral" -> 12; "lime-wave" -> 13; "golden-leaf" -> 14
        "lavender-flower" -> 15; "mint-texture" -> 16; "confetti-photo" -> 17; "bokeh-photo" -> 18; "pastel-rainbow" -> 19
        else -> 5
    }
    Canvas(modifier) {
        val cellWidth = image.width / 5
        val cellHeight = image.height / 4
        drawImage(image, srcOffset = androidx.compose.ui.unit.IntOffset((index % 5) * cellWidth, (index / 5) * cellHeight),
            srcSize = androidx.compose.ui.unit.IntSize(cellWidth, cellHeight),
            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
    }
}

data class FeedComment(val id: String, val uid: String, val authorName: String, val text: String, val parentId: String, val createdAt: Date?)

private fun observeVisibleContentOwners(
    db: FirebaseFirestore,
    currentUid: String,
    onOwnersChanged: (Map<String, String>) -> Unit
): List<com.google.firebase.firestore.ListenerRegistration> {
    var friendUids: Set<String> = emptySet()
    var publicUids: Set<String> = emptySet()
    fun publish() {
        val access = mutableMapOf<String, String>()
        publicUids.forEach { access[it] = "public" }
        friendUids.forEach { access[it] = "friend" }
        access[currentUid] = "owner"
        onOwnersChanged(access)
    }
    val friendsRegistration = db.collection("friends").document(currentUid)
        .collection("list").addSnapshotListener { snapshot, _ ->
            friendUids = snapshot?.documents.orEmpty().map { it.id }.toSet()
            publish()
        }
    val publicRegistration = db.collection("profileDirectory")
        .whereEqualTo("profileVisibility", "public")
        .addSnapshotListener { snapshot, _ ->
            publicUids = snapshot?.documents.orEmpty().map { it.id }.toSet()
            publish()
        }
    publish()
    return listOf(friendsRegistration, publicRegistration)
}
@Composable
fun ReelsScreen(
    currentUid: String,
    modifier: Modifier = Modifier,
    onOpenUserProfile: (String) -> Unit = {},
    onCloseViewer: () -> Unit = {},
    onCreateReel: () -> Unit = {},
    onSearch: () -> Unit = {},
    onOpenFriends: () -> Unit = {},
    openStoryArchiveAction: () -> Unit = {},
    openStoryHighlightsAction: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onAddAccount: () -> Unit = {}
) {
    val context = LocalContext.current
    var reels by remember { mutableStateOf<List<FeedPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var selectedReelIndex by remember { mutableIntStateOf(-1) }
    var hiddenReelIds by remember { mutableStateOf(setOf<String>()) }
    var viewerInterestWeights by remember(currentUid) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var watchedCreatorWeights by remember(currentUid) { mutableStateOf<Map<String, Int>>(emptyMap()) }

    LaunchedEffect(currentUid) {
        FirebaseFirestore.getInstance().collection("users").document(currentUid)
            .collection("reelInteractions").get()
            .addOnSuccessListener { snapshot ->
                val tagWeights = mutableMapOf<String, Int>()
                val creatorWeights = mutableMapOf<String, Int>()
                snapshot.documents.forEach { doc ->
                    val weight = (doc.getLong("weight") ?: 1L).toInt().coerceIn(1, 5)
                    (doc.get("tags") as? List<*>)?.filterIsInstance<String>()?.forEach { tag ->
                        tagWeights[tag] = (tagWeights[tag] ?: 0) + weight
                    }
                    doc.getString("creatorUid")?.takeIf { it.isNotBlank() }?.let { creator ->
                        creatorWeights[creator] = (creatorWeights[creator] ?: 0) + weight
                    }
                }
                viewerInterestWeights = tagWeights
                watchedCreatorWeights = creatorWeights
            }
    }

    DisposableEffect(currentUid) {
        val db = FirebaseFirestore.getInstance()
        val ownerRegistrations = mutableMapOf<String, com.google.firebase.firestore.ListenerRegistration>()
        val ownerAccessModes = mutableMapOf<String, String>()
        val audienceRegistrations = observeVisibleContentOwners(db, currentUid) { ownerAccess ->
            (ownerRegistrations.keys - ownerAccess.keys).forEach { ownerUid ->
                ownerRegistrations.remove(ownerUid)?.remove()
                ownerAccessModes.remove(ownerUid)
                reels = reels.filterNot { it.uid == ownerUid }
            }
            ownerAccess.forEach { (ownerUid, accessMode) ->
                if (ownerAccessModes[ownerUid] != null && ownerAccessModes[ownerUid] != accessMode) {
                    ownerRegistrations.remove(ownerUid)?.remove()
                    reels = reels.filterNot { it.uid == ownerUid }
                }
                if (ownerUid !in ownerRegistrations) {
                    ownerAccessModes[ownerUid] = accessMode;
                    val ownerQuery = db.collection("posts").whereEqualTo("uid", ownerUid)
                    val scopedQuery = when (accessMode) {
                        "owner" -> ownerQuery
                        "friend" -> ownerQuery.whereIn("audience", listOf("public", "friends"))
                        else -> ownerQuery.whereEqualTo("audience", "public")
                    }
                    ownerRegistrations[ownerUid] = scopedQuery.addSnapshotListener { snapshot, exception ->
                            if (exception != null) {
                                error = exception.localizedMessage ?: "Reels load nahi ho paayi."
                            } else if (snapshot != null) {
                                val updated = snapshot.documents.mapNotNull { doc ->
                                    val mediaType = doc.getString("mediaType").orEmpty()
                                    val postType = doc.getString("postType").orEmpty()
                                    if (mediaType != "video" && postType != "reel") return@mapNotNull null
                                    FeedPost(doc.id, doc.getString("uid").orEmpty(),
                                        doc.getString("authorName") ?: "PPA Talk user",
                                        doc.getString("text").orEmpty(), doc.getTimestamp("createdAt")?.toDate(),
                                        doc.getString("mediaUrl").orEmpty(), mediaType, postType, doc.getString("storagePath").orEmpty(), doc.getString("textBackgroundStyle").orEmpty(),
                                        doc.getString("textFontFamily") ?: "Sans", doc.getString("textFontColor") ?: "AUTO",
                                        doc.getString("textShadowColor") ?: "00000000", doc.getBoolean("textBold") ?: false,
                                        doc.getBoolean("textItalic") ?: false, doc.getString("textSizeStyle") ?: "Normal",
                                        doc.getString("statusType").orEmpty(), doc.getString("statusEmoji").orEmpty(),
                                        doc.getString("statusLabel").orEmpty(), doc.getString("statusDetail").orEmpty(), doc.getString("location").orEmpty())
                                }
                                reels = (reels.filterNot { it.uid == ownerUid } + updated)
                                    .sortedByDescending { it.createdAt?.time ?: 0L }
                                loading = false
                                error = ""
                            }
                        }
                }
            }
            loading = ownerRegistrations.isEmpty()
        }
        onDispose {
            audienceRegistrations.forEach { it.remove() }
            ownerRegistrations.values.forEach { it.remove() }
        }
    }

    fun recommendationTags(post: FeedPost): Set<String> =
        Regex("#[\\p{L}\\p{N}_]+|[\\p{L}\\p{N}]{3,}")
            .findAll(post.text.lowercase())
            .map { it.value.removePrefix("#") }
            .filter { it !in setOf("the", "and", "for", "with", "this", "that", "hai", "aur", "you", "your", "are", "from") }
            .toSet()

    val visibleReels = reels.filterNot { it.id in hiddenReelIds }
        .sortedWith(compareByDescending<FeedPost> { post ->
            val tagScore = recommendationTags(post).sumOf { viewerInterestWeights[it] ?: 0 }
            val creatorScore = (watchedCreatorWeights[post.uid] ?: 0) * 3
            tagScore + creatorScore
        }.thenByDescending { it.createdAt?.time ?: 0L })
    Box(modifier.fillMaxSize().background(Color.Black)) {
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
            error.isNotBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(error, color = Color.White, modifier = Modifier.padding(16.dp))
            }
            visibleReels.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Abhi koi Reel nahi hai. Create Post mein Video / Reel select karke share karein.",
                    color = Color.White, modifier = Modifier.padding(24.dp))
            }
            else -> ReelFullscreenViewer(visibleReels, 0, currentUid,
                onClose = onCloseViewer,
                onOpenUserProfile = onOpenUserProfile,
                onHideReel = { id -> hiddenReelIds = hiddenReelIds + id },
                onCreateReel = onCreateReel,
                onSearch = onSearch,
                onOpenFriends = onOpenFriends,
                onOpenSettings = onOpenSettings,
                onSignOut = onSignOut,
                onSwitchAccount = onSwitchAccount,
                onAddAccount = onAddAccount)
        }
    }

}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
private fun ReelPreviewPlayer(mediaUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var previewError by remember(mediaUrl) { mutableStateOf("") }
    val player = remember { androidx.media3.exoplayer.ExoPlayer.Builder(context).build() }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                previewError = error.localizedMessage ?: error.errorCodeName
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(mediaUrl, player) {
        previewError = ""
        player.stop()
        player.clearMediaItems()
        when {
            mediaUrl.startsWith("MEDIA_ERROR:") -> previewError = mediaUrl.removePrefix("MEDIA_ERROR:")
            mediaUrl.isBlank() -> Unit
            mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://") -> {
                player.setMediaItem(androidx.media3.common.MediaItem.fromUri(mediaUrl))
                player.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
                player.prepare()
                player.playWhenReady = true
            }
            else -> previewError = "Invalid media URL"
        }
    }
    Box(modifier.background(Color.Black)) {
        AndroidView(factory = { viewContext ->
            androidx.media3.ui.PlayerView(viewContext).apply {
                this.player = player
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
        if (previewError.isNotBlank()) Text("Reel playback error: $previewError", color = Color.White,
            modifier = Modifier.align(Alignment.Center).padding(12.dp))
    }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun ReelFullscreenViewer(
    reels: List<FeedPost>, initialIndex: Int, currentUid: String,
    onClose: () -> Unit, onOpenUserProfile: (String) -> Unit, onHideReel: (String) -> Unit,
    onCreateReel: () -> Unit, onSearch: () -> Unit, onOpenFriends: () -> Unit,
    onOpenSettings: () -> Unit = {}, onSignOut: () -> Unit = {},
    onSwitchAccount: (String) -> Unit = {}, onAddAccount: () -> Unit = {},
    openStoryArchiveAction: () -> Unit = {}, openStoryHighlightsAction: () -> Unit = {}
) {
    var index by remember { mutableIntStateOf(initialIndex.coerceIn(0, reels.lastIndex)) }
    var showComments by remember { mutableStateOf(false) }
    var showReelsMenu by remember { mutableStateOf(false) }
    var showReelsSearch by remember { mutableStateOf(false) }
    var reelsSearchQuery by remember { mutableStateOf("") }
    var showReelsDrawer by remember { mutableStateOf(false) }
    var showAccountSwitcher by remember { mutableStateOf(false) }
    var rememberedAccounts by remember(currentUid) { mutableStateOf<List<RememberedAccount>>(emptyList()) }
    var showReelsLibrary by remember { mutableStateOf(false) }
    var libraryTab by remember { mutableStateOf("Saved reels") }
    var savedLibraryReels by remember { mutableStateOf<List<FeedPost>>(emptyList()) }
    var liked by remember(reels.getOrNull(index)?.id) { mutableStateOf(false) }
    var selectedReaction by remember(reels.getOrNull(index)?.id) { mutableStateOf("") }
    var showReactionPicker by remember(reels.getOrNull(index)?.id) { mutableStateOf(false) }
    var likeCount by remember(reels.getOrNull(index)?.id) { mutableIntStateOf(0) }
    var commentCount by remember(reels.getOrNull(index)?.id) { mutableIntStateOf(0) }
    var saved by remember(reels.getOrNull(index)?.id) { mutableStateOf(false) }
    var dragAmount by remember { mutableFloatStateOf(0f) }
    var reelMuted by remember(reels.getOrNull(index)?.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val db = remember { FirebaseFirestore.getInstance() }
    LaunchedEffect(showAccountSwitcher, currentUid) {
        if (showAccountSwitcher) {
            val prefs = context.getSharedPreferences(REMEMBERED_ACCOUNTS_PREFS, android.content.Context.MODE_PRIVATE)
            val ids = prefs.getStringSet(REMEMBERED_ACCOUNTS_KEY, emptySet()).orEmpty().toList().filter { it != currentUid }
            val loaded = mutableListOf<RememberedAccount>()
            ids.forEach { id ->
                val accountApp = getAccountFirebaseApp(context, id)
                val accountUser = FirebaseAuth.getInstance(accountApp).currentUser
                db.collection("publicProfiles").document(id).get()
                    .addOnSuccessListener { profile ->
                        loaded += RememberedAccount(id,
                            profile.getString("displayName")?.takeIf { it.isNotBlank() }
                                ?: prefs.getString("account_${id}_name", accountUser?.displayName.orEmpty())
                                    ?.takeIf { it.isNotBlank() }
                                ?: accountUser?.email?.substringBefore("@") ?: "PPA CONNECT user",
                            prefs.getString("account_${id}_email", accountUser?.email.orEmpty()).orEmpty(),
                            profile.getString("photoUrl")?.takeIf { it.isNotBlank() }
                                ?: prefs.getString("account_${id}_photo", accountUser?.photoUrl?.toString().orEmpty()).orEmpty())
                        rememberedAccounts = loaded.toList()
                    }
                    .addOnFailureListener {
                        loaded += RememberedAccount(id, accountUser?.displayName ?: "PPA CONNECT user",
                            accountUser?.email.orEmpty(), accountUser?.photoUrl?.toString().orEmpty())
                        rememberedAccounts = loaded.toList()
                    }
            }
        }
    }
    val reel = reels.getOrNull(index) ?: return
    val secureMediaUrl = rememberSecureMediaUrl("reel", reel.id, reel.storagePath, reel.mediaUrl)

    LaunchedEffect(reel.id, currentUid) {
        kotlinx.coroutines.delay(3000)
        val tags = Regex("#[\\p{L}\\p{N}_]+|[\\p{L}\\p{N}]{3,}")
            .findAll(reel.text.lowercase())
            .map { it.value.removePrefix("#") }
            .filter { it !in setOf("the", "and", "for", "with", "this", "that", "hai", "aur", "you", "your", "are", "from") }
            .distinct().take(12).toList()
        db.collection("users").document(currentUid).collection("reelInteractions")
            .document(reel.id).set(mapOf(
                "reelId" to reel.id, "creatorUid" to reel.uid, "tags" to tags,
                "weight" to 1,
                "watchedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            ), com.google.firebase.firestore.SetOptions.merge())
    }

    DisposableEffect(showReelsLibrary, currentUid) {
        val savedRegistration = if (showReelsLibrary) {
            db.collection("users").document(currentUid).collection("savedPosts")
                .addSnapshotListener { snapshot, _ ->
                    val ids = snapshot?.documents.orEmpty().map { it.id }
                    if (ids.isEmpty()) {
                        savedLibraryReels = emptyList()
                    } else {
                        savedLibraryReels = savedLibraryReels.filter { it.id in ids }
                    ids.forEach { savedId ->
                            db.collection("posts").document(savedId).get().addOnSuccessListener { doc ->
                                if (doc.exists() && (doc.getString("mediaType") == "video" || doc.getString("postType") == "reel")) {
                                    val item = FeedPost(doc.id, doc.getString("uid").orEmpty(),
                                        doc.getString("authorName") ?: "PPA CONNECT user",
                                        doc.getString("text").orEmpty(), doc.getTimestamp("createdAt")?.toDate(),
                                        doc.getString("mediaUrl").orEmpty(), doc.getString("mediaType").orEmpty(),
                                        doc.getString("postType").orEmpty(), doc.getString("storagePath").orEmpty(),
                                        thumbnailUrl = doc.getString("thumbnailUrl").orEmpty())
                                    savedLibraryReels = (savedLibraryReels.filterNot { it.id == item.id } + item)
                                        .sortedByDescending { it.createdAt?.time ?: 0L }
                                }
                            }
                        }
                    }
                }
        } else null
        onDispose { savedRegistration?.remove() }
    }

    DisposableEffect(reel.id, currentUid) {
        val likeListener = db.collection("posts").document(reel.id).collection("likes")
            .addSnapshotListener { snap, _ ->
                likeCount = snap?.size() ?: 0
                val myReaction = snap?.documents?.firstOrNull { it.id == currentUid }?.getString("reaction").orEmpty()
                selectedReaction = myReaction
                liked = myReaction.isNotBlank()
            }
        val commentListener = db.collection("posts").document(reel.id).collection("comments")
            .addSnapshotListener { snap, _ -> commentCount = snap?.size() ?: 0 }
        val savedListener = db.collection("users").document(currentUid).collection("savedPosts")
            .document(reel.id).addSnapshotListener { snap, _ -> saved = snap?.exists() == true }
        onDispose { likeListener.remove(); commentListener.remove(); savedListener.remove() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(index, reels.size) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, amount -> dragAmount += amount },
                    onDragEnd = {
                        if (dragAmount < -55f && index < reels.lastIndex) index++
                        else if (dragAmount > 55f && index > 0) index--
                        dragAmount = 0f
                    },
                    onDragCancel = { dragAmount = 0f }
                )
            }) {
            var playerError by remember(reel.id) { mutableStateOf("") }
            var playerLoading by remember(reel.id) { mutableStateOf(true) }
            val reelPlayer = remember(reel.id) {
                androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
                    repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
                    volume = 1f
                    setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
                        .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                        .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(), true)
                }
            }
            DisposableEffect(reelPlayer, lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                            // Stop reel audio/video as soon as the app leaves the foreground.
                            reelPlayer.playWhenReady = false
                            reelPlayer.pause()
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            if (reelPlayer.currentMediaItem != null &&
                                reelPlayer.playbackState != androidx.media3.common.Player.STATE_ENDED) {
                                reelPlayer.playWhenReady = true
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            DisposableEffect(reelPlayer) {
                val listener = object : androidx.media3.common.Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        playerLoading = false
                        playerError = "Playback failed: " + (error.localizedMessage ?: error.errorCodeName)
                        android.util.Log.e("PpaReelPlayer", "Reel playback error id=${reel.id} code=${error.errorCodeName}", error)
                    }
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == androidx.media3.common.Player.STATE_READY) {
                            playerLoading = false
                            playerError = ""
                        } else if (state == androidx.media3.common.Player.STATE_BUFFERING) {
                            playerLoading = true
                        }
                    }
                }
                reelPlayer.addListener(listener)
                onDispose { reelPlayer.removeListener(listener); reelPlayer.release() }
            }
            LaunchedEffect(reelPlayer, secureMediaUrl) {
                playerError = ""
                playerLoading = true
                reelPlayer.stop()
                reelPlayer.clearMediaItems()
                when {
                    secureMediaUrl.startsWith("MEDIA_ERROR:") -> {
                        playerLoading = false
                        playerError = secureMediaUrl.removePrefix("MEDIA_ERROR:")
                    }
                    secureMediaUrl.isBlank() -> {
                        playerLoading = true
                    }
                    secureMediaUrl.startsWith("http://") || secureMediaUrl.startsWith("https://") -> {
                        try {
                            reelPlayer.setMediaItem(androidx.media3.common.MediaItem.fromUri(secureMediaUrl))
                            reelPlayer.prepare()
                            reelPlayer.playWhenReady = true
                        } catch (e: Exception) {
                            playerLoading = false
                            playerError = "Could not load video: ${e.localizedMessage ?: e.javaClass.simpleName}"
                            android.util.Log.e("PpaReelPlayer", "Media setup failed id=${reel.id}", e)
                        }
                    }
                    else -> {
                        playerLoading = false
                        playerError = "Invalid video URL."
                    }
                }
            }
            AndroidView(factory = { viewContext ->
                androidx.media3.ui.PlayerView(viewContext).apply {
                    player = reelPlayer
                    useController = false
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            }, update = { view -> view.player = reelPlayer },
                modifier = Modifier.fillMaxSize())
            if (playerLoading && playerError.isBlank()) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
            if (playerError.isNotBlank()) {
                Box(Modifier.align(Alignment.Center).fillMaxWidth(0.85f)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(12.dp)).padding(16.dp)) {
                    Text("Video unavailable\\n$playerError", color = Color.White)
                }
            }
            Row(
                modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()
                    .background(Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showReelsSearch) {
                    OutlinedTextField(
                        value = reelsSearchQuery,
                        onValueChange = { reelsSearchQuery = it },
                        modifier = Modifier.weight(1f).height(54.dp),
                        singleLine = true,
                        placeholder = { Text("Search Reels...", color = Color.White.copy(alpha = 0.72f)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White) },
                        trailingIcon = {
                            IconButton(onClick = { reelsSearchQuery = ""; showReelsSearch = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close search", tint = Color.White)
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.65f),
                            cursorColor = Color.White,
                            focusedContainerColor = Color.Black.copy(alpha = 0.45f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.45f)
                        )
                    )
                } else {
                    IconButton(onClick = { showReelsDrawer = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.Menu, contentDescription = "Open Reels menu", tint = Color.White)
                    }
                    Text("Reels", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = onCreateReel, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Create reel", tint = Color.White)
                    }
                    IconButton(onClick = { showReelsSearch = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.Search, contentDescription = "Open Reels search", tint = Color.White)
                    }
                    Box {
                        IconButton(onClick = { showReelsMenu = true }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Default.MoreHoriz, contentDescription = "More Reels options", tint = Color.White)
                        }
                        DropdownMenu(expanded = showReelsMenu, onDismissRequest = { showReelsMenu = false }) {
                        DropdownMenuItem(text = { Text("Your library") }, onClick = {
                            showReelsMenu = false; showReelsLibrary = true
                        })
                        DropdownMenuItem(text = { Text("Create reel") }, onClick = {
                            showReelsMenu = false; onCreateReel()
                        })
                        DropdownMenuItem(
                            text = { Text(if (saved) "Remove from saved" else "Save reel") },
                            leadingIcon = { Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, contentDescription = null) },
                            onClick = {
                                showReelsMenu = false
                                val ref = db.collection("users").document(currentUid)
                                    .collection("savedPosts").document(reel.id)
                                if (saved) ref.delete() else ref.set(mapOf(
                                    "postId" to reel.id, "ownerUid" to reel.uid,
                                    "savedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                ))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Not interested") },
                            leadingIcon = { Icon(Icons.Default.VisibilityOff, contentDescription = null) },
                            onClick = { showReelsMenu = false; onHideReel(reel.id) }
                        )
                        DropdownMenuItem(
                            text = { Text("Close Reels") },
                            leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                            onClick = { showReelsMenu = false; onClose() }
                        )
                    }
                }
                }
            }
            // Keep the action rail low on the right edge and tightly grouped.
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 148.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((-2).dp)) {
                IconButton(onClick = {
                    reelMuted = !reelMuted
                    reelPlayer.volume = if (reelMuted) 0f else 1f
                }, modifier = Modifier.size(34.dp)) {
                    Icon(if (reelMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = if (reelMuted) "Unmute reel" else "Mute reel", tint = Color.White,
                        modifier = Modifier.size(25.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    if (showReactionPicker) {
                        Row(
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                                .padding(horizontal = 5.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("👍", "❤️", "😂", "😮", "😢", "🙏", "🔥").forEach { emoji ->
                                Text(emoji, modifier = Modifier.clickable {
                                    val ref = db.collection("posts").document(reel.id).collection("likes").document(currentUid)
                                    ref.set(mapOf("uid" to currentUid, "reaction" to emoji,
                                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                                    db.collection("users").document(currentUid).collection("reelInteractions")
                                        .document(reel.id).set(mapOf("reelId" to reel.id, "creatorUid" to reel.uid,
                                            "liked" to true, "weight" to 3), com.google.firebase.firestore.SetOptions.merge())
                                    showReactionPicker = false
                                }.padding(horizontal = 2.dp, vertical = 4.dp), fontSize = 19.sp)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.size(34.dp).combinedClickable(
                            onClick = {
                                val ref = db.collection("posts").document(reel.id).collection("likes").document(currentUid)
                                if (liked) {
                                    ref.delete()
                                    db.collection("users").document(currentUid).collection("reelInteractions")
                                        .document(reel.id).set(mapOf("reelId" to reel.id, "creatorUid" to reel.uid,
                                            "liked" to false), com.google.firebase.firestore.SetOptions.merge())
                                } else {
                                    ref.set(mapOf("uid" to currentUid, "reaction" to "👍",
                                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                                    db.collection("users").document(currentUid).collection("reelInteractions")
                                        .document(reel.id).set(mapOf("reelId" to reel.id, "creatorUid" to reel.uid,
                                            "liked" to true, "weight" to 3), com.google.firebase.firestore.SetOptions.merge())
                                }
                            },
                            onLongClick = { showReactionPicker = !showReactionPicker }
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selectedReaction.isNotBlank() && selectedReaction != "👍") {
                            Text(selectedReaction, fontSize = 25.sp)
                        } else {
                            Icon(Icons.Default.ThumbUp, contentDescription = "Like reel; long press for reactions",
                                tint = if (liked) Color(0xFF4D8DFF) else Color.White, modifier = Modifier.size(25.dp))
                        }
                    }
                    Text(likeCount.toString(), color = Color.White, fontSize = 11.sp,
                        lineHeight = 12.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    IconButton(onClick = { showComments = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Chat, contentDescription = "Comment on reel",
                            tint = Color.White, modifier = Modifier.size(25.dp))
                    }
                    Text(commentCount.toString(), color = Color.White, fontSize = 11.sp, lineHeight = 12.sp)
                }
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"; putExtra(Intent.EXTRA_TEXT, secureMediaUrl.ifBlank { "PPA Talk Reel" })
                    }
                    context.startActivity(Intent.createChooser(send, "Share reel"))
                }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Share, contentDescription = "Share reel", tint = Color.White, modifier = Modifier.size(25.dp))
                }
                IconButton(onClick = {
                    val ref = db.collection("users").document(currentUid).collection("savedPosts").document(reel.id)
                    if (saved) ref.delete() else ref.set(mapOf("postId" to reel.id, "ownerUid" to reel.uid,
                        "savedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                }, modifier = Modifier.size(34.dp)) {
                    Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Save reel", tint = Color.White, modifier = Modifier.size(25.dp))
                }
                IconButton(onClick = { onHideReel(reel.id) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.MoreHoriz, contentDescription = "More reel options", tint = Color.White,
                        modifier = Modifier.size(25.dp))
                }
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.90f)
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).clickable { onOpenUserProfile(reel.uid) }) {
                        UserProfileAvatar(reel.uid, 38.dp)
                    }
                    Spacer(Modifier.width(9.dp))
                    Text(reel.authorName, color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onOpenUserProfile(reel.uid) },
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (reel.uid != currentUid) {
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { onOpenUserProfile(reel.uid) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 34.dp)) {
                            Text("Follow", color = Color.White, maxLines = 1)
                        }
                    }
                }
                if (reel.text.isNotBlank()) Text(reel.text, color = Color.White,
                    modifier = Modifier.padding(top = 9.dp), maxLines = 3)
            }

        }
    }
    if (showReelsDrawer) {
        PpaConnectMenuDrawer(
            currentUid = currentUid,
            onDismiss = { showReelsDrawer = false },
            onProfileHeaderClick = { showReelsDrawer = false; showAccountSwitcher = true },
            onOpenProfile = { showReelsDrawer = false; onOpenUserProfile(currentUid) },
            onOpenSettings = { showReelsDrawer = false; onOpenSettings() },
            onSearch = { showReelsDrawer = false; onSearch() },
            onSignOut = { showReelsDrawer = false; onSignOut() },
            onCreateReel = { showReelsDrawer = false; onCreateReel() },
            onOpenFriends = { showReelsDrawer = false; onOpenFriends() },
            onCreatorDashboard = { showReelsDrawer = false; libraryTab = "Creator Dashboard"; showReelsLibrary = true },
            onAiAssistant = { showReelsDrawer = false; libraryTab = "AI Assistant"; showReelsLibrary = true },
            onSaved = { showReelsDrawer = false; libraryTab = "Saved reels"; showReelsLibrary = true },
            onMemories = { showReelsDrawer = false; libraryTab = "Watched reels"; showReelsLibrary = true },
            onStoryArchive = { showReelsDrawer = false; openStoryArchiveAction() },
            onStoryHighlights = { showReelsDrawer = false; openStoryHighlightsAction() }
        )
    }

    if (showAccountSwitcher) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showAccountSwitcher = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f))
                    .clickable { showAccountSwitcher = false })
                Surface(
                    Modifier.fillMaxWidth().fillMaxHeight(0.78f),
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    color = Color.White,
                    shadowElevation = 12.dp
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.width(54.dp).height(5.dp).background(Color(0xFF98A2B3), RoundedCornerShape(8.dp))
                            .align(Alignment.CenterHorizontally))
                        val signedInUser = FirebaseAuth.getInstance().currentUser
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE4E7EC))) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(Modifier.size(54.dp), shape = CircleShape, color = Color(0xFFE5E7EB)) {
                                        if (signedInUser?.photoUrl != null) {
                                            AsyncImage(model = signedInUser.photoUrl, contentDescription = "Current profile",
                                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        } else Icon(Icons.Default.AccountCircle, contentDescription = null,
                                            tint = Color(0xFF667085), modifier = Modifier.padding(3.dp))
                                    }
                                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                        Text(signedInUser?.displayName?.takeIf { it.isNotBlank() } ?: "PPA CONNECT user",
                                            color = Color(0xFF101828), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                        signedInUser?.email?.takeIf { it.isNotBlank() }?.let {
                                            Text(it, color = Color(0xFF667085), fontSize = 13.sp)
                                        }
                                    }
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Current account",
                                        tint = Color(0xFF1877F2), modifier = Modifier.size(25.dp))
                                }
                                Divider(color = Color(0xFFEAECF0))
                                Row(Modifier.fillMaxWidth().clickable {
                                    showAccountSwitcher = false
                                    onOpenUserProfile(currentUid)
                                }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF344054),
                                        modifier = Modifier.size(25.dp))
                                    Text("View this profile", color = Color(0xFF101828), fontSize = 16.sp,
                                        modifier = Modifier.weight(1f).padding(start = 14.dp))
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF667085))
                                }
                            }
                        }
                        Text("Other accounts", color = Color(0xFF667085), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        rememberedAccounts.forEach { account ->
                            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White,
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE4E7EC))) {
                                Row(Modifier.fillMaxWidth().clickable {
                                    showAccountSwitcher = false
                                    onSwitchAccount(account.uid)
                                }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(Modifier.size(52.dp), shape = CircleShape, color = Color(0xFFE8ECF3)) {
                                        if (account.photoUrl.isNotBlank()) {
                                            AsyncImage(model = account.photoUrl, contentDescription = "Profile photo",
                                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        } else Box(contentAlignment = Alignment.Center) {
                                            Text(account.name.take(1).uppercase(), color = RoyalBlue,
                                                fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                        Text(account.name, color = Color(0xFF101828), fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold)
                                        if (account.email.isNotBlank()) Text(account.email,
                                            color = Color(0xFF667085), fontSize = 13.sp)
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = "Switch account",
                                        tint = Color(0xFF667085))
                                }
                            }
                        }
                        if (rememberedAccounts.isEmpty()) Text("No other saved accounts on this device yet.",
                            color = Color(0xFF667085), fontSize = 13.sp)
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE4E7EC))) {
                            Row(Modifier.fillMaxWidth().clickable {
                                showAccountSwitcher = false
                                onAddAccount()
                            }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(Modifier.size(46.dp), shape = CircleShape, color = Color(0xFFF2F4F7)) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF344054),
                                        modifier = Modifier.padding(10.dp))
                                }
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    Text("Add another account", color = Color(0xFF101828), fontSize = 16.sp)
                                    Text("Manage another sign-in from account settings", color = Color(0xFF667085), fontSize = 13.sp)
                                }
                            }
                        }
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFECACA))) {
                            Row(Modifier.fillMaxWidth().clickable {
                                showAccountSwitcher = false
                                onSignOut()
                            }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(Modifier.size(46.dp), shape = CircleShape, color = Color(0xFFFEF2F2)) {
                                    Icon(Icons.Default.Logout, contentDescription = null, tint = Color(0xFFDC2626),
                                        modifier = Modifier.padding(10.dp))
                                }
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    Text("Sign out", color = Color(0xFFDC2626), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Sign out of this account", color = Color(0xFF667085), fontSize = 13.sp)
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF98A2B3))
                            }
                        }
                        Spacer(Modifier.weight(1f, fill = false))
                        Divider(color = Color(0xFFEAECF0))
                        Button(onClick = {
                            showAccountSwitcher = false
                            onOpenSettings()
                        }, modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE9F1FF), contentColor = Color(0xFF1877F2))) {
                            Icon(Icons.Default.Settings, contentDescription = null)
                            Text("Go to Accounts Center", modifier = Modifier.padding(start = 9.dp), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (showReelsLibrary && libraryTab == "Creator Dashboard") {
        CreatorDashboardScreen(currentUid) { showReelsLibrary = false }
    } else if (showReelsLibrary) {
        Column(Modifier.fillMaxSize().background(Color(0xFF202124)).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showReelsLibrary = false }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("Your library", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Spacer(Modifier.width(42.dp))
            }
            Text("Recently saved reels", color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
            if (savedLibraryReels.isEmpty()) {
                Text("Your saved reels will appear here.", color = Color(0xFFB8BCC5), fontSize = 14.sp)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(savedLibraryReels, key = { it.id }) { savedReel ->
                        Column(Modifier.width(104.dp).clickable {
                            showReelsLibrary = false
                            val target = reels.indexOfFirst { it.id == savedReel.id }
                            if (target >= 0) index = target
                        }) {
                            Box(Modifier.fillMaxWidth().height(142.dp).background(Color(0xFF34363B), RoundedCornerShape(9.dp)),
                                contentAlignment = Alignment.Center) {
                                if (savedReel.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(model = savedReel.thumbnailUrl, contentDescription = "Saved reel thumbnail",
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                }
                                Icon(Icons.Default.PlayCircle, contentDescription = null, tint = Color.White,
                                    modifier = Modifier.size(34.dp))
                            }
                            Text(savedReel.text.ifBlank { savedReel.authorName }, color = Color.White, maxLines = 2,
                                fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            listOf(
                "Liked reels" to Icons.Default.ThumbUp,
                "Saved reels" to Icons.Default.BookmarkBorder,
                "Watched reels" to Icons.Default.PlayCircleOutline,
                "Your profile" to Icons.Default.Person,
                "Cellular data use" to Icons.Default.DataUsage
            ).forEach { (label, icon) ->
                Row(Modifier.fillMaxWidth().clickable {
                    libraryTab = label
                    if (label == "Your profile") { showReelsLibrary = false; onOpenUserProfile(currentUid) }
                }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp))
                }
            }
        }
    }
    if (showComments) PostCommentsDialog(reel, currentUid) { showComments = false }
}

private data class PpaAdCampaign(val id: String, val name: String, val advertiser: String, val destinationUrl: String)

@Composable
private fun SponsoredCampaignCard(campaign: PpaAdCampaign, currentUid: String) {
    val context = LocalContext.current
    LaunchedEffect(campaign.id, currentUid) {
        FirebaseFunctions.getInstance("asia-south1").getHttpsCallable("recordAdCampaignEvent")
            .call(mapOf("campaignId" to campaign.id, "placement" to "feed", "eventType" to "impression"))
            .addOnFailureListener { error -> android.util.Log.w("PpaAds", "Impression tracking failed", error) }
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sponsored", color = Orange, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(campaign.advertiser.ifBlank { "Advertiser" }, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall)
            }
            Text(campaign.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Explore this promotion", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                FirebaseFunctions.getInstance("asia-south1").getHttpsCallable("recordAdCampaignEvent")
                    .call(mapOf("campaignId" to campaign.id, "placement" to "feed", "eventType" to "click"))
                    .addOnFailureListener { error -> android.util.Log.w("PpaAds", "Click tracking failed", error) }
                try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(campaign.destinationUrl))) }
                catch (_: Exception) { Toast.makeText(context, "Unable to open this promotion.", Toast.LENGTH_SHORT).show() }
            }, modifier = Modifier.fillMaxWidth()) { Text("Learn more") }
        }
    }
}

private fun loadPpaFeedCampaigns(onLoaded: (List<PpaAdCampaign>) -> Unit) {
    FirebaseFunctions.getInstance("asia-south1").getHttpsCallable("getEligibleAdCampaigns")
        .call(mapOf("placement" to "feed"))
        .addOnSuccessListener { result ->
            val data = result.data as? Map<*, *>
            val campaigns = (data?.get("campaigns") as? List<*>).orEmpty().mapNotNull { raw ->
                val item = raw as? Map<*, *> ?: return@mapNotNull null
                val id = item["id"] as? String ?: return@mapNotNull null
                val name = item["name"] as? String ?: "Sponsored"
                val advertiser = item["advertiser"] as? String ?: ""
                val url = item["destinationUrl"] as? String ?: return@mapNotNull null
                val parsed = Uri.parse(url)
                if (parsed.scheme != "https" || parsed.host.isNullOrBlank()) return@mapNotNull null
                PpaAdCampaign(id, name, advertiser, url)
            }
            onLoaded(campaigns)
        }
        .addOnFailureListener { error ->
            android.util.Log.w("PpaAds", "Feed campaign request failed", error)
            onLoaded(emptyList())
        }
}

@Composable
fun HomeFeed(
    currentUid: String,
    modifier: Modifier = Modifier,
    onCreatePost: () -> Unit = {},
    onCreatePhoto: () -> Unit = onCreatePost,
    onCreateVideo: () -> Unit = onCreatePost,
    onSearch: () -> Unit = {},
    onOpenFriends: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenUserProfile: (String) -> Unit = {},
    displayName: String = "PPA Talk user",
    reelUploadStatus: String = "",
    reelUploadProgress: Int = 0,
    onDismissReelUploadStatus: () -> Unit = {}
) {
    var posts by remember { mutableStateOf<List<FeedPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var selectedPost by remember { mutableStateOf<FeedPost?>(null) }
    var selectedFeedReel by remember { mutableStateOf<FeedPost?>(null) }
    var hiddenPostIds by remember { mutableStateOf(setOf<String>()) }
    var blockedUserUids by remember(currentUid) { mutableStateOf<Set<String>>(emptySet()) }
    var visiblePostLimit by remember(currentUid) { mutableIntStateOf(10) }
    var feedAdCampaigns by remember(currentUid) { mutableStateOf<List<PpaAdCampaign>>(emptyList()) }
    LaunchedEffect(currentUid) { loadPpaFeedCampaigns { feedAdCampaigns = it } }
    DisposableEffect(currentUid) {
        val db = FirebaseFirestore.getInstance()
        val ownerRegistrations = mutableMapOf<String, com.google.firebase.firestore.ListenerRegistration>()
        val ownerAccessModes = mutableMapOf<String, String>()
        // Subscribe to the current user's posts independently from directory visibility.
        ownerRegistrations[currentUid] = db.collection("posts").whereEqualTo("uid", currentUid)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    error = exception.localizedMessage ?: "Could not load your posts."
                } else if (snapshot != null) {
                    val ownPosts = snapshot.documents.map { doc ->
                        FeedPost(doc.id, doc.getString("uid") ?: currentUid,
                            doc.getString("authorName") ?: "PPA Talk user",
                            doc.getString("text") ?: "", doc.getTimestamp("createdAt")?.toDate(),
                            doc.getString("mediaUrl") ?: "", doc.getString("mediaType") ?: "",
                            doc.getString("postType") ?: "post", doc.getString("storagePath").orEmpty(), doc.getString("textBackgroundStyle").orEmpty(),
                            statusType = doc.getString("statusType").orEmpty(), statusEmoji = doc.getString("statusEmoji").orEmpty(),
                            statusLabel = doc.getString("statusLabel").orEmpty(), statusDetail = doc.getString("statusDetail").orEmpty(), location = doc.getString("location").orEmpty(), mediaPaths = ((doc.get("mediaPaths") as? List<*>)?.filterIsInstance<String>().orEmpty()).ifEmpty { listOfNotNull(doc.getString("storagePath")?.takeIf { it.isNotBlank() }) })
                    }
                    posts = (posts.filterNot { it.uid == currentUid } + ownPosts)
                        .sortedByDescending { it.createdAt?.time ?: 0L }
                    loading = false
                    error = ""
                }
            }
        ownerAccessModes[currentUid] = "owner"
        val audienceRegistrations = observeVisibleContentOwners(db, currentUid) { ownerAccess ->
            (ownerRegistrations.keys - ownerAccess.keys - currentUid).forEach { ownerUid ->
                ownerRegistrations.remove(ownerUid)?.remove()
                ownerAccessModes.remove(ownerUid)
                posts = posts.filterNot { it.uid == ownerUid }
            }
            ownerAccess.forEach { (ownerUid, accessMode) ->
                if (ownerUid == currentUid) return@forEach
                if (ownerAccessModes[ownerUid] != null && ownerAccessModes[ownerUid] != accessMode) {
                    ownerRegistrations.remove(ownerUid)?.remove()
                    posts = posts.filterNot { it.uid == ownerUid }
                }
                if (ownerUid !in ownerRegistrations) {
                    ownerAccessModes[ownerUid] = accessMode;
                    val ownerQuery = db.collection("posts").whereEqualTo("uid", ownerUid)
                    val scopedQuery = when (accessMode) {
                        "owner" -> ownerQuery
                        "friend" -> ownerQuery.whereIn("audience", listOf("public", "friends"))
                        else -> ownerQuery.whereEqualTo("audience", "public")
                    }
                    ownerRegistrations[ownerUid] = scopedQuery.addSnapshotListener { snapshot, exception ->
                            if (exception != null) {
                                error = exception.localizedMessage ?: "Could not load posts. Check Firestore rules."
                            } else if (snapshot != null) {
                                val updated = snapshot.documents.map { doc ->
                                    FeedPost(doc.id, doc.getString("uid") ?: "",
                                        doc.getString("authorName") ?: "PPA Talk user",
                                        doc.getString("text") ?: "",
                                        doc.getTimestamp("createdAt")?.toDate(), doc.getString("mediaUrl") ?: "",
                                        doc.getString("mediaType") ?: "", doc.getString("postType") ?: "post", doc.getString("storagePath").orEmpty(), doc.getString("textBackgroundStyle").orEmpty(),
                            statusType = doc.getString("statusType").orEmpty(), statusEmoji = doc.getString("statusEmoji").orEmpty(),
                            statusLabel = doc.getString("statusLabel").orEmpty(), statusDetail = doc.getString("statusDetail").orEmpty(), location = doc.getString("location").orEmpty(), mediaPaths = ((doc.get("mediaPaths") as? List<*>)?.filterIsInstance<String>().orEmpty()).ifEmpty { listOfNotNull(doc.getString("storagePath")?.takeIf { it.isNotBlank() }) })
                                }
                                posts = (posts.filterNot { it.uid == ownerUid } + updated)
                                    .sortedByDescending { it.createdAt?.time ?: 0L }
                                loading = false
                                error = ""
                            }
                        }
                }
            }
            loading = ownerRegistrations.isEmpty()
        }
        onDispose {
            audienceRegistrations.forEach { it.remove() }
            ownerRegistrations.values.forEach { it.remove() }
        }
    }
    DisposableEffect(currentUid) {
        val registration = FirebaseFirestore.getInstance().collection("users").document(currentUid)
            .collection("blockedUsers").addSnapshotListener { snapshot, _ ->
                blockedUserUids = snapshot?.documents.orEmpty().map { it.id }.toSet()
            }
        onDispose { registration.remove() }
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        item {
            HomeComposerCard(
                uid = currentUid,
                onCreatePost = onCreatePost,
                onCreatePhoto = onCreatePhoto,
                onCreateVideo = onCreateVideo,
                onOpenProfile = onOpenProfile
            )
        }
        item {
            StoriesStrip(uid = currentUid, displayName = displayName)
        }
        if (reelUploadStatus.isNotBlank()) {
            item {
                val uploadFailed = reelUploadStatus.contains("failed", ignoreCase = true) ||
                    reelUploadStatus.contains("could not", ignoreCase = true)
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (uploadFailed) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = "Reel upload failed",
                                tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                        } else {
                            CircularProgressIndicator(
                                progress = { reelUploadProgress / 100f },
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(reelUploadStatus, modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                            color = if (uploadFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        if (uploadFailed) {
                            IconButton(onClick = onDismissReelUploadStatus, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss upload error",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            Text("$reelUploadProgress%", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                        }
                    }
                    if (!uploadFailed) {
                        Spacer(Modifier.height(7.dp))
                        LinearProgressIndicator(progress = { reelUploadProgress / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (loading) item { CircularProgressIndicator() }
        if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error) }
        if (!loading && posts.isEmpty() && error.isBlank()) item { Text("No posts yet. Be the first to share something!") }
        val filteredPosts = posts
            .filterNot { it.id in hiddenPostIds }
            .filterNot { it.uid in blockedUserUids }
            .sortedByDescending { it.createdAt?.time ?: 0L }
        val feedPage = filteredPosts.take(visiblePostLimit)
        items(feedPage.take(3), key = { it.id }) { post ->
            FeedPostCard(post, currentUid, onOpenAuthorProfile = { onOpenUserProfile(post.uid) },
                onOpenReel = { selectedFeedReel = post },
                onHidePost = { hiddenPostIds = hiddenPostIds + post.id }) { selectedPost = post }
        }
        if (feedAdCampaigns.isNotEmpty() && feedPage.size >= 3) {
            item(key = "ppa-sponsored-feed-ad") { SponsoredCampaignCard(feedAdCampaigns.first(), currentUid) }
        }
        items(feedPage.drop(3), key = { it.id }) { post ->
            FeedPostCard(post, currentUid, onOpenAuthorProfile = { onOpenUserProfile(post.uid) },
                onOpenReel = { selectedFeedReel = post },
                onHidePost = { hiddenPostIds = hiddenPostIds + post.id }) { selectedPost = post }
        }
        if (!loading && filteredPosts.size > visiblePostLimit) {
            item {
                TextButton(
                    onClick = { visiblePostLimit += 10 },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Text("Load more posts")
                }
            }
        }
    }
    selectedPost?.let { PostCommentsDialog(it, currentUid) { selectedPost = null } }
    selectedFeedReel?.let { feedReel ->
        ReelFullscreenViewer(listOf(feedReel), 0, currentUid,
            onClose = { selectedFeedReel = null },
            onOpenUserProfile = onOpenUserProfile,
            onHideReel = { selectedFeedReel = null },
            onCreateReel = onCreateVideo,
            onSearch = onSearch,
            onOpenFriends = onOpenFriends)
    }
}


@Composable
fun HomeComposerCard(uid: String, onCreatePost: () -> Unit, onCreatePhoto: () -> Unit, onCreateVideo: () -> Unit, onOpenProfile: () -> Unit) {
    var profilePhotoUrl by remember(uid) { mutableStateOf("") }

    DisposableEffect(uid) {
        val db = FirebaseFirestore.getInstance()
        // Resolve the avatar from the lightweight directory first, then profile/private
        // documents as fallbacks so the composer never stays on the placeholder
        // when one profile document is missing or still syncing.
        val directoryRegistration = db.collection("profileDirectory").document(uid)
            .addSnapshotListener { snapshot, _ ->
                snapshot?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { profilePhotoUrl = it }
            }
        val profileRegistration = db.collection("publicProfiles").document(uid)
            .addSnapshotListener { snapshot, _ ->
                snapshot?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { profilePhotoUrl = it }
            }
        val userRegistration = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, _ ->
                snapshot?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { profilePhotoUrl = it }
            }
        onDispose {
            directoryRegistration.remove()
            profileRegistration.remove()
            userRegistration.remove()
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    onClick = onOpenProfile
                ) {
                    if (profilePhotoUrl.isNotBlank()) {
                        AsyncImage(
                            model = profilePhotoUrl,
                            contentDescription = "Open your profile",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            Icons.Default.AccountCircle,
                            contentDescription = "Open your profile",
                            tint = RoyalBlue,
                            modifier = Modifier.padding(5.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.background,
                    onClick = onCreatePost
                ) {
                    Text("What's on your mind?", modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = onCreatePhoto) {
                    Icon(Icons.Default.Photo, contentDescription = null, tint = RoyalBlue)
                    Spacer(Modifier.width(5.dp))
                    Text("Photo")
                }
                TextButton(onClick = onCreateVideo) {
                    Icon(Icons.Default.VideoCall, contentDescription = null, tint = Orange)
                    Spacer(Modifier.width(5.dp))
                    Text("Video")
                }
                TextButton(onClick = onCreatePost) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = RoyalBlue)
                    Spacer(Modifier.width(5.dp))
                    Text("Write")
                }
            }
        }
    }
}

@Composable
fun StoriesStrip(uid: String, displayName: String) {
    val shareContext = LocalContext.current
    val db = remember { FirebaseFirestore.getInstance() }
    var stories by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var profilePhotoUrl by remember(uid) { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var viewingStory by remember { mutableStateOf<Map<String, Any>?>(null) }

    DisposableEffect(uid) {
        val storyOwnerRegistrations = mutableMapOf<String, com.google.firebase.firestore.ListenerRegistration>()
        val storyResults = mutableMapOf<String, List<Map<String, Any>>>()
        val audienceRegistrations = observeVisibleContentOwners(db, uid) { ownerAccess ->
            (storyOwnerRegistrations.keys - ownerAccess.keys).forEach { ownerUid ->
                storyOwnerRegistrations.remove(ownerUid)?.remove()
                storyResults.remove(ownerUid)
            }
            stories = storyResults.values.flatten()
                .sortedByDescending { (it["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L }
            ownerAccess.keys.forEach { ownerUid ->
                if (ownerUid !in storyOwnerRegistrations) {
                    storyOwnerRegistrations[ownerUid] = db.collection("stories")
                        .whereEqualTo("uid", ownerUid)
                        .addSnapshotListener { snapshot, _ ->
                            val now = System.currentTimeMillis()
                            storyResults[ownerUid] = snapshot?.documents.orEmpty().mapNotNull { doc ->
                                val expires = doc.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                                if (expires > now) doc.data?.plus("id" to doc.id) else null
                            }
                            stories = storyResults.values.flatten()
                                .sortedByDescending { (it["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L }
                        }
                }
            }
        }
        val directoryListener = db.collection("profileDirectory").document(uid)
            .addSnapshotListener { snap, _ -> snap?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { profilePhotoUrl = it } }
        val publicProfileListener = db.collection("publicProfiles").document(uid)
            .addSnapshotListener { snap, _ -> snap?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { profilePhotoUrl = it } }
        val userListener = db.collection("users").document(uid)
            .addSnapshotListener { snap, _ -> snap?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { profilePhotoUrl = it } }
        onDispose {
            audienceRegistrations.forEach { it.remove() }
            storyOwnerRegistrations.values.forEach { it.remove() }
            directoryListener.remove()
            publicProfileListener.remove()
            userListener.remove()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Stories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().height(210.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                onClick = { showCreate = true },
                modifier = Modifier.width(116.dp).fillMaxHeight(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (profilePhotoUrl.isNotBlank()) {
                            AsyncImage(
                                model = profilePhotoUrl,
                                contentDescription = "Your profile photo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AccountCircle, contentDescription = "Your profile photo",
                                    tint = RoyalBlue, modifier = Modifier.size(64.dp))
                            }
                        }
                        Surface(
                            modifier = Modifier.align(Alignment.BottomCenter).offset(y = 19.dp).size(44.dp),
                            shape = CircleShape,
                            color = RoyalBlue,
                            border = BorderStroke(3.dp, Color.White),
                            shadowElevation = 3.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, contentDescription = "Create story",
                                    tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Create story", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            stories.forEach { story ->
                StoryPreviewCard(story = story, onClick = { viewingStory = story })
            }
        }
    }

    if (showCreate) CreateStoryDialog(uid, displayName, onDismiss = { showCreate = false })
    viewingStory?.let { story ->
        var replyText by remember(story["id"]) { mutableStateOf("") }
        var showStoryMenu by remember(story["id"]) { mutableStateOf(false) }
        var showDeleteStoryConfirm by remember(story["id"]) { mutableStateOf(false) }
        var deletingStory by remember(story["id"]) { mutableStateOf(false) }
        var showAllStoryIcons by remember(story["id"]) { mutableStateOf(false) }
        var actionMessage by remember(story["id"]) { mutableStateOf("") }
        val storyOwnerUid = story["uid"] as? String ?: ""
        val storyId = story["id"] as? String ?: ""
        val secureStoryUrl = rememberSecureMediaUrl(
            "story", storyId, story["storagePath"] as? String ?: "", story["mediaUrl"] as? String ?: ""
        )
        val storyProgress = remember(storyId) { androidx.compose.animation.core.Animatable(0f) }
        val orderedStories = remember(stories) {
            stories.groupBy { it["uid"] as? String ?: "" }.values.flatten()
        }
        val advanceStory = {
            val currentIndex = orderedStories.indexOfFirst { (it["id"] as? String) == storyId }
            viewingStory = orderedStories.getOrNull(currentIndex + 1)
        }
        LaunchedEffect(storyId) {
            storyProgress.snapTo(0f)
            storyProgress.animateTo(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 10_000, easing = androidx.compose.animation.core.LinearEasing)
            )
            advanceStory()
        }
        val storyPhotoUrl = remember(storyOwnerUid) { mutableStateOf("") }
        fun sendStoryReply() {
            val reply = replyText.trim()
            if (reply.isBlank()) return
            if (storyOwnerUid.isBlank() || storyOwnerUid == uid) {
                actionMessage = if (storyOwnerUid == uid) "You cannot message yourself about your own story." else "Story owner could not be identified."
                return
            }
            val chatId = listOf(uid, storyOwnerUid).sorted().joinToString("_")
            val chatRef = db.collection("chats").document(chatId)
            val chatMessage = "↩️ Replied to your story: $reply"
            replyText = ""
            actionMessage = "Sending..."
            chatRef.set(
                mapOf(
                    "participantIds" to listOf(uid, storyOwnerUid).sorted(),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            ).onSuccessTask {
                chatRef.collection("messages").add(hashMapOf(
                    "uid" to uid,
                    "text" to chatMessage,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                ))
            }.addOnSuccessListener {
                chatRef.set(
                    mapOf(
                        "lastMessage" to chatMessage,
                        "lastMessageAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                        "lastSenderUid" to uid,
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
                actionMessage = "Message sent to chat"
            }.addOnFailureListener {
                replyText = reply
                actionMessage = it.localizedMessage ?: "Message could not be sent to chat."
            }
        }
        DisposableEffect(storyOwnerUid) {
            fun updatePhoto(snapshot: com.google.firebase.firestore.DocumentSnapshot?) {
                snapshot?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { storyPhotoUrl.value = it }
            }
            val directoryReg = db.collection("profileDirectory").document(storyOwnerUid)
                .addSnapshotListener { snap, _ -> updatePhoto(snap) }
            val publicReg = db.collection("publicProfiles").document(storyOwnerUid)
                .addSnapshotListener { snap, _ -> updatePhoto(snap) }
            val userReg = db.collection("users").document(storyOwnerUid)
                .addSnapshotListener { snap, _ -> updatePhoto(snap) }
            onDispose {
                directoryReg.remove()
                publicReg.remove()
                userReg.remove()
            }
        }
        Dialog(
            onDismissRequest = { viewingStory = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                if (story["mediaType"] == "video") {
                    AndroidView(
                        factory = { viewContext ->
                            VideoView(viewContext).apply {
                                setVideoURI(Uri.parse(secureStoryUrl))
                                setOnPreparedListener { player -> player.isLooping = true; start() }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AsyncImage(
                        model = secureStoryUrl,
                        contentDescription = "Full-screen story photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
                // Tap anywhere on the story canvas to advance; controls drawn above remain interactive.
                Box(
                    Modifier.fillMaxSize().clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) { advanceStory() }
                )
                Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.20f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (showAllStoryIcons) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            stories.forEach { item ->
                                StoryAvatarButton(
                                    story = item,
                                    selected = (item["id"] as? String) == storyId,
                                    onClick = { viewingStory = item }
                                )
                            }
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.48f))
                    ) {
                        Box(
                            Modifier.fillMaxWidth(storyProgress.value).fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF168CFF))
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(Modifier.size(38.dp), shape = CircleShape, color = Color.DarkGray) {
                            if (storyPhotoUrl.value.isNotBlank()) AsyncImage(model = storyPhotoUrl.value,
                                contentDescription = "Story author profile photo", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Icon(Icons.Default.AccountCircle, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(9.dp))
                        Text(story["authorName"] as? String ?: "PPA Talk user", color = Color.White,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(story["createdAt"]?.let { value ->
                            val date = (value as? com.google.firebase.Timestamp)?.toDate()
                            date?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(it) } ?: ""
                        } ?: "", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        IconButton(onClick = { showAllStoryIcons = !showAllStoryIcons }) {
                            Icon(
                                if (showAllStoryIcons) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (showAllStoryIcons) "Hide all stories" else "Show all stories",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Box {
                            IconButton(onClick = { showStoryMenu = true }) {
                                Icon(Icons.Default.MoreHoriz, contentDescription = "Story options", tint = Color.White)
                            }
                            DropdownMenu(expanded = showStoryMenu, onDismissRequest = { showStoryMenu = false }) {
                                DropdownMenuItem(text = { Text("Share story") }, onClick = {
                                    showStoryMenu = false
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, secureStoryUrl.ifBlank { "PPA Talk Story" })
                                    }
                                    shareContext.startActivity(Intent.createChooser(send, "Share story"))
                                })
                                if (storyOwnerUid == uid) {
                                    DropdownMenuItem(
                                        text = { Text("Delete story", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = { showStoryMenu = false; showDeleteStoryConfirm = true }
                                    )
                                }
                                DropdownMenuItem(text = { Text("Close") }, onClick = { showStoryMenu = false; viewingStory = null })
                            }
                        }
                    }
                }
                val musicTitle = story["musicTitle"] as? String ?: story["music"] as? String ?: ""
                if (musicTitle.isNotBlank()) {
                    Surface(Modifier.align(Alignment.TopStart).padding(top = 92.dp, start = 14.dp),
                        color = Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(24.dp)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(musicTitle, color = Color.White, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.42f)).padding(horizontal = 12.dp, vertical = 12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().height(54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, story["mediaUrl"] as? String ?: "")
                                }
                                shareContext.startActivity(Intent.createChooser(send, "Share story"))
                            },
                            modifier = Modifier.size(54.dp).background(Color(0xFF484848), CircleShape)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share story",
                                tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            modifier = Modifier.weight(1f).height(54.dp),
                            placeholder = { Text("Send message...", color = Color.White.copy(alpha = 0.85f), maxLines = 1) },
                            singleLine = true,
                            shape = RoundedCornerShape(30.dp),
                            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = {
                                sendStoryReply()
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                                cursorColor = Color.White, focusedContainerColor = Color(0xFF484848),
                                unfocusedContainerColor = Color(0xFF484848)
                            )
                        )
                        listOf(Icons.Default.Favorite, Icons.Default.ThumbUp, Icons.Default.EmojiEmotions).forEachIndexed { index, icon ->
                            IconButton(
                                onClick = {
                                    val emoji = listOf("❤️", "👍", "😂")[index]
                                    db.collection("storyReactions").add(hashMapOf(
                                        "storyId" to storyId, "storyOwnerUid" to storyOwnerUid,
                                        "fromUid" to uid, "emoji" to emoji,
                                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                    )).addOnSuccessListener { actionMessage = "Reaction sent" }
                                        .addOnFailureListener { actionMessage = it.localizedMessage ?: "Reaction send nahi hui." }
                                },
                                modifier = Modifier.size(54.dp).background(
                                    listOf(Color(0xFFE93672), Color(0xFF087FE5), Color(0xFFFFC84A))[index],
                                    CircleShape
                                )
                            ) {
                                Icon(icon, contentDescription = listOf("Love reaction", "Like reaction", "Laugh reaction")[index],
                                    tint = if (index == 2) Color(0xFF38220A) else Color.White,
                                    modifier = Modifier.size(31.dp))
                            }
                        }
                    }
                    if (actionMessage.isNotBlank()) Text(actionMessage, color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (showDeleteStoryConfirm && storyOwnerUid == uid) {
            AlertDialog(
                onDismissRequest = { if (!deletingStory) showDeleteStoryConfirm = false },
                title = { Text("Delete story?") },
                text = { Text("This story will be permanently removed for everyone. This action cannot be undone.") },
                confirmButton = {
                    TextButton(enabled = !deletingStory, onClick = {
                        deletingStory = true
                        actionMessage = "Deleting story..."
                        val signedInUser = FirebaseAuth.getInstance().currentUser
                        if (signedInUser == null || signedInUser.uid != uid) {
                            deletingStory = false
                            actionMessage = "Your login session has expired. Please sign in again."
                        } else {
                            // Refresh the Firebase ID token before calling the protected function.
                            signedInUser.getIdToken(true)
                                .addOnSuccessListener {
                                    FirebaseFunctions.getInstance("asia-south1").getHttpsCallable("deleteStoryRecord")
                                        .call(mapOf("storyId" to storyId))
                                        .addOnSuccessListener {
                                            showDeleteStoryConfirm = false
                                            viewingStory = null
                                            deletingStory = false
                                            actionMessage = ""
                                        }
                                        .addOnFailureListener { error ->
                                            deletingStory = false
                                            actionMessage = "Story delete failed: ${error.localizedMessage ?: error.javaClass.simpleName}"
                                        }
                                }
                                .addOnFailureListener { error ->
                                    deletingStory = false
                                    actionMessage = "Login token refresh failed: ${error.localizedMessage ?: error.javaClass.simpleName}"
                                }
                        }
                    }) { Text(if (deletingStory) "Deleting..." else "Delete", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(enabled = !deletingStory, onClick = { showDeleteStoryConfirm = false }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
fun StoryPreviewCard(story: Map<String, Any>, onClick: () -> Unit) {
    val secureStoryUrl = rememberSecureMediaUrl(
        "story", story["id"] as? String ?: "", story["storagePath"] as? String ?: "",
        story["mediaUrl"] as? String ?: ""
    )
    var profilePhotoUrl by remember(story["uid"]) { mutableStateOf("") }
    val storyUid = story["uid"] as? String ?: ""
    DisposableEffect(storyUid) {
        if (storyUid.isBlank()) return@DisposableEffect onDispose { }
        val db = FirebaseFirestore.getInstance()
        fun updatePhoto(profile: com.google.firebase.firestore.DocumentSnapshot?) {
            profile?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { profilePhotoUrl = it }
        }
        val directoryReg = db.collection("profileDirectory").document(storyUid)
            .addSnapshotListener { profile, _ -> updatePhoto(profile) }
        val publicReg = db.collection("publicProfiles").document(storyUid)
            .addSnapshotListener { profile, _ -> updatePhoto(profile) }
        val userReg = db.collection("users").document(storyUid)
            .addSnapshotListener { profile, _ -> updatePhoto(profile) }
        onDispose {
            directoryReg.remove()
            publicReg.remove()
            userReg.remove()
        }
    }
    Card(onClick = onClick, modifier = Modifier.width(116.dp).fillMaxHeight()) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(model = secureStoryUrl, contentDescription = "Story",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(42.dp),
                shape = CircleShape, color = RoyalBlue, border = BorderStroke(2.dp, Color.White)
            ) {
                if (profilePhotoUrl.isNotBlank()) AsyncImage(model = profilePhotoUrl,
                    contentDescription = "Story author profile photo",
                    modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                else Icon(Icons.Default.AccountCircle, contentDescription = "Profile photo",
                    tint = Color.White, modifier = Modifier.padding(3.dp))
            }
            Text(story["authorName"] as? String ?: "PPA Talk user",
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f)).padding(5.dp),
                color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
fun StoryAvatarButton(story: Map<String, Any>, selected: Boolean, onClick: () -> Unit) {
    var photoUrl by remember(story["uid"]) { mutableStateOf("") }
    val storyUid = story["uid"] as? String ?: ""
    DisposableEffect(storyUid) {
        if (storyUid.isBlank()) return@DisposableEffect onDispose { }
        val db = FirebaseFirestore.getInstance()
        fun update(snapshot: com.google.firebase.firestore.DocumentSnapshot?) {
            snapshot?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { photoUrl = it }
        }
        val a = db.collection("profileDirectory").document(storyUid).addSnapshotListener { snap, _ -> update(snap) }
        val b = db.collection("publicProfiles").document(storyUid).addSnapshotListener { snap, _ -> update(snap) }
        val c = db.collection("users").document(storyUid).addSnapshotListener { snap, _ -> update(snap) }
        onDispose { a.remove(); b.remove(); c.remove() }
    }
    Box(
        Modifier.size(76.dp).clip(CircleShape)
            .border(if (selected) 3.dp else 2.dp, Color(0xFF168CFF), CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        if (photoUrl.isNotBlank()) {
            AsyncImage(model = photoUrl, contentDescription = "Story profile photo",
                modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(Color.DarkGray, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.AccountCircle, contentDescription = "Profile photo", tint = Color.White, modifier = Modifier.size(42.dp))
            }
        }
    }
}

@Composable
fun CreateStoryDialog(uid: String, displayName: String, onDismiss: () -> Unit, publishAsReel: Boolean = false) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedRemoteUrl by remember { mutableStateOf("") }
    var mediaType by remember { mutableStateOf("") }
    var selectedStoryFilter by remember { mutableStateOf("Original") }
    var storyBrightness by remember { mutableFloatStateOf(0f) }
    var storyContrast by remember { mutableFloatStateOf(1f) }
    var storySaturation by remember { mutableFloatStateOf(1f) }
    val storyContext = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showSourceChooser by remember { mutableStateOf(true) }
    var showGalleryOptions by remember { mutableStateOf(true) }
    var showProfileMedia by remember { mutableStateOf(false) }
    var showCameraOptions by remember { mutableStateOf(false) }
    var showTextStoryDialog by remember { mutableStateOf(false) }
    var textStoryValue by remember { mutableStateOf("") }
    var profileMediaLoading by remember { mutableStateOf(false) }
    var profileMedia by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var profileMediaFilter by remember { mutableStateOf("All") }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            selectedUri = uri
            selectedRemoteUrl = ""
            val mimeType = storyContext.contentResolver.getType(uri).orEmpty().lowercase()
            mediaType = if (mimeType.startsWith("video/")) "video" else "image"
            if (publishAsReel && mediaType != "video") {
                selectedUri = null
                message = "Reel ke liye video select karein."
                return@rememberLauncherForActivityResult
            }
            selectedStoryFilter = "Original"
            storyBrightness = 0f; storyContrast = 1f; storySaturation = 1f
            message = ""
            showSourceChooser = false
        }
    }
    val openGallery = {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = if (publishAsReel) "video/*" else "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            if (!publishAsReel) putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
        }
        galleryPicker.launch(intent)
    }
    LaunchedEffect(Unit) { openGallery() }
    val photoCaptureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            val file = java.io.File(storyContext.cacheDir, "story_camera_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            selectedUri = Uri.fromFile(file)
            selectedRemoteUrl = ""
            mediaType = "image"
            selectedStoryFilter = "Original"
            storyBrightness = 0f; storyContrast = 1f; storySaturation = 1f
            showSourceChooser = false
        }
    }
    val videoCaptureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            selectedUri = uri
            selectedRemoteUrl = ""
            mediaType = "video"
            showSourceChooser = false
            message = ""
        }
    }

    fun loadProfileMedia() {
        profileMediaLoading = true
        profileMedia = emptyList()
        val db = FirebaseFirestore.getInstance()
        val items = mutableListOf<Map<String, String>>()
        db.collection("publicProfiles").document(uid).get()
            .addOnSuccessListener { publicProfile ->
                // Public profile fields are canonical when present. Private/older
                // accounts may keep the same display photos only in users/{uid}.
                db.collection("users").document(uid).get()
                    .addOnSuccessListener { privateProfile ->
                        val profilePhoto = publicProfile.getString("photoUrl")
                            ?.takeIf { it.isNotBlank() }
                            ?: privateProfile.getString("photoUrl").orEmpty()
                        val coverPhoto = publicProfile.getString("coverPhotoUrl")
                            ?.takeIf { it.isNotBlank() }
                            ?: privateProfile.getString("coverPhotoUrl").orEmpty()
                        if (profilePhoto.isNotBlank()) {
                            items.add(mapOf("url" to profilePhoto, "type" to "image", "title" to "Profile photo", "source" to "Profile"))
                        }
                        if (coverPhoto.isNotBlank()) {
                            items.add(mapOf("url" to coverPhoto, "type" to "image", "title" to "Cover photo", "source" to "Profile"))
                        }
                        db.collection("posts").whereEqualTo("uid", uid).get()
                            .addOnSuccessListener { snapshot ->
                                snapshot.documents.forEach { doc ->
                                    val url = doc.getString("mediaUrl").orEmpty()
                                    if (url.isNotBlank()) {
                                        val type = doc.getString("mediaType").orEmpty().lowercase()
                                        val postType = doc.getString("postType").orEmpty().lowercase()
                                        val isVideo = type.contains("video") || postType == "reel" || postType == "reels"
                                        items.add(mapOf(
                                            "url" to url,
                                            "type" to if (isVideo) "video" else "image",
                                            "title" to (if (isVideo) "Reel" else "Photo"),
                                            "source" to if (isVideo) "Reels" else "Photos"
                                        ))
                                    }
                                }
                                profileMedia = items.distinctBy { it["url"] }
                                profileMediaLoading = false
                            }
                            .addOnFailureListener { error ->
                                profileMedia = items.distinctBy { it["url"] }
                                profileMediaLoading = false
                                message = error.localizedMessage ?: "Profile media load nahi ho paayi."
                            }
                    }
                    .addOnFailureListener { error ->
                        // Keep public photos usable even if the private document cannot be read.
                        publicProfile.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let {
                            items.add(mapOf("url" to it, "type" to "image", "title" to "Profile photo", "source" to "Profile"))
                        }
                        publicProfile.getString("coverPhotoUrl")?.takeIf { it.isNotBlank() }?.let {
                            items.add(mapOf("url" to it, "type" to "image", "title" to "Cover photo", "source" to "Profile"))
                        }
                        db.collection("posts").whereEqualTo("uid", uid).get()
                            .addOnSuccessListener { snapshot ->
                                snapshot.documents.forEach { doc ->
                                    val url = doc.getString("mediaUrl").orEmpty()
                                    if (url.isNotBlank()) {
                                        val type = doc.getString("mediaType").orEmpty().lowercase()
                                        val postType = doc.getString("postType").orEmpty().lowercase()
                                        val isVideo = type.contains("video") || postType == "reel" || postType == "reels"
                                        items.add(mapOf("url" to url, "type" to if (isVideo) "video" else "image",
                                            "title" to if (isVideo) "Reel" else "Photo", "source" to if (isVideo) "Reels" else "Photos"))
                                    }
                                }
                                profileMedia = items.distinctBy { it["url"] }
                                profileMediaLoading = false
                            }
                            .addOnFailureListener { profileMediaLoading = false; message = error.localizedMessage ?: "Profile media load nahi ho paayi." }
                    }
            }
            .addOnFailureListener { error ->
                db.collection("posts").whereEqualTo("uid", uid).get()
                    .addOnSuccessListener { snapshot ->
                        profileMedia = snapshot.documents.mapNotNull { doc ->
                            val url = doc.getString("mediaUrl").orEmpty()
                            if (url.isBlank()) null else {
                                val type = doc.getString("mediaType").orEmpty().lowercase()
                                val postType = doc.getString("postType").orEmpty().lowercase()
                                val isVideo = type.contains("video") || postType == "reel" || postType == "reels"
                                mapOf("url" to url, "type" to if (isVideo) "video" else "image",
                                    "title" to if (isVideo) "Reel" else "Photo",
                                    "source" to if (isVideo) "Reels" else "Photos")
                            }
                        }.distinctBy { it["url"] }
                        profileMediaLoading = false
                    }
                    .addOnFailureListener { profileMediaLoading = false; message = error.localizedMessage ?: "Profile media load nahi ho paayi." }
            }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (!busy) onDismiss() }, enabled = !busy) {
                        Icon(Icons.Default.Close, contentDescription = "Close story creator")
                    }
                    Text(if (publishAsReel) "Create Reel" else "Create story", modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { showGalleryOptions = !showGalleryOptions }, enabled = !busy) {
                        Icon(Icons.Default.Settings, contentDescription = "Story options")
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!publishAsReel) {
                        OutlinedButton(onClick = { showTextStoryDialog = true }, enabled = !busy) {
                            Icon(Icons.Default.TextFields, null); Spacer(Modifier.width(6.dp)); Text("Text")
                        }
                    }
                    OutlinedButton(onClick = { openGallery() }, enabled = !busy) {
                        Icon(Icons.Default.PhotoLibrary, null); Spacer(Modifier.width(6.dp)); Text(if (publishAsReel) "Video Gallery" else "Gallery")
                    }
                    if (!publishAsReel) {
                        OutlinedButton(onClick = { showGalleryOptions = false; showProfileMedia = true; showSourceChooser = false; loadProfileMedia() }, enabled = !busy) {
                            Icon(Icons.Default.Collections, null); Spacer(Modifier.width(6.dp)); Text("PPA Photos / Reels")
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
Column(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (message.isNotBlank()) {
                    Text(
                        message,
                        color = if (busy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (selectedUri == null && selectedRemoteUrl.isBlank()) {
                    Text(if (publishAsReel) "Choose a video from your gallery to publish as a Reel."
                        else "Your story will be visible for 24 hours.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(if (selectedRemoteUrl.isNotBlank()) "Selected from PPA Profile" else "Selected from Gallery")
                    if (mediaType == "image") {
                        AsyncImage(
                            model = selectedUri ?: selectedRemoteUrl,
                            contentDescription = "Selected story photo preview",
                            modifier = Modifier.fillMaxWidth().heightIn(max = 230.dp),
                            contentScale = ContentScale.Fit,
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                                androidx.compose.ui.graphics.ColorMatrix(
                                    photoFilterMatrix(selectedStoryFilter, storyBrightness, storyContrast, storySaturation)
                                )
                            )
                        )
                        Text("Edit photo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Original", "Natural", "Cinematic", "Portrait", "Vivid", "Warm", "Cool", "B&W").forEach { filter ->
                                Column(
                                    Modifier.width(68.dp).clickable { selectedStoryFilter = filter },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AsyncImage(
                                        model = selectedUri ?: selectedRemoteUrl,
                                        contentDescription = "$filter story filter",
                                        modifier = Modifier.size(58.dp).clip(MaterialTheme.shapes.small),
                                        contentScale = ContentScale.Crop,
                                        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                                            androidx.compose.ui.graphics.ColorMatrix(
                                                photoFilterMatrix(filter, storyBrightness, storyContrast, storySaturation)
                                            )
                                        )
                                    )
                                    Text(
                                        filter,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selectedStoryFilter == filter) RoyalBlue else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Text("Brightness  ${storyBrightness.toInt()}", style = MaterialTheme.typography.labelMedium)
                        Slider(value = storyBrightness, onValueChange = { storyBrightness = it }, valueRange = -0.5f..0.5f)
                        Text("Contrast  ${(storyContrast * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(value = storyContrast, onValueChange = { storyContrast = it }, valueRange = 0.5f..1.8f)
                        Text("Saturation  ${(storySaturation * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(value = storySaturation, onValueChange = { storySaturation = it }, valueRange = 0f..2f)
                        TextButton(onClick = {
                            selectedStoryFilter = "Original"
                            storyBrightness = 0f; storyContrast = 1f; storySaturation = 1f
                        }) { Text("Reset edits") }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayCircle, null, tint = RoyalBlue, modifier = Modifier.size(42.dp))
                            Text("Video selected")
                        }
                    }
                    TextButton(onClick = {
                        selectedUri = null
                        selectedRemoteUrl = ""
                        mediaType = ""
                        selectedStoryFilter = "Original"
                        storyBrightness = 0f; storyContrast = 1f; storySaturation = 1f
                        showSourceChooser = true
                    }, enabled = !busy) { Text("Choose another") }
                }
                }
            }
        }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box {
                        IconButton(
                            onClick = { showCameraOptions = true },
                            modifier = Modifier.size(58.dp).background(RoyalBlue, CircleShape),
                            enabled = !busy
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Capture story photo or video",
                                tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        DropdownMenu(expanded = showCameraOptions, onDismissRequest = { showCameraOptions = false }) {
                            if (!publishAsReel) {
                                DropdownMenuItem(text = { Text("Take photo") }, onClick = {
                                    showCameraOptions = false
                                    photoCaptureLauncher.launch(null)
                                })
                            }
                            DropdownMenuItem(text = { Text("Record video") }, onClick = {
                                showCameraOptions = false
                                videoCaptureLauncher.launch(Intent(android.provider.MediaStore.ACTION_VIDEO_CAPTURE))
                            })
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
Button(
                enabled = (selectedUri != null || selectedRemoteUrl.isNotBlank()) && !busy,
                onClick = {
                    if (publishAsReel && mediaType != "video") {
                        message = "Reel ke liye gallery se video select karein."
                        return@Button
                    }
                    busy = true
                    message = if (publishAsReel) "Preparing Reel upload..." else "Share button received. Preparing story..."
                    val authenticatedUid = FirebaseAuth.getInstance().currentUser?.uid
                    if (authenticatedUid.isNullOrBlank()) {
                        busy = false
                        message = "Session expire ho gaya hai. Dobara login karke story share karein."
                        return@Button
                    }
                    fun saveStory(url: String, storagePath: String = "") {
                        val storyAuthorName = displayName.trim().ifBlank { "PPA Talk user" }.take(80)
                        if (publishAsReel) {
                            // Keep the existing Reel publishing path unchanged.
                            val reelData = hashMapOf(
                                "uid" to authenticatedUid,
                                "authorName" to storyAuthorName,
                                "text" to "",
                                "mediaUrl" to if (storagePath.isBlank()) url else "",
                                "storagePath" to storagePath,
                                "mediaType" to mediaType,
                                "postType" to "reel",
                                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                            )
                            android.util.Log.i("PPA_STORY_PUBLISH", "stage=reel-firestore-create uid=$authenticatedUid pathPresent=${storagePath.isNotBlank()}")
                            FirebaseFirestore.getInstance().collection("posts").add(reelData)
                                .addOnSuccessListener { snapshot ->
                                    android.util.Log.i("PPA_STORY_PUBLISH", "stage=reel-create-success documentId=${snapshot.id}")
                                    busy = false
                                    onDismiss()
                                }
                                .addOnFailureListener { e ->
                                    busy = false
                                    val code = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"
                                    android.util.Log.e("PPA_STORY_PUBLISH", "stage=reel-firestore-create-failed code=$code uid=$authenticatedUid", e)
                                    message = "Reel save failed [$code]: " + (e.localizedMessage ?: e.javaClass.simpleName)
                                }
                            return
                        }

                        android.util.Log.i(
                            "PPA_STORY_PUBLISH",
                            "stage=story-record-create-start uid=$authenticatedUid mediaType=$mediaType storagePathPresent=${storagePath.isNotBlank()} mediaUrlPresent=${url.isNotBlank()}"
                        )
                        message = "Media uploaded. Saving Story securely..."
                        FirebaseFunctions.getInstance("asia-south1")
                            .getHttpsCallable("createStoryRecord")
                            .call(
                                mapOf(
                                    "authorName" to storyAuthorName,
                                    "mediaType" to mediaType,
                                    "storagePath" to storagePath,
                                    "mediaUrl" to url
                                )
                            )
                            .addOnSuccessListener { result ->
                                val data = result.data as? Map<*, *>
                                val storyId = data?.get("storyId") as? String
                                val diagnosticId = data?.get("diagnosticId") as? String ?: "not-returned"
                                if (storyId.isNullOrBlank()) {
                                    busy = false
                                    android.util.Log.e("PPA_STORY_PUBLISH", "stage=story-record-invalid-response diagnosticId=$diagnosticId resultKeys=${data?.keys}")
                                    message = "Story uploaded but server returned no Story ID. Diagnostic: $diagnosticId"
                                } else {
                                    android.util.Log.i("PPA_STORY_PUBLISH", "stage=story-record-create-success storyId=$storyId diagnosticId=$diagnosticId")
                                    busy = false
                                    onDismiss()
                                }
                            }
                            .addOnFailureListener { error ->
                                busy = false
                                val callableError = error as? com.google.firebase.functions.FirebaseFunctionsException
                                val code = callableError?.code?.name ?: "UNKNOWN"
                                val details = callableError?.details as? Map<*, *>
                                val diagnosticId = details?.get("diagnosticId")?.toString() ?: "not-returned"
                                val stage = details?.get("stage")?.toString() ?: "client-call-or-network"
                                val reason = details?.get("reason")?.toString() ?: "not-returned"
                                android.util.Log.e(
                                    "PPA_STORY_PUBLISH",
                                    "stage=story-record-create-failed code=$code diagnosticId=$diagnosticId serverStage=$stage reason=$reason uid=$authenticatedUid storagePath=$storagePath mediaType=$mediaType",
                                    error
                                )
                                message = "Story save failed [$code]. Stage: $stage. Reason: $reason. Diagnostic: $diagnosticId"
                            }
                    }
                    fun uploadStoryFile(uri: Uri) {
                        val resolverMime = storyContext.contentResolver.getType(uri)
                        val mimeType = when {
                            mediaType == "image" && uri.scheme == "file" -> "image/jpeg"
                            !resolverMime.isNullOrBlank() -> resolverMime
                            mediaType == "image" -> "image/jpeg"
                            else -> "video/mp4"
                        }
                        val ext = when {
                            mimeType == "image/png" -> "png"
                            mimeType == "image/webp" -> "webp"
                            mimeType.startsWith("video/") -> when (mimeType.substringAfter("/").substringBefore(";").lowercase()) {
                                "3gpp" -> "3gp"
                                "3gpp2" -> "3g2"
                                "quicktime" -> "mov"
                                "x-m4v" -> "m4v"
                                else -> mimeType.substringAfter("/").substringBefore(";").ifBlank { "mp4" }
                            }
                            else -> "jpg"
                        }
                        val storageRef = FirebaseStorage.getInstance().reference
                            .child("${if (publishAsReel) "reels" else "stories"}/$authenticatedUid/${System.currentTimeMillis()}.$ext")
                        val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                            .setContentType(mimeType)
                            .build()
                        message = "Uploading media to Firebase Storage..."
                        val uploadTask = storageRef.putFile(uri, metadata)
                        uploadTask.addOnProgressListener { snapshot ->
                            val total = snapshot.totalByteCount.coerceAtLeast(1L)
                            val percent = (100L * snapshot.bytesTransferred / total).toInt()
                            message = "Uploading media... $percent%"
                        }
                        uploadTask.addOnSuccessListener {
                                // Story media is served through the authenticated secure-media
                                // flow. Storage rules intentionally deny direct reads, so asking
                                // for downloadUrl here causes storage/unauthorized after a
                                // successful upload. Save the owned storage path directly.
                                message = "Media uploaded. Saving story details..."
                                saveStory("", storageRef.path)
                            }
                            .addOnFailureListener { e ->
                                busy = false
                                val storageCode = (e as? com.google.firebase.storage.StorageException)?.errorCode?.toString() ?: "UNKNOWN"
                                android.util.Log.e(
                                    "PPA_STORY_PUBLISH",
                                    "Storage upload failed path=${storageRef.path} mimeType=$mimeType code=$storageCode",
                                    e
                                )
                                message = "Media upload failed [$storageCode]: " + (e.localizedMessage ?: e.javaClass.simpleName)
                            }
                    }
                    val hasPhotoEdits = mediaType == "image" &&
                        (selectedStoryFilter != "Original" || storyBrightness != 0f ||
                            storyContrast != 1f || storySaturation != 1f)
                    if (selectedRemoteUrl.isNotBlank()) {
                        if (mediaType == "image") {
                            // Copy profile/cover photos into stories/{uid}; a Story must
                            // not depend on a profile-photo URL or its separate access rules.
                            FirebaseStorage.getInstance().getReferenceFromUrl(selectedRemoteUrl)
                                .getBytes(20L * 1024L * 1024L)
                                .addOnSuccessListener { bytes ->
                                    val sourceFile = java.io.File(storyContext.cacheDir, "story_source_${System.currentTimeMillis()}.jpg")
                                    sourceFile.writeBytes(bytes)
                                    val uploadUri = if (hasPhotoEdits) {
                                        createFilteredPhotoUri(
                                            storyContext, Uri.fromFile(sourceFile), selectedStoryFilter,
                                            storyBrightness, storyContrast, storySaturation
                                        )
                                    } else Uri.fromFile(sourceFile)
                                    if (uploadUri == null) {
                                        busy = false
                                        message = "Photo edit apply nahi ho paaya. Original photo try karein."
                                    } else uploadStoryFile(uploadUri)
                                }
                                .addOnFailureListener { e ->
                                    busy = false
                                    message = e.localizedMessage ?: "Profile/Cover photo load nahi ho paayi. Dobara try karein."
                                }
                        } else if (hasPhotoEdits) {
                            FirebaseStorage.getInstance().getReferenceFromUrl(selectedRemoteUrl)
                                .getBytes(20L * 1024L * 1024L)
                                .addOnSuccessListener { bytes ->
                                    val sourceFile = java.io.File(storyContext.cacheDir, "story_source_${System.currentTimeMillis()}.jpg")
                                    sourceFile.writeBytes(bytes)
                                    val edited = createFilteredPhotoUri(
                                        storyContext, Uri.fromFile(sourceFile), selectedStoryFilter,
                                        storyBrightness, storyContrast, storySaturation
                                    )
                                    if (edited == null) {
                                        busy = false
                                        message = "Photo edit apply nahi ho paaya. Original photo try karein."
                                    } else uploadStoryFile(edited)
                                }
                                .addOnFailureListener { e ->
                                    busy = false
                                    message = e.localizedMessage ?: "Profile media edit ke liye load nahi ho paayi."
                                }
                        } else saveStory(selectedRemoteUrl)
                    } else {
                        val sourceUri = selectedUri
                        if (sourceUri == null) { busy = false; return@Button }
                        if (hasPhotoEdits) {
                            val edited = createFilteredPhotoUri(
                                storyContext, sourceUri, selectedStoryFilter,
                                storyBrightness, storyContrast, storySaturation
                            )
                            if (edited == null) {
                                busy = false
                                message = "Photo edit apply nahi ho paaya. Original photo try karein."
                            } else uploadStoryFile(edited)
                        } else uploadStoryFile(sourceUri)
                    }
                }
            ) { Text(if (busy) "Uploading..." else if (publishAsReel) "Share Reel" else "Share story") }
        }
                }
            }
        }
    if (showTextStoryDialog) {
        AlertDialog(
            onDismissRequest = { showTextStoryDialog = false },
            title = { Text("Text story") },
            text = {
                OutlinedTextField(
                    value = textStoryValue,
                    onValueChange = { textStoryValue = it },
                    placeholder = { Text("What's on your mind?") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val text = textStoryValue.trim()
                    if (text.isNotEmpty()) {
                        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(android.graphics.Color.rgb(35, 73, 150))
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.WHITE
                            textSize = 68f
                            textAlign = Paint.Align.CENTER
                            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                        }
                        val lines = text.chunked(24)
                        val lineHeight = 90f
                        val startY = 960f - (lines.size - 1) * lineHeight / 2f
                        lines.forEachIndexed { index, line -> canvas.drawText(line, 540f, startY + index * lineHeight, paint) }
                        val file = java.io.File(storyContext.cacheDir, "story_text_${System.currentTimeMillis()}.jpg")
                        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                        bitmap.recycle()
                        selectedUri = Uri.fromFile(file)
                        selectedRemoteUrl = ""
                        mediaType = "image"
                        showSourceChooser = false
                        showTextStoryDialog = false
                    }
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showTextStoryDialog = false }) { Text("Cancel") } }
        )
    }

    if (showProfileMedia) {
        val visibleItems = profileMedia.filter {
            profileMediaFilter == "All" ||
                (profileMediaFilter == "Photos" && it["type"] == "image") ||
                (profileMediaFilter == "Reels" && it["type"] == "video")
        }
        AlertDialog(
            onDismissRequest = { showProfileMedia = false; showSourceChooser = true },
            title = { Text("Choose from PPA Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("All", "Photos", "Reels").forEach { filter ->
                            FilterChip(
                                selected = profileMediaFilter == filter,
                                onClick = { profileMediaFilter = filter },
                                label = { Text(filter) }
                            )
                        }
                    }
                    when {
                        profileMediaLoading -> Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        visibleItems.isEmpty() -> Text("Is section mein abhi koi photo ya reel nahi hai.")
                        else -> LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(visibleItems.size) { index ->
                                val item = visibleItems[index]
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        selectedRemoteUrl = item["url"].orEmpty()
                                        mediaType = item["type"].orEmpty()
                                        selectedStoryFilter = "Original"
                                        storyBrightness = 0f; storyContrast = 1f; storySaturation = 1f
                                        selectedUri = null
                                        showProfileMedia = false
                                        showSourceChooser = false
                                        message = ""
                                    }.padding(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = item["url"],
                                        contentDescription = item["title"],
                                        modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.small),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item["title"].orEmpty(), fontWeight = FontWeight.SemiBold)
                                        Text(item["source"].orEmpty(), style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Default.AddCircle, contentDescription = "Select for story", tint = RoyalBlue)
                                }
                            }
                        }
                    }
                    if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton(onClick = { showProfileMedia = false; showSourceChooser = true }) { Text("Back") } }
        )
    }
}


@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
private fun FeedPostPhotoItem(
    postId: String,
    storagePath: String,
    index: Int,
    modifier: Modifier = Modifier.fillMaxWidth(),
    contentScale: ContentScale = ContentScale.Fit
) {
    val secureUrl = rememberSecureMediaUrl("post", postId, storagePath, "")
    Box(
        modifier.background(Color.Black.copy(alpha = 0.04f)),
        contentAlignment = Alignment.Center
    ) {
        when {
            secureUrl.startsWith("MEDIA_ERROR:") -> Text(
                "Photo ${index + 1} could not load: " + secureUrl.removePrefix("MEDIA_ERROR:"),
                modifier = Modifier.padding(12.dp),
                color = MaterialTheme.colorScheme.error
            )
            secureUrl.isBlank() -> Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> AsyncImage(
                model = secureUrl,
                contentDescription = "Post photo ${index + 1}",
                modifier = if (contentScale == ContentScale.Crop) Modifier.fillMaxSize()
                    else Modifier.fillMaxWidth().wrapContentHeight(),
                contentScale = contentScale
            )
        }
    }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
fun FeedPostCard(post: FeedPost, currentUid: String, onOpenAuthorProfile: () -> Unit = {}, onOpenReel: () -> Unit = {},
    onHidePost: () -> Unit = {}, onCommentsClick: () -> Unit) {
    var liked by remember(post.id, currentUid) { mutableStateOf(false) }
    var selectedReaction by remember(post.id, currentUid) { mutableStateOf("") }
    var showReactionPicker by remember(post.id, currentUid) { mutableStateOf(false) }
    var likeCount by remember(post.id) { mutableIntStateOf(0) }
    var commentCount by remember(post.id) { mutableIntStateOf(0) }
    var actionBusy by remember(post.id) { mutableStateOf(false) }
    var friendState by remember(post.uid, currentUid) { mutableStateOf("Add Friend") }
    var friendBusy by remember(post.uid, currentUid) { mutableStateOf(false) }
    var friendMessage by remember(post.uid, currentUid) { mutableStateOf("") }
    var postMenuExpanded by remember(post.id) { mutableStateOf(false) }
    var showPhotoViewer by remember(post.id) { mutableStateOf(false) }
    var showMultiPhotoViewer by remember(post.id) { mutableStateOf(false) }
    var showLikesDialog by remember(post.id) { mutableStateOf(false) }
    var feedNotice by remember(post.id) { mutableStateOf("") }
    val db = remember { FirebaseFirestore.getInstance() }
    val postPhotoPaths = post.mediaPaths.ifEmpty {
        listOfNotNull(post.storagePath.takeIf { it.isNotBlank() })
    }.distinct()
    val secureMediaUrl = rememberSecureMediaUrl(
        if (post.postType == "reel") "reel" else "post", post.id, post.storagePath, post.mediaUrl
    )

    DisposableEffect(post.uid, currentUid) {
        if (post.uid == currentUid) return@DisposableEffect onDispose { }
        val friendRef = db.collection("friends").document(currentUid).collection("list").document(post.uid)
        val sentRef = db.collection("friendRequests").document("${currentUid}_${post.uid}")
        val receivedRef = db.collection("friendRequests").document("${post.uid}_${currentUid}")
        val friendListener = friendRef.addSnapshotListener { snap, _ ->
            if (snap?.exists() == true) friendState = "Friends"
        }
        val sentListener = sentRef.addSnapshotListener { snap, _ ->
            if (snap?.getString("status") == "pending") friendState = "Requested"
            else if (snap?.getString("status") == "accepted") friendState = "Friends"
            else if (friendState != "Friends") friendState = "Add Friend"
        }
        val receivedListener = receivedRef.addSnapshotListener { snap, _ ->
            if (snap?.getString("status") == "pending" && friendState != "Friends") friendState = "Respond"
        }
        onDispose { friendListener.remove(); sentListener.remove(); receivedListener.remove() }
    }

    DisposableEffect(post.id, currentUid) {
        val likesRef = db.collection("posts").document(post.id).collection("likes")
        val likeListener = likesRef.addSnapshotListener { snapshot, _ ->
            if (snapshot != null) {
                likeCount = snapshot.size()
                val myLike = snapshot.documents.firstOrNull { it.id == currentUid }
                liked = myLike != null
                selectedReaction = myLike?.getString("reaction") ?: if (myLike != null) "👍" else ""
            }
        }
        val commentsListener = db.collection("posts").document(post.id).collection("comments")
            .addSnapshotListener { snapshot, _ -> if (snapshot != null) commentCount = snapshot.size() }
        onDispose { likeListener.remove(); commentsListener.remove() }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface)) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onOpenAuthorProfile)) {
                    UserProfileAvatar(post.uid, 38.dp)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = androidx.compose.ui.text.buildAnnotatedString {
                            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold))
                            append(post.authorName)
                            pop()
                            val statusText = listOf(post.statusLabel, post.statusDetail)
                                .filter { it.isNotBlank() }.joinToString(" ")
                            if (statusText.isNotBlank()) {
                                append(" — ")
                                if (post.statusEmoji.isNotBlank()) append(post.statusEmoji + " ")
                                append(statusText)
                            }
                            if (post.location.isNotBlank()) {
                                append(" — 📍 ")
                                append(post.location)
                            }
                        },
                        modifier = Modifier.clickable(onClick = onOpenAuthorProfile),
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (post.createdAt != null) Text(
                        formatFeedPostTime(post.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (post.uid != currentUid && post.postType == "reel") {
                    OutlinedButton(onClick = onOpenAuthorProfile, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Text("Follow")
                    }
                } else if (post.uid != currentUid && friendState != "Friends") {
                    OutlinedButton(
                        enabled = !friendBusy && friendState in listOf("Add Friend", "Respond", "Requested"),
                        onClick = {
                            friendBusy = true
                            if (friendState == "Requested") {
                                cancelFriendRequestSafely(db, currentUid, post.uid) { ok, detail ->
                                    friendState = if (ok) "Add Friend" else "Requested"
                                    friendMessage = detail
                                    friendBusy = false
                                }
                            } else if (friendState == "Respond") {
                                acceptFriendRequestSafely(db, currentUid, post.uid, "PPA Talk user", post.authorName) { ok, detail ->
                                    friendState = if (ok) "Friends" else "Respond"
                                    friendMessage = detail
                                    friendBusy = false
                                }
                            } else {
                                db.collection("publicProfiles").document(currentUid).get()
                                    .addOnSuccessListener { profile ->
                                        sendFriendRequestSafely(db, currentUid, post.uid,
                                            profile.getString("displayName") ?: "PPA Talk user", post.authorName) { ok, detail ->
                                            if (ok) friendState = "Requested"
                                            friendMessage = detail
                                            friendBusy = false
                                        }
                                    }.addOnFailureListener { error ->
                                        friendMessage = error.localizedMessage ?: "Could not load your profile"
                                        friendBusy = false
                                    }
                            }
                        }
                    ) {
                        if (friendBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text(when (friendState) {
                            "Requested" -> "Cancel Request"
                            "Friends" -> "Friends"
                            "Respond" -> "Accept"
                            else -> "Add Friend"
                        })
                    }
                }
                Box {
                    IconButton(onClick = { postMenuExpanded = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Post options") }
                    DropdownMenu(expanded = postMenuExpanded, onDismissRequest = { postMenuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Interested") }, leadingIcon = { Icon(Icons.Default.AddCircleOutline, null) },
                            onClick = { postMenuExpanded = false; feedNotice = "We'll show you more posts like this." })
                        DropdownMenuItem(text = { Text("Not interested") }, leadingIcon = { Icon(Icons.Default.RemoveCircleOutline, null) },
                            onClick = { postMenuExpanded = false; onHidePost() })
                        DropdownMenuItem(text = { Text(if (post.postType == "reel") "Save reel" else "Save post") },
                            leadingIcon = { Icon(Icons.Default.BookmarkBorder, null) },
                            onClick = {
                                postMenuExpanded = false
                                db.collection("users").document(currentUid).collection("savedPosts").document(post.id)
                                    .set(mapOf("postId" to post.id, "ownerUid" to post.uid,
                                        "savedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                                    .addOnSuccessListener { feedNotice = "Saved." }
                                    .addOnFailureListener { feedNotice = it.localizedMessage ?: "Save failed. Rules update required." }
                            })
                        DropdownMenuItem(text = { Text("Report post or reel") }, leadingIcon = { Icon(Icons.Default.Report, null) },
                            onClick = {
                                postMenuExpanded = false
                                db.collection("postReports").add(mapOf("postId" to post.id, "postOwnerUid" to post.uid,
                                    "reporterUid" to currentUid, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                                    .addOnSuccessListener { feedNotice = "Report submitted." }
                                    .addOnFailureListener { feedNotice = it.localizedMessage ?: "Report failed. Rules update required." }
                            })
                    }
                }
                IconButton(onClick = onHidePost) { Icon(Icons.Default.Close, contentDescription = "Hide post from my feed") }
            }
            if (friendMessage.isNotBlank()) Text(friendMessage, modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary)
            if (feedNotice.isNotBlank()) Text(feedNotice, modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            if (post.text.isNotBlank()) {
                if (post.textBackgroundStyle.isNotBlank()) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).aspectRatio(0.8f)
                        .clip(RoundedCornerShape(16.dp)).padding(22.dp), contentAlignment = Alignment.Center) {
                        PpaStyleTileBackground(post.textBackgroundStyle, Modifier.matchParentSize().clip(RoundedCornerShape(16.dp)))
                        Text(post.text, color = if (post.textFontColor == "AUTO") Color.White else runCatching { Color(android.graphics.Color.parseColor("#" + post.textFontColor)) }.getOrDefault(Color.White),
                            modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = when (post.textFontFamily) {
                                    "Serif" -> androidx.compose.ui.text.font.FontFamily.Serif
                                    "Monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
                                    "Cursive" -> androidx.compose.ui.text.font.FontFamily.Cursive
                                    else -> androidx.compose.ui.text.font.FontFamily.SansSerif
                                },
                                fontSize = if (post.textSizeStyle == "Large") 26.sp else 18.sp,
                                fontStyle = if (post.textItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                                fontWeight = if (post.textBold) FontWeight.Bold else FontWeight.SemiBold,
                                shadow = if (post.textShadowColor == "00000000") null else androidx.compose.ui.graphics.Shadow(
                                    color = runCatching { Color(android.graphics.Color.parseColor("#" + post.textShadowColor)) }.getOrDefault(Color.Black),
                                    offset = androidx.compose.ui.geometry.Offset(1.5f, 2f), blurRadius = 5f)
                            ))
                    }
                } else Text(post.text, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    color = if (post.textFontColor == "AUTO") MaterialTheme.colorScheme.onSurface else runCatching { Color(android.graphics.Color.parseColor("#" + post.textFontColor)) }.getOrDefault(MaterialTheme.colorScheme.onSurface),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = when (post.textFontFamily) {
                            "Serif" -> androidx.compose.ui.text.font.FontFamily.Serif
                            "Monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
                            "Cursive" -> androidx.compose.ui.text.font.FontFamily.Cursive
                            else -> androidx.compose.ui.text.font.FontFamily.SansSerif
                        },
                        fontSize = if (post.textSizeStyle == "Large") 26.sp else 18.sp,
                        fontWeight = if (post.textBold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (post.textItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                        shadow = if (post.textShadowColor == "00000000") null else androidx.compose.ui.graphics.Shadow(
                            color = runCatching { Color(android.graphics.Color.parseColor("#" + post.textShadowColor)) }.getOrDefault(Color.Black),
                            offset = androidx.compose.ui.geometry.Offset(1.5f, 2f), blurRadius = 5f)
                    ))
            }
            // Multi-photo posts resolve each owned Storage path independently.
            if (postPhotoPaths.isNotEmpty() && (post.mediaType == "image" || post.mediaType == "gif")) {
                Spacer(Modifier.height(10.dp))
                if (postPhotoPaths.size == 1) {
                    if (secureMediaUrl.startsWith("MEDIA_ERROR:")) {
                        Text("Photo could not load: " + secureMediaUrl.removePrefix("MEDIA_ERROR:"),
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            color = MaterialTheme.colorScheme.error)
                    } else if (secureMediaUrl.isBlank()) {
                        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        AsyncImage(
                            model = secureMediaUrl,
                            contentDescription = if (post.mediaType == "gif") "Animated GIF" else "Open post photo full screen",
                            modifier = Modifier.fillMaxWidth().wrapContentHeight()
                                .clickable { showPhotoViewer = true },
                            contentScale = ContentScale.Fit
                        )
                    }
                } else {
                    val uniquePhotoPaths = postPhotoPaths.distinct()
                    val previewPaths = uniquePhotoPaths.take(4)
                    Column(
                        Modifier.fillMaxWidth().clickable { showMultiPhotoViewer = true },
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        previewPaths.chunked(2).forEachIndexed { rowIndex, rowPaths ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                rowPaths.forEachIndexed { columnIndex, path ->
                                    val photoIndex = rowIndex * 2 + columnIndex
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f)
                                            .clip(RoundedCornerShape(2.dp))
                                    ) {
                                        FeedPostPhotoItem(
                                            post.id,
                                            path,
                                            photoIndex,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                        if (photoIndex == 3 && uniquePhotoPaths.size > 4) {
                                            Box(
                                                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    "+${uniquePhotoPaths.size - 4}",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.headlineMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                if (rowPaths.size == 1) Spacer(Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }
            } else if ((post.mediaUrl.isNotBlank() || post.storagePath.isNotBlank()) && (post.mediaType == "video" || post.postType == "reel")) {
                Spacer(Modifier.height(8.dp))
                var reelMuted by remember(post.id) { mutableStateOf(true) }
                var inlineVideoError by remember(post.id) { mutableStateOf("") }
                var inlineVideoLoading by remember(post.id) { mutableStateOf(true) }
                var inlineVideoAspectRatio by remember(post.id) { mutableFloatStateOf(9f / 16f) }
                val inlineVideoContext = LocalContext.current
                val inlinePlayer = remember(post.id) {
                    androidx.media3.exoplayer.ExoPlayer.Builder(inlineVideoContext).build().apply {
                        repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
                        volume = 0f
                    }
                }
                DisposableEffect(inlinePlayer) {
                    val listener = object : androidx.media3.common.Player.Listener {
                        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                            if (videoSize.width > 0 && videoSize.height > 0) {
                                val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                                if (ratio.isFinite() && ratio in 0.35f..2.4f) inlineVideoAspectRatio = ratio
                            }
                        }
                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            inlineVideoLoading = false
                            inlineVideoError = error.localizedMessage ?: error.errorCodeName
                            android.util.Log.e("PpaInlineVideo", "Inline video playback error", error)
                        }
                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == androidx.media3.common.Player.STATE_READY) {
                                inlineVideoLoading = false
                                inlineVideoError = ""
                            } else if (state == androidx.media3.common.Player.STATE_BUFFERING) inlineVideoLoading = true
                        }
                    }
                    inlinePlayer.addListener(listener)
                    onDispose { inlinePlayer.removeListener(listener); inlinePlayer.release() }
                }
                LaunchedEffect(inlinePlayer, secureMediaUrl) {
                    inlineVideoError = ""
                    inlineVideoLoading = true
                    inlinePlayer.stop()
                    inlinePlayer.clearMediaItems()
                    when {
                        secureMediaUrl.startsWith("MEDIA_ERROR:") -> {
                            inlineVideoLoading = false
                            inlineVideoError = secureMediaUrl.removePrefix("MEDIA_ERROR:")
                        }
                        secureMediaUrl.isBlank() -> inlineVideoLoading = true
                        secureMediaUrl.startsWith("https://") || secureMediaUrl.startsWith("http://") -> {
                            inlinePlayer.setMediaItem(androidx.media3.common.MediaItem.fromUri(secureMediaUrl))
                            inlinePlayer.prepare()
                            inlinePlayer.playWhenReady = true
                        }
                        else -> { inlineVideoLoading = false; inlineVideoError = "Invalid video URL." }
                    }
                }
                Box(Modifier.fillMaxWidth().aspectRatio(inlineVideoAspectRatio).background(Color.Black)
                    .clickable(enabled = post.postType == "reel") {
                        inlinePlayer.pause()
                        onOpenReel()
                    }) {
                    AndroidView(
                        factory = { viewContext ->
                            androidx.media3.ui.PlayerView(viewContext).apply {
                                player = inlinePlayer
                                useController = false
                                // The container follows the video aspect ratio, so FIT fills it without black bars or cropping.
                                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        update = { view -> view.player = inlinePlayer },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (inlineVideoLoading && inlineVideoError.isBlank()) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                    if (inlineVideoError.isNotBlank()) {
                        Text("Video unavailable: $inlineVideoError", color = Color.White,
                            modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.9f)
                                .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(10.dp)).padding(12.dp))
                    }
                    IconButton(
                        onClick = {
                            reelMuted = !reelMuted
                            inlinePlayer.volume = if (reelMuted) 0f else 1f
                        },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(if (reelMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = if (reelMuted) "Unmute reel" else "Mute reel", tint = Color.White)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (showReactionPicker) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("👍" to "Like", "❤️" to "Love", "😂" to "Haha", "😢" to "Sad", "😡" to "Angry").forEach { (emoji, label) ->
                        TextButton(
                            enabled = !actionBusy,
                            onClick = {
                                actionBusy = true
                                val ref = db.collection("posts").document(post.id).collection("likes").document(currentUid)
                                if (selectedReaction == emoji) {
                                    ref.delete().addOnCompleteListener { actionBusy = false; showReactionPicker = false }
                                } else {
                                    ref.set(
                                        mapOf(
                                            "uid" to currentUid,
                                            "reaction" to emoji,
                                            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                        )
                                    ).addOnCompleteListener { actionBusy = false; showReactionPicker = false }
                                }
                            }
                        ) {
                            Text(emoji, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !actionBusy, onClick = { showReactionPicker = !showReactionPicker }) {
                        if (liked) {
                            Text(selectedReaction.ifBlank { "👍" }, style = MaterialTheme.typography.titleLarge)
                        } else {
                            Icon(Icons.Outlined.ThumbUp, contentDescription = "Like", tint = Color.Black)
                        }
                    }
                    Text(
                        likeCount.toString(),
                        modifier = Modifier.clickable { showLikesDialog = true },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCommentsClick) {
                        Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "Comments", tint = Color.Black)
                    }
                    Text(
                        commentCount.toString(),
                        modifier = Modifier.clickable(onClick = onCommentsClick),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Spacer(Modifier.width(22.dp))
                val context = LocalContext.current
                IconButton(onClick = {
                    val shareText = if (secureMediaUrl.isBlank()) post.text else post.text + "\\n" + secureMediaUrl
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share PPA Talk post"))
                }) {
                    Icon(Icons.Outlined.Reply, contentDescription = "Share", tint = Color.Black, modifier = Modifier.graphicsLayer(scaleX = -1f))
                }
                IconButton(onClick = {
                    db.collection("users").document(currentUid).collection("savedPosts").document(post.id)
                        .set(mapOf("postId" to post.id, "ownerUid" to post.uid,
                            "savedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                        .addOnSuccessListener { feedNotice = "Saved." }
                        .addOnFailureListener { feedNotice = it.localizedMessage ?: "Save failed." }
                }) {
                    Icon(Icons.Default.BookmarkBorder, contentDescription = "Save reel or post", tint = Color.Black)
                }
                Spacer(Modifier.weight(1f))
                if (post.uid == currentUid) {
                    IconButton(
                        onClick = { db.collection("posts").document(post.id).delete() }
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete post", tint = Color.Black)
                    }
                }
            }
        }
    }
    if (showLikesDialog) PostLikesDialog(post, onDismiss = { showLikesDialog = false })
    if (showMultiPhotoViewer) {
        val viewerContext = LocalContext.current
        Dialog(
            onDismissRequest = { showMultiPhotoViewer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showMultiPhotoViewer = false }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Close multi-photo post")
                            }
                            Column(Modifier.weight(1f)) {
                                Text("${post.authorName}'s post", fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text("${postPhotoPaths.size} photos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (post.text.isNotBlank()) {
                            Text(
                                post.text,
                                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        HorizontalDivider()
                    }
                    items(postPhotoPaths.size) { photoIndex ->
                        val path = postPhotoPaths[photoIndex]
                        Column(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            FeedPostPhotoItem(
                                post.id,
                                path,
                                photoIndex,
                                modifier = Modifier.fillMaxWidth().background(Color.Black),
                                contentScale = ContentScale.Fit
                            )
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(enabled = !actionBusy, onClick = {
                                    actionBusy = true
                                    val likeRef = db.collection("posts").document(post.id)
                                        .collection("likes").document(currentUid)
                                    if (liked) {
                                        likeRef.delete().addOnCompleteListener { actionBusy = false }
                                    } else {
                                        likeRef.set(
                                            mapOf(
                                                "uid" to currentUid,
                                                "reaction" to "👍",
                                                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                            )
                                        ).addOnCompleteListener { actionBusy = false }
                                    }
                                }) {
                                    if (liked) Text(selectedReaction.ifBlank { "👍" }, style = MaterialTheme.typography.titleLarge)
                                    else Icon(Icons.Outlined.ThumbUp, contentDescription = "Like", tint = Color.Black)
                                }
                                Text(likeCount.toString(), style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.width(14.dp))
                                IconButton(onClick = onCommentsClick) {
                                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "Comments", tint = Color.Black)
                                }
                                Text(commentCount.toString(), style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.width(18.dp))
                                IconButton(onClick = {
                                    val shareText = buildString {
                                        if (post.text.isNotBlank()) append(post.text).append("\n")
                                        append("PPA CONNECT · ${postPhotoPaths.size} photos")
                                    }
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    viewerContext.startActivity(Intent.createChooser(shareIntent, "Share PPA CONNECT post"))
                                }) {
                                    Icon(Icons.Outlined.Reply, contentDescription = "Share", tint = Color.Black,
                                        modifier = Modifier.graphicsLayer(scaleX = -1f))
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "${photoIndex + 1}/${postPhotoPaths.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
    if (showPhotoViewer && post.mediaUrl.isNotBlank() && (post.mediaType == "image" || post.mediaType == "gif")) {
        Dialog(
            onDismissRequest = { showPhotoViewer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = secureMediaUrl,
                    contentDescription = "Full-screen post photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
                IconButton(
                    onClick = { showPhotoViewer = false },
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close photo", tint = Color.White)
                }
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.78f)).padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserProfileAvatar(post.uid, 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = post.authorName,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}


@Composable
fun PostLikesDialog(post: FeedPost, onDismiss: () -> Unit) {
    var likers by remember(post.id) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loading by remember(post.id) { mutableStateOf(true) }
    DisposableEffect(post.id) {
        val db = FirebaseFirestore.getInstance()
        val registration = db.collection("posts").document(post.id).collection("likes").addSnapshotListener { snapshot, _ ->
            if (snapshot != null) {
                val ids = snapshot.documents.map { it.getString("uid").orEmpty().ifBlank { it.id } }.distinct()
                if (ids.isEmpty()) { likers = emptyList(); loading = false }
                else {
                    val profiles = mutableListOf<Pair<String, String>>()
                    var completed = 0
                    ids.forEach { uid ->
                        db.collection("profileDirectory").document(uid).get().addOnSuccessListener { profile ->
                            profiles.add((profile.getString("displayName") ?: "PPA Talk user") to profile.getString("photoUrl").orEmpty())
                        }.addOnCompleteListener {
                            completed++
                            if (completed == ids.size) { likers = profiles.toList(); loading = false }
                        }
                    }
                }
            }
        }
        onDispose { registration.remove() }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("People who reacted") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                if (loading) CircularProgressIndicator()
                else if (likers.isEmpty()) Text("No reactions yet.")
                else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(likers) { (name, photo) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (photo.isNotBlank()) AsyncImage(model = photo, contentDescription = null,
                                modifier = Modifier.size(38.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                            else Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.width(10.dp)); Text(name, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f)); Text("👍", color = RoyalBlue)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}

@Composable
private fun UserProfileAvatar(uid: String, size: Dp = 36.dp) {
    var publicPhotoUrl by remember(uid) { mutableStateOf("") }
    var directoryPhotoUrl by remember(uid) { mutableStateOf("") }
    var friendPhotoUrl by remember(uid) { mutableStateOf("") }
    var ownPhotoUrl by remember(uid) { mutableStateOf("") }
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

    // Use the display image, not the protected original. Avatar images are small
    // public display derivatives; the secure original resolver is reserved for
    // opening full-resolution media and can legitimately reject a private profile.
    val photoUrl = if (uid == currentUid) {
        ownPhotoUrl.ifBlank { publicPhotoUrl.ifBlank { directoryPhotoUrl } }
    } else {
        publicPhotoUrl.ifBlank { friendPhotoUrl.ifBlank { directoryPhotoUrl } }
    }

    DisposableEffect(uid, currentUid) {
        if (uid.isBlank()) return@DisposableEffect onDispose { }
        val db = FirebaseFirestore.getInstance()
        val registrations = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()

        fun resolveDisplayPhoto(displayUrl: String, target: (String) -> Unit) {
            if (displayUrl.isBlank()) {
                target("")
                return
            }
            val path = firebaseStorageObjectPath(displayUrl).orEmpty()
            val isDisplayObject = path.startsWith("profile_photos/$uid/") &&
                !path.substringAfterLast('/').startsWith("original_")
            if (isDisplayObject) {
                FirebaseStorage.getInstance().reference.child(path).downloadUrl
                    .addOnSuccessListener { target(it.toString()) }
                    .addOnFailureListener { error ->
                        android.util.Log.w("PpaProfileAvatar", "Display avatar URL refresh failed for $uid", error)
                        // Retain the stored URL as a fallback for legacy records.
                        target(displayUrl)
                    }
            } else {
                target(displayUrl)
            }
        }

        fun readPhoto(snapshot: com.google.firebase.firestore.DocumentSnapshot?, target: (String) -> Unit) {
            resolveDisplayPhoto(snapshot?.getString("photoUrl").orEmpty(), target)
        }

        registrations += db.collection("publicProfiles").document(uid).addSnapshotListener { snap, error ->
            if (error != null) android.util.Log.d("PpaProfileAvatar", "Public profile not readable for $uid: ${error.code}")
            if (snap != null && snap.exists()) readPhoto(snap) { publicPhotoUrl = it }
        }
        registrations += db.collection("profileDirectory").document(uid).addSnapshotListener { snap, error ->
            if (error != null) android.util.Log.d("PpaProfileAvatar", "Directory profile not readable for $uid: ${error.code}")
            if (snap != null && snap.exists()) readPhoto(snap) { directoryPhotoUrl = it }
        }
        if (currentUid.isNotBlank() && uid != currentUid) {
            registrations += db.collection("friends").document(currentUid)
                .collection("list").document(uid).addSnapshotListener { snap, error ->
                    if (error != null) android.util.Log.d("PpaProfileAvatar", "Friend avatar not readable for $uid: ${error.code}")
                    if (snap != null && snap.exists()) readPhoto(snap) { friendPhotoUrl = it }
                }
        }
        if (uid == currentUid) {
            registrations += db.collection("users").document(uid).addSnapshotListener { snap, error ->
                if (error != null) android.util.Log.w("PpaProfileAvatar", "Own avatar not readable", error)
                if (snap != null && snap.exists()) readPhoto(snap) { ownPhotoUrl = it }
            }
            FirebaseAuth.getInstance().currentUser?.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.let {
                ownPhotoUrl = it
            }
        }
        onDispose { registrations.forEach { it.remove() } }
    }

    val resolvedPhotoUrl = rememberProfileDisplayUrl(photoUrl)
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        // Keep a fallback icon underneath the image so failed/expired URLs never
        // leave a blank avatar circle.
        Icon(Icons.Default.AccountCircle, contentDescription = "User profile",
            tint = RoyalBlue, modifier = Modifier.fillMaxSize())
        if (resolvedPhotoUrl.isNotBlank()) {
            AsyncImage(
                model = resolvedPhotoUrl,
                contentDescription = "User profile photo",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop,
                onError = { state ->
                    android.util.Log.w("PpaProfileAvatar", "Avatar image load failed for $uid", state.result.throwable)
                }
            )
        }
    }
}

@Composable
fun PostCommentsDialog(post: FeedPost, currentUid: String, onDismiss: () -> Unit) {
    val commentReactionContext = LocalContext.current
    var comments by remember(post.id) { mutableStateOf<List<FeedComment>>(emptyList()) }
    var commentText by remember(post.id) { mutableStateOf("") }
    var replyTo by remember(post.id) { mutableStateOf<FeedComment?>(null) }
    var sending by remember(post.id) { mutableStateOf(false) }
    var sendError by remember(post.id) { mutableStateOf("") }
    var currentName by remember(currentUid) { mutableStateOf("PPA Talk user") }
    var currentPhoto by remember(currentUid) { mutableStateOf("") }
    var sortNewest by remember(post.id) { mutableStateOf(false) }
    var sortMenu by remember(post.id) { mutableStateOf(false) }
    var likes by remember(post.id) { mutableIntStateOf(0) }
    val db = remember { FirebaseFirestore.getInstance() }
    DisposableEffect(post.id) {
        val commentsReg = db.collection("posts").document(post.id).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING).addSnapshotListener { snapshot, _ ->
                if (snapshot != null) comments = snapshot.documents.map { doc ->
                    FeedComment(doc.id, doc.getString("uid") ?: "", doc.getString("authorName") ?: "PPA Talk user",
                        doc.getString("text") ?: "", doc.getString("parentId") ?: "", doc.getTimestamp("createdAt")?.toDate())
                }
            }
        val likesReg = db.collection("posts").document(post.id).collection("likes")
            .addSnapshotListener { snapshot, _ -> if (snapshot != null) likes = snapshot.size() }
        onDispose { commentsReg.remove(); likesReg.remove() }
    }
    LaunchedEffect(currentUid) {
        db.collection("publicProfiles").document(currentUid).get().addOnSuccessListener {
            currentName = it.getString("displayName") ?: currentName
            currentPhoto = it.getString("photoUrl").orEmpty()
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("👍 $likes", color = RoyalBlue, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Text("Comments", style = MaterialTheme.typography.titleMedium)
                }
                HorizontalDivider()
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(Modifier.clickable { sortMenu = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (sortNewest) "Newest" else "Most relevant", fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Sort")
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        DropdownMenuItem(text = { Text("Most relevant") }, onClick = { sortNewest = false; sortMenu = false })
                        DropdownMenuItem(text = { Text("Newest") }, onClick = { sortNewest = true; sortMenu = false })
                    }
                }
                val topLevel = comments.filter { it.parentId.isBlank() }
                val ordered = if (sortNewest) topLevel.sortedByDescending { it.createdAt } else topLevel
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (ordered.isEmpty()) item { Text("No comments yet. Be the first to comment!") }
                    items(ordered, key = { it.id }) { comment ->
                        var authorPhoto by remember(comment.uid) { mutableStateOf("") }
                        var myCommentReaction by remember(comment.id, currentUid) { mutableStateOf("") }
                        DisposableEffect(comment.id, currentUid) {
                            val reactionReg = db.collection("posts").document(post.id).collection("comments")
                                .document(comment.id).collection("reactions").document(currentUid)
                                .addSnapshotListener { snap, _ -> myCommentReaction = snap?.getString("reaction").orEmpty() }
                            onDispose { reactionReg.remove() }
                        }
                        LaunchedEffect(comment.uid) {
                            db.collection("profileDirectory").document(comment.uid).get()
                                .addOnSuccessListener { authorPhoto = it.getString("photoUrl").orEmpty() }
                        }
                        Column {
                            Row(verticalAlignment = Alignment.Top) {
                                if (authorPhoto.isNotBlank()) AsyncImage(model = authorPhoto, contentDescription = null,
                                    modifier = Modifier.size(42.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                                else Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(42.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(comment.authorName, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(8.dp))
                                        Text(comment.createdAt?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(it) } ?: "",
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(comment.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { replyTo = comment }) { Text("Reply") }
                                        val count = comments.count { it.parentId == comment.id }
                                        if (count > 0) TextButton(onClick = { replyTo = comment }) {
                                            Text("View $count replies")
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(onClick = {
                                            val reactionRef = db.collection("posts").document(post.id).collection("comments").document(comment.id).collection("reactions").document(currentUid)
                                            if (myCommentReaction == "👍") reactionRef.delete()
                                            else reactionRef.set(mapOf("uid" to currentUid, "reaction" to "👍"))
                                                .addOnFailureListener { e -> Toast.makeText(commentReactionContext, "Like failed: ${e.localizedMessage ?: e.toString()}", Toast.LENGTH_LONG).show() }
                                        }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.ThumbUpOffAlt, contentDescription = "Like comment", tint = if (myCommentReaction == "👍") RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant) }
                                        IconButton(onClick = {
                                            val reactionRef = db.collection("posts").document(post.id).collection("comments").document(comment.id).collection("reactions").document(currentUid)
                                            if (myCommentReaction == "👎") reactionRef.delete()
                                            else reactionRef.set(mapOf("uid" to currentUid, "reaction" to "👎"))
                                                .addOnFailureListener { e -> Toast.makeText(commentReactionContext, "Dislike failed: ${e.localizedMessage ?: e.toString()}", Toast.LENGTH_LONG).show() }
                                        }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.ThumbDownOffAlt, contentDescription = "Dislike comment", tint = if (myCommentReaction == "👎") Orange else MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                }
                            }
                            comments.filter { it.parentId == comment.id }.forEach { reply ->
                                Row(Modifier.padding(start = 52.dp, top = 6.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Default.SubdirectoryArrowRight, contentDescription = null, tint = Orange)
                                    Spacer(Modifier.width(6.dp))
                                    UserProfileAvatar(reply.uid, 32.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(reply.authorName, fontWeight = FontWeight.SemiBold)
                                        Text(reply.text)
                                        TextButton(onClick = { replyTo = reply }) { Text("Reply") }
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("❤️", "🙌", "🔥", "👏", "😢", "😍", "😮", "😂").forEach { emoji ->
                        TextButton(onClick = { commentText += emoji }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                            Text(emoji, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                if (replyTo != null) {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        UserProfileAvatar(replyTo!!.uid, 26.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Replying to " + replyTo!!.authorName, modifier = Modifier.weight(1f), color = RoyalBlue)
                        TextButton(onClick = { replyTo = null }) { Text("Cancel") }
                    }
                }
                if (sendError.isNotBlank()) Text("Comment failed: $sendError", color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (currentPhoto.isNotBlank()) AsyncImage(model = currentPhoto, contentDescription = null,
                        modifier = Modifier.size(38.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    else Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(value = commentText, onValueChange = { commentText = it }, modifier = Modifier.weight(1f),
                        placeholder = { Text("Comment as $currentName") }, shape = CircleShape, maxLines = 3)
                    IconButton(enabled = !sending && commentText.isNotBlank() && commentText.trim().length <= 1000, onClick = {
                        sending = true
                        sendError = ""
                        val data = hashMapOf("uid" to currentUid, "authorName" to currentName, "text" to commentText.trim(),
                            "parentId" to (replyTo?.id ?: ""), "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                        db.collection("posts").document(post.id).collection("comments").add(data)
                            .addOnSuccessListener { commentText = ""; replyTo = null; sending = false }
                            .addOnFailureListener { error -> sending = false; sendError = error.localizedMessage ?: error.toString() }
                    }) { Icon(Icons.Default.Send, contentDescription = "Send comment", tint = RoyalBlue) }
                }
            }
        }
    }
}

private fun photoFilterMatrix(
    filter: String, brightness: Float = 0f, contrast: Float = 1f, saturation: Float = 1f
): FloatArray {
    val matrix = ColorMatrix()
    when (filter) {
        "Natural" -> matrix.setSaturation(1.08f)
        "Cinematic" -> matrix.set(floatArrayOf(1.12f,0f,0f,0f,3f, 0f,1.04f,0f,0f,0f, 0f,0f,0.92f,0f,5f, 0f,0f,0f,1f,0f))
        "Portrait" -> matrix.setSaturation(0.92f)
        "Vivid" -> matrix.setSaturation(1.35f)
        "Warm" -> matrix.set(floatArrayOf(1f,0f,0f,0f,18f, 0f,1f,0f,0f,5f, 0f,0f,1f,0f,-12f, 0f,0f,0f,1f,0f))
        "Cool" -> matrix.set(floatArrayOf(1f,0f,0f,0f,-10f, 0f,1f,0f,0f,3f, 0f,0f,1f,0f,16f, 0f,0f,0f,1f,0f))
        "B&W" -> matrix.setSaturation(0f)
        "Soft" -> matrix.setSaturation(0.78f)
        "Drama" -> matrix.set(floatArrayOf(1.18f,0f,0f,0f,-18f, 0f,1.18f,0f,0f,-18f, 0f,0f,1.18f,0f,-18f, 0f,0f,0f,1f,0f))
    }
    matrix.postConcat(ColorMatrix().apply { setSaturation(saturation) })
    val offset = 128f * (1f - contrast) + brightness * 255f
    matrix.postConcat(ColorMatrix(floatArrayOf(
        contrast,0f,0f,0f,offset, 0f,contrast,0f,0f,offset,
        0f,0f,contrast,0f,offset, 0f,0f,0f,1f,0f
    )))
    return matrix.array
}

private fun createFilteredPhotoUri(
    context: android.content.Context, source: Uri, filter: String,
    brightness: Float, contrast: Float, saturation: Float
): Uri? {
    return runCatching {
        val original = context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it) } ?: return null
        val output = Bitmap.createBitmap(original.width, original.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(photoFilterMatrix(filter, brightness, contrast, saturation)))
        }
        canvas.drawBitmap(original, 0f, 0f, paint)
        val file = java.io.File(context.cacheDir, "ppa_edited_" + System.currentTimeMillis() + ".jpg")
        file.outputStream().use { stream -> output.compress(Bitmap.CompressFormat.JPEG, 94, stream) }
        original.recycle()
        output.recycle()
        Uri.fromFile(file)
    }.getOrNull()
}

data class LocalGifItem(val uri: Uri, val title: String)

fun loadLocalGifs(context: android.content.Context): List<LocalGifItem> {
    val items = mutableListOf<LocalGifItem>()
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
    try {
        context.contentResolver.query(collection, projection, MediaStore.Images.Media.MIME_TYPE + "=?", arrayOf("image/gif"),
            MediaStore.Images.Media.DATE_ADDED + " DESC")?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(nameColumn) ?: "GIF"
                items.add(LocalGifItem(ContentUris.withAppendedId(collection, id), name))
            }
        }
    } catch (_: Exception) { }
    return items
}


@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostScreen(
    uid: String, displayName: String, email: String, modifier: Modifier = Modifier,
    initialPicker: String? = null, onPublished: () -> Unit = {}, onClose: () -> Unit = {},
    onReelUploadProgress: (String, Int) -> Unit = { _, _ -> }
) {
    var composerProfilePhotoUrl by remember(uid) { mutableStateOf("") }
    DisposableEffect(uid) {
        val db = FirebaseFirestore.getInstance()
        val directoryListener = db.collection("profileDirectory").document(uid).addSnapshotListener { s, _ ->
            s?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { composerProfilePhotoUrl = it }
        }
        val publicListener = db.collection("publicProfiles").document(uid).addSnapshotListener { s, _ ->
            s?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { composerProfilePhotoUrl = it }
        }
        val userListener = db.collection("users").document(uid).addSnapshotListener { s, _ ->
            s?.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { composerProfilePhotoUrl = it }
        }
        onDispose { directoryListener.remove(); publicListener.remove(); userListener.remove() }
    }
    var postText by remember { mutableStateOf("") }
    var showPostSettings by remember { mutableStateOf(false) }
    var postCommentAudience by remember { mutableStateOf("Public") }
    var postAudience by remember { mutableStateOf("Public") }
    var showPostAudienceDialog by remember { mutableStateOf(false) }
    var showCommentAudienceDialog by remember { mutableStateOf(false) }
    var schedulePost by remember { mutableStateOf(false) }
    var scheduledDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scheduledHour by remember { mutableIntStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) }
    var scheduledMinute by remember { mutableIntStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.MINUTE)) }
    var postBackgroundColor by remember { mutableStateOf<Color?>(null) }
    var postBackgroundStyle by remember { mutableStateOf("") }
    var showPostBackgroundPicker by remember { mutableStateOf(false) }
    var postTextBold by remember { mutableStateOf(false) }
    var postTextItalic by remember { mutableStateOf(false) }
    var postTextSize by remember { mutableStateOf("Normal") }
    var postFontFamily by remember { mutableStateOf("Sans") }
    var postFontColor by remember { mutableStateOf("AUTO") }
    var postFontShadowColor by remember { mutableStateOf("00000000") }
    var showTextFormatting by remember { mutableStateOf(false) }
    var showAddTextEditor by remember { mutableStateOf(false) }
    var selectedMedia by remember { mutableStateOf<Uri?>(null) }
    var mediaType by remember { mutableStateOf("") }
    var selectedPhotoFilter by remember { mutableStateOf("Original") }
    var selectedPhotoTool by remember { mutableStateOf("AI Studio") }
    var photoBrightness by remember { mutableFloatStateOf(0f) }
    var photoContrast by remember { mutableFloatStateOf(1f) }
    var photoSaturation by remember { mutableFloatStateOf(1f) }
    var showPostCropDialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }
    var showReelCreator by remember { mutableStateOf(false) }
    var videoMuted by remember { mutableStateOf(false) }
    var videoPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var reelStage by remember { mutableStateOf("editor") }
    var reelTool by remember { mutableStateOf("Edit") }
    var reelEffect by remember { mutableStateOf("Original") }
    var reelOverlayText by remember { mutableStateOf("") }
    var reelSticker by remember { mutableStateOf("") }
    var reelShareToStory by remember { mutableStateOf(false) }
    var reelAudience by remember { mutableStateOf("Public") }
    var reelLocation by remember { mutableStateOf("") }
    var reelTags by remember { mutableStateOf("") }
    var reelShareToGroups by remember { mutableStateOf(true) }
    var reelAiLabel by remember { mutableStateOf(false) }
    var reelBoost by remember { mutableStateOf(false) }
    var reelAffiliateLink by remember { mutableStateOf("") }
    var reelPlaylist by remember { mutableStateOf("") }
    var reelClosedCaptions by remember { mutableStateOf(true) }
    var reelSettingsExpanded by remember { mutableStateOf(false) }
    var reelSettingsNotice by remember { mutableStateOf("") }
    var showGifPicker by remember { mutableStateOf(false) }
    var showLiveEligibility by remember { mutableStateOf(false) }
    var showLiveCamera by remember { mutableStateOf(false) }
    var liveAccountAgeDays by remember { mutableIntStateOf(0) }
    var liveFollowerCount by remember { mutableIntStateOf(0) }
    var liveEligibilityLoading by remember { mutableStateOf(false) }
    var liveEligibilityError by remember { mutableStateOf("") }
    var gifSearch by remember { mutableStateOf("") }
    var localGifItems by remember { mutableStateOf<List<LocalGifItem>>(emptyList()) }
    var gifPickerLoading by remember { mutableStateOf(false) }
    var showTagPicker by remember { mutableStateOf(false) }
    var showFeelingPicker by remember { mutableStateOf(false) }
    var showShareToGroupsSettings by remember { mutableStateOf(false) }
    var shareGroupsEnabled by remember { mutableStateOf(true) }
    var shareGroupsFrequency by remember { mutableStateOf("ALWAYS") }
    DisposableEffect(uid) {
        val settingsRef = FirebaseFirestore.getInstance().collection("users").document(uid)
            .collection("settings").document("shareToGroups")
        val reg = settingsRef.addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                shareGroupsEnabled = snap.getBoolean("enabled") ?: true
                shareGroupsFrequency = snap.getString("frequency") ?: "ALWAYS"
                reelShareToGroups = shareGroupsEnabled
            }
        }
        onDispose { reg.remove() }
    }
    var feelingTab by remember { mutableStateOf("Feelings") }
    var feelingSearch by remember { mutableStateOf("") }
    var selectedFeeling by remember { mutableStateOf("") }
    var selectedStatusTag by remember { mutableStateOf<PpaStatusTag?>(null) }
    var showLocationPicker by remember { mutableStateOf(false) }
    var tagSearch by remember { mutableStateOf("") }
    var tagPickerTab by remember { mutableStateOf("Tag people") }
    var locationDraft by remember { mutableStateOf("") }
    var locationResults by remember { mutableStateOf<List<LocationSuggestion>>(emptyList()) }
    var locationSearching by remember { mutableStateOf(false) }
    var locationPermissionGranted by remember { mutableStateOf(false) }
    var locationLoading by remember { mutableStateOf(false) }
    var currentLocationSuggestion by remember { mutableStateOf<LocationSuggestion?>(null) }
    var recentLocationSuggestions by remember { mutableStateOf<List<LocationSuggestion>>(emptyList()) }
    var taggedFriendIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var taggedFriendNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var availableTagFriends by remember { mutableStateOf<List<PPAUser>>(emptyList()) }
    var availableTagGroups by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var selectedTagGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isReelComposer = initialPicker == "media" || initialPicker == "video"
    val context = LocalContext.current
    var deviceGalleryItems by remember { mutableStateOf<List<DeviceGalleryMedia>>(emptyList()) }
    var galleryPermissionGranted by remember { mutableStateOf(false) }
    var gallerySelectMultiple by remember { mutableStateOf(false) }
    var gallerySelectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedReelPhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedPostPhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedPostPhotoIndex by remember { mutableIntStateOf(0) }
    var reelPhotoDurationSeconds by remember { mutableIntStateOf(3) }
    var reelExporting by remember { mutableStateOf(false) }
    var reelExportError by remember { mutableStateOf("") }
    var savedReelDrafts by remember(uid) { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var showReelDraftPicker by remember { mutableStateOf(false) }
    var pendingReelDraftRestore by remember { mutableStateOf<Map<String, Any>?>(null) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationPermissionGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        galleryPermissionGranted = result.values.any { it }
        if (galleryPermissionGranted) deviceGalleryItems = runCatching { loadDeviceGallery(context) }.getOrDefault(emptyList())
    }
    val gifPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedMedia = uri
        mediaType = if (uri != null) "gif" else ""
        selectedPhotoFilter = "Original"
        message = ""
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        selectedPostPhotos = uris.distinct().take(10)
        selectedPostPhotoIndex = 0
        selectedMedia = selectedPostPhotos.firstOrNull()
        mediaType = if (selectedMedia == null) "" else "image"
        selectedPhotoFilter = "Original"
        selectedPhotoTool = "AI Studio"
        photoBrightness = 0f; photoContrast = 1f; photoSaturation = 1f
        message = ""
    }
    val addMorePhotosPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            selectedPostPhotos = (selectedPostPhotos + uris).distinct().take(10)
            selectedPostPhotoIndex = 0
            selectedMedia = selectedPostPhotos.firstOrNull()
            mediaType = if (selectedMedia == null) "" else "image"
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedMedia = uri
        mediaType = if (uri == null) "" else "video"
        selectedPhotoFilter = "Original"
        selectedPhotoTool = "Edit"
        photoBrightness = 0f; photoContrast = 1f; photoSaturation = 1f
        message = ""
    }
    val mixedMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedMedia = uri
        mediaType = if (uri == null) "" else {
            context.contentResolver.getType(uri)?.let { if (it.startsWith("video/")) "video" else "image" } ?: "image"
        }
        selectedPhotoFilter = "Original"
        selectedPhotoTool = if (mediaType == "video") "Edit" else "AI Studio"
        photoBrightness = 0f; photoContrast = 1f; photoSaturation = 1f
        message = ""
    }

    LaunchedEffect(initialPicker) {
        when (initialPicker) {
            "image" -> imagePicker.launch("image/*")
            "video" -> videoPicker.launch("video/*")
            "media" -> {
                val permissions = when {
                    Build.VERSION.SDK_INT >= 34 -> arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )
                    Build.VERSION.SDK_INT >= 33 -> arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO
                    )
                    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                val alreadyAllowed = permissions.any { context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
                if (alreadyAllowed) {
                    galleryPermissionGranted = true
                    deviceGalleryItems = runCatching { loadDeviceGallery(context) }.getOrDefault(emptyList())
                } else mediaPermissionLauncher.launch(permissions)
            }
        }
    }

    if (initialPicker == "media" && selectedMedia == null) {
        Dialog(
            onDismissRequest = onClose,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close gallery") }
                        Text("Create reel", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { message = "Reel settings" }) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("Camera", "Music", "Templates", "Drafts", "Green screen").forEach { action ->
                            Column(Modifier.width(76.dp).clickable {
                                message = when (action) {
                                    "Camera" -> "Camera capture will be available here soon."
                                    "Music" -> "Choose music after selecting a video."
                                    "Templates" -> "Reel templates are coming soon."
                                    "Drafts" -> {
                                        FirebaseFirestore.getInstance().collection("users").document(uid)
                                            .collection("reelDrafts").get()
                                            .addOnSuccessListener { snapshot ->
                                                savedReelDrafts = snapshot.documents.mapNotNull { doc -> doc.data?.plus("id" to doc.id) }
                                                showReelDraftPicker = true
                                            }
                                            .addOnFailureListener { message = "Could not load drafts: " + (it.localizedMessage ?: "Please try again.") }
                                        "Loading saved drafts…"
                                    }
                                    else -> "Green screen tools are coming soon."
                                }
                            }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(54.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center) {
                                    Icon(when (action) {
                                        "Camera" -> Icons.Default.CameraAlt
                                        "Music" -> Icons.Default.MusicNote
                                        "Templates" -> Icons.Default.LibraryAdd
                                        "Drafts" -> Icons.Default.Drafts
                                        else -> Icons.Default.Portrait
                                    }, contentDescription = action, modifier = Modifier.size(26.dp))
                                }
                                Text(action, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Gallery  ▾", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { gallerySelectMultiple = !gallerySelectMultiple }) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Collections, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (gallerySelectMultiple) "Cancel multiple" else "Select multiple",
                                    style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (!galleryPermissionGranted) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Allow access to photos and videos to create a Reel.")
                                Button(onClick = {
                                    val permissions = if (Build.VERSION.SDK_INT >= 34) arrayOf(
                                        Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
                                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                                    ) else if (Build.VERSION.SDK_INT >= 33) arrayOf(
                                        Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO
                                    ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                                    mediaPermissionLauncher.launch(permissions)
                                }) { Text("Allow gallery access") }
                            }
                        }
                    } else if (deviceGalleryItems.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No photos or videos found on this device.")
                        }
                    } else {
                        LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(1.dp), verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            items(deviceGalleryItems.size) { index ->
                                val item = deviceGalleryItems[index]
                                val chosen = gallerySelectedUris.contains(item.uri.toString())
                                Box(Modifier.fillMaxWidth().aspectRatio(0.78f).clickable {
                                    if (gallerySelectMultiple) {
                                        gallerySelectedUris = if (chosen) gallerySelectedUris - item.uri.toString()
                                            else gallerySelectedUris + item.uri.toString()
                                    } else {
                                        selectedMedia = item.uri
                                        mediaType = item.type
                                        reelStage = "editor"
                                    }
                                }) {
                                    AsyncImage(model = item.uri, contentDescription = "Gallery ${item.type}",
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    if (item.type == "video") {
                                        Row(Modifier.align(Alignment.BottomEnd).padding(5.dp)
                                            .clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = 0.65f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White,
                                                modifier = Modifier.size(14.dp))
                                            Text(String.format("%d:%02d", item.durationMs / 60000, (item.durationMs / 1000) % 60),
                                                color = Color.White, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (gallerySelectMultiple) {
                                        Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(25.dp)
                                            .clip(CircleShape).background(if (chosen) RoyalBlue else Color.Black.copy(alpha = 0.35f))
                                            .border(1.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                                            if (chosen) Icon(Icons.Default.Check, contentDescription = "Selected",
                                                tint = Color.White, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }
                            }
                        }
                        if (gallerySelectMultiple) {
                            Button(onClick = {
                                val first = deviceGalleryItems.firstOrNull { gallerySelectedUris.contains(it.uri.toString()) }
                                if (first != null) {
                                    val chosenItems = deviceGalleryItems.filter { gallerySelectedUris.contains(it.uri.toString()) }
                                    val photoItems = chosenItems.filter { it.type == "image" }.map { it.uri }
                                    if (photoItems.size >= 2 && chosenItems.size == photoItems.size) {
                                        selectedReelPhotos = photoItems
                                        selectedMedia = photoItems.first()
                                        mediaType = "image"
                                        reelStage = "editor"
                                        gallerySelectMultiple = false
                                        gallerySelectedUris = emptySet()
                                    } else {
                                        selectedMedia = first.uri
                                        mediaType = first.type
                                        selectedReelPhotos = emptyList()
                                        reelStage = "editor"
                                    }
                                }
                            }, enabled = gallerySelectedUris.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Text("Next (${gallerySelectedUris.size})")
                            }
                        }
                    }
                    if (message.isNotBlank()) Text(message, modifier = Modifier.padding(10.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (!showPostSettings) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    if (!busy) {
                        showPostSettings = false
                        showPostBackgroundPicker = false
                        showTextFormatting = false
                        showAddTextEditor = false
                        showTagPicker = false
                        showLocationPicker = false
                        onClose()
                    }
                },
                enabled = !busy
            ) { Icon(Icons.Default.Close, contentDescription = "Close post composer") }
            Text(if (mediaType == "video" || isReelComposer) {
                if (reelStage == "settings") "Reel Settings" else "Create Reel"
            } else "New post", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (mediaType == "video" && reelStage == "settings") {
                TextButton(onClick = { reelStage = "editor" }) { Text("Back") }
            } else {
                if (!isReelComposer) {
                    TextButton(onClick = { showReelCreator = true }, enabled = !busy) {
                        Icon(Icons.Default.PlayCircle, contentDescription = "Create Reel", tint = RoyalBlue)
                        Text("Reel", color = RoyalBlue)
                    }
                } else Spacer(Modifier.width(56.dp))
                TextButton(enabled = !busy && (postText.isNotBlank() || selectedMedia != null) && postText.trim().length <= 5000,
                    onClick = { if (mediaType == "video") reelStage = "settings" else showPostSettings = true }) {
                    Text(if (showPostSettings) "Share" else "Next", color = if (postText.isNotBlank() || selectedMedia != null) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.size(64.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                if (composerProfilePhotoUrl.isNotBlank()) {
                    AsyncImage(model = composerProfilePhotoUrl, contentDescription = "Your profile photo",
                        modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                } else {
                    Icon(Icons.Default.AccountCircle, contentDescription = "Your profile", tint = RoyalBlue, modifier = Modifier.padding(4.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                    append(displayName)
                    pop()
                    selectedStatusTag?.let { tag ->
                        append(" — ")
                        append(tag.emoji + " ")
                        append(tag.label)
                        if (tag.detail.isNotBlank()) append(" " + tag.detail)
                    }
                    if (reelLocation.isNotBlank()) {
                        append(" — 📍 ")
                        append(reelLocation.trim())
                    }
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SuggestionChip(onClick = { message = "Music selection will be added later." }, label = { Text("♫  Music") })
            SuggestionChip(onClick = { showTagPicker = true; message = "" }, label = { Text("♙  Tag/collaborate" + if (taggedFriendIds.isNotEmpty() || selectedTagGroups.isNotEmpty()) " (" + (taggedFriendIds.size + selectedTagGroups.size) + ")" else "") })
            SuggestionChip(onClick = { showLocationPicker = true; locationDraft = reelLocation; message = "" }, label = { Text("⌖  " + (reelLocation.ifBlank { "Location" })) })
            SuggestionChip(onClick = { showFeelingPicker = true; feelingSearch = ""; message = "" }, label = { Text("☺  " + (selectedStatusTag?.displayText() ?: selectedFeeling.ifBlank { "Feeling/activity" })) })
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp)
            .then(if (postBackgroundStyle.isNotBlank()) Modifier.aspectRatio(0.8f).clip(RoundedCornerShape(18.dp)) else Modifier), contentAlignment = Alignment.Center) {
            if (postBackgroundStyle.isNotBlank()) PpaStyleTileBackground(postBackgroundStyle, Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)))
            OutlinedTextField(
                value = postText, onValueChange = { postText = it; success = false; message = "" },
                modifier = if (postBackgroundStyle.isNotBlank()) Modifier.fillMaxWidth().heightIn(min = 88.dp).wrapContentHeight().padding(16.dp) else Modifier.fillMaxWidth().heightIn(min = 88.dp),
                placeholder = { Text("What's on your mind?", style = if (postTextSize == "Large") MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall, color = if (postBackgroundStyle.isNotBlank() || postBackgroundColor != null) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant) },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontWeight = if (postTextBold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (postTextItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                    fontSize = if (postTextSize == "Large") 26.sp else 18.sp,
                    fontFamily = when (postFontFamily) {
                        "Serif" -> androidx.compose.ui.text.font.FontFamily.Serif
                        "Monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
                        "Cursive" -> androidx.compose.ui.text.font.FontFamily.Cursive
                        else -> androidx.compose.ui.text.font.FontFamily.SansSerif
                    },
                    color = if (postFontColor == "AUTO") {
                        if (postBackgroundStyle.isNotBlank() || postBackgroundColor != null) Color.White else MaterialTheme.colorScheme.onSurface
                    } else runCatching { Color(android.graphics.Color.parseColor("#" + postFontColor)) }.getOrDefault(Color.White),
                    shadow = if (postFontShadowColor == "00000000") null else androidx.compose.ui.graphics.Shadow(
                        color = runCatching { Color(android.graphics.Color.parseColor("#" + postFontShadowColor)) }.getOrDefault(Color.Black),
                        offset = androidx.compose.ui.geometry.Offset(1.5f, 2f), blurRadius = 5f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                maxLines = 12, colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent, focusedBorderColor = Color.Transparent,
                    unfocusedContainerColor = if (postBackgroundStyle.isBlank() && postBackgroundColor != null) postBackgroundColor!! else Color.Transparent,
                    focusedContainerColor = if (postBackgroundStyle.isBlank() && postBackgroundColor != null) postBackgroundColor!! else Color.Transparent)
            )
        }
        if (mediaType != "video" && showReelCreator.not()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showAddTextEditor = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Add text · @ mention · हिन्दी")
                }
                Button(
                    onClick = { showTextFormatting = !showTextFormatting },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (showTextFormatting) "Hide text style & colour" else "Aa  Text style & colour")
                }
                if (showTextFormatting) {
                    val fontColors = listOf("FFFFFF", "000000", "FF1744", "FF9800", "FFEB3B", "00C853", "00B0FF", "651FFF", "FF40A1")
                    val shadowColors = listOf("00000000", "000000", "FFFFFF", "FF1744", "FF9800", "00B0FF", "651FFF")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Text style", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Sans", "Serif", "Monospace", "Cursive").forEach { family ->
                                FilterChip(selected = postFontFamily == family, onClick = { postFontFamily = family }, label = { Text(family) })
                            }
                            FilterChip(selected = postTextBold, onClick = { postTextBold = !postTextBold }, label = { Text("Bold") })
                            FilterChip(selected = postTextItalic, onClick = { postTextItalic = !postTextItalic }, label = { Text("Italic") })
                            FilterChip(selected = postTextSize == "Large", onClick = { postTextSize = if (postTextSize == "Large") "Normal" else "Large" }, label = { Text("Large") })
                        }
                        Text("Font colour", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(selected = postFontColor == "AUTO", onClick = { postFontColor = "AUTO" }, label = { Text("Auto") })
                            fontColors.forEach { hex ->
                                val chosen = postFontColor == hex
                                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor("#$hex")))
                                    .border(if (chosen) 3.dp else 1.dp, if (chosen) RoyalBlue else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable { postFontColor = hex })
                            }
                        }
                        Text("Font shadow colour", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(selected = postFontShadowColor == "00000000", onClick = { postFontShadowColor = "00000000" }, label = { Text("Off") })
                            shadowColors.drop(1).forEach { hex ->
                                val chosen = postFontShadowColor == hex
                                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor("#$hex")))
                                    .border(if (chosen) 3.dp else 1.dp, if (chosen) RoyalBlue else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable { postFontShadowColor = hex })
                            }
                        }
                    }
                }
            }
        }
        if (mediaType == "video" && reelStage == "settings") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Describe your reel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = postText, onValueChange = { postText = it },
                    modifier = Modifier.fillMaxWidth(), placeholder = { Text("Write a caption and add hashtags...") },
                    minLines = 3, maxLines = 6)
                Text("Cover", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(width = 76.dp, height = 112.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PlayCircleFilled, contentDescription = "Reel cover preview", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("First video frame will be used as the cover.")
                        Text("Custom cover editing can be added in a later update.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
                Text("Audience", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Public", "Friends", "Private").forEach { audience ->
                        FilterChip(selected = reelAudience == audience, onClick = { reelAudience = audience },
                            label = { Text(audience) })
                    }
                }
                OutlinedTextField(value = reelLocation, onValueChange = { reelLocation = it },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Location (optional)") })
                OutlinedTextField(value = reelTags, onValueChange = { reelTags = it },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Tag people (usernames, optional)") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = reelShareToStory, onCheckedChange = { reelShareToStory = it })
                    Text("Also share to my Story")
                }
                Text("More settings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Your Reel will appear in your profile and the Reels feed.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else selectedMedia?.let { uri ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (mediaType == "video") "Video selected" else "Photo preview", color = RoyalBlue,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { selectedMedia = null; selectedPostPhotos = emptyList(); selectedPostPhotoIndex = 0; mediaType = ""; selectedPhotoFilter = "Original"; photoBrightness = 0f; photoContrast = 1f; photoSaturation = 1f }) { Text("Remove") }
            }
            if (mediaType == "image" || mediaType == "gif") {
                if (selectedPostPhotos.size > 1) {
                    Text("${selectedPostPhotos.size} photos selected", modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        color = RoyalBlue, fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectedPostPhotos.forEachIndexed { photoIndex, photoUri ->
                            AsyncImage(
                                model = photoUri,
                                contentDescription = "Selected photo ${photoIndex + 1}",
                                modifier = Modifier.size(92.dp).clip(RoundedCornerShape(10.dp))
                                    .border(if (photoIndex == selectedPostPhotoIndex) 2.dp else 1.dp,
                                        if (photoIndex == selectedPostPhotoIndex) RoyalBlue else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(10.dp))
                                    .clickable { selectedPostPhotoIndex = photoIndex; selectedMedia = photoUri; selectedPhotoFilter = "Original"; photoBrightness = 0f; photoContrast = 1f; photoSaturation = 1f },
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
                AsyncImage(
                    model = uri, contentDescription = if (mediaType == "gif") "Animated GIF preview" else "Full photo preview",
                    modifier = Modifier.fillMaxWidth().wrapContentHeight(),
                    contentScale = ContentScale.Fit,
                    colorFilter = if (selectedPhotoFilter == "Original") null else
                        androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                            androidx.compose.ui.graphics.ColorMatrix(photoFilterMatrix(selectedPhotoFilter, photoBrightness, photoContrast, photoSaturation))
                        )
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("AI Enhance", "AI Portrait", "BG Replace", "BG Blur", "Erase", "Filters", "Adjust", "Crop").forEach { tool ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(82.dp).clickable {
                                when (tool) {
                                    "AI Enhance" -> {
                                        selectedPhotoTool = "AI Studio"
                                        selectedPhotoFilter = "Vivid"
                                        photoBrightness = 0.08f; photoContrast = 1.15f; photoSaturation = 1.18f
                                    }
                                    "Filters" -> selectedPhotoTool = "Filters"
                                    "Adjust" -> selectedPhotoTool = "Adjust"
                                    "Crop" -> { showPostCropDialog = true; message = "" }
                                    else -> {
                                        selectedPhotoTool = "AI Studio"
                                        message = when (tool) {
                                            "AI Portrait" -> "AI Portrait — Coming soon!"
                                            "BG Replace" -> "AI Background Replace — Coming soon!"
                                            "BG Blur" -> "AI Background Blur — Coming soon!"
                                            "Erase" -> "AI Object Eraser — Coming soon!"
                                            else -> ""
                                        }
                                    }
                                }
                            }.padding(vertical = 6.dp)) {
                            Icon(when (tool) {
                                "AI Enhance" -> Icons.Default.AutoAwesome
                                "AI Portrait" -> Icons.Default.Face
                                "BG Replace" -> Icons.Default.Image
                                "BG Blur" -> Icons.Default.BlurOn
                                "Erase" -> Icons.Default.AutoFixOff
                                "Filters" -> Icons.Default.FilterVintage
                                "Adjust" -> Icons.Default.Tune
                                else -> Icons.Default.Crop
                            }, contentDescription = tool, tint = if (tool == "AI Enhance") RoyalBlue else MaterialTheme.colorScheme.onSurface)
                            Text(tool, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                if (selectedPhotoTool == "AI Studio") {
                    Text("AI Enhance applies smart on-device adjustments. Portrait, background and object tools need a connected AI service.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                } else if (selectedPhotoTool == "Filters") {
                    Text("Choose a filter", modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("Original", "Natural", "Cinematic", "Portrait", "Vivid", "Warm", "Cool", "B&W", "Soft", "Drama").forEach { filter ->
                            Column(
                                modifier = Modifier.width(78.dp).clickable { selectedPhotoFilter = filter },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "$filter filter preview",
                                    modifier = Modifier.fillMaxWidth().height(68.dp),
                                    contentScale = ContentScale.Crop,
                                    colorFilter = if (filter == "Original") null else
                                        androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                                            androidx.compose.ui.graphics.ColorMatrix(photoFilterMatrix(filter, photoBrightness, photoContrast, photoSaturation))
                                        )
                                )
                                Text(
                                    filter,
                                    modifier = Modifier.padding(top = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selectedPhotoFilter == filter) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selectedPhotoFilter == filter) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    Text("Photo adjustments", modifier = Modifier.padding(start = 16.dp, top = 2.dp),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text("Brightness  ${(photoBrightness * 100).toInt()}")
                        Slider(value = photoBrightness, onValueChange = { photoBrightness = it }, valueRange = -0.5f..0.5f)
                        Text("Contrast  ${(photoContrast * 100).toInt()}")
                        Slider(value = photoContrast, onValueChange = { photoContrast = it }, valueRange = 0.5f..1.8f)
                        Text("Saturation  ${(photoSaturation * 100).toInt()}")
                        Slider(value = photoSaturation, onValueChange = { photoSaturation = it }, valueRange = 0f..2f)
                        TextButton(onClick = { photoBrightness = 0f; photoContrast = 1f; photoSaturation = 1f }) {
                            Text("Reset adjustments")
                        }
                    }
                }
                Text("Edits and filters will be applied to the uploaded photo.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Video editor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
                    AndroidView(
                        factory = { viewContext ->
                            VideoView(viewContext).apply {
                                setVideoURI(uri)
                                setOnPreparedListener { player ->
                                    player.isLooping = true
                                    videoPlayer = player
                                    player.setVolume(if (videoMuted) 0f else 1f, if (videoMuted) 0f else 1f)
                                    start()
                                }
                            }
                        },
                        update = { view ->
                            videoPlayer?.setVolume(if (videoMuted) 0f else 1f, if (videoMuted) 0f else 1f)
                            if (!view.isPlaying) view.start()
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("Audio", "Edit", "Effects", "Text", "Stickers").forEach { tool ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(64.dp).clickable { reelTool = tool }) {
                            Icon(when (tool) {
                                "Audio" -> Icons.Default.MusicNote
                                "Edit" -> Icons.Default.ContentCut
                                "Effects" -> Icons.Default.AutoAwesome
                                "Text" -> Icons.Default.TextFields
                                else -> Icons.Default.EmojiEmotions
                            }, contentDescription = tool,
                                tint = if (reelTool == tool) RoyalBlue else MaterialTheme.colorScheme.onSurface)
                            Text(tool, style = MaterialTheme.typography.labelSmall,
                                color = if (reelTool == tool) RoyalBlue else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                when (reelTool) {
                    "Audio" -> Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Text("Audio", fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = videoMuted, onCheckedChange = {
                                videoMuted = it
                                videoPlayer?.setVolume(if (it) 0f else 1f, if (it) 0f else 1f)
                            })
                            Text("Mute original video audio")
                        }
                        Text("Music library and licensed tracks are not connected yet.", style = MaterialTheme.typography.bodySmall)
                    }
                    "Edit" -> Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Text("Video preview and original clip", fontWeight = FontWeight.SemiBold)
                        Text("The selected video is kept intact in this version. Clip trimming and speed controls are not yet available.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    "Effects" -> Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Text("Choose an effect style", fontWeight = FontWeight.SemiBold)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Original", "Warm", "Cool", "B&W", "Vivid").forEach { effect ->
                                FilterChip(selected = reelEffect == effect, onClick = { reelEffect = effect }, label = { Text(effect) })
                            }
                        }
                        Text("Effect selection is a preview preference; export processing is not enabled yet.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    "Text" -> OutlinedTextField(value = reelOverlayText, onValueChange = { reelOverlayText = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        label = { Text("Text overlay") }, placeholder = { Text("Add text to your Reel") })
                    "Stickers" -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("❤️", "😂", "🔥", "😍", "👏", "🎉").forEach { sticker ->
                            AssistChip(onClick = { reelSticker = sticker }, label = { Text(sticker) })
                        }
                    }
                }
                if (reelOverlayText.isNotBlank() || reelSticker.isNotBlank()) {
                    Text("Overlay preview: $reelOverlayText $reelSticker", modifier = Modifier.padding(horizontal = 16.dp),
                        color = RoyalBlue, fontWeight = FontWeight.SemiBold)
                }
                Text("Tap Next to add caption, cover and sharing settings.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Gallery", "GIF", "Live", "Background color").forEach { action ->
                Surface(onClick = {
                    try {
                        when (action) {
                            "Gallery" -> imagePicker.launch("image/*")
                            "GIF" -> { gifSearch = ""; gifPickerLoading = true; showGifPicker = true }
                            "Live" -> { showLiveEligibility = true; liveEligibilityLoading = true; liveEligibilityError = "" }
                            "Background color" -> showPostBackgroundPicker = true
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("PPA_CREATE_POST_BUTTON", "$action error: ${e.localizedMessage ?: e.javaClass.simpleName}", e)
                    }
                }, modifier = Modifier.width(142.dp).height(96.dp)
                    .then(if (action == "Background color") Modifier.background(
                        Brush.linearGradient(listOf(Color(0xFFFF4D6D), Color(0xFFC850C0), Color(0xFF6366F1), Color(0xFF00C9A7))),
                        RoundedCornerShape(18.dp)) else Modifier),
                    shape = RoundedCornerShape(18.dp),
                    color = if (action == "Background color") Color.Transparent else MaterialTheme.colorScheme.surface,
                    border = if (action == "Background color") null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    shadowElevation = 3.dp) {
                    Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Icon(when (action) { "Gallery" -> Icons.Default.Photo; "GIF" -> Icons.Default.Gif; "Live" -> Icons.Default.Videocam; else -> Icons.Default.ColorLens },
                            contentDescription = action, modifier = Modifier.size(12.dp),
                            tint = if (action == "Background color") Color.White else MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(action, maxLines = 1, style = MaterialTheme.typography.labelLarge,
                            color = if (action == "Background color") Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        } else {
            Column(Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showPostSettings = false }) { Icon(Icons.Default.ArrowBack, contentDescription = "Back to post") }
                    Text("Post settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().clickable { showPostAudienceDialog = true }.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) { Text("Post audience", fontWeight = FontWeight.SemiBold); Text(if (mediaType == "video") reelAudience else postAudience, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
                if (showPostAudienceDialog) {
                    AlertDialog(
                        onDismissRequest = { showPostAudienceDialog = false },
                        title = { Text("Who can see your post?") },
                        text = {
                            Column {
                                listOf("Public", "Friends", "Only me").forEach { option ->
                                    Row(
                                        Modifier.fillMaxWidth().clickable {
                                            if (mediaType == "video") reelAudience = option else postAudience = option
                                            showPostAudienceDialog = false
                                        }.padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = (if (mediaType == "video") reelAudience else postAudience) == option,
                                            onClick = {
                                                if (mediaType == "video") reelAudience = option else postAudience = option
                                                showPostAudienceDialog = false
                                            }
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(option, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                when (option) {
                                                    "Public" -> "Anyone can see this post"
                                                    "Friends" -> "Only your friends can see this post"
                                                    else -> "Only you can see this post"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { showPostAudienceDialog = false }) { Text("Done") } }
                    )
                }
                Row(Modifier.fillMaxWidth().clickable { showCommentAudienceDialog = true }.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) { Text("Who can comment", fontWeight = FontWeight.SemiBold); Text(postCommentAudience, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
                if (showCommentAudienceDialog) {
                    AlertDialog(
                        onDismissRequest = { showCommentAudienceDialog = false },
                        title = { Text("Who can comment on your post?") },
                        text = {
                            Column {
                                listOf("Public", "Friends", "Only me").forEach { option ->
                                    Row(
                                        Modifier.fillMaxWidth().clickable {
                                            postCommentAudience = option
                                            showCommentAudienceDialog = false
                                        }.padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = postCommentAudience == option,
                                            onClick = {
                                                postCommentAudience = option
                                                showCommentAudienceDialog = false
                                            }
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(option, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                when (option) {
                                                    "Public" -> "Anyone can comment"
                                                    "Friends" -> "Only your friends can comment"
                                                    else -> "Comments are disabled for everyone else"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { showCommentAudienceDialog = false }) { Text("Done") } }
                    )
                }
                Row(Modifier.fillMaxWidth().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Scheduling options", fontWeight = FontWeight.SemiBold)
                        Text(if (schedulePost) "Scheduled for " + java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Calendar.getInstance().apply { timeInMillis = scheduledDateMillis; set(java.util.Calendar.HOUR_OF_DAY, scheduledHour); set(java.util.Calendar.MINUTE, scheduledMinute) }.time) else "Post now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = schedulePost, onCheckedChange = { schedulePost = it })
                }
                if (schedulePost) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                            val cal = java.util.Calendar.getInstance().apply { timeInMillis = scheduledDateMillis }
                            android.app.DatePickerDialog(context, { _, year, month, day ->
                                cal.set(year, month, day); scheduledDateMillis = cal.timeInMillis
                            }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
                        }) { Text(java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(scheduledDateMillis))) }
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                            android.app.TimePickerDialog(context, { _, hour, minute -> scheduledHour = hour; scheduledMinute = minute },
                                scheduledHour, scheduledMinute, false).show()
                        }) { Text(String.format(java.util.Locale.getDefault(), "%02d:%02d", scheduledHour, scheduledMinute)) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Share to story", fontWeight = FontWeight.SemiBold)
                        Text(if (reelShareToStory) "Enabled" else "Disabled", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = reelShareToStory, onCheckedChange = { reelShareToStory = it })
                }
                Row(Modifier.fillMaxWidth().clickable { showShareToGroupsSettings = true }.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Share to groups", fontWeight = FontWeight.SemiBold)
                        Text(if (!shareGroupsEnabled) "Off" else if (shareGroupsFrequency == "ALWAYS") "Auto-sharing to relevant groups" else "Sharing this post to your groups", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
                Row(Modifier.fillMaxWidth().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MonetizationOn, contentDescription = null, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) { Text("Monetization", fontWeight = FontWeight.SemiBold); Text("Your profile can earn. (not connected)", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
                Row(Modifier.fillMaxWidth().clickable { reelAiLabel = !reelAiLabel }.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) { Text("Add AI label", fontWeight = FontWeight.SemiBold); Text("Label content made with AI.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Switch(checked = reelAiLabel, onCheckedChange = { reelAiLabel = it })
                }
                if (message.isNotBlank()) Text(message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showPostSettings) Button(
            enabled = !busy && (showPostSettings || (postText.isNotBlank() || selectedMedia != null)) &&
                postText.trim().length <= 5000 && (mediaType != "video" || reelStage == "settings"),
            onClick = {
                if (!showPostSettings) { showPostSettings = true } else {
                busy = true
                message = ""
                success = false
                val db = FirebaseFirestore.getInstance()
                fun savePost(mediaUrl: String, storagePath: String = "", mediaPaths: List<String> = emptyList()) {
                    val post = hashMapOf(
                        "uid" to uid,
                        "authorName" to displayName.trim().ifEmpty { uid },

                        "text" to postText.trim(),
                        "textBackgroundColor" to (postBackgroundColor?.toArgb() ?: 0),
                        "textBackgroundStyle" to postBackgroundStyle,
                        "textBold" to postTextBold, "textItalic" to postTextItalic, "textSizeStyle" to postTextSize,
                        "textFontFamily" to postFontFamily, "textFontColor" to postFontColor,
                        "textShadowColor" to postFontShadowColor,
                        "mediaUrl" to if (storagePath.isBlank()) mediaUrl else "",
                        "storagePath" to storagePath,
                        "mediaPaths" to mediaPaths.filter { it.isNotBlank() }.distinct().ifEmpty { listOfNotNull(storagePath.takeIf { it.isNotBlank() }) },
                        "mediaType" to mediaType,
                        "postType" to if (mediaType == "video") "reel" else "post",
                        "audience" to (if (mediaType == "video") reelAudience else postAudience).lowercase(),
"commentAudience" to postCommentAudience.lowercase(), "shareToStory" to reelShareToStory, "shareToGroups" to reelShareToGroups, "aiLabel" to reelAiLabel,
"status" to if (schedulePost) "scheduled" else "published", "scheduledAt" to (if (schedulePost) java.util.Calendar.getInstance().apply { timeInMillis = scheduledDateMillis; set(java.util.Calendar.HOUR_OF_DAY, scheduledHour); set(java.util.Calendar.MINUTE, scheduledMinute); set(java.util.Calendar.SECOND, 0) }.time else null),
                        "location" to reelLocation.trim(),
                        "feeling" to selectedFeeling,
                        "statusType" to (selectedStatusTag?.type ?: ""),
                        "statusEmoji" to (selectedStatusTag?.emoji ?: ""),
                        "statusLabel" to (selectedStatusTag?.label ?: ""),
                        "statusDetail" to (selectedStatusTag?.detail ?: ""),
                        "taggedUsers" to reelTags.split(",").map { it.trim().removePrefix("@") }.filter { it.isNotBlank() },
                        "taggedFriendIds" to taggedFriendIds.toList(), "taggedFriendNames" to taggedFriendNames,
                        "taggedGroupIds" to selectedTagGroups.toList(),
                        "overlayText" to reelOverlayText,
                        "sticker" to reelSticker,
                        "effect" to reelEffect,
                        "originalAudioMuted" to videoMuted,
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    )
                    db.collection("posts").add(post)
                        .addOnSuccessListener { postRef ->
                            if (reelShareToGroups && !schedulePost) {
                                db.collection("groups").whereArrayContains("memberIds", uid).get()
                                    .addOnSuccessListener { groupSnapshot ->
                                        val targets = groupSnapshot.documents
                                        if (targets.isEmpty()) {
                                            if (shareGroupsFrequency == "ONCE") {
                                                shareGroupsEnabled = false
                                                reelShareToGroups = false
                                                db.collection("users").document(uid).collection("settings")
                                                    .document("shareToGroups").set(mapOf("enabled" to false, "frequency" to "ONCE"))
                                            }
                                        } else {
                                            val chunks = targets.chunked(450)
                                            var completed = 0
                                            var failed = false
                                            chunks.forEach { groupChunk ->
                                                val batch = db.batch()
                                                groupChunk.forEach { group ->
                                                    val groupPost = group.reference.collection("posts").document(postRef.id)
                                                    batch.set(groupPost, mapOf(
                                                        "postId" to postRef.id,
                                                        "authorId" to uid,
                                                        "sharedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                                    ))
                                                }
                                                batch.commit()
                                                    .addOnSuccessListener {
                                                        completed++
                                                        if (completed == chunks.size && !failed && shareGroupsFrequency == "ONCE") {
                                                            shareGroupsEnabled = false
                                                            reelShareToGroups = false
                                                            db.collection("users").document(uid).collection("settings")
                                                                .document("shareToGroups").set(mapOf("enabled" to false, "frequency" to "ONCE"))
                                                        }
                                                    }
                                                    .addOnFailureListener { error ->
                                                        failed = true
                                                        android.util.Log.e("PpaGroupShare", "Could not share post to all groups", error)
                                                        message = "Post published, but sharing to one or more groups failed."
                                                    }
                                            }
                                        }
                                    }
                                    .addOnFailureListener { error ->
                                        android.util.Log.e("PpaGroupShare", "Could not load joined groups", error)
                                        message = "Post published, but groups could not be loaded."
                                    }
                            }
                            if (mediaType == "video" && reelShareToStory && !schedulePost) {
                                val story = hashMapOf(
                                    "uid" to uid, "authorName" to displayName,
                                    "mediaUrl" to if (storagePath.isBlank()) mediaUrl else "", "storagePath" to storagePath, "mediaType" to "video",
                                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                    "expiresAt" to com.google.firebase.Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
                                )
                                db.collection("stories").add(story)
                            }
                            busy = false
                            postText = ""
                            selectedFeeling = ""
                            selectedStatusTag = null
                            selectedMedia = null
                            selectedPostPhotos = emptyList()
                            mediaType = ""
                            success = true
                            message = if (schedulePost) "Post scheduled (automatic publishing requires scheduled backend support)." else "Your post was published!"
                            onPublished()
                        }
                        .addOnFailureListener { ex ->
                            android.util.Log.e("PpaFeedUpload", "Firestore post document create failed", ex)
                            busy = false
                            val code = (ex as? com.google.firebase.firestore.FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"
                            message = "Firestore post save failed ($code): ${ex.localizedMessage ?: ex.message ?: ex.toString()}"
                        }
                }
                val uri = selectedMedia
                if (mediaType == "image" && selectedPostPhotos.size > 1) {
                    val photoUris = selectedPostPhotos.toList()
                    val uploadedPaths = mutableListOf<String>()
                    val uploadedHashes = mutableListOf<String>()
                    val storage = FirebaseStorage.getInstance().reference
                    fun uploadNextPhoto(index: Int) {
                        if (index >= photoUris.size) {
                            val uniquePaths = uploadedPaths.distinct()
                            android.util.Log.i("PpaFeedUpload", "Multi-photo upload complete selected=${photoUris.size} uploaded=${uploadedPaths.size} uniquePaths=${uniquePaths.size} sha256=${uploadedHashes.joinToString(",")}")
                            if (uploadedPaths.size != photoUris.size || uniquePaths.size != photoUris.size) {
                                uploadedPaths.forEach { path -> storage.child(path).delete() }
                                busy = false
                                message = "Photo upload verification failed. Please try selecting the photos again."
                                android.util.Log.e("PpaFeedUpload", "Multi-photo verification failed selected=${photoUris.size} uploaded=${uploadedPaths.size} uniquePaths=${uniquePaths.size}")
                                return
                            }
                            savePost("", uploadedPaths.firstOrNull().orEmpty(), uniquePaths)
                            return
                        }
                        val photoUri = photoUris[index]
                        val sourceUri = if (selectedPhotoFilter != "Original" || photoBrightness != 0f || photoContrast != 1f || photoSaturation != 1f) {
                            createFilteredPhotoUri(context, photoUri, selectedPhotoFilter, photoBrightness, photoContrast, photoSaturation) ?: photoUri
                        } else photoUri
                        val cachedPhoto = java.io.File(context.cacheDir, "ppa_multi_photo_" + System.currentTimeMillis() + "_" + index + ".jpg")
                        try {
                            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                                cachedPhoto.outputStream().use { output -> input.copyTo(output) }
                            } ?: throw java.io.IOException("Photo " + (index + 1) + " could not be opened.")
                            if (!cachedPhoto.exists() || cachedPhoto.length() <= 0L) throw java.io.IOException("Photo " + (index + 1) + " is empty.")
                            val photoHash = java.security.MessageDigest.getInstance("SHA-256")
                                .digest(cachedPhoto.readBytes()).joinToString("") { byte -> "%02x".format(byte) }
                            val objectPath = "post_photos/" + uid + "/" + System.currentTimeMillis() + "_" + index + "_" + photoHash.take(12) + ".jpg"
                            val photoRef = storage.child(objectPath)
                            val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                                .setContentType("image/jpeg")
                                .setCustomMetadata("ppaPhotoIndex", index.toString())
                                .setCustomMetadata("ppaPhotoSha256", photoHash)
                                .build()
                            android.util.Log.i("PpaFeedUpload", "Prepared multi-photo index=${index + 1}/${photoUris.size} bytes=${cachedPhoto.length()} sha256=$photoHash sourceUri=$photoUri target=$objectPath")
                            message = "Uploading photo " + (index + 1) + " of " + photoUris.size + "…"
                            photoRef.putFile(Uri.fromFile(cachedPhoto), metadata)
                                .addOnProgressListener { snapshot ->
                                    val part = (100L * snapshot.bytesTransferred / snapshot.totalByteCount.coerceAtLeast(1L)).toInt()
                                    val overall = ((index * 100 + part) / photoUris.size).coerceIn(0, 100)
                                    message = "Uploading photos: " + overall + "%"
                                }
                                .addOnSuccessListener {
                                    cachedPhoto.delete()
                                    uploadedPaths.add(objectPath)
                                    uploadedHashes.add(photoHash)
                                    android.util.Log.i("PpaFeedUpload", "Uploaded multi-photo index=${index + 1}/${photoUris.size} path=$objectPath sha256=$photoHash")
                                    uploadNextPhoto(index + 1)
                                }
                                .addOnFailureListener { error ->
                                    cachedPhoto.delete()
                                    uploadedPaths.forEach { path -> storage.child(path).delete() }
                                    android.util.Log.e("PpaFeedUpload", "Multi-photo upload failed at index=" + index, error)
                                    busy = false
                                    message = "Photo " + (index + 1) + " upload failed: " + (error.localizedMessage ?: error.message)
                                }
                        } catch (error: Exception) {
                            cachedPhoto.delete()
                            uploadedPaths.forEach { path -> storage.child(path).delete() }
                            busy = false
                            message = "Photo " + (index + 1) + " could not be prepared: " + (error.localizedMessage ?: error.message)
                        }
                    }
                    uploadNextPhoto(0)
                } else if (uri == null) {
                    savePost("")
                } else {
                    val extension = when (mediaType) { "video" -> "mp4"; "gif" -> "gif"; else -> "jpg" }
                    val folder = if (mediaType == "video") "reels" else "post_photos"
                    val mediaRef = FirebaseStorage.getInstance().reference.child("$folder/$uid/${System.currentTimeMillis()}.$extension")
                    try {
                        // Persist the selected URI into app-private cache before upload. This avoids
                        // transient gallery/provider URI permission failures across devices/accounts.
                        val sourceUri = if (mediaType == "image" && (selectedPhotoFilter != "Original" || photoBrightness != 0f || photoContrast != 1f || photoSaturation != 1f)) {
                            createFilteredPhotoUri(context, uri, selectedPhotoFilter, photoBrightness, photoContrast, photoSaturation) ?: uri
                        } else uri
                        val suffix = when (mediaType) { "video" -> ".mp4"; "gif" -> ".gif"; else -> ".jpg" }
                        val cachedMedia = java.io.File(context.cacheDir, "ppa_upload_${System.currentTimeMillis()}$suffix")
                        context.contentResolver.openInputStream(sourceUri)?.use { input ->
                            cachedMedia.outputStream().use { output -> input.copyTo(output) }
                        } ?: throw java.io.IOException("Selected media could not be opened.")
                        if (!cachedMedia.exists() || cachedMedia.length() <= 0L) throw java.io.IOException("Selected media file is empty.")
                        val uploadUri = Uri.fromFile(cachedMedia)
                        val uploadMetadata = com.google.firebase.storage.StorageMetadata.Builder()
                            .setContentType(when (mediaType) { "video" -> "video/mp4"; "gif" -> "image/gif"; else -> "image/jpeg" })
                            .build()
                        message = "Uploading media…"
                        android.util.Log.i("PpaFeedUpload", "Start upload uid=$uid type=$mediaType path=${mediaRef.path} cachedBytes=${cachedMedia.length()}")
                        mediaRef.putFile(uploadUri, uploadMetadata)
                            .addOnProgressListener { snapshot ->
                                val total = snapshot.totalByteCount.coerceAtLeast(1L)
                                val percent = (100L * snapshot.bytesTransferred / total).toInt()
                                message = "Uploading media: $percent%"
                            }
                            .addOnSuccessListener {
                                android.util.Log.i("PpaFeedUpload", "Storage upload succeeded path=${mediaRef.path}")
                                cachedMedia.delete()
                                message = "Upload complete. Publishing post…"
                                savePost("", mediaRef.path)
                            }
                            .addOnFailureListener { ex ->
                                android.util.Log.e("PpaFeedUpload", "Storage upload failed path=${mediaRef.path}", ex)
                                cachedMedia.delete()
                                busy = false
                                val detail = "code=${(ex as? com.google.firebase.storage.StorageException)?.errorCode}, ${ex.localizedMessage ?: ex.message ?: ex.toString()}"
                                message = "Storage upload failed: $detail"
                            }
                    } catch (ex: Exception) {
                        android.util.Log.e("PpaFeedUpload", "Media preparation failed uid=$uid uri=$uri", ex)
                        busy = false
                        message = "Photo could not be prepared: ${ex.localizedMessage ?: ex.message ?: "unknown error"}"
                    }
                }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
        ) { Text(if (showPostSettings) (if (busy) "POSTING…" else "POST") else "Next") }
        if (postText.trim().length > 5000) Text("Post must be 5,000 characters or less.", color = MaterialTheme.colorScheme.error)
        if (message.isNotBlank()) Text(message, color = if (success) RoyalBlue else MaterialTheme.colorScheme.error)
    }
    if (mediaType == "video" && reelStage == "settings") {
        Dialog(
            onDismissRequest = { reelStage = "editor" },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { reelStage = "editor" }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back to editor")
                        }
                        Text("Reel Settings", modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(48.dp))
                    }
                    HorizontalDivider()
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(112.dp, 168.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black),
                                contentAlignment = Alignment.Center) {
                                AsyncImage(model = selectedMedia, contentDescription = "Reel thumbnail",
                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Icon(Icons.Default.PlayCircleFilled, contentDescription = null, tint = Color.White,
                                    modifier = Modifier.size(36.dp))
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                value = postText, onValueChange = { postText = it },
                                modifier = Modifier.weight(1f).heightIn(min = 130.dp)
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                    .padding(14.dp),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                decorationBox = { inner ->
                                    Box {
                                        if (postText.isBlank()) Text("Describe your reel. You can also add hashtags here.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                                        inner()
                                    }
                                }
                            )
                        }
                        HorizontalDivider()
                        @Composable
                        fun SettingRow(emoji: String, title: String, subtitle: String = "", trailing: String = "›", onClick: () -> Unit) {
                            Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 18.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center) { Text(emoji, style = MaterialTheme.typography.titleLarge) }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                    if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(trailing, style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        SettingRow("➦", "Share to groups", if (reelShareToGroups) "On · Relevant suggestions" else "Off",
                            if (reelShareToGroups) "✓" else "›") { reelShareToGroups = !reelShareToGroups }
                        SettingRow("⌖", "Location", reelLocation.ifBlank { "Add a location" }) { reelSettingsNotice = "location" }
                        Row(Modifier.fillMaxWidth().clickable { reelAiLabel = !reelAiLabel }
                            .padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center) { Text("✧", style = MaterialTheme.typography.titleLarge) }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Add AI Label", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                Text("Label realistic content made with AI.", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = reelAiLabel, onCheckedChange = { reelAiLabel = it })
                        }
                        Row(Modifier.fillMaxWidth().clickable { reelBoost = !reelBoost }
                            .padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center) { Text("📣", style = MaterialTheme.typography.titleLarge) }
                            Spacer(Modifier.width(14.dp))
                            Text("Boost reel", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Switch(checked = reelBoost, onCheckedChange = { reelBoost = it })
                        }
                        SettingRow("▤", "Add to playlist", reelPlaylist.ifBlank { "Choose a playlist" }) { reelSettingsNotice = "playlist" }
                        SettingRow("▣", "Share to your story", if (reelShareToStory) "On · Story privacy is set to Public" else "Off · Story privacy is set to Public",
                            if (reelShareToStory) "✓" else "›") { reelShareToStory = !reelShareToStory }
                        SettingRow("文", "Translate your voice with AI", "Reach viewers in more languages.") { reelSettingsNotice = "translate" }
                        SettingRow("♟", "Tag people", "This also includes Pages · " + reelTags.ifBlank { "Add people" }) { reelSettingsNotice = "tags" }
                        SettingRow("🛍", "Add affiliate link", reelAffiliateLink.ifBlank { "Add a product link to earn commissions" }) { reelSettingsNotice = "affiliate" }
                        SettingRow("①", "Add a link + more features", "Some features may require eligibility", "🔒") { reelSettingsNotice = "link" }
                        SettingRow("▤", "Monetization", "Your profile can earn") { reelSettingsNotice = "monetization" }
                        HorizontalDivider()
                        SettingRow("🌐", "Who can see this?", reelAudience) {
                            reelAudience = when (reelAudience) { "Public" -> "Friends"; "Friends" -> "Private"; else -> "Public" }
                        }
                        SettingRow("◷", "Scheduling options", "Post now. You can not schedule this post.") { reelSettingsNotice = "schedule" }
                        SettingRow("©", "Copyright check", "Check your Reel for potential copyright issues") { reelSettingsNotice = "copyright" }
                        SettingRow("CC", "Closed captions", if (reelClosedCaptions) "On" else "Off",
                            if (reelClosedCaptions) "✓" else "›") { reelClosedCaptions = !reelClosedCaptions }
                        SettingRow("⌄", "See more settings", if (reelSettingsExpanded) "Hide additional settings" else "More publishing options",
                            if (reelSettingsExpanded) "⌃" else "⌄") { reelSettingsExpanded = !reelSettingsExpanded }
                        if (reelSettingsExpanded) {
                            SettingRow("🔒", "Allow remixing", "Other people can remix your Reel") { reelSettingsNotice = "remix" }
                            SettingRow("💬", "Allow comments", "Comments are enabled") { reelSettingsNotice = "comments" }
                            SettingRow("⬇", "Allow downloads", "Control whether viewers can download") { reelSettingsNotice = "downloads" }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconButton(onClick = {
                            val media = selectedMedia
                            if (media == null) {
                                reelSettingsNotice = "error: Select a video before saving a Reel draft."
                            } else {
                                val draftMediaDir = java.io.File(context.filesDir, "reel_drafts").apply { mkdirs() }
                                val extension = if (mediaType == "image") "jpg" else "mp4"
                                val savedMedia = java.io.File(draftMediaDir, "draft_" + System.currentTimeMillis() + "." + extension)
                                val copied = runCatching {
                                    context.contentResolver.openInputStream(media)?.use { input ->
                                        savedMedia.outputStream().use { output -> input.copyTo(output) }
                                    } ?: throw IllegalStateException("Media file could not be opened.")
                                    savedMedia.exists() && savedMedia.length() > 0L
                                }.getOrDefault(false)
                                if (!copied) {
                                    reelSettingsNotice = "error: Could not copy media into private draft storage."
                                    return@IconButton
                                }
                                val draft = hashMapOf<String, Any>(
                                    "uid" to uid, "mediaUri" to Uri.fromFile(savedMedia).toString(), "mediaType" to mediaType,
                                    "text" to postText, "audience" to reelAudience, "location" to reelLocation,
                                    "tags" to reelTags, "affiliateLink" to reelAffiliateLink,
                                    "playlist" to reelPlaylist, "overlayText" to reelOverlayText,
                                    "sticker" to reelSticker, "effect" to reelEffect,
                                    "savedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                )
                                FirebaseFirestore.getInstance().collection("users").document(uid)
                                    .collection("reelDrafts").add(draft)
                                    .addOnSuccessListener { reelSettingsNotice = "draft" }
                                    .addOnFailureListener { reelSettingsNotice = "error: Could not save draft: " + (it.localizedMessage ?: "Please try again.") }
                            }
                        }, modifier = Modifier.size(54.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))) {
                            Icon(Icons.Default.SaveAlt, contentDescription = "Save draft")
                        }
                        Button(onClick = {
                            busy = true
                            reelSettingsNotice = ""
                            onReelUploadProgress("Uploading Reel to PPA Talk", 0)
                            val db = FirebaseFirestore.getInstance()
                            fun saveReel(mediaUrl: String, storagePath: String) {
                                val reelAuthorName = displayName.trim().ifBlank { "PPA Talk user" }.take(80)
                                val post = hashMapOf(
                                    "uid" to uid, "authorName" to reelAuthorName, "text" to postText.trim(),
                                    "mediaUrl" to if (storagePath.isBlank()) mediaUrl else "", "storagePath" to storagePath, "mediaType" to "video", "postType" to "reel",
                                    "audience" to reelAudience.lowercase(), "location" to reelLocation.trim(),
                                    "taggedUsers" to reelTags.split(",").map { it.trim().removePrefix("@") }.filter { it.isNotBlank() },
                                    "affiliateLink" to reelAffiliateLink.trim(), "playlist" to reelPlaylist,
                                    "shareToGroups" to reelShareToGroups, "aiLabel" to reelAiLabel,
                                    "boostRequested" to reelBoost, "closedCaptions" to reelClosedCaptions,
                                    "overlayText" to reelOverlayText, "sticker" to reelSticker, "effect" to reelEffect,
                                    "originalAudioMuted" to videoMuted,
                                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                )
                                db.collection("posts").add(post).addOnSuccessListener {
                                    fun finishPublishing(storyUploaded: Boolean) {
                                        busy = false
                                        onReelUploadProgress("", 0)
                                        success = true
                                        message = if (storyUploaded) "Your Reel was published to Feed and Story!" else "Your Reel was published to Feed. Story upload failed."
                                        selectedMedia = null
                                        mediaType = ""
                                        postText = ""
                                        onPublished()
                                        if (initialPicker == "media" || initialPicker == "video") onClose()
                                    }
                                    if (reelShareToStory) {
                                        onReelUploadProgress("Uploading Reel to Story", 100)
                                        val story = hashMapOf(
                                            "uid" to uid, "authorName" to displayName, "mediaUrl" to if (storagePath.isBlank()) mediaUrl else "",
                                            "mediaType" to "video", "storagePath" to storagePath,
                                            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                            "expiresAt" to com.google.firebase.Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
                                        )
                                        db.collection("stories").add(story)
                                            .addOnSuccessListener { finishPublishing(true) }
                                            .addOnFailureListener { ex ->
                                                finishPublishing(false)
                                                reelSettingsNotice = ex.localizedMessage ?: "Reel is on Feed, but Story upload failed."
                                            }
                                    } else {
                                        finishPublishing(true)
                                    }
                                }.addOnFailureListener { ex ->
                                    busy = false
                                    val detail = ex.localizedMessage ?: ex.message ?: "Unknown Firestore error"
                                    onReelUploadProgress("Reel publish failed: $detail", 0)
                                    reelSettingsNotice = "error: $detail"
                                }
                            }
                            val uri = selectedMedia
                            if (uri == null) {
                                busy = false
                                reelSettingsNotice = "Select a video before publishing."
                            } else {
                                val mediaRef = FirebaseStorage.getInstance().reference
                                    .child("reels/" + uid + "/" + System.currentTimeMillis() + ".mp4")
                                val reelMetadata = com.google.firebase.storage.StorageMetadata.Builder()
                                    .setContentType("video/mp4")
                                    .build()
                                mediaRef.putFile(uri, reelMetadata)
                                    .addOnProgressListener { snapshot ->
                                        val total = snapshot.totalByteCount.coerceAtLeast(1L)
                                        val percent = (100L * snapshot.bytesTransferred / total).toInt()
                                        onReelUploadProgress("Uploading Reel to PPA Talk", percent)
                                    }
                                    .addOnSuccessListener {
                                        onReelUploadProgress("Saving Reel to Feed", 100)
                                        // Path-based secure media uses getSecureMediaUrl when rendering.
                                        // A public download-token URL is not needed to publish the Reel.
                                        saveReel("", mediaRef.path)
                                    }.addOnFailureListener { ex ->
                                        busy = false
                                        val detail = ex.localizedMessage ?: ex.message ?: "Unknown Firebase Storage error"
                                        onReelUploadProgress("Reel upload failed: $detail", 0)
                                        reelSettingsNotice = "error: $detail"
                                    }
                            }
                        }, enabled = !busy && selectedMedia != null && postText.trim().length <= 5000,
                            modifier = Modifier.weight(1f).height(54.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0866FF)),
                            shape = RoundedCornerShape(14.dp)) {
                            Text(if (busy) "Uploading..." else "Share now", color = Color.White,
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (reelSettingsNotice.isNotBlank()) {
                        AlertDialog(
                            onDismissRequest = { reelSettingsNotice = "" },
                            title = { Text(when {
                                reelSettingsNotice.startsWith("error:") -> "Reel publish failed"
                                reelSettingsNotice == "location" -> "Add location"
                                reelSettingsNotice == "tags" -> "Tag people"
                                reelSettingsNotice == "affiliate" -> "Add affiliate link"
                                reelSettingsNotice == "playlist" -> "Add to playlist"
                                reelSettingsNotice == "draft" -> "Draft saved"
                                else -> "Reel setting"
                            }) },
                            text = {
                                when {
                                    reelSettingsNotice.startsWith("error:") ->
                                        Text(reelSettingsNotice.removePrefix("error:").trim())
                                    reelSettingsNotice == "location" -> OutlinedTextField(value = reelLocation, onValueChange = { reelLocation = it }, label = { Text("Location") })
                                    reelSettingsNotice == "tags" -> OutlinedTextField(value = reelTags, onValueChange = { reelTags = it }, label = { Text("Usernames, comma separated") })
                                    reelSettingsNotice == "affiliate" -> OutlinedTextField(value = reelAffiliateLink, onValueChange = { reelAffiliateLink = it }, label = { Text("Product URL") })
                                    reelSettingsNotice == "playlist" -> OutlinedTextField(value = reelPlaylist, onValueChange = { reelPlaylist = it }, label = { Text("Playlist name") })
                                    reelSettingsNotice == "draft" -> Text("Your Reel draft and media reference have been saved to your account.")
                                    else -> Text("This option is shown in the settings UI. Its external service or eligibility workflow is not connected yet.")
                                }
                            },
                            confirmButton = { TextButton(onClick = { reelSettingsNotice = "" }) { Text("Done") } }
                        )
                    }
                }
            }
        }
    }

    if (showReelDraftPicker) {
        AlertDialog(
            onDismissRequest = { showReelDraftPicker = false },
            title = { Text("Saved Reel drafts") },
            text = {
                if (savedReelDrafts.isEmpty()) Text("No saved Reel drafts yet.")
                else LazyColumn {
                    items(savedReelDrafts) { draft ->
                        val id = draft["id"] as? String ?: return@items
                        val label = (draft["text"] as? String).orEmpty().ifBlank { "Untitled Reel" }
                        Row(Modifier.fillMaxWidth().clickable {
                            val uriText = draft["mediaUri"] as? String ?: ""
                            val uri = runCatching { Uri.parse(uriText) }.getOrNull()
                            if (uri == null || uriText.isBlank()) {
                                message = "This draft has no valid media reference."
                            } else {
                                pendingReelDraftRestore = draft
                                selectedMedia = uri
                                mediaType = draft["mediaType"] as? String ?: "video"
                                postText = label.takeIf { it != "Untitled Reel" } ?: ""
                                reelAudience = draft["audience"] as? String ?: "Public"
                                reelLocation = draft["location"] as? String ?: ""
                                reelTags = draft["tags"] as? String ?: ""
                                reelAffiliateLink = draft["affiliateLink"] as? String ?: ""
                                reelPlaylist = draft["playlist"] as? String ?: ""
                                reelOverlayText = draft["overlayText"] as? String ?: ""
                                reelSticker = draft["sticker"] as? String ?: ""
                                reelEffect = draft["effect"] as? String ?: "Original"
                                reelStage = "editor"
                                showReelDraftPicker = false
                            }
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(label, modifier = Modifier.weight(1f), maxLines = 2)
                            TextButton(onClick = {
                                val draft = savedReelDrafts.firstOrNull { it["id"] == id }
                                val localUri = runCatching { Uri.parse(draft?.get("mediaUri") as? String ?: "") }.getOrNull()
                                val localFile = localUri?.takeIf { it.scheme == "file" }?.path?.let { java.io.File(it) }
                                val draftDirectory = java.io.File(context.filesDir, "reel_drafts").canonicalFile
                                if (localFile != null && runCatching { localFile.canonicalFile.parentFile == draftDirectory }.getOrDefault(false)) {
                                    runCatching { localFile.delete() }
                                }
                                FirebaseFirestore.getInstance().collection("users").document(uid)
                                    .collection("reelDrafts").document(id).delete()
                                savedReelDrafts = savedReelDrafts.filterNot { it["id"] == id }
                            }) { Text("Delete") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showReelDraftPicker = false }) { Text("Close") } }
        )
    }

    if (selectedReelPhotos.isNotEmpty() && isReelComposer && reelStage == "editor") {
        var currentPhotoIndex by remember(selectedReelPhotos) { mutableIntStateOf(0) }
        var slideshowMusicUri by remember(selectedReelPhotos) { mutableStateOf<Uri?>(null) }
        var slideshowMusicName by remember(selectedReelPhotos) { mutableStateOf("") }
        var slideshowMusicPlayer by remember(selectedReelPhotos) { mutableStateOf<MediaPlayer?>(null) }
        var slideshowMusicPlaying by remember(selectedReelPhotos) { mutableStateOf(false) }
        val slideshowAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching { slideshowMusicPlayer?.stop() }
                runCatching { slideshowMusicPlayer?.release() }
                slideshowMusicPlayer = null
                slideshowMusicPlaying = false
                slideshowMusicUri = uri
                slideshowMusicName = runCatching {
                    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Selected audio"
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
        }
        DisposableEffect(selectedReelPhotos) {
            onDispose {
                runCatching { slideshowMusicPlayer?.stop() }
                runCatching { slideshowMusicPlayer?.release() }
            }
        }
        Dialog(
            onDismissRequest = { if (!reelExporting) { selectedReelPhotos = emptyList(); selectedMedia = null; mediaType = ""; if (initialPicker == "media") onClose() } },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = Color(0xFF090909)) {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(enabled = !reelExporting, onClick = { selectedReelPhotos = emptyList(); selectedMedia = null; mediaType = ""; if (initialPicker == "media") onClose() }) { Text("Cancel", color = Color.White) }
                        Text("Reel Edit Studio", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${currentPhotoIndex + 1}/${selectedReelPhotos.size}", color = Color.White)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AsyncImage(model = selectedReelPhotos[currentPhotoIndex], contentDescription = "Reel photo preview",
                            modifier = Modifier.fillMaxHeight().fillMaxWidth().aspectRatio(9f / 16f), contentScale = ContentScale.Fit)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedReelPhotos.forEachIndexed { index, uri ->
                            Box(Modifier.size(68.dp, 88.dp).clip(RoundedCornerShape(8.dp))
                                .border(if (index == currentPhotoIndex) 2.dp else 1.dp, if (index == currentPhotoIndex) Color(0xFF1685FF) else Color.DarkGray, RoundedCornerShape(8.dp))
                                .clickable { currentPhotoIndex = index }) {
                                AsyncImage(model = uri, contentDescription = "Photo ${index + 1}", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Text("${index + 1}", modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp),
                                    color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Photo duration", color = Color.White)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(enabled = reelPhotoDurationSeconds > 1, onClick = { reelPhotoDurationSeconds = (reelPhotoDurationSeconds - 1).coerceAtLeast(1) }) { Text("−", color = Color.White) }
                            Text("${reelPhotoDurationSeconds}s", color = Color.White, fontWeight = FontWeight.Bold)
                            TextButton(enabled = reelPhotoDurationSeconds < 10, onClick = { reelPhotoDurationSeconds = (reelPhotoDurationSeconds + 1).coerceAtMost(10) }) { Text("+", color = Color.White) }
                        }
                    }
                    Text("Music", color = Color.White, fontWeight = FontWeight.Bold)
                    Button(onClick = { slideshowAudioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.MusicNote, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (slideshowMusicUri == null) "Add song from phone" else "Change song")
                    }
                    if (slideshowMusicUri != null) {
                        Text(slideshowMusicName, color = Color.White, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = {
                                val uri = slideshowMusicUri ?: return@OutlinedButton
                                if (slideshowMusicPlaying) {
                                    runCatching { slideshowMusicPlayer?.pause() }
                                    slideshowMusicPlaying = false
                                } else {
                                    runCatching {
                                        if (slideshowMusicPlayer == null) slideshowMusicPlayer = MediaPlayer().apply {
                                            setDataSource(context, uri)
                                            setOnCompletionListener { slideshowMusicPlaying = false; runCatching { it.seekTo(0) } }
                                            prepare()
                                        }
                                        slideshowMusicPlayer?.start()
                                        slideshowMusicPlaying = true
                                    }.onFailure { reelExportError = "Unable to preview this audio file." }
                                }
                            }) { Text(if (slideshowMusicPlaying) "Pause preview" else "Preview song") }
                            TextButton(onClick = {
                                runCatching { slideshowMusicPlayer?.stop() }; runCatching { slideshowMusicPlayer?.release() }
                                slideshowMusicPlayer = null; slideshowMusicUri = null; slideshowMusicName = ""; slideshowMusicPlaying = false
                            }) { Text("Remove", color = Color.LightGray) }
                        }
                    }
                    if (reelExportError.isNotBlank()) Text(reelExportError, color = Color(0xFFFF7777))
                    Button(
                        enabled = !reelExporting && selectedReelPhotos.size >= 2,
                        onClick = {
                            reelExporting = true
                            reelExportError = ""
                            runCatching { slideshowMusicPlayer?.pause() }
                            slideshowMusicPlaying = false
                            exportPhotoSlideshow(context, selectedReelPhotos, slideshowMusicUri, reelPhotoDurationSeconds) { result ->
                                reelExporting = false
                                result.onSuccess { file ->
                                    selectedMedia = Uri.fromFile(file)
                                    mediaType = "video"
                                    selectedReelPhotos = emptyList()
                                    reelStage = "settings"
                                }.onFailure { error ->
                                    reelExportError = "Reel export failed: ${error.localizedMessage ?: error.message ?: "Unknown error"}"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0866FF))
                    ) {
                        if (reelExporting) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Next · Create Reel video", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (selectedMedia != null && mediaType == "video" && reelStage == "editor") {
        var editorPlayer by remember(selectedMedia) { mutableStateOf<MediaPlayer?>(null) }
        var editorPlaying by remember(selectedMedia) { mutableStateOf(true) }
        var editorProgress by remember(selectedMedia) { mutableFloatStateOf(0f) }
        var editorDuration by remember(selectedMedia) { mutableIntStateOf(0) }
        var editorToolPanel by remember { mutableStateOf("Edit") }
        val restoringDraft = pendingReelDraftRestore?.takeIf { (it["mediaUri"] as? String) == selectedMedia.toString() }
        var selectedMusicUri by remember(selectedMedia) { mutableStateOf((restoringDraft?.get("musicUri") as? String)?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }) }
        var selectedMusicName by remember(selectedMedia) { mutableStateOf(restoringDraft?.get("musicName") as? String ?: "") }
        var musicPreviewPlayer by remember(selectedMedia) { mutableStateOf<MediaPlayer?>(null) }
        var musicPreviewPlaying by remember(selectedMedia) { mutableStateOf(false) }
        DisposableEffect(selectedMedia) {
            onDispose {
                runCatching { musicPreviewPlayer?.stop() }
                runCatching { musicPreviewPlayer?.release() }
                musicPreviewPlayer = null
            }
        }
        var trimStart by remember(selectedMedia) { mutableFloatStateOf((restoringDraft?.get("trimStart") as? Number)?.toFloat() ?: 0f) }
        var trimEnd by remember(selectedMedia) { mutableFloatStateOf((restoringDraft?.get("trimEnd") as? Number)?.toFloat() ?: 1f) }
        var reelSpeed by remember(selectedMedia) { mutableFloatStateOf((restoringDraft?.get("reelSpeed") as? Number)?.toFloat() ?: 1f) }
        LaunchedEffect(selectedMedia) { if (restoringDraft != null) pendingReelDraftRestore = null }
        var textColor by remember(selectedMedia) { mutableStateOf(Color.White) }
        var textStyleIndex by remember(selectedMedia) { mutableIntStateOf(0) }
        var textOffsetX by remember(selectedMedia) { mutableFloatStateOf(0f) }
        var textOffsetY by remember(selectedMedia) { mutableFloatStateOf(0f) }
        var textScale by remember(selectedMedia) { mutableFloatStateOf(1f) }
        var stickerCategory by remember { mutableStateOf("Emoji") }
        val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching { musicPreviewPlayer?.stop() }
                runCatching { musicPreviewPlayer?.release() }
                musicPreviewPlayer = null
                musicPreviewPlaying = false
                selectedMusicUri = uri
                selectedMusicName = runCatching {
                    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Selected audio"
                runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            } else {
                musicPreviewPlaying = false
            }
        }
        Dialog(
            onDismissRequest = {
                selectedMedia = null
                mediaType = ""
                if (initialPicker == "media") onClose()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = Color.Black) {
                Column(Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = {
                            selectedMedia = null
                            mediaType = ""
                            if (initialPicker == "media") onClose()
                        }) { Text("Cancel", color = Color.White, style = MaterialTheme.typography.titleMedium) }
                        Text("Edit Reel", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(64.dp))
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AndroidView(
                            factory = { viewContext ->
                                VideoView(viewContext).apply {
                                    setVideoURI(selectedMedia)
                                    setOnPreparedListener { player ->
                                        player.isLooping = true
                                        editorPlayer = player
                                        editorDuration = player.duration.coerceAtLeast(0)
                                        player.setVolume(if (videoMuted) 0f else 1f, if (videoMuted) 0f else 1f)
                                        start()
                                    }
                                }
                            },
                            update = { view ->
                                editorPlayer?.setVolume(if (videoMuted) 0f else 1f, if (videoMuted) 0f else 1f)
                                if (editorPlaying && !view.isPlaying) view.start()
                                if (!editorPlaying && view.isPlaying) view.pause()
                            },
                            modifier = Modifier.fillMaxWidth().aspectRatio(9f / 16f)
                        )
                        if (reelOverlayText.isNotBlank()) {
                            Text(
                                reelOverlayText,
                                color = textColor,
                                fontWeight = if (textStyleIndex == 0) FontWeight.Bold else FontWeight.Medium,
                                fontStyle = if (textStyleIndex == 1) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                                style = MaterialTheme.typography.headlineSmall.copy(fontSize = (28f * textScale).sp),
                                modifier = Modifier.align(Alignment.Center)
                                    .graphicsLayer {
                                        translationX = textOffsetX
                                        translationY = textOffsetY
                                    }
                                    .pointerInput(reelOverlayText) {
                                        detectTransformGestures { _, pan, zoomChange, _ ->
                                            textOffsetX += pan.x
                                            textOffsetY += pan.y
                                            textScale = (textScale * zoomChange).coerceIn(0.45f, 3.5f)
                                        }
                                    }
                                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            )
                        }
                        if (reelSticker.isNotBlank()) {
                            Text(reelSticker, style = MaterialTheme.typography.displayMedium,
                                modifier = Modifier.align(Alignment.Center).graphicsLayer {
                                    translationX = textOffsetX
                                    translationY = textOffsetY + 72f
                                })
                        }
                        if (editorToolPanel == "Text") {
                            Surface(
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.92f).padding(10.dp),
                                color = Color.Black.copy(alpha = 0.78f), shape = RoundedCornerShape(14.dp)
                            ) {
                                OutlinedTextField(
                                    value = reelOverlayText,
                                    onValueChange = { reelOverlayText = it },
                                    modifier = Modifier.fillMaxWidth().padding(6.dp),
                                    placeholder = { Text("Write text on your Reel...", color = Color.LightGray) },
                                    singleLine = false,
                                    colors = androidx.compose.material3.TextFieldDefaults.colors(
                                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.White, unfocusedIndicatorColor = Color.LightGray
                                    )
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center) {
                        IconButton(onClick = {
                            editorPlaying = !editorPlaying
                            if (editorPlaying) editorPlayer?.start() else editorPlayer?.pause()
                        }) {
                            Icon(if (editorPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play or pause", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        Text(if (editorDuration > 0) "00:" + (editorDuration / 1000).toString().padStart(2, '0') else "Video preview",
                            color = Color.White)
                    }
                    Box(Modifier.fillMaxWidth().height(72.dp).padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color(0xFF242424))) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(7) { index ->
                                Box(Modifier.weight(1f).fillMaxHeight(0.78f).clip(RoundedCornerShape(4.dp))
                                    .background(if (index % 2 == 0) Color(0xFF555555) else Color(0xFF383838)),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Movie, contentDescription = null, tint = Color.LightGray)
                                }
                            }
                        }
                    }
                    Slider(
                        value = editorProgress,
                        onValueChange = {
                            editorProgress = it
                            if (editorDuration > 0) editorPlayer?.seekTo((editorDuration * it).toInt())
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White,
                            inactiveTrackColor = Color.DarkGray)
                    )
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf("Audio", "Edit", "Effects", "Text", "Stickers").forEach { tool ->
                            Column(Modifier.width(62.dp).clickable { editorToolPanel = tool },
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(48.dp).clip(CircleShape)
                                    .background(if (editorToolPanel == tool) Color(0xFF444444) else Color(0xFF1D1D1D)),
                                    contentAlignment = Alignment.Center) {
                                    Icon(when (tool) {
                                        "Audio" -> Icons.Default.MusicNote
                                        "Edit" -> Icons.Default.ContentCut
                                        "Effects" -> Icons.Default.AutoAwesome
                                        "Text" -> Icons.Default.TextFields
                                        else -> Icons.Default.EmojiEmotions
                                    }, contentDescription = tool, tint = Color.White, modifier = Modifier.size(26.dp))
                                }
                                Text(tool, color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Surface(Modifier.fillMaxWidth().weight(0.62f, fill = false), color = Color(0xFF151515),
                        shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (editorToolPanel) {
                                "Audio" -> {
                                    Text("Music Library", color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("Choose a song from audio files on your device", color = Color.LightGray,
                                        style = MaterialTheme.typography.labelSmall)
                                    Button(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Default.LibraryMusic, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (selectedMusicUri == null) "Browse Music Library" else "Change song")
                                    }
                                    if (selectedMusicName.isNotBlank()) {
                                        Text("Selected: $selectedMusicName", color = Color.White, maxLines = 1)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedButton(onClick = {
                                                val uri = selectedMusicUri ?: return@OutlinedButton
                                                if (musicPreviewPlaying) {
                                                    runCatching { musicPreviewPlayer?.pause() }
                                                    musicPreviewPlaying = false
                                                } else {
                                                    runCatching {
                                                        if (musicPreviewPlayer == null) {
                                                            musicPreviewPlayer = MediaPlayer().apply {
                                                                setDataSource(context, uri)
                                                                setOnCompletionListener {
                                                                    musicPreviewPlaying = false
                                                                    runCatching { it.seekTo(0) }
                                                                }
                                                                prepare()
                                                            }
                                                        }
                                                        musicPreviewPlayer?.start()
                                                        musicPreviewPlaying = true
                                                    }.onFailure {
                                                        musicPreviewPlaying = false
                                                        message = "Unable to preview this audio file."
                                                    }
                                                }
                                            }) {
                                                Icon(if (musicPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (musicPreviewPlaying) "Pause preview" else "Preview song")
                                            }
                                            TextButton(onClick = {
                                                runCatching { musicPreviewPlayer?.stop() }
                                                runCatching { musicPreviewPlayer?.release() }
                                                musicPreviewPlayer = null
                                                musicPreviewPlaying = false
                                                selectedMusicUri = null
                                                selectedMusicName = ""
                                            }) { Text("Remove", color = Color.LightGray) }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = videoMuted, onCheckedChange = {
                                            videoMuted = it
                                            editorPlayer?.setVolume(if (it) 0f else 1f, if (it) 0f else 1f)
                                        })
                                        Text("Mute original video audio", color = Color.White)
                                    }
                                    Text("Selected music is mixed into the rendered Reel. Original audio can be muted above.",
                                        color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                }
                                "Edit" -> {
                                    Text("Trim clip", color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("Start " + (trimStart * 100).toInt() + "%  •  End " + (trimEnd * 100).toInt() + "%",
                                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                                    Text("Start point", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Slider(value = trimStart, onValueChange = { trimStart = it.coerceAtMost(trimEnd - 0.05f) },
                                        valueRange = 0f..0.95f)
                                    Text("End point", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                    Slider(value = trimEnd, onValueChange = { trimEnd = it.coerceAtLeast(trimStart + 0.05f) },
                                        valueRange = 0.05f..1f)
                                    Text("Speed", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                                            FilterChip(selected = reelSpeed == speed, onClick = { reelSpeed = speed },
                                                label = { Text(speed.toString() + "x") })
                                        }
                                    }
                                    Text("Trim and playback speed are applied when you tap Render & Next.",
                                        color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                }
                                "Effects" -> {
                                    Text("Choose an effect", color = Color.White, fontWeight = FontWeight.Bold)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("Original", "Warm", "Cool", "B&W", "Vivid", "Vintage", "Fade", "Glow").forEach { effect ->
                                            FilterChip(selected = reelEffect == effect, onClick = { reelEffect = effect },
                                                label = { Text(effect) })
                                        }
                                    }
                                    Text("Selected: $reelEffect", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                }
                                "Text" -> {
                                    Text("Type in the box on the Reel, then drag the text or pinch to resize it.",
                                        color = Color.White, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(Color.White, Color.Yellow, Color.Cyan, Color(0xFFFF6B6B)).forEach { color ->
                                            Box(Modifier.size(30.dp).clip(CircleShape).background(color)
                                                .border(if (textColor == color) 3.dp else 1.dp, Color.White, CircleShape)
                                                .clickable { textColor = color })
                                        }
                                        listOf("Bold", "Italic", "Outline").forEachIndexed { index, style ->
                                            FilterChip(selected = textStyleIndex == index, onClick = { textStyleIndex = index },
                                                label = { Text(style) })
                                        }
                                    }
                                }
                                "Stickers" -> {
                                    Text("Stickers", color = Color.White, fontWeight = FontWeight.Bold)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("Emoji", "Reactions", "Love", "Celebration", "Objects").forEach { category ->
                                            FilterChip(selected = stickerCategory == category,
                                                onClick = { stickerCategory = category }, label = { Text(category) })
                                        }
                                    }
                                    val stickers = when (stickerCategory) {
                                        "Reactions" -> listOf("👍","👏","🙏","😂","😍","😮","😢","🔥","💯","❤️")
                                        "Love" -> listOf("❤️","💕","💖","💘","💝","💞","💗","💓")
                                        "Celebration" -> listOf("🎉","🎂","🎊","🥳","🎈","✨","🏆","🌟")
                                        "Objects" -> listOf("🎧","🎸","⚽","📱","🚗","☕","🌹","🎁")
                                        else -> listOf("😀","😂","🥰","😍","😎","🤔","😜","😭","🔥","👏","🙏","💯")
                                    }
                                    LazyVerticalGrid(columns = GridCells.Fixed(5), modifier = Modifier.height(112.dp)) {
                                        items(stickers.size) { index ->
                                            Text(stickers[index], modifier = Modifier.fillMaxWidth().clickable {
                                                reelSticker = stickers[index]
                                            }.padding(6.dp), style = MaterialTheme.typography.headlineSmall,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                        }
                                    }
                                    if (reelSticker.isNotBlank()) Text("Selected: $reelSticker", color = Color.White)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(enabled = !reelExporting, onClick = {
                            val source = selectedMedia
                            if (source == null) reelExportError = "Select a video before saving the draft."
                            else {
                                val stableSource = runCatching { persistReelDraftVideo(context, source) }
                                    .getOrElse { reelExportError = "Could not keep this video for drafts: " + (it.localizedMessage ?: "Try again."); return@OutlinedButton }
                                val draftData = hashMapOf<String, Any>(
                                    "uid" to uid,
                                    "mediaUri" to stableSource.toString(), "mediaType" to "video",
                                    "text" to postText, "audience" to reelAudience, "location" to reelLocation,
                                    "tags" to reelTags, "affiliateLink" to reelAffiliateLink, "playlist" to reelPlaylist,
                                    "overlayText" to reelOverlayText, "sticker" to reelSticker, "effect" to reelEffect,
                                    "trimStart" to trimStart.toDouble(), "trimEnd" to trimEnd.toDouble(),
                                    "reelSpeed" to reelSpeed.toDouble(), "musicUri" to (selectedMusicUri?.toString() ?: ""),
                                    "musicName" to selectedMusicName, "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                )
                                val drafts = FirebaseFirestore.getInstance().collection("users").document(uid).collection("reelDrafts")
                                val existingDraftId = restoringDraft?.get("id") as? String
                                val saveTask = if (!existingDraftId.isNullOrBlank()) {
                                    drafts.document(existingDraftId).set(draftData, com.google.firebase.firestore.SetOptions.merge())
                                } else {
                                    drafts.add(draftData)
                                }
                                saveTask.addOnSuccessListener { message = "Reel draft saved with edit settings." }
                                    .addOnFailureListener { reelExportError = "Draft save failed: " + (it.localizedMessage ?: "Try again.") }
                            }
                        }) { Icon(Icons.Default.Save, contentDescription = null); Spacer(Modifier.width(5.dp)); Text("Save draft") }
                        Button(enabled = !reelExporting, onClick = {
                            val source = selectedMedia
                            if (source == null) reelExportError = "Select a video before continuing."
                            else {
                                reelExporting = true
                                reelExportError = ""
                                runCatching { musicPreviewPlayer?.pause() }
                                musicPreviewPlaying = false
                                exportEditedReel(context, source, selectedMusicUri, trimStart, trimEnd, editorDuration.toLong(), reelSpeed, videoMuted) { result ->
                                    reelExporting = false
                                    result.onSuccess { file -> selectedMedia = Uri.fromFile(file); reelStage = "settings" }
                                        .onFailure { failure -> reelExportError = "Reel export failed: " + (failure.localizedMessage ?: failure.message ?: "Unknown error") }
                                }
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1685FF)),
                            shape = CircleShape, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp)) {
                            if (reelExporting) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            else { Text("Render & Next", color = Color.White, fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)); Icon(Icons.Default.ArrowForward, contentDescription = "Render Reel", tint = Color.White) }
                        }
                    }
                }
            }
        }
    }

    if (showReelCreator) {
        CreateStoryDialog(uid, displayName, onDismiss = { showReelCreator = false }, publishAsReel = true)
    }
    if (showPostCropDialog && selectedMedia != null && mediaType == "image") {
        PhotoCropDialog(
            uri = selectedMedia!!,
            isCover = true,
            onCancel = { showPostCropDialog = false },
            onSave = { _, croppedBytes ->
                val croppedFile = java.io.File(context.cacheDir, "ppa_post_crop_" + System.currentTimeMillis() + ".jpg")
                croppedFile.writeBytes(croppedBytes)
                val croppedUri = Uri.fromFile(croppedFile)
                selectedMedia = croppedUri
                if (selectedPostPhotos.isNotEmpty() && selectedPostPhotoIndex in selectedPostPhotos.indices) {
                    selectedPostPhotos = selectedPostPhotos.toMutableList().also { it[selectedPostPhotoIndex] = croppedUri }
                }
                selectedPhotoFilter = "Original"
                photoBrightness = 0f
                photoContrast = 1f
                photoSaturation = 1f
                showPostCropDialog = false
                message = "Photo cropped. You can now share it."
            }
        )
    }
    DisposableEffect(uid) {
        val friendReg = FirebaseFirestore.getInstance().collection("friends").document(uid).collection("list")
            .addSnapshotListener { snap, _ ->
                availableTagFriends = snap?.documents?.map { doc ->
                    PPAUser(doc.id, doc.getString("displayName") ?: "Friend", doc.getString("photoUrl") ?: "")
                } ?: emptyList()
            }
        val groupReg = FirebaseFirestore.getInstance().collection("groups")
            .whereArrayContains("memberIds", uid)
            .addSnapshotListener { snap, _ ->
                availableTagGroups = snap?.documents?.map { doc ->
                    mapOf("id" to doc.id, "name" to (doc.getString("name") ?: doc.getString("groupName") ?: "Group"))
                } ?: emptyList()
            }
        onDispose { friendReg.remove(); groupReg.remove() }
    }
    if (showShareToGroupsSettings) {
        ShareToGroupsSettingsDialog(
            enabled = shareGroupsEnabled,
            frequency = shareGroupsFrequency,
            onDismiss = { showShareToGroupsSettings = false },
            onEnabledChange = { enabled ->
                shareGroupsEnabled = enabled
                reelShareToGroups = enabled
                FirebaseFirestore.getInstance().collection("users").document(uid)
                    .collection("settings").document("shareToGroups")
                    .set(mapOf("enabled" to enabled, "frequency" to shareGroupsFrequency))
                    .addOnFailureListener { message = "Could not save group sharing settings: " + it.localizedMessage }
            },
            onFrequencySave = { frequency ->
                shareGroupsFrequency = frequency
                FirebaseFirestore.getInstance().collection("users").document(uid)
                    .collection("settings").document("shareToGroups")
                    .set(mapOf("enabled" to shareGroupsEnabled, "frequency" to frequency))
                    .addOnFailureListener { message = "Could not save sharing frequency: " + it.localizedMessage }
            }
        )
    }
    if (showFeelingPicker) {
        FeelingActivityPickerDialog(
            current = selectedStatusTag,
            onDismiss = { showFeelingPicker = false },
            onClear = {
                selectedStatusTag = null
                selectedFeeling = ""
                showFeelingPicker = false
            },
            onSelected = { tag ->
                selectedStatusTag = tag
                selectedFeeling = tag.displayText()
                showFeelingPicker = false
                message = ""
            }
        )
    }
    LaunchedEffect(showLiveEligibility) {
        if (showLiveEligibility) {
            val firestore = FirebaseFirestore.getInstance()
            firestore.collection("users").document(uid).get().addOnSuccessListener { user ->
                val created = user.getTimestamp("createdAt")?.toDate()
                    ?: user.getTimestamp("accountCreatedAt")?.toDate()
                liveAccountAgeDays = created?.let { ((System.currentTimeMillis() - it.time) / 86400000L).toInt().coerceAtLeast(0) } ?: 0
                firestore.collection("followers").document(uid).collection("list").get()
                    .addOnSuccessListener { followers ->
                        liveFollowerCount = followers.size()
                        liveEligibilityLoading = false
                    }.addOnFailureListener { liveEligibilityError = "Unable to verify followers."; liveEligibilityLoading = false }
            }.addOnFailureListener { liveEligibilityError = "Unable to verify account age."; liveEligibilityLoading = false }
        }
    }
    if (showLiveEligibility) {
        AlertDialog(onDismissRequest = { showLiveEligibility = false },
            title = { Text("Live video eligibility") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (liveEligibilityLoading) CircularProgressIndicator()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (liveAccountAgeDays >= 60) Icons.Default.CheckCircle else Icons.Default.Lock,
                            contentDescription = null, tint = if (liveAccountAgeDays >= 60) Color(0xFF1976D2) else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Column { Text("Account must be at least 60 days old", fontWeight = FontWeight.SemiBold)
                            Text(if (liveAccountAgeDays >= 60) "Met ($liveAccountAgeDays days)" else "Not met ($liveAccountAgeDays / 60 days)", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (liveFollowerCount >= 100) Icons.Default.CheckCircle else Icons.Default.Lock,
                            contentDescription = null, tint = if (liveFollowerCount >= 100) Color(0xFF1976D2) else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Column { Text("At least 100 followers", fontWeight = FontWeight.SemiBold)
                            Text(if (liveFollowerCount >= 100) "Met ($liveFollowerCount followers)" else "Not met ($liveFollowerCount / 100 followers)", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (liveEligibilityError.isNotBlank()) Text(liveEligibilityError, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !liveEligibilityLoading && liveAccountAgeDays >= 60 && liveFollowerCount >= 100,
                    onClick = { showLiveEligibility = false; showLiveCamera = true }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showLiveEligibility = false }) { Text("OK") } })
    }
    if (showLiveCamera) {
        LiveCameraPreviewScreen(onClose = { showLiveCamera = false })
    }
    if (showPostBackgroundPicker) {
        val styleOptions = listOf(
            "birthday-photo" to "Birthday Cake", "candle-photo" to "Candlelight",
            "petals-photo" to "Floating Petals", "flower-mist" to "Flower Mist",
            "sunset-pier-photo" to "Sunset Pier", "pastel-shapes" to "Pastel Shapes",
            "silk-blue" to "Blue Silk", "watercolor-paper" to "Watercolor",
            "silk-rose-photo" to "Rose Silk", "night-dunes" to "Night Dunes",
            "floral-marble" to "Floral Marble", "clouds" to "Dream Clouds",
            "wave-coral" to "Coral Waves", "lime-wave" to "Lime Waves",
            "golden-leaf" to "Golden Leaves", "lavender-flower" to "Lavender Bloom",
            "mint-texture" to "Mint Texture", "confetti-photo" to "Confetti",
            "bokeh-photo" to "Color Bokeh", "pastel-rainbow" to "Pastel Rainbow"
        )
        ModalBottomSheet(onDismissRequest = { showPostBackgroundPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().heightIn(min = 360.dp, max = 560.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(48.dp))
                    Text("Style", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { showPostBackgroundPicker = false }) {
                        Icon(Icons.Default.Check, contentDescription = "Done", tint = Color.Black)
                    }
                }
                LazyVerticalGrid(columns = GridCells.Fixed(5), modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item(key = "no-background") {
                        val selected = postBackgroundStyle.isBlank() && postBackgroundColor == null
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                            .border(if (selected) 3.dp else 1.dp, if (selected) Color.Black else MaterialTheme.colorScheme.outline.copy(alpha = .25f), RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { postBackgroundStyle = ""; postBackgroundColor = null },
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Block, contentDescription = "No background", tint = Color.Black,
                                modifier = Modifier.size(30.dp))
                        }
                    }
                    items(styleOptions.size, key = { styleOptions[it].first }) { index ->
                        val (style, title) = styleOptions[index]
                        val selected = postBackgroundStyle == style
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                            .border(if (selected) 3.dp else 1.dp, if (selected) Color.Black else MaterialTheme.colorScheme.outline.copy(alpha = .18f), RoundedCornerShape(16.dp))
                            .clickable { postBackgroundStyle = style; postBackgroundColor = null },
                            contentAlignment = Alignment.Center) {
                            PpaStyleTileBackground(style, Modifier.matchParentSize().clip(RoundedCornerShape(16.dp)))
                            if (selected) Icon(Icons.Default.Check, contentDescription = "Selected",
                                tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                    items(20, key = { "gradient-" + (it + 1) }) { index ->
                        val style = "gradient-${index + 1}"
                        val selected = postBackgroundStyle == style
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                            .border(if (selected) 3.dp else 1.dp,
                                if (selected) Color.Black else MaterialTheme.colorScheme.outline.copy(alpha = .2f),
                                RoundedCornerShape(16.dp))
                            .clickable { postBackgroundStyle = style; postBackgroundColor = null },
                            contentAlignment = Alignment.Center) {
                            PpaStyleTileBackground(style, Modifier.matchParentSize().clip(RoundedCornerShape(16.dp)))
                            if (selected) Icon(Icons.Default.Check, contentDescription = "Selected",
                                tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
    if (showGifPicker) {
        Dialog(onDismissRequest = { showGifPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showGifPicker = false }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                        Text("Select GIF", modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(Modifier.width(48.dp))
                    }
                    HorizontalDivider()
                    OutlinedTextField(value = gifSearch, onValueChange = { gifSearch = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                        placeholder = { Text("Search GIFs") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search GIFs") },
                        singleLine = true, shape = RoundedCornerShape(24.dp))
                    if (gifPickerLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else {
                        val filteredGifs = localGifItems.filter { it.title.contains(gifSearch, ignoreCase = true) }
                        if (filteredGifs.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(if (gifSearch.isBlank()) "No GIFs available on this device" else "No matching GIFs found")
                                    Button(onClick = { showGifPicker = false; gifPickerLauncher.launch("image/gif") }) {
                                        Text("Browse GIF files")
                                    }
                                }
                            }
                        } else {
                            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(filteredGifs.size) { index ->
                                    val gif = filteredGifs[index]
                                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            selectedMedia = gif.uri
                                            mediaType = "gif"
                                            selectedPhotoFilter = "Original"
                                            message = ""
                                            showGifPicker = false
                                        }) {
                                        AsyncImage(model = gif.uri, contentDescription = gif.title,
                                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showGifPicker = false }) { Text("Close") }
                        TextButton(onClick = { showGifPicker = false; gifPickerLauncher.launch("image/gif") }) { Text("Browse files") }
                    }
                }
            }
        }
        LaunchedEffect(showGifPicker) {
            gifPickerLoading = true
            localGifItems = withContext(Dispatchers.IO) { loadLocalGifs(context) }
            gifPickerLoading = false
        }
    }
    if (showAddTextEditor) {
        PpaAddTextEditor(
            initialText = postText,
            friends = availableTagFriends,
            onClose = { showAddTextEditor = false },
            onSave = { postText = it; showAddTextEditor = false },
            onStyleSelected = { index ->
                postBackgroundStyle = if (index == 0) "" else "gradient-$index"
                postBackgroundColor = null
            }
        )
    }
    if (showTagPicker) {
        Dialog(
            onDismissRequest = { showTagPicker = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Column(
                Modifier.fillMaxSize().background(Color.White)
                    .padding(top = 12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showTagPicker = false }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color(0xFF101828))
                    }
                    Text(
                        "Tag and collaborate",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF101828),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.width(44.dp))
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Tag people", "Invite collaborator").forEach { tab ->
                        val selected = tagPickerTab == tab
                        Surface(
                            onClick = { tagPickerTab = tab; tagSearch = "" },
                            shape = RoundedCornerShape(24.dp),
                            color = if (selected) Color(0xFFE0F0FF) else Color.Transparent
                        ) {
                            Text(
                                tab,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                color = if (selected) Color(0xFF0866C6) else Color(0xFF101828),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
                Text(
                    if (tagPickerTab == "Tag people")
                        "Friends of people you tag may see this post."
                    else "Invite someone to collaborate on this post.",
                    modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 16.dp),
                    color = Color(0xFF73777D),
                    style = MaterialTheme.typography.bodyLarge
                )
                OutlinedTextField(
                    value = tagSearch,
                    onValueChange = { tagSearch = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                    singleLine = true,
                    placeholder = { Text("Who are you with?") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color(0xFFF0F2F5),
                        focusedContainerColor = Color(0xFFF0F2F5),
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent
                    )
                )
                Text(
                    "Suggestions",
                    modifier = Modifier.padding(start = 22.dp, top = 34.dp, bottom = 14.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF101828)
                )
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 12.dp)
                ) {
                    items(
                        availableTagFriends.filter { it.name.contains(tagSearch, true) },
                        key = { it.uid }
                    ) { person ->
                        val checked = person.uid in taggedFriendIds
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                taggedFriendIds = if (checked) taggedFriendIds - person.uid else taggedFriendIds + person.uid
                                taggedFriendNames = availableTagFriends.filter { it.uid in taggedFriendIds }.map { it.name }
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserProfileAvatar(person.uid, 48.dp)
                            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                                Text(person.name, color = Color(0xFF101828), fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium)
                                Text("Friend", color = Color(0xFF73777D), style = MaterialTheme.typography.bodyMedium)
                            }
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { value ->
                                    taggedFriendIds = if (value) taggedFriendIds + person.uid else taggedFriendIds - person.uid
                                    taggedFriendNames = availableTagFriends.filter { it.uid in taggedFriendIds }.map { it.name }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0866FF))
                            )
                        }
                    }
                    if (availableTagFriends.isEmpty()) {
                        item {
                            Text(
                                "Your accepted friends will appear here.",
                                color = Color(0xFF73777D),
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    }
                    if (tagPickerTab == "Tag people" && availableTagGroups.isNotEmpty()) {
                        item {
                            Text("Groups", modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                                fontWeight = FontWeight.Bold, color = Color(0xFF101828))
                        }
                        items(
                            availableTagGroups.filter { it["name"].orEmpty().contains(tagSearch, true) },
                            key = { it["id"].orEmpty() }
                        ) { group ->
                            val id = group["id"].orEmpty()
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selectedTagGroups = if (id in selectedTagGroups) selectedTagGroups - id else selectedTagGroups + id
                                }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Groups, contentDescription = null,
                                    modifier = Modifier.size(44.dp), tint = Color(0xFF7A8491))
                                Text(group["name"].orEmpty(), Modifier.weight(1f).padding(start = 18.dp),
                                    color = Color(0xFF101828), fontWeight = FontWeight.SemiBold)
                                Checkbox(checked = id in selectedTagGroups, onCheckedChange = { value ->
                                    selectedTagGroups = if (value) selectedTagGroups + id else selectedTagGroups - id
                                })
                            }
                        }
                    }
                }
                Surface(shadowElevation = 6.dp, color = Color.White) {
                    Button(
                        onClick = { showTagPicker = false; tagSearch = ""; tagPickerTab = "Tag people" },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp)
                            .height(54.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0866FF))
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
    if (showLocationPicker) {
        LaunchedEffect(showLocationPicker, locationDraft) {
            if (!showLocationPicker) return@LaunchedEffect
            val query = locationDraft.trim()
            if (query.isBlank()) {
                locationResults = emptyList()
                locationSearching = false
                return@LaunchedEffect
            }
            kotlinx.coroutines.delay(500)
            locationSearching = true
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    val geocoder = android.location.Geocoder(context, java.util.Locale.getDefault())
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(query, 10).orEmpty().map { address ->
                        val title = address.featureName?.takeIf { it.isNotBlank() }
                            ?: address.locality?.takeIf { it.isNotBlank() }
                            ?: query
                        val subtitle = (0..address.maxAddressLineIndex).mapNotNull { index ->
                            address.getAddressLine(index)?.takeIf { it.isNotBlank() }
                        }.firstOrNull() ?: listOfNotNull(address.locality, address.adminArea, address.countryName).joinToString(", ")
                        LocationSuggestion(title, subtitle, address.latitude, address.longitude)
                    }
                }.getOrDefault(emptyList())
            }
            if (showLocationPicker && locationDraft.trim() == query) locationResults = found
            locationSearching = false
        }
        LaunchedEffect(showLocationPicker) {
            if (showLocationPicker) {
                val prefs = context.getSharedPreferences("ppa_talk_preferences", android.content.Context.MODE_PRIVATE)
                val saved = prefs.getString("recent_locations", null)
                recentLocationSuggestions = runCatching {
                    org.json.JSONArray(saved ?: "[]").let { array ->
                        (0 until array.length()).map { index ->
                            val item = array.getJSONObject(index)
                            LocationSuggestion(item.getString("title"), item.getString("subtitle"),
                                item.optDouble("lat").takeIf { !it.isNaN() },
                                item.optDouble("lng").takeIf { !it.isNaN() })
                        }
                    }
                }.getOrDefault(emptyList())
                locationPermissionGranted = androidx.core.content.ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
        }
        Dialog(
            onDismissRequest = { showLocationPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Column(Modifier.fillMaxSize().background(Color.White)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showLocationPicker = false }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.Black)
                    }
                    Text("Add location", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.Black)
                    IconButton(onClick = {
                        locationDraft = ""
                        locationResults = emptyList()
                        if (locationPermissionGranted) {
                            locationLoading = true
                            val manager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
                            val provider = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER)
                                .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
                            if (provider != null && androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                try {
                                    @Suppress("DEPRECATION")
                                    manager.requestSingleUpdate(provider, object : android.location.LocationListener {
                                        override fun onLocationChanged(location: android.location.Location) {
                                            locationLoading = false
                                            kotlinx.coroutines.MainScope().launch {
                                                val suggestion = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val geocoder = android.location.Geocoder(context, java.util.Locale.getDefault())
                                                        @Suppress("DEPRECATION")
                                                        val address = geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
                                                        LocationSuggestion(
                                                            address?.locality ?: address?.subLocality ?: "Current location",
                                                            address?.getAddressLine(0) ?: address?.countryName.orEmpty(),
                                                            location.latitude, location.longitude
                                                        )
                                                    }.getOrNull()
                                                }
                                                if (suggestion != null) currentLocationSuggestion = suggestion
                                            }
                                        }
                                        @Deprecated("Deprecated")
                                        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                                        override fun onProviderEnabled(provider: String) {}
                                        override fun onProviderDisabled(provider: String) {}
                                    }, android.os.Looper.getMainLooper())
                                } catch (_: SecurityException) { locationLoading = false }
                            } else locationLoading = false
                        } else {
                            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh location", tint = Color.Black)
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = locationDraft, onValueChange = { locationDraft = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    placeholder = { Text("Search") }, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true, shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color(0xFFF0F2F5), focusedContainerColor = Color(0xFFF0F2F5),
                        unfocusedBorderColor = Color.Transparent, focusedBorderColor = Color.Transparent
                    )
                )
                if (locationSearching) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (locationDraft.isBlank()) {
                    if (!locationPermissionGranted) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 38.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(116.dp), tint = Color(0xFF8BB8E8))
                            Text("Find places near you", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.Black)
                            Text("To see places near you, or to check in to a specific location, turn on Location Services",
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Color.Gray,
                                modifier = Modifier.padding(top = 8.dp))
                            Button(onClick = {
                                locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }, modifier = Modifier.padding(top = 18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0866FF))) { Text("Turn on") }
                        }
                    } else if (locationLoading) {
                        CircularProgressIndicator(Modifier.padding(28.dp).align(Alignment.CenterHorizontally))
                    } else {
                        currentLocationSuggestion?.let { place ->
                            Text("Current location", Modifier.padding(start = 20.dp, top = 10.dp, bottom = 6.dp),
                                fontWeight = FontWeight.Bold, color = Color.Black)
                            Row(Modifier.fillMaxWidth().clickable {
                                reelLocation = place.title
                                showLocationPicker = false
                            }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, tint = Color(0xFF0866FF))
                                Column(Modifier.padding(start = 14.dp)) {
                                    Text(place.title, fontWeight = FontWeight.Bold, color = Color.Black)
                                    Text(place.subtitle, color = Color.Gray)
                                }
                            }
                        }
                    }
                    if (recentLocationSuggestions.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                        Text("Recent places", Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.Black)
                        LazyColumn {
                            items(recentLocationSuggestions) { place ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    reelLocation = place.title
                                    showLocationPicker = false
                                }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Place, modifier = Modifier.size(42.dp), contentDescription = null,
                                        tint = Color(0xFF667085))
                                    Column(Modifier.padding(start = 14.dp)) {
                                        Text(place.title, fontWeight = FontWeight.Bold, color = Color.Black)
                                        Text(place.subtitle, color = Color.Gray)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(locationResults) { place ->
                            Row(Modifier.fillMaxWidth().clickable {
                                val updated = (listOf(place) + recentLocationSuggestions.filterNot {
                                    it.title == place.title && it.subtitle == place.subtitle
                                }).take(10)
                                recentLocationSuggestions = updated
                                val array = org.json.JSONArray()
                                updated.forEach { item ->
                                    array.put(org.json.JSONObject().put("title", item.title).put("subtitle", item.subtitle)
                                        .put("lat", item.lat ?: org.json.JSONObject.NULL).put("lng", item.lng ?: org.json.JSONObject.NULL))
                                }
                                context.getSharedPreferences("ppa_talk_preferences", android.content.Context.MODE_PRIVATE)
                                    .edit().putString("recent_locations", array.toString()).apply()
                                reelLocation = place.title
                                showLocationPicker = false
                            }.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Place, modifier = Modifier.size(42.dp), contentDescription = null,
                                    tint = Color(0xFF667085))
                                Column(Modifier.padding(start = 14.dp)) {
                                    Text(place.title, fontWeight = FontWeight.Bold, color = Color.Black)
                                    Text(place.subtitle, color = Color.Gray)
                                }
                            }
                        }
                        if (locationResults.isEmpty() && !locationSearching) {
                            item { Text("No places found. Try another search.", Modifier.padding(24.dp), color = Color.Gray) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoCropDialog(
    uri: Uri,
    isCover: Boolean,
    onCancel: () -> Unit,
    onSave: (ByteArray, ByteArray) -> Unit
) {
    val context = LocalContext.current
    val bitmap = remember(uri) {
        runCatching { context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var offsetX by remember(uri) { mutableFloatStateOf(0f) }
    var offsetY by remember(uri) { mutableFloatStateOf(0f) }
    var viewportWidth by remember { mutableIntStateOf(0) }
    var viewportHeight by remember { mutableIntStateOf(0) }
    var isCropping by remember(uri) { mutableStateOf(true) }
    var originalBytes by remember(uri) { mutableStateOf<ByteArray?>(null) }
    var croppedBytes by remember(uri) { mutableStateOf<ByteArray?>(null) }

    fun makeCrop(source: Bitmap): ByteArray {
        val outWidth = if (isCover) 1600 else 1080
        val outHeight = if (isCover) 900 else 1080
        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(output)
        canvas.drawColor(android.graphics.Color.BLACK)
        val fitScale = minOf(viewportWidth.toFloat() / source.width, viewportHeight.toFloat() / source.height)
        val imageScale = fitScale * zoom
        val frameWidth = if (isCover) minOf(viewportWidth * 0.9f, viewportHeight * 0.9f * (16f / 9f))
            else minOf(viewportWidth, viewportHeight) * 0.82f
        val frameHeight = if (isCover) frameWidth * 9f / 16f else frameWidth
        val frameLeft = (viewportWidth - frameWidth) / 2f
        val frameTop = (viewportHeight - frameHeight) / 2f
        val outputScale = outWidth.toFloat() / frameWidth
        val imageLeft = viewportWidth / 2f + offsetX - source.width * imageScale / 2f
        val imageTop = viewportHeight / 2f + offsetY - source.height * imageScale / 2f
        val matrix = Matrix().apply {
            setScale(imageScale * outputScale, imageScale * outputScale)
            postTranslate((imageLeft - frameLeft) * outputScale, (imageTop - frameTop) * outputScale)
        }
        canvas.drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        val stream = java.io.ByteArrayOutputStream()
        output.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        output.recycle()
        return stream.toByteArray()
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            if (bitmap == null) {
                Column(Modifier.padding(20.dp)) {
                    Text("Image open nahi ho paayi. Dusri photo select karein.", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onCancel) { Text("Close") }
                }
            } else if (isCropping) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onCancel) { Text("‹ Back") }
                        Text("Crop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            val original = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            if (original != null) {
                                originalBytes = original
                                croppedBytes = makeCrop(bitmap)
                                isCropping = false
                            }
                        }, enabled = viewportWidth > 0 && viewportHeight > 0) { Text("DONE") }
                    }
                    Text("Puri photo ko drag aur pinch karke frame mein set karein.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(
                        Modifier.fillMaxWidth().height(480.dp)
                            .background(Color(0xFF292929))
                            .onSizeChanged { viewportWidth = it.width; viewportHeight = it.height }
                            .pointerInput(uri) {
                                detectTransformGestures { _, pan, zoomChange, _ ->
                                    zoom = (zoom * zoomChange).coerceIn(0.25f, 6f)
                                    offsetX += pan.x
                                    offsetY += pan.y
                                }
                            }
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Full original photo for cropping",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = offsetX
                                translationY = offsetY
                            }
                        )
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                            val frameWidth = if (isCover) minOf(size.width * 0.9f, size.height * 0.9f * (16f / 9f))
                                else minOf(size.width, size.height) * 0.82f
                            val frameHeight = if (isCover) frameWidth * 9f / 16f else frameWidth
                            val left = (size.width - frameWidth) / 2f
                            val top = (size.height - frameHeight) / 2f
                            val frameRect = androidx.compose.ui.geometry.Rect(left, top, left + frameWidth, top + frameHeight)
                            val mask = androidx.compose.ui.graphics.Path().apply {
                                fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                                if (isCover) addRect(frameRect) else addOval(frameRect)
                            }
                            drawPath(mask, Color.Black.copy(alpha = 0.58f))
                            if (isCover) {
                                drawRect(Color(0xFF1877F2), topLeft = androidx.compose.ui.geometry.Offset(left, top),
                                    size = androidx.compose.ui.geometry.Size(frameWidth, frameHeight),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
                            } else {
                                drawCircle(Color(0xFF1877F2), radius = frameWidth / 2f, center = frameRect.center,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
                            }
                        }
                    }
                    Text("Zoom", style = MaterialTheme.typography.labelLarge)
                    Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 0.25f..6f)
                    OutlinedButton(onClick = { zoom = 1f; offsetX = 0f; offsetY = 0f }, modifier = Modifier.fillMaxWidth()) {
                        Text("Reset position")
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { isCropping = true }) { Text("‹ Crop") }
                        Text("Preview", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        Button(onClick = {
                            val original = originalBytes
                            val crop = croppedBytes
                            if (original != null && crop != null) onSave(original, crop)
                        }) { Text("SAVE") }
                    }
                    Text("Preview your ${if (isCover) "cover" else "profile"} photo",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    croppedBytes?.let { bytes ->
                        val preview = remember(bytes) {
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        }
                        if (preview != null) {
                            Image(bitmap = preview, contentDescription = "Final photo preview",
                                modifier = Modifier.fillMaxWidth()
                                    .aspectRatio(if (isCover) 16f / 9f else 1f)
                                    .clip(if (isCover) MaterialTheme.shapes.medium else CircleShape),
                                contentScale = ContentScale.Crop)
                        }
                    }
                    OutlinedButton(onClick = { isCropping = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Crop / Adjust again")
                    }
                    TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
                }
            }
        }
    }
}

@Composable
private fun LiveCameraPreviewScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var cameraPermission by remember { mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var audioPermission by remember { mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var permissionRequested by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        cameraPermission = result[android.Manifest.permission.CAMERA] == true
        audioPermission = result[android.Manifest.permission.RECORD_AUDIO] == true
    }
    var cameraProvider by remember { mutableStateOf<androidx.camera.lifecycle.ProcessCameraProvider?>(null) }
    var previewView by remember { mutableStateOf<androidx.camera.view.PreviewView?>(null) }
    var lensFacing by remember { mutableIntStateOf(androidx.camera.core.CameraSelector.LENS_FACING_BACK) }
    var flashOn by remember { mutableStateOf(false) }
    var micMuted by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf("") }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(Unit) {
        if (!cameraPermission || !audioPermission) {
            permissionRequested = true
            permissionLauncher.launch(arrayOf(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO))
        }
    }
    LaunchedEffect(cameraPermission, lensFacing, previewView) {
        val view = previewView ?: return@LaunchedEffect
        if (!cameraPermission) return@LaunchedEffect
        val providerFuture = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                val preview = androidx.camera.core.Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val selector = androidx.camera.core.CameraSelector.Builder().requireLensFacing(lensFacing).build()
                provider.unbindAll()
                val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
                camera.cameraInfo.hasFlashUnit().also { hasFlash ->
                    if (!hasFlash) flashOn = false
                }
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(context))
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (cameraPermission) {
                androidx.compose.ui.viewinterop.AndroidView(factory = { view ->
                    androidx.camera.view.PreviewView(view).also { previewView = it }
                }, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Camera permission is required.", color = Color.White)
                }
            }
            Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) }
                    Text("Live video setup", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    TextButton(onClick = { flashOn = !flashOn }, enabled = cameraPermission) { Text(if (flashOn) "Flash on" else "Flash off", color = Color.White) }
                    TextButton(onClick = { lensFacing = if (lensFacing == androidx.camera.core.CameraSelector.LENS_FACING_BACK) androidx.camera.core.CameraSelector.LENS_FACING_FRONT else androidx.camera.core.CameraSelector.LENS_FACING_BACK }, enabled = cameraPermission) { Text("Rotate camera", color = Color.White) }
                    TextButton(onClick = { micMuted = !micMuted }, enabled = audioPermission) { Text(if (micMuted) "Mic muted" else "Mute mic", color = Color.White) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.material3.OutlinedTextField(value = description, onValueChange = { description = it },
                        modifier = Modifier.fillMaxWidth(), placeholder = { Text("Tap to add a description…") },
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0x55000000), unfocusedContainerColor = Color(0x55000000),
                            focusedPlaceholderColor = Color.LightGray, unfocusedPlaceholderColor = Color.LightGray))
                    Text("Public audience", color = Color.White)
                    Button(onClick = { /* LiveKit connection will be added later. */ },
                        modifier = Modifier.fillMaxWidth(), enabled = cameraPermission) {
                        Text("Go live (streaming not connected yet)")
                    }
                }
            }
        }
    }
}

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(uid: String, email: String, initialName: String, modifier: Modifier = Modifier, onOpenProfileSettings: () -> Unit = {}, onOpenHighlights: () -> Unit = {}, onOpenFriends: () -> Unit = {}) {
    val context = LocalContext.current
    var displayName by remember { mutableStateOf(initialName) }
    var username by remember { mutableStateOf("") }
    var profileVisibility by remember { mutableStateOf("public") }
    var usernameCheckMessage by remember { mutableStateOf("") }
    var usernameIsTaken by remember { mutableStateOf(false) }
    var bio by remember { mutableStateOf("") }
    var dateOfBirth by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var hobby by remember { mutableStateOf("") }
    var school by remember { mutableStateOf("") }
    var favoritePlace by remember { mutableStateOf("") }
    var hometown by remember { mutableStateOf("") }
    var currentCity by remember { mutableStateOf("") }
    var work by remember { mutableStateOf("") }
    var education by remember { mutableStateOf("") }
    var relationshipStatus by remember { mutableStateOf("") }
    var interests by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf("") }
    var coverPhotoUrl by remember { mutableStateOf("") }
    var photoOriginalUrl by remember { mutableStateOf("") }
    var coverPhotoOriginalUrl by remember { mutableStateOf("") }
    var profileHighlightAlbums by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var postCount by remember { mutableStateOf(0) }
    var friendCount by remember { mutableStateOf(0) }
    var professionalDashboardEnabled by remember { mutableStateOf(false) }
    var followerCount by remember { mutableStateOf(0) }
    var followingCount by remember { mutableStateOf(0) }
    var profileTab by remember { mutableStateOf("All") }
    var galleryItems by remember { mutableStateOf(emptyList<ProfileGalleryItem>()) }
    var savedProfilePhotoItems by remember { mutableStateOf(emptyList<ProfileGalleryItem>()) }
    var galleryFilter by remember { mutableStateOf("All photos") }
    var selectedGalleryItem by remember { mutableStateOf<ProfileGalleryItem?>(null) }
    var showGalleryOptions by remember { mutableStateOf(false) }
    var showPhotoCaptionEditor by remember { mutableStateOf(false) }
    var photoCaptionDraft by remember { mutableStateOf("") }
    var showPhotoDeleteConfirm by remember { mutableStateOf(false) }
    var showPhotoPrivacyEditor by remember { mutableStateOf(false) }
    var photoPrivacyDraft by remember { mutableStateOf("public") }
    var photoActionBusy by remember { mutableStateOf(false) }
    var showPhotoTagView by remember { mutableStateOf(false) }
    var showPhotoLocationPicker by remember { mutableStateOf(false) }
    var photoLocationDraft by remember { mutableStateOf("") }
    var photoLocation by remember { mutableStateOf("") }
    var photoLocationResults by remember { mutableStateOf<List<LocationSuggestion>>(emptyList()) }
    var photoLocationSearching by remember { mutableStateOf(false) }
    var photoTagNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var photoLiked by remember { mutableStateOf(false) }
    var photoLikeCount by remember { mutableIntStateOf(0) }
    var showPhotoComments by remember { mutableStateOf(false) }
    var showStoryComposer by remember { mutableStateOf(false) }
    var showProfileReelCreator by remember { mutableStateOf(false) }
    var showProfileSetup by remember { mutableStateOf(false) }
    var photoEditorUri by remember { mutableStateOf<Uri?>(null) }
    var photoEditorIsCover by remember { mutableStateOf(false) }
    var showProfilePhotoOptions by remember { mutableStateOf(false) }
    var showCoverPhotoOptions by remember { mutableStateOf(false) }
    var showPhotoLibraryPicker by remember { mutableStateOf(false) }
    var photoLibraryTarget by remember { mutableStateOf("cover") }
    var photoLibraryTab by remember { mutableStateOf("Photos of you") }
    var photoLibraryAlbum by remember { mutableStateOf<String?>(null) }

    fun openGalleryItem(item: ProfileGalleryItem) {
        val path = item.securePath?.takeIf { it.isNotBlank() }
            ?: firebaseStorageObjectPath(item.url)
            ?: item.url.takeIf { it.contains("/") }
        // Synthetic current-profile/current-cover cards are not post documents.
        // Resolve those through the profile-media callable; uploaded gallery entries
        // (including legacy photos and Reels) must use their own Firestore post ID.
        // Profile/cover album documents live in users/{uid}/profilePhotos,
        // not the posts collection. Route them through the profile-media callable
        // even when their Firestore document ID is not a synthetic current-* ID.
        val isCurrentProfileCard = item.id == "current-profile" ||
            item.id == "current-cover" || item.id == "current-profile-preview" ||
            item.id == "current-cover-preview" ||
            item.category == "Profile pictures" || item.category == "Cover photos"
        // The profile-media callable only accepts the canonical original_<timestamp>.jpg
        // object stored in publicProfiles. Older profiles may have only a display URL;
        // in that case open the already-authorized display URL instead of sending an
        // invalid display_<timestamp>.jpg path to the original-media endpoint.
        // Historical profile album entries are not necessarily the CURRENT
        // profile original, so getSecureProfileMediaUrl cannot authorize all of them.
        // Refresh each album entry's own display object URL instead.
        if (item.category == "Profile pictures" || item.category == "Cover photos") {
            val expectedDisplayFolder = if (item.category == "Cover photos") "cover_photos" else "profile_photos"
            val displayPath = firebaseStorageObjectPath(item.url).orEmpty()
            // Album entries are historical display objects, not necessarily the current
            // original. Refresh their own object URL directly; do not send their Firestore
            // album document IDs to the posts-media callable.
            if (displayPath.startsWith("$expectedDisplayFolder/$uid/") &&
                !displayPath.substringAfterLast('/').startsWith("original_")) {
                FirebaseStorage.getInstance().reference.child(displayPath).downloadUrl
                    .addOnSuccessListener { freshUrl ->
                        selectedGalleryItem = item.copy(url = freshUrl.toString(), securePath = null)
                    }
                    .addOnFailureListener { error ->
                        android.util.Log.e("PpaProfileGallery", "Album display URL refresh failed category=${item.category} id=${item.id}", error)
                        message = error.localizedMessage ?: "Photo Storage URL refresh nahi ho paya."
                        isError = true
                    }
                return
            }
        }
        if (isCurrentProfileCard) {
            val expectedFolder = if (item.id.contains("cover")) "cover_photos" else "profile_photos"
            val validOriginalPath = path.orEmpty().matches(
                Regex("^" + expectedFolder + "/" + Regex.escape(uid) + "/original_[A-Za-z0-9_.-]+$")
            )
            if (!validOriginalPath) {
                val displaySource = item.url.takeIf { it.isNotBlank() }
                    ?: path.orEmpty()
                if (displaySource.isNotBlank()) {
                    // Legacy cover/profile records may not use original_<timestamp>.jpg.
                    // Resolve their own display object directly rather than showing a
                    // misleading profile-photo error or opening a blank gallery tile.
                    val displayPath = firebaseStorageObjectPath(displaySource) ?: displaySource
                    FirebaseStorage.getInstance().reference.child(displayPath).downloadUrl
                        .addOnSuccessListener { freshUrl ->
                            selectedGalleryItem = item.copy(url = freshUrl.toString(), securePath = null)
                        }
                        .addOnFailureListener { error ->
                            android.util.Log.e("PpaProfileGallery", "Legacy profile/cover display URL refresh failed id=${item.id} path=$displayPath", error)
                            message = error.localizedMessage ?: "Profile/cover photo URL resolve nahi ho paya."
                            isError = true
                        }
                } else {
                    message = if (item.id.contains("cover")) "Cover photo URL nahi mila. Cover photo dobara upload karein."
                        else "Profile photo URL nahi mila. Profile photo dobara upload karein."
                    isError = true
                }
                return
            }
        }
        val callableName = if (isCurrentProfileCard) "getSecureProfileMediaUrl" else "getSecureMediaUrl"
        val args = if (isCurrentProfileCard) {
            mapOf("profileUid" to uid, "objectPath" to path.orEmpty())
        } else {
            mapOf(
                "mediaType" to if (item.type == "video") "video" else "image",
                "documentId" to item.id,
                "objectPath" to path.orEmpty()
            )
        }
        FirebaseAuth.getInstance().currentUser?.getIdToken(true)
            ?.addOnSuccessListener {
                FirebaseFunctions.getInstance("asia-south1")
                    .getHttpsCallable(callableName)
                    .call(args)
                    .addOnSuccessListener { result ->
                        val secureUrl = (result.getData() as? Map<*, *>)?.get("url") as? String
                        if (secureUrl.isNullOrBlank()) {
                            message = "Secure media URL nahi mil paya."
                            isError = true
                        } else {
                            selectedGalleryItem = item.copy(url = secureUrl, securePath = null)
                        }
                    }
                    .addOnFailureListener { error ->
                        android.util.Log.e("PpaProfileGallery", "Secure gallery open failed id=${item.id}", error)
                        message = error.localizedMessage ?: "Photo access verify nahi ho paya."
                        isError = true
                    }
            }
            ?.addOnFailureListener { error ->
                message = error.localizedMessage ?: "Sign-in token refresh nahi ho paya."
                isError = true
            }
    }

    LaunchedEffect(uid) {
        if (FirebaseAuth.getInstance().currentUser?.uid == uid) {
            FirebaseFunctions.getInstance("asia-south1")
                .getHttpsCallable("revokeLegacyProfileMediaTokens")
                .call(mapOf("profileUid" to uid))
                .addOnFailureListener { error ->
                    android.util.Log.w("PpaProfileMedia", "Legacy profile media token migration did not finish", error)
                }
            FirebaseFunctions.getInstance("asia-south1")
                .getHttpsCallable("revokeLegacyContentMediaTokens")
                .call(mapOf("ownerUid" to uid))
                .addOnFailureListener { error ->
                    android.util.Log.w("PpaContentMedia", "Legacy post/story/reel media migration did not finish", error)
                }
        }
    }


    LaunchedEffect(username, uid) {
        val cleanUsername = username.trim().lowercase()
        usernameCheckMessage = ""
        usernameIsTaken = false
        if (cleanUsername.isBlank() || !cleanUsername.matches(Regex("^[a-z0-9_.]{4,20}$"))) {
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(450)
        FirebaseFirestore.getInstance().collection("usernameClaims").document(cleanUsername).get()
            .addOnSuccessListener { claim ->
                if (username.trim().lowercase() != cleanUsername) return@addOnSuccessListener
                val ownerUid = claim.getString("uid")
                if (claim.exists() && ownerUid != uid) {
                    usernameIsTaken = true
                    usernameCheckMessage = "This username is already taken. Please choose another."
                } else {
                    usernameIsTaken = false
                    usernameCheckMessage = if (claim.exists()) "This is your current username." else "Username available."
                }
            }
            .addOnFailureListener {
                if (username.trim().lowercase() == cleanUsername) {
                    usernameCheckMessage = "Username availability check nahi ho paya. Internet check karein."
                }
            }
    }

    DisposableEffect(uid) {
        val db = FirebaseFirestore.getInstance()
        val postsRegistration = db.collection("posts").whereEqualTo("uid", uid).addSnapshotListener { snap, error ->
            if (error != null) {
                android.util.Log.w("PpaProfileMedia", "Own profile post count/migration listener failed", error)
            } else if (snap != null) {
                postCount = snap.size()
                // Legacy posts created before audience was written are public by the
                // existing Firestore canReadPost default. Persist that same default so
                // a friend's audience-filtered gallery query can discover them.
                val legacyPosts = snap.documents.filter { !it.contains("audience") }
                legacyPosts.chunked(450).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { postDoc ->
                        batch.update(postDoc.reference, "audience", "public")
                    }
                    batch.commit().addOnFailureListener { migrationError ->
                        android.util.Log.w(
                            "PpaProfileMedia",
                            "Legacy post audience backfill failed for uid=$uid",
                            migrationError
                        )
                    }
                }
            }
        }
        val friendsRegistration = db.collection("friends").document(uid).collection("list").addSnapshotListener { snap, _ ->
            if (snap != null) friendCount = snap.size()
        }
        val professionalRegistration = db.collection("publicProfiles").document(uid).addSnapshotListener { snap, _ ->
            professionalDashboardEnabled = snap?.getBoolean("professionalDashboardEnabled") == true
        }
        val followersRegistration = db.collection("followers").document(uid).collection("list").addSnapshotListener { snap, _ ->
            followerCount = snap?.size() ?: 0
        }
        val followingRegistration = db.collection("following").document(uid).collection("list").addSnapshotListener { snap, _ ->
            followingCount = snap?.size() ?: 0
        }
        val highlightRegistration = db.collection("users").document(uid).collection("storyHighlights")
            .addSnapshotListener { snap, _ ->
                val all = snap?.documents.orEmpty().mapNotNull { it.data?.plus("id" to it.id) }
                profileHighlightAlbums = all.groupBy { it["albumName"] as? String ?: "My Highlights" }
                    .mapNotNull { (name, items) -> items.firstOrNull()?.let { it + ("albumName" to name) } }
                    .sortedBy { it["albumName"] as? String ?: "" }
            }
        val galleryRegistration = db.collection("posts").whereEqualTo("uid", uid).addSnapshotListener { snap, _ ->
            if (snap != null) galleryItems = snap.documents.flatMap { doc ->
                val url = doc.getString("mediaUrl").orEmpty()
                val storagePath = doc.getString("storagePath").orEmpty()
                val mediaPaths = (doc.get("mediaPaths") as? List<*>)
                    ?.filterIsInstance<String>()?.filter { it.isNotBlank() }?.distinct().orEmpty()
                val paths = mediaPaths.ifEmpty { listOfNotNull(storagePath.takeIf { it.isNotBlank() }
                    ?: firebaseStorageObjectPath(url)) }
                if (paths.isEmpty() && url.isBlank()) emptyList() else {
                    val mediaType = doc.getString("mediaType").orEmpty().lowercase()
                    val postType = doc.getString("postType").orEmpty().lowercase()
                    val photoKind = doc.getString("photoKind").orEmpty().lowercase()
                    val resolvedType = if (mediaType.contains("video") || postType == "reel" || postType == "reels") "video" else "image"
                    val category = when (photoKind) {
                        "profile" -> "Profile pictures"
                        "cover" -> "Cover photos"
                        else -> "Uploads"
                    }
                    val createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    if (paths.isNotEmpty()) {
                        paths.map { path ->
                            // Each photo in a multi-photo post is its own gallery tile.
                            // Keep the real post document ID so secure URL requests remain authorized.
                            ProfileGalleryItem(
                                doc.id, url, doc.getString("thumbnailUrl").orEmpty().ifBlank { url }, resolvedType, category,
                                doc.getString("text").orEmpty(), path, createdAt,
                                isPostRecord = true,
                                audience = doc.getString("audience").orEmpty().ifBlank { "public" }
                            )
                        }
                    } else if (url.startsWith("https://") || url.startsWith("http://")) {
                        listOf(ProfileGalleryItem(
                            doc.id, url, doc.getString("thumbnailUrl").orEmpty().ifBlank { url },
                            resolvedType, category, doc.getString("text").orEmpty(),
                            firebaseStorageObjectPath(url), createdAt,
                            isPostRecord = true,
                            audience = doc.getString("audience").orEmpty().ifBlank { "public" }
                        ))
                    } else emptyList()
                }
            }.sortedByDescending { it.createdAt }
        }
        val savedProfilePhotosRegistration = db.collection("users").document(uid)
            .collection("profilePhotos").addSnapshotListener { snap, error ->
                if (error != null) {
                    android.util.Log.w("PpaProfileMedia", "Saved profile photo album load failed", error)
                } else if (snap != null) {
                    val albumItems = snap.documents.mapNotNull { doc ->
                        val url = doc.getString("photoUrl").orEmpty()
                        val originalPath = doc.getString("photoOriginalPath").orEmpty()
                        val photoKind = doc.getString("photoKind").orEmpty().lowercase()
                        if (photoKind !in listOf("profile", "cover")) return@mapNotNull null
                        val storagePath = originalPath.ifBlank { firebaseStorageObjectPath(url).orEmpty() }
                        val createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                        if (url.startsWith("https://") || url.startsWith("http://")) {
                            ProfileGalleryItem(
                                doc.id, url, url, "image",
                                if (photoKind == "cover") "Cover photos" else "Profile pictures",
                                if (photoKind == "cover") "Cover photo" else "Profile photo",
                                storagePath, createdAt
                            )
                        } else if (storagePath.isNotBlank()) {
                            // Never render a raw gs/storage object path as an image URL.
                            // Resolve it first; only add a gallery tile after Storage returns
                            // a real HTTP(S) download URL.
                            FirebaseStorage.getInstance().reference.child(storagePath).downloadUrl
                                .addOnSuccessListener { downloadUri ->
                                    val resolved = ProfileGalleryItem(
                                        doc.id, downloadUri.toString(), downloadUri.toString(), "image",
                                        if (photoKind == "cover") "Cover photos" else "Profile pictures",
                                        if (photoKind == "cover") "Cover photo" else "Profile photo",
                                        storagePath, createdAt
                                    )
                                    savedProfilePhotoItems = (savedProfilePhotoItems.filterNot { it.id == doc.id } + resolved)
                                        .sortedByDescending { it.createdAt }
                                }
                                .addOnFailureListener { error ->
                                    android.util.Log.e("PpaProfileMedia", "Album image URL resolve failed id=${doc.id} path=$storagePath", error)
                                }
                            null
                        } else null
                    }
                    savedProfilePhotoItems = albumItems.sortedByDescending { it.createdAt }
                }
            }
        onDispose { postsRegistration.remove(); friendsRegistration.remove(); professionalRegistration.remove(); followersRegistration.remove(); followingRegistration.remove(); galleryRegistration.remove(); savedProfilePhotosRegistration.remove(); highlightRegistration.remove() }
    }

    DisposableEffect(uid) {
        val db = FirebaseFirestore.getInstance()
        val privateRegistration = db.collection("users").document(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                message = error.localizedMessage ?: "Private profile load nahi ho paya."
                isError = true
                loading = false
            } else if (snapshot != null) {
                // Legacy accounts may still have their display-photo URLs in users/{uid}.
                // Use these only as a fallback; publicProfiles remains the canonical source.
                snapshot.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { if (photoUrl.isBlank()) photoUrl = it }
                snapshot.getString("coverPhotoUrl")?.takeIf { it.isNotBlank() }?.let { if (coverPhotoUrl.isBlank()) coverPhotoUrl = it }
                dateOfBirth = snapshot.getString("dateOfBirth") ?: ""
                gender = snapshot.getString("gender") ?: ""
                phoneNumber = snapshot.getString("phoneNumber") ?: ""
                hobby = snapshot.getString("hobby") ?: ""
                school = snapshot.getString("school") ?: ""
                favoritePlace = snapshot.getString("favoritePlace") ?: ""
                hometown = snapshot.getString("hometown") ?: ""
                currentCity = snapshot.getString("currentCity") ?: ""
                work = snapshot.getString("work") ?: ""
                education = snapshot.getString("education") ?: ""
                relationshipStatus = snapshot.getString("relationshipStatus") ?: ""
                interests = snapshot.getString("interests") ?: ""
                loading = false
            }
        }
        val publicRegistration = db.collection("publicProfiles").document(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                message = error.localizedMessage ?: "Public profile load nahi ho paya."
                isError = true
            } else if (snapshot != null) {
                displayName = snapshot.getString("displayName") ?: initialName
                username = snapshot.getString("username") ?: ""
                profileVisibility = snapshot.getString("profileVisibility") ?: "public"
                bio = snapshot.getString("bio") ?: ""
                // Do not clear a valid legacy fallback while the public profile document
                // is missing these fields; accept non-empty canonical URLs immediately.
                snapshot.getString("photoUrl")?.takeIf { it.isNotBlank() }?.let { photoUrl = it }
                snapshot.getString("coverPhotoUrl")?.takeIf { it.isNotBlank() }?.let { coverPhotoUrl = it }
                currentCity = snapshot.getString("currentCity") ?: currentCity
                work = snapshot.getString("work") ?: work
                education = snapshot.getString("education") ?: education
                relationshipStatus = snapshot.getString("relationshipStatus") ?: relationshipStatus
                interests = snapshot.getString("interests") ?: interests
                photoOriginalUrl = snapshot.getString("photoOriginalPath")
                    ?: firebaseStorageObjectPath(snapshot.getString("photoOriginalUrl").orEmpty()).orEmpty()
                coverPhotoOriginalUrl = snapshot.getString("coverPhotoOriginalPath")
                    ?: firebaseStorageObjectPath(snapshot.getString("coverPhotoOriginalUrl").orEmpty()).orEmpty()
            }
        }
        onDispose { privateRegistration.remove(); publicRegistration.remove() }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            photoEditorUri = uri
            photoEditorIsCover = false
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            photoEditorUri = uri
            photoEditorIsCover = true
        }
    }

    if (photoEditorUri != null) {
        PhotoCropDialog(
            uri = photoEditorUri!!,
            isCover = photoEditorIsCover,
            onCancel = { photoEditorUri = null },
            onSave = { originalBytes, croppedBytes ->
                val selectedUri = photoEditorUri
                if (selectedUri == null) {
                    saving = false
                    isError = true
                    message = "Selected photo dobara choose karein."
                } else {
                    saving = true
                    message = if (photoEditorIsCover) "Original cover photo upload ho rahi hai..." else "Original profile photo upload ho rahi hai..."
                    isError = false
                    // Close the editor after the user confirms the cropped photo.
                    photoEditorUri = null
                val isCover = photoEditorIsCover
                val originalPathField = if (isCover) "coverPhotoOriginalPath" else "photoOriginalPath"
                val legacyOriginalField = if (isCover) "coverPhotoOriginalUrl" else "photoOriginalUrl"
                val displayField = if (isCover) "coverPhotoUrl" else "photoUrl"
                val folder = if (isCover) "cover_photos/$uid" else "profile_photos/$uid"
                val storage = FirebaseStorage.getInstance().reference
                // Unique object names prevent stale cached download URLs after replacing a photo.
                val uploadVersion = System.currentTimeMillis().toString()
                val originalRef = storage.child("$folder/original_$uploadVersion.jpg")
                val displayFileName = if (isCover) "cover" else "profile"
                val displayRef = storage.child("$folder/${displayFileName}_$uploadVersion.jpg")
                val originalMimeType = context.contentResolver.getType(selectedUri) ?: "image/jpeg"
                val originalMetadata = com.google.firebase.storage.StorageMetadata.Builder()
                    .setContentType(originalMimeType).build()
                val croppedMetadata = com.google.firebase.storage.StorageMetadata.Builder()
                    .setContentType("image/jpeg").build()
                message = "Uploading original photo to Firebase Storage…"
                originalRef.putBytes(originalBytes, originalMetadata)
                    .addOnProgressListener { snapshot ->
                        val total = snapshot.totalByteCount.coerceAtLeast(1L)
                        val percent = (100L * snapshot.bytesTransferred / total).toInt()
                        message = "Original photo upload: $percent%"
                    }
                    .addOnSuccessListener {
                        message = "Original photo uploaded. Uploading display photo…"
                        displayRef.putBytes(croppedBytes, croppedMetadata)
                            .addOnProgressListener { snapshot ->
                                val total = snapshot.totalByteCount.coerceAtLeast(1L)
                                val percent = (100L * snapshot.bytesTransferred / total).toInt()
                                message = "Display photo upload: $percent%"
                            }
                            .addOnSuccessListener {
                                message = "Display photo uploaded. Saving profile details…"
                                displayRef.downloadUrl.addOnSuccessListener { displayDownload ->
                                    message = "Photo URL mil gaya. Profile details save ho rahi hain..."
                                    val updates = mapOf(
                                        "uid" to uid,
                                        originalPathField to originalRef.path,
                                        displayField to displayDownload.toString(),
                                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                    )
                                        val firestore = FirebaseFirestore.getInstance()
                                        val profileRef = firestore.collection("publicProfiles").document(uid)
                                        val directoryRef = firestore.collection("profileDirectory").document(uid)
                                        profileRef.set(updates, com.google.firebase.firestore.SetOptions.merge())
                                            .addOnSuccessListener {
                                                message = "Profile photo details save ho gayi. Finalizing..."
                                                if (isCover) {
                                                    coverPhotoUrl = displayDownload.toString()
                                                    coverPhotoOriginalUrl = originalRef.path
                                                } else {
                                                    photoUrl = displayDownload.toString()
                                                    photoOriginalUrl = originalRef.path
                                                }
                                                // Save both profile and cover uploads in the owner's private Photos album.
                                                // Keep the correct current-photo fields in users/{uid} as well.
                                                val savedPhotoId = (if (isCover) "cover_" else "profile_") + System.currentTimeMillis().toString()
                                                firestore.collection("users").document(uid)
                                                    .collection("profilePhotos").document(savedPhotoId).set(mapOf(
                                                        "uid" to uid,
                                                        "photoUrl" to displayDownload.toString(),
                                                        "photoOriginalPath" to originalRef.path,
                                                        "mediaType" to "image",
                                                        "photoKind" to if (isCover) "cover" else "profile",
                                                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                                    ))
                                                    .addOnFailureListener { albumException ->
                                                        android.util.Log.e("PpaProfileMedia", "Profile/cover photo album save failed", albumException)
                                                        message = if (isCover) "Cover photo uploaded, but album save failed: ${albumException.localizedMessage ?: "unknown error"}"
                                                            else "Profile photo uploaded, but album save failed: ${albumException.localizedMessage ?: "unknown error"}"
                                                    }
                                                val ownerPhotoFields = if (isCover) mapOf(
                                                    "coverPhotoUrl" to displayDownload.toString(),
                                                    "coverPhotoOriginalPath" to originalRef.path,
                                                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                                ) else mapOf(
                                                    "photoUrl" to displayDownload.toString(),
                                                    "photoOriginalPath" to originalRef.path,
                                                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                                )
                                                firestore.collection("users").document(uid).set(
                                                    mapOf("uid" to uid) + ownerPhotoFields,
                                                    com.google.firebase.firestore.SetOptions.merge()
                                                ).addOnFailureListener { userPhotoException ->
                                                    android.util.Log.w("PpaProfileMedia", "Owner profile/cover sync failed", userPhotoException)
                                                }
                                                // Directory sync is separate and non-blocking: it must not
                                                // reject/rollback the primary profile media save.
                                                directoryRef.set(mapOf(
                                                    "uid" to uid,
                                                    "displayName" to displayName.ifBlank { "PPA Talk user" },
                                                    "username" to username,
                                                    "photoUrl" to (firebaseStorageObjectPath(
                                                        if (isCover) photoUrl else displayDownload.toString()
                                                    )?.takeIf { it.startsWith("profile_photos/$uid/") &&
                                                        !it.substringAfterLast('/').startsWith("original_") }
                                                        ?: com.google.firebase.firestore.FieldValue.delete()),
                                                    "coverPhotoUrl" to if (profileVisibility == "public")
                                                        (if (isCover) displayDownload.toString() else coverPhotoUrl)
                                                        else com.google.firebase.firestore.FieldValue.delete(),
                                                    "profileVisibility" to profileVisibility,
                                                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                                ), com.google.firebase.firestore.SetOptions.merge())
                                                    .addOnFailureListener { directoryException ->
                                                        android.util.Log.w("PpaProfileMedia", "Directory sync failed after profile media save", directoryException)
                                                    }
                                                if (profileVisibility == "public") {
                                                    val photoPost = hashMapOf(
                                                        "uid" to uid,
                                                        "authorName" to displayName.ifBlank { "PPA Talk user" },
                                                        "text" to "",
                                                        "mediaUrl" to displayDownload.toString(),
                                                        "originalPath" to originalRef.path,
                                                        // Feed's secure-media resolver authorizes post media through
                                                        // storagePath/mediaPaths. originalPath alone is not sufficient.
                                                        "storagePath" to originalRef.path,
                                                        "mediaPaths" to listOf(originalRef.path),
                                                        "thumbnailUrl" to displayDownload.toString(),
                                                        "mediaType" to "image",
                                                        "postType" to "post",
                                                        "photoKind" to if (isCover) "cover" else "profile",
                                                        "profileVisibility" to profileVisibility,
                                                        "audience" to if (profileVisibility.equals("private", ignoreCase = true)) "friends" else "public",
                                                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                                    )
                                                    FirebaseFirestore.getInstance().collection("posts").add(photoPost)
                                                        .addOnSuccessListener {
                                                            saving = false
                                                            photoEditorUri = null
                                                            isError = false
                                                            message = if (isCover) "Cover photo saved and shared to Feed."
                                                                else "Profile photo saved and shared to Feed."
                                                        }
                                                        .addOnFailureListener { exception ->
                                                            saving = false
                                                            photoEditorUri = null
                                                            isError = false
                                                            message = if (isCover)
                                                                "Cover photo saved. Feed sharing failed: ${exception.localizedMessage ?: "unknown error"}"
                                                            else
                                                                "Profile photo saved. Feed sharing failed: ${exception.localizedMessage ?: "unknown error"}"
                                                        }
                                                } else {
                                                    saving = false
                                                    photoEditorUri = null
                                                    isError = false
                                                    message = if (isCover) "Cover photo saved successfully."
                                                        else "Profile photo saved successfully."
                                                }
                                            }
                                            .addOnFailureListener { exception ->
                                                saving = false
                                                isError = true
                                                message = "FIRESTORE_PROFILE_SAVE_FAILED: ${exception.localizedMessage ?: "permission denied"}"
                                            }
                                    }.addOnFailureListener { exception ->
                                        saving = false
                                        isError = true
                                        message = "STORAGE_DOWNLOAD_URL_FAILED: ${exception.localizedMessage ?: "permission denied"}"
                                    }
                                }
                                .addOnFailureListener { exception ->
                                    saving = false
                                    isError = true
                                    message = "STORAGE_DISPLAY_UPLOAD_FAILED: ${exception.localizedMessage ?: "permission denied"}"
                                }
                    }
                    .addOnFailureListener { exception ->
                        saving = false
                        isError = true
                        message = "STORAGE_ORIGINAL_UPLOAD_FAILED: ${exception.localizedMessage ?: "permission denied"}"
                    }
                }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Always surface profile/cover upload status and errors. Previously this was
        // intentionally hidden, leaving Storage/Firestore failures invisible.
        if (saving || isError || message.contains("photo", ignoreCase = true) ||
            message.contains("cover", ignoreCase = true) || message.contains("STORAGE_") ||
            message.contains("FIRESTORE_")) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (saving) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(message.ifBlank { "Photo save status" },
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Refresh profile display URLs from Storage paths when the Profile screen is recreated.
        val resolvedCoverPhotoUrl = rememberProfileDisplayUrl(coverPhotoUrl)
        val resolvedProfilePhotoUrl = rememberProfileDisplayUrl(photoUrl)

        // Facebook-style cover with overlapping circular profile photo.
        // Full-bleed profile cover starts immediately below the app navigation row.
        // Keep the compact cover height and overlapping avatar from the approved layout.
        Box(Modifier.fillMaxWidth().height(224.dp)) {
            Card(Modifier.fillMaxWidth().height(190.dp), shape = RoundedCornerShape(0.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (coverPhotoUrl.isNotBlank()) {
                        AsyncImage(model = resolvedCoverPhotoUrl, contentDescription = "Profile cover photo",
                            modifier = Modifier.fillMaxSize().clickable {
                                openGalleryItem(ProfileGalleryItem("current-cover-preview", resolvedCoverPhotoUrl,
                                    resolvedCoverPhotoUrl, "image", "Cover photos", "Cover photo",
                                    coverPhotoOriginalUrl.ifBlank { firebaseStorageObjectPath(coverPhotoUrl).orEmpty() }))
                            }, contentScale = ContentScale.Crop)
                    } else {
                        Column(Modifier.fillMaxSize().clickable { showCoverPhotoOptions = true },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.Photo, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(38.dp))
                            Text("Your cover photo", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            FilledIconButton(
                onClick = { coverPicker.launch("image/*") }, enabled = !saving,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = RoyalBlue, contentColor = Color.White)
            ) { Icon(Icons.Default.CameraAlt, contentDescription = "Change cover photo") }
            Box(
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.dp).size(116.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize().clickable {
                        if (photoUrl.isNotBlank()) openGalleryItem(ProfileGalleryItem("current-profile-preview",
                            resolvedProfilePhotoUrl, resolvedProfilePhotoUrl, "image", "Profile pictures",
                            "Profile photo", photoOriginalUrl.ifBlank { firebaseStorageObjectPath(photoUrl).orEmpty() }))
                        else showProfilePhotoOptions = true
                    },
                    shape = CircleShape, color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(4.dp, MaterialTheme.colorScheme.surface)
                ) {
                    if (photoUrl.isNotBlank()) {
                        AsyncImage(model = resolvedProfilePhotoUrl, contentDescription = "Profile photo",
                            modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AccountCircle, contentDescription = "Profile photo",
                                modifier = Modifier.fillMaxSize(), tint = RoyalBlue)
                        }
                    }
                }
                FilledIconButton(
                    onClick = { imagePicker.launch("image/*") }, enabled = !saving,
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(40.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = RoyalBlue, contentColor = Color.White)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Edit profile photo", modifier = Modifier.size(20.dp))
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(displayName.ifBlank { "PPA Talk user" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            if (username.isNotBlank()) Text("@$username", style = MaterialTheme.typography.bodyMedium, color = RoyalBlue)
            if (bio.isNotBlank()) Text(bio, style = MaterialTheme.typography.bodyMedium)
            if (profileHighlightAlbums.isNotEmpty()) {
                LazyRow(contentPadding = PaddingValues(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(profileHighlightAlbums.size) { index ->
                        val album = profileHighlightAlbums[index]
                        val albumName = album["albumName"] as? String ?: "My Highlights"
                        val storyId = album["storyId"] as? String ?: ""
                        val cover = rememberSecureMediaUrl("story", storyId, album["storagePath"] as? String ?: "", album["mediaUrl"] as? String ?: "")
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(72.dp).clickable { onOpenHighlights() }) {
                            AsyncImage(model = cover, contentDescription = albumName,
                                modifier = Modifier.size(62.dp).border(2.dp, RoyalBlue, CircleShape).padding(3.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop)
                            Text(albumName, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            OutlinedButton(onClick = onOpenHighlights, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Collections, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Manage Story Highlights")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(postCount.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge); Text("Posts", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (professionalDashboardEnabled) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(followerCount.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge); Text("Followers", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(followingCount.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge); Text("Following", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    Column(modifier = Modifier.clickable(onClick = onOpenFriends), horizontalAlignment = Alignment.CenterHorizontally) { Text(friendCount.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge); Text("Friends", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("—", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge); Text("Followers", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showProfileSetup = true; message = ""; isError = false }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Edit, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Edit Profile")
                }
                OutlinedButton(onClick = { showStoryComposer = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.AddCircle, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Add to Story")
                }
            }
            OutlinedButton(onClick = onOpenProfileSettings, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Settings, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Profile settings & professional tools")
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Reels", "Photos", "More").forEach { tab ->
                    FilterChip(selected = profileTab == tab, onClick = {
                    profileTab = tab
                    showProfileSetup = false
                    if (tab == "Photos") galleryFilter = "All photos"
                    if (tab == "Reels") galleryFilter = "All reels"
                }, label = { Text(tab) })
                }
            }
            if (profileTab == "Photos" || profileTab == "Reels") {
                val isReels = profileTab == "Reels"
                val currentProfileDisplayUrl = rememberProfileDisplayUrl(photoUrl)
                val currentCoverDisplayUrl = rememberProfileDisplayUrl(coverPhotoUrl)
                // Do not create gallery tiles from Storage paths alone. The grid needs
                // a resolved HTTP(S) display URL; otherwise Coil renders an empty tile.
                val currentProfilePhotos = listOfNotNull(
                    (photoOriginalUrl.ifBlank { photoUrl }).takeIf { it.isNotBlank() }
                        ?.takeIf { currentProfileDisplayUrl.startsWith("https://") || currentProfileDisplayUrl.startsWith("http://") }
                        ?.let {
                            ProfileGalleryItem("current-profile", currentProfileDisplayUrl, currentProfileDisplayUrl,
                                "image", "Profile pictures", "Profile photo", it)
                        },
                    (coverPhotoOriginalUrl.ifBlank { coverPhotoUrl }).takeIf { it.isNotBlank() }
                        ?.takeIf { currentCoverDisplayUrl.startsWith("https://") || currentCoverDisplayUrl.startsWith("http://") }
                        ?.let {
                            ProfileGalleryItem("current-cover", currentCoverDisplayUrl, currentCoverDisplayUrl,
                                "image", "Cover photos", "Cover photo", it)
                        }
                )
                val gallerySource = (savedProfilePhotoItems + galleryItems + currentProfilePhotos)
                    // A single uploaded image can have multiple Firestore representations:
                    // profilePhotos album entry, feed post entry, and current profile/cover.
                    // Deduplicate by the underlying Storage object path first, not its
                    // signed/thumbnail/download URL (which can differ for the same image).
                    .distinctBy { item ->
                        val storageIdentity = item.securePath?.trim()?.takeIf { it.isNotBlank() }
                            ?: firebaseStorageObjectPath(item.url)?.trim()?.takeIf { it.isNotBlank() }
                        (storageIdentity ?: item.url.trim()).removePrefix("/").lowercase()
                    }
                    .sortedByDescending { item ->
                        when (item.id) {
                            "current-profile", "current-cover" -> Long.MAX_VALUE
                            else -> item.createdAt
                        }
                    }
                val filteredItems = gallerySource.filter { item ->
                    if (isReels) item.type == "video" else item.type == "image" && when (galleryFilter) {
                        "Cover photos" -> item.category == "Cover photos"
                        "Profile pictures" -> item.category == "Profile pictures"
                        "Tagged photos" -> false
                        else -> true
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (if (isReels) listOf("All reels") else listOf("Tagged photos", "Cover photos", "Profile pictures", "All photos")).forEach { filter ->
                        FilterChip(selected = galleryFilter == filter, onClick = { galleryFilter = filter }, label = { Text(filter) })
                    }
                }
                Text(if (isReels) "Your Reels" else "Your Photos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (isReels || filteredItems.isNotEmpty()) {
                    val reelGridItems = if (isReels) listOf<ProfileGalleryItem?>(null) + filteredItems else filteredItems.map { it as ProfileGalleryItem? }
                    reelGridItems.chunked(3).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        rowItems.forEach { item ->
                            if (item == null) {
                                Box(
                                    Modifier.weight(1f).aspectRatio(if (isReels) 0.5625f else 1f)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(Color(0xFFE86B55))
                                        .clickable { showProfileReelCreator = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.size(58.dp).background(Color.White.copy(alpha = 0.95f), CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.PlayCircleFilled, contentDescription = "Create reel", tint = Color(0xFFE85D75), modifier = Modifier.size(34.dp))
                                        }
                                        Text("Create reel", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            } else {
                            val resolvedThumbnailUrl = when {
                                item.type == "video" ->
                                    item.thumbnailUrl.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
                                item.category == "Profile pictures" || item.category == "Cover photos" ->
                                    // Profile/cover objects live under profile_photos/ and
                                    // cover_photos/, not post_photos/. Resolve them with the
                                    // profile display URL resolver instead of getSecureMediaUrl.
                                    rememberProfileDisplayUrl(item.url.ifBlank { item.securePath.orEmpty() })
                                else ->
                                    rememberSecureMediaUrl("image", item.id, item.securePath.orEmpty(), item.url)
                            }
                            Box(Modifier.weight(1f).aspectRatio(if (isReels) 0.5625f else 1f).clip(MaterialTheme.shapes.small)
                                .background(if (item.type == "video") Color(0xFF17243A) else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { openGalleryItem(item) }) {
                                if (resolvedThumbnailUrl.isNotBlank()) {
                                    AsyncImage(model = resolvedThumbnailUrl, contentDescription = item.caption.ifBlank { "Open media" },
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                }
                                if (item.type == "video") {
                                    Icon(Icons.Default.PlayCircleFilled, contentDescription = "Open reel",
                                        tint = Color.White, modifier = Modifier.align(Alignment.Center).size(42.dp))
                                    Text("REEL", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(5.dp))
                                }
                            }
                            }
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                    }
                } else {
                    Text("Abhi is category mein koi photo nahi hai.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 20.dp))
                }
            }
        }


        if (showProfileReelCreator) {
            Dialog(
                onDismissRequest = { showProfileReelCreator = false },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    CreatePostScreen(
                        uid = uid,
                        displayName = displayName,
                        email = email,
                        modifier = Modifier.fillMaxSize(),
                        initialPicker = "media",
                        onPublished = { showProfileReelCreator = false },
                        onClose = { showProfileReelCreator = false }
                    )
                }
            }
        }

        if (!showProfileSetup && (profileTab == "All" || profileTab == "More")) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (profileTab == "All") "About" else "More about you",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val profileDetails = listOf(
                    "Name" to displayName,
                    "Username" to username.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty(),
                    "Bio" to bio,
                    "Email" to email,
                    "Date of birth" to dateOfBirth,
                    "Gender" to gender,
                    "Phone" to phoneNumber,
                    "Hobby" to hobby,
                    "School / College" to school,
                    "Favorite place" to favoritePlace,
                    "Hometown" to hometown,
                    "Current city" to currentCity,
                    "Work" to work,
                    "Education" to education,
                    "Relationship status" to relationshipStatus,
                    "Interests" to interests
                ).filter { it.second.isNotBlank() }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (profileDetails.isEmpty()) {
                            Text("Abhi profile details add nahi ki gayi hain. Details add karne ke liye Edit Profile par click karein.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            profileDetails.forEach { (label, value) ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(value, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showProfileSetup) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Profile Setup", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = RoyalBlue, modifier = Modifier.weight(1f))
                TextButton(onClick = { showProfileSetup = false }) { Text("Close") }
            }
            if (loading) CircularProgressIndicator()
            OutlinedTextField(value = displayName, onValueChange = { displayName = it },
                label = { Text("Display name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = username, onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' } },
                label = { Text("Username") }, prefix = { Text("@") },
                supportingText = { Text("4–20 characters: a-z, 0-9, underscore or dot. Must be unique.") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (usernameCheckMessage.isNotBlank()) {
                Text(
                    usernameCheckMessage,
                    color = if (usernameIsTaken) MaterialTheme.colorScheme.error else RoyalBlue,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            OutlinedTextField(value = email, onValueChange = {}, readOnly = true,
                label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") },
                placeholder = { Text("Tell people about yourself") }, modifier = Modifier.fillMaxWidth(),
                minLines = 3, maxLines = 4)
            Text("Profile privacy", style = MaterialTheme.typography.titleMedium,
                color = Orange, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (profileVisibility == "private") "Private profile" else "Public profile", fontWeight = FontWeight.SemiBold)
                    Text(if (profileVisibility == "private") "Only you can view your profile." else "Other signed-in PPA Talk users can view your profile.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = profileVisibility == "private", onCheckedChange = {
                    profileVisibility = if (it) "private" else "public"
                })
            }
            Text("Personal details", style = MaterialTheme.typography.titleMedium,
                color = Orange, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = dateOfBirth, onValueChange = { dateOfBirth = it },
                label = { Text("Date of birth") }, placeholder = { Text("DD/MM/YYYY") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            var genderMenuExpanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(
                expanded = genderMenuExpanded,
                onExpandedChange = { genderMenuExpanded = !genderMenuExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = gender, onValueChange = {}, readOnly = true,
                    label = { Text("Gender") }, placeholder = { Text("Select gender") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = genderMenuExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth(), singleLine = true
                )
                ExposedDropdownMenu(expanded = genderMenuExpanded,
                    onDismissRequest = { genderMenuExpanded = false }) {
                    listOf("Male", "Female", "Other", "Prefer not to say").forEach { option ->
                        DropdownMenuItem(text = { Text(option) },
                            onClick = { gender = option; genderMenuExpanded = false })
                    }
                }
            }
            OutlinedTextField(value = phoneNumber, onValueChange = { phoneNumber = it },
                label = { Text("Phone number") }, placeholder = { Text("Enter phone number") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            OutlinedTextField(value = hobby, onValueChange = { hobby = it },
                label = { Text("Hobby") }, placeholder = { Text("Your hobbies") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = school, onValueChange = { school = it },
                label = { Text("School / College") }, placeholder = { Text("School or college name") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = favoritePlace, onValueChange = { favoritePlace = it },
                label = { Text("Favorite place") }, placeholder = { Text("Your favorite place") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = hometown, onValueChange = { hometown = it },
                label = { Text("Hometown") }, placeholder = { Text("Your hometown") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = currentCity, onValueChange = { currentCity = it },
                label = { Text("Current city") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = work, onValueChange = { work = it },
                label = { Text("Work / Company and role") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = education, onValueChange = { education = it },
                label = { Text("Education / College") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = relationshipStatus, onValueChange = { relationshipStatus = it },
                label = { Text("Relationship status") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = interests, onValueChange = { interests = it },
                label = { Text("Interests") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("Email is linked to your login account. Avoid sharing private details publicly.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val cleanName = displayName.trim()
                    val cleanUsername = username.trim().lowercase()
                    if (cleanName.isBlank()) {
                        message = "Display name khali nahi ho sakta."
                        isError = true
                    } else if (!cleanUsername.matches(Regex("^[a-z0-9_.]{4,20}$"))) {
                        message = "Username 4–20 characters ka ho: a-z, 0-9, underscore ya dot."
                        isError = true
                    } else {
                        saving = true
                        message = ""
                        isError = false
                        val db = FirebaseFirestore.getInstance()
                        val timestamp = com.google.firebase.firestore.FieldValue.serverTimestamp()
                        val privateUpdates = mapOf(
                            "uid" to uid, "email" to email,
                            "dateOfBirth" to dateOfBirth.trim(), "gender" to gender,
                            "phoneNumber" to phoneNumber.trim(), "hobby" to hobby.trim(),
                            "school" to school.trim(), "favoritePlace" to favoritePlace.trim(),
                            "hometown" to hometown.trim(), "currentCity" to currentCity.trim(), "work" to work.trim(), "education" to education.trim(), "relationshipStatus" to relationshipStatus.trim(), "interests" to interests.trim(), "updatedAt" to timestamp
                        )
                        val publicUpdates = mapOf(
                            "uid" to uid, "displayName" to cleanName, "username" to cleanUsername, "bio" to bio.trim(),
                            "photoUrl" to photoUrl, "coverPhotoUrl" to coverPhotoUrl,
                            "hobby" to hobby.trim(), "school" to school.trim(),
                            "favoritePlace" to favoritePlace.trim(), "hometown" to hometown.trim(),
                            "currentCity" to currentCity.trim(), "work" to work.trim(), "education" to education.trim(),
                            "relationshipStatus" to relationshipStatus.trim(), "interests" to interests.trim(),
                            "profileVisibility" to profileVisibility,
                            "updatedAt" to timestamp
                        )
                        val usernameRef = db.collection("usernameClaims").document(cleanUsername)
                        val profileRef = db.collection("publicProfiles").document(uid)
                        val directoryRef = db.collection("profileDirectory").document(uid)
                        val usersRef = db.collection("users").document(uid)
                        db.runTransaction { transaction ->
                            // Complete every transaction read before the first write.
                            val newClaim = transaction.get(usernameRef)
                            val currentProfile = transaction.get(profileRef)
                            val oldUsername = currentProfile.getString("username").orEmpty()
                            val oldClaimRef = if (oldUsername.isNotBlank() && oldUsername != cleanUsername) {
                                db.collection("usernameClaims").document(oldUsername)
                            } else null
                            val oldClaim = oldClaimRef?.let { transaction.get(it) }

                            if (newClaim.exists() && newClaim.getString("uid") != uid) {
                                throw com.google.firebase.firestore.FirebaseFirestoreException(
                                    "Username already taken. Please choose another.",
                                    com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED
                                )
                            }
                            if (oldClaim?.exists() == true && oldClaim.getString("uid") == uid) {
                                transaction.delete(oldClaimRef!!)
                            }
                            transaction.set(usernameRef, mapOf("uid" to uid, "username" to cleanUsername, "createdAt" to timestamp))
                            transaction.set(profileRef, publicUpdates, com.google.firebase.firestore.SetOptions.merge())
                            transaction.set(directoryRef, mapOf(
                                "uid" to uid, "displayName" to cleanName, "username" to cleanUsername,
                                "photoUrl" to (firebaseStorageObjectPath(photoUrl)
                                    ?.takeIf { it.startsWith("profile_photos/$uid/") &&
                                        !it.substringAfterLast('/').startsWith("original_") }
                                    ?: com.google.firebase.firestore.FieldValue.delete()),
                                "coverPhotoUrl" to if (profileVisibility == "public") coverPhotoUrl
                                    else com.google.firebase.firestore.FieldValue.delete(),
                                "profileVisibility" to profileVisibility, "updatedAt" to timestamp
                            ), com.google.firebase.firestore.SetOptions.merge())
                            null
                        }.addOnSuccessListener {
                            // Keep private fields in users/{uid}; never copy them to publicProfiles.
                            usersRef.set(privateUpdates, com.google.firebase.firestore.SetOptions.merge())
                                .addOnSuccessListener {
                                    FirebaseAuth.getInstance().currentUser
                                        ?.updateProfile(com.google.firebase.auth.UserProfileChangeRequest.Builder()
                                            .setDisplayName(cleanName).build())
                                    saving = false
                                    showProfileSetup = false
                                    message = "Profile save ho gayi."
                                }
                                .addOnFailureListener { exception ->
                                    saving = false
                                    isError = true
                                    message = "Private profile save failed: ${exception.localizedMessage ?: "permission denied"}"
                                }
                        }.addOnFailureListener { exception ->
                            saving = false
                            isError = true
                            message = "Username/public profile save failed: ${exception.localizedMessage ?: "permission denied"}"
                        }
                    }
                },
                enabled = !saving && !loading,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "Saving..." else "Save Profile") }
            if (message.isNotBlank()) {
                Text(message, color = if (isError) MaterialTheme.colorScheme.error else RoyalBlue)
            }
        }
        Spacer(Modifier.height(12.dp))
        }
    }



    if (selectedGalleryItem != null) {
        val item = selectedGalleryItem!!
        val itemIndex = galleryItems.indexOfFirst { it.id == item.id }.let { if (it >= 0) it + 1 else 1 }
        val itemCount = galleryItems.size.coerceAtLeast(1)
        val viewerContext = androidx.compose.ui.platform.LocalContext.current
        val viewerDb = remember { FirebaseFirestore.getInstance() }
        val viewerUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        LaunchedEffect(item.id) {
            photoLiked = false
            photoLikeCount = 0
            photoLocation = ""
            photoTagNames = emptyList()
            if (item.isPostRecord) {
                viewerDb.collection("posts").document(item.id).get().addOnSuccessListener { doc ->
                    photoLocation = doc.getString("location").orEmpty()
                    val names = (doc.get("taggedFriendNames") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val users = (doc.get("taggedUsers") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    photoTagNames = (names + users).distinct()
                }
            }
        }
        DisposableEffect(item.id, viewerUid, item.isPostRecord) {
            if (!item.isPostRecord || viewerUid.isBlank()) {
                onDispose { }
            } else {
                val reg = viewerDb.collection("posts").document(item.id).collection("likes")
                    .addSnapshotListener { snap, _ ->
                        if (snap != null) {
                            photoLikeCount = snap.size()
                            photoLiked = snap.documents.any { it.id == viewerUid }
                        }
                    }
                onDispose { reg.remove() }
            }
        }
        LaunchedEffect(showPhotoLocationPicker, photoLocationDraft, item.id) {
            if (!showPhotoLocationPicker) return@LaunchedEffect
            val query = photoLocationDraft.trim()
            if (query.isBlank()) {
                photoLocationResults = emptyList()
                photoLocationSearching = false
                return@LaunchedEffect
            }
            kotlinx.coroutines.delay(450)
            photoLocationSearching = true
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    val geocoder = android.location.Geocoder(viewerContext, java.util.Locale.getDefault())
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(query, 10).orEmpty().map { address ->
                        val title = address.featureName?.takeIf { it.isNotBlank() }
                            ?: address.locality?.takeIf { it.isNotBlank() } ?: query
                        val subtitle = (0..address.maxAddressLineIndex).mapNotNull { address.getAddressLine(it) }
                            .firstOrNull() ?: listOfNotNull(address.locality, address.adminArea, address.countryName).joinToString(", ")
                        LocationSuggestion(title, subtitle, address.latitude, address.longitude)
                    }
                }.getOrDefault(emptyList())
            }
            if (showPhotoLocationPicker && photoLocationDraft.trim() == query) photoLocationResults = found
            photoLocationSearching = false
        }
        Dialog(onDismissRequest = { showGalleryOptions = false; selectedGalleryItem = null; showPhotoTagView = false; showPhotoLocationPicker = false; showPhotoComments = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = Color.Black) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showGalleryOptions = false; selectedGalleryItem = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close photo", tint = Color.White)
                        }
                        Spacer(Modifier.weight(1f))
                        Text("$itemIndex of $itemCount", color = Color.White,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            if (!item.isPostRecord) { message = "Tags are available on uploaded photo posts."; isError = true }
                            else showPhotoTagView = true
                        }) {
                            Icon(Icons.Default.LocalOffer, contentDescription = "Tagged people", tint = Color.White)
                        }
                        IconButton(onClick = {
                            if (!item.isPostRecord) { message = "Location can be added to uploaded photo posts."; isError = true }
                            else { photoLocationDraft = photoLocation; showPhotoLocationPicker = true }
                        }) {
                            Icon(Icons.Default.LocationOn, contentDescription = "Add location", tint = Color.White)
                        }
                        Box {
                            IconButton(onClick = { showGalleryOptions = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Photo options", tint = Color.White)
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (item.type == "video") {
                            AndroidView(factory = { viewContext ->
                                VideoView(viewContext).apply {
                                    setVideoURI(Uri.parse(item.url))
                                    setMediaController(MediaController(viewContext).also { it.setAnchorView(this) })
                                    setOnPreparedListener { player -> player.isLooping = true; start() }
                                }
                            }, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                        } else {
                            AsyncImage(model = item.url, contentDescription = item.caption,
                                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.82f),
                                contentScale = ContentScale.Fit)
                        }
                    }
                    Column(Modifier.fillMaxWidth().background(Color.Black).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(model = photoUrl, contentDescription = "Profile photo",
                                modifier = Modifier.size(46.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(displayName.ifBlank { username.ifBlank { "PPA CONNECT user" } },
                                    color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(if (item.createdAt > 0L) java.text.SimpleDateFormat("dd MMM 'at' HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.createdAt)) else " ",
                                    color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (item.caption.isNotBlank()) {
                            Text(item.caption, color = Color.White, modifier = Modifier.padding(top = 8.dp))
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {
                                    if (!item.isPostRecord || viewerUid.isBlank()) {
                                        message = "Like is available on uploaded photo posts."; isError = true
                                    } else {
                                        val likeRef = viewerDb.collection("posts").document(item.id).collection("likes").document(viewerUid)
                                        if (photoLiked) likeRef.delete()
                                        else likeRef.set(mapOf("uid" to viewerUid, "reaction" to "👍",
                                            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                                    }
                                }, modifier = Modifier.size(38.dp)) {
                                    Icon(Icons.Default.ThumbUp, contentDescription = "Like",
                                        tint = if (photoLiked) Color(0xFF4D9CFF) else Color.White, modifier = Modifier.size(23.dp))
                                }
                                Text(photoLikeCount.toString(), color = Color.White, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = {
                                if (item.isPostRecord) showPhotoComments = true
                                else { message = "Comments are available on uploaded photo posts."; isError = true }
                            }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.ChatBubbleOutline, contentDescription = "Comment", tint = Color.White, modifier = Modifier.size(23.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = {
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = if (item.type == "video") "video/*" else "image/*"
                                    putExtra(android.content.Intent.EXTRA_TEXT, item.url)
                                }
                                runCatching { viewerContext.startActivity(android.content.Intent.createChooser(send, "Share photo")) }
                                    .onFailure { message = "Could not open sharing options."; isError = true }
                            }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(23.dp))
                            }
                        }
                        if (photoLocation.isNotBlank()) {
                            Text("📍 $photoLocation", color = Color.LightGray,
                                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        if (showPhotoTagView) {
            Dialog(onDismissRequest = { showPhotoTagView = false }) {
                Surface(shape = RoundedCornerShape(18.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("People tagged in this photo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        if (photoTagNames.isEmpty()) Text("No people have been tagged in this photo yet.", color = Color.DarkGray)
                        else photoTagNames.forEach { name -> Text(name, color = Color.DarkGray, modifier = Modifier.padding(vertical = 6.dp)) }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { showPhotoTagView = false }, modifier = Modifier.align(Alignment.End)) { Text("Close") }
                    }
                }
            }
        }
        if (showPhotoLocationPicker) {
            Dialog(onDismissRequest = { showPhotoLocationPicker = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.fillMaxSize(), color = Color.White) {
                    Column(Modifier.fillMaxSize().padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showPhotoLocationPicker = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close location picker")
                            }
                            Text("Add location", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(value = photoLocationDraft, onValueChange = { photoLocationDraft = it },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("Search places") }, placeholder = { Text("Enter a place or address") })
                        if (photoLocationSearching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                            items(photoLocationResults) { place ->
                                Column(Modifier.fillMaxWidth().clickable {
                                    photoLocationDraft = place.title
                                    viewerDb.collection("posts").document(item.id).update("location", place.title)
                                        .addOnSuccessListener {
                                            photoLocation = place.title
                                            showPhotoLocationPicker = false
                                            message = "Location added to photo."; isError = false
                                        }.addOnFailureListener {
                                            message = it.localizedMessage ?: "Could not save photo location."; isError = true
                                        }
                                }.padding(vertical = 12.dp)) {
                                    Text(place.title, color = Color(0xFF17191C), fontWeight = FontWeight.SemiBold)
                                    if (place.subtitle.isNotBlank()) Text(place.subtitle, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                                }
                                HorizontalDivider()
                            }
                        }
                        if (photoLocation.isNotBlank()) {
                            TextButton(onClick = {
                                viewerDb.collection("posts").document(item.id).update("location", "")
                                    .addOnSuccessListener { photoLocation = ""; photoLocationDraft = ""; message = "Photo location removed."; isError = false }
                                    .addOnFailureListener { message = it.localizedMessage ?: "Could not remove location."; isError = true }
                            }) { Text("Remove current location") }
                        }
                    }
                }
            }
        }
        if (showPhotoComments && item.isPostRecord) {
            PostCommentsDialog(
                FeedPost(item.id, uid, displayName.ifBlank { username.ifBlank { "PPA CONNECT user" } },
                    item.caption, if (item.createdAt > 0L) Date(item.createdAt) else null,
                    mediaUrl = item.url, mediaType = item.type, location = photoLocation),
                viewerUid
            ) { showPhotoComments = false }
        }
        if (showGalleryOptions) {
            Dialog(onDismissRequest = { showGalleryOptions = false },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                Box(Modifier.fillMaxSize().clickable { showGalleryOptions = false }, contentAlignment = Alignment.BottomCenter) {
                    Surface(Modifier.fillMaxWidth().clickable(enabled = false) {}.padding(bottom = 0.dp),
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp), color = Color.White) {
                        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 24.dp)) {
                            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 42.dp, height = 5.dp)
                                .clip(CircleShape).background(Color.LightGray))
                            Spacer(Modifier.height(12.dp))
                            @Composable
                            fun GalleryAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
                                Row(Modifier.fillMaxWidth().clickable { showGalleryOptions = false; onClick() }
                                    .padding(vertical = 17.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    Icon(icon, contentDescription = null, tint = Color(0xFF62676D), modifier = Modifier.size(28.dp))
                                    Text(label, color = Color(0xFF17191C), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            GalleryAction(Icons.Default.Edit, "Edit caption") {
                                if (!item.isPostRecord || FirebaseAuth.getInstance().currentUser?.uid != uid) {
                                    message = "Only your own uploaded photo posts can be edited here."
                                    isError = true
                                } else {
                                    photoCaptionDraft = item.caption
                                    showPhotoCaptionEditor = true
                                }
                            }
                            GalleryAction(Icons.Default.Delete, "Delete photo") {
                                if (!item.isPostRecord || FirebaseAuth.getInstance().currentUser?.uid != uid) {
                                    message = "Only your own uploaded photo posts can be deleted here."
                                    isError = true
                                } else {
                                    showPhotoDeleteConfirm = true
                                }
                            }
                            GalleryAction(Icons.Default.Download, "Save to phone") {
                                runCatching {
                                    val request = android.app.DownloadManager.Request(Uri.parse(item.url))
                                        .setTitle("PPA CONNECT photo")
                                        .setDescription("Saving photo to Downloads")
                                        .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                        .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_PICTURES, "PPA_CONNECT_${System.currentTimeMillis()}.jpg")
                                    (viewerContext.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager).enqueue(request)
                                }.onFailure { message = it.localizedMessage ?: "Could not save photo."; isError = true }
                            }
                            GalleryAction(Icons.Default.Share, "Share external") {
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = if (item.type == "video") "video/*" else "image/*"
                                    putExtra(android.content.Intent.EXTRA_TEXT, item.url)
                                }
                                runCatching { viewerContext.startActivity(android.content.Intent.createChooser(send, "Share externally")) }
                                    .onFailure { message = "Could not open sharing options."; isError = true }
                            }
                            GalleryAction(Icons.Default.Lock, "Edit privacy") {
                                if (!item.isPostRecord || FirebaseAuth.getInstance().currentUser?.uid != uid) {
                                    message = "Privacy can be changed only for your own uploaded photo posts."
                                    isError = true
                                } else {
                                    photoPrivacyDraft = item.audience.lowercase().ifBlank { "public" }
                                    showPhotoPrivacyEditor = true
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showPhotoCaptionEditor) {
        AlertDialog(
            onDismissRequest = { if (!photoActionBusy) showPhotoCaptionEditor = false },
            title = { Text("Edit caption") },
            text = {
                OutlinedTextField(
                    value = photoCaptionDraft,
                    onValueChange = { photoCaptionDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Photo caption") },
                    minLines = 2,
                    maxLines = 5
                )
            },
            confirmButton = {
                TextButton(enabled = !photoActionBusy, onClick = {
                    val item = selectedGalleryItem
                    val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                    if (item == null || !item.isPostRecord || currentUid != uid) {
                        message = "Photo ownership could not be verified."
                        isError = true
                        showPhotoCaptionEditor = false
                    } else {
                        photoActionBusy = true
                        FirebaseFirestore.getInstance().collection("posts").document(item.id)
                            .get().addOnSuccessListener { snap ->
                                if (!snap.exists() || snap.getString("uid") != currentUid) {
                                    photoActionBusy = false
                                    message = "You can edit only your own photo post."
                                    isError = true
                                } else {
                                    snap.reference.update("text", photoCaptionDraft.trim(), "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                        .addOnSuccessListener {
                                            photoActionBusy = false
                                            selectedGalleryItem = item.copy(caption = photoCaptionDraft.trim())
                                            message = "Photo caption updated."
                                            isError = false
                                            showPhotoCaptionEditor = false
                                        }.addOnFailureListener { error ->
                                            photoActionBusy = false
                                            message = error.localizedMessage ?: "Caption update failed."
                                            isError = true
                                        }
                                }
                            }.addOnFailureListener { error ->
                                photoActionBusy = false
                                message = error.localizedMessage ?: "Could not verify photo ownership."
                                isError = true
                            }
                    }
                }) { Text(if (photoActionBusy) "Saving..." else "Save") }
            },
            dismissButton = { TextButton(enabled = !photoActionBusy, onClick = { showPhotoCaptionEditor = false }) { Text("Cancel") } }
        )
    }
    if (showPhotoDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { if (!photoActionBusy) showPhotoDeleteConfirm = false },
            title = { Text("Delete photo?") },
            text = { Text("This photo post will be removed from PPA CONNECT. This cannot be undone.") },
            confirmButton = {
                TextButton(enabled = !photoActionBusy, onClick = {
                    val item = selectedGalleryItem
                    val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                    if (item == null || !item.isPostRecord || currentUid != uid) {
                        message = "Photo ownership could not be verified."
                        isError = true
                        showPhotoDeleteConfirm = false
                    } else {
                        photoActionBusy = true
                        FirebaseFirestore.getInstance().collection("posts").document(item.id)
                            .get().addOnSuccessListener { snap ->
                                if (!snap.exists() || snap.getString("uid") != currentUid) {
                                    photoActionBusy = false
                                    message = "You can delete only your own photo post."
                                    isError = true
                                } else {
                                    snap.reference.delete().addOnSuccessListener {
                                        photoActionBusy = false
                                        showPhotoDeleteConfirm = false
                                        showGalleryOptions = false
                                        selectedGalleryItem = null
                                        message = "Photo post deleted."
                                        isError = false
                                    }.addOnFailureListener { error ->
                                        photoActionBusy = false
                                        message = error.localizedMessage ?: "Photo delete failed."
                                        isError = true
                                    }
                                }
                            }.addOnFailureListener { error ->
                                photoActionBusy = false
                                message = error.localizedMessage ?: "Could not verify photo ownership."
                                isError = true
                            }
                    }
                }) { Text(if (photoActionBusy) "Deleting..." else "Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !photoActionBusy, onClick = { showPhotoDeleteConfirm = false }) { Text("Cancel") } }
        )
    }
    if (showPhotoPrivacyEditor) {
        AlertDialog(
            onDismissRequest = { if (!photoActionBusy) showPhotoPrivacyEditor = false },
            title = { Text("Photo privacy") },
            text = {
                Column {
                    listOf("public" to "Public", "friends" to "Only Friends", "private" to "Only Me").forEach { (value, label) ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = !photoActionBusy) { photoPrivacyDraft = value }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = photoPrivacyDraft == value, onClick = { photoPrivacyDraft = value }, enabled = !photoActionBusy)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !photoActionBusy, onClick = {
                    val item = selectedGalleryItem
                    val currentUid = FirebaseAuth.getInstance().currentUser?.uid
                    if (item == null || !item.isPostRecord || currentUid != uid) {
                        message = "Photo ownership could not be verified."
                        isError = true
                        showPhotoPrivacyEditor = false
                    } else {
                        photoActionBusy = true
                        FirebaseFirestore.getInstance().collection("posts").document(item.id)
                            .get().addOnSuccessListener { snap ->
                                if (!snap.exists() || snap.getString("uid") != currentUid) {
                                    photoActionBusy = false
                                    message = "You can change privacy only for your own photo post."
                                    isError = true
                                } else {
                                    snap.reference.update("audience", photoPrivacyDraft, "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                        .addOnSuccessListener {
                                            photoActionBusy = false
                                            selectedGalleryItem = item.copy(audience = photoPrivacyDraft)
                                            message = "Photo privacy updated."
                                            isError = false
                                            showPhotoPrivacyEditor = false
                                        }.addOnFailureListener { error ->
                                            photoActionBusy = false
                                            message = error.localizedMessage ?: "Photo privacy update failed."
                                            isError = true
                                        }
                                }
                            }.addOnFailureListener { error ->
                                photoActionBusy = false
                                message = error.localizedMessage ?: "Could not verify photo ownership."
                                isError = true
                            }
                    }
                }) { Text(if (photoActionBusy) "Saving..." else "Save") }
            },
            dismissButton = { TextButton(enabled = !photoActionBusy, onClick = { showPhotoPrivacyEditor = false }) { Text("Cancel") } }
        )
    }

    if (showProfilePhotoOptions || showCoverPhotoOptions) {
        val isCoverOptions = showCoverPhotoOptions
        val dismissPhotoOptions = {
            showProfilePhotoOptions = false
            showCoverPhotoOptions = false
        }
        Dialog(onDismissRequest = dismissPhotoOptions, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp)) {
                        Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(5.dp)
                            .clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)))
                        Spacer(Modifier.height(18.dp))
                        val profilePhotoAction: (String) -> Unit = { action ->
                            dismissPhotoOptions()
                            when (action) {
                                "see-profile" -> if (photoUrl.isNotBlank()) openGalleryItem(ProfileGalleryItem("current-profile-preview", photoUrl, photoUrl, "image", "Profile pictures", "Profile photo", photoOriginalUrl.takeIf { it.isNotBlank() }))
                                "choose-profile" -> { photoLibraryTarget = "profile"; photoLibraryTab = "Photos of you"; photoLibraryAlbum = null; showPhotoLibraryPicker = true }
                                "see-cover" -> if (coverPhotoUrl.isNotBlank()) openGalleryItem(ProfileGalleryItem("current-cover-preview", coverPhotoUrl, coverPhotoUrl, "image", "Cover photos", "Cover photo", coverPhotoOriginalUrl.takeIf { it.isNotBlank() }))
                                "upload-cover" -> coverPicker.launch("image/*")
                                "choose-cover" -> { photoLibraryTarget = "cover"; photoLibraryTab = "Photos of you"; photoLibraryAlbum = null; showPhotoLibraryPicker = true }
                            }
                        }
                        @Composable
                        fun PhotoOption(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, action: String) {
                            Row(
                                Modifier.fillMaxWidth().clickable { profilePhotoAction(action) }.padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Surface(Modifier.size(48.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(25.dp), tint = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                        if (isCoverOptions) {
                            PhotoOption(Icons.Default.Image, "See cover photo", "see-cover")
                            PhotoOption(Icons.Default.Upload, "Upload photo", "upload-cover")
                            PhotoOption(Icons.Default.FolderOpen, "Choose cover photo", "choose-cover")
                        } else {
                            PhotoOption(Icons.Default.AccountCircle, "See profile picture", "see-profile")
                            PhotoOption(Icons.Default.Image, "Choose profile picture", "choose-profile")
                        }
                    }
                }
            }
        }
    }
    if (showPhotoLibraryPicker) {
        val ownPhotoItems = (galleryItems + listOfNotNull(
            (photoOriginalUrl.ifBlank { photoUrl }).takeIf { it.isNotBlank() }?.let {
                ProfileGalleryItem("current-profile", it, photoUrl.ifBlank { it }, "image", "Profile pictures", "Profile photo")
            },
            (coverPhotoOriginalUrl.ifBlank { coverPhotoUrl }).takeIf { it.isNotBlank() }?.let {
                ProfileGalleryItem("current-cover", it, coverPhotoUrl.ifBlank { it }, "image", "Cover photos", "Cover photo")
            }
        )).filter { it.type == "image" }.distinctBy { it.url }
        val albumNames = listOf("Uploads", "Profile pictures", "Cover photos")
        val visiblePhotoItems = when (photoLibraryTab) {
            "Uploads" -> ownPhotoItems.filter { it.category == "Uploads" }
            "Albums" -> if (photoLibraryAlbum == null) emptyList() else ownPhotoItems.filter { it.category == photoLibraryAlbum }
            else -> ownPhotoItems
        }
        Dialog(onDismissRequest = { showPhotoLibraryPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            if (photoLibraryAlbum != null) photoLibraryAlbum = null else showPhotoLibraryPicker = false
                        }) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
                        Text(if (photoLibraryAlbum != null) photoLibraryAlbum!! else "Photos of you",
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(Modifier.width(48.dp))
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("Photos of you", "Uploads", "Albums").forEach { tab ->
                            FilterChip(selected = photoLibraryTab == tab, onClick = {
                                photoLibraryTab = tab
                                photoLibraryAlbum = null
                            }, label = { Text(tab) })
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (photoLibraryTab == "Albums" && photoLibraryAlbum == null) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            albumNames.forEach { album ->
                                val albumItems = ownPhotoItems.filter { it.category == album }
                                if (albumItems.isNotEmpty()) {
                                    val albumCoverUrl = rememberProfileDisplayUrl(albumItems.first().thumbnailUrl)
                                    Row(Modifier.fillMaxWidth().clickable { photoLibraryAlbum = album }.padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(model = albumCoverUrl, contentDescription = album,
                                            modifier = Modifier.size(76.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                            Text(album, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Text("${albumItems.size} photos", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = "Open album")
                                    }
                                }
                            }
                            if (albumNames.none { name -> ownPhotoItems.any { it.category == name } }) {
                                Text("Abhi koi album photo available nahi hai.", modifier = Modifier.padding(16.dp))
                            }
                        }
                    } else {
                        if (visiblePhotoItems.isEmpty()) {
                            // Keep the photo library empty without showing placeholder text.
                        } else {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                visiblePhotoItems.chunked(3).forEach { photoRow ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        photoRow.forEach { item ->
                                            Box(Modifier.weight(1f).aspectRatio(1f).clickable {
                                                val selectedOriginalPath = item.securePath ?: firebaseStorageObjectPath(item.url).orEmpty()
                                                val selectedDisplayUrl = item.thumbnailUrl.ifBlank { item.url }
                                                val updates = if (photoLibraryTarget == "cover") mapOf(
                                                    "coverPhotoUrl" to selectedDisplayUrl,
                                                    "coverPhotoOriginalPath" to selectedOriginalPath,
                                                    "coverPhotoOriginalUrl" to com.google.firebase.firestore.FieldValue.delete(),
                                                    "updatedAt" to System.currentTimeMillis()
                                                ) else mapOf(
                                                    "photoUrl" to selectedDisplayUrl,
                                                    "photoOriginalPath" to selectedOriginalPath,
                                                    "photoOriginalUrl" to com.google.firebase.firestore.FieldValue.delete(),
                                                    "updatedAt" to System.currentTimeMillis()
                                                )
                                                FirebaseFirestore.getInstance().collection("users").document(uid)
                                                    .set(updates, com.google.firebase.firestore.SetOptions.merge())
                                                    .addOnSuccessListener {
                                                        FirebaseFirestore.getInstance().collection("publicProfiles").document(uid)
                                                            .set(updates, com.google.firebase.firestore.SetOptions.merge())
                                                        FirebaseFirestore.getInstance().collection("publicProfileDirectory").document(uid)
                                                            .set(updates, com.google.firebase.firestore.SetOptions.merge())
                                                        if (photoLibraryTarget == "cover") {
                                                            coverPhotoUrl = selectedDisplayUrl
                                                            coverPhotoOriginalUrl = selectedOriginalPath
                                                        } else {
                                                            photoUrl = selectedDisplayUrl
                                                            photoOriginalUrl = selectedOriginalPath
                                                        }
                                                        showPhotoLibraryPicker = false
                                                        message = if (photoLibraryTarget == "cover") "Cover photo update ho gayi." else "Profile photo update ho gayi."
                                                        isError = false
                                                    }
                                                    .addOnFailureListener { exception ->
                                                        message = exception.localizedMessage ?: "Photo update nahi ho payi."
                                                        isError = true
                                                    }
                                            }) {
                                                AsyncImage(model = item.thumbnailUrl, contentDescription = item.caption.ifBlank { "Choose photo" },
                                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                            }
                                        }
                                        repeat(3 - photoRow.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showStoryComposer) CreateStoryDialog(uid, displayName, onDismiss = { showStoryComposer = false })
}


@Composable
private fun BlockUserAction(currentUid: String, targetUid: String, targetName: String, onChanged: (Boolean) -> Unit) {
    if (currentUid == targetUid) return
    val db = remember { FirebaseFirestore.getInstance() }
    var blocked by remember(currentUid, targetUid) { mutableStateOf(false) }
    var busy by remember(currentUid, targetUid) { mutableStateOf(false) }
    var confirm by remember(currentUid, targetUid) { mutableStateOf(false) }
    DisposableEffect(currentUid, targetUid) {
        val reg = db.collection("users").document(currentUid).collection("blockedUsers").document(targetUid)
            .addSnapshotListener { snap, _ -> blocked = snap?.exists() == true }
        onDispose { reg.remove() }
    }
    OutlinedButton(enabled = !busy, onClick = {
        if (blocked) {
            busy = true
            db.collection("users").document(currentUid).collection("blockedUsers").document(targetUid).delete()
                .addOnSuccessListener { busy = false; onChanged(false) }
                .addOnFailureListener { busy = false }
        } else confirm = true
    }, modifier = Modifier.fillMaxWidth()) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        else Icon(if (blocked) Icons.Default.PersonAdd else Icons.Default.Block, contentDescription = null)
        Spacer(Modifier.width(8.dp)); Text(if (blocked) "Unblock $targetName" else "Block user")
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Block $targetName?") },
        text = { Text("Their posts will be hidden from your feed. You can unblock them later from this profile.") },
        confirmButton = { TextButton(onClick = {
            confirm = false; busy = true
            db.collection("users").document(currentUid).collection("blockedUsers").document(targetUid)
                .set(mapOf("uid" to targetUid, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                .addOnSuccessListener { busy = false; onChanged(true) }
                .addOnFailureListener { busy = false }
        }) { Text("Block") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportUserAction(currentUid: String, targetUid: String, targetName: String, onSubmitted: (String) -> Unit) {
    if (currentUid == targetUid) return
    val db = remember { FirebaseFirestore.getInstance() }
    val reasons = listOf("Spam", "Harassment or bullying", "Hate speech", "Inappropriate content", "Fake account", "Other")
    var expanded by remember { mutableStateOf(false) }
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var details by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    OutlinedButton(
        enabled = !busy,
        onClick = { showDialog = true },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.Flag, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Report profile")
    }
    if (showDialog) AlertDialog(
        onDismissRequest = { if (!busy) showDialog = false },
        title = { Text("Report $targetName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Choose the reason. Reports are private and reviewed by the PPA CONNECT team.")
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                    OutlinedTextField(
                        value = selectedReason,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Reason") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        reasons.forEach { reason ->
                            DropdownMenuItem(text = { Text(reason) }, onClick = {
                                selectedReason = reason
                                expanded = false
                            })
                        }
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 500) details = it },
                    label = { Text("Additional details (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                val reportId = db.collection("userReports").document().id
                db.collection("userReports").document(reportId).set(mapOf(
                    "reporterUid" to currentUid,
                    "targetUid" to targetUid,
                    "reason" to selectedReason,
                    "details" to details.trim(),
                    "status" to "open",
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )).addOnSuccessListener {
                    busy = false
                    showDialog = false
                    details = ""
                    onSubmitted("Report submitted. Thank you for helping keep PPA CONNECT safe.")
                }.addOnFailureListener { exception ->
                    busy = false
                    onSubmitted(exception.localizedMessage ?: "Report submit nahi ho payi. Please try again.")
                }
            }) { Text(if (busy) "Submitting..." else "Submit report") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { showDialog = false }) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicProfileScreen(
    uid: String,
    currentUid: String,
    currentName: String,
    onOpenChat: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var displayName by remember(uid) { mutableStateOf("PPA Talk user") }
    var username by remember(uid) { mutableStateOf("") }
    var bio by remember(uid) { mutableStateOf("") }
    var photoUrl by remember(uid) { mutableStateOf("") }
    var coverPhotoUrl by remember(uid) { mutableStateOf("") }
    var hobby by remember(uid) { mutableStateOf("") }
    var school by remember(uid) { mutableStateOf("") }
    var favoritePlace by remember(uid) { mutableStateOf("") }
    var hometown by remember(uid) { mutableStateOf("") }
    var work by remember(uid) { mutableStateOf("") }
    var education by remember(uid) { mutableStateOf("") }
    var relationship by remember(uid) { mutableStateOf("") }
    var currentCity by remember(uid) { mutableStateOf("") }
    var interests by remember(uid) { mutableStateOf("") }
    var isPrivate by remember(uid) { mutableStateOf(false) }
    var professionalDashboardEnabled by remember(uid) { mutableStateOf(false) }
    var followerCount by remember(uid) { mutableIntStateOf(0) }
    var followingCount by remember(uid) { mutableIntStateOf(0) }
    var loading by remember(uid) { mutableStateOf(true) }
    var error by remember(uid) { mutableStateOf("") }
    var friendStatus by remember(uid) { mutableStateOf("Add Friend") }
    var hasIncomingPendingRequest by remember(uid) { mutableStateOf(false) }
    var hasOutgoingPendingRequest by remember(uid) { mutableStateOf(false) }
    var hasAcceptedFriendRequest by remember(uid) { mutableStateOf(false) }
    var isFriendActionRunning by remember(uid) { mutableStateOf(false) }
    var actionMessage by remember(uid) { mutableStateOf("") }
    var selectedTab by remember(uid) { mutableStateOf("All") }
    var profilePosts by remember(uid) { mutableStateOf<List<FeedPost>>(emptyList()) }
    var profileAlbumPhotos by remember(uid) { mutableStateOf<List<FeedPost>>(emptyList()) }
    var profileAlbumPhotoIds by remember(uid) { mutableStateOf<Set<String>>(emptySet()) }
    var profileAlbumPhotoCategories by remember(uid) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var profilePostCategories by remember(uid) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var profileGalleryFilter by remember(uid) { mutableStateOf("All photos") }
    var profilePostsLoading by remember(uid) { mutableStateOf(true) }
    var selectedProfileCommentPost by remember(uid) { mutableStateOf<FeedPost?>(null) }
    var selectedProfileMediaPost by remember(uid) { mutableStateOf<FeedPost?>(null) }
    var selectedProfileImage by remember(uid) { mutableStateOf<String?>(null) }
    var showFriendOptions by remember(uid) { mutableStateOf(false) }
    var friendOptionsPage by remember(uid) { mutableStateOf("menu") }
    var confirmUnfriend by remember(uid) { mutableStateOf(false) }
    var breakSeeLess by remember(uid) { mutableStateOf("See profile anywhere") }
    var breakLimit by remember(uid) { mutableStateOf("Keep current privacy settings") }
    var breakPastPosts by remember(uid) { mutableStateOf("Keep all posts as they are") }
    var friendLists by remember(uid) { mutableStateOf(setOf<String>()) }
    var isFavoriteFriend by remember(uid) { mutableStateOf(false) }

    DisposableEffect(uid, currentUid) {
        val directoryRegistration = db.collection("profileDirectory").document(uid)
            .addSnapshotListener { directory, directoryError ->
                if (directoryError == null && directory != null && directory.exists()) {
                    displayName = directory.getString("displayName")?.takeIf { it.isNotBlank() } ?: displayName
                    username = directory.getString("username").orEmpty()
                    // The owner's publicProfiles document is the source of truth for
                    // their media URLs. Private profiles intentionally omit media URLs
                    // from profileDirectory, so never overwrite the owner's URLs here.
                    if (uid != currentUid) {
                        photoUrl = directory.getString("photoUrl").orEmpty()
                        coverPhotoUrl = directory.getString("coverPhotoUrl").orEmpty()
                    }
                    isPrivate = directory.getString("profileVisibility") == "private"
                    professionalDashboardEnabled = directory.getBoolean("professionalDashboardEnabled") == true
                    loading = false
                }
            }
        val profileRegistration = db.collection("publicProfiles").document(uid)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    val denied = exception.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                    isPrivate = denied
                    error = if (denied) "" else (exception.localizedMessage ?: "Profile load nahi ho payi.")
                    loading = false
                } else if (snapshot != null && snapshot.exists()) {
                    displayName = snapshot.getString("displayName")?.takeIf { it.isNotBlank() } ?: "PPA Talk user"
                    username = snapshot.getString("username").orEmpty()
                    bio = snapshot.getString("bio").orEmpty()
                    photoUrl = snapshot.getString("photoUrl").orEmpty()
                    coverPhotoUrl = snapshot.getString("coverPhotoUrl").orEmpty()
                    hobby = snapshot.getString("hobby").orEmpty()
                    school = snapshot.getString("school").orEmpty()
                    favoritePlace = snapshot.getString("favoritePlace").orEmpty()
                    currentCity = snapshot.getString("currentCity").orEmpty()
                    hometown = snapshot.getString("hometown").orEmpty()
                    work = snapshot.getString("work").orEmpty()
                    education = snapshot.getString("education").orEmpty()
                    relationship = snapshot.getString("relationshipStatus").orEmpty()
                    interests = snapshot.getString("interests").orEmpty()
                    isPrivate = snapshot.getString("profileVisibility") == "private"
                    professionalDashboardEnabled = snapshot.getBoolean("professionalDashboardEnabled") == true
                    loading = false
                } else {
                    error = "Is user ki public profile abhi available nahi hai."
                    loading = false
                }
            }
        val outgoingRegistration = db.collection("friendRequests").document("${currentUid}_${uid}")
            .addSnapshotListener { request, _ ->
                hasOutgoingPendingRequest = request?.getString("status") == "pending"
                hasAcceptedFriendRequest = hasAcceptedFriendRequest || request?.getString("status") == "accepted"
                friendStatus = when {
                    hasAcceptedFriendRequest -> "Friends"
                    hasIncomingPendingRequest -> "Confirm Request"
                    hasOutgoingPendingRequest -> "Requested"
                    else -> "Add Friend"
                }
            }
        val incomingRegistration = db.collection("friendRequests").document("${uid}_${currentUid}")
            .addSnapshotListener { request, _ ->
                hasIncomingPendingRequest = request?.getString("status") == "pending"
                hasAcceptedFriendRequest = hasAcceptedFriendRequest || request?.getString("status") == "accepted"
                friendStatus = when {
                    hasAcceptedFriendRequest -> "Friends"
                    hasIncomingPendingRequest -> "Confirm Request"
                    hasOutgoingPendingRequest -> "Requested"
                    else -> "Add Friend"
                }
            }
        val followersRegistration = db.collection("followers").document(uid).collection("list")
            .addSnapshotListener { snapshot, _ -> followerCount = snapshot?.size() ?: 0 }
        val followingRegistration = db.collection("following").document(uid).collection("list")
            .addSnapshotListener { snapshot, _ -> followingCount = snapshot?.size() ?: 0 }
        onDispose { directoryRegistration.remove(); profileRegistration.remove(); outgoingRegistration.remove(); incomingRegistration.remove(); followersRegistration.remove(); followingRegistration.remove() }
    }

    DisposableEffect(uid, currentUid, friendStatus, isPrivate) {
        profilePostsLoading = true
        val visibleAudiences = if (friendStatus == "Friends") listOf("public", "friends") else listOf("public")
        val registration = db.collection("posts")
            .whereEqualTo("uid", uid)
            .whereIn("audience", visibleAudiences)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    profilePosts = emptyList()
                    profilePostsLoading = false
                    android.util.Log.w("PpaPublicProfile", "Could not load profile posts uid=$uid", exception)
                    if (!isPrivate || friendStatus == "Friends") {
                        error = exception.localizedMessage ?: "Profile photos and Reels could not be loaded."
                    }
                } else if (snapshot != null) {
                    profilePostCategories = profileAlbumPhotoCategories + snapshot.documents.associate { doc ->
                        val kind = doc.getString("photoKind").orEmpty().lowercase()
                        doc.id to when {
                            kind == "cover" -> "Cover photos"
                            kind == "profile" -> "Profile pictures"
                            (doc.get("taggedUsers") as? List<*>)?.filterIsInstance<String>()?.contains(uid) == true -> "Tagged photos"
                            else -> "Uploads"
                        }
                    }
                    profilePosts = snapshot.documents.map { doc ->
                        FeedPost(
                            doc.id,
                            doc.getString("uid") ?: uid,
                            doc.getString("authorName") ?: displayName,
                            doc.getString("text") ?: "",
                            doc.getTimestamp("createdAt")?.toDate(),
                            doc.getString("mediaUrl").orEmpty(),
                            doc.getString("mediaType").orEmpty(),
                            doc.getString("postType") ?: "post",
                            doc.getString("storagePath").orEmpty(),
                            doc.getString("textBackgroundStyle").orEmpty(),
                            statusType = doc.getString("statusType").orEmpty(),
                            statusEmoji = doc.getString("statusEmoji").orEmpty(),
                            statusLabel = doc.getString("statusLabel").orEmpty(),
                            statusDetail = doc.getString("statusDetail").orEmpty(),
                            location = doc.getString("location").orEmpty(),
                            thumbnailUrl = doc.getString("thumbnailUrl").orEmpty(),
                            mediaPaths = ((doc.get("mediaPaths") as? List<*>)?.filterIsInstance<String>().orEmpty())
                                .ifEmpty { listOfNotNull(doc.getString("storagePath")?.takeIf { it.isNotBlank() }) }
                        )
                    }.sortedByDescending { it.createdAt?.time ?: 0L }
                    profilePostsLoading = false
                }
            }
        onDispose { registration.remove() }
    }

    DisposableEffect(uid, currentUid, friendStatus, isPrivate) {
        val canViewProfileAlbum = uid == currentUid || !isPrivate || friendStatus == "Friends"
        if (!canViewProfileAlbum) {
            profileAlbumPhotos = emptyList()
            profileAlbumPhotoIds = emptySet()
            profileAlbumPhotoCategories = emptyMap()
            onDispose { }
        } else {
            val registration = db.collection("users").document(uid)
                .collection("profilePhotos")
                .addSnapshotListener { snapshot, exception ->
                    if (exception != null) {
                        profileAlbumPhotos = emptyList()
                        profileAlbumPhotoIds = emptySet()
                        profileAlbumPhotoCategories = emptyMap()
                        android.util.Log.w("PpaPublicProfile", "Could not load profile photo album uid=$uid", exception)
                    } else if (snapshot != null) {
                        val albumPosts = snapshot.documents.mapNotNull { doc ->
                            val photoUrl = doc.getString("photoUrl").orEmpty()
                            val photoKind = doc.getString("photoKind").orEmpty().lowercase()
                            if (photoKind !in listOf("profile", "cover") ||
                                !(photoUrl.startsWith("https://") || photoUrl.startsWith("http://"))) {
                                return@mapNotNull null
                            }
                            val syntheticId = "profile-album:${doc.id}"
                            FeedPost(
                                syntheticId,
                                uid,
                                displayName,
                                if (photoKind == "cover") "Cover photo" else "Profile photo",
                                doc.getTimestamp("createdAt")?.toDate(),
                                photoUrl,
                                "image",
                                "post",
                                "",
                                "",
                                thumbnailUrl = photoUrl,
                                mediaPaths = emptyList()
                            )
                        }.sortedByDescending { it.createdAt?.time ?: 0L }
                        profileAlbumPhotos = albumPosts
                        profileAlbumPhotoIds = albumPosts.map { it.id }.toSet()
                        profileAlbumPhotoCategories = snapshot.documents.mapNotNull { doc ->
                            val kind = doc.getString("photoKind").orEmpty().lowercase()
                            if (kind !in listOf("profile", "cover")) null
                            else "profile-album:${doc.id}" to if (kind == "cover") "Cover photos" else "Profile pictures"
                        }.toMap()
                        profilePostCategories = profilePostCategories.filterKeys { !it.startsWith("profile-album:") } +
                            profileAlbumPhotoCategories
                    }
                }
            onDispose { registration.remove() }
        }
    }

    // A private profile becomes visible to an accepted friend; keep privacy for everyone else.
    if (isPrivate && friendStatus != "Friends") {
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().height(205.dp)) {
                if (coverPhotoUrl.isNotBlank()) AsyncImage(model = coverPhotoUrl, contentDescription = "Cover photo",
                    modifier = Modifier.fillMaxSize().clickable { if (!isPrivate || friendStatus == "Friends") selectedProfileImage = coverPhotoUrl }, contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center) { Icon(Icons.Default.Photo, null, tint = RoyalBlue, modifier = Modifier.size(48.dp)) }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp).offset(y = 48.dp)) {
                    if (photoUrl.isNotBlank()) AsyncImage(model = photoUrl, contentDescription = "Profile photo",
                        modifier = Modifier.size(118.dp).padding(4.dp).clip(CircleShape).clickable { if (!isPrivate) selectedProfileImage = photoUrl }, contentScale = ContentScale.Crop)
                    else Icon(Icons.Default.AccountCircle, null, tint = RoyalBlue, modifier = Modifier.size(118.dp).padding(4.dp))
                }
            }
            Spacer(Modifier.height(45.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                // The main profile photo is already shown overlapping the cover above.
                // Do not render a second fallback avatar beside the profile name.
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    if (username.isNotBlank()) Text("@$username", color = RoyalBlue)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        enabled = !isFriendActionRunning,
                        onClick = {
                            isFriendActionRunning = true
                            if (friendStatus == "Friends") {
                                isFriendActionRunning = false
                                showFriendOptions = true
                                friendOptionsPage = "menu"
                            } else if (friendStatus == "Requested") {
                                cancelFriendRequestSafely(db, currentUid, uid) { success, detail ->
                                    isFriendActionRunning = false
                                    actionMessage = detail
                                    if (success) friendStatus = "Add Friend"
                                }
                            } else if (friendStatus == "Confirm Request") {
                                acceptFriendRequestSafely(db, currentUid, uid, currentName, displayName) { success, detail ->
                                    isFriendActionRunning = false
                                    actionMessage = detail
                                    if (success) friendStatus = "Friends"
                                }
                            } else {
                                friendStatus = "Requested"
                                sendFriendRequestSafely(db, currentUid, uid, currentName, displayName) { success, detail ->
                                    isFriendActionRunning = false
                                    actionMessage = detail
                                    if (!success && !detail.contains("already sent", ignoreCase = true)) friendStatus = "Add Friend"
                                    else friendStatus = "Requested"
                                }
                            }
                        }, modifier = Modifier.weight(1f)
                    ) {
                        if (isFriendActionRunning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(if (friendStatus == "Friends") Icons.Default.PersonRemove else Icons.Default.PersonAdd, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFriendActionRunning) { if (friendStatus == "Requested") "Cancelling..." else "Sending..." } else if (friendStatus == "Requested") "Cancel Request" else if (friendStatus == "Friends") "Friends" else friendStatus)
                    }
                    OutlinedButton(onClick = { if (!isPrivate || friendStatus == "Friends") onOpenChat(uid, displayName) else actionMessage = "Message karne ke liye pehle friend request accept honi chahiye." }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Chat, null); Spacer(Modifier.width(6.dp)); Text("Message")
                    }
                }
                BlockUserAction(currentUid, uid, displayName) { blocked -> actionMessage = if (blocked) "User blocked. Their posts will be hidden from your feed." else "User unblocked." }
                ReportUserAction(currentUid, uid, displayName) { actionMessage = it }
                if (actionMessage.isNotBlank()) Text(actionMessage, color = RoyalBlue, style = MaterialTheme.typography.bodySmall)
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("This profile is private", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Add this person as a friend to see their posts, photos and personal details.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().height(205.dp)) {
                if (coverPhotoUrl.isNotBlank()) AsyncImage(model = coverPhotoUrl, contentDescription = "Cover photo",
                    modifier = Modifier.fillMaxSize().clickable { if (!isPrivate || friendStatus == "Friends") selectedProfileImage = coverPhotoUrl }, contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center) { Icon(Icons.Default.Photo, null, tint = RoyalBlue, modifier = Modifier.size(48.dp)) }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp).offset(y = 48.dp)) {
                    if (photoUrl.isNotBlank()) AsyncImage(model = photoUrl, contentDescription = "Profile photo",
                        modifier = Modifier.size(118.dp).padding(4.dp).clip(CircleShape).clickable { if (!isPrivate || friendStatus == "Friends") selectedProfileImage = photoUrl }, contentScale = ContentScale.Crop)
                    else Icon(Icons.Default.AccountCircle, null, tint = RoyalBlue, modifier = Modifier.size(118.dp).padding(4.dp))
                }
            }
            Spacer(Modifier.height(45.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                // The main profile photo is already shown overlapping the cover above.
                // Do not render a second fallback avatar beside the profile name.
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    if (username.isNotBlank()) Text("@$username", color = RoyalBlue)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (bio.isNotBlank()) Text(bio, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Posts", fontWeight = FontWeight.SemiBold)
                    }
                    if (professionalDashboardEnabled) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(followerCount.toString(), fontWeight = FontWeight.Bold)
                            Text("Followers", fontWeight = FontWeight.SemiBold)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(followingCount.toString(), fontWeight = FontWeight.Bold)
                            Text("Following", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Friends", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        enabled = !isFriendActionRunning && friendStatus != "Requested",
                        onClick = {
                            isFriendActionRunning = true
                            actionMessage = if (friendStatus == "Confirm Request") "Accepting friend request..." else "Sending friend request..."
                            if (friendStatus == "Friends") {
                                isFriendActionRunning = false
                                showFriendOptions = true
                                friendOptionsPage = "menu"
                            } else if (friendStatus == "Requested") {
                                cancelFriendRequestSafely(db, currentUid, uid) { success, detail ->
                                    isFriendActionRunning = false
                                    actionMessage = detail
                                    if (success) friendStatus = "Add Friend"
                                }
                            } else if (friendStatus == "Confirm Request") {
                                acceptFriendRequestSafely(db, currentUid, uid, currentName, displayName) { success, detail ->
                                    isFriendActionRunning = false
                                    actionMessage = detail
                                    if (success) friendStatus = "Friends"
                                }
                            } else {
                                // Update the button immediately while Firestore confirms the request.
                                friendStatus = "Requested"
                                sendFriendRequestSafely(db, currentUid, uid, currentName, displayName) { success, detail ->
                                    isFriendActionRunning = false
                                    actionMessage = detail
                                    if (!success && !detail.contains("already sent", ignoreCase = true)) {
                                        friendStatus = "Add Friend"
                                    } else {
                                        friendStatus = "Requested"
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isFriendActionRunning) CircularProgressIndicator(
                            modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary
                        ) else Icon(
                            if (friendStatus == "Friends") Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFriendActionRunning) { if (friendStatus == "Friends") "Removing..." else if (friendStatus == "Requested") "Cancelling..." else "Please wait..." } else if (friendStatus == "Friends") "Friends" else friendStatus)
                    }
                    OutlinedButton(
                        onClick = { if (!isPrivate || friendStatus == "Friends") onOpenChat(uid, displayName) else actionMessage = "Message karne ke liye pehle friend request accept honi chahiye." },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Chat, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Message")
                    }
                }
                BlockUserAction(currentUid, uid, displayName) { blocked -> actionMessage = if (blocked) "User blocked. Their posts will be hidden from your feed." else "User unblocked." }
                ReportUserAction(currentUid, uid, displayName) { actionMessage = it }
                if (actionMessage.isNotBlank()) Text(actionMessage, color = RoyalBlue, style = MaterialTheme.typography.bodySmall)
            }
            if (showFriendOptions && friendStatus == "Friends" && friendOptionsPage == "menu") {
                ModalBottomSheet(
                    onDismissRequest = { showFriendOptions = false },
                    dragHandle = { BottomSheetDefaults.DragHandle() }
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                        listOf(
                            "Take a break" to Icons.Default.PersonOff,
                            "Edit friend list" to Icons.Default.Edit,
                            "Favorites" to Icons.Default.Star,
                            "Unfriend" to Icons.Default.PersonRemove
                        ).forEach { (option, optionIcon) ->
                            Row(
                                Modifier.fillMaxWidth().height(76.dp).clickable {
                                    friendOptionsPage = when(option) {
                                        "Take a break" -> "break"
                                        "Edit friend list" -> "lists"
                                        "Favorites" -> "favorites"
                                        else -> "unfriend"
                                    }
                                }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(54.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(optionIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Spacer(Modifier.width(16.dp))
                                Text(option, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            if (showFriendOptions && friendStatus == "Friends" && friendOptionsPage != "menu") {
                AlertDialog(onDismissRequest = { showFriendOptions = false },
                    title = { Text(when(friendOptionsPage) { "menu" -> displayName; "break" -> "Take a break"; "see" -> "See less of profile"; "limit" -> "Limit profile visibility"; "past" -> "Edit who can see past posts"; "lists" -> "Edit friend list"; "favorites" -> "Favorites"; else -> "Friend options" }) },
                    text = {
                        Column(Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                            when(friendOptionsPage) {
                                "menu" -> listOf("Take a break", "Edit friend list", "Favorites", "Unfriend").forEach { option ->
                                    TextButton(onClick = { friendOptionsPage = when(option) { "Take a break" -> "break"; "Edit friend list" -> "lists"; "Favorites" -> "favorites"; else -> "unfriend" } }, modifier = Modifier.fillMaxWidth()) {
                                        Icon(when(option) { "Take a break" -> Icons.Default.PersonOff; "Edit friend list" -> Icons.Default.Edit; "Favorites" -> Icons.Default.Star; else -> Icons.Default.PersonRemove }, null)
                                        Spacer(Modifier.width(12.dp)); Text(option)
                                    }
                                }
                                "break" -> {
                                    Text("Stay friends while controlling what you see and what they can see.")
                                    TextButton(onClick = { friendOptionsPage = "see" }) { Text("See less of " + displayName + "'s profile") }
                                    TextButton(onClick = { friendOptionsPage = "limit" }) { Text("Limit what " + displayName + "'s profile will see") }
                                    TextButton(onClick = { friendOptionsPage = "past" }) { Text("Edit who can see past posts") }
                                }
                                "see" -> listOf("See profile anywhere", "Limit where you see this profile").forEach { v -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(breakSeeLess == v, onClick = { breakSeeLess = v }); Text(v) } }
                                "limit" -> listOf("Keep current privacy settings", "Hide your posts from this profile").forEach { v -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(breakLimit == v, onClick = { breakLimit = v }); Text(v) } }
                                "past" -> listOf("Keep all posts as they are", "Remove yourself from all their posts").forEach { v -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(breakPastPosts == v, onClick = { breakPastPosts = v }); Text(v) } }
                                "lists" -> listOf("Close Friends", "Acquaintances", "Unnamed List", "Restricted").forEach { v -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(friendLists.contains(v), onCheckedChange = { checked -> friendLists = if (checked) friendLists + v else friendLists - v }); Text(v) } }
                                "favorites" -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(isFavoriteFriend, onCheckedChange = { isFavoriteFriend = it }); Text("Add to Favorites") }
                                "unfriend" -> Text("Are you sure you want to remove " + displayName + " as your friend?")
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            if (friendOptionsPage == "unfriend") {
                                showFriendOptions = false
                                isFriendActionRunning = true
                                unfriendSafely(db, currentUid, uid) { success, detail ->
                                    isFriendActionRunning = false
                                    actionMessage = detail
                                    if (success) friendStatus = "Add Friend"
                                }
                            } else if (friendOptionsPage == "menu") showFriendOptions = false
                            else if (friendOptionsPage in listOf("see","limit","past")) friendOptionsPage = "break"
                            else showFriendOptions = false
                        }) { Text(if (friendOptionsPage == "unfriend") "Yes" else if (friendOptionsPage in listOf("see","limit","past")) "Save" else "Done") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            if (friendOptionsPage == "unfriend") {
                                showFriendOptions = false
                                friendOptionsPage = "menu"
                            } else if (friendOptionsPage == "menu") showFriendOptions = false
                            else friendOptionsPage = if (friendOptionsPage in listOf("see","limit","past")) "break" else "menu"
                        }) { Text(if (friendOptionsPage == "unfriend") "No" else if (friendOptionsPage == "menu") "Cancel" else "Back") }
                    }
                )
            }
            if (confirmUnfriend) AlertDialog(onDismissRequest = { confirmUnfriend = false }, title = { Text("Confirm unfriend") }, text = { Text("Are you sure you want to remove " + displayName + " as your friend?") }, confirmButton = { TextButton(onClick = { confirmUnfriend = false; isFriendActionRunning = true; unfriendSafely(db, currentUid, uid) { success, detail -> isFriendActionRunning = false; actionMessage = detail; if (success) friendStatus = "Add Friend" } }) { Text("Confirm") } }, dismissButton = { TextButton(onClick = { confirmUnfriend = false }) { Text("Cancel") } })
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Reels", "Photos").forEach { tab ->
                    FilterChip(selected = selectedTab == tab, onClick = { selectedTab = tab }, label = { Text(tab) })
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            if (selectedTab == "All") {
                @Composable
                fun DetailSection(title: String, rows: List<Pair<String, String>>, icon: androidx.compose.ui.graphics.vector.ImageVector) {
                    val visibleRows = rows.filter { it.second.isNotBlank() }
                    if (visibleRows.isNotEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            visibleRows.forEach { (label, value) ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(icon, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(34.dp))
                                    Spacer(Modifier.width(18.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (label.isNotBlank()) Text(label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(value, style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                DetailSection("Personal details", listOf(
                    "Current city" to currentCity.ifBlank { favoritePlace },
                    "Hometown" to hometown,
                    "Relationship" to relationship
                ), Icons.Default.Home)

                DetailSection("Work", listOf(
                    "" to work
                ), Icons.Default.Work)

                DetailSection("Education", listOf(
                    "" to school.ifBlank { education }
                ), Icons.Default.School)

                DetailSection("Hobbies", listOf(
                    "" to hobby
                ), Icons.Default.Favorite)

                DetailSection("Interests", listOf(
                    "" to interests
                ), Icons.Default.Info)

            } else {
                val isProfileReelsTab = selectedTab == "Reels"
                val profileMediaPosts = if (isProfileReelsTab) {
                    profilePosts.filter {
                        it.postType.equals("reel", true) || it.postType.equals("reels", true) ||
                            it.mediaType.contains("video", true)
                    }
                } else {
                    (profilePosts + profileAlbumPhotos)
                        .filter { it.mediaType.equals("image", true) || it.mediaType.equals("gif", true) }
                        .distinctBy { post ->
                            post.storagePath.takeIf { it.isNotBlank() }
                                ?: post.mediaPaths.firstOrNull()?.takeIf { it.isNotBlank() }
                                ?: firebaseStorageObjectPath(post.mediaUrl)
                                ?: post.id
                        }
                        .filter { post ->
                            when (profileGalleryFilter) {
                                "Cover photos" -> profilePostCategories[post.id] == "Cover photos"
                                "Profile pictures" -> profilePostCategories[post.id] == "Profile pictures"
                                "Tagged photos" -> profilePostCategories[post.id] == "Tagged photos"
                                else -> true
                            }
                        }
                        .sortedByDescending { it.createdAt?.time ?: 0L }
                }
                if (!isProfileReelsTab) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Tagged photos", "Cover photos", "Profile pictures", "All photos").forEach { filter ->
                            FilterChip(
                                selected = profileGalleryFilter == filter,
                                onClick = { profileGalleryFilter = filter },
                                label = { Text(filter) }
                            )
                        }
                    }
                } else {
                    Text("All reels", modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    if (isProfileReelsTab) "Reels" else "Photos",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
                )
                if (profilePostsLoading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (profileMediaPosts.isEmpty()) {
                    Text(
                        if (isProfileReelsTab) "No Reels to show yet." else "No photos to show yet.",
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    profileMediaPosts.chunked(3).forEach { rowPosts ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            rowPosts.forEach { post ->
                                val isVideo = isProfileReelsTab
                                val isAlbumPhoto = profileAlbumPhotoIds.contains(post.id)
                                val mediaUrl = if (isAlbumPhoto) {
                                    rememberSecureMediaUrl("image", "", "", post.mediaUrl)
                                } else if (isVideo) {
                                    rememberSecureMediaUrl("reel", post.id, post.mediaPaths.firstOrNull() ?: post.storagePath, post.mediaUrl)
                                } else {
                                    rememberSecureMediaUrl("image", post.id, post.mediaPaths.firstOrNull() ?: post.storagePath, post.mediaUrl)
                                }
                                val thumbnail = post.thumbnailUrl.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                                    ?: mediaUrl.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
                                Box(
                                    Modifier.weight(1f).aspectRatio(if (isVideo) 0.5625f else 1f)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            if (!isVideo && thumbnail.isNotBlank()) selectedProfileImage = thumbnail
                                            else selectedProfileMediaPost = post
                                        }
                                ) {
                                    if (thumbnail.isNotBlank()) {
                                        AsyncImage(
                                            model = thumbnail,
                                            contentDescription = if (isVideo) "Friend reel thumbnail" else "Friend photo",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    if (isVideo) {
                                        Icon(Icons.Default.PlayCircleFilled, contentDescription = "Reel",
                                            tint = Color.White, modifier = Modifier.align(Alignment.Center).size(42.dp))
                                        Text("REEL", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.BottomStart).padding(5.dp))
                                    }
                                }
                            }
                            repeat(3 - rowPosts.size) {
                                Spacer(Modifier.weight(1f).aspectRatio(if (isProfileReelsTab) 0.5625f else 1f))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    selectedProfileMediaPost?.let { post ->
        Dialog(
            onDismissRequest = { selectedProfileMediaPost = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = Color.Black) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    FeedPostCard(
                        post = post,
                        currentUid = currentUid,
                        onOpenAuthorProfile = {},
                        onOpenReel = {},
                        onHidePost = {},
                        onCommentsClick = { selectedProfileCommentPost = post }
                    )
                    IconButton(
                        onClick = { selectedProfileMediaPost = null },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close reel", tint = Color.White)
                    }
                }
            }
        }
    }

    selectedProfileCommentPost?.let { post ->
        PostCommentsDialog(post = post, currentUid = currentUid) {
            selectedProfileCommentPost = null
        }
    }

    selectedProfileImage?.let { imageUrl ->
        Dialog(
            onDismissRequest = { selectedProfileImage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = Color.Black) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = "Full-screen profile or cover photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    IconButton(
                        onClick = { selectedProfileImage = null },
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close photo",
                            tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun GroupsScreen(uid: String, modifier: Modifier = Modifier, initialGroupId: String? = null, onInitialGroupOpened: () -> Unit = {}) {
    val db = remember { FirebaseFirestore.getInstance() }
    var groups by remember(uid) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var invitations by remember(uid) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    DisposableEffect(uid, initialGroupId) {
        val reg = db.collection("groups").addSnapshotListener { snap, ex ->
            if (ex != null) error = ex.localizedMessage ?: "Groups load nahi ho paaye."
            else {
                val loadedGroups = snap?.documents.orEmpty().map { d -> mapOf("id" to d.id, "name" to (d.getString("name") ?: "Community"), "description" to (d.getString("description") ?: ""), "memberIds" to (d.get("memberIds") as? List<String> ?: emptyList()), "adminIds" to (d.get("adminIds") as? List<String> ?: emptyList()), "ownerUid" to d.getString("ownerUid").orEmpty(), "visibility" to (d.getString("visibility") ?: "public")) }
                groups = loadedGroups
                if (!initialGroupId.isNullOrBlank()) {
                    loadedGroups.firstOrNull { it["id"] == initialGroupId }?.let { target ->
                        selected = target
                        onInitialGroupOpened()
                    }
                }
            }
        }
        val inviteReg = db.collection("groupInvitations").whereEqualTo("invitedUid", uid).whereEqualTo("status", "pending")
            .addSnapshotListener { snap, ex ->
                if (ex != null) error = ex.localizedMessage ?: "Invitations load failed"
                else invitations = snap?.documents.orEmpty().map { d ->
                    mapOf("id" to d.id, "groupId" to d.getString("groupId").orEmpty(),
                        "groupName" to d.getString("groupName").orEmpty(), "inviterUid" to d.getString("inviterUid").orEmpty())
                }
            }
        onDispose { reg.remove(); inviteReg.remove() }
    }
    val joined = groups.filter { uid in (it["memberIds"] as? List<*> ?: emptyList<Any>()) }
    var groupPreviews by remember(uid) { mutableStateOf<Map<String, Pair<String, Long>>>(emptyMap()) }
    val joinedGroupIds = joined.map { it["id"].toString() }.sorted()
    DisposableEffect(uid, joinedGroupIds) {
        val registrations = joinedGroupIds.map { groupId ->
            db.collection("groups").document(groupId).collection("messages")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(1).addSnapshotListener { snapshot, _ ->
                    val latest = snapshot?.documents?.firstOrNull()
                    val preview = latest?.getString("text").orEmpty()
                    val createdAt = latest?.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    groupPreviews = if (latest == null) groupPreviews - groupId
                        else groupPreviews + (groupId to (preview.take(100) to createdAt))
                }
        }
        onDispose { registrations.forEach { it.remove() } }
    }
    var groupUnreadCounts by remember(uid) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    DisposableEffect(uid, joinedGroupIds) {
        val receiptRegistrations = mutableMapOf<String, com.google.firebase.firestore.ListenerRegistration>()
        val messageRegistrations = mutableMapOf<String, com.google.firebase.firestore.ListenerRegistration>()
        joinedGroupIds.forEach { groupId ->
            val groupRef = db.collection("groups").document(groupId)
            val receiptReg = groupRef.collection("readReceipts").document(uid).addSnapshotListener { receipt, _ ->
                messageRegistrations.remove(groupId)?.remove()
                val readAt = receipt?.getTimestamp("lastReadAt")
                var query = groupRef.collection("messages").orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                if (readAt != null) query = query.whereGreaterThan("createdAt", readAt)
                query = query.limit(500)
                messageRegistrations[groupId] = query.addSnapshotListener { snapshot, _ ->
                    val unread = snapshot?.documents?.count { it.getString("uid") != uid } ?: 0
                    groupUnreadCounts = if (unread > 0) groupUnreadCounts + (groupId to unread)
                        else groupUnreadCounts - groupId
                }
            }
            receiptRegistrations[groupId] = receiptReg
        }
        onDispose {
            receiptRegistrations.values.forEach { it.remove() }
            messageRegistrations.values.forEach { it.remove() }
        }
    }
    val recentJoined = joined.sortedByDescending { groupPreviews[it["id"].toString()]?.second ?: 0L }
    val discover = groups.filter { it["visibility"] == "public" && uid !in (it["memberIds"] as? List<*> ?: emptyList<Any>()) && (it["name"].toString().contains(search, true) || it["description"].toString().contains(search, true)) }
    if (selected != null) { GroupChatScreen(uid, selected!!, modifier) { selected = null }; return }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Groups & Communities", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = RoyalBlue)
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("New group name") }, singleLine = true)
        OutlinedTextField(description, { description = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 2)
        Button(enabled = name.trim().length >= 3 && !busy, onClick = {
            busy = true; error = ""; val ref = db.collection("groups").document()
            ref.set(mapOf("name" to name.trim(), "description" to description.trim(), "ownerUid" to uid, "adminIds" to listOf(uid), "memberIds" to listOf(uid), "visibility" to "public", "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(), "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                .addOnSuccessListener { name = ""; description = ""; busy = false }
                .addOnFailureListener { error = it.localizedMessage ?: "Group create failed"; busy = false }
        }) { Text(if (busy) "Creating…" else "Create Group") }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (invitations.isNotEmpty()) {
            Text("Group invitations", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            invitations.forEach { invite ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(invite["groupName"].toString(), fontWeight = FontWeight.Bold)
                            Text("Invited by " + invite["inviterUid"].toString().take(14), style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = {
                            val inviteRef = db.collection("groupInvitations").document(invite["id"].toString())
                            val groupRef = db.collection("groups").document(invite["groupId"].toString())
                            db.runTransaction { tx ->
                                val currentInvite = tx.get(inviteRef)
                                val currentGroup = tx.get(groupRef)
                                if (currentInvite.getString("status") != "pending") throw IllegalStateException("Invitation is no longer available.")
                                val members = currentGroup.get("memberIds") as? List<String> ?: emptyList()
                                if (uid !in members) tx.update(groupRef, "memberIds", com.google.firebase.firestore.FieldValue.arrayUnion(uid),
                                    "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                tx.update(inviteRef, "status", "accepted", "respondedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                null
                            }.addOnFailureListener { error = it.localizedMessage ?: "Could not accept invitation" }
                        }) { Text("Accept") }
                        TextButton(onClick = {
                            db.collection("groupInvitations").document(invite["id"].toString())
                                .update("status", "declined", "respondedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                .addOnFailureListener { error = it.localizedMessage ?: "Could not decline invitation" }
                        }) { Text("Decline") }
                    }
                }
            }
        }
        Text("Your groups", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (joined.isEmpty()) Text("You have not joined any groups yet.")
        recentJoined.forEach { group ->
            val groupId = group["id"].toString()
            val latest = groupPreviews[groupId]
            Card(Modifier.fillMaxWidth().clickable { selected = group }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(group["name"].toString(), modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if ((latest?.second ?: 0L) > 0L) Text(
                            android.text.format.DateFormat.format("h:mm a", java.util.Date(latest!!.second)).toString(),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(latest?.first?.takeIf { it.isNotBlank() } ?: group["description"].toString(),
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text((group["memberIds"] as? List<*>)?.size.toString() + " members",
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val unreadCount = groupUnreadCounts[groupId] ?: 0
                        if (unreadCount > 0) Surface(color = RoyalBlue, shape = CircleShape) {
                            Text(if (unreadCount > 99) "99+" else unreadCount.toString(),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                color = Color.White, style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Text("Discover public groups", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search groups") }, singleLine = true)
        discover.forEach { group -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(group["name"].toString(), fontWeight = FontWeight.Bold); Text(group["description"].toString()) }; TextButton(onClick = { db.collection("groups").document(group["id"].toString()).update("memberIds", com.google.firebase.firestore.FieldValue.arrayUnion(uid), "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp()).addOnFailureListener { error = it.localizedMessage ?: "Could not join group" } }) { Text("Join") } } } }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BusinessPagesScreen(uid: String, modifier: Modifier = Modifier) {
    val db = remember { FirebaseFirestore.getInstance() }
    var businessName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Local Business") }
    var description by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var myPages by remember(uid) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var publicPages by remember(uid) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var loading by remember(uid) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun loadPages() {
        loading = true
        db.collection("businessPages").whereEqualTo("ownerUid", uid).get()
            .addOnSuccessListener { snapshot ->
                myPages = snapshot.documents.map { doc ->
                    mapOf("id" to doc.id, "businessName" to (doc.getString("businessName") ?: ""),
                        "category" to (doc.getString("category") ?: ""), "description" to (doc.getString("description") ?: ""),
                        "phone" to (doc.getString("phone") ?: ""), "email" to (doc.getString("email") ?: ""),
                        "website" to (doc.getString("website") ?: ""), "address" to (doc.getString("address") ?: ""),
                        "status" to (doc.getString("status") ?: "draft"))
                }
                db.collection("businessPages").whereEqualTo("status", "published").get()
                    .addOnSuccessListener { published ->
                        publicPages = published.documents.filter { it.getString("ownerUid") != uid }.map { doc ->
                            mapOf("id" to doc.id, "businessName" to (doc.getString("businessName") ?: ""),
                                "category" to (doc.getString("category") ?: ""), "description" to (doc.getString("description") ?: ""),
                                "phone" to (doc.getString("phone") ?: ""), "email" to (doc.getString("email") ?: ""),
                                "website" to (doc.getString("website") ?: ""), "address" to (doc.getString("address") ?: ""),
                                "status" to "published")
                        }
                        loading = false
                    }.addOnFailureListener { e -> loading = false; error = e.localizedMessage ?: "Public pages could not load." }
            }.addOnFailureListener { e -> loading = false; error = e.localizedMessage ?: "Your business pages could not load." }
    }
    LaunchedEffect(uid) { loadPages() }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Business Pages", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = RoyalBlue)
        Text("Create a public page for your shop, service or business. You control when it becomes visible.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Create a page", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = businessName, onValueChange = { businessName = it.take(80) }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Business name *") }, singleLine = true)
        var categoryExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = !categoryExpanded }) {
            OutlinedTextField(value = category, onValueChange = {}, readOnly = true, modifier = Modifier.menuAnchor().fillMaxWidth(),
                label = { Text("Category") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) })
            ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                listOf("Local Business", "Shopping & Retail", "Food & Drink", "Professional Service", "Education", "Health & Beauty", "Other").forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { category = option; categoryExpanded = false })
                }
            }
        }
        OutlinedTextField(value = description, onValueChange = { description = it.take(500) }, modifier = Modifier.fillMaxWidth(),
            label = { Text("About the business") }, minLines = 3)
        OutlinedTextField(value = phone, onValueChange = { phone = it.take(24) }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Phone") }, singleLine = true)
        OutlinedTextField(value = email, onValueChange = { email = it.take(120) }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Business email") }, singleLine = true)
        OutlinedTextField(value = website, onValueChange = { website = it.take(180) }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Website (https://...)") }, singleLine = true)
        OutlinedTextField(value = address, onValueChange = { address = it.take(200) }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Business address / service area") }, minLines = 2)
        Button(enabled = businessName.trim().length >= 2 && !saving, modifier = Modifier.fillMaxWidth(), onClick = {
            saving = true; error = ""; message = ""
            val ref = db.collection("businessPages").document()
            ref.set(mapOf("ownerUid" to uid, "businessName" to businessName.trim(), "category" to category,
                "description" to description.trim(), "phone" to phone.trim(), "email" to email.trim(),
                "website" to website.trim(), "address" to address.trim(), "status" to "draft",
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                .addOnSuccessListener {
                    businessName = ""; description = ""; phone = ""; email = ""; website = ""; address = ""
                    message = "Business page saved as draft. Review it and publish when ready."
                    saving = false; loadPages()
                }.addOnFailureListener { e -> error = e.localizedMessage ?: "Could not create business page."; saving = false }
        }) { Text(if (saving) "Saving…" else "Create Business Page") }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (message.isNotBlank()) Text(message, color = Color(0xFF16834A))
        Divider()
        Text("Your pages", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!loading && myPages.isEmpty()) Text("You haven't created a business page yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        myPages.forEach { page ->
            val pageId = page["id"].toString()
            val published = page["status"] == "published"
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(page["businessName"].toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(page["category"].toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (published) "Published" else "Draft", color = if (published) Color(0xFF16834A) else MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = {
                        error = ""; message = ""
                        db.collection("businessPages").document(pageId).update(
                            mapOf("status" to if (published) "draft" else "published",
                                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                            .addOnSuccessListener { message = if (published) "Page moved to drafts." else "Business page published."; loadPages() }
                            .addOnFailureListener { error = it.localizedMessage ?: "Could not update page status." }
                    }) { Text(if (published) "Unpublish" else "Publish page") }
                }
            }
        }
        Divider()
        Text("Discover businesses", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Search business pages") }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
        val visible = publicPages.filter { (it["businessName"].toString() + " " + it["category"].toString() + " " + it["description"].toString()).contains(search, true) }
        if (visible.isEmpty()) Text("No published business pages found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        visible.forEach { page ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(page["businessName"].toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(page["category"].toString(), color = MaterialTheme.colorScheme.primary)
                    if (page["description"].toString().isNotBlank()) Text(page["description"].toString())
                    if (page["address"].toString().isNotBlank()) Text(page["address"].toString(), style = MaterialTheme.typography.bodySmall)
                    if (page["phone"].toString().isNotBlank()) Text("Phone: " + page["phone"].toString(), style = MaterialTheme.typography.bodySmall)
                    if (page["email"].toString().isNotBlank()) Text("Email: " + page["email"].toString(), style = MaterialTheme.typography.bodySmall)
                    if (page["website"].toString().isNotBlank()) Text(page["website"].toString(), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun GroupChatScreen(uid: String, group: Map<String, Any?>, modifier: Modifier, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }; val context = LocalContext.current; val groupId = group["id"].toString()
    var lastMarkedReadMessageId by remember(groupId) { mutableStateOf("") }
    var groupReadAt by remember(groupId) { mutableStateOf<Map<String, com.google.firebase.Timestamp>>(emptyMap()) }
    var messages by remember(groupId) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }; var draft by remember { mutableStateOf("") }; var replyTarget by remember { mutableStateOf<Map<String, Any?>?>(null) }; var error by remember { mutableStateOf("") }; var showMembers by remember { mutableStateOf(false) }; var selectedGroupPhotoUrl by remember { mutableStateOf<String?>(null) }; var selectedGroupVideoUrl by remember { mutableStateOf<String?>(null) }; var deleteMessageId by remember { mutableStateOf<String?>(null) }; var memberProfiles by remember(groupId) { mutableStateOf<Map<String, Map<String, String>>>(emptyMap()) }; var confirmDeleteGroup by remember { mutableStateOf(false) }; var announcement by remember(groupId) { mutableStateOf(group["announcement"]?.toString().orEmpty()) }; var showAnnouncementEditor by remember { mutableStateOf(false) }; var announcementDraft by remember(groupId) { mutableStateOf(group["announcement"]?.toString().orEmpty()) }; var uploadingMedia by remember { mutableStateOf(false) }; var recordingGroupVoice by remember { mutableStateOf(false) }; var uploadingGroupVoice by remember { mutableStateOf(false) }; var groupVoiceRecorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }; var groupVoiceFile by remember { mutableStateOf<java.io.File?>(null) }; var groupAudioPlayer by remember(groupId) { mutableStateOf<MediaPlayer?>(null) }; var playingGroupAudioId by remember(groupId) { mutableStateOf<String?>(null) }; var groupAudioDurationMs by remember(groupId) { mutableIntStateOf(0) }; var groupAudioPositionMs by remember(groupId) { mutableIntStateOf(0) }; var groupAudioPaused by remember(groupId) { mutableStateOf(false) }; var groupAudioSpeed by remember(groupId) { mutableFloatStateOf(1f) }; var showInviteDialog by remember { mutableStateOf(false) }; var inviteUsername by remember { mutableStateOf("") }; var inviting by remember { mutableStateOf(false) }
    val groupAttachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !uploadingMedia) {
            uploadingMedia = true; error = ""
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val ext = when { mime.startsWith("image/") -> "jpg"; mime.startsWith("video/") -> "mp4"; mime.startsWith("audio/") -> "m4a"; else -> "bin" }
            val path = "group_media/$groupId/$uid/" + System.currentTimeMillis() + ".$ext"
            val ref = FirebaseStorage.getInstance().reference.child(path)
            ref.putFile(uri).continueWithTask { task -> if (!task.isSuccessful) throw (task.exception ?: IllegalStateException("Upload failed")); ref.downloadUrl }
                .addOnSuccessListener { download ->
                    val label = when { mime.startsWith("image/") -> "📷 Photo"; mime.startsWith("video/") -> "🎬 Video"; mime.startsWith("audio/") -> "🎤 Audio"; else -> "📎 Attachment" }
                    db.collection("groups").document(groupId).collection("messages").add(mapOf("uid" to uid, "text" to label, "mediaUrl" to download.toString(), "mediaType" to mime, "storagePath" to path, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                        .addOnFailureListener { error = it.localizedMessage ?: "Group attachment message failed" }.addOnCompleteListener { uploadingMedia = false }
                }.addOnFailureListener { uploadingMedia = false; error = it.localizedMessage ?: "Group media upload failed" }
        }
    }
    fun startGroupVoiceRecording() {
        if (recordingGroupVoice || uploadingGroupVoice) return
        runCatching {
            val file = java.io.File(context.cacheDir, "group_voice_" + System.currentTimeMillis() + ".m4a")
            val recorder = android.media.MediaRecorder()
            recorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(96000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            groupVoiceFile = file
            groupVoiceRecorder = recorder
            recordingGroupVoice = true
            error = ""
        }.onFailure { error = it.localizedMessage ?: "Could not start group voice recording." }
    }
    fun finishGroupVoiceRecording(send: Boolean) {
        val recorder = groupVoiceRecorder
        val file = groupVoiceFile
        groupVoiceRecorder = null
        recordingGroupVoice = false
        runCatching { recorder?.stop() }.onFailure { error = "Recording was too short. Please record a little longer." }
        runCatching { recorder?.release() }
        if (!send || file == null || !file.exists() || file.length() == 0L) { file?.delete(); return }
        uploadingGroupVoice = true
        val storagePath = "group_media/$groupId/$uid/voice_" + System.currentTimeMillis() + ".m4a"
        val storageRef = FirebaseStorage.getInstance().reference.child(storagePath)
        val metadata = com.google.firebase.storage.StorageMetadata.Builder().setContentType("audio/mp4").build()
        storageRef.putFile(Uri.fromFile(file), metadata).continueWithTask { task ->
            if (!task.isSuccessful) throw (task.exception ?: IllegalStateException("Voice upload failed"))
            storageRef.downloadUrl
        }.addOnSuccessListener { download ->
            db.collection("groups").document(groupId).collection("messages").add(mapOf(
                "uid" to uid, "text" to "🎤 Voice message", "mediaUrl" to download.toString(),
                "mediaType" to "audio/mp4", "storagePath" to storagePath,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )).addOnFailureListener { error = it.localizedMessage ?: "Group voice message could not be sent." }
                .addOnCompleteListener { uploadingGroupVoice = false; file.delete(); groupVoiceFile = null }
        }.addOnFailureListener {
            uploadingGroupVoice = false
            file.delete()
            groupVoiceFile = null
            error = it.localizedMessage ?: "Group voice upload failed."
        }
    }
    val groupVoicePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startGroupVoiceRecording() else error = "Microphone permission is required for group voice messages."
    }
    LaunchedEffect(playingGroupAudioId, groupAudioPaused) {
        while (playingGroupAudioId != null && !groupAudioPaused) {
            val player = groupAudioPlayer
            if (player != null) {
                runCatching {
                    if (player.isPlaying) {
                        groupAudioPositionMs = player.currentPosition.coerceAtLeast(0)
                        groupAudioDurationMs = player.duration.coerceAtLeast(0)
                    }
                }
            }
            kotlinx.coroutines.delay(250)
        }
    }
    DisposableEffect(groupId) {
        onDispose {
            runCatching { groupVoiceRecorder?.stop() }
            runCatching { groupVoiceRecorder?.release() }
            groupVoiceRecorder = null
            groupVoiceFile?.delete()
            groupVoiceFile = null
            runCatching { groupAudioPlayer?.release() }
            groupAudioPlayer = null
            playingGroupAudioId = null
            groupAudioPaused = false
        }
    }
    DisposableEffect(groupId) {
        val receiptReg = db.collection("groups").document(groupId).collection("readReceipts")
            .addSnapshotListener { snapshot, ex ->
                if (ex == null) groupReadAt = snapshot?.documents?.mapNotNull { receipt ->
                    receipt.getTimestamp("lastReadAt")?.let { receipt.id to it }
                }?.toMap() ?: emptyMap()
            }
        onDispose { receiptReg.remove() }
    }
    DisposableEffect(groupId) {
        val reg = db.collection("groups").document(groupId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING).limitToLast(150)
            .addSnapshotListener { snap, ex ->
                if (ex != null) error = ex.localizedMessage ?: "Group messages load failed"
                else {
                    val docs = snap?.documents.orEmpty()
                    val latestId = docs.lastOrNull()?.id.orEmpty()
                    if (latestId.isNotBlank() && latestId != lastMarkedReadMessageId) {
                        lastMarkedReadMessageId = latestId
                        db.collection("groups").document(groupId)
                            .collection("readReceipts").document(uid).set(
                                mapOf("uid" to uid, "lastReadAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()),
                                com.google.firebase.firestore.SetOptions.merge()
                            )
                            .addOnFailureListener { error = it.localizedMessage ?: "Could not update group read status." }
                    }
                    messages = docs.map { d -> mapOf("id" to d.id, "uid" to d.getString("uid").orEmpty(), "text" to d.getString("text").orEmpty(), "mediaUrl" to d.getString("mediaUrl").orEmpty(), "mediaType" to d.getString("mediaType").orEmpty(), "pinned" to (d.getBoolean("pinned") ?: false), "pinnedBy" to d.getString("pinnedBy").orEmpty(), "reactions" to (d.get("reactions") as? Map<*, *> ?: emptyMap<Any, Any>()), "replyToText" to d.getString("replyToText").orEmpty(), "replyToUid" to d.getString("replyToUid").orEmpty(), "createdAt" to d.getTimestamp("createdAt")) }
                }
            }
        onDispose { reg.remove() }
    }
    var showMessageSearch by remember(groupId) { mutableStateOf(false) }
    var messageSearchQuery by remember(groupId) { mutableStateOf("") }
    var showPinnedOnly by remember(groupId) { mutableStateOf(false) }
    val pinnedMessageCount = messages.count { it["pinned"] == true }
    val visibleMessages = messages.filter { message ->
        (!showPinnedOnly || message["pinned"] == true) &&
            (messageSearchQuery.isBlank() || message["text"].toString().contains(messageSearchQuery.trim(), true) ||
                memberProfiles[message["uid"].toString()]?.values?.any { it.contains(messageSearchQuery.trim(), true) } == true)
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) { Text(group["name"].toString(), fontWeight = FontWeight.Bold); val memberCount = (group["memberIds"] as? List<*>)?.size ?: 0; Text("$memberCount ${if (memberCount == 1) "member" else "members"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            IconButton(onClick = { showMessageSearch = !showMessageSearch; if (!showMessageSearch) messageSearchQuery = "" }) {
                Icon(if (showMessageSearch) Icons.Default.Close else Icons.Default.Search, contentDescription = if (showMessageSearch) "Close message search" else "Search messages")
            }
            if (uid in (group["adminIds"] as? List<*> ?: emptyList<Any>())) {
                TextButton(onClick = { inviteUsername = ""; showInviteDialog = true }) { Text("Invite") }
                TextButton(onClick = { announcementDraft = announcement; showAnnouncementEditor = true }) { Text("Announcement") }
            }
            if (uid in (group["adminIds"] as? List<*> ?: emptyList<Any>())) TextButton(onClick = { showMembers = true }) { Text("Members") }
            if (group["ownerUid"] != uid) TextButton(onClick = {
                db.collection("groups").document(groupId)
                    .update("memberIds", com.google.firebase.firestore.FieldValue.arrayRemove(uid),
                        "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                    .addOnSuccessListener { onBack() }
                    .addOnFailureListener { error = it.localizedMessage ?: "Could not leave group" }
            }) { Text("Leave") }
            else TextButton(onClick = { confirmDeleteGroup = true }) { Text("Delete group", color = MaterialTheme.colorScheme.error) }
        }
        if (announcement.isNotBlank()) Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) { Text("📢 $announcement", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSecondaryContainer) }
        if (showMessageSearch) OutlinedTextField(
            value = messageSearchQuery, onValueChange = { messageSearchQuery = it.take(100) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            label = { Text("Search messages and senders") }, singleLine = true,
            trailingIcon = { if (messageSearchQuery.isNotBlank()) IconButton(onClick = { messageSearchQuery = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear search") } }
        )
        if (pinnedMessageCount > 0) TextButton(
            onClick = { showPinnedOnly = !showPinnedOnly },
            modifier = Modifier.padding(start = 8.dp)
        ) { Text(if (showPinnedOnly) "📌 Showing pinned ($pinnedMessageCount) · Show all" else "📌 Pinned messages ($pinnedMessageCount)") }
        if (showPinnedOnly && pinnedMessageCount == 0) Text("No pinned messages.")
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        LaunchedEffect(messages.size) { messages.map { it["uid"].toString() }.filter { it.isNotBlank() }.distinct().forEach { senderId -> if (memberProfiles[senderId] == null) db.collection("profileDirectory").document(senderId).get().addOnSuccessListener { profile -> memberProfiles = memberProfiles + (senderId to mapOf("name" to profile.getString("displayName").orEmpty(), "username" to profile.getString("username").orEmpty(), "photoUrl" to profile.getString("photoUrl").orEmpty())) } } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(visibleMessages, key = { it["id"].toString() }) { m -> Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m["uid"] == uid) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) { val senderPhoto = memberProfiles[m["uid"].toString()]?.get("photoUrl").orEmpty(); if (m["uid"] != uid) { if (senderPhoto.isNotBlank()) AsyncImage(model = senderPhoto, contentDescription = "Sender profile photo", modifier = Modifier.padding(end = 6.dp).size(30.dp).clip(CircleShape), contentScale = ContentScale.Crop) else Icon(Icons.Default.AccountCircle, contentDescription = "Sender profile", tint = RoyalBlue, modifier = Modifier.padding(end = 6.dp).size(30.dp)) }; Surface(color = if (m["uid"] == uid) RoyalBlue.copy(alpha = .12f) else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) { Column(Modifier.widthIn(max = 280.dp).padding(12.dp)) { val senderProfile = memberProfiles[m["uid"].toString()].orEmpty(); if (m["uid"] != uid) Text(senderProfile["name"].orEmpty().ifBlank { "PPA CONNECT user" } + senderProfile["username"].orEmpty().let { if (it.isNotBlank()) "  @$it" else "" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = RoyalBlue); val mediaUrl = m["mediaUrl"]?.toString().orEmpty(); val mediaType = m["mediaType"]?.toString().orEmpty(); if (mediaUrl.isNotBlank() && mediaType.startsWith("image/")) AsyncImage(model = mediaUrl, contentDescription = "Group photo", modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)).clickable { selectedGroupPhotoUrl = mediaUrl }, contentScale = ContentScale.Crop) else if (mediaUrl.isNotBlank() && mediaType.startsWith("audio/")) { val audioId = m["id"].toString(); Column { TextButton(onClick = { if (playingGroupAudioId == audioId && groupAudioPlayer != null) { runCatching { if (groupAudioPaused) { groupAudioPlayer?.start(); groupAudioPaused = false } else { groupAudioPositionMs = groupAudioPlayer?.currentPosition?.coerceAtLeast(0) ?: groupAudioPositionMs; groupAudioPlayer?.pause(); groupAudioPaused = true } } } else { runCatching { groupAudioPlayer?.release() }; groupAudioPlayer = null; playingGroupAudioId = null; groupAudioPaused = false; groupAudioPositionMs = 0; groupAudioDurationMs = 0; runCatching { groupAudioPlayer = MediaPlayer().apply { setDataSource(mediaUrl); setOnPreparedListener { player -> groupAudioDurationMs = player.duration.coerceAtLeast(0); player.playbackParams = player.playbackParams.setSpeed(groupAudioSpeed); player.start(); playingGroupAudioId = audioId; groupAudioPaused = false }; setOnCompletionListener { player -> player.release(); if (groupAudioPlayer === player) { groupAudioPlayer = null; playingGroupAudioId = null; groupAudioPaused = false; groupAudioPositionMs = 0 } }; setOnErrorListener { player, _, _ -> player.release(); if (groupAudioPlayer === player) { groupAudioPlayer = null; playingGroupAudioId = null; groupAudioPaused = false }; error = "Could not play this group voice message."; true }; prepareAsync() } }.onFailure { runCatching { groupAudioPlayer?.release() }; groupAudioPlayer = null; playingGroupAudioId = null; groupAudioPaused = false; error = it.localizedMessage ?: "Could not play this group voice message." } } }) { Icon(if (playingGroupAudioId == audioId && !groupAudioPaused) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(if (playingGroupAudioId == audioId && !groupAudioPaused) "Pause voice message" else if (playingGroupAudioId == audioId) "Resume voice message" else "Play voice message") }; if (playingGroupAudioId == audioId && groupAudioDurationMs > 0) { Slider(value = groupAudioPositionMs.coerceIn(0, groupAudioDurationMs).toFloat(), onValueChange = { target -> groupAudioPositionMs = target.toInt(); runCatching { groupAudioPlayer?.seekTo(target.toInt()) } }, valueRange = 0f..groupAudioDurationMs.toFloat()); Text("${groupAudioPositionMs / 1000}s / ${groupAudioDurationMs / 1000}s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); TextButton(onClick = { val nextSpeed = when (groupAudioSpeed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }; groupAudioSpeed = nextSpeed; runCatching { groupAudioPlayer?.playbackParams = groupAudioPlayer?.playbackParams?.setSpeed(nextSpeed) ?: return@runCatching }.onFailure { error = "Could not change playback speed." } }) { Text("${groupAudioSpeed}x speed") } } } } else if (mediaUrl.isNotBlank() && mediaType.startsWith("video/")) { Box(Modifier.fillMaxWidth().height(190.dp)) { AndroidView(factory = { viewContext -> VideoView(viewContext).apply { setVideoURI(Uri.parse(mediaUrl)); val controller = MediaController(viewContext); controller.setAnchorView(this); setMediaController(controller); setOnErrorListener { _, _, _ -> error = "Could not play this group video."; true } } }, modifier = Modifier.fillMaxSize()); IconButton(onClick = { selectedGroupVideoUrl = mediaUrl }, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)) { Icon(Icons.Default.Fullscreen, contentDescription = "Play video full screen", tint = Color.White) } } } else if (mediaUrl.isNotBlank()) TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mediaUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { error = "Cannot open this attachment." } }) { Text("📎 Open attachment") }; if (m["pinned"] == true) Text("📌 Pinned message", style = MaterialTheme.typography.labelSmall, color = RoyalBlue); if (m["replyToText"].toString().isNotBlank()) Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .75f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) { Text(if (m["replyToUid"] == uid) "You replied to" else "Reply", style = MaterialTheme.typography.labelSmall, color = RoyalBlue); Text(m["replyToText"].toString(), maxLines = 2, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }; Text(m["text"].toString()); (m["createdAt"] as? com.google.firebase.Timestamp)?.let { timestamp -> Text(java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(timestamp.toDate()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.End).padding(top = 3.dp)) }; if (m["uid"] == uid) { val sentAt = m["createdAt"] as? com.google.firebase.Timestamp; val seenByCount = if (sentAt == null) 0 else (group["memberIds"] as? List<*>)?.filter { it != uid }?.count { memberId -> val readAt = groupReadAt[memberId.toString()]; readAt != null && readAt.seconds >= sentAt.seconds } ?: 0; if (seenByCount > 0) Text("Seen by $seenByCount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.End)) }; if (m["text"].toString().isNotBlank()) TextButton(onClick = { val copiedText = m["text"].toString(); val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clipboard.setPrimaryClip(android.content.ClipData.newPlainText("PPA CONNECT group message", copiedText)); android.widget.Toast.makeText(context, "Message copied", android.widget.Toast.LENGTH_SHORT).show() }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) { Text("Copy", style = MaterialTheme.typography.labelSmall) }; TextButton(onClick = { replyTarget = m; error = "" }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) { Text("Reply", style = MaterialTheme.typography.labelSmall) }; if (m["uid"] == uid && m["mediaUrl"].toString().isBlank()) TextButton(onClick = { deleteMessageId = m["id"].toString() }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) { Icon(Icons.Outlined.Delete, contentDescription = "Delete message", modifier = Modifier.size(14.dp)); Text("Delete", style = MaterialTheme.typography.labelSmall) }; run { val reactions = m["reactions"] as? Map<*, *> ?: emptyMap<Any, Any>(); val myReaction = reactions[uid]?.toString().orEmpty(); val choices = listOf("👍", "❤️", "😂", "😮", "😢", "🔥"); Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) { choices.forEach { emoji -> val count = reactions.values.count { it == emoji }; TextButton(onClick = { val messageRef = db.collection("groups").document(groupId).collection("messages").document(m["id"].toString()); val updateValue: Any = if (myReaction == emoji) com.google.firebase.firestore.FieldValue.delete() else emoji; messageRef.update("reactions.$uid", updateValue).addOnFailureListener { error = it.localizedMessage ?: "Reaction update failed" } }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) { Text(if (count > 0) "$emoji $count" else emoji, style = MaterialTheme.typography.labelSmall, color = if (myReaction == emoji) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant) } } } }; if (uid in (group["adminIds"] as? List<*> ?: emptyList<Any>())) { TextButton(onClick = { db.collection("groups").document(groupId).collection("messages").document(m["id"].toString()).update("pinned", m["pinned"] != true, "pinnedBy", uid, "pinnedAt", com.google.firebase.firestore.FieldValue.serverTimestamp()).addOnFailureListener { error = it.localizedMessage ?: "Pin update failed" } }) { Text(if (m["pinned"] == true) "Unpin" else "Pin message") } } } } } } }
        if (visibleMessages.isEmpty() && (messageSearchQuery.isNotBlank() || showPinnedOnly)) Text(
            if (showPinnedOnly && messageSearchQuery.isBlank()) "No pinned messages found." else "No matching messages found.",
            modifier = Modifier.fillMaxWidth().padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (replyTarget != null) Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Replying to ${if (replyTarget?.get("uid") == uid) "yourself" else "message"}", color = RoyalBlue, style = MaterialTheme.typography.labelMedium); Text(replyTarget?.get("text").toString(), maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; TextButton(onClick = { replyTarget = null }) { Text("Cancel") } }
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = !uploadingMedia && !recordingGroupVoice && !uploadingGroupVoice, onClick = { groupAttachmentPicker.launch("*/*") }) { Icon(Icons.Default.AttachFile, contentDescription = "Attach group media") }
            OutlinedTextField(draft, { draft = it.take(4000) }, Modifier.weight(1f), placeholder = { Text(if (recordingGroupVoice) "Recording voice message…" else "Message group…") }, enabled = !recordingGroupVoice && !uploadingGroupVoice)
            IconButton(enabled = !uploadingGroupVoice && !uploadingMedia, onClick = {
                if (recordingGroupVoice) finishGroupVoiceRecording(true)
                else groupVoicePermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            }) {
                Icon(if (recordingGroupVoice) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = if (recordingGroupVoice) "Stop and send voice message" else "Record group voice message",
                    tint = if (recordingGroupVoice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            IconButton(enabled = draft.isNotBlank() && !recordingGroupVoice && !uploadingGroupVoice, onClick = { val message = draft.trim(); draft = ""; val reply = replyTarget; replyTarget = null; db.collection("groups").document(groupId).collection("messages").add(mapOf("uid" to uid, "text" to message, "replyToText" to reply?.get("text")?.toString().orEmpty(), "replyToUid" to reply?.get("uid")?.toString().orEmpty(), "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())).addOnFailureListener { error = it.localizedMessage ?: "Message send failed" } }) { Icon(Icons.Default.Send, contentDescription = "Send") }
        }
        if (recordingGroupVoice || uploadingGroupVoice) {
            Text(if (recordingGroupVoice) "Recording… tap stop to send" else "Uploading voice message…",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        }
    }
    selectedGroupVideoUrl?.let { videoUrl ->
        Dialog(
            onDismissRequest = { selectedGroupVideoUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = Color.Black) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AndroidView(
                        factory = { viewContext ->
                            VideoView(viewContext).apply {
                                setVideoURI(Uri.parse(videoUrl))
                                val controller = MediaController(viewContext)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setOnPreparedListener { player -> player.start() }
                                setOnErrorListener { _, _, _ -> error = "Could not play this group video."; true }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    )
                    IconButton(
                        onClick = { selectedGroupVideoUrl = null },
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close video", tint = Color.White,
                            modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }
    selectedGroupPhotoUrl?.let { photoUrl ->
        Dialog(
            onDismissRequest = { selectedGroupPhotoUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = Color.Black) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = "Full-screen group photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    IconButton(
                        onClick = { selectedGroupPhotoUrl = null },
                        modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close photo", tint = Color.White,
                            modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }
    if (deleteMessageId != null) {
        AlertDialog(
            onDismissRequest = { deleteMessageId = null },
            title = { Text("Delete message?") },
            text = { Text("This text message will be removed from the group chat for everyone.") },
            confirmButton = {
                TextButton(onClick = {
                    val messageId = deleteMessageId
                    deleteMessageId = null
                    if (!messageId.isNullOrBlank()) {
                        db.collection("groups").document(groupId).collection("messages").document(messageId)
                            .delete()
                            .addOnFailureListener { error = it.localizedMessage ?: "Could not delete message." }
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteMessageId = null }) { Text("Cancel") } }
        )
    }
    if (showInviteDialog) {
        AlertDialog(onDismissRequest = { if (!inviting) showInviteDialog = false },
            title = { Text("Invite to group") },
            text = { OutlinedTextField(inviteUsername, { inviteUsername = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' }.take(20) },
                label = { Text("Member username") }, singleLine = true) },
            confirmButton = { TextButton(enabled = !inviting && inviteUsername.length >= 4, onClick = {
                inviting = true
                val normalized = inviteUsername.trim().removePrefix("@").lowercase(java.util.Locale.ROOT)
                db.collection("profileDirectory").whereEqualTo("username", normalized).limit(1).get()
                    .addOnSuccessListener { result ->
                        val target = result.documents.firstOrNull()
                        if (target == null) {
                            error = "Username not found."
                            inviting = false
                        } else {
                            val targetUid = target.id
                            val members = group["memberIds"] as? List<*> ?: emptyList<Any>()
                            if (targetUid == uid || targetUid in members) {
                                error = "This user is already a group member."
                                inviting = false
                            } else {
                                val inviteId = groupId + "_" + targetUid
                                db.collection("groupInvitations").document(inviteId).set(mapOf(
                                    "groupId" to groupId, "groupName" to group["name"].toString(),
                                    "inviterUid" to uid, "invitedUid" to targetUid,
                                    "status" to "pending",
                                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                )).addOnSuccessListener {
                                    inviting = false
                                    showInviteDialog = false
                                }.addOnFailureListener {
                                    error = it.localizedMessage ?: "Invitation failed"
                                    inviting = false
                                }
                            }
                        }
                    }.addOnFailureListener {
                        error = it.localizedMessage ?: "Could not find username"
                        inviting = false
                    }
            }) { Text(if (inviting) "Sending…" else "Send invite") } },
            dismissButton = { TextButton(enabled = !inviting, onClick = { showInviteDialog = false }) { Text("Cancel") } })
    }
    if (showAnnouncementEditor) {
        AlertDialog(onDismissRequest = { showAnnouncementEditor = false }, title = { Text("Group announcement") },
            text = { OutlinedTextField(announcementDraft, { announcementDraft = it.take(500) }, label = { Text("Announcement (max 500 characters)") }, minLines = 2, maxLines = 5) },
            confirmButton = { TextButton(onClick = {
                val value = announcementDraft.trim()
                db.collection("groups").document(groupId).update("announcement", value,
                    "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                    .addOnSuccessListener { announcement = value; showAnnouncementEditor = false }
                    .addOnFailureListener { error = it.localizedMessage ?: "Announcement update failed"; showAnnouncementEditor = false }
            }) { Text("Publish") } },
            dismissButton = { TextButton(onClick = { showAnnouncementEditor = false }) { Text("Cancel") } })
    }
    if (confirmDeleteGroup) {
        AlertDialog(onDismissRequest = { confirmDeleteGroup = false },
            title = { Text("Delete community?") },
            text = { Text("This removes the group from discovery and members' group lists. This action cannot be undone.") },
            confirmButton = { TextButton(onClick = {
                db.collection("groups").document(groupId).delete()
                    .addOnSuccessListener { confirmDeleteGroup = false; onBack() }
                    .addOnFailureListener { error = it.localizedMessage ?: "Could not delete group"; confirmDeleteGroup = false }
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDeleteGroup = false }) { Text("Cancel") } })
    }
    if (showMembers) {
        val members = group["memberIds"] as? List<*> ?: emptyList<Any>()
        val admins = group["adminIds"] as? List<*> ?: emptyList<Any>()
        LaunchedEffect(showMembers, groupId, members.size) {
            members.forEach { memberValue ->
                val memberId = memberValue.toString()
                db.collection("profileDirectory").document(memberId).get()
                    .addOnSuccessListener { profile ->
                        val details = mapOf("name" to profile.getString("displayName").orEmpty(), "username" to profile.getString("username").orEmpty(), "photoUrl" to profile.getString("photoUrl").orEmpty())
                        memberProfiles = memberProfiles + (memberId to details)
                    }
            }
        }
        AlertDialog(onDismissRequest = { showMembers = false }, title = { Text("Group members") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                members.forEach { memberValue ->
                    val memberId = memberValue.toString()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val profile = memberProfiles[memberId].orEmpty()
                        val displayName = profile["name"].orEmpty().ifBlank { if (memberId == uid) "You" else "PPA CONNECT user" }
                        Surface(Modifier.size(40.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                            if (profile["photoUrl"].orEmpty().isNotBlank()) AsyncImage(model = profile["photoUrl"], contentDescription = displayName, modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                            else Icon(Icons.Default.AccountCircle, contentDescription = null, tint = RoyalBlue, modifier = Modifier.padding(4.dp))
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(if (memberId == uid) "You" else displayName, fontWeight = FontWeight.SemiBold)
                            Text(profile["username"].orEmpty().let { if (it.isNotBlank()) "@$it" else if (memberId in admins) "Admin" else "Member" }, style = MaterialTheme.typography.labelSmall)
                            if (memberId in admins && profile["username"].orEmpty().isNotBlank()) Text("Admin", style = MaterialTheme.typography.labelSmall, color = RoyalBlue)
                        }
                        if (group["ownerUid"] == uid && memberId != uid) {
                            TextButton(onClick = {
                                val field = if (memberId in admins) com.google.firebase.firestore.FieldValue.arrayRemove(memberId) else com.google.firebase.firestore.FieldValue.arrayUnion(memberId)
                                db.collection("groups").document(groupId).update("adminIds", field,
                                    "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                    .addOnFailureListener { error = it.localizedMessage ?: "Role update failed" }
                            }) { Text(if (memberId in admins) "Remove admin" else "Make admin") }
                        }
                        if (memberId != uid && memberId != group["ownerUid"] && (group["ownerUid"] == uid || (uid in admins && memberId !in admins))) {
                            TextButton(onClick = {
                                db.collection("groups").document(groupId).update(
                                    "memberIds", com.google.firebase.firestore.FieldValue.arrayRemove(memberId),
                                    "adminIds", com.google.firebase.firestore.FieldValue.arrayRemove(memberId),
                                    "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                    .addOnFailureListener { error = it.localizedMessage ?: "Remove member failed" }
                            }) { Text("Remove") }
                        }
                    }
                }
            } }, confirmButton = { TextButton(onClick = { showMembers = false }) { Text("Done") } })
    }
}

@Composable
fun PollsScreen(uid: String, modifier: Modifier = Modifier) {
    val db = remember { FirebaseFirestore.getInstance() }
    var polls by remember(uid) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var question by remember { mutableStateOf("") }
    var optionsText by remember { mutableStateOf("") }
    var expiryHours by remember { mutableIntStateOf(24) }
    var expiryExpanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(uid) {
        val reg = db.collection("polls").orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
            .addSnapshotListener { snap, ex ->
                if (ex != null) error = ex.localizedMessage ?: "Polls load failed"
                else polls = snap?.documents.orEmpty().map { d ->
                    mapOf(
                        "id" to d.id,
                        "question" to d.getString("question").orEmpty(),
                        "options" to (d.get("options") as? List<String> ?: emptyList()),
                        "expiresAt" to d.getTimestamp("expiresAt")?.toDate(),
                        "creatorUid" to d.getString("creatorUid").orEmpty(),
                        "status" to d.getString("status").orEmpty()
                    )
                }
            }
        onDispose { reg.remove() }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Community Polls", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = RoyalBlue)
        OutlinedTextField(question, { question = it.take(180) }, Modifier.fillMaxWidth(), label = { Text("Ask a question") })
        OutlinedTextField(optionsText, { optionsText = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Options (one per line, 2–6)") }, minLines = 3)
        Text("Poll duration", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { expiryExpanded = true }, enabled = !busy) {
                Text(when (expiryHours) { 1 -> "1 hour"; 24 -> "24 hours"; 72 -> "3 days"; else -> "7 days" })
            }
            DropdownMenu(expanded = expiryExpanded, onDismissRequest = { expiryExpanded = false }) {
                listOf(1 to "1 hour", 24 to "24 hours", 72 to "3 days", 168 to "7 days").forEach { (hours, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { expiryHours = hours; expiryExpanded = false })
                }
            }
        }
        Button(enabled = !busy && question.trim().isNotEmpty(), onClick = {
            val options = optionsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (options.size !in 2..6) { error = "Enter 2 to 6 unique options."; return@Button }
            busy = true
            error = ""
            val expiryDate = Date(System.currentTimeMillis() + expiryHours.toLong() * 60L * 60L * 1000L)
            db.collection("polls").add(mapOf(
                "question" to question.trim(),
                "options" to options,
                "creatorUid" to uid,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "expiresAt" to com.google.firebase.Timestamp(expiryDate),
                "status" to "open"
            )).addOnSuccessListener {
                question = ""
                optionsText = ""
                busy = false
            }.addOnFailureListener {
                error = it.localizedMessage ?: "Poll create failed"
                busy = false
            }
        }) { Text(if (busy) "Publishing…" else "Create Poll") }

        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        polls.forEach { poll ->
            var selected by remember(poll["id"]) { mutableIntStateOf(-1) }
            var counts by remember(poll["id"]) { mutableStateOf<List<Int>>(emptyList()) }
            val options = poll["options"] as? List<String> ?: emptyList()
            val expiryDate = poll["expiresAt"] as? Date
            val isExpired = expiryDate?.after(Date()) == false
            val isClosed = poll["status"] == "closed" || isExpired

            DisposableEffect(poll["id"]) {
                val reg = db.collection("polls").document(poll["id"].toString()).collection("votes")
                    .addSnapshotListener { snap, _ ->
                        val tally = MutableList(options.size) { 0 }
                        snap?.documents?.forEach { doc ->
                            val idx = (doc.getLong("optionIndex") ?: -1L).toInt()
                            if (idx in tally.indices) tally[idx]++
                            if (doc.id == uid) selected = idx
                        }
                        counts = tally
                    }
                onDispose { reg.remove() }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(poll["question"].toString(), fontWeight = FontWeight.Bold)
                    options.forEachIndexed { index, option ->
                        val total = counts.sum()
                        val percent = if (total == 0) 0 else counts.getOrElse(index) { 0 } * 100 / total
                        OutlinedButton(
                            enabled = !isClosed,
                            onClick = {
                                db.collection("polls").document(poll["id"].toString()).collection("votes").document(uid)
                                    .set(mapOf("uid" to uid, "optionIndex" to index, "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                                    .addOnFailureListener { error = it.localizedMessage ?: "Vote failed" }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text((if (selected == index) "✓ " else "") + option + " · " + percent + "% (" + counts.getOrElse(index) { 0 } + ")")
                        }
                    }
                    val expiryLabel = expiryDate?.let {
                        "Ends " + java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault()).format(it)
                    } ?: "Expiry unavailable"
                    Text(counts.sum().toString() + " votes · " + if (isClosed) "Closed" else expiryLabel,
                        style = MaterialTheme.typography.labelSmall)
                    if (poll["creatorUid"] == uid && !isClosed) {
                        TextButton(onClick = {
                            db.collection("polls").document(poll["id"].toString()).update("status", "closed")
                                .addOnFailureListener { error = it.localizedMessage ?: "Could not close poll" }
                        }) { Text("Close poll") }
                    }
                }
            }
        }
        if (polls.isEmpty()) Text("No polls yet. Create the first community poll.")
    }
}
@Composable
fun NotificationsScreen(uid: String, modifier: Modifier = Modifier, onOpenFriends: () -> Unit = {}) {
    val db = remember { FirebaseFirestore.getInstance() }
    var notifications by remember(uid) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var loading by remember(uid) { mutableStateOf(true) }
    var error by remember(uid) { mutableStateOf("") }
    fun markNotificationRead(item: Map<String, Any?>) {
        val isChat = item["type"] == "chat_message" || item["type"] == "group_message" || item["type"] == "group_invitation"
        val collection = if (isChat) db.collection("users").document(uid).collection("notifications")
            else db.collection("friendRequests")
        collection.document(item["id"].toString()).update(
            if (isChat) mapOf("read" to true, "readAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
            else mapOf("readAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
        ).addOnFailureListener { error = it.localizedMessage ?: "Could not mark notification read" }
    }

    DisposableEffect(uid) {
        var incoming = emptyList<Map<String, Any?>>()
        var outgoing = emptyList<Map<String, Any?>>()
        var chatItems = emptyList<Map<String, Any?>>()
        fun publish() {
            notifications = (incoming + outgoing + chatItems).sortedByDescending {
                (it["createdAt"] as? Date)?.time ?: 0L
            }
            loading = false
        }
        val incomingRegistration = db.collection("friendRequests").whereEqualTo("toUid", uid)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    error = exception.localizedMessage ?: "Notifications load nahi ho payi."
                    loading = false
                } else if (snapshot != null) {
                    incoming = snapshot.documents.filter {
                        it.getString("status") == "pending"
                    }.map { doc ->
                        mapOf(
                            "id" to doc.id,
                            "fromName" to doc.getString("fromName").orEmpty().ifBlank { "PPA Talk user" },
                            "toName" to doc.getString("toName").orEmpty(),
                            "status" to doc.getString("status").orEmpty(),
                            "direction" to "incoming",
                            "read" to (doc.getTimestamp("readAt") != null),
                            "createdAt" to doc.getTimestamp("createdAt")?.toDate()
                        )
                    }
                    publish()
                }
            }
        val chatRegistration = db.collection("users").document(uid).collection("notifications")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(50)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    error = exception.localizedMessage ?: "Chat notifications load nahi ho payi."
                    loading = false
                } else if (snapshot != null) {
                    chatItems = snapshot.documents.map { doc ->
                        mapOf(
                            "id" to doc.id,
                            "type" to doc.getString("type").orEmpty(),
                            "title" to doc.getString("title").orEmpty(),
                            "body" to doc.getString("body").orEmpty(),
                            "senderUid" to doc.getString("senderUid").orEmpty(),
                            "chatId" to doc.getString("chatId").orEmpty(),
                            "groupId" to doc.getString("groupId").orEmpty(),
                            "read" to (doc.getBoolean("read") ?: false),
                            "createdAt" to doc.getTimestamp("createdAt")?.toDate()
                        )
                    }
                    publish()
                }
            }
        val outgoingRegistration = db.collection("friendRequests").whereEqualTo("fromUid", uid)
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    error = exception.localizedMessage ?: "Sent notifications load nahi ho payi."
                    loading = false
                } else if (snapshot != null) {
                    outgoing = snapshot.documents.filter {
                        it.getString("status") in listOf("pending", "accepted", "rejected")
                    }.map { doc ->
                        mapOf(
                            "id" to doc.id,
                            "toName" to doc.getString("toName").orEmpty().ifBlank { "PPA Talk user" },
                            "status" to doc.getString("status").orEmpty(),
                            "direction" to "outgoing",
                            "read" to (doc.getTimestamp("readAt") != null),
                            "createdAt" to doc.getTimestamp("createdAt")?.toDate()
                        )
                    }
                    publish()
                }
            }
        onDispose {
            incomingRegistration.remove()
            chatRegistration.remove()
            outgoingRegistration.remove()
        }
    }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Notifications", style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, color = RoyalBlue)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Friend requests and account activity", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (notifications.any { it["read"] != true }) TextButton(onClick = {
                notifications.filter { it["read"] != true }.forEach { item ->
                    markNotificationRead(item)
                }
            }) { Text("Mark all read") }
        }
        if (loading) CircularProgressIndicator()
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (!loading && notifications.isEmpty() && error.isBlank()) {
            Text("Abhi koi notification nahi hai.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        notifications.forEach { item ->
            val isChatMessage = item["type"] == "chat_message" || item["type"] == "group_message" || item["type"] == "group_invitation"
            val incoming = item["direction"] == "incoming"
            val otherName = if (incoming) item["fromName"] as? String ?: "PPA Talk user"
                else item["toName"] as? String ?: "PPA Talk user"
            val status = item["status"] as? String ?: ""
            val label = if (isChatMessage) {
                (item["title"] as? String).orEmpty().ifBlank { "New message" } +
                    ": " + (item["body"] as? String).orEmpty()
            } else when {
                incoming && status == "pending" -> "$otherName sent you a friend request"
                incoming && status == "accepted" -> "You accepted $otherName's friend request"
                incoming -> "You declined $otherName's friend request"
                status == "pending" -> "Friend request sent to $otherName"
                status == "accepted" -> "$otherName accepted your friend request"
                else -> "$otherName declined your friend request"
            }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (item["read"] == true) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Notifications, contentDescription = null, tint = RoyalBlue,
                        modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, fontWeight = FontWeight.SemiBold)
                        (item["createdAt"] as? Date)?.let {
                            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (item["read"] != true) Text("NEW", color = RoyalBlue, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    if (incoming && status == "pending") {
                        TextButton(onClick = {
                            db.collection("friendRequests").document(item["id"].toString()).update("readAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                .addOnFailureListener { error = it.localizedMessage ?: "Could not mark as read" }
                            onOpenFriends()
                        }) { Text("View") }
                    } else if (item["read"] != true) TextButton(onClick = {
                        markNotificationRead(item)
                    }) { Text("Mark read") }
                }
            }
        }
    }
}

@Composable
private fun PpaAddTextEditor(
    initialText: String,
    friends: List<PPAUser>,
    onClose: () -> Unit,
    onSave: (String) -> Unit,
    onStyleSelected: (Int) -> Unit
) {
    var value by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(initialText)) }
    var mode by remember { mutableStateOf("English") }
    var showStyles by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val before = value.text.take(value.selection.start.coerceIn(0, value.text.length))
    val match = Regex("@([A-Za-z0-9_.]*)$").find(before)
    val suggestions = if (match == null) emptyList() else friends.filter { it.name.contains(match.groupValues[1], true) }.take(8)
    fun mention(friend: PPAUser) {
        val m = match ?: return
        val start = value.selection.start - m.value.length
        val insert = "@" + friend.name.replace(" ", "") + " "
        val text = value.text.replaceRange(start, value.selection.start, insert)
        value = androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(start + insert.length))
    }
    androidx.activity.compose.BackHandler { onClose() }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
                    Text("Add text", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { focus.clearFocus(); onSave(value.text) }) { Text("Done", color = RoyalBlue) }
                }
                HorizontalDivider()
                Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
                    OutlinedTextField(
                        value = value, onValueChange = { value = it },
                        modifier = Modifier.fillMaxSize(),
                        placeholder = { Text("What's on your mind?") },
                        textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent, focusedBorderColor = Color.Transparent)
                    )
                }
                if (suggestions.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
                        suggestions.forEach { friend ->
                            Text("@" + friend.name, Modifier.fillMaxWidth().clickable { mention(friend) }.padding(12.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == "English", onClick = { mode = "English" }, label = { Text("English") })
                    FilterChip(selected = mode == "A to अ", onClick = { mode = "A to अ" }, label = { Text("A to अ") })
                    FilterChip(selected = mode == "हिन्दी", onClick = { mode = "हिन्दी" }, label = { Text("हिन्दी") })
                    FilterChip(selected = showStyles, onClick = { showStyles = !showStyles }, label = { Text("Style") })
                }
                if (showStyles) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..20).forEach { index ->
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(
                                Brush.linearGradient(listOf(Color(0xFF1877F2), Color(0xFFE100FF), Color(0xFFFFA07A)))
                            ).clickable { onStyleSelected(index); showStyles = false })
                        }
                    }
                }
                if (mode == "हिन्दी") {
                    val keys = "अ आ इ ई उ ऊ ए ऐ ओ औ क ख ग घ च छ ज झ ट ठ ड ढ त थ द ध न प फ ब भ म य र ल व श स ह ा ि ी ु ू े ै ो ौ ं ् ।".split(" ")
                    LazyVerticalGrid(columns = GridCells.Fixed(8), modifier = Modifier.heightIn(max = 180.dp)) {
                        items(keys.size) { keyIndex ->
                            val key = keys[keyIndex]
                            Text(key, Modifier.clickable {
                                val s = value.selection.start
                                val e = value.selection.end
                                val t = value.text.replaceRange(s, e, key)
                                value = androidx.compose.ui.text.input.TextFieldValue(t, androidx.compose.ui.text.TextRange(s + key.length))
                            }.padding(8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                if (mode == "A to अ") {
                    Text("Type a Roman Hindi word and press Space to convert.", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LaunchedEffect(value.text, value.selection) {
                        val pos = value.selection.start
                        if (pos > 0 && pos <= value.text.length && value.text[pos - 1] == ' ') {
                            val beforeSpace = value.text.substring(0, pos - 1)
                            val word = beforeSpace.takeLastWhile { it.isLetter() }
                            if (word.isNotBlank()) {
                                val converted = ppaRomanHindi(word)
                                val start = pos - 1 - word.length
                                val updated = value.text.replaceRange(start, pos - 1, converted)
                                value = androidx.compose.ui.text.input.TextFieldValue(updated, androidx.compose.ui.text.TextRange(start + converted.length + 1))
                            }
                        }
                    }
                }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

private fun ppaRomanHindi(input: String): String {
    val consonants = listOf("kh" to "ख","gh" to "घ","chh" to "छ","ch" to "च","jh" to "झ","th" to "थ","dh" to "ध","ph" to "फ","bh" to "भ","sh" to "श","k" to "क","g" to "ग","j" to "ज","t" to "त","d" to "द","n" to "न","p" to "प","f" to "फ","b" to "ब","m" to "म","y" to "य","r" to "र","l" to "ल","v" to "व","w" to "व","s" to "स","h" to "ह")
    val vowels = listOf("aa" to "ा","ee" to "ी","oo" to "ू","ai" to "ै","au" to "ौ","a" to "","i" to "ि","u" to "ु","e" to "े","o" to "ो")
    val word = input.lowercase()
    val out = StringBuilder()
    var i = 0
    var prev = false
    while (i < word.length) {
        val con = consonants.firstOrNull { word.startsWith(it.first, i) }
        if (con != null) {
            if (prev) out.append('्')
            out.append(con.second); i += con.first.length; prev = true
        } else {
            val v = vowels.firstOrNull { word.startsWith(it.first, i) }
            if (v != null) {
                out.append(if (prev) v.second else when (v.first) { "a" -> "अ"; "i" -> "इ"; "u" -> "उ"; "e" -> "ए"; "o" -> "ओ"; "aa" -> "आ"; "ee" -> "ई"; "oo" -> "ऊ"; "ai" -> "ऐ"; else -> "औ" })
                i += v.first.length; prev = false
            } else { out.append(word[i]); i++; prev = false }
        }
    }
    return out.toString()
}

@Composable
private fun PPAUserAvatar(
    uid: String,
    fallbackPhotoUrl: String = "",
    size: androidx.compose.ui.unit.Dp = 64.dp
) {
    var photoUrl by remember(uid, fallbackPhotoUrl) { mutableStateOf(fallbackPhotoUrl) }
    DisposableEffect(uid, fallbackPhotoUrl) {
        photoUrl = fallbackPhotoUrl
        val db = FirebaseFirestore.getInstance()
        // profileDirectory exposes only the display-derivative Storage path for every
        // signed-in user, including private profiles. publicProfiles is a friend fallback.
        val directoryRegistration = db.collection("profileDirectory").document(uid)
            .addSnapshotListener { snapshot, _ ->
                val directoryPhoto = snapshot?.getString("photoUrl").orEmpty()
                if (directoryPhoto.startsWith("profile_photos/") ||
                    directoryPhoto.startsWith("https://") || directoryPhoto.startsWith("http://")) {
                    photoUrl = directoryPhoto
                }
            }
        val profileRegistration = db.collection("publicProfiles").document(uid)
            .addSnapshotListener { snapshot, _ ->
                val profilePhoto = snapshot?.getString("photoUrl").orEmpty()
                if (profilePhoto.startsWith("profile_photos/") ||
                    profilePhoto.startsWith("https://") || profilePhoto.startsWith("http://")) {
                    photoUrl = profilePhoto
                }
            }
        onDispose {
            directoryRegistration.remove()
            profileRegistration.remove()
        }
    }
    val resolvedAvatarUrl = rememberProfileDisplayUrl(photoUrl)
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.AccountCircle,
            contentDescription = "User profile",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize().padding(2.dp)
        )
        if (resolvedAvatarUrl.startsWith("https://") || resolvedAvatarUrl.startsWith("http://")) {
            AsyncImage(
                model = resolvedAvatarUrl,
                contentDescription = "User profile photo",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        }
    }
}

data class PPAUser(val uid: String, val name: String, val photoUrl: String = "")

@Composable
fun FriendsScreen(
    uid: String, currentName: String, onMessage: (String, String) -> Unit,
    modifier: Modifier = Modifier, onOpenProfile: (String) -> Unit = {}, onBack: () -> Unit = {},
    screenTitle: String = "Messenger"
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var search by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<PPAUser>>(emptyList()) }
    var requests by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var friends by remember { mutableStateOf<List<PPAUser>>(emptyList()) }
    var sentRequests by remember { mutableStateOf<Set<String>>(emptySet()) }
    var onlineFriends by remember { mutableStateOf<Set<String>>(emptySet()) }
    var status by remember { mutableStateOf("") }

    DisposableEffect(uid) {
        val usersListener = db.collection("profileDirectory").addSnapshotListener { snap, error ->
            if (error != null) status = error.localizedMessage ?: "People directory load nahi hui. Firestore rules check karein."
            if (snap != null) users = snap.documents.mapNotNull { doc ->
                if (doc.id == uid) null else PPAUser(doc.id,
                    doc.getString("displayName")?.takeIf { it.isNotBlank() } ?: "PPA Talk user",
                    doc.getString("photoUrl") ?: "")
            }
        }
        val requestsListener = db.collection("friendRequests").whereEqualTo("toUid", uid).addSnapshotListener { snap, _ ->
                if (snap != null) requests = snap.documents.filter { it.getString("status") == "pending" }.map { doc ->
                    mapOf("id" to doc.id, "fromUid" to (doc.getString("fromUid") ?: ""),
                        "fromName" to (doc.getString("fromName") ?: "PPA Talk user"))
                }
            }
        val sentListener = db.collection("friendRequests").whereEqualTo("fromUid", uid).addSnapshotListener { snap, _ ->
                if (snap != null) sentRequests = snap.documents.filter { it.getString("status") == "pending" }.mapNotNull { it.getString("toUid") }.toSet()
            }
        val friendsListener = db.collection("friends").document(uid).collection("list")
            .addSnapshotListener { snap, error ->
                if (error != null) status = error.localizedMessage ?: "Friends list load nahi hui."
                if (snap != null) {
                    friends = snap.documents.map { doc ->
                        PPAUser(doc.id, doc.getString("displayName") ?: "PPA Talk user",
                            doc.getString("photoUrl") ?: "")
                    }
                    // Older friend-list entries may not contain photoUrl. Hydrate
                    // them from the public profile so existing friends also see photos.
                    snap.documents.filter { it.getString("photoUrl").isNullOrBlank() }.forEach { doc ->
                        db.collection("publicProfiles").document(doc.id).get().addOnSuccessListener { profile ->
                            val photo = profile.getString("photoUrl").orEmpty()
                            val name = profile.getString("displayName").orEmpty()
                            if (photo.isNotBlank() || name.isNotBlank()) {
                                friends = friends.map { friend ->
                                    if (friend.uid == doc.id) friend.copy(
                                        name = name.ifBlank { friend.name },
                                        photoUrl = photo.ifBlank { friend.photoUrl }
                                    ) else friend
                                }
                            }
                        }
                    }
                }
            }
        onDispose { usersListener.remove(); requestsListener.remove(); sentListener.remove(); friendsListener.remove() }
    }
    DisposableEffect(uid, friends.map { it.uid }.sorted().joinToString("|")) {
        val registrations = friends.map { friend ->
            db.collection("profilePresence").document(friend.uid).addSnapshotListener { snap, _ ->
                onlineFriends = if (snap?.getBoolean("isOnline") == true) {
                    onlineFriends + friend.uid
                } else {
                    onlineFriends - friend.uid
                }
            }
        }
        onDispose {
            registrations.forEach { it.remove() }
            onlineFriends = emptySet()
        }
    }

    var selectedFriendsTab by remember(uid) { mutableStateOf("Requests") }
    var showSearch by remember(uid) { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.Menu, contentDescription = "Menu") }
            Text("Friends", style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { showSearch = !showSearch; search = "" }) {
                Icon(Icons.Default.Search, contentDescription = "Search friends")
            }
        }
        if (showSearch) {
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = true, shape = CircleShape, label = { Text("Search people or friends") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = { IconButton(onClick = { search = ""; showSearch = false }) {
                    Icon(Icons.Default.Close, contentDescription = "Close search")
                } }
            )
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Online" to "🟢 ${onlineFriends.intersect(friends.map { it.uid }.toSet()).size} online",
                "Suggestions" to "Suggestions",
                "Friends" to "Your friends"
            ).forEach { (tab, label) ->
                Surface(
                    modifier = Modifier.clip(CircleShape).clickable { selectedFriendsTab = tab },
                    shape = CircleShape,
                    color = Color(0xFFE4E7EB)
                ) {
                    Text(label, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        color = Color(0xFF17191C), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        if (search.isNotBlank()) {
            val searchResults = users.filter { it.name.contains(search.trim(), true) }
                .distinctBy { it.uid }.take(100)
            Text("Search results (" + searchResults.size + ")", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            if (searchResults.isEmpty()) Text("No people found.", modifier = Modifier.padding(18.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(searchResults, key = { it.uid }) { person ->
                    val isFriend = friends.any { it.uid == person.uid }
                    val hasIncoming = requests.any { it["fromUid"] == person.uid }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clickable { onOpenProfile(person.uid) }) {
                            PPAUserAvatar(person.uid, person.photoUrl, 64.dp)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(person.name, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onOpenProfile(person.uid) })
                            Text(if (isFriend) "Friend" else "PPA Talk user",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        when {
                            isFriend -> Text("Friends", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            sentRequests.contains(person.uid) -> Text("Requested", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            hasIncoming -> TextButton(onClick = { selectedFriendsTab = "Requests" }) { Text("Respond") }
                            else -> Button(onClick = {
                                sendFriendRequestSafely(db, uid, person.uid, currentName, person.name) { _, detail -> status = detail }
                            }) { Text("Add Friend") }
                        }
                    }
                }
            }
        } else when (selectedFriendsTab) {
            "Requests" -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Friend requests", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    Text("${requests.size}", color = Color(0xFFD33B4A), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                    TextButton(onClick = { selectedFriendsTab = "Suggestions" }) { Text("See all") }
                }
                if (requests.isEmpty()) Text("No new friend requests.", modifier = Modifier.padding(18.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(requests, key = { it["id"].orEmpty() }) { request ->
                        val fromUid = request["fromUid"].orEmpty()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val requestPerson = users.firstOrNull { it.uid == fromUid }
                            Box(Modifier.size(72.dp).clickable { onOpenProfile(fromUid) }) {
                                PPAUserAvatar(fromUid, requestPerson?.photoUrl.orEmpty(), 72.dp)
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(request["fromName"] ?: "PPA Talk user", style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onOpenProfile(fromUid) })
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        acceptFriendRequestSafely(db, uid, fromUid, currentName,
                                            request["fromName"].orEmpty()) { success, detail -> status = detail }
                                    }, modifier = Modifier.weight(1f).height(48.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0866FF))) {
                                        Text("Confirm", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, fontSize = 14.sp)
                                    }
                                    Button(onClick = {
                                        db.collection("friendRequests").document(request["id"].orEmpty())
                                            .update("status", "rejected")
                                            .addOnSuccessListener { status = "Request deleted." }
                                            .addOnFailureListener { status = it.localizedMessage ?: "Could not delete request." }
                                    }, modifier = Modifier.weight(1f).height(48.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4E6EB))) {
                                        Text("Delete", color = Color(0xFF17191C), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, fontSize = 14.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "Friends", "Online" -> {
                val visibleFriends = friends.filter {
                    (selectedFriendsTab != "Online" || it.uid in onlineFriends) &&
                        (search.isBlank() || it.name.contains(search, true))
                }
                Text(if (selectedFriendsTab == "Online") "Friends online" else "Your friends (${visibleFriends.size})",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
                if (visibleFriends.isEmpty()) Text("No friends to show here yet.",
                    modifier = Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(visibleFriends, key = { it.uid }) { friend ->
                        Row(Modifier.fillMaxWidth().clickable { onOpenProfile(friend.uid) }
                            .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(68.dp)) {
                                PPAUserAvatar(friend.uid, friend.photoUrl, 62.dp)
                                if (friend.uid in onlineFriends) Surface(Modifier.size(15.dp).align(Alignment.BottomEnd),
                                    shape = CircleShape, color = Color(0xFF31C46C),
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)) {}
                            }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(friend.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(if (friend.uid in onlineFriends) "Active now" else "Your friend",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(onClick = { onMessage(friend.uid, friend.name) }) { Text("Message") }
                        }
                    }
                }
            }
            "Suggestions" -> {
                val matches = users.filter { person ->
                    person.name.contains(search, true) &&
                        friends.none { it.uid == person.uid } &&
                        requests.none { it["fromUid"] == person.uid }
                }.take(50)
                Text("People you may know", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
                if (matches.isEmpty()) Text("No suggestions found.", modifier = Modifier.padding(18.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(matches, key = { it.uid }) { person ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.clickable { onOpenProfile(person.uid) }) {
                                PPAUserAvatar(person.uid, person.photoUrl, 66.dp)
                            }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(person.name, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onOpenProfile(person.uid) })
                                Text("Suggested for you", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (sentRequests.contains(person.uid)) Text("Requested", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else Button(onClick = {
                                sendFriendRequestSafely(db, uid, person.uid, currentName, person.name) { _, detail -> status = detail }
                            }) { Text("Add Friend") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessengerScreen(uid: String, onOpenChat: (String, String) -> Unit, modifier: Modifier = Modifier) {
    val db = remember { FirebaseFirestore.getInstance() }
    var search by remember { mutableStateOf("") }
    var chats by remember(uid) { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var selectedTab by remember { mutableStateOf("Inbox") }
    var loading by remember(uid) { mutableStateOf(true) }
    DisposableEffect(uid) {
        val registration = db.collection("chats").whereArrayContains("participantIds", uid)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    chats = snapshot.documents.mapNotNull { doc ->
                        val participants = doc.get("participantIds") as? List<*> ?: return@mapNotNull null
                        val otherUid = participants.filterIsInstance<String>().firstOrNull { it != uid } ?: return@mapNotNull null
                        val lastMessage = doc.getString("lastMessage")?.takeIf { it.isNotBlank() }
                            ?: return@mapNotNull null
                        val lastMessageAt = doc.getTimestamp("lastMessageAt")?.toDate()?.time ?: 0L
                        mapOf(
                            "uid" to otherUid,
                            "lastMessage" to lastMessage,
                            "lastMessageAt" to lastMessageAt.toString(),
                            "lastReadAt" to (doc.getTimestamp("lastReadAt_$uid")?.toDate()?.time ?: 0L).toString(),
                            "lastSenderUid" to (doc.getString("lastSenderUid") ?: ""),
                            "unreadCount" to (doc.getLong("unreadCount_$uid") ?: 0L).toString()
                        )
                    }.sortedByDescending { it["lastMessageAt"]?.toLongOrNull() ?: 0L }
                    loading = false
                }
            }
        onDispose { registration.remove() }
    }
    var people by remember(uid) { mutableStateOf<List<PPAUser>>(emptyList()) }
    var onlinePeople by remember(uid) { mutableStateOf<Set<String>>(emptySet()) }
    DisposableEffect(uid, people.map { it.uid }.sorted().joinToString("|")) {
        val presenceRegistrations = people.map { person ->
            db.collection("profilePresence").document(person.uid).addSnapshotListener { snapshot, _ ->
                onlinePeople = if (snapshot?.getBoolean("isOnline") == true) {
                    onlinePeople + person.uid
                } else {
                    onlinePeople - person.uid
                }
            }
        }
        onDispose {
            presenceRegistrations.forEach { it.remove() }
            onlinePeople = emptySet()
        }
    }
    var friendsLoadError by remember(uid) { mutableStateOf("") }
    DisposableEffect(uid) {
        val registration = db.collection("friends").document(uid).collection("list")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    friendsLoadError = error.localizedMessage ?: "Friend list sync failed. Firestore rules check karein."
                } else if (snapshot != null) {
                    friendsLoadError = ""
                    val base = snapshot.documents.map { doc ->
                        PPAUser(doc.id, doc.getString("displayName") ?: "PPA Talk user", doc.getString("photoUrl") ?: "")
                    }
                    people = base
                    base.filter { it.photoUrl.isBlank() || it.name == "PPA Talk user" }.forEach { friend ->
                        db.collection("publicProfiles").document(friend.uid).get().addOnSuccessListener { profile ->
                            people = people.map { current ->
                                if (current.uid == friend.uid) current.copy(
                                    name = profile.getString("displayName")?.takeIf { it.isNotBlank() } ?: current.name,
                                    photoUrl = profile.getString("photoUrl")?.takeIf { it.isNotBlank() } ?: current.photoUrl
                                ) else current
                            }
                        }
                    }
                }
            }
        onDispose { registration.remove() }
    }
    // Messenger shows only people with at least one sent/received message.
    // Opening an empty chat does not add a friend to the inbox.
    val visible = chats.mapNotNull { chat ->
        people.firstOrNull { it.uid == chat["uid"] }?.let { person -> person.copy(name = person.name) }
    }.distinctBy { it.uid }.filter { it.name.contains(search, true) }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { }) { Icon(Icons.Default.ArrowBack, contentDescription = "Chats", tint = MaterialTheme.colorScheme.onSurface) }
            Text("Chats", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { }) { Icon(Icons.Default.Settings, contentDescription = "Chat settings") }
            IconButton(onClick = { }) { Icon(Icons.Default.Edit, contentDescription = "New message") }
        }
        OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true, shape = CircleShape, placeholder = { Text("Search") }, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
        if (friendsLoadError.isNotBlank()) Text(friendsLoadError, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
        if (people.isEmpty() && !loading && friendsLoadError.isBlank()) Text("Abhi koi accepted friend sync nahi hua. Friends tab mein friend list check karein.",
            modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Inbox", "Marketplace", "Communities").forEach { tab ->
                FilterChip(selected = selectedTab == tab, onClick = { selectedTab = tab }, label = { Text(tab) })
            }
        }
        if (selectedTab == "Inbox") {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp)) {
                if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (visible.isEmpty() && !loading) item { Text("Your conversations will appear here. Add friends to start chatting.", modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(visible, key = { it.uid }) { person ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenChat(person.uid, person.name) }.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(66.dp)) {
                            Box(Modifier.size(62.dp).align(Alignment.TopStart)) {
                                PPAUserAvatar(person.uid, person.photoUrl, 62.dp)
                            }
                            if (person.uid in onlinePeople) Surface(Modifier.size(14.dp).align(Alignment.BottomEnd),
                                shape = CircleShape, color = Color(0xFF31C46C), border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)) {}
                        }
                        val chat = chats.firstOrNull { it["uid"] == person.uid }
                        val unreadCount = chat?.get("unreadCount")?.toLongOrNull() ?: 0L
                        val unread = chat != null && (
                            unreadCount > 0L ||
                            (chat["lastSenderUid"] == person.uid &&
                                (chat["lastMessageAt"]?.toLongOrNull() ?: 0L) >
                                (chat["lastReadAt"]?.toLongOrNull() ?: 0L))
                        )
                        val preview = if (unread) "${maxOf(1L, unreadCount)} new messages"
                            else chat?.get("lastMessage") ?: "Tap to message"
                        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(person.name, style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (unread) FontWeight.ExtraBold else FontWeight.SemiBold)
                            Text(preview,
                                color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1)
                        }
                        if (unread) {
                            Icon(Icons.Default.Circle, contentDescription = "Unread message",
                                tint = RoyalBlue, modifier = Modifier.size(8.dp))
                        }
                    }
                }
            }
        } else if (selectedTab == "Communities") {
            GroupsScreen(uid, Modifier.weight(1f).fillMaxWidth())
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("$selectedTab coming soon", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
fun ChatScreen(currentUid: String, friendUid: String, friendName: String, modifier: Modifier = Modifier, onBack: () -> Unit, onOpenProfile: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current
    val chatListState = rememberLazyListState()
    val chatScope = rememberCoroutineScope()
    val activity = context as? Activity
    val chatId = remember(currentUid, friendUid) { listOf(currentUid, friendUid).sorted().joinToString("_") }
    var messages by remember(chatId) { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var draft by remember(chatId) { mutableStateOf("") }
    var sending by remember(chatId) { mutableStateOf(false) }
    var error by remember(chatId) { mutableStateOf("") }
    var callController by remember { mutableStateOf<PpaCallController?>(null) }
    var callStatus by remember { mutableStateOf("") }
    var callError by remember { mutableStateOf("") }
    var incomingCallId by remember { mutableStateOf<String?>(null) }
    var incomingCallType by remember { mutableStateOf("audio") }
    var friendPhotoUrl by remember(friendUid) { mutableStateOf("") }
    var friendTyping by remember(friendUid) { mutableStateOf(false) }
    var friendOnline by remember(friendUid) { mutableStateOf(false) }
    var autoDeleteSeconds by remember(chatId) { mutableStateOf(0L) }
    var showChatSettings by remember { mutableStateOf(false) }
    var showAddPeopleDialog by remember { mutableStateOf(false) }
    var addPeopleGroupName by remember(friendName) { mutableStateOf("$friendName group") }
    var addPeopleUsername by remember { mutableStateOf("") }
    var creatingAddedPeopleGroup by remember { mutableStateOf(false) }
    var showPinnedMessages by remember { mutableStateOf(false) }
    var showMessageSearch by remember { mutableStateOf(false) }
    var messageSearchQuery by remember(chatId) { mutableStateOf("") }
    var selectedMessageId by remember { mutableStateOf<String?>(null) }
    var deleteForEveryoneId by remember { mutableStateOf<String?>(null) }
    var forwardingText by remember { mutableStateOf<String?>(null) }
    var forwardFriends by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loadingForwardFriends by remember { mutableStateOf(false) }
    var editingMessageId by remember { mutableStateOf<String?>(null) }
    var editMessageText by remember { mutableStateOf("") }
    var reactionMessageId by remember { mutableStateOf<String?>(null) }
    var replyToId by remember { mutableStateOf<String?>(null) }
    var replyToText by remember { mutableStateOf("") }
    var chatSettingsSaving by remember { mutableStateOf(false) }
    var uploadingAttachment by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var uploadingVoice by remember { mutableStateOf(false) }
    var voiceRecorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
    var voiceFile by remember { mutableStateOf<java.io.File?>(null) }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingAudioId by remember { mutableStateOf<String?>(null) }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !uploadingAttachment) {
            uploadingAttachment = true
            error = ""
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val ext = if (mime.startsWith("image/")) "jpg" else if (mime.startsWith("video/")) "mp4" else "bin"
            val path = "chat_media/" + chatId + "/" + currentUid + "/" + System.currentTimeMillis() + "." + ext
            val ref = FirebaseStorage.getInstance().reference.child(path)
            ref.putFile(uri).continueWithTask { task ->
                if (!task.isSuccessful) throw (task.exception ?: IllegalStateException("Upload failed"))
                ref.downloadUrl
            }.addOnSuccessListener { download ->
                val label = if (mime.startsWith("image/")) "📷 Photo" else if (mime.startsWith("video/")) "🎬 Video" else "📎 Attachment"
                db.collection("chats").document(chatId).collection("messages").add(mapOf(
                    "uid" to currentUid, "text" to label, "mediaUrl" to download.toString(),
                    "mediaType" to mime, "storagePath" to path,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )).addOnFailureListener { error = it.localizedMessage ?: "Attachment message failed." }
                    .addOnCompleteListener { uploadingAttachment = false }
            }.addOnFailureListener { uploadingAttachment = false; error = it.localizedMessage ?: "Attachment upload failed." }
        }
    }

    fun beginVoiceRecording() {
        if (isRecordingVoice || uploadingVoice) return
        runCatching {
            val file = java.io.File(context.cacheDir, "voice_" + System.currentTimeMillis() + ".m4a")
            val recorder = android.media.MediaRecorder()
            recorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(96000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            voiceFile = file
            voiceRecorder = recorder
            isRecordingVoice = true
            error = ""
        }.onFailure { error = it.localizedMessage ?: "Could not start voice recording." }
    }
    fun finishVoiceRecording(send: Boolean) {
        val recorder = voiceRecorder
        val file = voiceFile
        voiceRecorder = null
        isRecordingVoice = false
        runCatching { recorder?.stop() }.onFailure { error = "Recording was too short. Please try again." }
        runCatching { recorder?.release() }
        if (!send || file == null || !file.exists() || file.length() == 0L) { file?.delete(); return }
        uploadingVoice = true
        val path = "chat_media/" + chatId + "/" + currentUid + "/voice_" + System.currentTimeMillis() + ".m4a"
        val storageRef = FirebaseStorage.getInstance().reference.child(path)
        val metadata = com.google.firebase.storage.StorageMetadata.Builder().setContentType("audio/mp4").build()
        storageRef.putFile(Uri.fromFile(file), metadata).continueWithTask { task ->
            if (!task.isSuccessful) throw (task.exception ?: IllegalStateException("Voice upload failed"))
            storageRef.downloadUrl
        }.addOnSuccessListener { download ->
            db.collection("chats").document(chatId).collection("messages").add(mapOf(
                "uid" to currentUid, "text" to "Voice message", "mediaUrl" to download.toString(),
                "mediaType" to "audio/mp4", "storagePath" to path,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )).addOnFailureListener { error = it.localizedMessage ?: "Voice message could not be sent." }
                .addOnCompleteListener { uploadingVoice = false; file.delete() }
        }.addOnFailureListener { uploadingVoice = false; file.delete(); error = it.localizedMessage ?: "Voice upload failed." }
    }
    val voicePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginVoiceRecording() else error = "Microphone permission is required to record a voice message."
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { voiceRecorder?.stop() }
            runCatching { voiceRecorder?.release() }
            voiceFile?.delete()
            runCatching { audioPlayer?.release() }
        }
    }
    DisposableEffect(friendUid) {
        val profileListener = db.collection("publicProfiles").document(friendUid)
            .addSnapshotListener { snapshot, _ ->
                friendPhotoUrl = snapshot?.getString("photoUrl").orEmpty()
            }
        onDispose { profileListener.remove() }
    }
    var pendingCallId by remember { mutableStateOf<String?>(null) }
    var requestedCallType by remember { mutableStateOf("audio") }

    // Keep the display awake on both caller and receiver while a call controller is active.
    // Restore the previous window setting as soon as the call ends or this screen is disposed.
    DisposableEffect(callController) {
        val window = activity?.window
        val keepScreenOnFlag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val wasAlreadyEnabled = (window?.attributes?.flags ?: 0) and keepScreenOnFlag != 0
        if (callController != null) window?.addFlags(keepScreenOnFlag)
        onDispose {
            if (!wasAlreadyEnabled) window?.clearFlags(keepScreenOnFlag)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val denied = permissions.filterValues { !it }.keys
        val incomingId = pendingCallId
        pendingCallId = null
        if (denied.isNotEmpty()) {
            val deniedNames = denied.mapNotNull { permission ->
                when (permission) {
                    android.Manifest.permission.RECORD_AUDIO -> "Microphone"
                    android.Manifest.permission.CAMERA -> "Camera"
                    else -> null
                }
            }.joinToString(" and ")
            callError = "$deniedNames permission denied. Allow it in Android Settings > Apps > PPA Talk > Permissions."
            if (incomingId != null) {
                db.collection("callSessions").document(incomingId).update(mapOf(
                    "status" to "rejected",
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                ))
            }
        } else {
            val controller = PpaCallController(
                context, currentUid, friendUid,
                onStatus = { callStatus = it },
                onError = { callError = it; callStatus = it },
                onRemoteCallEnded = {
                    callStatus = "Call ended"
                    callController?.let { active ->
                        active.release()
                        callController = null
                    }
                }
            )
            callController = controller
            if (incomingId != null) controller.acceptIncoming(incomingId)
            else controller.startOutgoing(requestedCallType)
        }
    }

    fun requestCall(type: String, incomingId: String? = null) {
        requestedCallType = type
        pendingCallId = incomingId
        callError = ""
        if (incomingId != null) {
            incomingCallId = null
            (context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(incomingId.hashCode())
        }
        val permissions = if (type == "video") {
            arrayOf(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.CAMERA)
        } else arrayOf(android.Manifest.permission.RECORD_AUDIO)
        permissionLauncher.launch(permissions)
    }

    // Presence is scoped to the active private-chat screen. Typing expires after idle.
    DisposableEffect(chatId, currentUid) {
        val chatRef = db.collection("chats").document(chatId)
        chatRef.update("online_$currentUid", true,
            "lastActiveAt_$currentUid", com.google.firebase.firestore.FieldValue.serverTimestamp())
            .addOnFailureListener { /* best effort */ }
        onDispose {
            chatRef.update("online_$currentUid", false, "typing_$currentUid", false,
                "lastActiveAt_$currentUid", com.google.firebase.firestore.FieldValue.serverTimestamp())
                .addOnFailureListener { /* best effort */ }
        }
    }
    LaunchedEffect(draft, chatId, currentUid) {
        val chatRef = db.collection("chats").document(chatId)
        if (draft.isNotBlank()) {
            chatRef.update("typing_$currentUid", true)
                .addOnFailureListener { /* best effort */ }
            kotlinx.coroutines.delay(1800)
        }
        chatRef.update("typing_$currentUid", false)
            .addOnFailureListener { /* best effort */ }
    }

    DisposableEffect(currentUid, friendUid) {
        val incomingRegistration = db.collection("callSessions")
            .whereEqualTo("calleeUid", currentUid)
            .whereEqualTo("status", "ringing")
            .addSnapshotListener { snapshot, exception ->
                if (exception != null) {
                    callError = exception.localizedMessage ?: "Incoming call check failed."
                } else {
                    val incoming = snapshot?.documents?.firstOrNull {
                        it.getString("callerUid") == friendUid
                    }
                    incomingCallId = incoming?.id
                    incomingCallType = incoming?.getString("callType") ?: "audio"
                }
            }
        onDispose { incomingRegistration.remove() }
    }

    // Close the local call UI when Firestore reports that the other participant
    // ended or rejected the call.
    LaunchedEffect(callStatus) {
        if (callStatus == "Call ended" || callStatus == "Call declined") {
            callController?.let { controller ->
                controller.release()
                callController = null
            }
        }
    }

    // Initialize only missing chat documents. Existing participant IDs are immutable
    // in Firestore rules, so never rewrite them during chat opening.
    DisposableEffect(chatId, currentUid, friendUid) {
        var registration: com.google.firebase.firestore.ListenerRegistration? = null
        var settingsRegistration: com.google.firebase.firestore.ListenerRegistration? = null
        val chatRef = db.collection("chats").document(chatId)
        val expectedParticipants = listOf(currentUid, friendUid).sorted()
        chatRef.get()
            .addOnSuccessListener { existing ->
                val initTask = if (existing.exists()) {
                    val participants = existing.get("participantIds") as? List<*>
                    if (participants != expectedParticipants) {
                        error = "This chat's participant data needs repair. Please try again later."
                        null
                    } else {
                        // Opening an existing chat should not require a metadata write.
                        // Read-state is updated separately after the message listener succeeds.
                        com.google.android.gms.tasks.Tasks.forResult<Void>(null)
                    }
                } else {
                    chatRef.set(mapOf(
                        "participantIds" to expectedParticipants,
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                        "lastReadAt_$currentUid" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                        "unreadCount_$currentUid" to 0L
                    ), com.google.firebase.firestore.SetOptions.merge())
                }
                initTask?.addOnSuccessListener {
                    settingsRegistration = chatRef.addSnapshotListener { chatSnapshot, settingsError ->
                        if (settingsError != null) error = "Chat settings couldn't be loaded."
                        else {
                            autoDeleteSeconds = chatSnapshot?.getLong("autoDeleteSeconds") ?: 0L
                            friendTyping = chatSnapshot?.getBoolean("typing_$friendUid") == true
                            friendOnline = chatSnapshot?.getBoolean("online_$friendUid") == true
                        }
                    }
                    registration = chatRef.collection("messages")
                        .orderBy("createdAt", Query.Direction.ASCENDING)
                        .addSnapshotListener { snap, exception ->
                            if (exception != null) error = "Messages couldn't load. Check your connection or chat access."
                            else if (snap != null) {
                                messages = snap.documents.map { doc ->
                                    mapOf("id" to doc.id, "uid" to (doc.getString("uid") ?: ""),
                                        "text" to (doc.getString("text") ?: ""),
                                        "mediaUrl" to (doc.getString("mediaUrl") ?: ""),
                                        "mediaType" to (doc.getString("mediaType") ?: ""),
                                        "storagePath" to (doc.getString("storagePath") ?: ""),
                                        "reactions" to (doc.get("reactions") as? Map<*, *>),
                                        "replyToText" to doc.getString("replyToText"),
                                        "deletedForEveryone" to (doc.getBoolean("deletedForEveryone") == true),
                                        "expireAt" to doc.getTimestamp("expireAt"))
                                }
                                // Best-effort read receipt; do not block displaying messages.
                                chatRef.update(
                                    "lastReadAt_$currentUid", com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                    "unreadCount_$currentUid", 0L
                                ).addOnFailureListener { /* read receipt failure is non-blocking */ }
                            }
                        }
                }?.addOnFailureListener { exception ->
                    error = "Chat initialization denied (${exception.message ?: exception::class.java.simpleName}). Chat ID: $chatId"
                }
            }
            .addOnFailureListener { exception -> error = "Chat verification failed (${exception.message ?: exception::class.java.simpleName}). Chat ID: $chatId" }
        onDispose { registration?.remove(); settingsRegistration?.remove() }
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Box(
                Modifier.size(42.dp).clip(CircleShape).clickable { onOpenProfile() },
                contentAlignment = Alignment.Center
            ) {
                if (friendPhotoUrl.isNotBlank()) {
                    AsyncImage(
                        model = friendPhotoUrl,
                        contentDescription = "$friendName profile photo",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Default.AccountCircle,
                        contentDescription = "Friend profile",
                        modifier = Modifier.fillMaxSize(),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable { onOpenProfile() }) {
                Text(friendName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (friendTyping) "typing..." else if (friendOnline) "Online" else "Offline",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (friendTyping || friendOnline) Color(0xFF269B62) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { showChatSettings = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Chat settings")
                }
                DropdownMenu(expanded = showChatSettings, onDismissRequest = { showChatSettings = false }) {
                    DropdownMenuItem(text = { Text("Auto-delete messages") }, onClick = { showChatSettings = false; selectedMessageId = "__timer__" })
                    DropdownMenuItem(text = { Text("View pinned messages") }, onClick = { showChatSettings = false; showPinnedMessages = true })
                    DropdownMenuItem(text = { Text("Add people · Start group chat") }, onClick = {
                        showChatSettings = false
                        addPeopleGroupName = "$friendName group"
                        addPeopleUsername = ""
                        error = ""
                        showAddPeopleDialog = true
                    })
                }
            }
            IconButton(onClick = {
                showMessageSearch = !showMessageSearch
                if (!showMessageSearch) messageSearchQuery = ""
            }) {
                Icon(Icons.Default.Search, contentDescription = "Search messages", tint = RoyalBlue)
            }
            IconButton(enabled = callController == null, onClick = { requestCall("audio") }) {
                Icon(Icons.Default.Call, contentDescription = "Voice call", tint = RoyalBlue)
            }
            IconButton(enabled = callController == null, onClick = { requestCall("video") }) {
                Icon(Icons.Default.VideoCall, contentDescription = "Video call", tint = Orange)
            }
        }
        HorizontalDivider()
        val visibleMessages = if (messageSearchQuery.isBlank()) messages else messages.filter { message ->
            (message["text"] as? String).orEmpty().contains(messageSearchQuery, ignoreCase = true) ||
                (message["replyToText"] as? String).orEmpty().contains(messageSearchQuery, ignoreCase = true)
        }
        if (showMessageSearch) {
            OutlinedTextField(
                value = messageSearchQuery,
                onValueChange = { messageSearchQuery = it.take(120) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                singleLine = true,
                placeholder = { Text("Search messages in this chat…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (messageSearchQuery.isNotBlank()) {
                        IconButton(onClick = { messageSearchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                }
            )
            if (messageSearchQuery.isNotBlank()) {
                Text(
                    "${visibleMessages.size} matching message${if (visibleMessages.size == 1) "" else "s"}",
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
        if (callError.isNotBlank()) Text(callError, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        LazyColumn(state = chatListState, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (visibleMessages.isEmpty()) {
                item {
                    Text(
                        if (messageSearchQuery.isNotBlank()) "No messages match your search." else "Say hello to ${friendName} 👋",
                        modifier = Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(visibleMessages, key = { it["id"] as String }) { msg ->
                val mine = msg["uid"] == currentUid
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box {
                        Surface(
                            color = if (mine) RoyalBlue else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.clickable { selectedMessageId = msg["id"] as String }
                        ) {
                            Column(Modifier.widthIn(max = 280.dp)) {
                                if (msg["deletedForEveryone"] == true) {
                                    Text("🚫 This message was deleted", color = if (mine) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                } else {
                                val quoted = msg["replyToText"] as? String
                                if (!quoted.isNullOrBlank()) {
                                    Text("↪ $quoted", color = if (mine) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall, maxLines = 2)
                                    Spacer(Modifier.height(4.dp))
                                }
                                val mediaUrl = msg["mediaUrl"] as? String ?: ""
                                val mediaType = msg["mediaType"] as? String ?: ""
                                if (mediaUrl.isNotBlank() && mediaType.startsWith("image/")) {
                                    AsyncImage(model = mediaUrl, contentDescription = "Chat photo",
                                        modifier = Modifier.widthIn(max = 240.dp).heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop)
                                } else if (mediaUrl.isNotBlank() && mediaType.startsWith("audio/")) {
                                    TextButton(onClick = {
                                        val id = msg["id"] as String
                                        if (playingAudioId == id) {
                                            runCatching { audioPlayer?.pause() }
                                            playingAudioId = null
                                        } else {
                                            runCatching { audioPlayer?.release() }
                                            audioPlayer = MediaPlayer().apply {
                                                setDataSource(mediaUrl)
                                                setOnPreparedListener { it.start(); playingAudioId = id }
                                                setOnCompletionListener { it.release(); audioPlayer = null; playingAudioId = null }
                                                setOnErrorListener { player, _, _ ->
                                                    player.release(); audioPlayer = null; playingAudioId = null
                                                    error = "Could not play this voice message."
                                                    true
                                                }
                                                prepareAsync()
                                            }
                                        }
                                    }) { Text(if (playingAudioId == (msg["id"] as String)) "Pause voice message" else "Play voice message") }
                                } else if (mediaUrl.isNotBlank()) {
                                    TextButton(onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mediaUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                            .onFailure { error = "Cannot open this attachment." }
                                    }) { Text(if (mediaType.startsWith("video/")) "▶ Play video" else "📎 Open attachment") }
                                }
                                if (msg["pinned"] == true) {
                                    Text("📌 Pinned message", style = MaterialTheme.typography.labelSmall,
                                        color = if (mine) Color.White.copy(alpha = 0.85f) else RoyalBlue)
                                }
                                Text(msg["text"] as? String ?: "",
                                    color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface)
                                val messageTimestamp = msg["createdAt"] as? com.google.firebase.Timestamp
                                if (messageTimestamp != null) {
                                    Text(
                                        java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(messageTimestamp.toDate()),
                                        modifier = Modifier.align(Alignment.End).padding(top = 3.dp, end = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mine) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val reactions = msg["reactions"] as? Map<*, *>
                                if (!reactions.isNullOrEmpty()) {
                                    Spacer(Modifier.height(5.dp))
                                    Text(reactions.values.joinToString(" ") { it.toString() },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface)
                                }
                                }
                            }
                        }
                        DropdownMenu(expanded = selectedMessageId == msg["id"], onDismissRequest = { selectedMessageId = null }) {
                            if (msg["deletedForEveryone"] != true && (msg["text"] as? String).orEmpty().isNotBlank()) {
                                DropdownMenuItem(text = { Text("Copy message") }, onClick = {
                                    val textToCopy = (msg["text"] as? String).orEmpty()
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("PPA CONNECT message", textToCopy))
                                    android.widget.Toast.makeText(context, "Message copied", android.widget.Toast.LENGTH_SHORT).show()
                                    selectedMessageId = null
                                })
                            }
                            DropdownMenuItem(text = { Text("Reply") }, onClick = {
                                replyToId = msg["id"] as String
                                replyToText = (msg["text"] as? String).orEmpty().take(120)
                                selectedMessageId = null
                            })
                            DropdownMenuItem(text = { Text("React") }, onClick = {
                                reactionMessageId = msg["id"] as String
                                selectedMessageId = null
                            })
                            if (msg["deletedForEveryone"] != true) {
                                DropdownMenuItem(text = { Text(if (msg["pinned"] == true) "Unpin message" else "Pin message") }, onClick = {
                                    val messageId = msg["id"] as String
                                    val shouldPin = msg["pinned"] != true
                                    selectedMessageId = null
                                    db.collection("chats").document(chatId).collection("messages").document(messageId)
                                        .update(
                                            "pinned", shouldPin,
                                            "pinnedBy", currentUid,
                                            "pinnedAt", com.google.firebase.firestore.FieldValue.serverTimestamp()
                                        ).addOnFailureListener { error = it.localizedMessage ?: "Could not update pinned message." }
                                })
                            }
                            if (msg["mediaUrl"] == null && msg["deletedForEveryone"] != true) {
                                DropdownMenuItem(text = { Text("Forward") }, onClick = {
                                    forwardingText = (msg["text"] as? String).orEmpty()
                                    forwardFriends = emptyList()
                                    loadingForwardFriends = true
                                    selectedMessageId = null
                                    db.collection("friends").document(currentUid).collection("list").get()
                                        .addOnSuccessListener { friendSnapshot ->
                                            val friendIds = friendSnapshot.documents.map { it.id }.filter { it != currentUid }
                                            if (friendIds.isEmpty()) {
                                                loadingForwardFriends = false
                                            } else {
                                                val loaded = mutableListOf<Pair<String, String>>()
                                                var completed = 0
                                                friendIds.forEach { targetUid ->
                                                    db.collection("publicProfiles").document(targetUid).get()
                                                        .addOnSuccessListener { profile ->
                                                            val name = profile.getString("displayName")
                                                                ?.takeIf { it.isNotBlank() } ?: targetUid.take(10)
                                                            loaded.add(targetUid to name)
                                                        }
                                                        .addOnCompleteListener {
                                                            completed++
                                                            if (completed == friendIds.size) {
                                                                forwardFriends = loaded.sortedBy { it.second.lowercase() }
                                                                loadingForwardFriends = false
                                                            }
                                                        }
                                                }
                                            }
                                        }
                                        .addOnFailureListener {
                                            loadingForwardFriends = false
                                            error = it.localizedMessage ?: "Could not load friends for forwarding."
                                        }
                                })
                            }
                            if (mine) DropdownMenuItem(text = { Text("Edit message") }, onClick = {
                                editingMessageId = msg["id"] as String
                                editMessageText = msg["text"] as? String ?: ""
                                selectedMessageId = null
                            })
                            if (mine && msg["deletedForEveryone"] != true) DropdownMenuItem(text = { Text("Delete for everyone", color = MaterialTheme.colorScheme.error) }, onClick = {
                                deleteForEveryoneId = msg["id"] as String
                                selectedMessageId = null
                            })
                        }
                    }
                }
            }
        }
        if (visibleMessages.isNotEmpty() &&
            (chatListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) < chatListState.layoutInfo.totalItemsCount - 1
        ) {
            TextButton(
                onClick = { chatScope.launch { chatListState.animateScrollToItem(visibleMessages.lastIndex) } },
                modifier = Modifier.align(Alignment.End).padding(end = 12.dp)
            ) { Text("↓ Jump to latest") }
        }
        if (replyToId != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Replying to: $replyToText", modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary, maxLines = 1)
                IconButton(onClick = { replyToId = null; replyToText = "" }) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel reply")
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = !uploadingAttachment, onClick = { attachmentPicker.launch("*/*") }) {
                Icon(Icons.Default.AttachFile, contentDescription = "Attach photo, video or file", tint = RoyalBlue)
            }
            OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f),
                placeholder = { Text(if (isRecordingVoice) "Recording voice..." else "Type a message...") }, maxLines = 4)
            if (isRecordingVoice) {
                IconButton(onClick = { finishVoiceRecording(false) }) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel voice recording", tint = MaterialTheme.colorScheme.error)
                }
                IconButton(onClick = { finishVoiceRecording(true) }) {
                    Icon(Icons.Default.Send, contentDescription = "Send voice message", tint = RoyalBlue)
                }
            } else {
                IconButton(enabled = !uploadingVoice, onClick = {
                    voicePermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                }) {
                    Icon(Icons.Default.Mic, contentDescription = "Record voice message", tint = RoyalBlue)
                }
            }
            Spacer(Modifier.width(8.dp))
            IconButton(enabled = draft.isNotBlank() && !sending, onClick = {
                val messageText = draft.trim()
                if (messageText.isNotBlank()) {
                    sending = true; error = ""
                    val chatRef = db.collection("chats").document(chatId)
                    val messageData = hashMapOf<String, Any>(
                        "uid" to currentUid, "text" to messageText,
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    )
                    replyToId?.let { messageData["replyToId"] = it; messageData["replyToText"] = replyToText }
                    if (autoDeleteSeconds > 0L) {
                        messageData["expireAt"] = com.google.firebase.Timestamp(
                            java.util.Date(System.currentTimeMillis() + autoDeleteSeconds * 1000L)
                        )
                    }
                    // Send directly to the messages subcollection; avoid rewriting participantIds.
                    chatRef.collection("messages").add(messageData)
                        .addOnSuccessListener {
                            draft = ""; sending = false
                            replyToId = null; replyToText = ""
                            chatRef.update(
                                "lastMessage", messageText,
                                "lastMessageAt", com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                "lastSenderUid", currentUid,
                                "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp()
                            ).addOnFailureListener { /* message is sent; metadata update is best effort */ }
                        }
                        .addOnFailureListener { sending = false; error = it.localizedMessage ?: "Message send failed. Check Firestore rules." }
                }
            }) { Icon(Icons.Default.Send, contentDescription = "Send message", tint = RoyalBlue) }
        }
    }

    if (showPinnedMessages) {
        val pinnedMessages = messages.filter { it["pinned"] == true && it["deletedForEveryone"] != true }
        AlertDialog(
            onDismissRequest = { showPinnedMessages = false },
            title = { Text("Pinned messages") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pinnedMessages.isEmpty()) {
                        Text("No pinned messages in this chat.")
                    } else {
                        pinnedMessages.forEach { pinned ->
                            Text(
                                (pinned["text"] as? String).orEmpty().ifBlank { "Attachment" },
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val targetIndex = messages.indexOfFirst { it["id"] == pinned["id"] }
                                    showPinnedMessages = false
                                    showMessageSearch = false
                                    messageSearchQuery = ""
                                    if (targetIndex >= 0) {
                                        chatScope.launch { chatListState.animateScrollToItem(targetIndex) }
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPinnedMessages = false }) { Text("Close") } }
        )
    }

    if (forwardingText != null) {
        AlertDialog(
            onDismissRequest = { forwardingText = null },
            title = { Text("Forward message") },
            text = {
                Column {
                    Text("Choose a friend to forward this text message to.")
                    Spacer(Modifier.height(8.dp))
                    if (loadingForwardFriends) {
                        CircularProgressIndicator()
                    } else if (forwardFriends.isEmpty()) {
                        Text("No friends found. Add a friend before forwarding.")
                    } else {
                        forwardFriends.forEach { (targetUid, targetName) ->
                            TextButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val forwardedText = "↪ Forwarded message\\n" + forwardingText.orEmpty()
                                    val targetChatId = listOf(currentUid, targetUid).sorted().joinToString("_")
                                    forwardingText = null
                                    db.collection("chats").document(targetChatId).collection("messages")
                                        .add(mapOf(
                                            "uid" to currentUid,
                                            "text" to forwardedText,
                                            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                        ))
                                        .addOnSuccessListener {
                                            db.collection("chats").document(targetChatId).set(
                                                mapOf(
                                                    "participants" to listOf(currentUid, targetUid),
                                                    "lastMessage" to forwardedText,
                                                    "lastMessageAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                                    "lastSenderUid" to currentUid,
                                                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                                ),
                                                com.google.firebase.firestore.SetOptions.merge()
                                            )
                                        }
                                        .addOnFailureListener {
                                            error = it.localizedMessage ?: "Message forwarding failed."
                                        }
                                }
                            ) {
                                Text(targetName, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardingText = null }) { Text("Close") }
            }
        )
    }

    if (deleteForEveryoneId != null) {
        AlertDialog(
            onDismissRequest = { deleteForEveryoneId = null },
            title = { Text("Delete for everyone?") },
            text = { Text("This message will be replaced with a deleted-message notice for everyone in this chat. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val messageId = deleteForEveryoneId ?: return@TextButton
                    deleteForEveryoneId = null
                    db.collection("chats").document(chatId).collection("messages").document(messageId)
                        .update(
                            mapOf(
                                "text" to "This message was deleted",
                                "mediaUrl" to com.google.firebase.firestore.FieldValue.delete(),
                                "mediaType" to com.google.firebase.firestore.FieldValue.delete(),
                                "storagePath" to com.google.firebase.firestore.FieldValue.delete(),
                                "replyToId" to com.google.firebase.firestore.FieldValue.delete(),
                                "replyToText" to com.google.firebase.firestore.FieldValue.delete(),
                                "deletedForEveryone" to true,
                                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                            )
                        )
                        .addOnFailureListener { error = it.localizedMessage ?: "Could not delete message for everyone." }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteForEveryoneId = null }) { Text("Cancel") } }
        )
    }

    if (reactionMessageId != null) {
        AlertDialog(
            onDismissRequest = { reactionMessageId = null },
            title = { Text("React to message") },
            text = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("👍", "❤️", "😂", "😮", "😢", "🙏").forEach { emoji ->
                        TextButton(onClick = {
                            val messageId = reactionMessageId ?: return@TextButton
                            db.collection("chats").document(chatId).collection("messages").document(messageId)
                                .update("reactions.$currentUid", emoji)
                                .addOnFailureListener { error = it.localizedMessage ?: "Reaction failed." }
                            reactionMessageId = null
                        }) { Text(emoji, fontSize = 23.sp) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val messageId = reactionMessageId
                    if (messageId != null) {
                        db.collection("chats").document(chatId).collection("messages").document(messageId)
                            .update("reactions.$currentUid", com.google.firebase.firestore.FieldValue.delete())
                            .addOnFailureListener { error = it.localizedMessage ?: "Reaction removal failed." }
                    }
                    reactionMessageId = null
                }) { Text("Remove reaction") }
            }
        )
    }

    if (editingMessageId != null) {
        AlertDialog(
            onDismissRequest = { editingMessageId = null },
            title = { Text("Edit message") },
            text = {
                OutlinedTextField(
                    value = editMessageText,
                    onValueChange = { editMessageText = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 5,
                    label = { Text("Message") }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = editMessageText.trim().isNotBlank() && editMessageText.trim().length <= 4000,
                    onClick = {
                        val messageId = editingMessageId ?: return@TextButton
                        val updatedText = editMessageText.trim()
                        db.collection("chats").document(chatId).collection("messages").document(messageId)
                            .update(
                                "text", updatedText,
                                "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp()
                            )
                            .addOnSuccessListener { editingMessageId = null }
                            .addOnFailureListener { error = it.localizedMessage ?: "Message edit failed." }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingMessageId = null }) { Text("Cancel") }
            }
        )
    }

    if (selectedMessageId == "__timer__") {
        AlertDialog(
            onDismissRequest = { selectedMessageId = null },
            title = { Text("Auto-delete messages") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Choose when new messages in this chat are automatically deleted.")
                    listOf(
                        0L to "Never",
                        86400L to "24 hours",
                        604800L to "7 days",
                        1296000L to "15 days",
                        2592000L to "30 days"
                    ).forEach { (seconds, label) ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = !chatSettingsSaving) {
                            chatSettingsSaving = true
                            db.collection("chats").document(chatId).update(
                                mapOf("autoDeleteSeconds" to seconds,
                                    "autoDeleteLabel" to label,
                                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                            ).addOnSuccessListener {
                                autoDeleteSeconds = seconds
                                chatSettingsSaving = false
                                selectedMessageId = null
                            }.addOnFailureListener {
                                chatSettingsSaving = false
                                error = it.localizedMessage ?: "Could not update auto-delete setting."
                                selectedMessageId = null
                            }
                        }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = autoDeleteSeconds == seconds, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedMessageId = null }) { Text("Close") } }
        )
    }


    if (showAddPeopleDialog) {
        AlertDialog(
            onDismissRequest = { if (!creatingAddedPeopleGroup) showAddPeopleDialog = false },
            title = { Text("Add people to a group chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Your existing private chat will stay unchanged. A separate group chat will be created and invitations will be sent to $friendName and the person you add.")
                    OutlinedTextField(
                        value = addPeopleGroupName,
                        onValueChange = { addPeopleGroupName = it.take(60) },
                        label = { Text("Group name") },
                        singleLine = true,
                        enabled = !creatingAddedPeopleGroup
                    )
                    OutlinedTextField(
                        value = addPeopleUsername,
                        onValueChange = { addPeopleUsername = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' }.take(20) },
                        label = { Text("New member username") },
                        singleLine = true,
                        enabled = !creatingAddedPeopleGroup
                    )
                    Text("Both invited members must accept the invitation before they can join.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !creatingAddedPeopleGroup && addPeopleGroupName.trim().length >= 3 && addPeopleUsername.trim().length >= 4,
                    onClick = {
                        val groupName = addPeopleGroupName.trim()
                        val normalized = addPeopleUsername.trim().removePrefix("@").lowercase(java.util.Locale.ROOT)
                        if (normalized.isBlank()) return@TextButton
                        creatingAddedPeopleGroup = true
                        error = ""
                        db.collection("profileDirectory").whereEqualTo("username", normalized).limit(1).get()
                            .addOnSuccessListener { result ->
                                val targetUid = result.documents.firstOrNull()?.id
                                if (targetUid.isNullOrBlank()) {
                                    error = "Username not found."
                                    creatingAddedPeopleGroup = false
                                } else if (targetUid == currentUid || targetUid == friendUid) {
                                    error = "Choose a different user who is not already in this private chat."
                                    creatingAddedPeopleGroup = false
                                } else {
                                    val groupRef = db.collection("groups").document()
                                    val groupId = groupRef.id
                                    groupRef.set(mapOf(
                                        "name" to groupName,
                                        "description" to "Group chat started from a private conversation.",
                                        "ownerUid" to currentUid,
                                        "adminIds" to listOf(currentUid),
                                        "memberIds" to listOf(currentUid),
                                        "visibility" to "public",
                                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                    )).addOnSuccessListener {
                                        val batch = db.batch()
                                        listOf(friendUid, targetUid).distinct().forEach { invitedUid ->
                                            val inviteRef = db.collection("groupInvitations").document(groupId + "_" + invitedUid)
                                            batch.set(inviteRef, mapOf(
                                                "groupId" to groupId,
                                                "groupName" to groupName,
                                                "inviterUid" to currentUid,
                                                "invitedUid" to invitedUid,
                                                "status" to "pending",
                                                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                            ))
                                        }
                                        batch.commit().addOnSuccessListener {
                                            creatingAddedPeopleGroup = false
                                            showAddPeopleDialog = false
                                            error = "Group created. Invitations sent to $friendName and @$normalized. Open Communities to start chatting."
                                            android.widget.Toast.makeText(context, "Group created; invitations sent.", android.widget.Toast.LENGTH_LONG).show()
                                        }.addOnFailureListener { exception ->
                                            creatingAddedPeopleGroup = false
                                            error = "Group was created, but invitations could not be sent: " + (exception.localizedMessage ?: "Please try again.")
                                        }
                                    }.addOnFailureListener { exception ->
                                        creatingAddedPeopleGroup = false
                                        error = exception.localizedMessage ?: "Could not create group."
                                    }
                                }
                            }.addOnFailureListener { exception ->
                                creatingAddedPeopleGroup = false
                                error = exception.localizedMessage ?: "Could not find username."
                            }
                    }
                ) { Text(if (creatingAddedPeopleGroup) "Creating…" else "Create group") }
            },
            dismissButton = {
                TextButton(enabled = !creatingAddedPeopleGroup, onClick = { showAddPeopleDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (incomingCallId != null && callController == null) {
        IncomingCallScreen(
            callerName = friendName,
            callerPhotoUrl = friendPhotoUrl,
            callType = incomingCallType,
            onAccept = { requestCall(incomingCallType, incomingCallId) },
            onReject = {
                val id = incomingCallId
                incomingCallId = null
                if (id != null) {
                    (context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(id.hashCode())
                    db.collection("callSessions").document(id).update(
                        mapOf("status" to "rejected", "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                    )
                }
            }
        )
    }

    callController?.let { controller ->
        PpaCallDialog(
            controller = controller,
            callerName = friendName,
            callType = requestedCallType,
            status = callStatus.ifBlank { "Connecting…" },
            onEnd = {
                controller.endCall()
                callController = null
                callStatus = "Call ended"
            }
        )
    }
}


@Composable
fun IncomingCallScreen(
    callerName: String,
    callerPhotoUrl: String,
    callType: String,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF101827)
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 42.dp)
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        "PPA TALK",
                        color = Color(0xFF79A6FF),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        if (callType == "video") "Incoming video call" else "Incoming voice call",
                        color = Color(0xFFCBD5E1),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(18.dp))
                    Surface(
                        modifier = Modifier.size(150.dp),
                        shape = CircleShape,
                        color = Color(0xFF26364F)
                    ) {
                        if (callerPhotoUrl.isNotBlank()) {
                            AsyncImage(
                                model = callerPhotoUrl,
                                contentDescription = "$callerName profile photo",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.AccountCircle,
                                    contentDescription = "Caller profile",
                                    tint = Color(0xFF9FB7E8),
                                    modifier = Modifier.size(112.dp)
                                )
                            }
                        }
                    }
                    Text(
                        callerName.ifBlank { "PPA Talk user" },
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "is calling you…",
                        color = Color(0xFFB8C4D8),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            onClick = onReject,
                            modifier = Modifier.size(76.dp),
                            shape = CircleShape,
                            color = Color(0xFFE53945),
                            shadowElevation = 8.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CallEnd, contentDescription = "Reject call", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                        }
                        Text("Reject", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            onClick = onAccept,
                            modifier = Modifier.size(76.dp),
                            shape = CircleShape,
                            color = Color(0xFF19A65A),
                            shadowElevation = 8.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (callType == "video") Icons.Default.Videocam else Icons.Default.Call,
                                    contentDescription = "Accept call",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Text("Accept", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(isDarkMode: Boolean, onThemeModeChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val auth = remember { FirebaseAuth.getInstance() }
    val account = auth.currentUser
    var emailVerified by remember { mutableStateOf(account?.isEmailVerified == true) }
    var securityMessage by remember { mutableStateOf("") }
    var securityBusy by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmNewPassword by remember { mutableStateOf("") }
    var phoneChangePasswordMode by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)

        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Account security", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Account", fontWeight = FontWeight.SemiBold)
                Text(account?.email ?: account?.phoneNumber ?: "Signed-in PPA Talk account",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (account?.email != null) {
                    Text(if (emailVerified) "Email status: Verified" else "Email status: Not verified",
                        color = if (emailVerified) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold)
                    OutlinedButton(
                        enabled = !securityBusy,
                        onClick = {
                            securityBusy = true
                            securityMessage = ""
                            account.reload().addOnCompleteListener { reloadTask ->
                                if (reloadTask.isSuccessful) {
                                    emailVerified = auth.currentUser?.isEmailVerified == true
                                    securityMessage = if (emailVerified) "Your email is verified."
                                        else "Email is not verified yet. Check your inbox."
                                } else {
                                    securityMessage = reloadTask.exception?.localizedMessage ?: "Could not refresh email status."
                                }
                                securityBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Refresh verification status") }
                    if (!emailVerified) {
                        Button(
                            enabled = !securityBusy,
                            onClick = {
                                securityBusy = true
                                securityMessage = ""
                                account.sendEmailVerification().addOnCompleteListener { task ->
                                    securityMessage = if (task.isSuccessful) "Verification email sent. Check your inbox and spam folder."
                                        else task.exception?.localizedMessage ?: "Could not send verification email."
                                    securityBusy = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Resend verification email") }
                    }
                    OutlinedButton(
                        enabled = !securityBusy,
                        onClick = {
                            currentPassword = ""
                            newPassword = ""
                            confirmNewPassword = ""
                            securityMessage = ""
                            showChangePassword = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Change password") }
                } else {
                    Text("This account uses mobile-number authentication.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        enabled = !securityBusy,
                        onClick = {
                            currentPassword = ""
                            newPassword = ""
                            confirmNewPassword = ""
                            securityMessage = ""
                            showChangePassword = true
                            phoneChangePasswordMode = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Change password") }
                }
                if (securityMessage.isNotBlank()) {
                    Text(securityMessage, style = MaterialTheme.typography.bodySmall,
                        color = if (securityMessage.contains("sent", ignoreCase = true) || securityMessage.contains("verified", ignoreCase = true))
                            Color(0xFF2E7D32) else MaterialTheme.colorScheme.error)
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Dark mode", fontWeight = FontWeight.SemiBold)
                    Text(if (isDarkMode) "Dark appearance is enabled" else "Royal White appearance is enabled",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = isDarkMode, onCheckedChange = onThemeModeChange)
            }
        }
        Text("Your theme choice is saved on this device. Log out from the account menu.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (showChangePassword && account != null) {
        AlertDialog(
            onDismissRequest = { if (!securityBusy) showChangePassword = false },
            title = { Text("Change password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPassword, onValueChange = { currentPassword = it },
                        label = { Text("Current password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPassword, onValueChange = { newPassword = it },
                        label = { Text("New password (at least 8 characters)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmNewPassword, onValueChange = { confirmNewPassword = it },
                        label = { Text("Confirm new password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !securityBusy,
                    onClick = {
                        when {
                            currentPassword.isBlank() -> securityMessage = "Enter your current password."
                            newPassword.length < 8 -> securityMessage = "New password must be at least 8 characters."
                            newPassword != confirmNewPassword -> securityMessage = "New passwords do not match."
                            currentPassword == newPassword -> securityMessage = "Choose a password different from your current password."
                            else -> {
                                securityBusy = true
                                securityMessage = ""
                                if (phoneChangePasswordMode) {
                                    if (newPassword.length > 128) {
                                        securityMessage = "New password must be 128 characters or fewer."
                                        return@TextButton
                                    }
                                    val phone = account.phoneNumber
                                    if (phone.isNullOrBlank()) {
                                        securityMessage = "Phone number is unavailable for this account."
                                        return@TextButton
                                    }
                                    securityBusy = true
                                    val payload = hashMapOf(
                                        "phoneNumber" to phone,
                                        "currentPassword" to currentPassword,
                                        "newPassword" to newPassword
                                    )
                                    FirebaseFunctions.getInstance("asia-south1")
                                        .getHttpsCallable("changePhonePassword").call(payload)
                                        .addOnSuccessListener {
                                            securityMessage = "Password changed successfully."
                                            showChangePassword = false
                                            phoneChangePasswordMode = false
                                            currentPassword = ""
                                            newPassword = ""
                                            confirmNewPassword = ""
                                            securityBusy = false
                                        }
                                        .addOnFailureListener { exception ->
                                            securityMessage = exception.localizedMessage ?: "Could not change password."
                                            securityBusy = false
                                        }
                                } else {
                                val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(
                                    account.email!!, currentPassword
                                )
                                account.reauthenticate(credential).addOnCompleteListener { reauthTask ->
                                    if (!reauthTask.isSuccessful) {
                                        securityMessage = reauthTask.exception?.localizedMessage
                                            ?: "Current password is incorrect. Please try again."
                                        securityBusy = false
                                    } else {
                                        account.updatePassword(newPassword).addOnCompleteListener { updateTask ->
                                            securityMessage = if (updateTask.isSuccessful) {
                                                showChangePassword = false
                                                currentPassword = ""
                                                newPassword = ""
                                                confirmNewPassword = ""
                                                "Password changed successfully."
                                            } else {
                                                updateTask.exception?.localizedMessage ?: "Could not change password."
                                            }
                                            securityBusy = false
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                ) { Text(if (securityBusy) "Please wait…" else "Update password") }
            },
            dismissButton = {
                TextButton(enabled = !securityBusy, onClick = {
                    showChangePassword = false
                    phoneChangePasswordMode = false
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun SimplePage(title: String, detail: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = RoyalBlue)
            Spacer(Modifier.height(8.dp))
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class RememberedAccount(val uid: String, val name: String, val email: String, val photoUrl: String)
private const val REMEMBERED_ACCOUNTS_PREFS = "ppa_remembered_accounts"
private const val REMEMBERED_ACCOUNTS_KEY = "account_uids"
private const val ACCOUNT_FUNCTIONS_REGION = "asia-south1"

private fun getAccountFirebaseApp(context: android.content.Context, uid: String): FirebaseApp {
    val appName = "ppa_account_" + uid.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val app = FirebaseApp.getApps(context).firstOrNull { it.name == appName }
        ?: FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, appName)
        ?: throw IllegalStateException("Could not initialize saved account session.")
    try {
        FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
    } catch (_: IllegalStateException) { }
    return app
}

private fun saveRememberedAccount(context: android.content.Context, uid: String, name: String, email: String, photoUrl: String) {
    val prefs = context.getSharedPreferences(REMEMBERED_ACCOUNTS_PREFS, android.content.Context.MODE_PRIVATE)
    val ids = prefs.getStringSet(REMEMBERED_ACCOUNTS_KEY, emptySet()).orEmpty().toMutableSet()
    ids.add(uid)
    prefs.edit()
        .putStringSet(REMEMBERED_ACCOUNTS_KEY, ids)
        .putString("account_${uid}_name", name)
        .putString("account_${uid}_email", email)
        .putString("account_${uid}_photo", photoUrl)
        .apply()
}

private fun rememberAccountSession(context: android.content.Context, uid: String, onComplete: (Boolean) -> Unit = {}) {
    val sourceUser = FirebaseAuth.getInstance().currentUser
    if (sourceUser?.uid != uid) { onComplete(false); return }
    FirebaseFunctions.getInstance(ACCOUNT_FUNCTIONS_REGION)
        .getHttpsCallable("issueOwnAccountSessionToken").call()
        .addOnSuccessListener { result ->
            val token = (result.data as? Map<*, *>)?.get("token") as? String
            if (token.isNullOrBlank()) { onComplete(false); return@addOnSuccessListener }
            val save = {
                saveRememberedAccount(context, uid, sourceUser.displayName.orEmpty(),
                    sourceUser.email.orEmpty(), sourceUser.photoUrl?.toString().orEmpty())
                onComplete(true)
            }
            try {
                val secondaryAuth = FirebaseAuth.getInstance(getAccountFirebaseApp(context, uid))
                if (secondaryAuth.currentUser?.uid == uid) save()
                else secondaryAuth.signInWithCustomToken(token)
                    .addOnSuccessListener { save() }
                    .addOnFailureListener { onComplete(false) }
            } catch (_: Exception) { onComplete(false) }
        }
        .addOnFailureListener { onComplete(false) }
}

private fun switchRememberedAccount(context: android.content.Context, targetUid: String, onResult: (String?) -> Unit) {
    try {
        val secondaryApp = getAccountFirebaseApp(context, targetUid)
        val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)
        if (secondaryAuth.currentUser?.uid != targetUid) {
            onResult("Saved session expired. Please add this account again.")
            return
        }
        FirebaseFunctions.getInstance(secondaryApp, ACCOUNT_FUNCTIONS_REGION)
            .getHttpsCallable("issueOwnAccountSessionToken").call()
            .addOnSuccessListener { result ->
                val token = (result.data as? Map<*, *>)?.get("token") as? String
                if (token.isNullOrBlank()) onResult("Could not switch account. Please try again.")
                else FirebaseAuth.getInstance().signInWithCustomToken(token)
                    .addOnSuccessListener { onResult(null) }
                    .addOnFailureListener { error -> onResult(error.localizedMessage ?: "Account switch failed.") }
            }
            .addOnFailureListener { error -> onResult(error.localizedMessage ?: "Saved account session expired.") }
    } catch (error: Exception) {
        onResult(error.localizedMessage ?: "Could not switch account.")
    }
}


@Composable
private fun ExploreScreen(uid: String, modifier: Modifier = Modifier, onBack: () -> Unit, onOpenProfile: (String) -> Unit = {}) {
    val db = remember { FirebaseFirestore.getInstance() }
    var posts by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        db.collection("posts").orderBy("createdAt", Query.Direction.DESCENDING).limit(250).get()
            .addOnSuccessListener { snapshot ->
                val cutoff = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
                posts = snapshot.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val created = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    if (created < cutoff) null else data + mapOf("id" to doc.id)
                }
                loading = false
            }
            .addOnFailureListener { e -> error = e.localizedMessage ?: "Explore could not load."; loading = false }
    }
    val trending = remember(posts) {
        posts.flatMap { post -> Regex("#[A-Za-z0-9_]{2,30}").findAll(post["text"] as? String ?: "").map { it.value.lowercase() }.toList() }
            .groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(15)
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Explore", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text("Trending hashtags · Last 30 days", modifier = Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (trending.isEmpty() && !loading) Text("Hashtags will appear as people publish posts with #tags.", modifier = Modifier.padding(16.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(trending.size) { index ->
                val tag = trending[index]
                FilterChip(selected = selectedTag == tag.key, onClick = { selectedTag = if (selectedTag == tag.key) null else tag.key },
                    label = { Text(tag.key + " · " + tag.value) })
            }
        }
        HorizontalDivider()
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error.isNotBlank() -> Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            else -> {
                val visible = if (selectedTag == null) posts else posts.filter { (it["text"] as? String ?: "").contains(selectedTag!!, ignoreCase = true) }
                LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(visible.size) { index ->
                        val post = visible[index]
                        val id = post["id"] as? String ?: ""
                        val type = post["mediaType"] as? String ?: ""
                        val media = post["thumbnailUrl"] as? String ?: post["mediaUrl"] as? String ?: ""
                        val storagePath = post["storagePath"] as? String ?: ""
                        val secureType = if (type == "video" || post["postType"] == "reel") "reel" else "post"
                        val previewUrl = rememberSecureMediaUrl(secureType, id, storagePath, media)
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(post["authorName"] as? String ?: "PPA CONNECT creator", fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f))
                                    TextButton(onClick = {
                                        val creatorUid = post["uid"] as? String ?: ""
                                        if (creatorUid.isNotBlank()) onOpenProfile(creatorUid)
                                    }) { Text("View profile") }
                                }
                                if (media.isNotBlank() || storagePath.isNotBlank()) {
                                    AsyncImage(model = previewUrl, contentDescription = "Explore post preview",
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 280.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop)
                                }
                                val caption = post["text"] as? String ?: if (post["postType"] == "reel") "Reel" else "Post"
                                if (caption.isNotBlank()) Text(caption)
                                Text((post["likesCount"] ?: 0).toString() + " likes · " + (post["commentsCount"] ?: 0).toString() + " comments",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (visible.isEmpty()) item { Text("No posts found for this hashtag.", modifier = Modifier.padding(16.dp)) }
                }
            }
        }
    }
}
@Composable
private fun CreatorDashboardScreen(uid: String, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var selectedTab by remember { mutableStateOf("Overview") }
    var period by remember { mutableStateOf("30 days") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var totalViews by remember { mutableLongStateOf(0L) }
    var totalLikes by remember { mutableLongStateOf(0L) }
    var totalComments by remember { mutableLongStateOf(0L) }
    var totalPosts by remember { mutableIntStateOf(0) }
    var totalFollowers by remember { mutableLongStateOf(0L) }
    var totalFollowing by remember { mutableLongStateOf(0L) }
    var totalShares by remember { mutableLongStateOf(0L) }
    var totalSaves by remember { mutableLongStateOf(0L) }
    var totalReels by remember { mutableIntStateOf(0) }
    var totalPhotos by remember { mutableIntStateOf(0) }
    var latestContent by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var selectedContentLibraryTab by remember { mutableStateOf("Library") }

    LaunchedEffect(uid, period) {
        loading = true
        val cutoff = when (period) {
            "Today" -> java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            "7 days" -> System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            else -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        }
        db.collection("posts").whereEqualTo("uid", uid).get()
            .addOnSuccessListener { snapshot ->
                val filtered = snapshot.documents.filter { (it.getTimestamp("createdAt")?.toDate()?.time ?: 0L) >= cutoff }
                totalPosts = filtered.size
                totalViews = filtered.sumOf { it.getLong("viewCount") ?: it.getLong("views") ?: 0L }
                totalLikes = filtered.sumOf { it.getLong("likesCount") ?: 0L }
                totalComments = filtered.sumOf { it.getLong("commentsCount") ?: 0L }
                totalShares = filtered.sumOf { it.getLong("sharesCount") ?: it.getLong("shareCount") ?: 0L }
                totalSaves = filtered.sumOf { it.getLong("savesCount") ?: it.getLong("savedCount") ?: 0L }
                totalReels = filtered.count { it.getString("postType") == "reel" || it.getString("mediaType") == "video" }
                totalPhotos = filtered.count { it.getString("mediaType") == "image" }
                latestContent = filtered.sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
                    .take(8).map { doc ->
                        (doc.getString("text")?.takeIf { it.isNotBlank() }
                            ?: if (doc.getString("postType") == "reel" || doc.getString("mediaType") == "video") "Reel" else "Post") to
                            (doc.getLong("viewCount") ?: doc.getLong("views") ?: 0L)
                    }
                loading = false
            }
            .addOnFailureListener { e -> loading = false; error = e.localizedMessage ?: "Could not load creator insights." }
        db.collection("followers").document(uid).collection("list").get()
            .addOnSuccessListener { totalFollowers = it.size().toLong() }
        db.collection("following").document(uid).collection("list").get()
            .addOnSuccessListener { totalFollowing = it.size().toLong() }
    }

    val pageTabs = listOf("Overview", "Analytics", "Content", "Community", "Monetize", "Activity")
    Column(Modifier.fillMaxSize().background(Color(0xFFF7F8FA))) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color(0xFF20242C)) }
            Text("Creator Dashboard", modifier = Modifier.weight(1f), color = Color(0xFF161B26), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = { selectedTab = "Analytics" }) { Icon(Icons.Default.BarChart, contentDescription = "Insights", tint = Color(0xFF344054)) }
        }
        ScrollableTabRow(selectedTabIndex = pageTabs.indexOf(selectedTab), containerColor = Color.White,
            contentColor = Color(0xFF2463D3), edgePadding = 8.dp) {
            pageTabs.forEach { tab ->
                Tab(selected = selectedTab == tab, onClick = { selectedTab = tab },
                    text = { Text(tab, maxLines = 1, fontSize = 13.sp) })
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            when (selectedTab) {
                "Overview" -> {
                    Text("Hello, Creator!", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230))
                    Text("Your content performance at a glance.", color = Color(0xFF667085), modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("30 days", "7 days", "Today").forEach { value ->
                            FilterChip(selected = period == value, onClick = { period = value }, label = { Text(value) })
                        }
                    }
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
                    if (error.isNotBlank()) Text(error, color = Color(0xFFB42318), modifier = Modifier.padding(vertical = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CreatorMetricCard("Views", totalViews.toString(), Icons.Default.Visibility, Modifier.weight(1f))
                        CreatorMetricCard("Earnings", "₹0", Icons.Default.AccountBalanceWallet, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CreatorMetricCard("Engagement", (totalLikes + totalComments).toString(), Icons.Default.FavoriteBorder, Modifier.weight(1f))
                        CreatorMetricCard("Followers", totalFollowers.toString(), Icons.Default.People, Modifier.weight(1f))
                    }
                    Text("Content", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230), modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
                    CreatorInfoCard {
                        Text(totalPosts.toString() + " published posts and reels", color = Color(0xFF344054), fontWeight = FontWeight.Medium)
                        Text("Views and engagement are shown when those counts are available on your posts.", color = Color(0xFF667085), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    Text("Quick insights", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230), modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                    CreatorInfoCard {
                        Text("Likes: " + totalLikes + "    •    Comments: " + totalComments, color = Color(0xFF344054))
                        Text("Detailed audience and trend reports will appear as verified interaction data becomes available.", color = Color(0xFF667085), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                }
                "Analytics" -> {
                    Text("Analytics", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230))
                    Text("Performance summary", color = Color(0xFF667085), modifier = Modifier.padding(bottom = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("30 days", "7 days", "Today").forEach { value ->
                            FilterChip(selected = period == value, onClick = { period = value }, label = { Text(value) })
                        }
                    }
                    CreatorMetricCard("Views", totalViews.toString(), Icons.Default.Visibility, Modifier.fillMaxWidth())
                    CreatorMetricCard("Engagement", (totalLikes + totalComments + totalShares).toString(), Icons.Default.FavoriteBorder, Modifier.fillMaxWidth())
                    CreatorMetricCard("Audience", totalFollowers.toString(), Icons.Default.People, Modifier.fillMaxWidth())
                    val engagementRate = if (totalViews > 0L) ((totalLikes + totalComments + totalShares).toDouble() * 100.0 / totalViews.toDouble()) else 0.0
                    val averageViews = if (totalPosts > 0) totalViews / totalPosts else 0L
                    CreatorInfoCard {
                        Text("Performance indicators", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Engagement rate: " + String.format(java.util.Locale.US, "%.1f%%", engagementRate),
                            color = Color(0xFF344054), modifier = Modifier.padding(top = 6.dp))
                        Text("Average views per post: " + averageViews,
                            color = Color(0xFF344054), modifier = Modifier.padding(top = 3.dp))
                        Text("Reels: " + totalReels + " · Photos: " + totalPhotos + " · Following: " + totalFollowing,
                            color = Color(0xFF667085), fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                        Text("Engagement rate uses recorded likes, comments and shares divided by recorded views. Missing counters are treated as zero.",
                            color = Color(0xFF667085), fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    CreatorInfoCard {
                        Text("Top recent content", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        if (latestContent.isEmpty()) Text("No content in this reporting period.", color = Color(0xFF667085))
                        latestContent.sortedByDescending { it.second }.forEachIndexed { index, item ->
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text((index + 1).toString() + ".", color = Color(0xFF667085))
                                Text(item.first, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                    maxLines = 2, color = Color(0xFF344054))
                                Text(item.second.toString() + " views", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        CreatorMetricCard("Shares", totalShares.toString(), Icons.Default.Share, Modifier.weight(1f))
                        CreatorMetricCard("Saves", totalSaves.toString(), Icons.Default.BookmarkBorder, Modifier.weight(1f))
                    }
                    CreatorInfoCard {
                        Text("Followers vs. non-followers", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Audience split will be displayed when post-level viewer identity analytics are available.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    CreatorInfoCard {
                        Text("Audience demographics", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Demographic breakdown is not available yet because verified age, gender and location aggregates are not stored.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                "Content" -> {
                    Text("Content", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Library", "Collaborations", "Inspiration hub", "Playlists").forEach { tab ->
                            FilterChip(selected = selectedContentLibraryTab == tab, onClick = { selectedContentLibraryTab = tab }, label = { Text(tab) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        CreatorMetricCard("Posts", totalPhotos.toString(), Icons.Default.PhotoLibrary, Modifier.weight(1f))
                        CreatorMetricCard("Reels", totalReels.toString(), Icons.Default.PlayCircle, Modifier.weight(1f))
                    }
                    if (selectedContentLibraryTab != "Library") {
                        CreatorInfoCard {
                            Text(selectedContentLibraryTab, fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                            Text(if (selectedContentLibraryTab == "Collaborations") "Your creator collaborations will appear here when collaboration posts are supported." else "This section will show eligible creator resources when available.", color = Color(0xFF667085), fontSize = 13.sp)
                        }
                    }
                    Text(totalPosts.toString() + " posts and reels", color = Color(0xFF667085), modifier = Modifier.padding(bottom = 12.dp))
                    if (latestContent.isEmpty()) CreatorInfoCard { Text("Your published posts and reels will appear here.", color = Color(0xFF667085)) }
                    latestContent.forEach { item ->
                        CreatorInfoCard {
                            Text(item.first, color = Color(0xFF182230), fontWeight = FontWeight.Medium, maxLines = 2)
                            Text("Views: " + item.second, color = Color(0xFF667085), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                        }
                    }
                }
                "Community" -> {
                    Text("Community", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230))
                    CreatorMetricCard("Followers", totalFollowers.toString(), Icons.Default.People, Modifier.fillMaxWidth())
                    CreatorMetricCard("Comments received", totalComments.toString(), Icons.Default.ChatBubbleOutline, Modifier.fillMaxWidth())
                    CreatorInfoCard {
                        Text("Build your community", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Reply to comments on your posts, connect with followers and keep conversations active.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                "Activity" -> {
                    Text("Activity and status", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230))
                    CreatorInfoCard {
                        Text("Your week so far", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Posts: $totalPosts  •  Reels: $totalReels  •  Followers: $totalFollowers", color = Color(0xFF667085), modifier = Modifier.padding(top = 6.dp))
                    }
                    CreatorInfoCard {
                        Text("Weekly progress", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Post consistently to help grow your audience. Weekly targets will appear here when configured.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    CreatorInfoCard {
                        Text("Updates", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Creator updates and account status will appear here.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                "Monetize" -> {
                    Text("Monetization", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF182230))
                    CreatorInfoCard {
                        Text("Creator earnings", fontWeight = FontWeight.Bold, color = Color(0xFF182230))
                        Text("₹0 recorded", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2463D3), modifier = Modifier.padding(top = 8.dp))
                        Text("PPA CONNECT monetization and payouts are not enabled yet. No earnings or eligibility are being assumed.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    CreatorInfoCard {
                        Text("Approximate earnings", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("₹0.00", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2463D3), modifier = Modifier.padding(top = 8.dp))
                        Text("Earnings are not calculated until an approved monetization program is active.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    CreatorInfoCard {
                        Text("Monetization programs", fontWeight = FontWeight.SemiBold, color = Color(0xFF182230))
                        Text("Future programs such as creator rewards, brand collaborations and gifts can be listed here after their policies and payment flows are implemented.", color = Color(0xFF667085), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorMetricCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier.padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = Color(0xFF2463D3), modifier = Modifier.size(21.dp))
            Text(value, color = Color(0xFF182230), fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 9.dp))
            Text(title, color = Color(0xFF667085), fontSize = 13.sp)
        }
    }
}

@Composable
private fun CreatorInfoCard(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), content = content)
    }
}


@Composable
fun ProfileSettingsScreen(uid: String, modifier: Modifier = Modifier, onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember(uid) { context.getSharedPreferences("profile_settings_$uid", android.content.Context.MODE_PRIVATE) }
    var page by remember { mutableStateOf("main") }
    var professionalMode by remember { mutableStateOf(prefs.getBoolean("professional_mode", false)) }
    var showTaggedPosts by remember { mutableStateOf(prefs.getBoolean("show_tagged_posts", true)) }
    var taggedAudience by remember { mutableStateOf(prefs.getBoolean("tagged_audience", true)) }
    var reviewTags by remember { mutableStateOf(prefs.getBoolean("review_tags", true)) }
    var reviewTaggedPosts by remember { mutableStateOf(prefs.getBoolean("review_tagged_posts", true)) }
    var actionButton by remember { mutableStateOf(prefs.getString("action_button", "None") ?: "None") }
    var notice by remember { mutableStateOf("") }
    val sections = listOf(
        "Features" to listOf("Show your profile is verified", "Check profile status", "Turn off professional mode"),
        "Professional tools" to listOf("Add action button", "Advertise", "Fan engagement"),
        "Content" to listOf("Add highlights", "Activity log", "Archive", "Review posts and tags", "Search"),
        "Sharing" to listOf("Copy profile link", "Invite people to connect", "Share profile"),
        "Privacy" to listOf("Profile and tagging settings", "Privacy Center", "View as")
    )
    val descriptions = mapOf(
        "Show your profile is verified" to "Verification eligibility and account authenticity information.",
        "Check profile status" to "Review restrictions and recommendations that may affect your profile.",
        "Add action button" to "Let visitors contact you using a profile action.",
        "Advertise" to "Promote eligible posts. Ad creation and payment setup are not enabled yet.",
        "Fan engagement" to "Tools to understand and engage with your audience.",
        "Add highlights" to "Organize stories into highlights on your profile.",
        "Activity log" to "Review your recent profile activity.",
        "Archive" to "Find posts and stories you have archived.",
        "Review posts and tags" to "Manage tagged content and review controls.",
        "Search" to "Find content and settings.",
        "Copy profile link" to "Copy your PPA CONNECT profile link.",
        "Invite people to connect" to "Share an invitation to PPA CONNECT.",
        "Share profile" to "Share your profile with other apps.",
        "Profile and tagging settings" to "Control who can tag you and what appears on your profile.",
        "Privacy Center" to "Learn how profile visibility and privacy work.",
        "View as" to "Preview how your public profile appears to other people."
    )
    fun saveBool(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (page == "main") onBack() else page = "main" }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Text(if (page == "main") "Profile Settings" else page, style = MaterialTheme.typography.titleLarge,
                color = RoyalBlue, fontWeight = FontWeight.Bold)
        }
        if (page == "main") {
            sections.forEach { (heading, items) ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(heading, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        items.forEach { item ->
                            Row(Modifier.fillMaxWidth().clickable {
                                page = when (item) {
                                    "Turn off professional mode" -> "Professional mode"
                                    else -> item
                                }
                            }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (item != items.last()) Divider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        } else {
            when (page) {
                "Professional mode" -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Professional mode", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text("Enable professional tools for creator insights and audience growth. Turning it off hides these tools; it does not delete your content.")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Professional mode", Modifier.weight(1f))
                            Switch(checked = professionalMode, onCheckedChange = {
                                professionalMode = it; saveBool("professional_mode", it)
                            })
                        }
                    }
                }
                "Show your profile is verified" -> ProfileSettingsInfo("Profile verification", "PPA CONNECT verification is not currently available. No verification badge will be added automatically.")
                "Check profile status" -> ProfileSettingsInfo("Profile status", "Your profile status checks are being prepared. This screen does not claim that your account is verified or restricted.")
                "Add action button" -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Choose a profile action", fontWeight = FontWeight.Bold)
                        listOf("None", "Email", "Call", "WhatsApp").forEach { option ->
                            Row(Modifier.fillMaxWidth().clickable {
                                actionButton = option; prefs.edit().putString("action_button", option).apply()
                                notice = "Profile action saved on this device."
                            }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = actionButton == option, onClick = {
                                    actionButton = option; prefs.edit().putString("action_button", option).apply()
                                    notice = "Profile action saved on this device."
                                })
                                Text(option)
                            }
                        }
                    }
                }
                "Review posts and tags", "Profile and tagging settings" -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tagging and profile review", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text("These controls are saved on this device. They do not yet enforce visibility on other users' devices.")
                        listOf(
                            Triple("show_tagged_posts", "Show tagged posts on your profile", showTaggedPosts),
                            Triple("tagged_audience", "Allow tagged-post audience visibility", taggedAudience),
                            Triple("review_tags", "Review tags before they appear", reviewTags),
                            Triple("review_tagged_posts", "Review posts you're tagged in", reviewTaggedPosts)
                        ).forEach { (key, label, checked) ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, Modifier.weight(1f))
                                Switch(checked = checked, onCheckedChange = { value ->
                                    when (key) {
                                        "show_tagged_posts" -> showTaggedPosts = value
                                        "tagged_audience" -> taggedAudience = value
                                        "review_tags" -> reviewTags = value
                                        else -> reviewTaggedPosts = value
                                    }
                                    saveBool(key, value)
                                })
                            }
                        }
                    }
                }
                "Copy profile link" -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Your profile link")
                        val link = "https://ppaconnect.app/profile/$uid"
                        Text(link, color = RoyalBlue)
                        Button(onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("PPA CONNECT profile", link))
                            notice = "Profile link copied."
                        }) { Text("Copy link") }
                    }
                }
                "Share profile", "Invite people to connect" -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Share your PPA CONNECT profile")
                        Button(onClick = {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, "Connect with me on PPA CONNECT: https://ppaconnect.app/profile/$uid")
                            }
                            context.startActivity(android.content.Intent.createChooser(send, "Share profile"))
                        }) { Text("Share") }
                    }
                }
                "Search" -> ProfileSettingsInfo("Search", "Use the main PPA CONNECT search to find people and content.")
                "View as" -> ProfileSettingsInfo("Public profile preview", "Use your profile page to review the information currently visible to other users.")
                "Advertise" -> ProfileSettingsInfo("Advertise", "Ad creation, audience targeting and payment processing are not active yet. No ad campaign or charge will be created.")
                "Fan engagement" -> ProfileSettingsInfo("Fan engagement", "Audience insights and engagement tools will appear here when creator analytics are connected.")
                "Add highlights" -> ProfileSettingsInfo("Highlights", "Story highlights are not yet available in this profile settings section.")
                "Activity log" -> ProfileSettingsInfo("Activity log", "Your account activity log is not yet connected.")
                "Archive" -> ProfileSettingsInfo("Archive", "Archived posts and stories are not yet connected.")
                "Privacy Center" -> ProfileSettingsInfo("Privacy Center", "Review profile visibility and tagging controls in this section.")
                else -> ProfileSettingsInfo(page, descriptions[page] ?: "This feature is being prepared.")
            }
        }
        if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
    }
}


@Composable
private fun StoryArchiveScreen(uid: String, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var stories by remember(uid) { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var selectedStory by remember { mutableStateOf<Map<String, Any>?>(null) }
    var albumName by remember { mutableStateOf("My Highlights") }
    DisposableEffect(uid) {
        val reg = db.collection("stories").whereEqualTo("uid", uid).addSnapshotListener { snap, failure ->
            if (failure != null) { error = failure.localizedMessage ?: "Could not load story archive"; loading = false }
            else {
                stories = snap?.documents.orEmpty().mapNotNull { doc -> doc.data?.plus("id" to doc.id) }
                    .sortedByDescending { (it["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L }
                loading = false
            }
        }
        onDispose { reg.remove() }
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Story Archive", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error.isNotBlank() -> Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            stories.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Your past stories will appear here.") }
            else -> LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(4.dp)) {
                items(stories.size) { index ->
                    val story = stories[index]
                    val id = story["id"] as? String ?: return@items
                    val url = rememberSecureMediaUrl("story", id, story["storagePath"] as? String ?: "", story["mediaUrl"] as? String ?: "")
                    Box(Modifier.aspectRatio(0.72f).padding(3.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
                        AsyncImage(model = url, contentDescription = "Archived story", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        TextButton(onClick = { selectedStory = story; albumName = "My Highlights" },
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                            Text("Add highlight", color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    selectedStory?.let { story ->
        AlertDialog(
            onDismissRequest = { selectedStory = null },
            title = { Text("Add to Story Highlight") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter an album name. Stories with the same name appear together.")
                    OutlinedTextField(value = albumName, onValueChange = { albumName = it.take(40) },
                        label = { Text("Highlight album name") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = albumName.trim().ifBlank { "My Highlights" }
                    val storyId = story["id"] as? String ?: ""
                    val data = mapOf(
                        "storyId" to storyId, "uid" to uid, "albumName" to name,
                        "mediaUrl" to (story["mediaUrl"] as? String ?: ""),
                        "storagePath" to (story["storagePath"] as? String ?: ""),
                        "mediaType" to (story["mediaType"] as? String ?: "image"),
                        "createdAt" to (story["createdAt"] ?: com.google.firebase.firestore.FieldValue.serverTimestamp()),
                        "addedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    )
                    db.collection("users").document(uid).collection("storyHighlights").add(data)
                        .addOnFailureListener { error = it.localizedMessage ?: "Could not add highlight." }
                    selectedStory = null
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { selectedStory = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StoryHighlightsScreen(uid: String, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var stories by remember(uid) { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var selectedAlbum by remember { mutableStateOf("All") }
    DisposableEffect(uid) {
        val reg = db.collection("users").document(uid).collection("storyHighlights").addSnapshotListener { snap, failure ->
            if (failure != null) { error = failure.localizedMessage ?: "Could not load highlights"; loading = false }
            else { stories = snap?.documents.orEmpty().mapNotNull { it.data?.plus("id" to it.id) }; loading = false }
        }
        onDispose { reg.remove() }
    }
    val albums = remember(stories) { listOf("All") + stories.map { it["albumName"] as? String ?: "My Highlights" }.distinct().sorted() }
    val visible = if (selectedAlbum == "All") stories else stories.filter { (it["albumName"] as? String ?: "My Highlights") == selectedAlbum }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Story Highlights", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (!loading && stories.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(albums.size) { index ->
                    val album = albums[index]
                    val cover = stories.firstOrNull { (it["albumName"] as? String ?: "My Highlights") == album }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp).clickable { selectedAlbum = album }) {
                        Box(Modifier.size(62.dp).border(if (selectedAlbum == album) 2.dp else 1.dp,
                            if (selectedAlbum == album) RoyalBlue else MaterialTheme.colorScheme.outline, CircleShape)
                            .padding(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            if (cover != null) {
                                val coverId = cover["storyId"] as? String ?: ""
                                val coverUrl = rememberSecureMediaUrl("story", coverId, cover["storagePath"] as? String ?: "", cover["mediaUrl"] as? String ?: "")
                                AsyncImage(model = coverUrl, contentDescription = album, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else Icon(Icons.Default.Collections, contentDescription = null, modifier = Modifier.align(Alignment.Center))
                        }
                        Text(album, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error.isNotBlank() -> Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            stories.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No highlights yet. Add stories from Story Archive.") }
            else -> LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(4.dp)) {
                items(visible.size) { index ->
                    val story = visible[index]
                    val id = story["id"] as? String ?: return@items
                    val storyId = story["storyId"] as? String ?: id
                    val url = rememberSecureMediaUrl("story", storyId, story["storagePath"] as? String ?: "", story["mediaUrl"] as? String ?: "")
                    Box(Modifier.aspectRatio(0.72f).padding(3.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
                        AsyncImage(model = url, contentDescription = "Story highlight", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        IconButton(onClick = { db.collection("users").document(uid).collection("storyHighlights").document(id).delete() },
                            modifier = Modifier.align(Alignment.TopEnd).background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
                            Icon(Icons.Default.Close, contentDescription = "Remove highlight", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun SavedReelsLibraryScreen(uid: String, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var items by remember(uid) { mutableStateOf<List<FeedPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    DisposableEffect(uid) {
        val listener = db.collection("users").document(uid).collection("savedPosts")
            .addSnapshotListener { saved, failure ->
                if (failure != null) {
                    error = failure.localizedMessage ?: "Could not load saved reels."
                    loading = false
                } else {
                    val ids = saved?.documents.orEmpty().map { it.id }
                    if (ids.isEmpty()) { items = emptyList(); loading = false }
                    else {
                        val loaded = mutableListOf<FeedPost>()
                        var remaining = ids.size
                        ids.forEach { id ->
                            db.collection("posts").document(id).get().addOnSuccessListener { doc ->
                                if (doc.exists() && (doc.getString("postType") == "reel" || doc.getString("mediaType") == "video")) {
                                    loaded.add(FeedPost(doc.id, doc.getString("uid").orEmpty(),
                                        doc.getString("authorName") ?: "PPA CONNECT user", doc.getString("text").orEmpty(),
                                        doc.getTimestamp("createdAt")?.toDate(), doc.getString("mediaUrl").orEmpty(),
                                        doc.getString("mediaType").orEmpty(), doc.getString("postType").orEmpty(),
                                        doc.getString("storagePath").orEmpty(), thumbnailUrl = doc.getString("thumbnailUrl").orEmpty()))
                                }
                                remaining--
                                if (remaining == 0) { items = loaded.sortedByDescending { it.createdAt?.time ?: 0L }; loading = false }
                            }.addOnFailureListener {
                                remaining--
                                if (remaining == 0) { items = loaded; loading = false }
                                error = it.localizedMessage ?: "Could not load a saved reel."
                            }
                        }
                    }
                }
            }
        onDispose { listener.remove() }
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Saved Reels", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        when {
            loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error.isNotBlank() && items.isEmpty() -> Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            items.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.BookmarkBorder, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("No saved reels yet", modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(3.dp)) {
                items(count = items.size, key = { index -> items[index].id }) { index ->
                    val item = items[index]
                    val url = rememberSecureMediaUrl("reel", item.id, item.storagePath, item.thumbnailUrl.ifBlank { item.mediaUrl })
                    Box(Modifier.aspectRatio(0.72f).padding(2.dp).clip(RoundedCornerShape(5.dp)).background(Color.Black)) {
                        AsyncImage(model = url, contentDescription = item.text, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Icon(Icons.Default.PlayArrow, contentDescription = "Saved reel", tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun UserMemoriesScreen(uid: String, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    var photos by remember(uid) { mutableStateOf<List<FeedPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    DisposableEffect(uid) {
        val listener = db.collection("posts").whereEqualTo("uid", uid)
            .whereEqualTo("mediaType", "image").addSnapshotListener { snapshot, failure ->
                if (failure != null) {
                    error = failure.localizedMessage ?: "Could not load memories."
                    loading = false
                } else {
                    photos = snapshot?.documents.orEmpty().map { doc ->
                        FeedPost(doc.id, uid, doc.getString("authorName") ?: "You", doc.getString("text").orEmpty(),
                            doc.getTimestamp("createdAt")?.toDate(), doc.getString("mediaUrl").orEmpty(), "image",
                            doc.getString("postType").orEmpty(), doc.getString("storagePath").orEmpty(),
                            thumbnailUrl = doc.getString("thumbnailUrl").orEmpty())
                    }.filter { it.mediaUrl.isNotBlank() || it.storagePath.isNotBlank() }
                        .sortedByDescending { it.createdAt?.time ?: 0L }
                    loading = false
                }
            }
        onDispose { listener.remove() }
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Column {
                Text("Memories", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Your past photos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error.isNotBlank() && photos.isEmpty() -> Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            photos.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Your old photos will appear here", modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(3.dp)) {
                items(count = photos.size, key = { index -> photos[index].id }) { index ->
                    val photo = photos[index]
                    val url = rememberSecureMediaUrl("post", photo.id, photo.storagePath, photo.thumbnailUrl.ifBlank { photo.mediaUrl })
                    AsyncImage(model = url, contentDescription = photo.text, modifier = Modifier.aspectRatio(1f).padding(2.dp).clip(RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
                }
            }
        }
    }
}

@Composable
private fun ProfileSettingsInfo(title: String, message: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
