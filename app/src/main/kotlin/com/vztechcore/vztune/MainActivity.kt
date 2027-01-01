/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.util.Rational
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vztechcore.vztune.ui.components.download.LocalDownloadedKeys
import com.vztechcore.vztune.ui.components.player.LocalNowPlaying
import com.vztechcore.vztune.ui.navigation.AppNavHost
import com.vztechcore.vztune.ui.screens.main.MainViewModel
import com.vztechcore.vztune.ui.theme.VzTuneTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    internal var isInShortsPiP by mutableStateOf(false)
        private set
    private var pipRequested = false
    private var onShortsPiPStopped: (() -> Unit)? = null
    internal var onVolumeKeyIntercept: ((Int) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val interceptor = onVolumeKeyIntercept
        if (interceptor != null &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
             event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                return interceptor(event.keyCode)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    internal fun isShortsPiPActive(): Boolean = pipRequested || isInShortsPiP ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode)

    internal fun requestShortsPiP(onStopped: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        onShortsPiPStopped = onStopped
        pipRequested = true
        enterRequestedShortsPiP()
    }

    private fun enterRequestedShortsPiP() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !pipRequested) return
        if (isInPictureInPictureMode) return
        val accepted = try {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(9, 16)).build())
        } catch (_: IllegalStateException) { false }
        if (!accepted) {
            pipRequested = false
            onShortsPiPStopped = null
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pipRequested) enterRequestedShortsPiP()
    }

    override fun onPictureInPictureModeChanged(inPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(inPip, newConfig)
        isInShortsPiP = inPip
        pipRequested = false
        if (!inPip && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            onShortsPiPStopped = null
        }
    }

    override fun onStop() {
        onShortsPiPStopped?.invoke()
        onShortsPiPStopped = null
        pipRequested = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = hiltViewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val playbackState by vm.playbackState.collectAsStateWithLifecycle()
            val downloadedKeys by vm.downloadedKeys.collectAsStateWithLifecycle()

            // Ask for POST_NOTIFICATIONS once, on Android 13+.
            // Without it, the player notification is silently dropped.
            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = { /* user answered; nothing else to do here */ },
            )
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            VzTuneTheme(themeMode = settings.themeMode) {
                CompositionLocalProvider(
                    LocalNowPlaying provides playbackState,
                    LocalDownloadedKeys provides downloadedKeys,
                ) {
                    AppNavHost()
                }
            }
        }
    }
}
