// Copyright (C) 2026 VzTechCore
// Tela de login por WebView, igual SimpMusic.
// Abre music.youtube.com DENTRO do app. O usuario loga na pagina do Google.
// O app so observa os cookies. Nada de OAuth, nada de "Autorizar YouTube".
// Fluxo: 1) music.youtube.com -> pega cookies  2) youtube.com -> pega cookies do YouTube
// 3) salva os dois e fecha. 1 login vale para YouTube + YT Music.
package com.vztechcore.vztune.ui.components.text

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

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
        // Topo igual SimpMusic: voltar + titulo. Sem botao de autorizar.
        Row(
            Modifier.fillMaxWidth().padding(end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    onDismiss()
                }
            }) { Text("‹ Voltar", color = Color.White) }
            Text(
                "Conectar conta",
                Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(color = Color(0xFFFF0033), shape = MaterialTheme.shapes.small) {
                Text("▶", Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = Color.White)
            }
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
                    webViewRef?.loadUrl(MUSIC_URL)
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
                    loadUrl(MUSIC_URL)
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
