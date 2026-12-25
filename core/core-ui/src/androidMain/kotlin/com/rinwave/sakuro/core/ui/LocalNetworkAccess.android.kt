package com.rinwave.sakuro.core.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Composable
actual fun rememberLocalNetworkAccess(): LocalNetworkAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val access = remember(context, activity) { AndroidLocalNetworkAccess(context, activity) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        access::onAnswer,
    )
    SideEffect { access.launch = launcher::launch }
    // The user may have changed it in the system settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access.refresh() }
    return access
}

private class AndroidLocalNetworkAccess(
    private val context: Context,
    private val activity: Activity?,
) : LocalNetworkAccess {
    var launch: (String) -> Unit = {}
    private var pending: ((Boolean) -> Unit)? = null

    override var granted by mutableStateOf(isGranted())
        private set

    fun refresh() {
        granted = isGranted()
    }

    fun onAnswer(answer: Boolean) {
        granted = answer
        declined = !answer
        val report = pending
        pending = null
        report?.invoke(answer)
    }

    override fun ask(onResult: (granted: Boolean) -> Unit) {
        refresh()
        when {
            granted -> onResult(true)
            // One "no" holds until the app restarts; only the "allow" button may bring it up again.
            declined -> onResult(false)
            else -> question(onResult)
        }
    }

    private fun question(onResult: (Boolean) -> Unit) {
        if (!hasPermission()) return onResult(true)
        pending = onResult
        launch(PERMISSION)
    }

    override fun allow(onGranted: () -> Unit) {
        val explainable = canExplain()
        question { answer ->
            when {
                answer -> onGranted()
                // Neither before nor after the question: the system did not show it.
                !explainable && !canExplain() -> openSettings()
            }
        }
    }

    private fun canExplain(): Boolean =
        hasPermission() && activity?.shouldShowRequestPermissionRationale(PERMISSION) == true

    private fun openSettings() = context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )

    private fun isGranted(): Boolean = !hasPermission() ||
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    @ChecksSdkIntAtLeast(api = ANDROID_17)
    private fun hasPermission() = Build.VERSION.SDK_INT >= ANDROID_17

    private companion object {
        const val ANDROID_17 = 37

        @SuppressLint("InlinedApi") // a constant; every use is behind hasPermission()
        const val PERMISSION = Manifest.permission.ACCESS_LOCAL_NETWORK
        var declined = false
    }
}
