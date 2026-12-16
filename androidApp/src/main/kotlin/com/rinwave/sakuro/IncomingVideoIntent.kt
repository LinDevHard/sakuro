package com.rinwave.sakuro

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.rinwave.sakuro.core.model.StreamFormat
import com.rinwave.sakuro.core.model.StreamUrl
import com.rinwave.sakuro.core.ui.incomingStreamFormat
import com.rinwave.sakuro.core.ui.incomingVideoUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The activity retains the sender's transient grant; persistence is optional. */
internal fun ComponentActivity.handleIncomingVideo(
    intent: Intent,
    openVideo: (String, String, StreamFormat?) -> Unit,
): Job? {
    if (intent.action !in playbackActions) return null
    val uri = runCatching { intent.playbackUri() }.getOrNull()
    if (uri == null) {
        Toast.makeText(this, R.string.incoming_video_unsupported, Toast.LENGTH_LONG).show()
        return null
    }
    return lifecycleScope.launch {
        val title = withContext(Dispatchers.IO) {
            if (uri.scheme == "content") {
                if (intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0 &&
                    intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0
                ) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                runCatching {
                    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                }.getOrNull()
            } else if (StreamUrl.isRemote(uri.toString())) {
                (StreamUrl.parse(uri.toString()) as? StreamUrl.ParseResult.Valid)?.url?.title
            } else {
                uri.lastPathSegment
            }
        }
        openVideo(
            uri.toString(),
            title?.takeIf { it.isNotBlank() } ?: getString(R.string.incoming_video_title),
            incomingStreamFormat(intent.type),
        )
    }
}

private val playbackActions = setOf(Intent.ACTION_VIEW, Intent.ACTION_SEND, Intent.ACTION_PROCESS_TEXT)

private fun Intent.playbackUri(): Uri? {
    val clip = clipData?.takeIf { it.itemCount == 1 }?.getItemAt(0)
    val stream = if (action == Intent.ACTION_SEND) {
        IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java) ?: clip?.uri
    } else {
        null
    }
    val text = when (action) {
        Intent.ACTION_SEND -> getCharSequenceExtra(Intent.EXTRA_TEXT) ?: clip?.text
        Intent.ACTION_PROCESS_TEXT -> getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
        else -> null
    }
    return incomingVideoUri(action, type, dataString, stream?.toString(), text?.toString())?.let(Uri::parse)
}
