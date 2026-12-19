/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune

import android.app.Application
import com.vztechcore.vztune.data.player.PlaybackRecorder
import com.vztechcore.vztune.ui.components.text.VzAuth
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class VzTuneApplication : Application() {

    @Inject lateinit var playbackRecorder: PlaybackRecorder

    override fun onCreate() {
        super.onCreate()
        playbackRecorder.start()
        VzAuth.init(this)
        com.vztechcore.vztune.ui.components.text.AccountRepo.init(this)
    }
}
