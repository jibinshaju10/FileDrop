package com.filedrop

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
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.core.content.ContextCompat
import com.filedrop.ui.theme.FileDropTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FileDropTheme {
                FileDropApp()
            }
        }
    }
}

private enum class ScreenState { IDLE, SELECTED, SHARING }

/** Keeps content readable on tablets, foldables and in landscape. */
private val MaxContentWidth = 600.dp

private val MaxQrSize = 264.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileDropApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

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
        snackbarHostState.currentSnackbarData?.dismiss()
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

    fun removeFile(file: SharedFile) {
        SharedFileStore.removeFile(file.id)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "File removed",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                SharedFileStore.addFiles(listOf(file))
            }
        }
    }

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text("FileDrop") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            when (screenState) {
                ScreenState.IDLE -> Unit
                ScreenState.SELECTED -> ActionBar {
                    OutlinedButton(
                        onClick = { launchPicker() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        ButtonContent(Icons.Filled.Add, "Add more")
                    }
                    Button(
                        onClick = { beginSharing() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        ButtonContent(Icons.Filled.WifiTethering, "Start share")
                    }
                }
                ScreenState.SHARING -> ActionBar {
                    Button(
                        onClick = { stopSharing() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        ButtonContent(Icons.Filled.Stop, "Stop sharing")
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        AnimatedContent(
            targetState = screenState,
            transitionSpec = {
                (fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 16 }) togetherWith
                    fadeOut(tween(150))
            },
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            label = "screen"
        ) { state ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                when (state) {
                    ScreenState.IDLE -> IdleScreen(onPickFiles = { launchPicker() })
                    ScreenState.SELECTED -> FilesSelectedScreen(
                        files = files,
                        onRemove = { removeFile(it) }
                    )
                    ScreenState.SHARING -> SharingScreen(
                        serverUrl = serverUrl,
                        fileCount = files.size,
                        remainingSeconds = remainingSeconds,
                        connectedClients = connectedClients
                    )
                }
            }
        }
    }
}

/** Bottom bar that keeps each screen's main actions within thumb reach. */
@Composable
private fun ActionBar(content: @Composable RowScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = MaxContentWidth)
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
private fun ButtonContent(icon: ImageVector, label: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label)
}

@Composable
private fun CircleIcon(icon: ImageVector, containerColor: Color, contentColor: Color) {
    Box(
        modifier = Modifier
            .size(96.dp)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(48.dp))
    }
}

private fun fileCountLabel(count: Int) = if (count == 1) "1 file" else "$count files"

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
    Column(
        modifier = Modifier
            .widthIn(max = MaxContentWidth)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircleIcon(
            icon = Icons.Filled.WifiTethering,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Spacer(Modifier.height(24.dp))
        Text(
            "Share files over Wi-Fi",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Nearby devices scan a QR code and download in their browser. No app or internet needed.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onPickFiles, modifier = Modifier.heightIn(min = 48.dp)) {
            ButtonContent(Icons.Filled.Add, "Add files to share")
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Screen: Files selected
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilesSelectedScreen(files: List<SharedFile>, onRemove: (SharedFile) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .widthIn(max = MaxContentWidth)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "header") {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Text(
                    "${fileCountLabel(files.size)} ready",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "${Utils.formatFileSize(files.sumOf { it.size })} in total",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(files, key = { it.id }) { file ->
            FileRow(
                file = file,
                onRemove = { onRemove(file) },
                modifier = Modifier.animateItemPlacement()
            )
        }
    }
}

private fun iconFor(kind: FileKind): ImageVector = when (kind) {
    FileKind.IMAGE -> Icons.Outlined.Image
    FileKind.AUDIO -> Icons.Outlined.MusicNote
    FileKind.VIDEO -> Icons.Outlined.Movie
    FileKind.DOCUMENT -> Icons.Outlined.Description
    FileKind.ARCHIVE -> Icons.Outlined.FolderZip
    FileKind.OTHER -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

@Composable
private fun FileRow(file: SharedFile, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var thumbnailBitmap by remember(file.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file.uri) {
        if (file.mimeType.startsWith("image/")) {
            thumbnailBitmap = withContext(Dispatchers.IO) {
                Utils.loadThumbnail(context, file.uri, 200, 200)
            }
        }
    }

    Card(
        onClick = {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(file.uri, file.mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnailBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        iconFor(Utils.fileKindFor(file.mimeType, file.name)),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    file.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    Utils.formatFileSize(file.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Remove ${file.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
    fileCount: Int,
    remainingSeconds: Int,
    connectedClients: List<ConnectedClient>
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (serverUrl != null && maxWidth > maxHeight) {
            // Landscape: keep the whole QR code visible, with the details scrolling beside it.
            val qrSize = min(MaxQrSize, maxHeight - 16.dp)
            Row(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QrCodeCard(serverUrl, Modifier.size(qrSize))
                SharingColumn(Modifier.weight(1f)) {
                    SharingStatus(fileCount, remainingSeconds)
                    LinkSection(serverUrl)
                    ConnectedDevices(connectedClients)
                }
            }
        } else {
            SharingColumn(Modifier.widthIn(max = MaxContentWidth).padding(horizontal = 16.dp)) {
                if (serverUrl != null) {
                    SharingStatus(fileCount, remainingSeconds)
                    QrCodeCard(
                        serverUrl,
                        Modifier.widthIn(max = MaxQrSize).fillMaxWidth().aspectRatio(1f)
                    )
                    LinkSection(serverUrl)
                    ConnectedDevices(connectedClients)
                } else {
                    NoNetworkMessage()
                    AutoStopText(remainingSeconds)
                }
            }
        }
    }
}

@Composable
private fun SharingColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun SharingStatus(fileCount: Int, remainingSeconds: Int) {
    LiveIndicator()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Sharing ${fileCountLabel(fileCount)}",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        AutoStopText(remainingSeconds)
    }
}

@Composable
private fun LinkSection(url: String) {
    Text(
        "Scan with a device on the same Wi-Fi or your hotspot, or open this link:",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    LinkCard(url)
}

@Composable
private fun AutoStopText(remainingSeconds: Int) {
    Text(
        String.format(
            Locale.getDefault(), "Stops automatically in %02d:%02d",
            remainingSeconds / 60, remainingSeconds % 60
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun LinkCard(url: String) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                url,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    clipboardManager.setText(AnnotatedString(url))
                    copied = true
                }
            ) {
                Icon(
                    if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                    contentDescription = if (copied) "Link copied" else "Copy link",
                    tint = if (copied) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun NoNetworkMessage() {
    val context = LocalContext.current
    Column(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircleIcon(
            icon = Icons.Filled.WifiOff,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
        Spacer(Modifier.height(24.dp))
        Text(
            "No Wi-Fi or hotspot",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Turn on your hotspot or connect to Wi-Fi so nearby devices can reach this phone. " +
                "The link appears here automatically. FileDrop never shares over mobile data.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { openHotspotSettings(context) },
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            ButtonContent(Icons.Filled.WifiTethering, "Turn on Hotspot")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { openWifiSettings(context) },
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            ButtonContent(Icons.Filled.Wifi, "Connect to Wi-Fi")
        }
    }
}

@Composable
private fun ConnectedDevices(clients: List<ConnectedClient>) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (clients.isEmpty()) "Waiting for connections…" else "Connected devices (${clients.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            clients.forEach { client ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Devices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(client.ip, style = MaterialTheme.typography.bodyLarge)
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
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary)
            )
            Spacer(Modifier.width(8.dp))
            Text("Live", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Always dark-on-white, even in dark mode, because many scanners can't read inverted codes. */
@Composable
private fun QrCodeCard(url: String, modifier: Modifier = Modifier) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.Default) { QrUtils.generateQrBitmap(url, 800) }
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.White,
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "QR code for the share link",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            } else {
                CircularProgressIndicator()
            }
        }
    }
}
