// Copyright (C) 2026 VzTechCore - Vtzin x
// Comment composer for Shorts / videos. Drop it in any sheet:
// YouTubeCommentComposer(videoId = ..., onLoginClick = { navigate to Routes.Login })
package com.vztechcore.vztune.ui.components.text

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vztechcore.vztune.ui.screens.login.YouTubeActionsViewModel

@Composable
fun YouTubeCommentComposer(
    videoId: String,
    onLoginClick: () -> Unit,
    onPosted: () -> Unit = {},
    actionsVm: YouTubeActionsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val actionState by actionsVm.state.collectAsStateWithLifecycle()
    var text by remember(videoId) { mutableStateOf("") }
    Column(modifier.fillMaxWidth().padding(12.dp)) {
        if (!actionsVm.isLoggedIn) {
            Text("Entre para comentar no YouTube.", color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onLoginClick, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                Text("Entrar na conta do YouTube", fontWeight = FontWeight.Bold)
            }
            return
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Adicione um comentario...") },
            minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            actionState.message?.let { Text(it, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.weight(1f)) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    if (text.isNotBlank()) {
                        actionsVm.postComment(videoId, text)
                        text = ""
                        onPosted()
                    }
                },
                enabled = text.isNotBlank() && actionState.busyAction == null,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text(if (actionState.busyAction == "comment") "Enviando..." else "Comentar", fontWeight = FontWeight.Bold) }
        }
    }
}
