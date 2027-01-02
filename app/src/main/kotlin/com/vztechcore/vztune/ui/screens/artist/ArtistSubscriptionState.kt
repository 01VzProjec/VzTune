/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.artist

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.Auth
import kotlinx.coroutines.CancellationException

data class ArtistSubscriptionUi(
    val channelId: String?, val hasAccount: Boolean, val subscribed: Boolean?,
    val checking: Boolean, val retry: () -> Unit,
)

private val validChannelId = Regex("UC[A-Za-z0-9_-]{22}")

@Composable
internal fun rememberArtistSubscription(state: ArtistUiState): ArtistSubscriptionUi {
    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val sessionGen by Auth.sessionGeneration.collectAsStateWithLifecycle()
    val channelId = state.subscriptionChannelId ?: state.artistId.takeIf(validChannelId::matches)
    val hasAccount = sessionGen >= 0L && account.isLoggedIn && Auth.isLoggedIn
    val revision = Auth.accountRevision
    var confirmed by remember(channelId, hasAccount, revision, sessionGen) { mutableStateOf<Boolean?>(null) }
    var checking by remember(channelId, hasAccount, revision, sessionGen) { mutableStateOf(false) }
    var request by remember(channelId, hasAccount, revision, sessionGen) { mutableIntStateOf(0) }

    LaunchedEffect(channelId, hasAccount, revision, sessionGen, request) {
        if (channelId == null || !hasAccount) return@LaunchedEffect
        checking = true
        try {
            val answer = AccountRepo.checkChannel(channelId)
            if (answer != null && revision == Auth.accountRevision) confirmed = answer
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {

        } finally {
            checking = false
        }
    }

    val current = if (hasAccount && channelId != null) {
        Auth.subscriptions[channelId] ?: confirmed ?: true.takeIf { account.isSubscribed(channelId) }
    } else null
    return ArtistSubscriptionUi(channelId, hasAccount, current, checking) { request++ }
}
