#!/usr/bin/env python3
"""
TEMPORARY debug log screen + Account banner wiring for VzTune.
To remove later: delete the folder
  app/src/main/kotlin/com/vztechcore/vztune/ui/screens/debuglog/
and restore Placeholder("Home — coming soon") in AppNavHost.kt (and strip VzDebugLog.* calls).

Usage:
    python3 edit_debuglog_and_banner.py
"""
from pathlib import Path
import sys

DEBUG_DIR = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens/debuglog")

VZ_DEBUG_LOG_KT = """// TEMPORARY FILE - Remove after debugging account/banner flow.
package com.vztechcore.vztune.ui.screens.debuglog

import androidx.compose.runtime.mutableStateListOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DebugLevel {
    ERROR,   // Vermelho
    SUCCESS, // Verde
    WARN,    // Laranja
    INFO,    // Branco
}

data class DebugEntry(
    val id: Long,
    val time: String,
    val level: DebugLevel,
    val tag: String,
    val message: String,
)

object VzDebugLog {
    private const val MAX_LINES = 800
    private val lock = Any()
    private var nextId = 1L
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    val entries = mutableStateListOf<DebugEntry>()

    fun info(tag: String, message: String) = add(DebugLevel.INFO, tag, message)
    fun ok(tag: String, message: String) = add(DebugLevel.SUCCESS, tag, message)
    fun warn(tag: String, message: String) = add(DebugLevel.WARN, tag, message)
    fun error(tag: String, message: String) = add(DebugLevel.ERROR, tag, message)

    private fun add(level: DebugLevel, tag: String, message: String) {
        val entry = synchronized(lock) {
            DebugEntry(
                id = nextId++,
                time = timeFmt.format(Date()),
                level = level,
                tag = tag,
                message = message,
            )
        }
        // Append on the main thread when possible to keep Compose SnapshotStateList happy
        try {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                entries.add(entry)
                if (entries.size > MAX_LINES) {
                    val overflow = entries.size - MAX_LINES
                    entries.removeRange(0, overflow)
                }
            }
        } catch (_: Exception) {
            // Ignore in unit tests without Looper
        }
    }

    fun clear() {
        entries.clear()
    }

    fun asPlainText(): String =
        entries.joinToString("\\n") { "[${it.time}] [${it.level.name}] [${it.tag}] ${it.message}" }
}
"""

DEBUG_LOG_SCREEN_KT = """// TEMPORARY FILE - Remove after debugging account/banner flow.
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
"""


def replace_exact(rel_path: str, old: str, new: str, label: str, required: bool = True) -> bool:
    path = Path(rel_path)
    if not path.is_file():
        print(f"{'ERROR' if required else 'SKIP'}: File not found: {rel_path}")
        if required:
            sys.exit(1)
        return False
    content = path.read_text(encoding="utf-8")
    count = content.count(old)
    if count != 1:
        print(f"{'ERROR' if required else 'SKIP'}: Expected 1 match for [{label}] in {rel_path}, found {count}.")
        if required:
            sys.exit(1)
        return False
    path.write_text(content.replace(old, new, 1), encoding="utf-8")
    print(f"OK: {rel_path} ({label})")
    return True


def main() -> None:
    # 1. Create temporary debuglog folder + files
    DEBUG_DIR.mkdir(parents=True, exist_ok=True)
    (DEBUG_DIR / "VzDebugLog.kt").write_text(VZ_DEBUG_LOG_KT, encoding="utf-8")
    (DEBUG_DIR / "DebugLogScreen.kt").write_text(DEBUG_LOG_SCREEN_KT, encoding="utf-8")
    print(f"OK: Created {DEBUG_DIR}/VzDebugLog.kt and DebugLogScreen.kt")

    # 2. Wire DebugLogScreen into unused Home tab in AppNavHost.kt
    replace_exact(
        "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt",
        """                composable<Routes.Home> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.HOME)) {
                        Placeholder("Home — coming soon")
                    }
                }""",
        """                composable<Routes.Home> {
                    ScreenSlideIn(fromLeft = tabFromLeft(AppTab.HOME)) {
                        com.vztechcore.vztune.ui.screens.debuglog.DebugLogScreen()
                    }
                }""",
        "Home tab -> DebugLogScreen",
    )

    # 3. Hook VzDebugLog into Auth.kt (works whether edit_account_profile.py ran or not)
    auth_path = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt")
    if auth_path.is_file():
        auth_txt = auth_path.read_text(encoding="utf-8")
        if 'android.util.Log.d("VzAuth", "$endpoint (WEB) HTTP=$code' in auth_txt:
            auth_txt = auth_txt.replace(
                'android.util.Log.d("VzAuth", "$endpoint (WEB) HTTP=$code len=${text.length} sample=${text.take(300)}")',
                'android.util.Log.d("VzAuth", "$endpoint (WEB) HTTP=$code len=${text.length} sample=${text.take(300)}")\n'
                '                if (code in 200..299) com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.ok("Auth", "$endpoint (WEB) HTTP=$code len=${text.length}")\n'
                '                else com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.error("Auth", "$endpoint (WEB) HTTP=$code ${text.take(180)}")',
                1,
            )
            auth_txt = auth_txt.replace(
                'android.util.Log.d("VzAuth", "menu parsed: name=$foundName channelId=$foundChannelId avatar=${foundAvatar != null}")',
                'android.util.Log.d("VzAuth", "menu parsed: name=$foundName channelId=$foundChannelId avatar=${foundAvatar != null}")\n'
                '            com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.info("Auth", "menu: name=$foundName id=$foundChannelId avatar=${foundAvatar != null}")',
                1,
            )
            auth_txt = auth_txt.replace(
                'android.util.Log.d("VzAuth", "channel parsed: banner=${foundBanner != null} avatar=${foundAvatar != null}")',
                'android.util.Log.d("VzAuth", "channel parsed: banner=${foundBanner != null} avatar=${foundAvatar != null}")\n'
                '                val lvl = if (foundBanner != null) com.vztechcore.vztune.ui.screens.debuglog.DebugLevel.SUCCESS else com.vztechcore.vztune.ui.screens.debuglog.DebugLevel.WARN\n'
                '                if (lvl == com.vztechcore.vztune.ui.screens.debuglog.DebugLevel.SUCCESS) {\n'
                '                    com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.ok("Banner", "ENCONTRADO: ${foundBanner?.take(90)}")\n'
                '                } else {\n'
                '                    val headerKeys = header?.keys()?.asSequence()?.toList()?.joinToString(",") ?: "header=null"\n'
                '                    com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.warn("Banner", "banner=null | headerKeys=[$headerKeys]")\n'
                '                }',
                1,
            )
            auth_txt = auth_txt.replace(
                'android.util.Log.e("VzAuth", "refreshAccountName falhou: ${e.javaClass.simpleName}: ${e.message}")',
                'android.util.Log.e("VzAuth", "refreshAccountName falhou: ${e.javaClass.simpleName}: ${e.message}")\n'
                '            com.vztechcore.vztune.ui.screens.debuglog.VzDebugLog.error("Auth", "refreshAccountName: ${e.javaClass.simpleName}: ${e.message}")',
                1,
            )
            auth_path.write_text(auth_txt, encoding="utf-8")
            print("OK: app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt (VzDebugLog hooks)")
        else:
            print("SKIP: Auth.kt does not have edit_account_profile.py logs yet (run edit_account_profile.py first).")

    # 4. Best-effort check for the Account screen (added after VzTune-3.md)
    screens_dir = Path("app/src/main/kotlin/com/vztechcore/vztune/ui/screens")
    found_account_screen = None
    if screens_dir.is_dir():
        for kt in screens_dir.rglob("*.kt"):
            if "debuglog" in kt.parts:
                continue
            txt = kt.read_text(encoding="utf-8", errors="ignore")
            if "Sua conta" in txt and ("Curtidos" in txt or "Inscrições" in txt):
                found_account_screen = kt
                break

    if found_account_screen:
        print(f"INFO: Found Account screen at {found_account_screen}.")
        txt = found_account_screen.read_text(encoding="utf-8")
        if "bannerUrl" not in txt and "channelBannerUrl" not in txt:
            print("WARN: Account screen does not reference bannerUrl or channelBannerUrl yet!")
            print("      Send that file (or a quick VzDump) if you want an exact UI banner patch + redesign.")
    else:
        print("INFO: Account screen file not in this checkout; Home debug screen is ready.")

    print("\nAll done!")


if __name__ == "__main__":
    main()