package com.rinwave.sakuro.core.designsystem

fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "$hours:${minutes.pad()}:${seconds.pad()}"
    } else {
        "$minutes:${seconds.pad()}"
    }
}

private fun Long.pad(): String = toString().padStart(2, '0')

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "${((bytes.toDouble() / (1L shl 30)) * 10).toLong() / 10.0} GB"
    bytes >= 1L shl 20 -> "${bytes / (1L shl 20)} MB"
    bytes > 0 -> "${bytes / (1L shl 10)} KB"
    else -> ""
}

/** An offset with an explicit sign: "+50", "−50" (a true minus), "0". */
fun formatSigned(value: Int): String = when {
    value > 0 -> "+$value"
    value < 0 -> "−${-value}"
    else -> "0"
}
