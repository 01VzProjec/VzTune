/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Tracks played from the Search screen; feeds the "recently played" row under the search input. */
@Singleton
class RecentPlayedStore @Inject constructor(
    @ApplicationContext context: Context,
) : TrackListStore(context, storeName = "vztune_recent_played", maxItems = 20)
