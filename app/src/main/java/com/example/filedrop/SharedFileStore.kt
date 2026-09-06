package com.example.filedrop

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A file the user has picked to share.
 *
 * [uri] is a Storage Access Framework content:// Uri — we never copy the bytes,
 * the HTTP server streams straight out of it via ContentResolver.
 */
data class SharedFile(
    val id: String,
    val uri: Uri,
    val name: String,
    val size: Long,
    val mimeType: String
)

/** A device that has hit the server at least once during the current share session. */
data class ConnectedClient(
    val ip: String,
    val userAgent: String = "",
    val firstSeenMillis: Long = System.currentTimeMillis()
)

/**
 * Process-wide singleton holding the files currently offered for download and the list of
 * devices that have connected. Both the Compose UI and [FileShareServer] (running inside
 * [ShareService], possibly on a background thread) read/write this — StateFlow gives safe,
 * observable, thread-safe access without needing a database or a bound-service round trip.
 */
object SharedFileStore {

    private val _files = MutableStateFlow<List<SharedFile>>(emptyList())
    val files: StateFlow<List<SharedFile>> = _files.asStateFlow()

    private val _connectedClients = MutableStateFlow<List<ConnectedClient>>(emptyList())
    val connectedClients: StateFlow<List<ConnectedClient>> = _connectedClients.asStateFlow()

    fun addFiles(newFiles: List<SharedFile>) {
        val existingUris = _files.value.map { it.uri }.toSet()
        _files.value = _files.value + newFiles.filter { it.uri !in existingUris }
    }

    fun removeFile(id: String) {
        _files.value = _files.value.filterNot { it.id == id }
    }

    fun clearFiles() {
        _files.value = emptyList()
    }

    /** Called from the server's request thread whenever a device fetches the index or a file. */
    fun onClientConnected(client: ConnectedClient) {
        val current = _connectedClients.value
        if (current.none { it.ip == client.ip }) {
            _connectedClients.value = current + client
        }
    }

    fun clearClients() {
        _connectedClients.value = emptyList()
    }
}
