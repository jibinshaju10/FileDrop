package com.example.filedrop

import kotlin.math.ln
import kotlin.math.pow

/** Small formatting helpers shared by the Compose UI and the served web page. */
object Utils {

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(0, units.size - 1)
        return if (digitGroups == 0) {
            "$bytes B"
        } else {
            val value = bytes / 1024.0.pow(digitGroups.toDouble())
            String.format("%.1f %s", value, units[digitGroups])
        }
    }

    fun fileIconFor(mimeType: String, name: String): String {
        val lower = name.lowercase()
        return when {
            mimeType.startsWith("image/") -> "🖼" // 🖼
            mimeType.startsWith("audio/") -> "🎵" // 🎵
            mimeType.startsWith("video/") -> "🎬" // 🎬
            mimeType == "application/pdf" || lower.endsWith(".pdf") -> "📄" // 📄
            mimeType.contains("zip") || lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".7z") -> "🗜" // 🗜
            mimeType.startsWith("text/") -> "📝" // 📝
            else -> "📁" // 📁
        }
    }
}
