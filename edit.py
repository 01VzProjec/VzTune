#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
VzTune - Fase 2: Reatividade Multi-Conta & Conta Local na UI/ViewModels.

Aplica patches cirúrgicos nos 10 arquivos de UI e ViewModel para reagir
imediatamente a Auth.sessionGeneration, Auth.activeAccountKey e
Auth.activeAccountType (YOUTUBE / LOCAL / INCOGNITO).

Uso:
    python3 phase2_multi_account_ui.py /caminho/para/o/projeto/VzTune
"""

import sys
from pathlib import Path


def replace_once(content: str, old: str, new: str, label: str) -> str:
    count = content.count(old)
    if count != 1:
        raise RuntimeError(f"[{label}] esperada exatamente 1 ocorrência, encontrada(s): {count}")
    return content.replace(old, new, 1)


def patch_file(root: Path, rel_path: str, fn) -> None:
    path = root / rel_path
    if not path.is_file():
        raise FileNotFoundError(f"Arquivo não encontrado: {path}")
    original = path.read_text(encoding="utf-8")
    updated = fn(original)
    if updated != original:
        path.write_text(updated, encoding="utf-8")
        print(f"[OK] {rel_path}")
    else:
        print(f"[SKIP] {rel_path} (sem alterações)")


def patch_playback_chrome(src: str) -> str:
    src = replace_once(
        src,
        "import com.vztechcore.vztune.data.auth.AccountRepo",
        "import com.vztechcore.vztune.data.auth.AccountRepo\nimport com.vztechcore.vztune.ui.components.auth.Auth",
        "PlaybackChrome:import Auth",
    )
    src = replace_once(
        src,
        "    val accountState by AccountRepo.account.collectAsStateWithLifecycle()",
        """    val accountState by AccountRepo.account.collectAsStateWithLifecycle()
    val sessionGen by Auth.sessionGeneration.collectAsStateWithLifecycle()
    val activeKey by Auth.activeAccountKey.collectAsStateWithLifecycle()
    val isLocalActive = sessionGen >= 0L && activeKey != null &&
        Auth.activeAccountType == Auth.AccountType.LOCAL &&
        Auth.activeAccountId == Auth.LOCAL_ACCOUNT_ID
    val showAccountTab = accountState.isLoggedIn || isLocalActive
    val resolvedAvatar = if (isLocalActive) {
        Auth.channelAvatarUrl
    } else {
        accountState.avatarUrl ?: Auth.channelAvatarUrl
    }""",
        "PlaybackChrome:state",
    )
    for idx in range(3):
        src = replace_once(
            src,
            """                isLoggedIn = accountState.isLoggedIn,
                avatarUrl = accountState.avatarUrl,""",
            """                isLoggedIn = showAccountTab,
                avatarUrl = resolvedAvatar,""",
            f"PlaybackChrome:bottomBar_{idx + 1}_indent16",
        ) if """                isLoggedIn = accountState.isLoggedIn,
                avatarUrl = accountState.avatarUrl,""" in src else (
            replace_once(
                src,
                """                                isLoggedIn = accountState.isLoggedIn,
                                avatarUrl = accountState.avatarUrl,""",
                """                                isLoggedIn = showAccountTab,
                                avatarUrl = resolvedAvatar,""",
                f"PlaybackChrome:bottomBar_{idx + 1}_indent32",
            ) if """                                isLoggedIn = accountState.isLoggedIn,
                                avatarUrl = accountState.avatarUrl,""" in src else replace_once(
                src,
                """                        isLoggedIn = accountState.isLoggedIn,
                        avatarUrl = accountState.avatarUrl,""",
                """                        isLoggedIn = showAccountTab,
                        avatarUrl = resolvedAvatar,""",
                f"PlaybackChrome:bottomBar_{idx + 1}_indent24",
            )
        )
    return src


def patch_account_screen(src: str) -> str:
    src = replace_once(
        src,
        "import com.vztechcore.vztune.ui.components.auth.Auth",
        """import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.auth.LocalAccountSetupSheet""",
        "AccountScreen:import LocalAccountSetupSheet",
    )
    src = replace_once(
        src,
        """    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val savedAccounts = Auth.savedAccounts
    val isIncognito = Auth.isIncognito

    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var showAccountsSheet by remember { mutableStateOf(false) }
    var showOpenInMenu by remember { mutableStateOf(false) }
    var showAddAccountWebView by remember { mutableStateOf(false) }

    val handleText = Auth.channelHandle?.takeIf { it.isNotBlank() }
        ?: account.channelName?.takeIf { it.isNotBlank() }?.let {
            "@" + it.lowercase().replace(Regex("\\\\s+"), "")
        }

    val accentColor = rememberAvatarAccentColor(account.avatarUrl)

    LaunchedEffect(isIncognito) {
        if (!isIncognito) {
            AccountRepo.onEnterPage()
        }
    }""",
        """    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val sessionGen by Auth.sessionGeneration.collectAsStateWithLifecycle()
    val activeKey by Auth.activeAccountKey.collectAsStateWithLifecycle()
    val savedAccounts = Auth.savedAccounts
    val isIncognito = Auth.isIncognito
    val isLocalAccount = Auth.activeAccountType == Auth.AccountType.LOCAL &&
        Auth.activeAccountId == Auth.LOCAL_ACCOUNT_ID
    val localProfile = savedAccounts.firstOrNull {
        it.type == Auth.AccountType.LOCAL && it.id == Auth.LOCAL_ACCOUNT_ID
    }
    val hasLocalAccount = localProfile != null
    val isAnyActive = account.isLoggedIn || isLocalAccount
    val displayName = if (isLocalAccount) {
        localProfile?.channelName?.takeIf { it.isNotBlank() }
            ?: Auth.channelName?.takeIf { it.isNotBlank() }
            ?: "Conta local"
    } else {
        account.channelName?.takeIf { it.isNotBlank() } ?: "Sua conta"
    }
    val displayAvatar = if (isLocalAccount) {
        localProfile?.avatarUrl ?: Auth.channelAvatarUrl
    } else {
        account.avatarUrl ?: Auth.channelAvatarUrl
    }

    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var showAccountsSheet by remember { mutableStateOf(false) }
    var showOpenInMenu by remember { mutableStateOf(false) }
    var showAddAccountWebView by remember { mutableStateOf(false) }
    var showLocalSetupSheet by remember { mutableStateOf(false) }

    val handleText = if (isLocalAccount) {
        "Conta local"
    } else {
        Auth.channelHandle?.takeIf { it.isNotBlank() }
            ?: account.channelName?.takeIf { it.isNotBlank() }?.let {
                "@" + it.lowercase().replace(Regex("\\\\s+"), "")
            }
    }

    val accentColor = rememberAvatarAccentColor(displayAvatar)

    LaunchedEffect(isIncognito, sessionGen, activeKey, isLocalAccount) {
        if (!isIncognito && !isLocalAccount && Auth.isLoggedIn) {
            AccountRepo.onEnterPage()
        }
    }""",
        "AccountScreen:state",
    )
    src = replace_once(
        src,
        "        if (!isIncognito && account.isLoggedIn) {",
        "        if (!isIncognito && isAnyActive) {",
        "AccountScreen:glow",
    )
    src = replace_once(
        src,
        "                    showAccountsPill = account.isLoggedIn || savedAccounts.isNotEmpty(),",
        "                    showAccountsPill = isAnyActive || savedAccounts.isNotEmpty(),",
        "AccountScreen:topBar",
    )
    src = replace_once(
        src,
        """            if (!account.isLoggedIn) {
                item {
                    SignedOutCard(onOpenLogin = { showAddAccountWebView = true })
                }
                return@LazyColumn
            }

            item {
                AccountIdentitySection(
                    channelName = account.channelName?.takeIf { it.isNotBlank() } ?: "Sua conta",
                    handle = handleText,
                    handleColor = accentColor,
                    avatarUrl = account.avatarUrl,
                    onAvatarClick = {
                        account.avatarUrl?.takeIf { it.isNotBlank() }?.let { viewerImageUrl = it }
                    },
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
                AccountActionsRow(
                    hasChannel = !account.channelId.isNullOrBlank(),
                    showOpenInMenu = showOpenInMenu,
                    onViewChannel = onOpenMyChannel,
                    onToggleOpenInMenu = { showOpenInMenu = !showOpenInMenu },
                    onOpenYouTube = {
                        showOpenInMenu = false
                        val cid = account.channelId ?: return@AccountActionsRow
                        openExternalUrl(context, "https://www.youtube.com/channel/$cid")
                    },
                    onOpenYouTubeMusic = {
                        showOpenInMenu = false
                        val cid = account.channelId ?: return@AccountActionsRow
                        openExternalUrl(context, "https://music.youtube.com/channel/$cid")
                    },
                )
            }

            // Favorited videos card
            item {
                Spacer(Modifier.height(22.dp))
                SectionHeader(title = "Vídeos favoritados")
                Spacer(Modifier.height(4.dp))
                FavoritedVideosRow(
                    count = account.likedVideoIds.size,
                    onClick = {
                        onOpenPlaylist(
                            PlaylistInfo(
                                id = "LL",
                                title = "Vídeos favoritados",
                                videoCount = account.likedVideoIds.size,
                                thumbnailUrl = null,
                            ),
                        )
                    },
                )
            }

            // User-created playlists in horizontal 16:9 card layout
            if (account.myPlaylists.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(18.dp))
                    SectionHeader(title = "Suas playlists")
                    Spacer(Modifier.height(4.dp))
                }
                items(account.myPlaylists, key = { it.id }) { playlist ->
                    ChannelPlaylistCard(
                        playlist = Playlist(
                            id = playlist.id,
                            title = playlist.title.ifBlank { "Playlist" },
                            owner = playlist.owner?.takeIf { it.isNotBlank() } ?: account.channelName,
                            thumbnailUrl = playlist.thumbnailUrl,
                            trackCount = playlist.videoCount.takeIf { it > 0 },
                            source = Source.YOUTUBE,
                        ),
                        onClick = { onOpenPlaylist(playlist) },
                        onMoreClick = { onOpenPlaylist(playlist) },
                    )
                }
            }

            if (account.isSyncing) {""",
        """            if (!isAnyActive) {
                item {
                    SignedOutCard(onOpenLogin = { showAddAccountWebView = true })
                }
                return@LazyColumn
            }

            item {
                AccountIdentitySection(
                    channelName = displayName,
                    handle = handleText,
                    handleColor = accentColor,
                    avatarUrl = displayAvatar,
                    onAvatarClick = {
                        displayAvatar?.takeIf { it.isNotBlank() }?.let { viewerImageUrl = it }
                    },
                )
            }

            if (isLocalAccount) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                                .clickable { showLocalSetupSheet = true }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Editar conta local",
                                color = Color.Black,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(PillSurface)
                                .border(BorderStroke(1.dp, CardBorder), RoundedCornerShape(50))
                                .clickable { showAddAccountWebView = true }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Conectar YouTube",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "Tudo que você salva na conta local fica separado das suas contas do YouTube. Para curtir, comentar ou se inscrever no YouTube, conecte uma conta.",
                        color = MutedText,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            } else {
                item {
                    Spacer(Modifier.height(16.dp))
                    AccountActionsRow(
                        hasChannel = !account.channelId.isNullOrBlank(),
                        showOpenInMenu = showOpenInMenu,
                        onViewChannel = onOpenMyChannel,
                        onToggleOpenInMenu = { showOpenInMenu = !showOpenInMenu },
                        onOpenYouTube = {
                            showOpenInMenu = false
                            val cid = account.channelId ?: return@AccountActionsRow
                            openExternalUrl(context, "https://www.youtube.com/channel/$cid")
                        },
                        onOpenYouTubeMusic = {
                            showOpenInMenu = false
                            val cid = account.channelId ?: return@AccountActionsRow
                            openExternalUrl(context, "https://music.youtube.com/channel/$cid")
                        },
                    )
                }

                // Favorited videos card
                item {
                    Spacer(Modifier.height(22.dp))
                    SectionHeader(title = "Vídeos favoritados")
                    Spacer(Modifier.height(4.dp))
                    FavoritedVideosRow(
                        count = account.likedVideoIds.size,
                        onClick = {
                            onOpenPlaylist(
                                PlaylistInfo(
                                    id = "LL",
                                    title = "Vídeos favoritados",
                                    videoCount = account.likedVideoIds.size,
                                    thumbnailUrl = null,
                                ),
                            )
                        },
                    )
                }

                // User-created playlists in horizontal 16:9 card layout
                if (account.myPlaylists.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(18.dp))
                        SectionHeader(title = "Suas playlists")
                        Spacer(Modifier.height(4.dp))
                    }
                    items(account.myPlaylists, key = { it.id }) { playlist ->
                        ChannelPlaylistCard(
                            playlist = Playlist(
                                id = playlist.id,
                                title = playlist.title.ifBlank { "Playlist" },
                                owner = playlist.owner?.takeIf { it.isNotBlank() } ?: account.channelName,
                                thumbnailUrl = playlist.thumbnailUrl,
                                trackCount = playlist.videoCount.takeIf { it > 0 },
                                source = Source.YOUTUBE,
                            ),
                            onClick = { onOpenPlaylist(playlist) },
                            onMoreClick = { onOpenPlaylist(playlist) },
                        )
                    }
                }
            }

            if (!isLocalAccount && account.isSyncing) {""",
        "AccountScreen:body",
    )
    src = replace_once(
        src,
        """                    savedAccounts.forEach { saved ->
                        val isActive = saved.id == Auth.activeAccountId && Auth.isLoggedIn""",
        """                    savedAccounts.forEach { saved ->
                        val isActive = saved.id == Auth.activeAccountId && !isIncognito && (
                            (saved.type == Auth.AccountType.YOUTUBE && Auth.isLoggedIn) ||
                                (saved.type == Auth.AccountType.LOCAL && Auth.activeAccountType == Auth.AccountType.LOCAL)
                            )""",
        "AccountScreen:sheet_isActive",
    )
    src = replace_once(
        src,
        """                                Text(
                                    text = saved.channelName?.takeIf { it.isNotBlank() } ?: "Conta Google",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!saved.handle.isNullOrBlank()) {
                                    Text(
                                        text = saved.handle,
                                        color = MutedText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }""",
        """                                Text(
                                    text = saved.channelName?.takeIf { it.isNotBlank() }
                                        ?: if (saved.type == Auth.AccountType.LOCAL) "Conta local" else "Conta Google",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitleText = if (saved.type == Auth.AccountType.LOCAL) {
                                    "Conta local"
                                } else {
                                    saved.handle?.takeIf { it.isNotBlank() }
                                }
                                if (!subtitleText.isNullOrBlank()) {
                                    Text(
                                        text = subtitleText,
                                        color = MutedText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }""",
        "AccountScreen:sheet_subtitle",
    )
    src = replace_once(
        src,
        """                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showAccountsSheet = false
                                showAddAccountWebView = true
                            }""",
        """                    Spacer(Modifier.height(6.dp))

                    if (!hasLocalAccount) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showAccountsSheet = false
                                    showLocalSetupSheet = true
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(CardSurface)
                                    .border(BorderStroke(1.dp, CardBorder), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = AppIcons.Person,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = "Criar conta local",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showAccountsSheet = false
                                showAddAccountWebView = true
                            }""",
        "AccountScreen:sheet_create_local",
    )
    src = replace_once(
        src,
        """        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )""",
        """        if (showLocalSetupSheet) {
            LocalAccountSetupSheet(
                onCreate = { name, uri ->
                    Auth.createOrUpdateLocalAccount(context, name, uri)
                    showLocalSetupSheet = false
                },
                onSkip = { showLocalSetupSheet = false },
                onGoYouTubeLogin = {
                    showLocalSetupSheet = false
                    showAddAccountWebView = true
                },
            )
        }

        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )""",
        "AccountScreen:render_local_sheet",
    )
    return src


def patch_account_channel_screen(src: str) -> str:
    src = replace_once(
        src,
        "import com.vztechcore.vztune.ui.components.auth.Auth",
        """import com.vztechcore.vztune.ui.components.auth.Auth
import com.vztechcore.vztune.ui.components.auth.LocalAccountSetupSheet""",
        "AccountChannelScreen:import",
    )
    src = replace_once(
        src,
        """    val account by AccountRepo.account.collectAsState()

    val channelName = account.channelName?.takeIf { it.isNotBlank() }
        ?: Auth.channelName?.takeIf { it.isNotBlank() }
        ?: "Meu canal"
    val channelId = account.channelId?.takeIf { it.isNotBlank() }
        ?: Auth.channelId.orEmpty()
    val avatarUrl = account.avatarUrl?.takeIf { it.isNotBlank() }
        ?: Auth.channelAvatarUrl?.takeIf { it.isNotBlank() }
    val bannerUrl = account.bannerUrl?.takeIf { it.isNotBlank() }
        ?: Auth.channelBannerUrl?.takeIf { it.isNotBlank() }
    val handle = Auth.channelHandle?.takeIf { it.isNotBlank() }
        ?: ("@" + channelName.lowercase().replace(Regex("\\\\s+"), ""))
    val description = Auth.channelDescription?.takeIf { it.isNotBlank() }
        ?: "Nenhuma descrição adicionada ao canal."

    var showMoreSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var descriptionExpanded by remember { mutableStateOf(false) }""",
        """    val account by AccountRepo.account.collectAsState()
    val sessionGen by Auth.sessionGeneration.collectAsState()
    val isLocalAccount = sessionGen >= 0L &&
        Auth.activeAccountType == Auth.AccountType.LOCAL &&
        Auth.activeAccountId == Auth.LOCAL_ACCOUNT_ID

    val channelName = if (isLocalAccount) {
        Auth.channelName?.takeIf { it.isNotBlank() } ?: "Conta local"
    } else {
        account.channelName?.takeIf { it.isNotBlank() }
            ?: Auth.channelName?.takeIf { it.isNotBlank() }
            ?: "Meu canal"
    }
    val channelId = if (isLocalAccount) {
        ""
    } else {
        account.channelId?.takeIf { it.isNotBlank() } ?: Auth.channelId.orEmpty()
    }
    val avatarUrl = if (isLocalAccount) {
        Auth.channelAvatarUrl?.takeIf { it.isNotBlank() }
    } else {
        account.avatarUrl?.takeIf { it.isNotBlank() }
            ?: Auth.channelAvatarUrl?.takeIf { it.isNotBlank() }
    }
    val bannerUrl = if (isLocalAccount) {
        null
    } else {
        account.bannerUrl?.takeIf { it.isNotBlank() }
            ?: Auth.channelBannerUrl?.takeIf { it.isNotBlank() }
    }
    val handle = if (isLocalAccount) {
        "Conta local"
    } else {
        Auth.channelHandle?.takeIf { it.isNotBlank() }
            ?: ("@" + channelName.lowercase().replace(Regex("\\\\s+"), ""))
    }
    val description = if (isLocalAccount) {
        "Perfil local salvo somente neste aparelho."
    } else {
        Auth.channelDescription?.takeIf { it.isNotBlank() }
            ?: "Nenhuma descrição adicionada ao canal."
    }

    var showMoreSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var showLocalSetupSheet by remember { mutableStateOf(false) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var descriptionExpanded by remember { mutableStateOf(false) }""",
        "AccountChannelScreen:state",
    )
    src = replace_once(
        src,
        """                        .clickable { openManageChannel(context, channelId) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.Edit2,
                        contentDescription = null,
                        tint = ManageButtonInk,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Gerenciar canal",""",
        """                        .clickable {
                            if (isLocalAccount) showLocalSetupSheet = true
                            else openManageChannel(context, channelId)
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.Edit2,
                        contentDescription = null,
                        tint = ManageButtonInk,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isLocalAccount) "Editar conta local" else "Gerenciar canal",""",
        "AccountChannelScreen:manage_button",
    )
    src = replace_once(
        src,
        """        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )""",
        """        if (showLocalSetupSheet) {
            LocalAccountSetupSheet(
                onCreate = { name, uri ->
                    Auth.createOrUpdateLocalAccount(context, name, uri)
                    showLocalSetupSheet = false
                },
                onSkip = { showLocalSetupSheet = false },
                onGoYouTubeLogin = { showLocalSetupSheet = false },
            )
        }

        ImageViewerOverlay(
            url = viewerImageUrl,
            onDismiss = { viewerImageUrl = null },
        )""",
        "AccountChannelScreen:render_local_sheet",
    )
    return src


def patch_shorts_viewmodel(src: str) -> str:
    src = replace_once(
        src,
        "import com.vztechcore.vztune.data.auth.AccountRepo",
        """import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.Auth
import kotlinx.coroutines.flow.drop""",
        "ShortsViewModel:imports",
    )
    src = replace_once(
        src,
        """        viewModelScope.launch {
            favoriteTracksStore.tracks
                .map { list -> list.map { StoredTrack.from(it).key }.toSet() }
                .collect { keys ->
                    favKeys = keys
                    _state.update { it.copy(isFavorite = keyOf(it.index) in keys) }
                }
        }
    }""",
        """        viewModelScope.launch {
            favoriteTracksStore.tracks
                .map { list -> list.map { StoredTrack.from(it).key }.toSet() }
                .collect { keys ->
                    favKeys = keys
                    _state.update { it.copy(isFavorite = keyOf(it.index) in keys) }
                }
        }
        viewModelScope.launch {
            Auth.sessionGeneration.drop(1).collect {
                _state.update {
                    it.copy(
                        commentLikedIds = emptySet(),
                        commentsError = null,
                    )
                }
                val vid = _state.value.items.getOrNull(_state.value.index)?.id
                if (vid != null && Auth.isLoggedIn) {
                    runCatching { AccountRepo.checkVideo(vid) }
                }
            }
        }
    }""",
        "ShortsViewModel:session_observer",
    )
    return src


def patch_shorts_screen(src: str) -> str:
    src = replace_once(
        src,
        "    val activeVideoId = state.items.getOrNull(pagerState.settledPage)?.id",
        """    val activeVideoId = state.items.getOrNull(pagerState.settledPage)?.id
    val sessionGen by Auth.sessionGeneration.collectAsState()
    val accountState by com.vztechcore.vztune.data.auth.AccountRepo.account.collectAsState()""",
        "ShortsScreen:session_collect",
    )
    src = replace_once(
        src,
        "                        icon = if (activeVideoId != null && Auth.isLiked(activeVideoId)) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,",
        "                        icon = if (sessionGen >= 0L && activeVideoId != null && Auth.isLiked(activeVideoId)) AppIcons.FavoriteFilled else AppIcons.FavoriteOutline,",
        "ShortsScreen:like_icon",
    )
    src = replace_once(
        src,
        """                        label = if (Auth.isLoggedIn && com.vztechcore.vztune.data.auth.AccountRepo.account.collectAsState().value.myComments.any { it.videoId == activeVideoId && it.text.isNotBlank() }) "Comentado" else panelTotal?.let(::vzShortCount) ?: "",""",
        """                        label = if (sessionGen >= 0L && Auth.isLoggedIn && accountState.myComments.any { it.videoId == activeVideoId && it.text.isNotBlank() }) "Comentado" else panelTotal?.let(::vzShortCount) ?: "",""",
        "ShortsScreen:comment_label",
    )
    src = replace_once(
        src,
        "                            ytSubscribed = Auth.isSubscribed(activeVideoId?.let { Auth.shortChannels[it] } ?: activeVideoId),",
        "                            ytSubscribed = sessionGen >= 0L && Auth.isSubscribed(activeVideoId?.let { Auth.shortChannels[it] } ?: activeVideoId),",
        "ShortsScreen:subscribe_button",
    )
    return src


def patch_shorts_comments_panel(src: str) -> str:
    src = replace_once(
        src,
        """    var composerText by rememberSaveable(videoId, Auth.accountRevision) { mutableStateOf("") }
    var replyTo by remember(videoId, Auth.accountRevision) { mutableStateOf<Comment?>(null) }

    val loggedIn = Auth.isLoggedIn
    val account by AccountRepo.account.collectAsState()
    val composerContext = androidx.compose.ui.platform.LocalContext.current
    val cachedAvatar = remember(loggedIn, Auth.accountRevision, account.channelId) {
        if (loggedIn) AccountCacheStore.load(composerContext).let {
            it.avatarUrl.takeIf { _ -> account.channelId == null || it.channelId == account.channelId }
        } else null
    }
    val avatar = listOf(Auth.channelAvatarUrl, account.avatarUrl, cachedAvatar).firstOrNull { !it.isNullOrBlank() }
    LaunchedEffect(loggedIn, Auth.accountRevision) {
        if (loggedIn && avatar == null) Auth.refreshAccountName(composerContext)
    }""",
        """    val sessionGen by Auth.sessionGeneration.collectAsState()
    var composerText by rememberSaveable(videoId, sessionGen) { mutableStateOf("") }
    var replyTo by remember(videoId, sessionGen) { mutableStateOf<Comment?>(null) }

    val loggedIn = sessionGen >= 0L && Auth.isLoggedIn
    val account by AccountRepo.account.collectAsState()
    val composerContext = androidx.compose.ui.platform.LocalContext.current
    val cachedAvatar = remember(loggedIn, sessionGen, account.channelId) {
        if (loggedIn) AccountCacheStore.load(composerContext).let {
            it.avatarUrl.takeIf { _ -> account.channelId == null || it.channelId == account.channelId }
        } else null
    }
    val avatar = listOf(Auth.channelAvatarUrl, account.avatarUrl, cachedAvatar).firstOrNull { !it.isNullOrBlank() }
    LaunchedEffect(loggedIn, sessionGen) {
        if (loggedIn && avatar == null) Auth.refreshAccountName(composerContext)
    }""",
        "ShortsCommentsPanel:session_gen",
    )
    return src


def patch_artist_subscription_state(src: str) -> str:
    src = replace_once(
        src,
        """    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val channelId = state.subscriptionChannelId ?: state.artistId.takeIf(validChannelId::matches)
    val hasAccount = account.isLoggedIn && Auth.isLoggedIn
    val revision = Auth.accountRevision
    var confirmed by remember(channelId, hasAccount, revision) { mutableStateOf<Boolean?>(null) }
    var checking by remember(channelId, hasAccount, revision) { mutableStateOf(false) }
    var request by remember(channelId, hasAccount, revision) { mutableIntStateOf(0) }

    LaunchedEffect(channelId, hasAccount, revision, request) {""",
        """    val account by AccountRepo.account.collectAsStateWithLifecycle()
    val sessionGen by Auth.sessionGeneration.collectAsStateWithLifecycle()
    val channelId = state.subscriptionChannelId ?: state.artistId.takeIf(validChannelId::matches)
    val hasAccount = sessionGen >= 0L && account.isLoggedIn && Auth.isLoggedIn
    val revision = Auth.accountRevision
    var confirmed by remember(channelId, hasAccount, revision, sessionGen) { mutableStateOf<Boolean?>(null) }
    var checking by remember(channelId, hasAccount, revision, sessionGen) { mutableStateOf(false) }
    var request by remember(channelId, hasAccount, revision, sessionGen) { mutableIntStateOf(0) }

    LaunchedEffect(channelId, hasAccount, revision, sessionGen, request) {""",
        "ArtistSubscriptionState:session_gen",
    )
    return src


def patch_artist_screen_sections(src: str) -> str:
    src = replace_once(
        src,
        "import com.vztechcore.vztune.ui.components.auth.Auth\n",
        "import androidx.lifecycle.compose.collectAsStateWithLifecycle\nimport com.vztechcore.vztune.ui.components.auth.Auth\n",
        "ArtistScreenSections:import",
    )
    src = replace_once(
        src,
        """        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val followShape = RoundedCornerShape(50)
            SubscribeButton(
                vzSubscribed = state.isFollowing,
                ytSubscribed = Auth.isSubscribed(state.artistId),
                hasAccount = Auth.isLoggedIn,
                onVzToggle = { onFollowClick() },
                onYtClick = { Auth.openSubscribe(state.artistId) },
                onNeedLogin = { loginGateTitle = "Nao da pra se inscrever no YouTube sem conta"; showLoginGate = true },
            )
        }""",
        """        val sessionGen by Auth.sessionGeneration.collectAsStateWithLifecycle()
        val isOwn = sessionGen >= 0L && Auth.isOwnChannel(state.artistId)
        if (!isOwn) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val followShape = RoundedCornerShape(50)
                SubscribeButton(
                    vzSubscribed = state.isFollowing,
                    ytSubscribed = sessionGen >= 0L && Auth.isSubscribed(state.artistId),
                    hasAccount = sessionGen >= 0L && Auth.isLoggedIn,
                    onVzToggle = { onFollowClick() },
                    onYtClick = { Auth.openSubscribe(state.artistId) },
                    onNeedLogin = { loginGateTitle = "Nao da pra se inscrever no YouTube sem conta"; showLoginGate = true },
                )
            }
        }""",
        "ArtistScreenSections:subscribe",
    )
    return src


def patch_medialist_viewmodel(src: str) -> str:
    src = replace_once(
        src,
        "import kotlinx.coroutines.flow.asStateFlow",
        """import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop""",
        "MediaListViewModel:import_drop",
    )
    src = replace_once(
        src,
        """        viewModelScope.launch {
            favoritesStore.contains(route.id).collect { favorite ->
                _uiState.update { it.copy(isFavorite = favorite) }
            }
        }
    }""",
        """        viewModelScope.launch {
            favoritesStore.contains(route.id).collect { favorite ->
                _uiState.update { it.copy(isFavorite = favorite) }
            }
        }
        viewModelScope.launch {
            Auth.sessionGeneration.drop(1).collect {
                if (!_uiState.value.isLocal && isYouTubePlaylistRoute()) {
                    loadContent()
                }
            }
        }
    }""",
        "MediaListViewModel:session_observer",
    )
    return src


def patch_search_all_sections(src: str) -> str:
    src = replace_once(
        src,
        "    val following by remember(profile.key, follows) { follows(profile) }.collectAsStateWithLifecycle(initialValue = false)",
        """    val following by remember(profile.key, follows) { follows(profile) }.collectAsStateWithLifecycle(initialValue = false)
    val sessionGen by Auth.sessionGeneration.collectAsStateWithLifecycle()""",
        "SearchAllSections:session_collect",
    )
    src = replace_once(
        src,
        """                    ytSubscribed = Auth.isSubscribed(profile.id),
                    hasAccount = Auth.isLoggedIn,""",
        """                    ytSubscribed = sessionGen >= 0L && Auth.isSubscribed(profile.id),
                    hasAccount = sessionGen >= 0L && Auth.isLoggedIn,""",
        "SearchAllSections:subscribe",
    )
    return src


PATCHES = [
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt", patch_playback_chrome),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/AccountScreen.kt", patch_account_screen),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/account/channel/AccountChannelScreen.kt", patch_account_channel_screen),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt", patch_shorts_viewmodel),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt", patch_shorts_screen),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/components/comments/ShortsCommentsPanel.kt", patch_shorts_comments_panel),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistSubscriptionState.kt", patch_artist_subscription_state),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreenSections.kt", patch_artist_screen_sections),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/medialist/MediaListViewModel.kt", patch_medialist_viewmodel),
    ("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchAllSections.kt", patch_search_all_sections),
]


def main() -> None:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path.cwd()
    if not (root / "app/src/main/kotlin").is_dir():
        raise SystemExit(f"Diretório inválido do projeto VzTune: {root}")
    print(f"Aplicando Fase 2 (Multi-Conta UI) em: {root}")
    for rel_path, fn in PATCHES:
        patch_file(root, rel_path, fn)
    print("\nFase 2 aplicada com sucesso! (10 arquivos atualizados)")


if __name__ == "__main__":
    main()