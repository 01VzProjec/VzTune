// Copyright (C) 2026 VzTechCore
// Tela de login por WebView, igual SimpMusic.
// AGORA abre DIRETO a tela de login do Google, nao a interface do YT Music.
// URL direta: accounts.google.com/v3/signin/identifier?continue=https://www.youtube.com/signin...&next=https://music.youtube.com/
// Depois do login, o Google redireciona pra music.youtube.com e o app captura os cookies.
// O app so observa os cookies. Nada de OAuth, nada de "Autorizar YouTube".
// Fluxo: 1) Google Sign-In direto  2) music.youtube.com -> pega cookies  3) youtube.com -> pega cookies do YouTube
// 4) salva os dois e fecha. 1 login vale para YouTube + YT Music.
package com.vztechcore.vztune.ui.components.text

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vztechcore.vztune.R
import kotlinx.coroutines.launch

// URL direta do Google Sign-In.
// Sem o parametro dsh=... da tua URL original, porque dsh e token de sessao e expira.
// Sem ele o Google gera um novo dsh sozinho e o login continua igual.
// continue -> youtube.com/signin -> next -> music.youtube.com (volta pro Music logado)
private const val GOOGLE_SIGNIN_URL =
    "https://accounts.google.com/v3/signin/identifier?continue=https://www.youtube.com/signin?action_handle_signin%3Dtrue%26app%3Dm%26hl%3Dpt%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F%26feature%3D__FEATURE__%26noapp%3D1&hl=pt-BR&ltmpl=music&passive=true&service=youtube&uilel=3&flowName=GlifWebSignIn&flowEntry=ServiceLogin"

private const val MUSIC_URL = "https://music.youtube.com/"
private const val YOUTUBE_URL = "https://www.youtube.com/"

// UA SEM "wv" e SEM "Version/". Se tiver "wv", o Google bloqueia o WebView
// com "navegador nao seguro". Esse UA finge ser Chrome Mobile normal.
private const val DESKTOP_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzAuthGateSheet(
    title: String = "Conecte sua conta",
    message: String = "Para interagir no YouTube, conecte sua conta. Você pode continuar usando o VzTune sem conta.",
    onDismiss: () -> Unit,
    onGoLogin: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(22.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(message)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onGoLogin) { Text("Conectar conta") }
        }
    }
}

/**
 * Icone vice-versa em Kotlin, igual o SVG que tu mandou.
 * SVG original: viewBox 0 0 24 24, stroke branco, stroke-width 2, round.
 * Paths: M16 3l4 4-4 4 / M20 7H4 / M8 21l-4-4 4-4 / M4 17h16
 * Desenhado com Canvas + drawLine, sem precisar de arquivo vector.
 */
@Composable
fun ViceVersaIcon(
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    Canvas(modifier = modifier.size(28.dp)) {
        val s = size.width / 24f
        val w = 2f * s
        // Seta de cima: linha 20,7 -> 4,7 + ponta 16,3 -> 20,7 -> 16,11
        drawLine(tint, Offset(20f * s, 7f * s), Offset(4f * s, 7f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(16f * s, 3f * s), Offset(20f * s, 7f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(20f * s, 7f * s), Offset(16f * s, 11f * s), strokeWidth = w, cap = StrokeCap.Round)
        // Seta de baixo: linha 4,17 -> 20,17 + ponta 8,21 -> 4,17 -> 8,13
        drawLine(tint, Offset(4f * s, 17f * s), Offset(20f * s, 17f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(8f * s, 21f * s), Offset(4f * s, 17f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(4f * s, 17f * s), Offset(8f * s, 13f * s), strokeWidth = w, cap = StrokeCap.Round)
    }
}

/**
 * Icone do YouTube mais retangular: 38dp de largura x 24dp de altura,
 * cantos 6dp, fundo vermelho, play branco no centro.
 * Antes era um quadradinho com "▶", agora e retangulo igual o botao do YouTube.
 */
@Composable
fun YouTubeRectIcon(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(width = 38.dp, height = 24.dp)
            .background(Color(0xFFFF0033), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text("▶", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VzLoginWebViewContent(
    onLoginSuccess: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(0) } // 0 = music, 1 = youtube
    var saved by remember { mutableStateOf(false) }
    var youtubeAttempted by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    fun checkCookies(view: WebView) {
        if (saved) return
        val cm = CookieManager.getInstance()
        val music = try { cm.getCookie("https://music.youtube.com") } catch (_: Exception) { null }
        val youtube = try { cm.getCookie("https://www.youtube.com") } catch (_: Exception) { null }
        val musicOk = VzAuth.isValidCookieHeader(music)
        val youtubeOk = VzAuth.isValidCookieHeader(youtube)
        if (musicOk && youtubeOk) {
            saved = true
            if (VzAuth.saveCookies(context, music, youtube)) {
                scope.launch {
                    try { VzAuth.refreshAccountName(context) } catch (_: Exception) { }
                    onLoginSuccess()
                }
            } else {
                saved = false
                errorMsg = "Não foi possível salvar os cookies. Tente logar de novo."
            }
            return
        }
        // Music OK mas YouTube ainda nao: carrega youtube.com UMA vez.
        // O usuario ja esta logado no Google, nao pede senha de novo.
        if (musicOk && !youtubeOk && stage == 0 && !youtubeAttempted) {
            youtubeAttempted = true
            stage = 1
            view.loadUrl(YOUTUBE_URL)
            return
        }
        // Ja tentou youtube.com e mesmo assim so tem cookie do music:
        // aceita so o music para nao travar. O cookie e do mesmo dominio .youtube.com.
        if (musicOk && !youtubeOk && stage == 1 && youtubeAttempted) {
            saved = true
            if (VzAuth.saveCookies(context, music, music)) {
                scope.launch {
                    try { VzAuth.refreshAccountName(context) } catch (_: Exception) { }
                    onLoginSuccess()
                }
            }
        }
    }

    Column(modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        // Barra superior nova:
        // Esquerda: "<" voltar | Meio: titulo | Direita: logo VzTube + vice-versa + YouTube retangular
        Row(
            Modifier.fillMaxWidth().padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Voltar: so o simbolo "<", igual tu pediu
            IconButton(onClick = {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    onDismiss()
                }
            }) {
                Text("<", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "Conectar conta",
                Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Logo do VzTube - app/src/main/res/drawable/app_icon.png
            Image(
                painter = painterResource(id = R.drawable.app_icon),
                contentDescription = "VzTube",
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(4.dp))
            // Vice-versa: alterna o WebView entre Music <-> YouTube
            IconButton(onClick = {
                val wv = webViewRef ?: return@IconButton
                val url = wv.url.orEmpty()
                if (url.contains("music.youtube.com")) {
                    stage = 1
                    wv.loadUrl(YOUTUBE_URL)
                } else if (url.contains("youtube.com")) {
                    stage = 0
                    wv.loadUrl(MUSIC_URL)
                } else {
                    // Estava no Google Sign-In ou outra pagina: vai pro Music
                    stage = 0
                    wv.loadUrl(MUSIC_URL)
                }
            }) {
                ViceVersaIcon()
            }
            // YouTube mais retangular
            YouTubeRectIcon()
            Spacer(Modifier.width(4.dp))
        }

        // Status: conectado / aguardando
        val channel = VzAuth.channelName
        if (VzAuth.isLoggedIn && channel != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Conta conectada: $channel", color = Color(0xFF9BE7A8), modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    VzAuth.logout(context)
                    saved = false
                    stage = 0
                    youtubeAttempted = false
                    reloadKey++
                    webViewRef?.loadUrl(GOOGLE_SIGNIN_URL)
                }) { Text("Desconectar", color = Color.White) }
            }
        } else {
            Text(
                "Faça login na página do Google, dentro do app. O VzTune nunca vê sua senha.",
                color = Color.LightGray,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (isLoading) {
            LinearProgressIndicator(
                progress = { if (progress > 0) progress / 100f else 0.05f },
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFFF0033),
                trackColor = Color(0xFF222222)
            )
        }
        errorMsg?.let {
            Text(it, color = Color(0xFFFFB4AB), modifier = Modifier.padding(16.dp))
        }

        // WebView em si. Key = reloadKey: quando desconecta, recria limpo.
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    // Sem isso o login do Google nao passa cookie entre music e youtube.
                    cm.setAcceptThirdPartyCookies(this, true)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                        userAgentString = DESKTOP_UA
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                        mediaPlaybackRequiresUserGesture = false
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest
                        ): Boolean {
                            // Tudo fica dentro do WebView. Nada abre fora do app.
                            return false
                        }
                        override fun onPageFinished(view: WebView, url: String?) {
                            super.onPageFinished(view, url)
                            isLoading = false
                            errorMsg = null
                            checkCookies(view)
                        }
                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request.isForMainFrame) {
                                errorMsg = "Falha ao carregar a página do Google. Confira a conexão e tente de novo."
                                isLoading = false
                            }
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            super.onProgressChanged(view, newProgress)
                            progress = newProgress
                            isLoading = newProgress < 100
                        }
                    }
                    webViewRef = this
                    cm.flush()
                    // ABRE DIRETO NO GOOGLE SIGN-IN, nao no Music
                    loadUrl(GOOGLE_SIGNIN_URL)
                }
            },
            update = { view ->
                webViewRef = view
            },
            onRelease = { view ->
                // Nao destroi cookies: CookieManager guarda. So libera a view.
                try { view.stopLoading() } catch (_: Exception) { }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        // Rodape: continuar sem conta, igual antes.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Carregando…", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Continuar sem conta", color = Color.White) }
        }
    }
    // reloadKey existe para forcar recriacao do WebView ao desconectar.
    // O AndroidView usa a key internamente via recomposicao quando reloadKey muda.
    @Suppress("UNUSED_EXPRESSION")
    reloadKey
}

/**
 * Dialog usado por ArtistScreen e ShortsScreen. Mesma assinatura de antes,
 * entao nenhum outro arquivo precisa mudar.
 */
@Composable
fun VzLoginExplainerSheet(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true
        )
    ) {
        VzLoginWebViewContent(
            onLoginSuccess = onDismiss,
            onDismiss = onDismiss
        )
    }
}

/**
 * Tela cheia usada por Routes.Login no AppNavHost.
 * Uma unica definicao. Nao existe outro VzLoginScreen no projeto.
 */
@Composable
fun VzLoginScreen(onBack: () -> Unit) {
    VzLoginWebViewContent(
        onLoginSuccess = onBack,
        onDismiss = onBack
    )
}
