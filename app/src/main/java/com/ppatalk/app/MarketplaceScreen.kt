package com.ppatalk.app

import android.net.Uri
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.functions.FirebaseFunctions
import com.razorpay.Checkout
import org.json.JSONObject
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID

private data class MarketplaceProduct(
    val id: String, val title: String, val description: String, val price: Double,
    val category: String, val condition: String, val stock: Long, val location: String,
    val sellerId: String, val sellerName: String, val sellerPhoto: String, val images: List<String>,
    val fulfillmentOptions: List<String>
)

private data class MarketplaceCartItem(val product: MarketplaceProduct, val fulfillmentMethod: String)

private val marketplaceCategories = listOf("All", "Electronics", "Fashion", "Home", "Books", "Vehicles", "Food", "Services", "Other")
private val marketplaceFulfillmentOptions = listOf("Seller Delivery", "Self Pickup", "Local Meet-up")

@Composable
fun MarketplaceScreen(
    uid: String,
    modifier: Modifier = Modifier,
    onOpenChat: (String, String) -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    var products by remember { mutableStateOf<List<MarketplaceProduct>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var selected by remember { mutableStateOf<MarketplaceProduct?>(null) }
    var showSell by remember { mutableStateOf(false) }
    var showCart by remember { mutableStateOf(false) }
    var cart by remember { mutableStateOf<List<MarketplaceCartItem>>(emptyList()) }
    var checkoutLoading by remember { mutableStateOf(false) }
    var checkoutError by remember { mutableStateOf("") }
    var snackbar by remember { mutableStateOf("") }
    val context = LocalContext.current
    val hostActivity = context as? Activity

    DisposableEffect(uid) {
        val registration: ListenerRegistration = db.collection("listings")
            .whereEqualTo("status", "active")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    loadError = error.localizedMessage ?: "Marketplace load nahi hua. Firestore rules check karein."
                    loading = false
                } else if (snapshot != null) {
                    products = snapshot.documents.mapNotNull { d ->
                        val price = d.getDouble("price") ?: d.getLong("price")?.toDouble() ?: return@mapNotNull null
                        MarketplaceProduct(
                            id = d.id, title = d.getString("title") ?: "Untitled item",
                            description = d.getString("description") ?: "", price = price,
                            category = d.getString("category") ?: "Other", condition = d.getString("condition") ?: "Used",
                            stock = d.getLong("stock") ?: 0L, location = d.getString("location") ?: "",
                            sellerId = d.getString("sellerId") ?: "", sellerName = d.getString("sellerName") ?: "PPA CONNECT seller",
                            sellerPhoto = d.getString("sellerPhoto") ?: "",
                            images = (d.get("images") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                            fulfillmentOptions = (d.get("fulfillmentOptions") as? List<*>)?.filterIsInstance<String>()
                                ?.filter { it in marketplaceFulfillmentOptions } ?: emptyList()
                        )
                    }.sortedByDescending { p -> snapshot.documents.firstOrNull { it.id == p.id }?.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
                    loadError = ""
                    loading = false
                }
            }
        onDispose { registration.remove() }
    }

    val visible = products.filter { p ->
        (category == "All" || p.category.equals(category, true)) &&
            (query.isBlank() || p.title.contains(query, true) || p.description.contains(query, true) ||
                p.sellerName.contains(query, true) || p.location.contains(query, true))
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Marketplace", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                Text("Discover • Buy • Sell", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { snackbar = "Order history screen is not available yet. Payment records are stored securely." }) {
                Icon(Icons.Default.ReceiptLong, contentDescription = "Orders")
            }
            BadgedBox(badge = { if (cart.isNotEmpty()) Badge { Text("${cart.size}") } }) {
                IconButton(onClick = { showCart = true }) { Icon(Icons.Default.ShoppingCart, contentDescription = "Cart") }
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true, shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Search products, sellers, locations") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(marketplaceCategories) { c -> FilterChip(category == c, { category = c }, label = { Text(c) }) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (query.isBlank() && category == "All") "Explore listings" else "Search results",
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("${visible.size} items", color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium)
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            loadError.isNotBlank() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Marketplace is not available", fontWeight = FontWeight.Bold)
                    Text(loadError, color = MaterialTheme.colorScheme.error)
                }
            }
            visible.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(76.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.ShoppingBag, null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Text(if (query.isBlank()) "No products yet" else "No matching products",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(if (query.isBlank()) "Be the first to list something in PPA CONNECT." else "Try another product, seller or location.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (query.isNotBlank() || category != "All") OutlinedButton(onClick = { query = ""; category = "All" }) { Text("Clear filters") }
                    Button(onClick = { showSell = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Sell your first item") }
                }
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2), modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visible, key = { it.id }) { product ->
                    Card(onClick = { selected = product }, shape = RoundedCornerShape(16.dp)) {
                        Column {
                            if (product.images.firstOrNull().isNullOrBlank()) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Inventory2, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else AsyncImage(product.images.first(), product.title, Modifier.fillMaxWidth().aspectRatio(1f), contentScale = ContentScale.Crop)
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(product.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                Text("₹${String.format("%,.0f", product.price)}", color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                                if (product.location.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LocationOn, null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(product.location, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("By ${product.sellerName}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        ExtendedFloatingActionButton(onClick = { showSell = true }, modifier = Modifier.padding(16.dp),
            icon = { Icon(Icons.Default.Add, null) }, text = { Text("Sell") })
    }

    selected?.let { p ->
        var selectedFulfillment by remember(p.id) {
            mutableStateOf(p.fulfillmentOptions.firstOrNull() ?: "Contact seller")
        }
        Dialog(onDismissRequest = { selected = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(14.dp), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Product details", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { selected = null }) { Icon(Icons.Default.ArrowBack, "Close") }
                    }
                    if (p.images.isNotEmpty()) AsyncImage(p.images.first(), p.title, Modifier.fillMaxWidth().heightIn(max = 280.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                    Text(p.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("₹${String.format("%,.0f", p.price)}", style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
                    Text("${p.condition} • ${p.category} • ${p.stock} available")
                    if (p.location.isNotBlank()) Text("Location: ${p.location}")
                    Text("Choose delivery or pickup", fontWeight = FontWeight.SemiBold)
                    if (p.fulfillmentOptions.isEmpty()) {
                        Text("Legacy listing: contact the seller to agree on delivery or pickup.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(p.fulfillmentOptions) { method ->
                                FilterChip(selected = selectedFulfillment == method,
                                    onClick = { selectedFulfillment = method }, label = { Text(method) })
                            }
                        }
                    }
                    Text("PPA CONNECT does not provide delivery. Buyer and seller arrange handover directly.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(p.description)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (p.sellerPhoto.isNotBlank()) AsyncImage(p.sellerPhoto, p.sellerName, Modifier.size(42.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(p.sellerName, fontWeight = FontWeight.Bold)
                            Text("Seller", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (p.sellerId == uid) {
                        Text("This is your listing.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = {
                            FirebaseFirestore.getInstance().collection("listings").document(p.id).update("status", "removed")
                            selected = null
                        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.DeleteOutline, null); Text("Remove listing") }
                    } else {
                        Button(
                            enabled = p.fulfillmentOptions.isNotEmpty(),
                            onClick = {
                                cart = (cart.filterNot { it.product.id == p.id } +
                                    MarketplaceCartItem(p, selectedFulfillment))
                                snackbar = "Added to cart with $selectedFulfillment"
                                selected = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Icon(Icons.Default.ShoppingCart, null); Text("Add to cart") }
                        if (p.fulfillmentOptions.isEmpty()) {
                            Text("Contact the seller to agree on handover. This older listing cannot use test checkout yet.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { selected = null; onOpenChat(p.sellerId, p.sellerName) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Chat with seller")
                        }
                        Text("Razorpay Test Checkout is available from Cart. No real money is collected in Test Mode.",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showCart) {
        Dialog(onDismissRequest = { showCart = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(14.dp), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Your cart", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { showCart = false }) { Icon(Icons.Default.ArrowBack, "Close") }
                    }
                    if (cart.isEmpty()) Text("Your cart is empty.") else {
                        cart.forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(item.product.images.firstOrNull(), item.product.title, Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(item.product.title, fontWeight = FontWeight.SemiBold)
                                    Text("₹${String.format("%,.0f", item.product.price)}")
                                    Text(item.fulfillmentMethod, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { cart = cart.filterNot { it.product.id == item.product.id } }) { Icon(Icons.Default.DeleteOutline, "Remove") }
                            }
                        }
                        Text("Total: ₹${String.format("%,.0f", cart.sumOf { it.product.price })}", fontWeight = FontWeight.Bold)
                        Text("PPA CONNECT does not arrange delivery. The buyer and seller coordinate the selected handover method.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        if (cart.size > 1) {
                            Text("For this test checkout, place one seller listing at a time. Multi-seller split checkout will be added after seller payout onboarding.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        if (checkoutError.isNotBlank()) Text(checkoutError, color = MaterialTheme.colorScheme.error)
                        Button(
                            onClick = {
                                val item = cart.singleOrNull() ?: return@Button
                                if (hostActivity == null) {
                                    checkoutError = "Payment checkout could not open from this screen."
                                } else {
                                    checkoutLoading = true
                                    checkoutError = ""
                                    FirebaseFunctions.getInstance("asia-south1")
                                        .getHttpsCallable("createMarketplacePaymentOrder")
                                        .call(mapOf(
                                            "listingId" to item.product.id,
                                            "fulfillmentMethod" to item.fulfillmentMethod
                                        ))
                                        .addOnSuccessListener { result ->
                                            checkoutLoading = false
                                            val payload = result.data as? Map<*, *>
                                            val keyId = payload?.get("keyId")?.toString().orEmpty()
                                            val razorpayOrderId = payload?.get("razorpayOrderId")?.toString().orEmpty()
                                            val amount = (payload?.get("amount") as? Number)?.toInt()
                                            if (!keyId.startsWith("rzp_test_") || razorpayOrderId.isBlank() || amount == null || amount <= 0) {
                                                checkoutError = "Test checkout configuration is incomplete. No payment was started."
                                            } else {
                                                try {
                                                    val options = JSONObject().apply {
                                                        put("name", "PPA CONNECT")
                                                        put("description", item.product.title.take(120))
                                                        put("order_id", razorpayOrderId)
                                                        put("amount", amount)
                                                        put("currency", "INR")
                                                        put("theme.color", "#2457D6")
                                                        put("retry", JSONObject().apply {
                                                            put("enabled", true)
                                                            put("max_count", 2)
                                                        })
                                                        val user = FirebaseAuth.getInstance().currentUser
                                                        val prefill = JSONObject()
                                                        user?.email?.let { prefill.put("email", it) }
                                                        user?.phoneNumber?.let { prefill.put("contact", it) }
                                                        if (prefill.length() > 0) put("prefill", prefill)
                                                    }
                                                    Checkout().apply { setKeyID(keyId) }.open(hostActivity, options)
                                                } catch (error: Exception) {
                                                    android.util.Log.e("PpaMarketplacePayment", "Could not open Razorpay test checkout", error)
                                                    checkoutError = error.localizedMessage ?: "Could not open test checkout."
                                                }
                                            }
                                        }
                                        .addOnFailureListener { error ->
                                            checkoutLoading = false
                                            checkoutError = error.localizedMessage ?: "Secure test checkout is not configured yet."
                                        }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = cart.size == 1 && !checkoutLoading
                        ) {
                            if (checkoutLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("Pay securely (Test Mode)")
                        }
                        Text("Test payments only. No real money is collected. Delivery or pickup is arranged directly by buyer and seller.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if (showSell) MarketplaceSellDialog(uid = uid, onDismiss = { showSell = false }, onPublished = {
        showSell = false; snackbar = "Your listing has been published."
    })
    if (snackbar.isNotBlank()) {
        LaunchedEffect(snackbar) { kotlinx.coroutines.delay(2600); snackbar = "" }
        Snackbar(Modifier.padding(12.dp), action = { TextButton(onClick = { snackbar = "" }) { Text("OK") } }) { Text(snackbar) }
    }
}

@Composable
private fun MarketplaceSellDialog(uid: String, onDismiss: () -> Unit, onPublished: () -> Unit) {
    val db = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("1") }
    var location by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other") }
    var condition by remember { mutableStateOf("New") }
    var fulfillmentOptions by remember { mutableStateOf(setOf("Seller Delivery", "Self Pickup", "Local Meet-up")) }
    var photos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var publishing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { photos = it }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(12.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Create listing", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, "Close") }
                }
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Add product photos (${photos.size}/5)")
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(photos) { uri -> AsyncImage(uri, null, Modifier.size(76.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Product name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(description, { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(price, { price = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Price (₹)") },
                        modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(stock, { stock = it.filter(Char::isDigit) }, label = { Text("Stock") },
                        modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
                OutlinedTextField(location, { location = it }, label = { Text("City / Location") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("Category", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(marketplaceCategories.drop(1)) { c -> FilterChip(category == c, { category = c }, label = { Text(c) }) }
                }
                Text("Condition", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("New", "Used").forEach { c -> FilterChip(condition == c, { condition = c }, label = { Text(c) }) }
                }
                Text("How can buyers receive this item?", fontWeight = FontWeight.SemiBold)
                Text("PPA CONNECT will not arrange or provide delivery.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                marketplaceFulfillmentOptions.forEach { method ->
                    Row(Modifier.fillMaxWidth().clickable {
                        fulfillmentOptions = if (method in fulfillmentOptions) fulfillmentOptions - method else fulfillmentOptions + method
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = method in fulfillmentOptions, onCheckedChange = { checked ->
                            fulfillmentOptions = if (checked) fulfillmentOptions + method else fulfillmentOptions - method
                        })
                        Text(method)
                    }
                }
                if (fulfillmentOptions.isEmpty()) Text("Choose at least one handover option.", color = MaterialTheme.colorScheme.error)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                Button(enabled = !publishing && title.isNotBlank() && (price.toDoubleOrNull() ?: 0.0) > 0 &&
                    (stock.toLongOrNull() ?: 0L) > 0 && photos.isNotEmpty() && fulfillmentOptions.isNotEmpty(),
                    onClick = {
                        publishing = true; error = ""
                        val storage = FirebaseStorage.getInstance()
                        val uploadTasks = photos.map { uri ->
                            val ref = storage.reference.child("listings/$uid/${UUID.randomUUID()}.jpg")
                            ref.putFile(uri).continueWithTask { task ->
                                if (!task.isSuccessful) throw (task.exception ?: IllegalStateException("Photo upload failed"))
                                ref.downloadUrl
                            }
                        }
                        Tasks.whenAllSuccess<Uri>(uploadTasks).addOnSuccessListener { urls ->
                            val user = auth.currentUser
                            val listing = hashMapOf<String, Any>(
                                "sellerId" to uid, "sellerName" to (user?.displayName ?: "PPA CONNECT user"),
                                "sellerPhoto" to (user?.photoUrl?.toString() ?: ""),
                                "title" to title.trim(), "description" to description.trim(),
                                "price" to (price.toDoubleOrNull() ?: 0.0), "stock" to (stock.toLongOrNull() ?: 1L),
                                "category" to category, "condition" to condition, "location" to location.trim(),
                                "images" to urls.map { it.toString() },
                                "fulfillmentOptions" to fulfillmentOptions.toList(),
                                "status" to "active",
                                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                            )
                            db.collection("listings").add(listing).addOnSuccessListener { onPublished() }
                                .addOnFailureListener { publishing = false; error = it.localizedMessage ?: "Listing save failed" }
                        }.addOnFailureListener { publishing = false; error = it.localizedMessage ?: "Photo upload failed" }
                    }, modifier = Modifier.fillMaxWidth()) {
                    if (publishing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Publish listing")
                }
            }
        }
    }
}
