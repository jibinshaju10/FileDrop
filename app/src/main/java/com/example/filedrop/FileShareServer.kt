package com.example.filedrop

import android.content.Context
import android.os.Build
import fi.iki.elonen.NanoHTTPD
import java.io.IOException
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The embedded server the phone runs while sharing. Every route is namespaced under a random
 * [token] (see PLAN.md section 9 - Security) so a stranger who is merely on the same Wi-Fi
 * cannot guess the URL; the token only ever leaves the phone via the QR code / copy-link button.
 */
class FileShareServer(
    private val context: Context,
    port: Int,
    private val token: String,
    private val onClientConnected: (ConnectedClient) -> Unit
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        val path = session.uri.trim('/')
        if (!path.startsWith(token)) {
            return notFound()
        }

        val remoteIp = try {
            session.remoteIpAddress ?: "unknown"
        } catch (_: Exception) {
            "unknown"
        }
        onClientConnected(ConnectedClient(ip = remoteIp, userAgent = session.headers["user-agent"] ?: ""))

        val rest = path.removePrefix(token).trim('/')
        return when {
            rest.isEmpty() -> serveIndex()
            rest == "download-all" -> serveAllAsZip()
            rest.startsWith("files/") -> serveFile(session, rest.removePrefix("files/"))
            else -> notFound()
        }
    }

    private fun notFound(): Response =
        newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")

    private fun serveIndex(): Response {
        val files = SharedFileStore.files.value
        val html = WebUi.buildIndexHtml(files, deviceLabel())
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
    }

    private fun deviceLabel(): String = Build.MODEL ?: "a phone"

    private fun serveFile(session: IHTTPSession, id: String): Response {
        val file = SharedFileStore.files.value.find { it.id == id }
            ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "File no longer shared")

        return try {
            val resolver = context.contentResolver
            val totalLength = file.size

            var startFrom = 0L
            var endAt = if (totalLength > 0) totalLength - 1 else -1L
            var isPartial = false

            val rangeHeader = session.headers["range"]
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                isPartial = true
                val parts = rangeHeader.removePrefix("bytes=").split("-")
                startFrom = parts.getOrNull(0)?.toLongOrNull() ?: 0L
                val endPart = parts.getOrNull(1)
                if (!endPart.isNullOrEmpty()) {
                    endPart.toLongOrNull()?.let { endAt = it }
                }
            }
            if (totalLength > 0 && endAt > totalLength - 1) endAt = totalLength - 1

            val inputStream = resolver.openInputStream(file.uri)
                ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Unable to open file")
            if (startFrom > 0) inputStream.skip(startFrom)

            val mime = file.mimeType.ifBlank { "application/octet-stream" }
            val safeName = file.name.replace("\"", "'")

            val response = if (totalLength > 0) {
                val contentLength = endAt - startFrom + 1
                val status = if (isPartial) Response.Status.PARTIAL_CONTENT else Response.Status.OK
                newFixedLengthResponse(status, mime, inputStream, contentLength).also {
                    if (isPartial) it.addHeader("Content-Range", "bytes $startFrom-$endAt/$totalLength")
                }
            } else {
                newChunkedResponse(Response.Status.OK, mime, inputStream)
            }
            response.addHeader("Accept-Ranges", "bytes")
            response.addHeader("Content-Disposition", "attachment; filename=\"$safeName\"")
            response
        } catch (_: IOException) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Error reading file")
        }
    }

    /** Streams every currently-shared file into one .zip, built on the fly — nothing touches disk. */
    private fun serveAllAsZip(): Response {
        val files = SharedFileStore.files.value
        if (files.isEmpty()) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Nothing to download")
        }
        val pipedOut = PipedOutputStream()
        val pipedIn = PipedInputStream(pipedOut, 64 * 1024)

        Thread {
            try {
                ZipOutputStream(pipedOut).use { zip ->
                    val usedNames = HashSet<String>()
                    for (f in files) {
                        try {
                            context.contentResolver.openInputStream(f.uri)?.use { input ->
                                var entryName = f.name
                                var suffix = 1
                                while (!usedNames.add(entryName)) {
                                    entryName = "${f.name}(${suffix++})"
                                }
                                zip.putNextEntry(ZipEntry(entryName))
                                input.copyTo(zip)
                                zip.closeEntry()
                            }
                        } catch (_: IOException) {
                            // Skip a file that failed to open/read; keep zipping the rest.
                        }
                    }
                }
            } catch (_: IOException) {
                // Reader likely disconnected mid-stream; nothing more to do.
            } finally {
                try { pipedOut.close() } catch (_: IOException) { }
            }
        }.start()

        val response = newChunkedResponse(Response.Status.OK, "application/zip", pipedIn)
        response.addHeader("Content-Disposition", "attachment; filename=\"FileDrop.zip\"")
        return response
    }
}
