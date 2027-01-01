/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.youtube

import android.util.Log
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.downloader.Downloader

object NewPipeInitializer {

    private const val TAG = "VzTuneNewPipe"

    @Volatile
    private var initialized = false

    fun ensureInitialized(downloader: Downloader): Boolean {
        if (initialized) return true

        synchronized(this) {
            if (initialized) return true

            return runCatching {
                Log.d(TAG, "Initializing NewPipe with ${downloader::class.simpleName}")

                NewPipe.init(downloader, Localization("pt", "BR"), ContentCountry("BR"))
                initialized = true
                Log.d(TAG, "NewPipe initialized OK")
                true
            }.getOrElse { e ->
                Log.e(TAG, "NewPipe init FAILED", e)
                false
            }
        }
    }
}
