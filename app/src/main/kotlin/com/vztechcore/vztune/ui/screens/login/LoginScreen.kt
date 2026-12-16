// Copyright (C) 2026 VzTechCore - Vtzin x
// Screens: login (WebView + manual cookies), account list, settings.
// English code, Portuguese UI. Uses only Material3 + Coil, no new deps.
package com.vztechcore.vztune.ui.screens.login

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.vztechcore.vztune.data.auth.YouTubeAccount

@Composable
fun LoginScreen(
    onBackClick: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (state.showWebView) {
        LoginWebView(
            onCookies = viewModel::onCookiesFromWebView,
            onClose = viewModel::closeWebView,
        )
        return
    }
    Column(Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("<", Modifier.clickable { onBackClick() }.padding(8.dp), color = Color.White, style = MaterialTheme.typography.titleLarge)
            Text("Conta do YouTube", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (state.isLoading || state.isSyncing) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { SecurityCard() }
            state.errorMessage?.let { msg ->
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF3A1212)).padding(12.dp)) {
                        Text(msg, color = Color.White)
                        TextButton(onClick = viewModel::dismissMessage) { Text("Fechar", color = Color.White) }
                    }
                }
            }
            state.successMessage?.let { msg ->
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF123A1E)).padding(12.dp)) {
                        Text(msg, color = Color.White)
                        TextButton(onClick = viewModel::dismissMessage) { Text("Fechar", color = Color.White) }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF121829)).padding(16.dp)) {
                    Text("Entrar", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Use a sua conta do Google. O app abre o login oficial do YouTube dentro do app e copia so os cookies. Nada de senha digitada aqui.",
                        color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = viewModel::openWebView,
                        Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) { Text("Entrar com Google (WebView)", fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = viewModel::toggleManual, Modifier.fillMaxWidth()) {
                        Text(if (state.showManual) "Esconder cookies manuais" else "Colar cookies manualmente", color = Color.White)
                    }
                    if (state.showManual) {
                        Spacer(Modifier.height(12.dp))
                        ManualCookieForm(state = state, viewModel = viewModel)
                    }
                }
            }
            if (state.isLoggedIn) {
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF121829)).padding(16.dp)) {
                        Text("Conta ativa", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        state.activeAccount?.let { AccountRow(it, isActive = true, onSwitch = {}, onLogout = viewModel::logout) }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::syncLibrary, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                                Text(if (state.isSyncing) "Sincronizando..." else "Sincronizar biblioteca", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = { state.activeAccount?.let { viewModel.logout(it.id) } }, Modifier.weight(1f)) {
                                Text("Sair", color = Color.White)
                            }
                        }
                        state.lastSyncLabel?.let { Text(it, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                        state.activeAccount?.lastError?.let { Text("Ultimo erro: $it", color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
            }
            if (state.accounts.size > 1) {
                item { Text("Outras contas", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(state.accounts.filter { it.id != state.activeAccount?.id }, key = { it.id }) { account ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF121829)).padding(12.dp)) {
                        AccountRow(account, isActive = false, onSwitch = viewModel::switchAccount, onLogout = viewModel::logout)
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF121829)).padding(16.dp)) {
                    Text("Configuracoes", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Sincronizar biblioteca ao entrar", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Inscricoes e playlists do YouTube aparecem na Biblioteca.", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = state.autoSync, onCheckedChange = viewModel::setAutoSync)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Sair de todas as contas", color = Color(0xFFFF8A80), fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { viewModel.logoutAll() }.padding(vertical = 4.dp))
                    Text("Apaga todos os cookies salvos neste celular.", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun SecurityCard() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF1E2640)).padding(14.dp)) {
        Text("Seguranca", color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Cookie vale como senha. Nunca mande print nem cole em outro lugar. " +
                "Ele fica so neste celular e some quando voce sai da conta.",
            color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ManualCookieForm(state: LoginUiState, viewModel: LoginViewModel) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    OutlinedTextField(
        value = state.manualCookies,
        onValueChange = viewModel::onManualCookiesChanged,
        label = { Text("Cookies (SID=...; SAPISID=...; __Secure-1PSID=...)") },
        minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            val text = clipboard.getText()?.text.orEmpty()
            if (text.isNotBlank()) viewModel.onManualCookiesChanged(text)
        }, Modifier.weight(1f)) { Text("Colar da area de transferencia", color = Color.White) }
        OutlinedButton(onClick = { viewModel.onManualCookiesChanged("") }, Modifier.weight(1f)) { Text("Limpar", color = Color.White) }
    }
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = viewModel::submitManualCookies,
        Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
    ) { Text("Entrar com estes cookies", fontWeight = FontWeight.Bold) }
    Spacer(Modifier.height(4.dp))
    Text(
        "Dica: so use isso se voce sabe de onde os cookies vieram. O jeito normal e o botao Entrar com Google acima.",
        color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall,
    )
    @Suppress("UNUSED_VARIABLE")
    val unusedContext: Context = context
}

@Composable
private fun AccountRow(
    account: YouTubeAccount,
    isActive: Boolean,
    onSwitch: (String) -> Unit,
    onLogout: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = account.avatarUrl,
            contentDescription = null,
            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF293654)),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(account.displayName(), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                if (isActive) "Conta ativa" else "Toque em Trocar para usar",
                color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!isActive) {
            TextButton(onClick = { onSwitch(account.id) }) { Text("Trocar", color = Color.White) }
        }
        TextButton(onClick = { onLogout(account.id) }) { Text("Sair", color = Color(0xFFFF8A80)) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LoginWebView(onCookies: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var reported by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("< Fechar", Modifier.clickable { onClose() }.padding(8.dp), color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (loading) Text("Carregando...", color = Color.White.copy(alpha = 0.6f))
        }
        Text(
            "Entre com a sua conta do Google. Quando o YouTube abrir logado, toque em Ja entrei.",
            color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        AndroidView(
            factory = {
                WebView(it).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            super.onPageFinished(view, url)
                            checkCookies(view)
                        }
                        private fun checkCookies(view: WebView?) {
                            if (reported) return
                            val cookies = CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty()
                            if (cookies.contains("SAPISID=") && cookies.contains("SID=")) {
                                reported = true
                                onCookies(cookies)
                            }
                        }
                    }
                    loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https://www.youtube.com/signin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26hl%3Dpt-BR%26next%3D%252F&passive=true&hl=pt-BR")
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Button(
            onClick = {
                val cookies = CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty()
                if (cookies.contains("SAPISID=")) {
                    reported = true
                    onCookies(cookies)
                }
            },
            Modifier.fillMaxWidth().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
        ) { Text("Ja entrei, verificar login", fontWeight = FontWeight.Bold) }
        @Suppress("UNUSED_VARIABLE")
        val unused = context
    }
    LaunchedEffect(Unit) { reported = false }
}
