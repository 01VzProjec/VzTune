/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.prefs.store

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable

@Serializable
data class SavedShortSound(
    val id: String,
    val title: String,
    val creator: String? = null,
    val thumbnailUrl: String? = null,
    val sourceShortId: String? = null,
)

@Singleton
class SavedShortSoundsStore @Inject constructor(@ApplicationContext context: Context) :
    JsonListStore<SavedShortSound>(context, "vztube_saved_short_sounds", "sounds", SavedShortSound.serializer(), { it.id })
