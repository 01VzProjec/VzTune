// Copyright (C) 2026 VzTechCore
// Tela de login por WebView.
// FIX topbar v2:
// - Voltar usa AppIcons.ArrowBackIos (icone de verdade), NUNCA o texto "<".
// - Vice-versa NAO tem onClick, NAO troca WebView. E so simbolo:
//   "conta do YouTube conectada ao VzTube". So visual, sem acao.
// - Sem troca de WebView: SO login do YT Music (Google -> music.youtube.com).
//   Removido stage / youtubeAttempted / loadUrl(YOUTUBE_URL) que bugava.
// - Frase antiga removida. Agora: "Faca login no VzTube usando a pagina do Google"
//   (depois vai pra pagina explicativa propria, ai pode apagar essa linha).
// Fluxo: 1) Google Sign-In direto  2) music.youtube.com -> pega cookies  3) salva e fecha.
// 1 login vale para YouTube + YT Music, porque o cookie e do mesmo dominio .youtube.com.
// Sem OAuth, sem "Autorizar YouTube".
package com.vztechcore.vztune.ui.components.auth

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos
import kotlinx.coroutines.launch

private const val GOOGLE_SIGNIN_URL =
    "https://accounts.google.com/v3/signin/identifier?continue=https://www.youtube.com/signin?action_handle_signin%3Dtrue%26app%3Dm%26hl%3Dpt%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F%26feature%3D__FEATURE__%26noapp%3D1&hl=pt-BR&ltmpl=music&passive=true&service=youtube&uilel=3&flowName=GlifWebSignIn&flowEntry=ServiceLogin"

private const val MUSIC_URL = "https://music.youtube.com/"
// YOUTUBE_URL removido de proposito: nao troca mais de WebView.
// So usa o login do YT Music. O cookie do Music ja vale pro YouTube.

private const val DESKTOP_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthGateSheet(
    title: String = "Conecte sua conta",
    message: String = "Para interagir no YouTube, conecte sua conta. Voce pode continuar usando o VzTune sem conta.",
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
 * Icone vice-versa - SO SIMBOLO, SEM ACAO.
 * Significa: "conta do YouTube conectada ao VzTube".
 * NAO tem onClick, NAO troca WebView, NAO carrega outra URL.
 * Se um dia quiser acao, nao coloca aqui: cria botao separado.
 */
@Composable
fun ViceVersaIcon(
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    Canvas(modifier = modifier.size(28.dp)) {
        val s = size.width / 24f
        val w = 2f * s
        drawLine(tint, Offset(20f * s, 7f * s), Offset(4f * s, 7f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(16f * s, 3f * s), Offset(20f * s, 7f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(20f * s, 7f * s), Offset(16f * s, 11f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(4f * s, 17f * s), Offset(20f * s, 17f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(8f * s, 21f * s), Offset(4f * s, 17f * s), strokeWidth = w, cap = StrokeCap.Round)
        drawLine(tint, Offset(4f * s, 17f * s), Offset(8f * s, 13f * s), strokeWidth = w, cap = StrokeCap.Round)
    }
}

@Composable
fun YouTubeRectIcon(modifier: Modifier = Modifier) {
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
fun LoginWebViewContent(
    onLoginSuccess: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    fun checkCookies(view: WebView, currentUrl: String?) {
        if (saved) return
        val url = currentUrl.orEmpty()
        // Espera o redirect final cair no YouTube Music / YouTube (estilo SimpMusic).
        val onTargetDomain = url.startsWith("https://music.youtube.com") ||
            url.startsWith("https://www.youtube.com")
        if (!onTargetDomain) return
        val cm = CookieManager.getInstance()
        try { cm.flush() } catch (_: Exception) { }
        val music = try { cm.getCookie("https://music.youtube.com") } catch (_: Exception) { null }
        val youtube = try { cm.getCookie("https://www.youtube.com") } catch (_: Exception) { null }
        val merged = Auth.mergeCookieHeaders(music, youtube)
        if (Auth.isValidCookieHeader(merged)) {
            saved = true
            if (Auth.saveCookies(context, music, youtube)) {
                scope.launch {
                    try { Auth.refreshAccountName(context) } catch (_: Exception) { }
                    onLoginSuccess()
                }
            } else {
                saved = false
                errorMsg = "Nao foi possivel salvar os cookies. Tente logar de novo."
            }
        }
    }

    Column(modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        // Barra superior:
        // Esquerda: ArrowBackIos de verdade | Meio: titulo | Direita: logo VzTube + vice-versa (so simbolo) + YouTube retangular
        Row(
            Modifier.fillMaxWidth().padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Voltar: icone ArrowBackIos, NUNCA texto "<".
            // Se voltar no WebView der pra voltar, volta na pagina. Senao fecha a tela.
            IconButton(onClick = {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    onDismiss()
                }
            }) {
                Icon(
                    imageVector = AppIcons.ArrowBackIos,
                    contentDescription = "Voltar",
                    tint = Color.White
                )
            }
            Text(
                "Conectar conta",
                Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Image(
                painter = painterResource(id = R.drawable.app_icon),
                contentDescription = "VzTube",
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(4.dp))
            // Vice-versa: SO SIMBOLO, sem IconButton, sem onClick, sem troca de WebView.
            // Box estatico, nao clica.
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                ViceVersaIcon()
            }
            YouTubeRectIcon()
            Spacer(Modifier.width(4.dp))
        }

        val channel = Auth.channelName
        if (Auth.isLoggedIn && channel != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Conta conectada: $channel", color = Color(0xFF9BE7A8), modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    Auth.logout(context)
                    saved = false
                    reloadKey++
                    webViewRef?.loadUrl(GOOGLE_SIGNIN_URL)
                }) { Text("Desconectar", color = Color.White) }
            }
        } else {
            // Frase nova. Frase antiga ("Faca login na pagina do Google, dentro do app. O VzTune nunca ve sua senha.") REMOVIDA.
            // Quando a pagina explicativa propria existir, pode apagar esse Text inteiro.
            Text(
                "Faca login no VzTube usando a pagina do Google",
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

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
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
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean { return false }
                        override fun onPageFinished(view: WebView, url: String?) {
                            super.onPageFinished(view, url)
                            isLoading = false
                            errorMsg = null
                            checkCookies(view, url)
                        }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            super.onReceivedError(view, request, error)
                            if (request.isForMainFrame) {
                                errorMsg = "Falha ao carregar a pagina do Google. Confira a conexao e tente de novo."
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
                    loadUrl(GOOGLE_SIGNIN_URL)
                }
            },
            update = { view -> webViewRef = view },
            onRelease = { view -> try { view.stopLoading() } catch (_: Exception) { } },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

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
    @Suppress("UNUSED_EXPRESSION")
    reloadKey
}

@Composable
fun LoginExplainerSheet(onDismiss: () -> Unit) {
    // TRAVA ANTI-LOOP: se a conta ja esta ligada, NAO abre o WebView de novo.
    // Antes, qualquer tela que abrisse esse sheet com conta ja ligada caia no
    // WebView do Google, que mostrava "voce ja esta conectado", e ao voltar a
    // tela anterior pedia pra conectar de novo. Agora mostra isso e pronto.
    if (Auth.isLoggedIn) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Conta já conectada") },
            text = {
                Text(
                    "Sua conta do YouTube já está conectada" +
                        (Auth.channelName?.let { " como $it" } ?: "") +
                        ". Pode comentar, responder, curtir e se inscrever sem conectar de novo."
                )
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text("Continuar") }
            },
            containerColor = Color(0xFF121829),
            titleContentColor = Color.White,
            textContentColor = Color.White,
        )
        return
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true
        )
    ) {
        LoginWebViewContent(
            onLoginSuccess = onDismiss,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun LoginScreen(onBack: () -> Unit) {
    LoginWebViewContent(
        onLoginSuccess = onBack,
        onDismiss = onBack
    )
}
