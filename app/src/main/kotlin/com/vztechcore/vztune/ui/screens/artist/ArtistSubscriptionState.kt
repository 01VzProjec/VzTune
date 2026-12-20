/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// Reads and observes the authenticated subscription without refreshing the whole account.
package com.vztechcore.vztune.ui.screens.artist

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vztechcore.vztune.ui.components.text.AccountRepo
import com.vztechcore.vztune.ui.components.text.VzAuth
import kotlinx.coroutines.CancellationException

/** State exposed to the header; null is distinct from a confirmed unsubscribe. */
data class ArtistSubscriptionUi(
    val channelId: String?, val hasAccount: Boolean, val subscribed: Boolean?,
    val checking: Boolean, val retry: () -> Unit,
)

private val validChannelId = Regex("UC[A-Za-z0-9_-]{22}")

@Composable
internal fun rememberArtistSubscription(state: ArtistUiState): ArtistSubscriptionUi {
    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val channelId = state.subscriptionChannelId ?: state.artistId.takeIf(validChannelId::matches)
    val hasAccount = account.isLoggedIn && VzAuth.isLoggedIn
    val revision = VzAuth.accountRevision
    var confirmed by remember(channelId, hasAccount, revision) { mutableStateOf<Boolean?>(null) }
    var checking by remember(channelId, hasAccount, revision) { mutableStateOf(false) }
    var request by remember(channelId, hasAccount, revision) { mutableIntStateOf(0) }

    LaunchedEffect(channelId, hasAccount, revision, request) {
        if (channelId == null || !hasAccount) return@LaunchedEffect
        checking = true
        try {
            val answer = AccountRepo.checkChannel(channelId)
            if (answer != null && revision == VzAuth.accountRevision) confirmed = answer
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed check cannot turn a known subscription into an unsubscribe.
        } finally {
            checking = false
        }
    }
    // VzAuth's observable map is updated both by checkChannel and by the existing action flow.
    val current = if (hasAccount && channelId != null) {
        VzAuth.subscriptions[channelId] ?: confirmed ?: true.takeIf { account.isSubscribed(channelId) }
    } else null
    return ArtistSubscriptionUi(channelId, hasAccount, current, checking) { request++ }
}
