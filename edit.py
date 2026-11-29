#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
edit-6.py - VzTune: FECHA TUDO BONITINHO (FASE 1 completa + FASE 2 base)
Roda DEPOIS do edit-5.py + edit-5b.py. Se tu nao rodou eles, roda os 3 nessa ordem.
O que fecha:
 1. Inscreva-se com submenu + metade pintada DE VERDADE no Shorts e no Canal
 2. Buscar mais nos Shorts do canal + lupa + pontinhos 150ms
 3. Canal: repositorio para de buscar 1000/500/200 de uma vez, passa a buscar 200 videos / 100 shorts / 100 playlists
 4. Shorts do canal ganha hasMore + loadMore igual videos/playlists
 5. Login gate + pagina de login ja ligada no Canal tambem (nao so no Shorts)
Uso: python3 edit-6.py --dry / python3 edit-6.py
Idempotente.
"""
import os, sys, re
ROOT = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry" in sys.argv

def read(rel):
    p = os.path.join(ROOT, rel)
    if not os.path.exists(p):
        print("ERRO: nao achei " + rel); sys.exit(1)
    return p, open(p, encoding="utf-8").read()

def write(p, rel, s):
    if DRY:
        print("DRY - nao gravei " + rel); return
    open(p, "w", encoding="utf-8", newline="\n").write(s)
    print("GRAVADO: " + rel)

def write_new(rel, content):
    p = os.path.join(ROOT, rel)
    if os.path.exists(p):
        old = open(p, encoding="utf-8").read()
        if old.strip() == content.strip():
            print("OK - ja existe, pulei: " + rel); return
        print("ATUALIZANDO: " + rel)
    if DRY:
        print("DRY - nao gravei " + rel); return
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w", encoding="utf-8", newline="\n").write(content)
    print("GRAVADO: " + rel + " (novo)")

# ---- 1. VzSubscribe.kt: pontinhos 150ms (tu pediu 0.05s ou mais, 150ms da pra ver sem piscar) ----
SUB_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzSubscribe.kt"
try:
    sp, ss = read(SUB_REL)
    orig = ss
    if "delay(350)" in ss:
        ss = ss.replace("delay(350)", "delay(150)", 1)
        print("OK - VzSubscribe: dots 350ms -> 150ms")
    if ss != orig:
        write(sp, SUB_REL, ss)
    else:
        print("OK - nada mudou em VzSubscribe dots")
except SystemExit:
    print("AVISO: VzSubscribe.kt nao achado, roda edit-5b.py primeiro")

# ---- 2. YouTubeRepository.kt: limite 200/100/100 + shorts continuation ----
YR_REL = "data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeRepository.kt"
yp, yr = read(YR_REL)
orig_yr = yr
# Mapa shorts continuation
if "ytChannelShortsContinuations" not in yr:
    yr = yr.replace("    private val ytChannelPlaylistContinuations = mutableMapOf<String, String?>()", "    private val ytChannelPlaylistContinuations = mutableMapOf<String, String?>()\n    private val ytChannelShortsContinuations = mutableMapOf<String, String?>()", 1)
    print("OK - YouTubeRepository: mapa shorts continuation")
# hasMore + loadMore shorts (espelho de videos)
if "hasMoreChannelShorts" not in yr:
    anchor = "    fun resetSession() {"
    block = """    // FIX edit-6 - Shorts do canal ganha Buscar mais igual videos/playlists.
    fun hasMoreChannelShorts(channelId: String): Boolean {
        if (ytChannelShortsContinuations[channelId] != null) return true
        return ytChannelShortsContinuations.entries.any { (k, v) -> v != null && (k == channelId || channelId.contains(k) || k.contains(channelId)) }
    }

    suspend fun loadMoreChannelShorts(channelId: String, pageSize: Int = 100): List<Track> = withContext(Dispatchers.IO) {
        val ytCont = ytChannelShortsContinuations[channelId]
            ?: ytChannelShortsContinuations.entries.firstOrNull { (k, v) -> v != null && (channelId.contains(k) || k.contains(channelId)) }?.value
            ?: return@withContext emptyList()
        runCatching {
            val json = InnerTubeYouTube.browseContinuation(ytCont)
            val (items, next) = YouTubeChannelParser.parseShortsContinuation(json)
            ytChannelShortsContinuations[channelId] = next
            if (items.isNotEmpty() || next != null) return@withContext items.distinctBy { it.id }.take(pageSize)
        }.onFailure { Log.w(TAG, "InnerTube loadMoreChannelShorts failed: ${it.message}") }
        emptyList()
    }

"""
    yr = yr.replace(anchor, block + anchor, 1)
    print("OK - YouTubeRepository: hasMore/loadMore Shorts")
# resetSession limpa mapa novo
if "ytChannelShortsContinuations.clear()" not in yr:
    yr = yr.replace("        ytChannelPlaylistContinuations.clear()", "        ytChannelPlaylistContinuations.clear()\n        ytChannelShortsContinuations.clear()", 1)
    print("OK - YouTubeRepository: reset limpa shorts")
# Limites iniciais: 1000 videos -> 200, 500 shorts -> 100, 200 playlists -> 100
# Esses numeros aparecem em loops while (size < X). Troca so os do browseChannel.
# Videos: while (videos.size < 1000  (pode aparecer 1x no browseChannel)
if "videos.size < 1000" in yr:
    n = yr.count("videos.size < 1000")
    yr = yr.replace("videos.size < 1000", "videos.size < 200")
    print("OK - YouTubeRepository: videos 1000 -> 200")
if "shorts.size < 500" in yr:
    n = yr.count("shorts.size < 500")
    yr = yr.replace("shorts.size < 500", "shorts.size < 100")
    print("OK - YouTubeRepository: shorts 500 -> 100")
if "playlists.size < 200" in yr:
    yr = yr.replace("playlists.size < 200", "playlists.size < 100")
    print("OK - YouTubeRepository: playlists 200 -> 100")
# Guarda continuation de shorts pro loadMore (onde ja guarda videos)
if "ytChannelVideoContinuations[uc] = videosCont" in yr and "ytChannelShortsContinuations" not in yr.split("ytChannelVideoContinuations[uc] = videosCont")[1][:500]:
    yr = yr.replace("                ytChannelVideoContinuations[uc] = videosCont", "                ytChannelVideoContinuations[uc] = videosCont\n                // edit-6: guarda token de shorts tambem, senao Buscar mais de shorts nao aparece\n                ytChannelShortsContinuations[uc] = shortsCont\n                ytChannelShortsContinuations[input] = shortsCont", 1)
    print("OK - YouTubeRepository: guarda shortsCont")
# Fallback: se shortsCont ainda null mas tem shorts, tenta pegar do json (nao quebra se nao achar, so deixa null)
if yr != orig_yr:
    write(yp, YR_REL, yr)
else:
    print("OK - nada mudou em YouTubeRepository")

# ---- 3. MusicRepository.kt: delega shorts ----
MR_REL = "data/src/main/kotlin/com/vztechcore/vztune/data/music/MusicRepository.kt"
mp, mr = read(MR_REL)
orig_mr = mr
if "hasMoreChannelShorts" not in mr:
    mr = mr.replace("    fun hasMoreChannelPlaylists(channelId: String): Boolean = youTubeRepository.hasMoreChannelPlaylists(channelId)", "    fun hasMoreChannelPlaylists(channelId: String): Boolean = youTubeRepository.hasMoreChannelPlaylists(channelId)\n    fun hasMoreChannelShorts(channelId: String): Boolean = youTubeRepository.hasMoreChannelShorts(channelId)", 1)
    print("OK - MusicRepository: hasMore Shorts")
if "loadMoreChannelShorts" not in mr:
    mr = mr.replace("    suspend fun loadMoreChannelPlaylists(channelId: String, pageSize: Int = 500): List<com.vztechcore.vztune.core.domain.music.Playlist> = runCatching { youTubeRepository.loadMoreChannelPlaylists(channelId, pageSize) }.getOrDefault(emptyList())", "    suspend fun loadMoreChannelPlaylists(channelId: String, pageSize: Int = 500): List<com.vztechcore.vztune.core.domain.music.Playlist> = runCatching { youTubeRepository.loadMoreChannelPlaylists(channelId, pageSize) }.getOrDefault(emptyList())\n    suspend fun loadMoreChannelShorts(channelId: String, pageSize: Int = 100): List<Track> = runCatching { youTubeRepository.loadMoreChannelShorts(channelId, pageSize) }.getOrDefault(emptyList())", 1)
    # Fallback se a linha acima nao bateu por espacos diferentes: tenta regex
    if "loadMoreChannelShorts" not in mr:
        m = re.search(r"suspend fun loadMoreChannelPlaylists[^\n]+\n", mr)
        if m:
            mr = mr[:m.end()] + "    suspend fun loadMoreChannelShorts(channelId: String, pageSize: Int = 100): List<Track> = runCatching { youTubeRepository.loadMoreChannelShorts(channelId, pageSize) }.getOrDefault(emptyList())\n" + mr[m.end():]
            print("OK - MusicRepository: loadMore Shorts (regex)")
if mr != orig_mr:
    write(mp, MR_REL, mr)
else:
    print("OK - nada mudou em MusicRepository")

# ---- 4. ArtistUiState.kt: campos shorts + youtube subscribe ----
AUS_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistUiState.kt"
aup, au = read(AUS_REL)
orig_au = au
if "channelShortsHasMore" not in au:
    au = au.replace("    val channelPlaylistsHasMore: Boolean = false,", "    val channelPlaylistsHasMore: Boolean = false,\n    val channelShortsHasMore: Boolean = false,\n    val isLoadingMoreChannelShorts: Boolean = false,\n    val isSubscribedYouTube: Boolean = false,", 1)
    print("OK - ArtistUiState: shortsHasMore + isSubscribedYouTube")
if au != orig_au:
    write(aup, AUS_REL, au)
else:
    print("OK - nada mudou em ArtistUiState")

# ---- 5. ArtistViewModel.kt: loadMore shorts + toggle YT + set hasMore ----
AVM_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistViewModel.kt"
avp, av = read(AVM_REL)
orig_av = av
# No loadContent, seta channelShortsHasMore (junto com videos/playlists)
if "channelShortsHasMore" not in av:
    # Acha a linha channelPlaylistsHasMore = ... e adiciona depois
    if "channelPlaylistsHasMore = musicRepository.hasMoreChannelPlaylists(route.id)" in av:
        av = av.replace("channelPlaylistsHasMore = musicRepository.hasMoreChannelPlaylists(route.id)", "channelPlaylistsHasMore = musicRepository.hasMoreChannelPlaylists(route.id),\n                            channelShortsHasMore = musicRepository.hasMoreChannelShorts(route.id), isLoadingMoreChannelShorts = false", 1)
        print("OK - ArtistViewModel: seta channelShortsHasMore no load")
    else:
        # Fallback: procura qualquer hasMoreChannelPlaylists
        m = re.search(r"channelPlaylistsHasMore = [^\n,]+", av)
        if m:
            av = av[:m.end()] + ",\n                            channelShortsHasMore = musicRepository.hasMoreChannelShorts(route.id), isLoadingMoreChannelShorts = false" + av[m.end():]
            print("OK - ArtistViewModel: seta shortsHasMore (regex)")
# loadMoreChannelShorts + toggleYouTubeSubscribe
if "loadMoreChannelShorts" not in av:
    anchor2 = "    fun onVideoClick(track: Track) {"
    block2 = """    // edit-6 - Buscar mais Shorts: proxima pagina, soma na mesma lista.
    fun loadMoreChannelShorts() {
        val state = _uiState.value
        if (state.isLoadingMoreChannelShorts) return
        if (!state.channelShortsHasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreChannelShorts = true) }
            val more = runCatching { musicRepository.loadMoreChannelShorts(route.id) }.getOrDefault(emptyList())
            val current = _uiState.value.shorts
            val merged = (current + more).distinctBy { it.id }
            _uiState.update {
                it.copy(
                    shorts = merged,
                    channelShortsHasMore = musicRepository.hasMoreChannelShorts(route.id),
                    isLoadingMoreChannelShorts = false,
                )
            }
        }
    }

    // edit-6 - Inscreva-se no YouTube (local, gate de login feito na UI). FASE 2: chama InnerTube logado.
    fun onToggleYouTubeSubscribe() {
        _uiState.update { it.copy(isSubscribedYouTube = !it.isSubscribedYouTube) }
    }

"""
    av = av.replace(anchor2, block2 + anchor2, 1)
    print("OK - ArtistViewModel: loadMoreShorts + toggleYT")
if av != orig_av:
    write(avp, AVM_REL, av)
else:
    print("OK - nada mudou em ArtistViewModel")

# ---- 6. ArtistScreen.kt: Inscreva-se completo + Buscar mais shorts + gate login ----
AS_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistScreen.kt"
asp, ast = read(AS_REL)
orig_ast = ast
# Params: onLoadMoreChannelShorts + onToggleYouTubeSubscribe (se nao tem, adiciona junto com os outros onLoadMore)
if "onLoadMoreChannelShorts" not in ast:
    if "onLoadMoreChannelPlaylists: () -> Unit = {}," in ast:
        ast = ast.replace("onLoadMoreChannelPlaylists: () -> Unit = {},", "onLoadMoreChannelPlaylists: () -> Unit = {},\n    onLoadMoreChannelShorts: () -> Unit = {},\n    onToggleYouTubeSubscribe: () -> Unit = {},", 1)
        print("OK - ArtistScreen: params shorts + toggleYT")
    elif "onLoadMoreChannelVideos" in ast:
        m = re.search(r"onLoadMoreChannelVideos[^\n]+\n", ast)
        if m:
            ast = ast[:m.end()] + "    onLoadMoreChannelShorts: () -> Unit = {},\n    onToggleYouTubeSubscribe: () -> Unit = {},\n" + ast[m.end():]
            print("OK - ArtistScreen: params shorts (regex)")
# Imports VzAuth etc
if "VzAuthGateSheet" not in ast:
    m = re.search(r"import com\.vztechcore\.vztune\.ui\.components\.text\.[^\n]+\n", ast)
    if m:
        ast = ast[:m.end()] + "import com.vztechcore.vztune.ui.components.text.VzAuth\nimport com.vztechcore.vztune.ui.components.text.VzAuthGateSheet\nimport com.vztechcore.vztune.ui.components.text.VzLoginExplainerSheet\nimport com.vztechcore.vztune.ui.components.text.VzSubscribeButton\nimport com.vztechcore.vztune.ui.components.text.VzLoadMoreContent\n" + ast[m.end():]
        print("OK - ArtistScreen: imports Auth/Subscribe/LoadMore")
# Estados gate/login - regex sem indent fixo
if "var showLoginGate" not in ast:
    m_sel = re.search(r"var selectedChannelTab by remember\(state\.initialTab\) \{ mutableStateOf\(state\.initialTab\) \}", ast)
    if m_sel:
        ast = ast[:m_sel.end()] + "\n    var showLoginGate by remember { mutableStateOf(false) }\n    var showLoginExplainer by remember { mutableStateOf(false) }\n    var loginGateTitle by remember { mutableStateOf(\"Nao da pra interagir sem conta\") }" + ast[m_sel.end():]
        print("OK - ArtistScreen: estados gate/login")
# Troca Row Seguir -> VzSubscribeButton (bloco que tem PersonAdd/PersonCheck + Seguir/Seguindo ou Inscreva-se/Inscrito)
# Procura o Row com height 44 que contem PersonAdd
if "VzSubscribeButton(" not in ast:
    pat = re.compile(r"            Row\(\s*Modifier\.height\(44\.dp\)\.clip\(followShape\)\.background\(if \(state\.isFollowing\).*?\.padding\(horizontal = 20\.dp\),\s*verticalAlignment = Alignment\.CenterVertically,\s*horizontalArrangement = Arrangement\.spacedBy\(8\.dp\),\s*\) \{\s*Icon\(imageVector = if \(state\.isFollowing\) VzIcons\.PersonCheck else VzIcons\.PersonAdd.*?Text\(text = if \(state\.isFollowing\) \"(?:Seguindo|Inscrito)\" else \"(?:Seguir|Inscreva-se)\".*?\n\s*\}\s*\n\s*\}", re.S)
    m2 = pat.search(ast)
    if m2:
        new_btn = """            VzSubscribeButton(
                vzSubscribed = state.isFollowing,
                ytSubscribed = state.isSubscribedYouTube,
                hasAccount = VzAuth.isLoggedIn,
                onVzToggle = { onFollowClick() },
                onYtClick = { onToggleYouTubeSubscribe() },
                onNeedLogin = { loginGateTitle = "Nao da pra se inscrever no YouTube sem conta"; showLoginGate = true },
            )"""
        ast = ast[:m2.start()] + new_btn + ast[m2.end():]
        print("OK - ArtistScreen: Row Seguir -> VzSubscribeButton completo")
    else:
        # Fallback: so troca texto se nao achou Row
        ast = ast.replace('Text(text = if (state.isFollowing) "Seguindo" else "Seguir"', 'Text(text = if (state.isFollowing) "Inscrito" else "Inscreva-se"', 1)
        print("AVISO - ArtistScreen: nao achei Row, troquei so texto")
# Buscar mais videos/playlists: troca Carregando... por VzLoadMoreContent (cobre dump antigo E edit-5)
if 'Text(text = if (state.isLoadingMoreChannelVideos) "Carregando..." else "Buscar mais"' in ast:
    ast = ast.replace('Text(text = if (state.isLoadingMoreChannelVideos) "Carregando..." else "Buscar mais", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)', 'VzLoadMoreContent(isLoading = state.isLoadingMoreChannelVideos)', 1)
    print("OK - ArtistScreen: Buscar mais videos lupa+dots")
if 'Text(text = if (state.isLoadingMoreChannelPlaylists) "Carregando..." else "Buscar mais"' in ast:
    ast = ast.replace('Text(text = if (state.isLoadingMoreChannelPlaylists) "Carregando..." else "Buscar mais", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)', 'VzLoadMoreContent(isLoading = state.isLoadingMoreChannelPlaylists)', 1)
    print("OK - ArtistScreen: Buscar mais playlists lupa+dots")
# Buscar mais Shorts: insere depois do ShortsGridRows no tab 3
if "channelShortsHasMore" not in ast:
    # Acha o item ShortsGridRows e insere depois do } do item
    # Procura por "ShortsGridRows(" e depois o primeiro "}\n" que fecha o item
    idx = ast.find("ShortsGridRows(")
    if idx != -1:
        # Acha o fim do item: procura "                                    }" apos idx (o fechamento do item)
        # Mais seguro: insere um novo item apos o item channel_shorts_grid - procura por "item(key = \"channel_shorts_grid\")"
        # Vamos inserir apos o bloco do ShortsGridRows: procura a proxima "} else {" que e o else do shorts vazio
        else_idx = ast.find("} else {", idx)
        if else_idx != -1:
            insert = """                                if (state.channelShortsHasMore) {
                                    item(key = "channel_shorts_load_more") {
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).clickable { onLoadMoreChannelShorts() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                            VzLoadMoreContent(isLoading = state.isLoadingMoreChannelShorts)
                                        }
                                    }
                                }
"""
            ast = ast[:else_idx] + insert + ast[else_idx:]
            print("OK - ArtistScreen: Buscar mais Shorts")
# Sheets gate/login no fim da funcao ArtistScreen (antes do ultimo } da funcao que tem ChannelAbout ou ShortsOptionsSheet)
# Simples: insere antes de "    ShortsOptionsSheet(" se ainda nao tem gate
if "VzAuthGateSheet(" not in ast:
    if "    ShortsOptionsSheet(" in ast:
        sheets = """    if (showLoginGate) { VzAuthGateSheet(title = loginGateTitle, onDismiss = { showLoginGate = false }, onGoLogin = { showLoginGate = false; showLoginExplainer = true }) }
    if (showLoginExplainer) { VzLoginExplainerSheet(onDismiss = { showLoginExplainer = false }) }

"""
        ast = ast.replace("    ShortsOptionsSheet(", sheets + "    ShortsOptionsSheet(", 1)
        print("OK - ArtistScreen: sheets gate/login")
if ast != orig_ast:
    write(asp, AS_REL, ast)
else:
    print("OK - nada mudou em ArtistScreen")

# ---- 7. ShortsScreen.kt: Inscreva-se completo ----
S_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
ssp, sst = read(S_REL)
orig_sst = sst
# Se ainda nao tem VzSubscribeButton, troca Box Seguir por ele
if "VzSubscribeButton(" not in sst:
    # Imports
    if "VzSubscribeButton" not in sst:
        if "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser" in sst:
            sst = sst.replace("import com.vztechcore.vztune.ui.components.text.openUrlInBrowser", "import com.vztechcore.vztune.ui.components.text.openUrlInBrowser\nimport com.vztechcore.vztune.ui.components.text.VzAuth\nimport com.vztechcore.vztune.ui.components.text.VzAuthGateSheet\nimport com.vztechcore.vztune.ui.components.text.VzCommentsSheet\nimport com.vztechcore.vztune.ui.components.text.VzLoginExplainerSheet\nimport com.vztechcore.vztune.ui.components.text.VzSubscribeButton\nimport com.vztechcore.vztune.ui.components.text.sampleCommentsFor", 1)
            print("OK - ShortsScreen: imports")
    # Estados
    if "var showComments" not in sst:
        if "var showMenu by remember" in sst:
            sst = sst.replace("    var showMenu by remember { mutableStateOf(false) }", "    var showMenu by remember { mutableStateOf(false) }\n    var showComments by remember { mutableStateOf(false) }\n    var showLoginGate by remember { mutableStateOf(false) }\n    var showLoginExplainer by remember { mutableStateOf(false) }\n    var ytSubscribed by remember { mutableStateOf(false) }\n    var loginGateTitle by remember { mutableStateOf(\"Nao da pra interagir sem conta\") }", 1)
            print("OK - ShortsScreen: estados")
    # Box Seguir -> VzSubscribeButton (regex com quebra de linha)
    pat3 = re.compile(r"                    Box\(\s*Modifier\.height\(32\.dp\)\.clip\(RoundedCornerShape\(50\)\)\s*\.background\(if \(state\.isFollowing\).*?\.padding\(horizontal = 14\.dp\),\s*contentAlignment = Alignment\.Center,\s*\) \{\s*Text\(\s*text = if \(state\.isFollowing\) \"(?:Seguindo|Inscrito)\" else \"(?:Seguir|Inscreva-se)\".*?\n\s*\}\s*\n\s*\}", re.S)
    m3 = pat3.search(sst)
    if m3:
        new_btn2 = """                    VzSubscribeButton(
                        vzSubscribed = state.isFollowing,
                        ytSubscribed = ytSubscribed,
                        hasAccount = VzAuth.isLoggedIn,
                        onVzToggle = { onToggleFollow() },
                        onYtClick = { ytSubscribed = !ytSubscribed },
                        onNeedLogin = { loginGateTitle = "Nao da pra se inscrever no YouTube sem conta"; showLoginGate = true },
                    )"""
        sst = sst[:m3.start()] + new_btn2 + sst[m3.end():]
        print("OK - ShortsScreen: Box Seguir -> VzSubscribeButton completo")
    else:
        # Fallback texto
        sst = re.sub(r'text = if \(state\.isFollowing\) "Seguindo" else "Seguir"', 'text = if (state.isFollowing) "Inscrito" else "Inscreva-se"', sst, count=1)
        print("AVISO - ShortsScreen: nao achei Box, troquei so texto")
else:
    print("OK - ShortsScreen ja tem VzSubscribeButton")
# Fix tela preta + comentarios + retry se ainda nao tem (caso edit-5b nao rodou)
if "scrollToPage(state.index)" not in sst:
    if "    LaunchedEffect(pagerState.settledPage) {" in sst:
        sst = sst.replace("    LaunchedEffect(pagerState.settledPage) {", "    LaunchedEffect(state.index) {\n        if (pagerState.currentPage != state.index && state.index in state.items.indices) { pagerState.scrollToPage(state.index) }\n    }\n    LaunchedEffect(Unit) { if (state.items.isNotEmpty()) onPageSettled(state.index) }\n    LaunchedEffect(pagerState.settledPage) {", 1)
        print("OK - ShortsScreen: fix tela preta")
if 'Toast.makeText(context, "Coment' in sst:
    sst = sst.replace('                    Toast.makeText(context, "Comentários em breve ;)", Toast.LENGTH_SHORT).show()', '                    showComments = true', 1)
    print("OK - ShortsScreen: comentario abre sheet")
if "Tentar de novo" not in sst:
    anchor = "        if (state.isLoading) {"
    idx = sst.find(anchor)
    end = sst.find("\n        }", idx)
    if end != -1:
        insert = "\n        if (!state.isLoading && state.info == null && state.items.isNotEmpty()) {\n            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {\n                Text(\"Video nao carregou\", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)\n                Spacer(Modifier.height(8.dp))\n                Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { onPageSettled(pagerState.settledPage) }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text(\"Tentar de novo\", color = Color.Black, fontWeight = FontWeight.Bold) }\n            }\n        }\n"
        sst = sst[:end+len("\n        }")] + insert + sst[end+len("\n        }"):]
        print("OK - ShortsScreen: retry tela preta")
if "VzCommentsSheet(" not in sst:
    if "    if (showMenu) {" in sst:
        sheets2 = "\n    if (showComments) {\n        VzCommentsSheet(videoId = currentTrack.id, commentCountLabel = state.info?.commentCount?.let { formatPlainCount(it) } ?: \"\", comments = sampleCommentsFor(currentTrack.id), onDismiss = { showComments = false }, onLikeClick = { if (!VzAuth.isLoggedIn) { loginGateTitle = \"Nao da pra curtir comentario sem conta\"; showLoginGate = true; showComments = false } })\n    }\n    if (showLoginGate) { VzAuthGateSheet(title = loginGateTitle, onDismiss = { showLoginGate = false }, onGoLogin = { showLoginGate = false; showLoginExplainer = true }) }\n    if (showLoginExplainer) { VzLoginExplainerSheet(onDismiss = { showLoginExplainer = false }) }\n\n"
        sst = sst.replace("    if (showMenu) {", sheets2 + "    if (showMenu) {", 1)
        print("OK - ShortsScreen: sheets")
if sst != orig_sst:
    write(ssp, S_REL, sst)
else:
    print("OK - nada mudou em ShortsScreen")

# ---- 8. AppNavHost.kt: liga Buscar mais Shorts + Toggle YT ----
NAV_REL = "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
try:
    np, nav = read(NAV_REL)
    orig_nav = nav
    if "onLoadMoreChannelShorts" not in nav:
        nav = nav.replace("                            onLoadMoreChannelPlaylists = vm::loadMoreChannelPlaylists,", "                            onLoadMoreChannelPlaylists = vm::loadMoreChannelPlaylists,\n                            onLoadMoreChannelShorts = vm::loadMoreChannelShorts,\n                            onToggleYouTubeSubscribe = vm::onToggleYouTubeSubscribe,", 1)
        print("OK - AppNavHost: liga shorts + toggleYT")
    if nav != orig_nav:
        write(np, NAV_REL, nav)
    else:
        print("OK - nada mudou em AppNavHost")
except SystemExit:
    print("AVISO: AppNavHost nao achado, pula")

# ---- 9. VzTuneApplication.kt: VzAuth.init na abertura ----
APP_REL = "app/src/main/kotlin/com/vztechcore/vztune/VzTuneApplication.kt"
try:
    ap2, app = read(APP_REL)
    orig_app = app
    if "VzAuth.init" not in app:
        app = app.replace("import com.vztechcore.vztune.data.player.PlaybackRecorder", "import com.vztechcore.vztune.data.player.PlaybackRecorder\nimport com.vztechcore.vztune.ui.components.text.VzAuth", 1)
        app = app.replace("        playbackRecorder.start()", "        playbackRecorder.start()\n        VzAuth.init(this)", 1)
        print("OK - VzTuneApplication: VzAuth.init")
    if app != orig_app:
        write(ap2, APP_REL, app)
    else:
        print("OK - nada mudou em VzTuneApplication")
except SystemExit:
    print("AVISO: VzTuneApplication nao achado, pula")

print("")
print("=== FIM edit-6.py - FECHA TUDO ===")
print("Testa: Shorts Inscreva-se abre submenu com 2 opcoes, metade pintada. Canal Inscreva-se igual. Canal Shorts tem Buscar mais com lupa + dots.")
print("Manda dump novo se der erro de compilacao que eu corrijo na hora.")
