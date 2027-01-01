#!/usr/bin/env python3
"""
Part 4:
  1. Keep screen awake (FLAG_KEEP_SCREEN_ON) while in Shorts or Feed.
  2. Animated top volume bar (Instagram Reels style) driven by AudioManager.STREAM_MUSIC changes.
  3. Move VzTechCore Loading() below "Carregando Feed..." with generous size (120.dp).
  4. Thicken FeedOutline strokeLineWidth from 2.4f to 4.0f to match other AppBottomBar icons.

Run from the VzTune repository root (after Parts 1, 2, and 3):
    python3 edit_part4.py

Idempotent: safe to re-run after applying.
"""
from __future__ import annotations

import os
import sys
from pathlib import Path


def replace_once(text: str, old: str, new: str, label: str) -> tuple[str, bool]:
    if new and new in text:
        return text, False
    count = text.count(old)
    if count == 0:
        raise RuntimeError(f"Trecho não encontrado ({label}). Verifique se as Partes 1, 2 e 3 foram aplicadas.")
    if count > 1:
        raise RuntimeError(f"Trecho ambíguo ({count}x) em {label}.")
    return text.replace(old, new, 1), True


def write_if_changed(path: Path, old: str, new: str, changed: list[str]) -> None:
    if new != old:
        path.write_text(new, encoding="utf-8")
        changed.append(str(path))


def update_feed_outline_icon(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/navigation/FeedOutline.kt"
    orig = p.read_text(encoding="utf-8")
    if "strokeLineWidth = 4.0f" in orig:
        return
    txt, _ = replace_once(
        orig,
        "strokeLineWidth = 2.4f,",
        "strokeLineWidth = 4.0f,",
        "FeedOutline strokeLineWidth 2.4f -> 4.0f",
    )
    write_if_changed(p, orig, txt, changed)


def update_shorts_screen(root: Path, changed: list[str]) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt"
    orig = p.read_text(encoding="utf-8")
    if "FLAG_KEEP_SCREEN_ON" in orig and "ReelsVolumeBar" in orig:
        return
    txt = orig

    # Imports needed for keep-screen-on and AudioManager volume observer
    needed_imports = [
        "import android.app.Activity\n",
        "import android.content.Context\n",
        "import android.content.ContextWrapper\n",
        "import android.database.ContentObserver\n",
        "import android.media.AudioManager\n",
        "import android.os.Handler\n",
        "import android.os.Looper\n",
        "import android.provider.Settings\n",
        "import android.view.WindowManager\n",
        "import androidx.compose.animation.core.animateFloatAsState\n",
    ]
    missing = "".join(imp for imp in needed_imports if imp not in txt)
    if missing:
        txt, _ = replace_once(
            txt,
            "import android.content.Intent\n",
            "import android.content.Intent\n" + missing,
            "ShortsScreen part 4 imports",
        )

    # 1. Keep screen on while Shorts/Feed is visible
    txt, _ = replace_once(
        txt,
        "    val context = LocalContext.current\n",
        """    val context = LocalContext.current
    DisposableEffect(context) {
        val window = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
""",
        "ShortsScreen FLAG_KEEP_SCREEN_ON",
    )

    # 3. Loading() below "Carregando Feed..." with generous size (120.dp)
    txt, _ = replace_once(
        txt,
        """                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Loading()
                    Spacer(Modifier.height(12.dp))
                    Text("Carregando Feed...", color = Color.White.copy(alpha = 0.75f))
                }""",
        """                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Carregando Feed...", color = Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.height(12.dp))
                    Loading(modifier = Modifier.size(120.dp))
                }""",
        "ShortsScreen Loading below Carregando Feed",
    )

    # 2. Animated volume bar overlay (Instagram Reels style) near top below status bar
    txt, _ = replace_once(
        txt,
        """    // Barra de informacoes dos comentarios (curtir / comentar / responder):""",
        """    if (!isInPiP) {
        ReelsVolumeBar(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp, start = 20.dp, end = 20.dp),
        )
    }

    // Barra de informacoes dos comentarios (curtir / comentar / responder):""",
        "ShortsScreen ReelsVolumeBar mount",
    )

    # Check if ShortsScreen is inside a Box or root function; wait — ShortsScreen's root ends before InfoBarHost!
    # So we mount ReelsVolumeBar inside the root Box right next to AnimatedVisibility(cueVisible) instead.
    if "ReelsVolumeBar(" in txt:
        txt = txt.replace(
            """    if (!isInPiP) {
        ReelsVolumeBar(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp, start = 20.dp, end = 20.dp),
        )
    }

    // Barra de informacoes dos comentarios (curtir / comentar / responder):""",
            """    // Barra de informacoes dos comentarios (curtir / comentar / responder):""",
            1,
        )
        txt, _ = replace_once(
            txt,
            """            if (!showComments) ShortsProgressBar(player = player, videoId = currentTrack.id,""",
            """            ReelsVolumeBar(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp, start = 20.dp, end = 20.dp),
            )

            if (!showComments) ShortsProgressBar(player = player, videoId = currentTrack.id,""",
            "ShortsScreen ReelsVolumeBar inside root Box",
        )

    # Append ReelsVolumeBar composable
    txt += """
@Composable
private fun ReelsVolumeBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var fraction by remember {
        val max = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: max
        mutableFloatStateOf(cur.toFloat() / max.toFloat())
    }
    var changeToken by remember { mutableLongStateOf(0L) }
    var visible by remember { mutableStateOf(false) }

    DisposableEffect(context, audioManager) {
        if (audioManager == null) {
            return@DisposableEffect onDispose {}
        }
        var lastVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (cur != lastVol) {
                    lastVol = cur
                    fraction = (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                    changeToken++
                }
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer,
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    LaunchedEffect(changeToken) {
        if (changeToken > 0L) {
            visible = true
            delay(1_800L)
            visible = false
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 120),
        label = "reelsVolumeFraction",
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(260)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.28f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(Color.White),
            )
        }
    }
}
"""
    write_if_changed(p, orig, txt, changed)


def main() -> int:
    root = Path.cwd()
    if not (root / "app/src/main/kotlin/com/vztechcore/vztune").is_dir():
        print("ERRO: Execute este script na raiz do repositório VzTune.", file=sys.stderr)
        return 1

    changed: list[str] = []
    update_feed_outline_icon(root, changed)
    update_shorts_screen(root, changed)

    print("=== Part 4 concluída ===")
    print(f"Arquivos atualizados: {len(changed)}")
    for c in changed:
        print(f"  MOD  {os.path.relpath(c, root)}")
    if not changed:
        print("Status: tudo já estava aplicado (0 alterações).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())