/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vztechcore.vztune.ui.screens.search

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.vztechcore.vztune.core.domain.music.Source
import com.vztechcore.vztune.core.domain.music.Track
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.media.PlaylistAdd
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private enum class Capture { IDLE, LISTENING, FINALIZING, SEARCHING, RESULTS, ERROR }

// One recognizer per attempt: late callbacks cannot update a later session.
private class AudioCapture(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    fun close() {
        val active = recognizer ?: return
        recognizer = null
        runCatching { active.cancel() }; runCatching { active.destroy() }
    }
    fun stop() { recognizer?.stopListening() }
    fun start(final: (String?) -> Unit, error: (String) -> Unit, ended: () -> Unit) {
        close()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            error("Não há serviço de reconhecimento de voz neste aparelho."); return
        }
        try {
            val active = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = active
            active.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { if (recognizer === active) ended() }
                override fun onError(code: Int) {
                    if (recognizer !== active) return
                    close()
                    error(when (code) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permita o microfone para continuar."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Falha de conexão no reconhecimento."
                        else -> "Não consegui entender. Tente novamente."
                    })
                }
                override fun onResults(results: Bundle?) {
                    if (recognizer !== active) return
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                    close(); final(text)
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            active.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            })
        } catch (_: Exception) {
            close(); error("Não foi possível iniciar o microfone.")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SearchAudioSheet(singing: Boolean, onDismiss: () -> Unit, onDictation: (String) -> Unit,
    lookup: suspend (String) -> List<Track>, onPlay: (Track) -> Unit, onSave: (Track) -> Unit) {
    val context = LocalContext.current
    val capture = remember(context) { AudioCapture(context) }
    val owner = LocalLifecycleOwner.current
    var phase by remember { mutableStateOf(Capture.IDLE) }
    var message by remember { mutableStateOf("") }
    var elapsed by remember { mutableIntStateOf(0) }
    var phrase by remember { mutableStateOf<String?>(null) }
    var matches by remember { mutableStateOf<List<Track>>(emptyList()) }
    var holding by remember { mutableStateOf(false) }
    val dictation by rememberUpdatedState(onDictation)
    DisposableEffect(capture, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                capture.close(); holding = false; phrase = null
                if (phase != Capture.RESULTS) phase = Capture.IDLE
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); capture.close() }
    }
    fun accept(text: String?) {
        if (text == null) { phase = Capture.ERROR; message = "Nenhuma palavra reconhecida." }
        else if (singing) { phrase = text; phase = Capture.SEARCHING }
        else dictation(text)
    }
    var pending by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        phase = if (it) Capture.IDLE else Capture.ERROR
        message = if (it) "Microfone liberado. Toque novamente." else "Permissão negada. Você pode liberar o microfone nas configurações do app."
    }
    fun start(): Boolean {
        if (phase in setOf(Capture.LISTENING, Capture.FINALIZING, Capture.SEARCHING)) return false
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.RECORD_AUDIO); return false
        }
        matches = emptyList(); pending = null; message = ""; elapsed = 0; phase = Capture.LISTENING
        capture.start({ text ->
            if (singing && holding && text != null) { pending = text; phase = Capture.FINALIZING }
            else accept(text)
        }, { phase = Capture.ERROR; message = it }, { if (!holding) phase = Capture.FINALIZING })
        return true
    }
    fun release() {
        holding = false
        val text = pending
        pending = null
        if (text != null) accept(text)
        else if (phase == Capture.LISTENING) {
            phase = Capture.FINALIZING
            runCatching { capture.stop() }.onFailure { capture.close(); phase = Capture.ERROR; message = "Tente novamente." }
        }
    }
    val begin by rememberUpdatedState({ holding = true; start().also { if (!it) holding = false } })
    val end by rememberUpdatedState({ released: Boolean ->
        if (released) release() else { holding = false; pending = null; capture.close(); phase = Capture.IDLE }
    })
    LaunchedEffect(phase, holding) {
        if (phase == Capture.LISTENING) {
            repeat(12) { delay(1_000); elapsed++ }
            release()
        } else if (phase == Capture.FINALIZING && !holding) {
            delay(8_000); capture.close(); phase = Capture.ERROR; message = "Não recebi uma transcrição. Tente novamente."
        }
    }
    LaunchedEffect(phrase) {
        val text = phrase ?: return@LaunchedEffect
        val result = withTimeoutOrNull(12_000) { lookup(text) }.orEmpty()
        matches = result
        phase = if (result.isEmpty()) Capture.ERROR else Capture.RESULTS
        message = if (result.isEmpty()) "Não achei uma faixa. Tente cantar outro trecho com palavras." else ""
        phrase = null
    }
    val body: @Composable () -> Unit = {
        LazyColumn(Modifier.fillMaxWidth().then(if (singing) Modifier.fillMaxHeight() else Modifier.heightIn(max = 380.dp)),
            contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (singing) "Encontrar música" else "Pesquisar por voz", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Fechar") }
                }
                Text(when (phase) {
                    Capture.LISTENING -> if (elapsed >= 3 && singing) "Mais um pouco…" else "Escutando…"
                    Capture.FINALIZING -> "Quase lá…"
                    Capture.SEARCHING -> "Procurando…"
                    Capture.RESULTS -> "Melhor candidato"
                    Capture.ERROR -> message
                    Capture.IDLE -> message.ifBlank { if (singing) "Segure, cante um trecho com palavras e solte para buscar." else "Toque no microfone e fale o que quer pesquisar." }
                }, color = Color.LightGray)
            }
            item {
                val color = if (phase == Capture.LISTENING) Color(0xFF60A5FA) else Color(0xFFBFDBFE)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (singing) Box(Modifier.size(76.dp).clip(CircleShape).background(color)
                        .semantics { role = Role.Button; contentDescription = "Cantar um trecho"; onClick {
                            if (phase == Capture.LISTENING) release() else start(); true
                        } }
                        .pointerInput(Unit) { detectTapGestures(onPress = { if (begin()) end(tryAwaitRelease()) }) },
                        contentAlignment = Alignment.Center) {
                        Icon(SearchMicrophone, null, tint = Color(0xFF102347), modifier = Modifier.size(32.dp))
                    } else IconButton(onClick = { if (phase == Capture.LISTENING) release() else start() },
                        modifier = Modifier.size(76.dp).clip(CircleShape).background(color)) {
                        Icon(SearchMicrophone, "Microfone", tint = Color(0xFF102347), modifier = Modifier.size(32.dp))
                    }
                }
            }
            matches.firstOrNull()?.let { track -> item(key = "top") { AudioCandidate(track, onPlay, onSave) } }
            if (matches.size > 1) item { Text("Outras possibilidades", style = MaterialTheme.typography.titleMedium) }
            items(matches.drop(1), key = { it.id }) { track ->
                Row(Modifier.fillMaxWidth().clickable { onPlay(track) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchSourceMark(track.source)
                    Text("${track.title} · ${track.artist}", Modifier.padding(start = 10.dp))
                }
            }
        }
    }
    if (singing) Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF101014), contentColor = Color.White) { body() }
    } else ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF17171D), contentColor = Color.White) { body() }
}

@Composable private fun AudioCandidate(track: Track, onPlay: (Track) -> Unit, onSave: (Track) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF28282D)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (track.channelAvatarUrl != null) AsyncImage(track.channelAvatarUrl, null, Modifier.size(38.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            else SearchSourceMark(track.source)
            Text(track.artist, style = MaterialTheme.typography.titleSmall)
        }
        AsyncImage(track.thumbnailUrl, null, Modifier.fillMaxWidth().aspectRatio(if (track.source == Source.YOUTUBE) 16f/9f else 1f)
            .clip(RoundedCornerShape(12.dp)).background(Color(0xFF34343A)), contentScale = ContentScale.Crop)
        Text(track.title, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onPlay(track) }) { Icon(Icons.Filled.PlayArrow, null); Text("Tocar") }
            OutlinedButton(onClick = { onSave(track) }) { Icon(VzIcons.PlaylistAdd, null); Text("Salvar") }
        }
    }
}
