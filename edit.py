#!/usr/bin/env python3
"""
Part 1: Reorganize notification components and remove `Vz` prefix from source files/symbols.

Run from the VzTune repository root:
    python3 edit_part1_rename_system.py

Idempotent: safe to re-run after applying.
"""
from __future__ import annotations

import os
import re
import shutil
import sys
from pathlib import Path

# 1. File moves/renames (relative to repo root).
FILE_MOVES: list[tuple[str, str]] = [
    # Move notification/banner components to ui/components/notifications/
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzInfoBar.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/notifications/InfoBar.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzInfoBarContent.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/notifications/InfoBarContent.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/DownloadStartedBanner.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/notifications/DownloadStartedBanner.kt",
    ),
    # Rename remaining Vz*.kt files in place
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/VzAuth.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/VzLoginWebView.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/LoginWebView.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/cards/VzRowCard.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/cards/RowCard.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/cards/VzTrackRow.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/cards/TrackRow.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/cards/VzVideoCard.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/cards/VideoCard.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/comments/VzComments.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/comments/Comments.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzEmptyState.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/EmptyState.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzLoadMoreContent.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/LoadMoreContent.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzLoading.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/Loading.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/headers/VzArtistHeader.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/headers/ArtistHeader.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/sheets/VzCoverEditor.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/sheets/CoverEditor.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/subscribe/VzSubscribeButton.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/subscribe/SubscribeButton.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzChipRow.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/ChipRow.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/VzDescription.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/Description.kt",
    ),
    (
        "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/VzIcons.kt",
        "app/src/main/kotlin/com/vztechcore/vztune/ui/icons/AppIcons.kt",
    ),
    (
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/VzLibraryCache.kt",
        "data/src/main/kotlin/com/vztechcore/vztune/data/prefs/store/LibraryCache.kt",
    ),
]

NOTIF_DIR = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/notifications"
OLD_FEEDBACK_PKG = "com.vztechcore.vztune.ui.components.feedback"
NEW_NOTIF_PKG = "com.vztechcore.vztune.ui.components.notifications"

# Symbols whose package moves from feedback -> notifications.
MOVED_TO_NOTIF_SYMBOLS: set[str] = {
    "DownloadStartedBanner",
    "VzInfoAction",
    "VzInfoBarHost",
    "VzInfoCenter",
    "VzInfoMessage",
    "VzInfoType",
    "vzActionForType",
    "vzExtractHttpCode",
    "VzErrorReason",
    "VzErrorReasonsSheet",
    "VzInfoBar",
    "vzErrorReasons",
    # Also handle already-renamed names if re-run
    "InfoAction",
    "InfoBarHost",
    "InfoCenter",
    "InfoMessage",
    "InfoType",
    "actionForType",
    "extractHttpCode",
    "ErrorReason",
    "ErrorReasonsSheet",
    "InfoBar",
    "errorReasons",
}

# 2. Declared symbol renames (old -> new).
SYMBOL_RENAMES: dict[str, str] = {
    # Auth
    "VzAuth": "Auth",
    "VzYouTubeActions": "YouTubeActions",
    # LoginWebView
    "VzAuthGateSheet": "AuthGateSheet",
    "VzLoginExplainerSheet": "LoginExplainerSheet",
    "VzLoginScreen": "LoginScreen",
    "VzLoginWebViewContent": "LoginWebViewContent",
    # Cards
    "VzRowCard": "RowCard",
    "VzTrackRow": "TrackRow",
    "VzVideoCard": "VideoCard",
    # Comments
    "VzComment": "Comment",
    "VzCommentRow": "CommentRow",
    "VzCommentSort": "CommentSort",
    "VzCommentsSheet": "CommentsSheet",
    # EmptyState
    "VzEmptyState": "EmptyState",
    # InfoBar
    "VzInfoAction": "InfoAction",
    "VzInfoBarHost": "InfoBarHost",
    "VzInfoCenter": "InfoCenter",
    "VzInfoMessage": "InfoMessage",
    "VzInfoType": "InfoType",
    "vzActionForType": "actionForType",
    "vzExtractHttpCode": "extractHttpCode",
    # InfoBarContent
    "VzErrorReason": "ErrorReason",
    "VzErrorReasonsSheet": "ErrorReasonsSheet",
    "VzInfoBar": "InfoBar",
    "vzErrorReasons": "errorReasons",
    # LoadMoreContent
    "VzLoadMoreContent": "LoadMoreContent",
    "VzLoadingDots": "LoadingDots",
    # Loading
    "VzLoading": "Loading",
    "VzLogoStatic": "LogoStatic",
    # CoverEditor
    "VzCoverEditor": "CoverEditor",
    # SubscribeButton
    "VzSubscribeButton": "SubscribeButton",
    # ChipRow
    "VzChipRow": "ChipRow",
    # Description
    "VzDescStat": "DescStat",
    "VzDescriptionSheet": "DescriptionSheet",
    "VzDescriptionText": "DescriptionText",
    # Icons (renamed to AppIcons to avoid colliding with Material Icons)
    "VzIcons": "AppIcons",
    # LibraryCache
    "VzCachePolicy": "CachePolicy",
    "VzCacheRecord": "CacheRecord",
    "VzCachedMedia": "CachedMedia",
    "VzLibraryCache": "LibraryCache",
}

# Build compiled regexes once (longest first so prefixes never shadow longer names)
_SORTED_SYMS = sorted(SYMBOL_RENAMES.keys(), key=len, reverse=True)
SYM_RE = re.compile(r"\b(" + "|".join(re.escape(s) for s in _SORTED_SYMS) + r")\b")

_SORTED_MOVED = sorted(MOVED_TO_NOTIF_SYMBOLS, key=len, reverse=True)
IMPORT_MOVE_RE = re.compile(
    r"^(import\s+)" + re.escape(OLD_FEEDBACK_PKG) + r"\.(" + "|".join(re.escape(s) for s in _SORTED_MOVED) + r")(\b.*)$",
    re.MULTILINE,
)

OLD_PKG_LINE_RE = re.compile(
    r"^package\s+" + re.escape(OLD_FEEDBACK_PKG) + r"\s*$",
    re.MULTILINE,
)


def iter_kt_files(repo_root: Path):
    for dirpath, dirnames, filenames in os.walk(repo_root):
        # Skip common build/vcs folders
        dirnames[:] = [
            d for d in dirnames if d not in {".git", ".gradle", "build", ".idea", "captures"}
        ]
        for fn in filenames:
            if fn.endswith(".kt") and not fn.endswith(".bak"):
                yield Path(dirpath) / fn


def main() -> int:
    repo_root = Path.cwd()
    if not (repo_root / "app/src/main/kotlin/com/vztechcore/vztune").is_dir():
        print("ERRO: Execute este script na raiz do repositório VzTune.", file=sys.stderr)
        return 1

    moved_files: list[tuple[str, str]] = []
    renamed_files: list[tuple[str, str]] = []
    skipped_files: list[str] = []

    # Step 1: Move / rename files
    for src_rel, dst_rel in FILE_MOVES:
        src = repo_root / src_rel
        dst = repo_root / dst_rel
        if src.exists():
            dst.parent.mkdir(parents=True, exist_ok=True)
            if dst.exists():
                print(f"AVISO: destino já existe, pulando move: {src_rel} -> {dst_rel}")
                skipped_files.append(src_rel)
                continue
            shutil.move(str(src), str(dst))
            if src.parent != dst.parent:
                moved_files.append((src_rel, dst_rel))
            else:
                renamed_files.append((src_rel, dst_rel))
        elif dst.exists():
            skipped_files.append(dst_rel)
        else:
            print(f"AVISO: arquivo não encontrado (nem origem nem destino): {src_rel}")

    # Step 2: Update package declaration in moved notification files
    notif_pkg_updated: list[str] = []
    notif_dir_path = repo_root / NOTIF_DIR
    if notif_dir_path.is_dir():
        for name in ("InfoBar.kt", "InfoBarContent.kt", "DownloadStartedBanner.kt"):
            p = notif_dir_path / name
            if not p.exists():
                continue
            text = p.read_text(encoding="utf-8")
            new_text, count = OLD_PKG_LINE_RE.subn(f"package {NEW_NOTIF_PKG}", text, count=1)
            if count > 0 and new_text != text:
                p.write_text(new_text, encoding="utf-8")
                notif_pkg_updated.append(str(p.relative_to(repo_root)))

    # Step 3: Update imports and symbols across all .kt files
    updated_kt: list[str] = []
    total_import_updates = 0
    total_symbol_updates = 0

    for kt in iter_kt_files(repo_root):
        text = kt.read_text(encoding="utf-8")
        new_text = text

        # 3a. Move imports from feedback -> notifications
        def _replace_import(m: re.Match) -> str:
            nonlocal total_import_updates
            total_import_updates += 1
            return f"{m.group(1)}{NEW_NOTIF_PKG}.{m.group(2)}{m.group(3)}"

        new_text = IMPORT_MOVE_RE.sub(_replace_import, new_text)

        # 3b. Rename declared Vz*/vz* symbols
        def _replace_sym(m: re.Match) -> str:
            nonlocal total_symbol_updates
            total_symbol_updates += 1
            return SYMBOL_RENAMES[m.group(1)]

        new_text = SYM_RE.sub(_replace_sym, new_text)

        if new_text != text:
            kt.write_text(new_text, encoding="utf-8")
            updated_kt.append(str(kt.relative_to(repo_root)))

    print("=== Part 1 concluída ===")
    print(f"Arquivos movidos para notifications/: {len(moved_files)}")
    for s, d in moved_files:
        print(f"  MOVE {s} -> {d}")
    print(f"Arquivos renomeados (sem prefixo Vz): {len(renamed_files)}")
    for s, d in renamed_files:
        print(f"  REN  {s} -> {d}")
    print(f"Declarações de package atualizadas:   {len(notif_pkg_updated)}")
    print(f"Arquivos .kt atualizados:             {len(updated_kt)}")
    print(f"Imports movidos (feedback->notif):    {total_import_updates}")
    print(f"Referências de símbolos renomeadas:   {total_symbol_updates}")
    if skipped_files and not moved_files and not renamed_files and not updated_kt:
        print("Status: tudo já estava aplicado (0 alterações).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())