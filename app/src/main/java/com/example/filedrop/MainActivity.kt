package com.example.filedrop

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.filedrop.ui.theme.FileDropTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FileDropTheme {
                FileDropApp()
            }
        }
    }
}

private enum class ScreenState { IDLE, SELECTED, SHARING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileDropApp() {
    val context = LocalContext.current

    val files by SharedFileStore.files.collectAsState()
    val connectedClients by SharedFileStore.connectedClients.collectAsState()
    val isSharing by ShareService.isRunning.collectAsState()
    val serverUrl by ShareService.serverUrl.collectAsState()
    val remainingSeconds by ShareService.remainingSeconds.collectAsState()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* if denied, the foreground service still runs, it just won't show a heads-up */ }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            addPickedFiles(context, uris)
        }
    }

    val screenState = when {
        isSharing -> ScreenState.SHARING
        files.isNotEmpty() -> ScreenState.SELECTED
        else -> ScreenState.IDLE
    }

    fun launchPicker() {
        filePickerLauncher.launch(arrayOf("*/*"))
    }

    fun beginSharing() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val intent = Intent(context, ShareService::class.java).apply {
            action = ShareService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopSharing() {
        val intent = Intent(context, ShareService::class.java).apply {
            action = ShareService.ACTION_STOP
        }
        context.startService(intent)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FileDrop", fontWeight = FontWeight.Bold) },
                actions = {
                    AnimatedVisibility(visible = isSharing) {
                        OutlinedButton(onClick = { stopSharing() }) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AnimatedContent(
                targetState = screenState,
                transitionSpec = {
                    (fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 8 }) togetherWith
                        fadeOut(tween(150))
                },
                label = "screen"
            ) { state ->
                when (state) {
                    ScreenState.IDLE -> IdleScreen(onPickFiles = { launchPicker() })
                    ScreenState.SELECTED -> FilesSelectedScreen(
                        files = files,
                        onAddMore = { launchPicker() },
                        onRemove = { id -> SharedFileStore.removeFile(id) },
                        onStartShare = { beginSharing() }
                    )
                    ScreenState.SHARING -> SharingScreen(
                        serverUrl = serverUrl,
                        remainingSeconds = remainingSeconds,
                        connectedClients = connectedClients
                    )
                }
            }
        }
    }
}

/** Reads picked SAF Uris' metadata off the main thread and publishes them to the store. */
private fun addPickedFiles(context: Context, uris: List<android.net.Uri>) {
    for (uri in uris) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some providers (rare) don't support persistable grants; the Uri still
            // works for as long as this process is alive, which covers a normal share.
        }

        var name = uri.lastPathSegment ?: "file"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"

        SharedFileStore.addFiles(
            listOf(SharedFile(id = UUID.randomUUID().toString(), uri = uri, name = name, size = size, mimeType = mime))
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Screen: Idle
// ---------------------------------------------------------------------------------------------

@Composable
private fun IdleScreen(onPickFiles: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(160.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale, alpha = glowAlpha)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Icon(
                imageVector = Icons.Filled.Wifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(80.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale)
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Pick files and share them with anyone on your Wi-Fi",
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 16.sp
        )
        Spacer(Modifier.height(32.dp))
        FilledTonalButton(
            onClick = onPickFiles,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.height(50.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add files to share", fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Screen: Files selected
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilesSelectedScreen(
    files: List<SharedFile>,
    onAddMore: () -> Unit,
    onRemove: (String) -> Unit,
    onStartShare: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = files.size,
            transitionSpec = {
                (fadeIn(tween(200)) + slideInVertically(tween(200)) { -it / 2 }) togetherWith
                    (fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 2 })
            },
            label = "fileCountHeader"
        ) { count ->
            Text(
                text = if (count == 1) "1 file ready" else "$count files ready",
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(files, key = { it.id }) { file ->
                val index = files.indexOf(file)
                AnimatedFileRow(file = file, index = index, onRemove = { onRemove(file.id) })
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onAddMore,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add more")
            }
            Button(
                onClick = onStartShare,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Start share")
            }
        }
    }
}

@Composable
private fun AnimatedFileRow(file: SharedFile, index: Int, onRemove: () -> Unit) {
    var visible by remember(file.id) { mutableStateOf(false) }
    var removing by remember(file.id) { mutableStateOf(false) }
    val context = LocalContext.current
    var thumbnailBitmap by remember(file.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file.id) {
        delay((index * 80L).coerceAtMost(480L))
        visible = true
    }

    LaunchedEffect(file.uri) {
        if (file.mimeType.startsWith("image/")) {
            thumbnailBitmap = withContext(Dispatchers.IO) {
                Utils.loadThumbnail(context, file.uri, 200, 200)
            }
        }
    }

    AnimatedVisibility(
        visible = visible && !removing,
        enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 3 },
        exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 3 }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(file.uri, file.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {}
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnailBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = file.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(Utils.fileIconFor(file.mimeType, file.name), fontSize = 24.sp)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    file.name,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    Utils.formatFileSize(file.size),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { removing = true }) {
                Icon(Icons.Filled.Close, contentDescription = "Remove")
            }
        }
    }

    LaunchedEffect(removing) {
        if (removing) {
            delay(200)
            onRemove()
        }
    }
}

/**
 * Jumps straight to the "Hotspot & tethering" settings screen so the user can turn on their
 * personal hotspot without hunting through Settings. `ACTION_TETHER_SETTINGS` isn't a public
 * SDK constant, but its action string is honored by AOSP and most OEM Settings apps; if a
 * device doesn't handle it, fall back one step at a time to something that will.
 */
private fun openHotspotSettings(context: Context) {
    val attempts = listOf(
        "android.settings.TETHER_SETTINGS",
        Settings.ACTION_WIRELESS_SETTINGS,
        Settings.ACTION_WIFI_SETTINGS
    )
    for (action in attempts) {
        try {
            context.startActivity(Intent(action))
            return
        } catch (_: Exception) {
            // Try the next, less-specific screen.
        }
    }
}

private fun openWifiSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        } catch (_: Exception) {}
    }
}

// ---------------------------------------------------------------------------------------------
// Screen: Sharing active
// ---------------------------------------------------------------------------------------------

@Composable
private fun SharingScreen(
    serverUrl: String?,
    remainingSeconds: Int,
    connectedClients: List<ConnectedClient>
) {
    val clipboardManager: ClipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        LiveIndicator()
        Spacer(Modifier.height(20.dp))

        if (serverUrl != null) {
            QrCodeCard(serverUrl)
            Spacer(Modifier.height(20.dp))
            Text(
                serverUrl,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    clipboardManager.setText(AnnotatedString(serverUrl))
                    copied = true
                },
                shape = RoundedCornerShape(14.dp),
                colors = if (copied) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (copied) "Copied!" else "Copy link")
            }
            LaunchedEffect(copied) {
                if (copied) {
                    delay(1500)
                    copied = false
                }
            }
        } else {
            val context = LocalContext.current
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "No Wi-Fi found. Connect to a Wi-Fi network, or turn on your phone's " +
                        "personal hotspot so nearby devices can connect to it instead. " +
                        "FileDrop never shares over mobile data.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { openHotspotSettings(context) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Turn on Hotspot")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { openWifiSettings(context) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Or connect to Wi-Fi instead")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "This screen updates automatically once one of them is on.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        val minutes = remainingSeconds / 60
        val seconds = remainingSeconds % 60
        Text(
            String.format("Auto-stop in %02d:%02d", minutes, seconds),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))
        androidx.compose.material3.HorizontalDivider()
        Spacer(Modifier.height(16.dp))

        AnimatedContent(targetState = connectedClients.isEmpty(), label = "clients") { empty ->
            if (empty) {
                Text(
                    "Waiting for connections…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Connected devices",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        connectedClients.forEach { client ->
                            var clientVisible by remember(client.ip) { mutableStateOf(false) }
                            LaunchedEffect(client.ip) { clientVisible = true }
                            AnimatedVisibility(
                                visible = clientVisible,
                                enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 2 }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondary)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        client.ip,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "live-dot")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveAlpha"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer(alpha = alpha)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondary)
        )
        Spacer(Modifier.width(8.dp))
        Text("LIVE", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
private fun QrCodeCard(url: String) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.Default) { QrUtils.generateQrBitmap(url, 800) }
        visible = true
    }

    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 200f),
        label = "qrScale"
    )

    Box(
        modifier = Modifier
            .size(260.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale, alpha = scale)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        bitmap?.let {
            androidx.compose.foundation.Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "QR code for $url",
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
