package com.vztechcore.vztune.ui.components.text

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.ChevronRight

object VzAuth {
    private const val PREFS = "vztune_auth"
    private const val KEY_LOGGED = "is_logged_in"
    var isLoggedIn by mutableStateOf(false)
        private set
    val hasYouTubeAccount: Boolean get() = isLoggedIn
    fun init(context: Context) {
        isLoggedIn = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LOGGED, false)
    }
    fun simulateLogin(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOGGED, true).apply()
        isLoggedIn = true
    }
    fun logout(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOGGED, false).apply()
        isLoggedIn = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzAuthGateSheet(title: String = "Nao da pra interagir sem conta", message: String = "Pra curtir, responder ou se inscrever no YouTube, conecta tua conta do Google. Sem conta, tu so consegue ver e ouvir.", onDismiss: () -> Unit, onGoLogin: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).clickable { onGoLogin() }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ir para a pagina de login", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(">", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.width(4.dp))
                Icon(VzIcons.ChevronRight, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text("Tu pode continuar usando o VzTune sem login, so sem curtir e comentar.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzLoginExplainerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF121829), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text("Conectar conta do Google", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text("Pra que serve?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Curtir videos, musicas e Shorts, curtir e responder comentarios, criar playlists no YouTube e se inscrever em canais no YouTube direto pelo VzTune.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(10.dp))
            Text("Como funciona?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Tu faz login no site do Google dentro do app, igual no navegador. A gente nao ve tua senha, so guarda os cookies da sessao pra mandar os likes. Se trocar a senha, vai pedir login de novo.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(10.dp))
            Text("Risco?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Usar cliente de terceiros vai contra os Termos do Google. Na pratica, curtir e criar playlist quase nunca da problema, mas conecta por tua conta e risco.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).clickable { VzAuth.simulateLogin(context); onDismiss() }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (VzAuth.isLoggedIn) "Ja conectado (modo teste)" else "Simular login p/ testar (FASE 1)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
            }
            if (VzAuth.isLoggedIn) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.1f)).clickable { VzAuth.logout(context); onDismiss() }.padding(vertical = 12.dp)) {
                    Text("Sair da conta de teste", style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("FASE 2: esse botao vira WebView real do Google.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
        }
    }
}
