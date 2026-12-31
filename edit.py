#!/usr/bin/env python3
"""
Part 2:
  1. Reuse ShortsScreen + ShortsViewModel for Routes.Feed (delete FeedScreen.kt).
     - Normal Shorts keep exact existing behavior (no prefetch, fixed route).
     - Feed mode loads infinite mixed batches (30% Explore / 30% Topics / 25% Channels / 15% Related),
       enables prefetchAround, and records SeenShortsStore + ShortInterestStore signals.
  2. Remove PlaybackErrorDrawer.kt (move PlaybackWarningOrange + StarAlertIcon to MiniPlayerBar.kt,
     remove drawer call from PlaybackChrome.kt).
  3. Reuse InfoBar / InfoCenter for playback failures (NO inline retry button) and add
     ACCESS_NETWORK_STATE check (ONLINE / WEAK / OFFLINE) for clear error messages and (!) sheet tips.

Run from the VzTune repository root:
    python3 edit_part2_feed_and_infobar.py

Idempotent: safe to re-run after applying.
"""
from __future__ import annotations

import os
import sys
from pathlib import Path


def replace_once(text: str, old: str, new: str, label: str) -> tuple[str, bool]:
    if new and new in text:
        return text, False
    count = text.count(old)
    if count == 0:
        raise RuntimeError(f"Trecho não encontrado ({label}). Verifique se a Parte 1 foi aplicada.")
    if count > 1:
        raise RuntimeError(f"Trecho ambíguo ({count}x) em {label}.")
    return text.replace(old, new, 1), True


def write_if_changed(path: Path, old: str, new: str, changed: list[str]) -> None:
    if new != old:
        path.write_text(new, encoding="utf-8")
        changed.append(str(path))


def update_mini_player_bar(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/player/MiniPlayerBar.kt"
    orig = p.read_text(encoding="utf-8")
    if "fun StarAlertIcon(" in orig:
        return
    txt = orig
    txt, _ = replace_once(
        txt,
        "import androidx.compose.ui.unit.dp\n",
        "import androidx.compose.ui.unit.Dp\nimport androidx.compose.ui.unit.dp\nimport kotlin.math.PI\nimport kotlin.math.cos\nimport kotlin.math.sin\n",
        "MiniPlayerBar imports",
    )
    txt += """
val PlaybackWarningOrange: Color = Color(0xFFFF8C1A)

@Composable
fun StarAlertIcon(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = PlaybackWarningOrange,
) {
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension * 0.48f
        val innerR = this.size.minDimension * 0.30f
        val points = 8
        val path = Path()
        for (i in 0 until points * 2) {
            val angle = (i * PI / points) - (PI / 2.0)
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path = path, color = color)

        val strokeWidth = (this.size.minDimension * 0.11f).coerceAtLeast(2f)
        drawLine(
            color = Color(0xFF1A1410),
            start = Offset(cx, cy - outerR * 0.34f),
            end = Offset(cx, cy + outerR * 0.10f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color(0xFF1A1410),
            radius = strokeWidth * 0.58f,
            center = Offset(cx, cy + outerR * 0.34f),
        )
    }
}
"""
    write_if_changed(p, orig, txt, changed)


def update_playback_chrome(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/PlaybackChrome.kt"
    orig = p.read_text(encoding="utf-8")
    if "PlaybackErrorDrawer" not in orig:
        return
    txt = orig
    txt, _ = replace_once(
        txt,
        "import com.vztechcore.vztune.ui.components.player.PlaybackErrorDrawer\n",
        "",
        "PlaybackChrome remove PlaybackErrorDrawer import",
    )
    txt, _ = replace_once(
        txt,
        """            if (track != null) {
                PlaybackErrorDrawer(
                    hasFailed = playback.hasFailed,
                    failureId = playback.failureId,
                    onRetryClick = miniPlayerVm::retry,
                )
            }
""",
        "",
        "PlaybackChrome remove PlaybackErrorDrawer call",
    )
    write_if_changed(p, orig, txt, changed)


def update_info_bar(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/notifications/InfoBar.kt"
    orig = p.read_text(encoding="utf-8")
    if "PLAYBACK," in orig:
        return
    txt, _ = replace_once(
        orig,
        "enum class InfoAction { COMMENT, LIKE_COMMENT, LIKE, SUBSCRIBE, PLAYLIST, YTMUSIC, GENERIC }",
        "enum class InfoAction { COMMENT, LIKE_COMMENT, LIKE, SUBSCRIBE, PLAYLIST, YTMUSIC, PLAYBACK, GENERIC }",
        "InfoBar InfoAction.PLAYBACK",
    )
    write_if_changed(p, orig, txt, changed)


def update_info_bar_content(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/notifications/InfoBarContent.kt"
    orig = p.read_text(encoding="utf-8")
    if "enum class NetworkStatus" in orig:
        return
    txt = orig
    txt, _ = replace_once(
        txt,
        "import androidx.compose.ui.platform.LocalContext\n",
        "import android.content.Context\nimport android.net.ConnectivityManager\nimport android.net.NetworkCapabilities\nimport androidx.compose.ui.platform.LocalContext\n",
        "InfoBarContent network imports",
    )
    txt, _ = replace_once(
        txt,
        "data class ErrorReason(val title: String, val body: String)\n\n/** Motivos possíveis — são possibilidades, não certeza. Ordem: código HTTP primeiro. */\nfun errorReasons(action: InfoAction, code: String?): List<ErrorReason> {",
        """enum class NetworkStatus { ONLINE, WEAK, OFFLINE }

/** Verifica estado da rede usando ACCESS_NETWORK_STATE (já declarado no Manifest). */
fun checkNetworkStatus(context: Context): NetworkStatus = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return NetworkStatus.ONLINE
    val net = cm.activeNetwork ?: return NetworkStatus.OFFLINE
    val caps = cm.getNetworkCapabilities(net) ?: return NetworkStatus.OFFLINE
    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
        return NetworkStatus.OFFLINE
    }
    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
        return NetworkStatus.WEAK
    }
    val downKbps = caps.linkDownstreamBandwidthKbps
    if (downKbps in 1..400) NetworkStatus.WEAK else NetworkStatus.ONLINE
}.getOrDefault(NetworkStatus.ONLINE)

data class ErrorReason(val title: String, val body: String)

/** Motivos possíveis — são possibilidades, não certeza. Ordem: código HTTP primeiro. */
fun errorReasons(
    action: InfoAction,
    code: String?,
    networkStatus: NetworkStatus = NetworkStatus.ONLINE,
): List<ErrorReason> {""",
        "InfoBarContent NetworkStatus and errorReasons signature",
    )
    txt, _ = replace_once(
        txt,
        """        InfoAction.GENERIC -> {""",
        """        InfoAction.PLAYBACK -> {
            when (networkStatus) {
                NetworkStatus.OFFLINE -> list += ErrorReason(
                    "Sem conexão com a internet",
                    "O celular está sem Wi-Fi e sem dados móveis ativos. Ative a internet e tente novamente.",
                )
                NetworkStatus.WEAK -> list += ErrorReason(
                    "Conexão fraca ou instável",
                    "A sua rede está lenta ou oscilando, o que impediu o carregamento dessa faixa. Melhore o sinal ou troque de rede e tente novamente.",
                )
                NetworkStatus.ONLINE -> Unit
            }
            list += ErrorReason(
                "Não encontrado após 3 tentativas",
                "O app tentou buscar essa faixa em múltiplas fontes (InnerTube, NewPipe e alternativas), mas nenhuma retornou um áudio reproduzível.",
            )
            list += ErrorReason(
                "Tente novamente pelo player",
                "Toque no ícone laranja de alerta no mini player ou na faixa para fazer uma nova tentativa manual.",
            )
        }
        InfoAction.GENERIC -> {""",
        "InfoBarContent InfoAction.PLAYBACK reasons",
    )
    txt, _ = replace_once(
        txt,
        "    val reasons = remember(message) { errorReasons(message.action, message.errorCode) }",
        """    val networkStatus = remember(message) { checkNetworkStatus(context) }
    val reasons = remember(message, networkStatus) { errorReasons(message.action, message.errorCode, networkStatus) }""",
        "InfoBarContent ErrorReasonsSheet networkStatus",
    )
    txt, _ = replace_once(
        txt,
        """            if (message.errorCode != null) {
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(50), color = Color(0xFFFF453A).copy(alpha = 0.16f)) {
                    Text(
                        "Erro HTTP ${message.errorCode}",
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold,
                    )
                }
            }""",
        """            if (message.errorCode != null) {
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(50), color = Color(0xFFFF453A).copy(alpha = 0.16f)) {
                    Text(
                        "Erro HTTP ${message.errorCode}",
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (message.action == InfoAction.PLAYBACK && networkStatus != NetworkStatus.ONLINE) {
                Spacer(Modifier.height(10.dp))
                val netLabel = if (networkStatus == NetworkStatus.OFFLINE) "Sem conexão" else "Conexão fraca"
                Surface(shape = RoundedCornerShape(50), color = Color(0xFFFF9F0A).copy(alpha = 0.18f)) {
                    Text(
                        netLabel,
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFB74D), fontWeight = FontWeight.Bold,
                    )
                }
            }""",
        "InfoBarContent ErrorReasonsSheet network chip",
    )
    txt, _ = replace_once(
        txt,
        """            val tips = if (message.action == InfoAction.YTMUSIC) {
                listOf(
                    "Aguarda alguns segundos antes de fazer outra busca.",
                    "Evita trocar rápido demais entre abas para não gerar rajadas.",
                    "Se estiver nos dados móveis, testa no Wi-Fi (ou ativa/desativa modo avião para renovar o IP).",
                    "Copia o log acima para ver o motivo exato devolvido pelo servidor.",
                )
            } else {
                listOf(
                    "Espera um pouco e tenta de novo.",
                    "Tenta sem link ou número no texto.",
                    "Reconecta a conta, se ela tiver desconectado.",
                    "Testa a mesma ação no app do YouTube, pra ver se é do app ou da conta.",
                )
            }""",
        """            val tips = when (message.action) {
                InfoAction.YTMUSIC -> listOf(
                    "Aguarda alguns segundos antes de fazer outra busca.",
                    "Evita trocar rápido demais entre abas para não gerar rajadas.",
                    "Se estiver nos dados móveis, testa no Wi-Fi (ou ativa/desativa modo avião para renovar o IP).",
                    "Copia o log acima para ver o motivo exato devolvido pelo servidor.",
                )
                InfoAction.PLAYBACK -> buildList {
                    if (networkStatus == NetworkStatus.OFFLINE) {
                        add("Ative o Wi-Fi ou os dados móveis e tente novamente.")
                    } else if (networkStatus == NetworkStatus.WEAK) {
                        add("Sua conexão parece fraca: aproxime-se do Wi-Fi ou troque de rede.")
                    }
                    add("Toque no ícone laranja de alerta no player (ou na faixa) para tentar novamente.")
                    add("Se continuar falhando, o áudio pode estar indisponível ou restrito no momento.")
                }
                else -> listOf(
                    "Espera um pouco e tenta de novo.",
                    "Tenta sem link ou número no texto.",
                    "Reconecta a conta, se ela tiver desconectado.",
                    "Testa a mesma ação no app do YouTube, pra ver se é do app ou da conta.",
                )
            }""",
        "InfoBarContent ErrorReasonsSheet tips when",
    )
    write_if_changed(p, orig, txt, changed)


def update_main_view_model(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/main/MainViewModel.kt"
    orig = p.read_text(encoding="utf-8")
    if "lastShownFailureId" in orig:
        return
    txt = orig
    txt, _ = replace_once(
        txt,
        "import androidx.lifecycle.ViewModel\n",
        "import android.content.Context\nimport androidx.lifecycle.ViewModel\n",
        "MainViewModel Context import",
    )
    txt, _ = replace_once(
        txt,
        "import com.vztechcore.vztune.ui.components.notifications.InfoCenter\n",
        "import com.vztechcore.vztune.ui.components.notifications.InfoCenter\nimport com.vztechcore.vztune.ui.components.notifications.NetworkStatus\nimport com.vztechcore.vztune.ui.components.notifications.checkNetworkStatus\nimport dagger.hilt.android.qualifiers.ApplicationContext\n",
        "MainViewModel NetworkStatus imports",
    )
    txt, _ = replace_once(
        txt,
        """class MainViewModel @Inject constructor(
    appSettingsStore: AppSettingsStore,""",
        """class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    appSettingsStore: AppSettingsStore,""",
        "MainViewModel inject context",
    )
    txt, _ = replace_once(
        txt,
        """    init {
        viewModelScope.launch {
            ytMusicRepository.errorEvents.collect { event ->
                InfoCenter.showError(
                    channel = InfoCenter.GLOBAL,
                    text = event.userMessage,
                    action = InfoAction.YTMUSIC,
                    errorCode = event.httpCode,
                    detailsLog = event.logText,
                )
            }
        }
    }""",
        """    private var lastShownFailureId = 0L

    init {
        viewModelScope.launch {
            ytMusicRepository.errorEvents.collect { event ->
                InfoCenter.showError(
                    channel = InfoCenter.GLOBAL,
                    text = event.userMessage,
                    action = InfoAction.YTMUSIC,
                    errorCode = event.httpCode,
                    detailsLog = event.logText,
                )
            }
        }
        viewModelScope.launch {
            playbackState.collect { state ->
                if (state.hasFailed && state.failureId > 0L && state.failureId != lastShownFailureId) {
                    lastShownFailureId = state.failureId
                    val netStatus = checkNetworkStatus(context)
                    val text = when (netStatus) {
                        NetworkStatus.OFFLINE -> "Sem conexão para tocar essa faixa."
                        NetworkStatus.WEAK -> "Conexão fraca. Não foi possível carregar."
                        NetworkStatus.ONLINE -> "Não foi encontrado. Tente novamente."
                    }
                    InfoCenter.showError(
                        channel = InfoCenter.GLOBAL,
                        text = text,
                        action = InfoAction.PLAYBACK,
                    )
                }
            }
        }
    }""",
        "MainViewModel observe playbackState.failureId",
    )
    write_if_changed(p, orig, txt, changed)


def update_shorts_view_model(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt"
    orig = p.read_text(encoding="utf-8")
    if "isFeedMode" in orig:
        return
    txt = orig

    # Imports
    txt, _ = replace_once(
        txt,
        "import com.vztechcore.vztune.data.prefs.store.FollowedArtistsStore\n",
        """import com.vztechcore.vztune.data.prefs.store.FollowedArtistsStore
import com.vztechcore.vztune.data.prefs.store.SearchHistoryStore
import com.vztechcore.vztune.data.prefs.store.SeenShortsStore
import com.vztechcore.vztune.data.prefs.store.ShortInterestStore
import com.vztechcore.vztune.data.prefs.store.ShortSignal
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlin.random.Random
""",
        "ShortsViewModel feed imports",
    )

    # ShortsUiState fields
    txt, _ = replace_once(
        txt,
        "    val verifiedKind: VerifiedKind = VerifiedKind.NONE,\n)",
        """    val verifiedKind: VerifiedKind = VerifiedKind.NONE,
    val isFeedMode: Boolean = false,
    val isFeedLoadingMore: Boolean = false,
    val feedError: String? = null,
)""",
        "ShortsViewModel ShortsUiState feed fields",
    )

    # Constructor dependencies
    txt, _ = replace_once(
        txt,
        """    private val libraryCache: LibraryCache,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {""",
        """    private val libraryCache: LibraryCache,
    private val youTubeRepository: YouTubeRepository,
    private val seenShortsStore: SeenShortsStore,
    private val interestStore: ShortInterestStore,
    private val searchHistoryStore: SearchHistoryStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {""",
        "ShortsViewModel constructor feed stores",
    )

    # Route detection: null means hosted on Routes.Feed
    txt, _ = replace_once(
        txt,
        """    private val route = savedStateHandle.toRoute<Routes.Shorts>()
    private var items: List<Track> = ShortsFeed.get(route.feedKey)""",
        """    private val shortsRoute: Routes.Shorts? = runCatching { savedStateHandle.toRoute<Routes.Shorts>() }.getOrNull()
    private val isFeedMode: Boolean = shortsRoute == null
    private val route: Routes.Shorts = shortsRoute ?: Routes.Shorts(
        feedKey = "",
        startIndex = 0,
        channelId = "",
        channelName = "",
    )
    private var items: List<Track> = if (isFeedMode) emptyList() else ShortsFeed.get(route.feedKey)
    private val feedSessionIds = LinkedHashSet<String>()
    private val feedExhaustedQueries = mutableSetOf<String>()
    private val feedLoadedQueryPages = mutableMapOf<String, Int>()
    private var feedExploreCursor = Random.nextInt(FEED_EXPLORE_SEEDS.size)
    private var feedSignalJob: Job? = null
    private var feedCurrentEnteredAtMs: Long = 0L
    private var feedReportedHalf: Boolean = false
    private var feedReportedCompleted: Boolean = false
    private var feedReportedRewatch: Boolean = false
    private var feedLastTrack: Track? = null""",
        "ShortsViewModel isFeedMode detection",
    )

    # _state initial value
    txt, _ = replace_once(
        txt,
        """            isLoading = items.isNotEmpty(),
            qualityMode = loadMode(),
        )""",
        """            isLoading = isFeedMode || items.isNotEmpty(),
            qualityMode = loadMode(),
            isFeedMode = isFeedMode,
        )""",
        "ShortsViewModel initial _state isFeedMode",
    )

    # init: load feed batch if isFeedMode, follow channel id dynamically
    txt, _ = replace_once(
        txt,
        """        viewModelScope.launch {
            followedStore.isFollowing(route.channelId).collect { f ->
                _state.update { it.copy(isFollowing = f) }
            }
        }""",
        """        if (isFeedMode) {
            viewModelScope.launch {
                seenShortsStore.ensureLoaded()
                interestStore.ensureLoaded()
                loadNextFeedBatch(initial = true)
            }
        } else {
            viewModelScope.launch {
                followedStore.isFollowing(route.channelId).collect { f ->
                    _state.update { it.copy(isFollowing = f) }
                }
            }
        }""",
        "ShortsViewModel init feed load",
    )

    # Enable prefetchAround ONLY in Feed mode
    txt, _ = replace_once(
        txt,
        """        // SINGLE: sem feed, sem prefetch. So carrega o Short atual.
        return""",
        """        // Prefetch ativo apenas no modo Feed; Shorts normal mantem carregamento unico.
        if (!isFeedMode) return""",
        "ShortsViewModel enable prefetchAround in Feed",
    )

    # retryCurrent handles empty Feed retry
    txt, _ = replace_once(
        txt,
        """    fun retryCurrent() {
        val idx = _state.value.index
        val track = items.getOrNull(idx) ?: return""",
        """    fun retryCurrent() {
        if (isFeedMode && items.isEmpty()) {
            loadNextFeedBatch(initial = true)
            return
        }
        val idx = _state.value.index
        val track = items.getOrNull(idx) ?: return""",
        "ShortsViewModel retryCurrent empty Feed",
    )

    # Update channelId in Feed mode once resolved by loadChannelVerification
    txt, _ = replace_once(
        txt,
        """            fun showVerification(kind: VerifiedKind) {
                _state.update { current ->
                    if (current.index == index && items.getOrNull(index)?.id == videoId) {
                        current.copy(verifiedKind = current.verifiedKind.mergeVerification(kind))
                    } else current
                }
            }""",
        """            if (isFeedMode) {
                _state.update { current ->
                    if (current.index == index && items.getOrNull(index)?.id == videoId) {
                        current.copy(channelId = id)
                    } else current
                }
                viewModelScope.launch {
                    val following = runCatching { followedStore.isFollowing(id).first() }.getOrDefault(false)
                    _state.update { current ->
                        if (current.index == index && items.getOrNull(index)?.id == videoId) {
                            current.copy(isFollowing = following)
                        } else current
                    }
                }
            }
            fun showVerification(kind: VerifiedKind) {
                _state.update { current ->
                    if (current.index == index && items.getOrNull(index)?.id == videoId) {
                        current.copy(verifiedKind = current.verifiedKind.mergeVerification(kind))
                    } else current
                }
            }""",
        "ShortsViewModel Feed channelId resolution",
    )

    # Record SeenShortsStore + ShortInterestStore signals in onPageSettled when isFeedMode
    txt, _ = replace_once(
        txt,
        """        loadChannelVerification(track.id, index)
loadJob?.cancel()""",
        """        if (isFeedMode) {
            val prev = feedLastTrack
            if (prev != null && prev.id != track.id) {
                val watchedMs = System.currentTimeMillis() - feedCurrentEnteredAtMs
                if (watchedMs < 2_000L && !feedReportedHalf) {
                    viewModelScope.launch { interestStore.recordSignal(prev, ShortSignal.SKIP_FAST) }
                }
            }
            feedLastTrack = track
            feedCurrentEnteredAtMs = System.currentTimeMillis()
            feedReportedHalf = false
            feedReportedCompleted = false
            feedReportedRewatch = false
            viewModelScope.launch { seenShortsStore.markSeen(track.id) }
            if (items.size - index <= FEED_PREFETCH_THRESHOLD) {
                loadNextFeedBatch(initial = false)
            }
            startFeedSignalObserver(track)
        }
        loadChannelVerification(track.id, index)
loadJob?.cancel()""",
        "ShortsViewModel onPageSettled Feed tracking",
    )

    # Keep channelId blank until resolved when switching shorts in Feed mode
    txt, _ = replace_once(
        txt,
        """                channelName = if (route.channelId.isBlank()) track.artist else it.channelName,""",
        """                channelId = if (isFeedMode) (shortChannelIds[track.id] ?: "") else it.channelId,
                channelName = if (route.channelId.isBlank()) track.artist else it.channelName,""",
        "ShortsViewModel reset channelId in Feed mode",
    )

    # Record LIKED signal when favoriting in Feed mode
    txt, _ = replace_once(
        txt,
        """    fun toggleFavorite() {
        val track = items.getOrNull(_state.value.index) ?: return
        viewModelScope.launch { favoriteTracksStore.toggle(track.copy(libraryKind = LibraryMediaKind.SHORT)) }
    }""",
        """    fun toggleFavorite() {
        val track = items.getOrNull(_state.value.index) ?: return
        val wasFav = keyOf(_state.value.index) in favKeys
        viewModelScope.launch {
            favoriteTracksStore.toggle(track.copy(libraryKind = LibraryMediaKind.SHORT))
            if (isFeedMode && !wasFav) {
                interestStore.recordSignal(track, ShortSignal.LIKED)
            }
        }
    }""",
        "ShortsViewModel toggleFavorite Feed signal",
    )

    # Allow toggleFollow in Feed mode using current state channelId/name/avatar
    txt, _ = replace_once(
        txt,
        """    fun toggleFollow() {
        if (route.channelId.isBlank()) return
        viewModelScope.launch {
            followedStore.toggle(
                FollowedArtist(
                    id = route.channelId,
                    name = route.channelName,
                    thumbnailUrl = route.channelAvatarUrl,
                    isYouTubeChannel = true,
                )
            )
        }
    }""",
        """    fun toggleFollow() {
        val targetId = if (isFeedMode) _state.value.channelId else route.channelId
        val targetName = if (isFeedMode) _state.value.channelName else route.channelName
        val targetAvatar = if (isFeedMode) _state.value.channelAvatarUrl else route.channelAvatarUrl
        if (targetId.isBlank()) return
        viewModelScope.launch {
            followedStore.toggle(
                FollowedArtist(
                    id = targetId,
                    name = targetName,
                    thumbnailUrl = targetAvatar,
                    isYouTubeChannel = true,
                )
            )
            if (isFeedMode) {
                val nowFollowing = runCatching { followedStore.isFollowing(targetId).first() }.getOrDefault(false)
                _state.update { it.copy(isFollowing = nowFollowing) }
            }
        }
    }""",
        "ShortsViewModel toggleFollow Feed support",
    )

    # Cancel feedSignalJob in onCleared
    txt, _ = replace_once(
        txt,
        """    override fun onCleared() {
        loadJob?.cancel()""",
        """    override fun onCleared() {
        feedSignalJob?.cancel()
        loadJob?.cancel()""",
        "ShortsViewModel onCleared cancel feedSignalJob",
    )

    # Append Feed batch loading and signal helpers before final closing brace of class ShortsViewModel
    feed_helpers = """
    private fun startFeedSignalObserver(track: Track) {
        feedSignalJob?.cancel()
        feedSignalJob = viewModelScope.launch {
            var lastPos = 0L
            while (currentVideoId == track.id || items.getOrNull(_state.value.index)?.id == track.id) {
                delay(500L)
                val dur = player.duration
                val pos = player.currentPosition
                if (dur > 0L) {
                    if (!feedReportedHalf && pos >= dur * 0.5) {
                        feedReportedHalf = true
                        interestStore.recordSignal(track, ShortSignal.HALF_WATCH)
                    }
                    if (!feedReportedCompleted && pos >= dur * 0.92) {
                        feedReportedCompleted = true
                        interestStore.recordSignal(track, ShortSignal.COMPLETED)
                    }
                    if (feedReportedCompleted && !feedReportedRewatch && lastPos > dur * 0.7 && pos < dur * 0.2) {
                        feedReportedRewatch = true
                        interestStore.recordSignal(track, ShortSignal.REWATCHED)
                    }
                }
                lastPos = pos
            }
        }
    }

    private fun loadNextFeedBatch(initial: Boolean) {
        val current = _state.value
        if (current.isFeedLoadingMore) return
        _state.update {
            it.copy(
                isLoading = initial && it.items.isEmpty(),
                isFeedLoadingMore = !initial,
                feedError = null,
            )
        }
        viewModelScope.launch {
            val queries = buildFeedBatchQueries()
            val fetched = coroutineScope {
                queries.map { (bucket, query) ->
                    async { bucket to fetchFeedShortsForQuery(query) }
                }.awaitAll()
            }
            val byBucket = mutableMapOf<FeedBucket, MutableList<Track>>()
            FeedBucket.entries.forEach { byBucket[it] = mutableListOf() }
            for ((bucket, tracks) in fetched) {
                for (t in tracks) {
                    if (t.id.isBlank() || t.id in feedSessionIds || seenShortsStore.hasSeen(t.id)) continue
                    byBucket[bucket]?.add(t)
                }
            }
            // Mix ratios: 30% Explore/Novelty, 30% Topics, 25% Channels, 15% Related
            val mixed = mixFeedWithDiversity(
                explore = byBucket[FeedBucket.EXPLORE].orEmpty().shuffled(),
                topics = byBucket[FeedBucket.TOPICS].orEmpty().shuffled(),
                channels = byBucket[FeedBucket.CHANNELS].orEmpty().shuffled(),
                related = byBucket[FeedBucket.RELATED].orEmpty().shuffled(),
            )
            mixed.forEach { feedSessionIds.add(it.id) }
            val wasEmpty = items.isEmpty()
            items = items + mixed
            _state.update { state ->
                state.copy(
                    items = items,
                    isLoading = if (wasEmpty && items.isNotEmpty()) true else false,
                    isFeedLoadingMore = false,
                    feedError = if (items.isEmpty()) "Não foi possível carregar o Feed agora." else null,
                )
            }
            if (wasEmpty && items.isNotEmpty()) {
                onPageSettled(0, forceReload = true)
            }
        }
    }

    private suspend fun buildFeedBatchQueries(): List<Pair<FeedBucket, String>> {
        val result = mutableListOf<Pair<FeedBucket, String>>()
        repeat(2) { result += FeedBucket.EXPLORE to nextFeedExploreSeed() }

        val topTopics = interestStore.topTopics(limit = 6).filter { it !in feedExhaustedQueries }
        if (topTopics.isNotEmpty()) {
            topTopics.shuffled().take(2).forEach { topic ->
                result += FeedBucket.TOPICS to "#$topic shorts"
            }
        } else {
            result += FeedBucket.EXPLORE to nextFeedExploreSeed()
        }

        val followedNames = runCatching { followedStore.items.first().map { it.name } }.getOrDefault(emptyList())
        val channelSeeds = (interestStore.topChannels(limit = 4) + followedNames)
            .filter { it.isNotBlank() && it !in feedExhaustedQueries }
            .distinct()
        if (channelSeeds.isNotEmpty()) {
            channelSeeds.shuffled().take(2).forEach { ch ->
                result += FeedBucket.CHANNELS to "$ch shorts"
            }
        } else {
            result += FeedBucket.EXPLORE to nextFeedExploreSeed()
        }

        val recentQueries = runCatching { searchHistoryStore.history.first() }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() && it !in feedExhaustedQueries }
        if (recentQueries.isNotEmpty()) {
            result += FeedBucket.RELATED to "${recentQueries.random()} shorts"
        } else {
            result += FeedBucket.EXPLORE to nextFeedExploreSeed()
        }
        return result.distinctBy { it.second.lowercase() }
    }

    private suspend fun fetchFeedShortsForQuery(query: String): List<Track> {
        val key = "feed-v1:${query.lowercase()}"
        val pageIndex = feedLoadedQueryPages[key] ?: 0
        val res = runCatching {
            youTubeRepository.searchShorts(
                query = query,
                loadMore = pageIndex > 0,
                pageSize = 30,
                searchId = key,
            )
        }.getOrNull() ?: return emptyList()
        feedLoadedQueryPages[key] = pageIndex + 1
        if (!res.hasMore && res.items.isEmpty()) {
            feedExhaustedQueries.add(query)
        }
        return res.items.map { it.track }
    }

    private fun mixFeedWithDiversity(
        explore: List<Track>,
        topics: List<Track>,
        channels: List<Track>,
        related: List<Track>,
    ): List<Track> {
        val pattern = listOf(
            FeedBucket.EXPLORE,
            FeedBucket.TOPICS,
            FeedBucket.CHANNELS,
            FeedBucket.EXPLORE,
            FeedBucket.TOPICS,
            FeedBucket.RELATED,
            FeedBucket.EXPLORE,
            FeedBucket.CHANNELS,
            FeedBucket.TOPICS,
            FeedBucket.RELATED,
        )
        val queues = mapOf(
            FeedBucket.EXPLORE to ArrayDeque(explore),
            FeedBucket.TOPICS to ArrayDeque(topics),
            FeedBucket.CHANNELS to ArrayDeque(channels),
            FeedBucket.RELATED to ArrayDeque(related),
        )
        val output = mutableListOf<Track>()
        val seenHere = mutableSetOf<String>()
        val recentChannels = ArrayDeque<String>()
        var idx = 0
        while (queues.values.any { it.isNotEmpty() } && output.size < FEED_MAX_BATCH_SIZE) {
            val preferred = pattern[idx % pattern.size]
            idx++
            val candidate = pickFeedNext(queues[preferred]!!, seenHere, recentChannels)
                ?: queues.values.firstNotNullOfOrNull { q -> pickFeedNext(q, seenHere, recentChannels) }
                ?: queues.values.firstOrNull { it.isNotEmpty() }?.removeFirstOrNull()
                ?: break
            if (seenHere.add(candidate.id)) {
                output.add(candidate)
                val ch = candidate.artist.trim().lowercase()
                if (ch.isNotBlank()) {
                    recentChannels.addLast(ch)
                    if (recentChannels.size > 3) recentChannels.removeFirst()
                }
            }
        }
        return output
    }

    private fun pickFeedNext(
        queue: ArrayDeque<Track>,
        seenHere: Set<String>,
        recentChannels: ArrayDeque<String>,
    ): Track? {
        val iterator = queue.iterator()
        while (iterator.hasNext()) {
            val t = iterator.next()
            if (t.id in seenHere) {
                iterator.remove()
                continue
            }
            val ch = t.artist.trim().lowercase()
            if (ch.isBlank() || ch !in recentChannels) {
                iterator.remove()
                return t
            }
        }
        return null
    }

    private fun nextFeedExploreSeed(): String {
        val seed = FEED_EXPLORE_SEEDS[feedExploreCursor % FEED_EXPLORE_SEEDS.size]
        feedExploreCursor++
        return seed
    }

    private enum class FeedBucket { EXPLORE, TOPICS, CHANNELS, RELATED }

    private companion object {
        const val FEED_PREFETCH_THRESHOLD = 8
        const val FEED_MAX_BATCH_SIZE = 32
        val FEED_EXPLORE_SEEDS = listOf(
            "viral shorts brasil",
            "engraçado shorts",
            "curiosidades shorts",
            "tecnologia shorts",
            "musica shorts brasil",
            "gaming shorts brasil",
            "esportes shorts",
            "receitas rapidas shorts",
            "ciência shorts",
            "dicas celular shorts",
            "filmes series shorts",
            "viagem shorts brasil",
            "carros shorts",
            "fitness shorts",
        )
    }
"""
    txt, _ = replace_once(
        txt,
        """    override fun onCleared() {
        feedSignalJob?.cancel()
        loadJob?.cancel()
        libraryCache.unpin("shorts")
        player.release() // devolve o foco de audio -> musica principal retoma.
        super.onCleared()
    }
}""",
        """    override fun onCleared() {
        feedSignalJob?.cancel()
        loadJob?.cancel()
        libraryCache.unpin("shorts")
        player.release() // devolve o foco de audio -> musica principal retoma.
        super.onCleared()
    }
""" + feed_helpers + "}",
        "ShortsViewModel append feed helpers",
    )

    write_if_changed(p, orig, txt, changed)


def update_shorts_screen(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
    orig = p.read_text(encoding="utf-8")
    if "isFeedMode: Boolean = false" in orig:
        return
    txt = orig

    txt, _ = replace_once(
        txt,
        "    onOpenCommentAuthor: (String, String, String?) -> Unit = { _, _, _ -> },\n)",
        "    onOpenCommentAuthor: (String, String, String?) -> Unit = { _, _, _ -> },\n    isFeedMode: Boolean = false,\n)",
        "ShortsScreen isFeedMode param",
    )

    # Empty state: loading spinner for Feed, retry without Back button for Feed
    txt, _ = replace_once(
        txt,
        """    if (state.items.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nenhum Short para mostrar", color = Color.White.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onBackClick) { Text("Voltar", color = Color.White) }
            }
        }
        return
    }""",
        """    if (state.items.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            if (isFeedMode && state.isLoading) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Loading()
                    Spacer(Modifier.height(12.dp))
                    Text("Carregando Feed...", color = Color.White.copy(alpha = 0.75f))
                }
            } else if (isFeedMode) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 32.dp)) {
                    Text(state.feedError ?: "Nenhum Short encontrado agora.", color = Color.White.copy(alpha = 0.85f))
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onRetry) { Text("Tentar de novo", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Nenhum Short para mostrar", color = Color.White.copy(alpha = 0.7f))
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onBackClick) { Text("Voltar", color = Color.White) }
                }
            }
        }
        return
    }""",
        "ShortsScreen empty state for Feed",
    )

    # Docked bottom bar clearance in Feed mode
    txt, _ = replace_once(
        txt,
        """    val commentsHeight = LocalConfiguration.current.screenHeightDp.dp * 0.68f""",
        """    val feedBottomInset = if (isFeedMode) 56.dp else 0.dp
    val commentsHeight = LocalConfiguration.current.screenHeightDp.dp * 0.68f""",
        "ShortsScreen feedBottomInset",
    )

    # Hide Back button in Feed mode (main tab)
    txt, _ = replace_once(
        txt,
        """                    ShortsCircleButton(AppIcons.ArrowBackIos, "Voltar", onBackClick)""",
        """                    if (!isFeedMode) {
                        ShortsCircleButton(AppIcons.ArrowBackIos, "Voltar", onBackClick)
                    }""",
        "ShortsScreen hide back button in Feed",
    )

    # Adjust overlay padding above docked bottom bar in Feed mode
    txt, _ = replace_once(
        txt,
        """                    Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 46.dp),""",
        """                    Modifier.align(Alignment.BottomEnd).let { if (isFeedMode) it.navigationBarsPadding() else it }.padding(end = 10.dp, bottom = 46.dp + feedBottomInset),""",
        "ShortsScreen actions column Feed padding",
    )
    txt, _ = replace_once(
        txt,
        """                    Modifier.align(Alignment.BottomStart).navigationBarsPadding()
                        .padding(start = 14.dp, end = 84.dp, bottom = 45.dp)""",
        """                    Modifier.align(Alignment.BottomStart).navigationBarsPadding()
                        .padding(start = 14.dp, end = 84.dp, bottom = 45.dp + feedBottomInset)""",
        "ShortsScreen channel info Feed padding",
    )
    txt, _ = replace_once(
        txt,
        """                Row(
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 46.dp)""",
        """                Row(
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 46.dp + feedBottomInset)""",
        "ShortsScreen show interface pill Feed padding",
    )
    txt, _ = replace_once(
        txt,
        """            if (!showComments) ShortsProgressBar(player = player, videoId = currentTrack.id,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())""",
        """            if (!showComments) ShortsProgressBar(player = player, videoId = currentTrack.id,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = feedBottomInset))""",
        "ShortsScreen progress bar Feed padding",
    )

    write_if_changed(p, orig, txt, changed)


def update_app_nav_host(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
    orig = p.read_text(encoding="utf-8")
    if "com.vztechcore.vztune.ui.screens.feed.FeedScreen" not in orig:
        return
    txt, _ = replace_once(
        orig,
        """                composable<Routes.Feed> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.FEED)) {
                        com.vztechcore.vztune.ui.screens.feed.FeedScreen()
                    }
                }""",
        """                composable<Routes.Feed> { feedEntry ->
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.FEED)) {
                        val vm: ShortsViewModel = hiltViewModel()
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val activity = remember(context) {
                            generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                                .filterIsInstance<com.vztechcore.vztune.MainActivity>().first()
                        }
                        LaunchedEffect(backStackEntry, activity.isInShortsPiP) {
                            if (backStackEntry == feedEntry && !activity.isShortsPiPActive() &&
                                activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                                vm.resumeFromRemembered()
                            }
                        }
                        ShortsScreen(
                            activityLifecycle = activity.lifecycle,
                            isCurrentDestination = { navController.currentBackStackEntry == feedEntry },
                            isInPiP = activity.isInShortsPiP,
                            isPiPActive = activity::isShortsPiPActive,
                            onPauseAndRemember = vm::pauseAndRememberPosition,
                            onResumeRemembered = vm::resumeFromRemembered,
                            onEnterPiP = { if (vm.player.isPlaying) activity.requestShortsPiP(vm::pauseAndRememberPosition) },
                            state = state,
                            player = vm.player,
                            onBackClick = { },
                            onPageSettled = vm::onPageSettled,
                            onTogglePlayPause = vm::togglePlayPause,
                            onToggleMute = vm::toggleMute,
                            onSpeedChange = vm::setSpeed,
                            onQualityModeSelect = vm::selectQualityMode,
                            onToggleFavorite = vm::toggleFavorite,
                            onToggleFollow = vm::toggleFollow,
                            onRetry = vm::retryCurrent,
                            onLoadComments = vm::loadComments,
                            onLoadMoreComments = vm::loadMoreComments,
                            onRetryComments = vm::retryComments,
                            onReplies = vm::loadShortReplies,
                            onSortComments = vm::sortComments,
                            onLoadCommentAuthor = vm::loadCommentAuthor,
                            isFollowingCommentAuthor = vm::isFollowingCommentAuthor,
                            onFollowCommentAuthor = vm::toggleCommentAuthor,
                            onOpenCommentAuthor = { id, name, avatar ->
                                vm.pauseAndRememberPosition()
                                navController.navigate(Routes.Artist(id = id, name = name, thumbnailUrl = avatar, isYouTubeChannel = true))
                            },
                            onOpenChannel = {
                                if (state.channelId.isNotBlank()) {
                                    vm.pauseAndRememberPosition()
                                    navController.navigate(
                                        Routes.Artist(
                                            id = state.channelId,
                                            name = state.channelName,
                                            thumbnailUrl = state.channelAvatarUrl,
                                            isYouTubeChannel = true,
                                            initialTab = 3,
                                        )
                                    )
                                }
                            },
                            onPostComment = vm::postShortComment,
                            onLikeComment = vm::toggleShortCommentLike,
                            commentPosting = state.commentPosting,
                            isFeedMode = true,
                        )
                    }
                }""",
        "AppNavHost Routes.Feed -> ShortsScreen(isFeedMode = true)",
    )
    write_if_changed(p, orig, txt, changed)


def remove_obsolete_files(root: Path, removed: list[str]) -> None:
    for rel in (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/feed/FeedScreen.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/player/PlaybackErrorDrawer.kt",
    ):
        p = root / rel
        if p.exists():
            p.unlink()
            removed.append(rel)
    feed_dir = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/feed"
    if feed_dir.is_dir() and not any(feed_dir.iterdir()):
        feed_dir.rmdir()
        removed.append("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/feed/")


def main() -> int:
    root = Path.cwd()
    if not (root / "app/src/main/kotlin/com/vztechcore/vztune").is_dir():
        print("ERRO: Execute este script na raiz do repositório VzTune.", file=sys.stderr)
        return 1

    changed: list[str] = []
    removed: list[str] = []

    update_mini_player_bar(root, changed)
    update_playback_chrome(root, changed)
    update_info_bar(root, changed)
    update_info_bar_content(root, changed)
    update_main_view_model(root, changed)
    update_shorts_view_model(root, changed)
    update_shorts_screen(root, changed)
    update_app_nav_host(root, changed)
    remove_obsolete_files(root, removed)

    print("=== Part 2 concluída ===")
    print(f"Arquivos atualizados: {len(changed)}")
    for c in changed:
        print(f"  MOD  {os.path.relpath(c, root)}")
    print(f"Arquivos removidos:   {len(removed)}")
    for r in removed:
        print(f"  DEL  {r}")
    if not changed and not removed:
        print("Status: tudo já estava aplicado (0 alterações).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())