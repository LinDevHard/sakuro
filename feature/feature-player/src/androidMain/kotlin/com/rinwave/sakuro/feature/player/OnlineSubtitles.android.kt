package com.rinwave.sakuro.feature.player

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Captions
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserRound
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroAlertDialog
import com.rinwave.sakuro.core.designsystem.SakuroCard
import com.rinwave.sakuro.core.designsystem.SakuroChip
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDialog
import com.rinwave.sakuro.core.designsystem.SakuroNotice
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSkeleton
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SettingsDetailScaffold
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.online_account
import com.rinwave.sakuro.feature.player.resources.online_all
import com.rinwave.sakuro.feature.player.resources.online_cached
import com.rinwave.sakuro.feature.player.resources.online_cancel
import com.rinwave.sakuro.feature.player.resources.online_confirm
import com.rinwave.sakuro.feature.player.resources.online_connect
import com.rinwave.sakuro.feature.player.resources.online_connection
import com.rinwave.sakuro.feature.player.resources.online_denied
import com.rinwave.sakuro.feature.player.resources.online_download_error
import com.rinwave.sakuro.feature.player.resources.online_empty
import com.rinwave.sakuro.feature.player.resources.online_failed
import com.rinwave.sakuro.feature.player.resources.online_getkey
import com.rinwave.sakuro.feature.player.resources.online_hint
import com.rinwave.sakuro.feature.player.resources.online_human
import com.rinwave.sakuro.feature.player.resources.online_key
import com.rinwave.sakuro.feature.player.resources.online_key_hint
import com.rinwave.sakuro.feature.player.resources.online_limit
import com.rinwave.sakuro.feature.player.resources.online_loading
import com.rinwave.sakuro.feature.player.resources.online_login
import com.rinwave.sakuro.feature.player.resources.online_logout
import com.rinwave.sakuro.feature.player.resources.online_open
import com.rinwave.sakuro.feature.player.resources.online_optional
import com.rinwave.sakuro.feature.player.resources.online_password
import com.rinwave.sakuro.feature.player.resources.online_problem
import com.rinwave.sakuro.feature.player.resources.online_query
import com.rinwave.sakuro.feature.player.resources.online_remaining
import com.rinwave.sakuro.feature.player.resources.online_remove
import com.rinwave.sakuro.feature.player.resources.online_results
import com.rinwave.sakuro.feature.player.resources.online_retry
import com.rinwave.sakuro.feature.player.resources.online_save
import com.rinwave.sakuro.feature.player.resources.online_saved
import com.rinwave.sakuro.feature.player.resources.online_sdh
import com.rinwave.sakuro.feature.player.resources.online_settings
import com.rinwave.sakuro.feature.player.resources.online_setup
import com.rinwave.sakuro.feature.player.resources.online_signed
import com.rinwave.sakuro.feature.player.resources.online_title
import com.rinwave.sakuro.feature.player.resources.online_user
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

@Composable
internal actual fun OnlineSubtitles(component: PlayerComponent) {
    var open by remember(component) { mutableStateOf(false) }
    Surface(
        onClick = { open = true },
        shape = MaterialTheme.shapes.medium,
        color = SakuroColors.AccentLavender.copy(alpha = 0.14f),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = SakuroSize.touchTarget)
                .padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            Icon(Lucide.Search, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.AccentSakura)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.online_open), style = MaterialTheme.typography.labelLarge)
                Quota()
            }
            Icon(Lucide.ChevronRight, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.TextMuted)
        }
    }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    if (open) {
        SubtitleScreens(component, attach = { subtitle ->
            val engine = component.engine
            val previous = engine.state.value.tracks.filter { it.external && it.selected }
            engine.addExternalSubtitle(subtitle)
            scope.launch {
                val attached = withTimeoutOrNull(5000) {
                    engine.state.first { state ->
                        state.tracks.any { it.external && it.selected && it !in previous }
                    }
                }
                if (attached != null) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        }) { open = false }
    }
}

@Composable
public actual fun rememberOpenSubtitlesSettings(): (() -> Unit)? {
    var open by remember { mutableStateOf(false) }
    if (open) SubtitleScreens(null) { open = false }
    return { open = true }
}

@Composable
private fun SubtitleScreens(
    component: PlayerComponent?,
    attach: ((ExternalSubtitle) -> Unit)? = null,
    close: () -> Unit,
) {
    val context = LocalContext.current
    val storage = remember(context) { File(context.noBackupFilesDir, "opensubtitles-key") }
    val prefs = remember(context) { context.getSharedPreferences("opensubtitles", 0) }
    var language by remember {
        mutableStateOf(
            selectedLanguage(
                prefs.getString("language", null),
                component?.subtitlePreferences?.value?.preferredLanguage,
                Locale.getDefault().toLanguageTag(),
            ),
        )
    }
    val selectLanguage: (String) -> Unit = {
        language = it
        prefs.edit().putString("language", it).apply()
    }
    var key by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(storage, pending) {
        val update = pending
        try {
            key = withContext(Dispatchers.IO) {
                when {
                    update == null -> if (storage.isFile) storage.readText() else ""
                    update.isEmpty() -> {
                        if (storage.exists() && !storage.delete()) throw IOException()
                        ""
                    }
                    else -> update.also { storage.writeText(it) }
                }
            }
            if (update != null) Session.clear()
            failed = false
        } catch (_: IOException) {
            failed = true
            if (key == null) key = ""
        }
    }
    val current = key ?: return
    val service = remember(current, component) {
        val app = context.packageManager.getPackageInfo(context.packageName, 0)
        SubtitleService(current, "Sakuro v${app.versionName}", context.cacheDir, component?.media?.uri.orEmpty())
    }
    var settings by remember { mutableStateOf(component == null) }
    if (component != null && attach != null) {
        SearchDialog(component, service, close, language, selectLanguage, attach) { settings = true }
    }
    if (settings) {
        AccountSettings(service, language, selectLanguage, failed, { pending = it }) {
            if (component == null) close() else settings = false
        }
    }
}

@Composable
private fun AccountSettings(
    service: SubtitleService,
    language: String,
    selectLanguage: (String) -> Unit,
    failed: Boolean,
    save: (String) -> Unit,
    close: () -> Unit,
) {
    var credentials by remember { mutableStateOf<Pair<String, String>?>(null) }
    var error by remember { mutableStateOf<StringResource?>(null) }
    LaunchedEffect(credentials) {
        val login = credentials ?: return@LaunchedEffect
        error = null
        try {
            withContext(Dispatchers.IO) { service.login(login) }
        } catch (e: ServiceError) {
            error = e.label
        } catch (_: IOException) {
            error = Res.string.online_failed
        } catch (_: JSONException) {
            error = Res.string.online_failed
        } finally {
            credentials = null
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SettingsDetailScaffold("OpenSubtitles", close) {
            Column(
                Modifier.widthIn(max = 600.dp).align(Alignment.CenterHorizontally)
                    .fillMaxWidth().padding(SakuroSpacing.md),
                verticalArrangement = Arrangement.spacedBy(SakuroSpacing.md),
            ) {
                var confirm by remember { mutableStateOf(false) }
                SakuroCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
                    ) {
                        Icon(Lucide.KeyRound, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.AccentSakura)
                        val title = if (service.configured) Res.string.online_saved else Res.string.online_connection
                        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        if (service.configured) {
                            IconButton(enabled = credentials == null, onClick = { confirm = true }) {
                                Icon(
                                    Lucide.Trash2,
                                    stringResource(Res.string.online_remove),
                                    Modifier.size(SakuroSize.icon),
                                )
                            }
                        }
                    }
                    if (failed) Text(stringResource(Res.string.online_failed))
                    if (service.configured) Quota() else KeyEntry(save)
                }
                LanguagePicker(language, true, selectLanguage)
                if (service.configured) {
                    SakuroCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Lucide.UserRound,
                                null,
                                Modifier.size(SakuroSize.icon),
                                tint = SakuroColors.AccentSakura,
                            )
                            Text(
                                stringResource(Res.string.online_account),
                                Modifier.padding(start = SakuroSpacing.sm),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        if (Session.token == null) {
                            Note(stringResource(Res.string.online_optional))
                            var expanded by remember { mutableStateOf(false) }
                            if (!expanded) {
                                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(Res.string.online_login))
                                }
                            }
                            AnimatedVisibility(expanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs)) {
                                    LoginFields(credentials == null) { credentials = it }
                                    if (credentials != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        } else {
                            Note(stringResource(Res.string.online_signed))
                            TextButton(onClick = Session::clear) { Text(stringResource(Res.string.online_logout)) }
                        }
                    }
                }
                SubtitleDownloads(service.folder) { service.cacheChanged() }
                if (confirm) {
                    SakuroAlertDialog(
                        onDismissRequest = { confirm = false },
                        title = { Text(stringResource(Res.string.online_remove)) },
                        text = { Text(stringResource(Res.string.online_confirm)) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirm = false
                                save("")
                            }) {
                                Text(stringResource(Res.string.online_remove), color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirm = false }) { Text(stringResource(Res.string.online_cancel)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Quota() {
    Session.remaining?.let {
        Text(
            stringResource(Res.string.online_remaining, it),
            modifier = Modifier.background(SakuroColors.AccentSakura.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                .padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xxs),
            color = SakuroColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private class Request(
    val query: String = "",
    val language: String = "",
    val file: OnlineFile? = null,
)

private object Session {
    var token by mutableStateOf<String?>(null)
    var remaining by mutableStateOf<Int?>(null)
    var host = "api.opensubtitles.com"

    fun clear() {
        token = null
        remaining = null
        host = "api.opensubtitles.com"
    }
}

@Composable
private fun SearchDialog(
    component: PlayerComponent,
    service: SubtitleService,
    close: () -> Unit,
    language: String,
    selectLanguage: (String) -> Unit,
    attach: (ExternalSubtitle) -> Unit,
    openSettings: () -> Unit,
) {
    var cached by remember { mutableStateOf(emptyList<OnlineFile>()) }
    LaunchedEffect(service, service.revision) { cached = withContext(Dispatchers.IO) { service.cached() } }
    var query by remember { mutableStateOf(subtitleQuery(component.media.title)) }
    var request by remember { mutableStateOf<Request?>(null) }
    var files by remember(language, service) { mutableStateOf(emptyList<OnlineFile>()) }
    var message by remember(language, service) { mutableStateOf<StringResource?>(null) }
    var last by remember(language, service) { mutableStateOf<Request?>(null) }
    LaunchedEffect(request) {
        val current = request ?: return@LaunchedEffect
        last = current
        message = null
        try {
            if (current.file == null) {
                files = emptyList()
                files = withContext(Dispatchers.IO) { service.search(current) }
                if (files.isEmpty()) message = Res.string.online_empty
            } else {
                val subtitle = withContext(Dispatchers.IO) { service.download(current.file) }
                attach(subtitle)
                close()
            }
        } catch (error: ServiceError) {
            message = error.label
        } catch (_: IOException) {
            message = Res.string.online_failed
        } catch (_: SecurityException) {
            message = Res.string.online_failed
        } catch (_: JSONException) {
            message = Res.string.online_failed
        } catch (_: IllegalArgumentException) {
            message = Res.string.online_failed
        } finally {
            request = null
        }
    }
    val idle = request == null
    val focus = LocalFocusManager.current
    val search: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm)) {
            if (service.configured) {
                OutlinedTextField(
                    query,
                    {
                        query = it
                        files = emptyList()
                        message = null
                    },
                    enabled = idle,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text(stringResource(Res.string.online_query)) },
                )
                LanguagePicker(language, idle, selectLanguage)
                SakuroAction(stringResource(Res.string.online_title), idle && query.isNotBlank()) {
                    focus.clearFocus()
                    request = Request(query.trim(), language)
                }
                Quota()
            } else {
                SakuroCard {
                    Text(stringResource(Res.string.online_connect), style = MaterialTheme.typography.titleMedium)
                    Note(stringResource(Res.string.online_key_hint))
                    SakuroAction(stringResource(Res.string.online_setup), idle, openSettings)
                }
            }
            if (request?.file != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(message) {
        if (message != null) list.animateScrollToItem(0)
    }
    val searching = !idle && request?.file == null
    SakuroDialog("OpenSubtitles", Lucide.Captions, close, compact = true, action = {
        if (service.configured) {
            IconButton(enabled = idle, onClick = openSettings) {
                Icon(Lucide.Settings, stringResource(Res.string.online_settings), Modifier.size(SakuroSize.icon))
            }
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxWidth().animateContentSize()) {
            val remote = files.filterNot { result -> cached.any { it.id == result.id } }
            var filter by remember(files, cached) { mutableStateOf(Res.string.online_all) }
            val results = when (filter) {
                Res.string.online_human -> remote.filter { it.machine == false }
                Res.string.online_sdh -> remote.filter { it.sdh == true }
                Res.string.online_cached -> emptyList()
                else -> remote
            }
            val local = filter == Res.string.online_all || filter == Res.string.online_cached
            val hasContent = searching || message != null || cached.isNotEmpty() || files.isNotEmpty()
            val split = maxWidth >= 540.dp && hasContent
            Row(horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.md)) {
                if (split) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { search() }
                }
                LazyColumn(
                    Modifier.weight(1f),
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
                ) {
                    if (!split) item { search() }
                    message?.let { label ->
                        item { SearchNotice(label, last?.file != null, openSettings) { request = last } }
                    }
                    if (searching) item { SakuroSkeleton(stringResource(Res.string.online_loading)) }
                    if (remote.isNotEmpty()) {
                        item { ResultFilters(remote, cached.isNotEmpty(), filter) { filter = it } }
                    }
                    if (local && cached.isNotEmpty()) {
                        item { SectionLabel(Res.string.online_cached) }
                        items(cached, key = { it.id }) { file ->
                            FileResult(file, true, idle) { request = Request(file = file) }
                        }
                    }
                    if (results.isNotEmpty()) {
                        item {
                            Text(
                                stringResource(Res.string.online_results, results.size),
                                Modifier.padding(vertical = SakuroSpacing.xs),
                                color = SakuroColors.TextMuted,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    items(results, key = { it.id }) { file ->
                        FileResult(file, false, idle, Modifier.animateItem()) { request = Request(file = file) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultFilters(
    files: List<OnlineFile>,
    cached: Boolean,
    selected: StringResource,
    select: (StringResource) -> Unit,
) {
    val options = buildList {
        add(Res.string.online_all)
        if (cached) add(Res.string.online_cached)
        if (files.any { it.machine == false }) add(Res.string.online_human)
        if (files.any { it.sdh == true }) add(Res.string.online_sdh)
    }
    if (options.size < 2) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs)) {
        options.forEach { option ->
            SakuroChip(
                selected = option == selected,
                onClick = { select(option) },
                label = { Text(stringResource(option)) },
            )
        }
    }
}

@Composable
private fun SearchNotice(label: StringResource, download: Boolean, settings: () -> Unit, retry: () -> Unit) {
    val empty = label == Res.string.online_empty
    val title = when {
        empty -> label
        download -> Res.string.online_download_error
        else -> Res.string.online_problem
    }
    SakuroNotice(
        icon = if (empty) Lucide.Search else Lucide.Captions,
        title = stringResource(title),
        message = stringResource(if (empty) Res.string.online_hint else label),
        error = !empty,
    ) {
        when (label) {
            Res.string.online_denied -> TextButton(onClick = settings) {
                Text(stringResource(Res.string.online_settings))
            }
            Res.string.online_failed -> TextButton(onClick = retry) { Text(stringResource(Res.string.online_retry)) }
            else -> Unit
        }
    }
}

@Composable
private fun FileResult(
    file: OnlineFile,
    cached: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    select: () -> Unit,
) {
    Surface(
        onClick = select,
        modifier = modifier,
        enabled = enabled,
        color = SakuroColors.SurfaceElevated,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(SakuroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            Icon(
                if (cached) Lucide.Folder else Lucide.Download,
                null,
                Modifier.size(SakuroSize.icon),
                tint = SakuroColors.AccentSakura,
            )
            Text(
                file.name ?: "SRT #${file.id}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun KeyEntry(save: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    val browser = LocalUriHandler.current
    Note(stringResource(Res.string.online_key_hint))
    OutlinedTextField(
        input, { input = it.trim() }, modifier = Modifier.fillMaxWidth(), singleLine = true,
        shape = MaterialTheme.shapes.medium,
        visualTransformation = PasswordVisualTransformation(),
        label = { Text(stringResource(Res.string.online_key)) },
    )
    SakuroAction(stringResource(Res.string.online_save), input.matches(Regex("[!-~]{1,256}"))) {
        save(input)
    }
    TextButton(
        onClick = { browser.openUri("https://www.opensubtitles.com/en/consumers") },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Res.string.online_getkey))
        Icon(Lucide.ExternalLink, null, Modifier.padding(start = SakuroSpacing.xs).size(16.dp))
    }
}

@Composable
private fun LoginFields(idle: Boolean, submit: (Pair<String, String>) -> Unit) {
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    OutlinedTextField(
        user, { user = it }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        singleLine = true, enabled = idle,
        label = { Text(stringResource(Res.string.online_user)) },
    )
    OutlinedTextField(
        password, { password = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = idle,
        shape = MaterialTheme.shapes.medium,
        visualTransformation = PasswordVisualTransformation(),
        label = { Text(stringResource(Res.string.online_password)) },
    )
    SakuroAction(stringResource(Res.string.online_login), idle && user.isNotBlank() && password.isNotEmpty()) {
        submit(user.trim() to password)
        password = ""
    }
}

private class ServiceError(val label: StringResource) : IOException()

private val API: String get() = "https://${Session.host}/api/v1"
private const val MAX_BYTES = 4 * 1024 * 1024

private class SubtitleService(private val key: String, private val agent: String, cache: File, media: String) {
    val configured = key.isNotBlank()
    val folder = File(cache, "opensubtitles")
    private val mediaId = MessageDigest.getInstance("SHA-256").digest(media.encodeToByteArray())
        .joinToString("") { "%02x".format(it) }

    fun login(credentials: Pair<String, String>) {
        val payload = JSONObject().put("username", credentials.first).put("password", credentials.second)
        val response = JSONObject(fetch("$API/login", payload.toString()).decodeToString())
        val host = response.optString("base_url").removePrefix("https://").substringBefore('/')
        Session.host = host.takeIf { it.matches(Regex("[a-z0-9-]+[.]opensubtitles[.]com")) } ?: "api.opensubtitles.com"
        Session.token = response.getString("token")
        Session.remaining = null
    }

    var revision by mutableStateOf(0)
        private set

    fun cacheChanged() {
        revision++
    }

    fun cached(): List<OnlineFile> = folder.listFiles().orEmpty().mapNotNull { entry ->
        if (!entry.name.startsWith("$mediaId-")) return@mapNotNull null
        val id = entry.name.substringAfter('-').toLongOrNull() ?: return@mapNotNull null
        if (!File(folder, "$id.srt").isFile) return@mapNotNull null
        runCatching { OnlineFile(id, entry.readText()) }.getOrNull()
    }

    fun search(request: Request): List<OnlineFile> {
        val query = Uri.encode(request.query.lowercase()).replace("%20", "+")
        return subtitleResults(fetch("$API/subtitles?languages=${request.language}&query=$query").decodeToString())
    }

    fun download(file: OnlineFile): ExternalSubtitle {
        val target = File(folder, "${file.id}.srt")
        if (!target.isFile) {
            if (!configured) throw IOException("Cache entry expired")
            val bytes = retrieve(file)
            folder.mkdirs()
            val temp = File.createTempFile("pending", ".tmp", folder)
            try {
                temp.writeBytes(bytes)
                if (!temp.renameTo(target)) throw IOException("Cache write failed")
            } finally {
                temp.delete()
            }
        }
        val title = file.name?.substringAfterLast('/')?.substringBeforeLast('.') ?: "OpenSubtitles #${file.id}"
        File(folder, "$mediaId-${file.id}").writeText("$title.srt")
        return ExternalSubtitle(uri = Uri.fromFile(target).toString(), title = "$title.srt")
    }

    private fun retrieve(file: OnlineFile): ByteArray {
        val body = JSONObject().put("file_id", file.id).put("sub_format", "srt").toString()
        val response = JSONObject(fetch("$API/download", body).decodeToString())
        Session.remaining = response.optInt("remaining", -1).takeIf { it >= 0 }
        val link = response.getString("link")
        val bytes = fetch(link, authenticated = false)
        if (!bytes.decodeToString().contains("-->")) throw IOException("Invalid subtitle")
        return bytes
    }

    private fun fetch(address: String, body: String? = null, authenticated: Boolean = true): ByteArray {
        val url = URL(address)
        require(url.protocol == "https" && url.host.isNotBlank())
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = !authenticated
            connection.setRequestProperty("User-Agent", agent)
            if (authenticated) {
                require(url.host == Session.host)
                Session.token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                connection.setRequestProperty("Api-Key", key)
                connection.setRequestProperty("Accept", "application/json")
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.encodeToByteArray()) }
            }
            checkStatus(connection.responseCode, authenticated)
            return readResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun checkStatus(status: Int, authenticated: Boolean) {
        val failure = when (status) {
            401, 403 -> Res.string.online_denied
            406, 429 -> Res.string.online_limit
            in 200..299 -> null
            else -> Res.string.online_failed
        }
        if (authenticated && status == 401) Session.clear()
        if (authenticated && status == 406) Session.remaining = 0
        if (failure != null) throw ServiceError(failure)
    }

    private fun readResponse(connection: HttpsURLConnection): ByteArray =
        connection.inputStream.use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val output = ByteArrayOutputStream()
            var count = input.read(buffer)
            while (count >= 0) {
                if (output.size() + count > MAX_BYTES) throw IOException("Response too large")
                output.write(buffer, 0, count)
                count = input.read(buffer)
            }
            output.toByteArray()
        }
}
