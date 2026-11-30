package com.example.printlink

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.printlink.discovery.DiscoveredReceiver
import com.example.printlink.discovery.ReceiverDiscoveryClient
import com.example.printlink.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val localNetworkPermission = "android.permission.ACCESS_LOCAL_NETWORK"
    private val maxFileSize = 10_000_000L
    private val preferences by lazy { getSharedPreferences("printlink_settings", MODE_PRIVATE) }

    private fun needsNetworkPermission(): Boolean =
        Build.VERSION.SDK_INT >= 37 && applicationInfo.targetSdkVersion >= 37 &&
            checkSelfPermission(localNetworkPermission) != PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = isSystemInDarkTheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            var ipAddress by rememberSaveable {
                mutableStateOf(preferences.getString("receiver_ip", "").orEmpty())
            }
            var connectionStatus by remember { mutableStateOf("Not checked") }
            var pendingPermissionHost by rememberSaveable { mutableStateOf<String?>(null) }
            var isConnecting by remember { mutableStateOf(pendingPermissionHost != null) }
            var selectedUri by rememberSaveable { mutableStateOf<String?>(null) }
            var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
            var selectedSize by rememberSaveable { mutableStateOf<Long?>(null) }
            var showConnectionDetails by rememberSaveable { mutableStateOf(false) }
            var showAdvancedSettings by rememberSaveable {
                mutableStateOf(false)
            }

            var pendingDiscovery by rememberSaveable {
                mutableStateOf(false)
            }

            var isDiscovering by remember {
                mutableStateOf(pendingDiscovery)
            }

            var discoveryMessage by remember {
                mutableStateOf("Find a receiver on your local Wi-Fi network.")
            }

            var discoveredReceivers by remember {
                mutableStateOf<List<DiscoveredReceiver>>(emptyList())
            }

            var selectedReceiverName by rememberSaveable {
                mutableStateOf<String?>(null)
            }

            val discoveryClient = remember {
                ReceiverDiscoveryClient(applicationContext)
            }            

            // Keep the same activity-scoped ViewModel and transfer state contract.
            val transferVm: TransferViewModel = viewModel()
            val transferState by transferVm.uiState.collectAsStateWithLifecycle()
            val isSending = transferState.isSending
            val validIp = isValidIpv4(ipAddress.trim())
            val controlsBusy = isSending || isConnecting || isDiscovering

            // A connection check is short-lived and independent of a document upload.
            // If rotation cancels a check, show Not checked rather than stale Connecting.
            LaunchedEffect(Unit) {
                if (!isConnecting && connectionStatus == "Connecting...") {
                    connectionStatus = "Not checked"
                }
            }

            fun testConnection(host: String) {
                isConnecting = true
                connectionStatus = "Connecting..."
                showConnectionDetails = false
                lifecycleScope.launch {
                    val result = withContext(Dispatchers.IO) { pingReceiver(host) }
                    connectionStatus = if (ipAddress.trim() == host) result else "Not checked"
                    isConnecting = false
                }
            }

            fun selectReceiver(receiver: DiscoveredReceiver) {

                selectedReceiverName = receiver.name

                ipAddress = receiver.ipAddress

                preferences.edit()
                    .putString("receiver_ip", receiver.ipAddress)
                    .apply()

                connectionStatus = "Not checked"

                showConnectionDetails = false

                testConnection(receiver.ipAddress)
            }

            fun findReceivers() {

                isDiscovering = true

                discoveredReceivers = emptyList()

                selectedReceiverName = null

                connectionStatus = "Not checked"

                showConnectionDetails = false

                discoveryMessage = "Searching for PrintLink receivers..."

                lifecycleScope.launch {

                    try {

                        val receivers =
                            discoveryClient.discoverReceivers()

                        discoveredReceivers = receivers

                        discoveryMessage = when (receivers.size) {
                            0 -> "No receivers found. Check your Wi-Fi or use Advanced Connection Settings."
                            1 -> "1 receiver found."
                            else -> "${receivers.size} receivers found."
                        }

                        if (receivers.size == 1) {
                            selectReceiver(receivers.first())
                        }

                    } catch (e: CancellationException) {

                        throw e

                    } catch (e: Exception) {

                        discoveryMessage =
                            "Discovery failed: ${e.message ?: "Unknown error"}"

                    } finally {

                        isDiscovering = false
                    }
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->

                val shouldDiscover = pendingDiscovery

                val host = pendingPermissionHost

                pendingDiscovery = false

                pendingPermissionHost = null

                if (shouldDiscover) {

                    if (granted) {

                        findReceivers()

                    } else {

                        isDiscovering = false

                        discoveryMessage =
                            "Local network permission denied. Grant access and try again."
                    }

                } else {

                    if (
                        granted &&
                        host != null &&
                        ipAddress.trim() == host
                    ) {

                        testConnection(host)

                    } else {

                        connectionStatus =
                            if (granted) {
                                "Not checked"
                            } else {
                                "Local network permission denied"
                            }

                        isConnecting = false
                    }
                }
            }

            val documentPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null && !transferVm.uiState.value.isSending) {
                    selectedUri = null
                    selectedName = null
                    selectedSize = null
                    transferVm.beginDocumentSelection()
                    try {
                        val (name, size) = getDocumentInfo(uri)
                        selectedName = name
                        selectedSize = size
                        val allowed = name.endsWith(".pdf", true) || name.endsWith(".docx", true)
                        when {
                            !allowed -> transferVm.setStatus("Only PDF and DOCX are allowed")
                            size != null && size > maxFileSize -> transferVm.setStatus("File exceeds the 10 MB limit")
                            size == 0L -> transferVm.setStatus("File is empty")
                            name.toByteArray(Charsets.UTF_8).size !in 1..200 ->
                                transferVm.setStatus("Filename is too long")
                            else -> {
                                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                selectedUri = uri.toString()
                                transferVm.setStatus(if (size == null)
                                    "Selected; size will be checked before sending" else "Document ready for transfer")
                            }
                        }
                    } catch (e: Exception) {
                        selectedUri = null
                        transferVm.setStatus("Unable to open file: ${e.message ?: e.javaClass.simpleName}")
                    }
                }
            }

            PrintLinkTheme(darkTheme = dark) {
                val c = LocalDeskColors.current
                Surface(modifier = Modifier.fillMaxSize(), color = c.canvas, contentColor = c.ink) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                    ) {
                        BrandHeader()
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            DeskCard("CONNECTION", "Find Receiver") {
                            Text(
                                "Find available PrintLink receivers on your local Wi-Fi network.",
                                color = c.secondary,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            DeskButton(
                                text = if (isDiscovering) {
                                    "Searching..."
                                } else {
                                    "Find Receivers"
                                },
                                enabled = !controlsBusy,
                                onClick = {
                                    if (needsNetworkPermission()) {

                                        pendingDiscovery = true

                                        isDiscovering = true

                                        permissionLauncher.launch(localNetworkPermission)

                                    } else {

                                        findReceivers()
                                    }
                                }
                            )

                            if (isDiscovering) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Text(
                                discoveryMessage,
                                color = c.secondary,
                                style = MaterialTheme.typography.bodySmall
                            )

                            if (discoveredReceivers.isNotEmpty()) {

                                Text(
                                    "AVAILABLE RECEIVERS",
                                    color = c.secondary,
                                    style = MaterialTheme.typography.labelMedium
                                )

                                discoveredReceivers.forEach { receiver ->

                                    val selected =
                                        ipAddress == receiver.ipAddress &&
                                        selectedReceiverName == receiver.name

                                    val connected =
                                        selected &&
                                        connectionStatus.startsWith("Server says:")

                                    val duplicateName =
                                        discoveredReceivers.count {
                                            it.name == receiver.name
                                        } > 1

                                    OutlinedButton(
                                        onClick = {
                                            selectReceiver(receiver)
                                        },
                                        enabled = !controlsBusy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (connected) c.success else c.border
                                        )
                                    ) {

                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement =
                                                Arrangement.spacedBy(4.dp)
                                        ) {

                                            Text(
                                                receiver.name,
                                                fontWeight = FontWeight.SemiBold
                                            )

                                            Text(
                                                when {
                                                    connected -> "Connected"
                                                    selected && isConnecting -> "Connecting..."
                                                    else -> "Tap to connect"
                                                },
                                                color = if (connected) {
                                                    c.success
                                                } else {
                                                    c.secondary
                                                },
                                                style = MaterialTheme.typography.bodySmall
                                            )

                                            if (duplicateName) {
                                                Text(
                                                    receiver.endpoint,
                                                    color = c.secondary,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = c.border)

                            TextButton(
                                enabled = !controlsBusy,
                                onClick = {
                                    showAdvancedSettings = !showAdvancedSettings
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (showAdvancedSettings) {
                                        "Hide Advanced Connection Settings"
                                    } else {
                                        "Advanced Connection Settings"
                                    }
                                )
                            }

                            if (showAdvancedSettings) {

                                Text(
                                    "Manually enter the IPv4 address shown on the Windows Receiver.",
                                    color = c.secondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )

                                ReceiverAddressFields(
                                    ipAddress,
                                    !controlsBusy
                                ) { value ->

                                    ipAddress = value

                                    selectedReceiverName = null

                                    connectionStatus = "Not checked"

                                    showConnectionDetails = false
                                }

                                DeskButton(
                                    text = if (isConnecting) {
                                        "Testing connection..."
                                    } else {
                                        "Test Connection"
                                    },
                                    enabled = !controlsBusy,
                                    onClick = {

                                        val host = ipAddress.trim()

                                        if (!isValidIpv4(host)) {

                                            connectionStatus =
                                                "Enter a valid IPv4 address"

                                        } else {

                                            preferences.edit()
                                                .putString("receiver_ip", host)
                                                .apply()

                                            if (needsNetworkPermission()) {

                                                pendingPermissionHost = host

                                                isConnecting = true

                                                connectionStatus = "Connecting..."

                                                permissionLauncher.launch(
                                                    localNetworkPermission
                                                )

                                            } else {

                                                testConnection(host)
                                            }
                                        }
                                    }
                                )
                            }

                                val reachable = connectionStatus.startsWith("Server says:")
                                val failed = connectionStatus.startsWith("Connection failed:") ||
                                    connectionStatus.startsWith("Receiver error:") ||
                                    connectionStatus == "Local network permission denied"
                                val invalid = connectionStatus == "Enter a valid IPv4 address"
                                val title = when {
                                    reachable -> "Receiver reachable"
                                    connectionStatus == "Local network permission denied" -> "Local network permission denied"
                                    failed -> "Receiver unreachable"
                                    connectionStatus == "Connecting..." -> "Checking receiver..."
                                    connectionStatus == "Not connected" || connectionStatus == "Not checked" -> "Receiver not checked"
                                    else -> connectionStatus
                                }
                                StatusPanel(
                                    title = title,
                                    details = when {
                                        reachable -> "Last connection check successful"
                                        connectionStatus == "Local network permission denied" -> "Grant local network access, then test again."
                                        failed -> "Check the IP address and make sure Windows is listening."
                                        invalid -> "Example: 192.168.1.105"
                                        else -> null
                                    },
                                    foreground = when { reachable -> c.success; failed || invalid -> c.danger; else -> c.secondary },
                                    background = when { reachable -> c.successContainer; failed || invalid -> c.dangerContainer; else -> c.inset }
                                )
                                if (failed) {
                                    TextButton(onClick = { showConnectionDetails = !showConnectionDetails },
                                        modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text(if (showConnectionDetails) "Hide technical details" else "Show technical details")
                                    }
                                    if (showConnectionDetails) Text(connectionStatus, color = c.secondary,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            DeskCard("DOCUMENT", "Select File") {
                                OutlinedButton(
                                    enabled = !controlsBusy,
                                    onClick = {
                                        documentPicker.launch(arrayOf("application/pdf",
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, c.border)
                                ) { Text("Choose Document") }
                                DocumentPreview(selectedName, selectedSize, selectedUri != null)
                                DeskPill("PDF & DOCX · 10 MB maximum", c.inset, c.secondary)
                            }

                            DeskCard("TRANSFER", "Send Document") {
                                DeskButton(
                                    text = if (isSending) "Sending..." else "Send Document",
                                    enabled = validIp &&
                                        connectionStatus.startsWith("Server says:") &&
                                        selectedUri != null &&
                                        selectedName != null &&
                                        !controlsBusy,
                                    onClick = {
                                        val host = ipAddress.trim()
                                        val uriText = selectedUri
                                        val name = selectedName
                                        when {
                                            !isValidIpv4(host) -> transferVm.setStatus("Enter a valid IPv4 address")
                                            uriText == null || name == null -> transferVm.setStatus("Choose a document first")
                                            needsNetworkPermission() -> transferVm.setStatus("Tap Test Connection first to grant network permission")
                                            else -> {
                                                preferences.edit().putString("receiver_ip", host).apply()
                                                transferVm.startTransfer(
                                                    resolver = applicationContext.contentResolver,
                                                    host = host, uri = Uri.parse(uriText), fileName = name
                                                )
                                            }
                                        }
                                    }
                                )
                                TransferFeedback(transferState, selectedName, selectedUri != null, validIp)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun getDocumentInfo(uri: Uri): Pair<String, Long?> {
        var name = uri.lastPathSegment ?: "Unknown"
        var size: Long? = null
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
            }
        }
        return Pair(name, size)
    }

    // Exact existing PLK1 connection-test frame, now on Dispatchers.IO.
    private fun pingReceiver(host: String): String = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, 5050), 5000)
            socket.soTimeout = 15000
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            output.write("PLK1".toByteArray(Charsets.US_ASCII))
            output.writeByte(1)
            output.flush()
            val (success, message) = readReceiverStatus(socket)
            if (success) "Server says: $message" else "Receiver error: $message"
        }
    } catch (e: Exception) {
        "Connection failed: ${e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName}"
    }

    private fun readReceiverStatus(socket: Socket): Pair<Boolean, String> {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val statusCode = input.readUnsignedByte()
        val messageLength = input.readUnsignedShort()
        require(statusCode == 0 || statusCode == 1) { "Invalid receiver status" }
        require(messageLength in 1..512) { "Invalid receiver message" }
        val bytes = ByteArray(messageLength)
        input.readFully(bytes)
        return Pair(statusCode == 1, String(bytes, Charsets.UTF_8))
    }
}

private fun isValidIpv4(value: String): Boolean {
    val parts = value.split('.')
    return parts.size == 4 && parts.all { part ->
        part.isNotEmpty() && part.length <= 3 && part.all { it in '0'..'9' } &&
            (part.length == 1 || part[0] != '0') && (part.toIntOrNull() ?: -1) in 0..255
    }
}

@Composable
private fun BrandHeader() {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(
            0f to PrintLinkDeepBlue, 0.78f to PrintLinkBlue, 1f to PrintLinkAzure
        )).padding(18.dp)
    ) {
        val compact = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.25f
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(12.dp), color = HeaderWhite,
                    modifier = Modifier.size(46.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_printlink_cloud), contentDescription = null,
                            tint = PrintLinkBlue, modifier = Modifier.size(28.dp))
                    }
                }
                Text("PrintLink", color = HeaderWhite, style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f))
                if (!compact) DeskPill("SENDER", HeaderWhite, PrintLinkDeepBlue)
            }
            if (compact) DeskPill("SENDER", HeaderWhite, PrintLinkDeepBlue)
            Text("ACICSTANCE Corner · Offline Document Desk", color = HeaderWhite,
                style = MaterialTheme.typography.bodyMedium)
            DeskPill("Local network only", PrintLinkDeepBlue, HeaderWhite)
        }
    }
}

@Composable
private fun DeskCard(eyebrow: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalDeskColors.current
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = c.card, contentColor = c.ink, border = BorderStroke(1.dp, c.border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(eyebrow, color = c.primary, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold)
                Text(title, style = MaterialTheme.typography.titleLarge, color = c.ink)
            }
            content()
        }
    }
}

@Composable
private fun DeskPill(text: String, background: Color, foreground: Color) {
    Surface(shape = RoundedCornerShape(12.dp), color = background, contentColor = foreground) {
        Text(text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium, color = foreground)
    }
}

@Composable
private fun DeskButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalDeskColors.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp), interactionSource = interactions,
        colors = ButtonDefaults.buttonColors(containerColor = if (pressed) c.pressed else c.primary,
            contentColor = c.onPrimary, disabledContainerColor = c.inset, disabledContentColor = c.secondary)) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ReceiverAddressFields(address: String, enabled: Boolean, onChange: (String) -> Unit) {
    val c = LocalDeskColors.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 270.dp || LocalDensity.current.fontScale > 1.25f
        val addressField: @Composable (Modifier) -> Unit = { modifier ->
            OutlinedTextField(value = address, onValueChange = onChange,
                enabled = enabled, singleLine = true, modifier = modifier,
                label = { Text("Local IPv4", style = MaterialTheme.typography.bodySmall) },
                placeholder = { Text("192.168.1.105", style = MaterialTheme.typography.bodySmall) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.inset, unfocusedContainerColor = c.inset,
                    disabledContainerColor = c.inset, focusedBorderColor = c.primary,
                    unfocusedBorderColor = c.border, disabledBorderColor = c.border,
                    focusedTextColor = c.ink, unfocusedTextColor = c.ink, disabledTextColor = c.secondary,
                    focusedLabelColor = c.primary, unfocusedLabelColor = c.secondary,
                    cursorColor = c.primary
                ))
        }
        val portBadge: @Composable () -> Unit = {
            Surface(shape = RoundedCornerShape(12.dp), color = c.inset,
                border = BorderStroke(1.dp, c.border)) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("PORT", style = MaterialTheme.typography.labelMedium, color = c.secondary)
                    Text("5050", style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                        color = c.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                addressField(Modifier.fillMaxWidth())
                portBadge()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                addressField(Modifier.weight(1f))
                portBadge()
            }
        }
    }
}

@Composable
private fun DocumentPreview(name: String?, size: Long?, eligible: Boolean) {
    val c = LocalDeskColors.current
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = c.inset,
        contentColor = c.ink, border = BorderStroke(1.dp, c.border)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (name == null) {
                Text("No document selected", color = c.secondary, style = MaterialTheme.typography.bodyMedium)
            } else {
                val type = when {
                    name.endsWith(".pdf", true) -> "PDF"
                    name.endsWith(".docx", true) -> "DOCX"
                    else -> "Unsupported"
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DeskPill(type, if (type == "DOCX") c.docxContainer else c.dangerContainer,
                        if (type == "DOCX") c.docx else c.danger)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(size?.let { String.format(Locale.US, "%.2f MB", it / 1_000_000.0) } ?: "Unknown size",
                            color = c.secondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(when { !eligible -> "Document not eligible for transfer"; size == null -> "Size will be checked before sending"; else -> "Ready for transfer" },
                    style = MaterialTheme.typography.labelMedium, color = if (eligible) c.success else c.danger)
            }
        }
    }
}

@Composable
private fun StatusPanel(title: String, details: String?, foreground: Color, background: Color) {
    val c = LocalDeskColors.current
    Surface(Modifier.fillMaxWidth(), color = background, contentColor = c.ink, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = foreground)
            if (!details.isNullOrBlank()) Text(details, style = MaterialTheme.typography.bodySmall, color = c.ink)
        }
    }
}

@Composable
private fun TransferFeedback(state: TransferUiState, selectedName: String?, eligible: Boolean, validIp: Boolean) {
    val c = LocalDeskColors.current
    val status = state.status
    val success = status.startsWith("Transfer successful!")
    val rejection = status.startsWith("Transfer rejected:")
    val failure = status.startsWith("Transfer failed:")
    val uncertain = status.startsWith("Transfer status uncertain.")
    val verifying = state.isSending && status.startsWith("File data sent.")
    when {
        state.isSending -> {
            Text(if (verifying) "Waiting for Windows verification" else status,
                style = MaterialTheme.typography.titleSmall, color = c.ink)
            if (verifying) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.primary, trackColor = c.track)
            else LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth(),
                color = c.primary, trackColor = c.track)
            Text(if (verifying) "${state.progress}% of file bytes written. Waiting for receiver confirmation..." else "${state.progress}% of file bytes written",
                color = c.secondary, style = MaterialTheme.typography.bodySmall)
        }
        success || rejection || failure || uncertain -> {
            val prefix = when { success -> "Transfer successful!"; rejection -> "Transfer rejected:";
                failure -> "Transfer failed:"; else -> "Transfer status uncertain." }
            val title = when { success -> "Document received"; rejection -> "Document rejected";
                failure -> "Transfer failed"; else -> "Confirmation not received" }
            StatusPanel(title, status.removePrefix(prefix).trim(),
                when { success -> c.success; uncertain -> c.warning; else -> c.danger },
                when { success -> c.successContainer; uncertain -> c.warningContainer; else -> c.dangerContainer })
        }
        status.startsWith("Unable to open file") || status.startsWith("Tap Test Connection") ||
            (selectedName != null && !eligible && status != "No document selected") ->
            StatusPanel("Document not ready", status, c.danger, c.dangerContainer)
        else -> {
            val hint = when {
                !eligible -> "Choose a supported document to begin."
                !validIp -> "Enter a valid receiver IPv4 address."
                else -> "Ready to send."
            }
            Text(hint, color = c.secondary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
