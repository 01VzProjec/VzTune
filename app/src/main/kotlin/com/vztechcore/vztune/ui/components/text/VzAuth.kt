package com.vztechcore.vztune.ui.components.text

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.rememberAsyncImagePainter
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.ArrowBackIos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object VzAuth {
    internal const val SCOPE = "https://www.googleapis.com/auth/youtube.force-ssl"
    private var token: String? = null
    private var generation = 0
    private var pending by mutableStateOf(false)
    var channelName by mutableStateOf<String?>(null)
        private set
    val isLoggedIn get() = channelName != null
    val hasYouTubeAccount get() = isLoggedIn
    internal var action by mutableStateOf<Action?>(null)
        private set
    internal val liked = mutableStateMapOf<String, Boolean>()
    internal val subscriptions = mutableStateMapOf<String, Boolean>()
    internal data class Action(val type: String, val id: String)

    fun init(context: Context) {
        context.getSharedPreferences("vztune_auth", Context.MODE_PRIVATE).edit().remove("is_logged_in").apply()
    }
    fun logout(context: Context) {
        generation++
        token = null
        channelName = null
        liked.clear()
        subscriptions.clear()
        action = null
    }
    internal suspend fun connect(accessToken: String) {
        val current = generation
        val result = request(accessToken, "channels?part=snippet&mine=true&maxResults=1")
        val channel = result.optJSONArray("items")?.optJSONObject(0)
            ?: error("Essa conta não retornou um canal do YouTube.")
        check(current == generation) { "A conexão mudou. Tente novamente." }
        val title = channel.getJSONObject("snippet").getString("title")
        generation++
        liked.clear()
        subscriptions.clear()
        token = accessToken
        channelName = title
    }
    fun openLike(video: String?) { if (!pending && !video.isNullOrBlank()) action = Action("like", video) }
    fun openSubscribe(channel: String) { if (!pending) action = Action("sub", channel) }
    fun openSubscribeFromVideo(video: String?) { if (!pending && !video.isNullOrBlank()) action = Action("subVideo", video) }
    internal fun dismiss() { if (!pending) action = null }
    internal suspend fun perform(target: Action, context: Context): String {
        val session = token ?: error("Conecte sua conta primeiro.")
        check(!pending) { "Aguarde a ação em andamento." }
        pending = true
        val current = generation
        fun sameSession() { check(current == generation) { "A conexão mudou. Atualize a tela." } }
        try {
            val id = Uri.encode(target.id)
            if (target.type == "like") {
                val item = request(session, "videos/getRating?id=$id").optJSONArray("items")?.optJSONObject(0)
                    ?: error("Não foi possível consultar a curtida deste vídeo.")
                val wasLiked = item.optString("rating") == "like"
                sameSession()
                request(session, "videos/rate?id=$id&rating=${if (wasLiked) "none" else "like"}", "POST", "")
                sameSession()
                liked[target.id] = !wasLiked
                return if (wasLiked) "Curtida removida no YouTube." else "Curtida registrada no YouTube."
            }
            val channel = if (target.type == "subVideo") {
                request(session, "videos?part=snippet&id=$id").optJSONArray("items")?.optJSONObject(0)
                    ?.optJSONObject("snippet")?.optString("channelId") ?: ""
            } else target.id
            require(Regex("UC[A-Za-z0-9_-]{22}").matches(channel)) { "Este item não tem um canal do YouTube válido." }
            val existing = request(session, "subscriptions?part=snippet&mine=true&forChannelId=${Uri.encode(channel)}&maxResults=1")
                .optJSONArray("items")?.optJSONObject(0)?.optString("id").orEmpty()
            sameSession()
            if (existing.isNotBlank()) {
                request(session, "subscriptions?id=${Uri.encode(existing)}", "DELETE")
            } else {
                val body = JSONObject().put("snippet", JSONObject().put("resourceId", JSONObject()
                    .put("kind", "youtube#channel").put("channelId", channel)))
                request(session, "subscriptions?part=snippet", "POST", body.toString())
            }
            sameSession()
            subscriptions[channel] = existing.isBlank()
            subscriptions[target.id] = existing.isBlank()
            return if (existing.isBlank()) "Inscrição confirmada no YouTube." else "Inscrição removida no YouTube."
        } catch (e: ApiFailure) {
            if (e.status == 401 && current == generation) {
                val targetBeforeLogout = action
                logout(context)
                action = targetBeforeLogout
            }
            throw e
        } finally { pending = false }
    }
}

private class ApiFailure(val status: Int, message: String) : IllegalStateException(message)
private suspend fun request(token: String, route: String, method: String = "GET", body: String? = null): JSONObject = withContext(Dispatchers.IO) {
    val conn = URL("https://youtube.googleapis.com/youtube/v3/$route").openConnection() as HttpURLConnection
    try {
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 12_000
        conn.readTimeout = 12_000
        conn.requestMethod = method
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Accept", "application/json")
        if (body != null) {
            conn.doOutput = true
            if (body.isNotEmpty()) conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            val bytes = body.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
        }
        val code = conn.responseCode
        if (code !in 200..299) throw ApiFailure(code, when (code) {
            401 -> "Sessão expirada. Conecte sua conta novamente."
            403 -> "Acesso negado. Confira a permissão, a cota e a API no Google Cloud."
            404 -> "O YouTube não encontrou este vídeo ou canal."
            else -> "O YouTube não confirmou a ação (HTTP $code)."
        })
        if (code == 204) JSONObject() else conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
    } finally { conn.disconnect() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzAuthGateSheet(title: String = "Conecte sua conta", message: String = "Para interagir no YouTube, autorize sua conta. Você pode continuar usando o VzTune sem conta.", onDismiss: () -> Unit, onGoLogin: () -> Unit) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VzLoginExplainerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val client = remember(context) { Identity.getAuthorizationClient(context) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun complete(access: String?) {
        if (access.isNullOrBlank()) { busy = false; error = "O Google não forneceu autorização."; return }
        scope.launch {
            try { VzAuth.connect(access) }
            catch (e: CancellationException) { throw e }
            catch (_: ApiFailure) { error = "Não foi possível validar o canal. Confira a API e a permissão no Google Cloud." }
            catch (_: Exception) { error = "Não foi possível conectar o canal. Confira a conta e a conexão." }
            finally { busy = false }
        }
    }
    fun authorizationError(cause: Exception) {
        busy = false
        val code = (cause as? ApiException)?.statusCode
        error = when (code) {
            CommonStatusCodes.DEVELOPER_ERROR -> "Configuração OAuth inválida (Google $code). Confira o pacote e o SHA-1 desta build."
            CommonStatusCodes.NETWORK_ERROR -> "Falha de rede na autorização (Google $code)."
            null -> "Não foi possível concluir a autorização."
            else -> "O Google não confirmou a autorização (código $code)."
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val data = result.data
        if (data == null) {
            busy = false
            error = "A autorização voltou sem detalhes (resultado ${result.resultCode}). Se você não fechou a tela do Google, confira a configuração OAuth."
        } else {
            try {
                val authorization = client.getAuthorizationResultFromIntent(data)
                if (result.resultCode == Activity.RESULT_OK) complete(authorization.accessToken)
                else {
                    busy = false
                    error = "A tela do Google foi encerrada sem confirmar a autorização (resultado ${result.resultCode})."
                }
            } catch (e: Exception) { authorizationError(e) }
        }
    }
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, dismissOnBackPress = !busy)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss, enabled = !busy) { Icon(VzIcons.ArrowBackIos, "Voltar", tint = Color.White) }
                Text("Conectar conta", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val logo = remember(context) { context.applicationInfo.loadIcon(context.packageManager) }
                Image(rememberAsyncImagePainter(logo), "VzTube", Modifier.size(30.dp))
                Text(" → ", color = Color.White)
                Surface(color = Color(0xFFFF0033), shape = MaterialTheme.shapes.small) {
                    Text("▶", Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = Color.White)
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp)) {
                Text(VzAuth.channelName?.let { "Canal conectado: $it" } ?: "Conecte seu canal do YouTube", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Text("A autorização do Google permite curtir Shorts e gerenciar inscrições no YouTube. Favoritos e perfis seguidos no VzTune continuam separados.", color = Color.LightGray)
                Spacer(Modifier.height(16.dp))
                if (busy) CircularProgressIndicator()
                error?.let { Text(it, color = Color(0xFFFFB4AB)) }
                if (!VzAuth.isLoggedIn) Button(enabled = !busy, onClick = {
                    busy = true; error = null
                    val req = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(VzAuth.SCOPE))).build()
                    client.authorize(req).addOnSuccessListener { result ->
                        try {
                            val intent = result.pendingIntent
                            if (result.hasResolution() && intent != null) launcher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                            else complete(result.accessToken)
                        } catch (_: Exception) { busy = false; error = "Não foi possível abrir a autorização." }
                    }.addOnFailureListener { authorizationError(it) }
                }) { Text("Autorizar YouTube") }
                else TextButton(enabled = !busy, onClick = { VzAuth.logout(context); onDismiss() }) { Text("Desconectar neste app") }
                TextButton(enabled = !busy, onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/")))
                    } catch (_: ActivityNotFoundException) {
                        error = "Nenhum app disponível para abrir o YouTube Music."
                    }
                }) { Text("Abrir YouTube Music") }
                Text("Abre fora do VzTune e não conecta a conta ao app.", color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !busy, onClick = onDismiss) { Text(if (VzAuth.isLoggedIn) "Voltar" else "Continuar sem conta") }
            }
        }
    }
}

@Composable
fun VzYouTubeActions() {
    val target = VzAuth.action ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember(target) { mutableStateOf(false) }
    var message by remember(target) { mutableStateOf<String?>(null) }
    var success by remember(target) { mutableStateOf(false) }
    var login by remember(target) { mutableStateOf(false) }
    if (login) { VzLoginExplainerSheet { login = false }; return }
    AlertDialog(onDismissRequest = { if (!loading) VzAuth.dismiss() },
        title = { Text(if (target.type == "like") "Curtida no YouTube" else "Inscrição no YouTube") },
        text = { Text(message ?: if (target.type == "like") "Se já curtiu este Short, a curtida será removida. Caso contrário, será adicionada no seu canal." else "Se já está inscrito neste canal, a inscrição será removida. Caso contrário, será adicionada." ) },
        dismissButton = {
            Row {
                if (VzAuth.isLoggedIn) TextButton(enabled = !loading, onClick = { login = true }) { Text("Conta") }
                TextButton(enabled = !loading, onClick = { VzAuth.dismiss() }) { Text("Fechar") }
            }
        },
        confirmButton = {
            if (!success) TextButton(enabled = !loading, onClick = {
                if (!VzAuth.isLoggedIn) { login = true; return@TextButton }
                loading = true; message = null
                scope.launch {
                    try { message = VzAuth.perform(target, context); success = true }
                    catch (e: CancellationException) { throw e }
                    catch (e: ApiFailure) { message = e.message }
                    catch (_: Exception) { message = "Não foi possível confirmar a alteração. Confira a conexão ou o canal." }
                    finally { loading = false }
                }
            }) { Text(if (loading) "Aguarde…" else if (VzAuth.isLoggedIn) "Confirmar" else "Conectar conta") }
        })
}
