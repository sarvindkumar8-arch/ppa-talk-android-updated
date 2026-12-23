package com.ppatalk.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import com.google.firebase.functions.FirebaseFunctions

@Composable
internal fun LiveArenaAdminReportsScreen() {
    val functions = remember { FirebaseFunctions.getInstance("asia-south1") }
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
    var status by remember { mutableStateOf("open") }
    var reports by remember { mutableStateOf<List<Map<*, *>>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var busyReportId by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var selectedReport by remember { mutableStateOf<Map<*, *>?>(null) }
    var reviewNote by remember { mutableStateOf("") }

    var refreshRequestId by remember { mutableStateOf(0) }

    fun refresh() {
        val requestedStatus = status
        refreshRequestId += 1
        val requestId = refreshRequestId
        loading = true
        message = ""
        functions.getHttpsCallable("listLiveArenaReports").call(hashMapOf("status" to requestedStatus))
            .addOnSuccessListener { result ->
                if (requestId != refreshRequestId) return@addOnSuccessListener
                val data = result.data as? Map<*, *>
                reports = (data?.get("reports") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
                loading = false
            }
            .addOnFailureListener { error ->
                if (requestId != refreshRequestId) return@addOnFailureListener
                loading = false
                message = error.localizedMessage ?: "Could not load reports. Admin access may be required."
            }
    }

    fun review(report: Map<*, *>, newStatus: String) {
        if (busyReportId.isNotBlank()) return
        val id = report["reportId"] as? String ?: return
        busyReportId = id
        message = ""
        functions.getHttpsCallable("reviewLiveArenaReport")
            .call(hashMapOf("reportId" to id, "status" to newStatus, "reviewNote" to reviewNote.trim()))
            .addOnSuccessListener {
                busyReportId = ""
                selectedReport = null
                refresh()
            }
            .addOnFailureListener { error ->
                busyReportId = ""
                message = error.localizedMessage ?: "Could not update report."
            }
    }

    LaunchedEffect(status, isAppForeground) {
        if (isAppForeground) {
            refresh()
            while (true) {
                delay(30_000)
                if (isAppForeground && !loading) refresh()
            }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Live Arena Reports", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Review user and chat reports. Access is restricted to authorized PPA administrators.",
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("open", "resolved", "dismissed", "all").forEach { value ->
                FilterChip(selected = status == value, onClick = { status = value },
                    label = { Text(value.replaceFirstChar { it.uppercase() }) })
            }
        }
        Button(onClick = { refresh() }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
            Text(if (loading) "Loading reports…" else "Refresh reports")
        }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
        if (loading && reports.isEmpty()) CircularProgressIndicator()
        if (!loading && reports.isEmpty() && message.isBlank()) Text("No reports found for this filter.")
        reports.forEach { report ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(report["reason"] as? String ?: "Other", fontWeight = FontWeight.Bold)
                    Text("Status: " + (report["status"] as? String ?: "open"))
                    (report["createdAt"] as? Number)?.toLong()?.takeIf { it > 0L }?.let { timestamp ->
                        val formatted = remember(timestamp) {
                            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(timestamp))
                        }
                        Text("Reported: $formatted", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Room: " + (report["roomId"] as? String ?: "Unavailable"), style = MaterialTheme.typography.bodySmall)
                    Text("Reporter: " + (report["reporterUid"] as? String ?: "Unavailable"), style = MaterialTheme.typography.bodySmall)
                    Text("Reported user: " + (report["targetUid"] as? String ?: "Unavailable"), style = MaterialTheme.typography.bodySmall)
                    (report["messageText"] as? String)?.takeIf { it.isNotBlank() }?.let { Text("Reported message: $it") }
                    (report["details"] as? String)?.takeIf { it.isNotBlank() }?.let { Text("Details: $it") }
                    (report["reviewNote"] as? String)?.takeIf { it.isNotBlank() }?.let {
                        Text("Review note: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    if (report["status"] == "open") {
                        Button(onClick = { selectedReport = report; reviewNote = "" },
                            enabled = busyReportId.isBlank(), modifier = Modifier.fillMaxWidth()) {
                            Text("Review report")
                        }
                    }
                }
            }
        }
    }

    selectedReport?.let { report ->
        AlertDialog(
            onDismissRequest = { if (busyReportId.isBlank()) selectedReport = null },
            title = { Text("Review report") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reason: " + (report["reason"] as? String ?: "Other"))
                    Text("Reported user: " + (report["targetUid"] as? String ?: "Unavailable"))
                    OutlinedTextField(value = reviewNote, onValueChange = { reviewNote = it.take(500) },
                        label = { Text("Review note (optional)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(enabled = busyReportId.isBlank(), onClick = { review(report, "resolved") }) { Text("Resolve") }
                    TextButton(enabled = busyReportId.isBlank(), onClick = { review(report, "dismissed") }) { Text("Dismiss") }
                }
            },
            dismissButton = {
                TextButton(enabled = busyReportId.isBlank(), onClick = { selectedReport = null }) { Text("Cancel") }
            }
        )
    }
}
