#!/usr/bin/env python3
"""
Idempotent follow-up patch (v2) for VzTune YT Music diagnostics & error sheet.
Run from the VzTune project root AFTER edit.py: python3 edit_v2.py
Uses only the Python standard library. Does not create temp files or delete files.
"""

from pathlib import Path
import sys


ROOT = Path.cwd()


def read_text(rel_path: str) -> str:
    path = ROOT / rel_path
    if not path.is_file():
        raise FileNotFoundError(f"Missing target file: {rel_path}")
    return path.read_text(encoding="utf-8")


def write_text(rel_path: str, content: str) -> None:
    path = ROOT / rel_path
    path.write_text(content, encoding="utf-8")


def replace_once(content: str, old: str, new: str, label: str, rel_path: str) -> str:
    count = content.count(old)
    if count == 0:
        raise ValueError(f"[{rel_path}] Expected snippet not found for: {label}")
    if count > 1:
        raise ValueError(f"[{rel_path}] Expected snippet matched {count} times for: {label}")
    return content.replace(old, new, 1)


def patch_innertube_v2() -> str:
    rel = "data/src/main/kotlin/com/vztechcore/vztune/data/innertube/Innertube.kt"
    content = read_text(rel)
    if "private fun extractErrorSummary(" in content and "lastBlockedHttpCode" in content:
        return "ALREADY_APPLIED"

    # 1. Add optional serverDetail field to InnerTubeException (backwards compatible)
    content = replace_once(
        content,
        "    override val message: String,\n"
        "    cause: Throwable? = null,\n"
        ") : IOException(message, cause)",
        "    override val message: String,\n"
        "    cause: Throwable? = null,\n"
        "    val serverDetail: String? = null,\n"
        ") : IOException(message, cause)",
        "InnerTubeException.serverDetail",
        rel,
    )

    # 2. Track cooldown code (429 or 403)
    content = replace_once(
        content,
        "    @Volatile\n"
        "    private var consecutiveRateLimits: Int = 0",
        "    @Volatile\n"
        "    private var consecutiveRateLimits: Int = 0\n\n"
        "    @Volatile\n"
        "    private var lastBlockedHttpCode: Int = 0",
        "lastBlockedHttpCode field",
        rel,
    )

    # 3. Read & sanitize non-2xx error body and apply cooldown on 429 and 403
    old_read_err = (
        "        val code = response.code\n"
        "        if (!response.isSuccessful) {\n"
        "            val mapped = classifyHttpCode(endpoint, code)\n"
        "            if (code == 429) registerRateLimit()\n"
        "            recordDiagnostic(endpoint, \"HTTP $code\", elapsedMs, mapped.kind.name)\n"
        "            throw mapped\n"
        "        }"
    )
    new_read_err = (
        "        val code = response.code\n"
        "        if (!response.isSuccessful) {\n"
        "            val rawBody = runCatching { response.body?.string() }.getOrNull()\n"
        "            val serverDetail = extractErrorSummary(rawBody)\n"
        "            val mapped = classifyHttpCode(endpoint, code, serverDetail)\n"
        "            if (code == 429 || code == 403) registerRateLimit(code)\n"
        "            val note = if (!serverDetail.isNullOrBlank()) \"${mapped.kind.name} | $serverDetail\" else mapped.kind.name\n"
        "            recordDiagnostic(endpoint, \"HTTP $code\", elapsedMs, note)\n"
        "            throw mapped\n"
        "        }"
    )
    content = replace_once(content, old_read_err, new_read_err, "readResponse error body", rel)

    # 4. Update checkRateLimitCooldown / registerRateLimit / resetRateLimit
    old_cooldown = (
        "    private fun checkRateLimitCooldown(endpoint: String): InnerTubeException? {\n"
        "        val remainingMs = rateLimitUntilMs - System.currentTimeMillis()\n"
        "        if (remainingMs <= 0L) return null\n"
        "        val seconds = (remainingMs + 999L) / 1000L\n"
        "        recordDiagnostic(endpoint, \"COOLDOWN 429\", 0L, \"${seconds}s left\")\n"
        "        return InnerTubeException(\n"
        "            kind = InnerTubeErrorKind.RATE_LIMIT,\n"
        "            httpCode = 429,\n"
        "            endpoint = endpoint,\n"
        "            message = \"InnerTube HTTP 429 (cooldown ${seconds}s)\",\n"
        "        )\n"
        "    }\n\n"
        "    private fun registerRateLimit() {\n"
        "        val count = consecutiveRateLimits + 1\n"
        "        consecutiveRateLimits = count\n"
        "        val cooldown = minOf(RATE_LIMIT_MAX_COOLDOWN_MS, RATE_LIMIT_BASE_COOLDOWN_MS * count)\n"
        "        rateLimitUntilMs = System.currentTimeMillis() + cooldown\n"
        "    }\n\n"
        "    private fun resetRateLimit() {\n"
        "        if (consecutiveRateLimits != 0 || rateLimitUntilMs != 0L) {\n"
        "            consecutiveRateLimits = 0\n"
        "            rateLimitUntilMs = 0L\n"
        "        }\n"
        "    }"
    )
    new_cooldown = (
        "    private fun checkRateLimitCooldown(endpoint: String): InnerTubeException? {\n"
        "        val remainingMs = rateLimitUntilMs - System.currentTimeMillis()\n"
        "        if (remainingMs <= 0L) return null\n"
        "        val seconds = (remainingMs + 999L) / 1000L\n"
        "        val code = if (lastBlockedHttpCode == 403) 403 else 429\n"
        "        val kind = if (code == 403) InnerTubeErrorKind.FORBIDDEN else InnerTubeErrorKind.RATE_LIMIT\n"
        "        recordDiagnostic(endpoint, \"COOLDOWN $code\", 0L, \"${seconds}s left\")\n"
        "        return InnerTubeException(\n"
        "            kind = kind,\n"
        "            httpCode = code,\n"
        "            endpoint = endpoint,\n"
        "            message = \"InnerTube HTTP $code (cooldown ${seconds}s)\",\n"
        "        )\n"
        "    }\n\n"
        "    private fun registerRateLimit(code: Int) {\n"
        "        val count = consecutiveRateLimits + 1\n"
        "        consecutiveRateLimits = count\n"
        "        lastBlockedHttpCode = code\n"
        "        val cooldown = minOf(RATE_LIMIT_MAX_COOLDOWN_MS, RATE_LIMIT_BASE_COOLDOWN_MS * count)\n"
        "        rateLimitUntilMs = System.currentTimeMillis() + cooldown\n"
        "    }\n\n"
        "    private fun resetRateLimit() {\n"
        "        if (consecutiveRateLimits != 0 || rateLimitUntilMs != 0L || lastBlockedHttpCode != 0) {\n"
        "            consecutiveRateLimits = 0\n"
        "            rateLimitUntilMs = 0L\n"
        "            lastBlockedHttpCode = 0\n"
        "        }\n"
        "    }"
    )
    content = replace_once(content, old_cooldown, new_cooldown, "cooldown for 429 and 403", rel)

    # 5. Update classifyHttpCode and add extractErrorSummary
    old_classify = (
        "    private fun classifyHttpCode(endpoint: String, code: Int): InnerTubeException {\n"
        "        val kind = when (code) {\n"
        "            429 -> InnerTubeErrorKind.RATE_LIMIT\n"
        "            403 -> InnerTubeErrorKind.FORBIDDEN\n"
        "            401 -> InnerTubeErrorKind.UNAUTHORIZED\n"
        "            in 500..599 -> InnerTubeErrorKind.SERVER\n"
        "            else -> InnerTubeErrorKind.HTTP\n"
        "        }\n"
        "        return InnerTubeException(\n"
        "            kind = kind,\n"
        "            httpCode = code,\n"
        "            endpoint = endpoint,\n"
        "            message = \"InnerTube HTTP $code\",\n"
        "        )\n"
        "    }"
    )
    new_classify = (
        "    private fun classifyHttpCode(endpoint: String, code: Int, serverDetail: String? = null): InnerTubeException {\n"
        "        val kind = when (code) {\n"
        "            429 -> InnerTubeErrorKind.RATE_LIMIT\n"
        "            403 -> InnerTubeErrorKind.FORBIDDEN\n"
        "            401 -> InnerTubeErrorKind.UNAUTHORIZED\n"
        "            in 500..599 -> InnerTubeErrorKind.SERVER\n"
        "            else -> InnerTubeErrorKind.HTTP\n"
        "        }\n"
        "        return InnerTubeException(\n"
        "            kind = kind,\n"
        "            httpCode = code,\n"
        "            endpoint = endpoint,\n"
        "            message = \"InnerTube HTTP $code\",\n"
        "            serverDetail = serverDetail,\n"
        "        )\n"
        "    }\n\n"
        "    private fun extractErrorSummary(rawBody: String?): String? {\n"
        "        val body = rawBody?.trim().orEmpty()\n"
        "        if (body.isEmpty()) return null\n"
        "        val parsed = runCatching {\n"
        "            val json = JSONObject(body)\n"
        "            val err = json.optJSONObject(\"error\") ?: return@runCatching null\n"
        "            val status = err.optString(\"status\").trim().takeIf { it.isNotEmpty() }\n"
        "            val message = err.optString(\"message\").replace(Regex(\"\\\\s+\"), \" \").trim().takeIf { it.isNotEmpty() }\n"
        "            val reason = err.optJSONArray(\"errors\")\n"
        "                ?.optJSONObject(0)\n"
        "                ?.optString(\"reason\")\n"
        "                ?.trim()\n"
        "                ?.takeIf { it.isNotEmpty() }\n"
        "            listOfNotNull(\n"
        "                status?.let { \"status=$it\" },\n"
        "                reason?.let { \"reason=$it\" },\n"
        "                message?.let { \"msg=${it.take(140)}\" },\n"
        "            ).joinToString(\", \").takeIf { it.isNotEmpty() }\n"
        "        }.getOrNull()\n"
        "        if (parsed != null) return parsed\n"
        "        // Plain text or HTML error response: keep a single sanitized short line.\n"
        "        val compact = body\n"
        "            .replace(Regex(\"<[^>]+>\"), \" \")\n"
        "            .replace(Regex(\"\\\\s+\"), \" \")\n"
        "            .trim()\n"
        "        return compact.takeIf { it.isNotEmpty() }?.take(160)\n"
        "    }"
    )
    content = replace_once(content, old_classify, new_classify, "classifyHttpCode + extractErrorSummary", rel)

    # 6. Include serverDetail and blocked code in formatDiagnostics
    old_fmt = (
        "        val remainingMs = rateLimitUntilMs - System.currentTimeMillis()\n"
        "        if (remainingMs > 0L) {\n"
        "            sb.appendLine(\"cooldown429=${(remainingMs + 999L) / 1000L}s (hits=$consecutiveRateLimits)\")\n"
        "        }\n"
        "        if (lastError != null) {\n"
        "            sb.appendLine(\"lastError=${lastError.kind.name} code=${lastError.httpCode ?: \"-\"} ep=${lastError.endpoint}\")\n"
        "            sb.appendLine(\"detail=${lastError.message}\")\n"
        "        }"
    )
    new_fmt = (
        "        val remainingMs = rateLimitUntilMs - System.currentTimeMillis()\n"
        "        if (remainingMs > 0L) {\n"
        "            val blockedCode = if (lastBlockedHttpCode != 0) lastBlockedHttpCode else 429\n"
        "            sb.appendLine(\"cooldown=${(remainingMs + 999L) / 1000L}s (hits=$consecutiveRateLimits, http=$blockedCode)\")\n"
        "        }\n"
        "        if (lastError != null) {\n"
        "            sb.appendLine(\"lastError=${lastError.kind.name} code=${lastError.httpCode ?: \"-\"} ep=${lastError.endpoint}\")\n"
        "            sb.appendLine(\"detail=${lastError.message}\")\n"
        "            if (!lastError.serverDetail.isNullOrBlank()) {\n"
        "                sb.appendLine(\"server=${lastError.serverDetail}\")\n"
        "            }\n"
        "        }"
    )
    content = replace_once(content, old_fmt, new_fmt, "formatDiagnostics serverDetail", rel)

    write_text(rel, content)
    return "UPDATED"


def patch_vz_info_bar_content_v2() -> str:
    rel = "app/src/main/kotlin/com/vztechcore/vztune/ui/components/feedback/VzInfoBarContent.kt"
    content = read_text(rel)
    if "LocalConfiguration.current.screenHeightDp" in content and "Acesso recusado temporariamente" in content:
        return "ALREADY_APPLIED"

    # 1. Import LocalConfiguration
    content = replace_once(
        content,
        "import androidx.compose.ui.platform.LocalContext\n",
        (
            "import androidx.compose.ui.platform.LocalConfiguration\n"
            "import androidx.compose.ui.platform.LocalContext\n"
        ),
        "LocalConfiguration import",
        rel,
    )

    # 2. Avoid misleading "session expired" copy for anonymous YT Music requests
    old_401_403 = (
        "        \"401\", \"403\" -> list += VzErrorReason(\n"
        "            \"Sua sessão expirou (erro $code)\",\n"
        "            \"O YouTube não reconheceu mais a sua conta. Conecta de novo que volta a funcionar.\",\n"
        "        )"
    )
    new_401_403 = (
        "        \"401\", \"403\" -> {\n"
        "            if (action == VzInfoAction.YTMUSIC) {\n"
        "                list += VzErrorReason(\n"
        "                    \"Acesso recusado temporariamente (erro $code)\",\n"
        "                    \"Esse carregamento do YT Music é anônimo (não usa sua conta), então reconectar o login não resolve. O servidor provavelmente recusou por rajada de requisições ou IP compartilhado nos dados móveis.\",\n"
        "                )\n"
        "            } else {\n"
        "                list += VzErrorReason(\n"
        "                    \"Sua sessão expirou (erro $code)\",\n"
        "                    \"O YouTube não reconheceu mais a sua conta. Conecta de novo que volta a funcionar.\",\n"
        "                )\n"
        "            }\n"
        "        }"
    )
    content = replace_once(content, old_401_403, new_401_403, "401/403 YTMUSIC wording", rel)

    # 3. Cap bottom sheet height so it never fills the entire screen
    old_sheet = (
        "    val context = LocalContext.current\n"
        "    val reasons = remember(message) { vzErrorReasons(message.action, message.errorCode) }\n"
        "    ModalBottomSheet(\n"
        "        onDismissRequest = onDismiss,\n"
        "        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),\n"
        "        containerColor = Color(0xFF121829),\n"
        "        contentColor = Color.White,\n"
        "    ) {\n"
        "        Column(\n"
        "            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())\n"
        "                .padding(horizontal = 20.dp).padding(bottom = 32.dp)\n"
        "        ) {"
    )
    new_sheet = (
        "    val context = LocalContext.current\n"
        "    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f\n"
        "    val reasons = remember(message) { vzErrorReasons(message.action, message.errorCode) }\n"
        "    ModalBottomSheet(\n"
        "        onDismissRequest = onDismiss,\n"
        "        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),\n"
        "        containerColor = Color(0xFF121829),\n"
        "        contentColor = Color.White,\n"
        "    ) {\n"
        "        Column(\n"
        "            Modifier\n"
        "                .fillMaxWidth()\n"
        "                .heightIn(max = maxSheetHeight)\n"
        "                .verticalScroll(rememberScrollState())\n"
        "                .padding(horizontal = 20.dp)\n"
        "                .padding(bottom = 28.dp)\n"
        "        ) {"
    )
    content = replace_once(content, old_sheet, new_sheet, "sheet max height", rel)

    # 4. Show YT Music-specific troubleshooting tips instead of comment tips
    old_tips = (
        "            listOf(\n"
        "                \"Espera um pouco e tenta de novo.\",\n"
        "                \"Tenta sem link ou número no texto.\",\n"
        "                \"Reconecta a conta, se ela tiver desconectado.\",\n"
        "                \"Testa a mesma ação no app do YouTube, pra ver se é do app ou da conta.\",\n"
        "            ).forEach { tip ->"
    )
    new_tips = (
        "            val tips = if (message.action == VzInfoAction.YTMUSIC) {\n"
        "                listOf(\n"
        "                    \"Aguarda alguns segundos antes de fazer outra busca.\",\n"
        "                    \"Evita trocar rápido demais entre abas para não gerar rajadas.\",\n"
        "                    \"Se estiver nos dados móveis, testa no Wi-Fi (ou ativa/desativa modo avião para renovar o IP).\",\n"
        "                    \"Copia o log acima para ver o motivo exato devolvido pelo servidor.\",\n"
        "                )\n"
        "            } else {\n"
        "                listOf(\n"
        "                    \"Espera um pouco e tenta de novo.\",\n"
        "                    \"Tenta sem link ou número no texto.\",\n"
        "                    \"Reconecta a conta, se ela tiver desconectado.\",\n"
        "                    \"Testa a mesma ação no app do YouTube, pra ver se é do app ou da conta.\",\n"
        "                )\n"
        "            }\n"
        "            tips.forEach { tip ->"
    )
    content = replace_once(content, old_tips, new_tips, "YTMUSIC troubleshooting tips", rel)

    write_text(rel, content)
    return "UPDATED"


def main() -> int:
    steps = [
        ("Innertube.kt", patch_innertube_v2),
        ("VzInfoBarContent.kt", patch_vz_info_bar_content_v2),
    ]

    print("Applying VzTune YT Music diagnostics & sheet patch (v2)...")
    for name, fn in steps:
        try:
            status = fn()
            print(f"  [{status}] {name}")
        except Exception as exc:
            print(f"  [ERROR] {name}: {exc}", file=sys.stderr)
            return 1

    print("Done. All 2 files processed cleanly.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())