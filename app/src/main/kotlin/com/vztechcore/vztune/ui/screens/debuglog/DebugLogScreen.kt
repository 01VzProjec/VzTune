// TEMPORARY FILE - Remove after debugging account/banner flow.
package com.vztechcore.vztune.ui.screens.debuglog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vztechcore.vztune.data.auth.AccountRepo
import com.vztechcore.vztune.ui.components.auth.Auth
import kotlinx.coroutines.launch

private val ColorError = Color(0xFFFF6B6B)   // Vermelho
private val ColorSuccess = Color(0xFF69F0AE) // Verde
private val ColorWarn = Color(0xFFFFB74D)    // Laranja
private val ColorInfo = Color(0xFFFFFFFF)    // Branco

@Composable
fun DebugLogScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var filter by remember { mutableStateOf<DebugLevel?>(null) }

    val filtered = remember(VzDebugLog.entries.size, filter) {
        if (filter == null) VzDebugLog.entries.toList()
        else VzDebugLog.entries.filter { it.level == filter }
    }

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.scrollToItem(filtered.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0D))
            .statusBarsPadding()
            .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Debug Log (Temp)",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${VzDebugLog.entries.size} / 800 linhas • ID=${Auth.channelId ?: "null"}",
                    color = Color(0xFF9E9EA8),
                    fontSize = 11.sp,
                )
            }
            TextButton(onClick = {
                scope.launch {
                    VzDebugLog.info("UI", "Forcando refresh manual da conta...")
                    Auth.refreshAccountName(context)
                    runCatching { AccountRepo.refreshManual() }
                        .onSuccess { VzDebugLog.ok("UI", "refreshManual: $it") }
                        .onFailure { VzDebugLog.error("UI", "refreshManual erro: ${it.message}") }
                }
            }) {
                Text("Testar", color = ColorSuccess, fontSize = 12.sp)
            }
            TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("VzDebugLog", VzDebugLog.asPlainText()))
                Toast.makeText(context, "Logs copiados!", Toast.LENGTH_SHORT).show()
            }) {
                Text("Copiar", color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = { VzDebugLog.clear() }) {
                Text("Limpar", color = ColorWarn, fontSize = 12.sp)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            @Composable
            fun chip(label: String, level: DebugLevel?, tint: Color) {
                FilterChip(
                    selected = filter == level,
                    onClick = { filter = level },
                    label = { Text(label, fontSize = 11.sp, color = tint) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tint.copy(alpha = 0.18f),
                        containerColor = Color(0xFF1A1A22),
                    ),
                )
            }
            chip("Todos", null, Color.White)
            chip("Erros", DebugLevel.ERROR, ColorError)
            chip("OK", DebugLevel.SUCCESS, ColorSuccess)
            chip("Avisos", DebugLevel.WARN, ColorWarn)
            chip("Info", DebugLevel.INFO, ColorInfo)
        }

        Spacer(Modifier.height(6.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nenhum log ainda. Clique em 'Testar' ou abra sua conta.",
                    color = Color(0xFF888894),
                    fontSize = 13.sp,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(filtered, key = { it.id }) { item ->
                    val tint = when (item.level) {
                        DebugLevel.ERROR -> ColorError
                        DebugLevel.SUCCESS -> ColorSuccess
                        DebugLevel.WARN -> ColorWarn
                        DebugLevel.INFO -> ColorInfo
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tint.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "${item.time} [${item.tag}] ${item.message}",
                            color = tint,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}
