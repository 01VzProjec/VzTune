#!/usr/bin/env python3
"""
phase1_multi_account.py — Fase 1 do sistema multi-conta isolado + Conta Local do VzTune:
1. AccountAvatarStorage.kt — Copia foto da galeria para armazenamento interno (filesDir/accounts/<id>/avatar.jpg)
2. LocalAccountSetupSheet.kt — Submenu inicial (ModalBottomSheet azul marinho 0xFF121829) com foto + nome da conta local
3. AccountCacheStore.kt — Cofre isolado por accountId (account_json_v3_<id>) com migração automática do cache v2
4. Auth.kt — AccountType (YOUTUBE / LOCAL / INCOGNITO), sessionGeneration & activeAccountKey (StateFlow),
   isOwnChannel(id) estrito para a conta ativa, createOrUpdateLocalAccount(), troca atômica sem vazar dados entre contas
5. AccountRepo.kt / CookieAccountRepository.kt — saveCurrentToCache(), reloadForActiveAccount() e trava de geração
6. AppNavHost.kt — Exibe o LocalAccountSetupSheet na primeira abertura e usa Auth.isOwnChannel() no redirect de canal

Uso:
  python3 phase1_multi_account.py
  (ou passe o caminho raiz do repositório como primeiro argumento)
"""

from pathlib import Path
import sys


ACCOUNT_AVATAR_STORAGE_KT = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object AccountAvatarStorage {
    private const val MAX_DIM = 512

    fun copyAvatarToInternal(context: Context, accountId: String, sourceUri: Uri): String? {
        return runCatching {
            val safeId = accountId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "local_default" }
            val dir = File(context.filesDir, "accounts/$safeId").apply { mkdirs() }
            val target = File(dir, "avatar_${System.currentTimeMillis()}.jpg")

            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            val bitmap = input.use { BitmapFactory.decodeStream(it) } ?: return null
            val scaled = scaleDown(bitmap, MAX_DIM)
            try {
                FileOutputStream(target).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
            } finally {
                if (scaled !== bitmap) scaled.recycle()
                bitmap.recycle()
            }

            // Limpa avatares antigos da mesma conta
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("avatar_") && file != target) {
                    runCatching { file.delete() }
                }
            }

            Uri.fromFile(target).toString()
        }.getOrNull()
    }

    private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }
}
"""


LOCAL_ACCOUNT_SETUP_SHEET_KT = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.auth

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.AddPhotoAlternate

private val SetupSheetBg = Color(0xFF121829)
private val SetupBorder = Color.White.copy(alpha = 0.14f)
private val SetupMuted = Color.White.copy(alpha = 0.68f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalAccountSetupSheet(
    onCreate: (name: String, avatarUri: Uri?) -> Unit,
    onSkip: () -> Unit,
    onGoYouTubeLogin: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) avatarUri = uri
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onSkip,
        sheetState = sheetState,
        containerColor = SetupSheetBg,
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Criar conta local",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Start),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Salve seus favoritos, playlists e histórico neste celular sem precisar conectar uma conta do Google.",
                color = SetupMuted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.Start),
            )

            Spacer(Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(BorderStroke(1.5.dp, SetupBorder), CircleShape)
                    .clickable {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUri != null) {
                    AsyncImage(
                        model = avatarUri,
                        contentDescription = "Foto da conta local",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = AppIcons.AddPhotoAlternate,
                        contentDescription = "Adicionar foto",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (avatarUri != null) "Toque para trocar a foto" else "Adicionar foto (opcional)",
                color = SetupMuted,
                fontSize = 12.sp,
            )

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome da conta local") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF5AB0FF),
                    unfocusedBorderColor = SetupBorder,
                    focusedLabelColor = Color(0xFF5AB0FF),
                    unfocusedLabelColor = SetupMuted,
                    cursorColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .clickable {
                        onCreate(name.trim().ifBlank { "Conta local" }, avatarUri)
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Continuar",
                    color = Color(0xFF0F172A),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onGoYouTubeLogin) {
                    Text("Entrar com YouTube", color = Color(0xFF5AB0FF), fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onSkip) {
                    Text("Agora não", color = SetupMuted, fontSize = 13.sp)
                }
            }
        }
    }
}
"""


ACCOUNT_CACHE_STORE_KT = """/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.data.auth

import com.vztechcore.vztune.ui.components.auth.Auth

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CachedAccount(
    val likedVideoIds: Set<String> = emptySet(),
    val likedMusicIds: Set<String> = emptySet(),
    val subscribedChannelIds: Set<String> = emptySet(),
    val subscribedChannels: List<SubscribedChannel> = emptyList(),
    val myCommentedVideoIds: Set<String> = emptySet(),
    val myComments: List<MyCommentInfo> = emptyList(),
    val myPlaylists: List<PlaylistInfo> = emptyList(),
    val myPublishedVideos: List<PublishedVideoInfo> = emptyList(),
    val allTags: Set<String> = emptySet(),
    val lastSyncMillis: Long = 0L,
    val channelName: String? = null,
    val channelId: String? = null,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null
)

object AccountCacheStore {
    private const val PREFS = "vztune_account_cache"
    private const val KEY_JSON_LEGACY = "account_json_v2"
    private const val KEY_PREFIX = "account_json_v3_"

    private const val KEY_LIKED = "liked_ids"
    private const val KEY_SUBS = "subscribed_ids"
    private const val KEY_COMMENTED = "commented_ids"
    private const val KEY_LAST_SYNC = "last_sync_millis"
    private const val KEY_CHANNEL_NAME = "channel_name"

    private fun keyFor(accountId: String): String {
        val clean = accountId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "$KEY_PREFIX$clean"
    }

    fun load(context: Context): CachedAccount {
        return load(context, Auth.activeAccountKey.value)
    }

    fun load(context: Context, accountId: String?): CachedAccount {
        if (accountId.isNullOrBlank()) return CachedAccount()
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val scopedKey = keyFor(accountId)
            val json = prefs.getString(scopedKey, null)
            if (!json.isNullOrBlank()) return fromJson(json)

            // Migração automática do cache v2 legado apenas para a primeira conta que carregar
            val legacy = prefs.getString(KEY_JSON_LEGACY, null)
            if (!legacy.isNullOrBlank()) {
                val migrated = fromJson(legacy)
                if (migrated.channelId.isNullOrBlank() || migrated.channelId == accountId) {
                    prefs.edit()
                        .putString(scopedKey, legacy)
                        .remove(KEY_JSON_LEGACY)
                        .apply()
                    return migrated
                }
            }

            if (prefs.contains(KEY_LIKED) || prefs.contains(KEY_SUBS)) {
                val old = CachedAccount(
                    likedVideoIds = prefs.getStringSet(KEY_LIKED, emptySet())?.toSet().orEmpty(),
                    subscribedChannelIds = prefs.getStringSet(KEY_SUBS, emptySet())?.toSet().orEmpty(),
                    myCommentedVideoIds = prefs.getStringSet(KEY_COMMENTED, emptySet())?.toSet().orEmpty(),
                    lastSyncMillis = prefs.getLong(KEY_LAST_SYNC, 0L),
                    channelName = prefs.getString(KEY_CHANNEL_NAME, null)
                )
                save(context, accountId, old)
                prefs.edit()
                    .remove(KEY_LIKED)
                    .remove(KEY_SUBS)
                    .remove(KEY_COMMENTED)
                    .remove(KEY_LAST_SYNC)
                    .remove(KEY_CHANNEL_NAME)
                    .apply()
                return old
            }

            CachedAccount()
        } catch (_: Exception) {
            CachedAccount()
        }
    }

    fun save(context: Context, cached: CachedAccount) {
        save(context, Auth.activeAccountKey.value, cached)
    }

    fun save(context: Context, accountId: String?, cached: CachedAccount) {
        if (accountId.isNullOrBlank()) return
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(keyFor(accountId), toJson(cached))
                .apply()
        } catch (_: Exception) { }
    }

    fun saveSnapshot(context: Context, liked: Set<String>, subscribed: Set<String>, commented: Set<String>, lastSync: Long, channelName: String?) {
        val accId = Auth.activeAccountKey.value ?: return
        val old = load(context, accId)
        save(context, accId, old.copy(likedVideoIds = liked, subscribedChannelIds = subscribed, myCommentedVideoIds = commented, lastSyncMillis = lastSync, channelName = channelName))
    }

    fun saveActions(context: Context, liked: Map<String, Boolean>, subscriptions: Map<String, Boolean>, channelName: String?) {
        val accId = Auth.activeAccountKey.value ?: return
        val old = load(context, accId)
        save(context, accId, old.copy(
            likedVideoIds = liked.filterValues { it }.keys.toSet(),
            subscribedChannelIds = subscriptions.filterValues { it }.keys.toSet(),
            channelName = channelName
        ))
    }

    fun clearAccount(context: Context, accountId: String?) {
        if (accountId.isNullOrBlank()) return
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(keyFor(accountId))
                .apply()
        } catch (_: Exception) { }
    }

    fun clear(context: Context) {
        clearAccount(context, Auth.activeAccountKey.value)
    }

    private fun toJson(c: CachedAccount): String {
        val o = JSONObject()
        o.put("liked", JSONArray(c.likedVideoIds.toList()))
        o.put("likedMusic", JSONArray(c.likedMusicIds.toList()))
        o.put("subs", JSONArray(c.subscribedChannelIds.toList()))
        o.put("subsFull", JSONArray(c.subscribedChannels.map { JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatarUrl ?: "") }))
        o.put("commented", JSONArray(c.myCommentedVideoIds.toList()))
        o.put("comments", JSONArray(c.myComments.map { JSONObject().put("videoId", it.videoId).put("videoTitle", it.videoTitle).put("text", it.text).put("at", it.commentedAt) }))
        o.put("playlists", JSONArray(c.myPlaylists.map { JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("privacy", it.privacy).put("count", it.videoCount).put("videos", JSONArray(it.videoIds)).put("thumb", it.thumbnailUrl ?: "").put("owner", it.owner ?: "") }))
        o.put("published", JSONArray(c.myPublishedVideos.map { JSONObject().put("id", it.id).put("title", it.title).put("desc", it.description).put("privacy", it.privacy).put("views", it.viewCount).put("at", it.publishedAt).put("duration", it.duration).put("tags", JSONArray(it.tags)) }))
        o.put("tags", JSONArray(c.allTags.toList()))
        o.put("lastSync", c.lastSyncMillis)
        o.put("channelName", c.channelName ?: "")
        o.put("channelId", c.channelId ?: "")
        o.put("avatar", c.avatarUrl ?: "")
        o.put("banner", c.bannerUrl ?: "")
        return o.toString()
    }

    private fun fromJson(s: String): CachedAccount {
        val o = JSONObject(s)
        fun strArr(k: String): Set<String> { val a = o.optJSONArray(k) ?: return emptySet(); val out = mutableSetOf<String>(); for (i in 0 until a.length()) out.add(a.optString(i)); return out }
        val subsFull = mutableListOf<SubscribedChannel>()
        val a1 = o.optJSONArray("subsFull"); if (a1 != null) for (i in 0 until a1.length()) { val x = a1.getJSONObject(i); subsFull.add(SubscribedChannel(x.optString("id"), x.optString("name"), x.optString("avatar").ifBlank { null })) }
        val comments = mutableListOf<MyCommentInfo>()
        val a2 = o.optJSONArray("comments"); if (a2 != null) for (i in 0 until a2.length()) { val x = a2.getJSONObject(i); comments.add(MyCommentInfo(x.optString("videoId"), x.optString("videoTitle"), x.optString("text"), x.optString("at"))) }
        val playlists = mutableListOf<PlaylistInfo>()
        val a3 = o.optJSONArray("playlists"); if (a3 != null) for (i in 0 until a3.length()) { val x = a3.getJSONObject(i); val v = mutableListOf<String>(); val va = x.optJSONArray("videos"); if (va != null) for (j in 0 until va.length()) v.add(va.optString(j)); playlists.add(PlaylistInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optInt("count"), v, x.optString("thumb").ifBlank { null }, true, x.optString("owner").ifBlank { null })) }
        val pubs = mutableListOf<PublishedVideoInfo>()
        val a4 = o.optJSONArray("published"); if (a4 != null) for (i in 0 until a4.length()) { val x = a4.getJSONObject(i); val t = mutableListOf<String>(); val ta = x.optJSONArray("tags"); if (ta != null) for (j in 0 until ta.length()) t.add(ta.optString(j)); pubs.add(PublishedVideoInfo(x.optString("id"), x.optString("title"), x.optString("desc"), x.optString("privacy"), x.optLong("views"), x.optString("at"), x.optString("duration"), t)) }
        return CachedAccount(strArr("liked"), strArr("likedMusic"), strArr("subs"), subsFull, strArr("commented"), comments, playlists, pubs, strArr("tags"), o.optLong("lastSync"), o.optString("channelName").ifBlank { null }, o.optString("channelId").ifBlank { null }, o.optString("avatar").ifBlank { null }, o.optString("banner").ifBlank { null })
    }
}
"""


def replace_once(content: str, old: str, new: str, label: str, path: Path) -> str:
    count = content.count(old)
    if count != 1:
        raise RuntimeError(f"[{path}] Esperado 1 ocorrência de '{label}', encontrado {count}")
    return content.replace(old, new, 1)


def ensure_import(content: str, import_line: str, anchor: str, path: Path) -> str:
    if import_line in content:
        return content
    if anchor in content:
        return content.replace(anchor, f"{anchor}\n{import_line}", 1)
    raise RuntimeError(f"[{path}] Âncora de import não encontrada: {anchor}")


def write_new_files(root: Path) -> None:
    p1 = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountAvatarStorage.kt"
    p1.parent.mkdir(parents=True, exist_ok=True)
    p1.write_text(ACCOUNT_AVATAR_STORAGE_KT, encoding="utf-8")
    print(f"OK (novo): {p1}")

    p2 = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/LocalAccountSetupSheet.kt"
    p2.parent.mkdir(parents=True, exist_ok=True)
    p2.write_text(LOCAL_ACCOUNT_SETUP_SHEET_KT, encoding="utf-8")
    print(f"OK (novo): {p2}")

    p3 = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountCacheStore.kt"
    p3.write_text(ACCOUNT_CACHE_STORE_KT, encoding="utf-8")
    print(f"OK: {p3}")


def patch_auth(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/components/auth/Auth.kt"
    text = p.read_text(encoding="utf-8")

    text = ensure_import(
        text,
        "import com.vztechcore.vztune.data.auth.AccountAvatarStorage",
        "import com.vztechcore.vztune.data.auth.AccountCacheStore",
        p,
    )
    text = ensure_import(
        text,
        "import android.net.Uri",
        "import android.content.Context",
        p,
    )
    text = ensure_import(
        text,
        "import kotlinx.coroutines.flow.MutableStateFlow",
        "import kotlinx.coroutines.Dispatchers",
        p,
    )
    text = ensure_import(
        text,
        "import kotlinx.coroutines.flow.StateFlow",
        "import kotlinx.coroutines.flow.MutableStateFlow",
        p,
    )
    text = ensure_import(
        text,
        "import kotlinx.coroutines.flow.asStateFlow",
        "import kotlinx.coroutines.flow.StateFlow",
        p,
    )

    old_keys = """    private const val KEY_INCOGNITO = "incognito_mode" """.strip()
    new_keys = """    private const val KEY_INCOGNITO = "incognito_mode"
    private const val KEY_LOCAL_SETUP_DONE = "local_setup_done"
    const val LOCAL_ACCOUNT_ID = "local_default" """.strip()
    text = replace_once(text, old_keys, new_keys, "Auth keys", p)

    old_gen = """    @Volatile private var generation = 0
    internal val accountRevision get() = generation"""
    new_gen = """    enum class AccountType { YOUTUBE, LOCAL, INCOGNITO }

    @Volatile private var generation = 0
    internal val accountRevision get() = generation
    private val _sessionGeneration = MutableStateFlow(0L)
    val sessionGeneration: StateFlow<Long> = _sessionGeneration.asStateFlow()
    private val _activeAccountKey = MutableStateFlow<String?>(null)
    val activeAccountKey: StateFlow<String?> = _activeAccountKey.asStateFlow()
    var activeAccountType by mutableStateOf(AccountType.LOCAL)
        private set
    var hasCompletedLocalSetup by mutableStateOf(false)
        private set

    private fun bumpGeneration(newKey: String?) {
        generation++
        _sessionGeneration.value = generation.toLong()
        _activeAccountKey.value = newKey
    }

    fun isOwnChannel(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        if (activeAccountType != AccountType.YOUTUBE) return false
        return !channelId.isNullOrBlank() && id == channelId
    }"""
    text = replace_once(text, old_gen, new_gen, "Auth reactive state", p)

    old_saved_data = """    data class SavedAccount(
        val id: String,
        val channelName: String?,
        val channelId: String?,
        val handle: String?,
        val avatarUrl: String?,
        val bannerUrl: String?,
        val description: String?,
        val cookieHeader: String,
        val sapisid: String,
    )"""
    new_saved_data = """    data class SavedAccount(
        val id: String,
        val channelName: String?,
        val channelId: String?,
        val handle: String?,
        val avatarUrl: String?,
        val bannerUrl: String?,
        val description: String?,
        val cookieHeader: String,
        val sapisid: String,
        val type: AccountType = AccountType.YOUTUBE,
    )"""
    text = replace_once(text, old_saved_data, new_saved_data, "SavedAccount.type", p)

    old_init = """            savedAccounts = loadSavedAccounts(prefs)
            activeAccountId = prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)?.takeIf { it.isNotBlank() }
            isIncognito = prefs.getBoolean(KEY_INCOGNITO, false)
            if (isIncognito) {
                session = null
                channelName = null
                channelId = null
                channelHandle = null
                channelAvatarUrl = null
                channelBannerUrl = null
                channelDescription = null
                return
            }
            val saved = prefs.getString(KEY_COOKIE, null).orEmpty()
            if (saved.isBlank()) return
            val sapisid = sapisidFromHeader(saved) ?: return
            if (!isValidCookieHeader(saved)) return
            session = CookieSession(saved, sapisid)
            channelName = prefs.getString(KEY_CHANNEL, null) ?: "Conta conectada"
            channelId = prefs.getString(KEY_CHANNEL_ID, null)?.takeIf { it.isNotBlank() }
            channelHandle = prefs.getString(KEY_HANDLE, null)?.takeIf { it.isNotBlank() }
            channelAvatarUrl = prefs.getString(KEY_AVATAR, null)?.takeIf { it.isNotBlank() }
            channelBannerUrl = prefs.getString(KEY_BANNER, null)?.takeIf { it.isNotBlank() }
            channelDescription = prefs.getString(KEY_DESCRIPTION, null)?.takeIf { it.isNotBlank() }
            restoreCookiesToWebView(saved)"""

    new_init = """            savedAccounts = loadSavedAccounts(prefs)
            activeAccountId = prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)?.takeIf { it.isNotBlank() }
            isIncognito = prefs.getBoolean(KEY_INCOGNITO, false)
            hasCompletedLocalSetup = prefs.getBoolean(KEY_LOCAL_SETUP_DONE, false) || savedAccounts.isNotEmpty()
            if (isIncognito) {
                activeAccountType = AccountType.INCOGNITO
                session = null
                channelName = null
                channelId = null
                channelHandle = null
                channelAvatarUrl = null
                channelBannerUrl = null
                channelDescription = null
                _activeAccountKey.value = null
                return
            }
            val activeSaved = savedAccounts.firstOrNull { it.id == activeAccountId }
            if (activeSaved?.type == AccountType.LOCAL) {
                activeAccountType = AccountType.LOCAL
                session = null
                channelName = activeSaved.channelName ?: "Conta local"
                channelId = null
                channelHandle = null
                channelAvatarUrl = activeSaved.avatarUrl
                channelBannerUrl = activeSaved.bannerUrl
                channelDescription = activeSaved.description
                _activeAccountKey.value = activeSaved.id
                return
            }
            val saved = prefs.getString(KEY_COOKIE, null).orEmpty()
            if (saved.isBlank()) {
                val localFallback = savedAccounts.firstOrNull { it.type == AccountType.LOCAL }
                if (localFallback != null) {
                    activeAccountType = AccountType.LOCAL
                    activeAccountId = localFallback.id
                    channelName = localFallback.channelName ?: "Conta local"
                    channelAvatarUrl = localFallback.avatarUrl
                    channelBannerUrl = localFallback.bannerUrl
                    channelDescription = localFallback.description
                    _activeAccountKey.value = localFallback.id
                }
                return
            }
            val sapisid = sapisidFromHeader(saved) ?: return
            if (!isValidCookieHeader(saved)) return
            activeAccountType = AccountType.YOUTUBE
            session = CookieSession(saved, sapisid)
            channelName = prefs.getString(KEY_CHANNEL, null) ?: "Conta conectada"
            channelId = prefs.getString(KEY_CHANNEL_ID, null)?.takeIf { it.isNotBlank() }
            channelHandle = prefs.getString(KEY_HANDLE, null)?.takeIf { it.isNotBlank() }
            channelAvatarUrl = prefs.getString(KEY_AVATAR, null)?.takeIf { it.isNotBlank() }
            channelBannerUrl = prefs.getString(KEY_BANNER, null)?.takeIf { it.isNotBlank() }
            channelDescription = prefs.getString(KEY_DESCRIPTION, null)?.takeIf { it.isNotBlank() }
            val resolvedKey = channelId ?: activeAccountId ?: "acc_${sha1Hex(sapisid).take(12)}"
            activeAccountId = resolvedKey
            _activeAccountKey.value = resolvedKey
            restoreCookiesToWebView(saved)"""
    text = replace_once(text, old_init, new_init, "Auth.init body", p)

    old_save_cookies = """        generation++
        channelAvatarUrl = null
        channelBannerUrl = null
        channelId = null
        shortChannels.clear()
        liked.clear()
        subscriptions.clear()
        runCatching { AccountCacheStore.clear(context) }
        session = CookieSession(merged, sapisid)
        channelName = null
        AccountRepo.onSessionChanged()
        if (channelName.isNullOrBlank()) channelName = "Conta conectada"
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_COOKIE, merged)
                .putString(KEY_CHANNEL, channelName)
                .apply()
            restoreCookiesToWebView(merged)
        } catch (_: Exception) {
        }"""

    new_save_cookies = """        if (activeAccountKey.value != null && !isIncognito) {
            runCatching { AccountRepo.saveCurrentToCache() }
            if (session != null || activeAccountType == AccountType.LOCAL) {
                runCatching { upsertCurrentAccount(context) }
            }
        }
        val tempKey = "acc_${sha1Hex(sapisid).take(12)}"
        isIncognito = false
        activeAccountType = AccountType.YOUTUBE
        activeAccountId = tempKey
        hasCompletedLocalSetup = true
        channelAvatarUrl = null
        channelBannerUrl = null
        channelId = null
        channelHandle = null
        channelDescription = null
        shortChannels.clear()
        liked.clear()
        subscriptions.clear()
        session = CookieSession(merged, sapisid)
        channelName = "Conta conectada"
        bumpGeneration(tempKey)
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_COOKIE, merged)
                .putString(KEY_CHANNEL, channelName)
                .putString(KEY_ACTIVE_ACCOUNT_ID, tempKey)
                .putBoolean(KEY_INCOGNITO, false)
                .putBoolean(KEY_LOCAL_SETUP_DONE, true)
                .apply()
            restoreCookiesToWebView(merged)
        } catch (_: Exception) {
        }
        AccountRepo.onSessionChanged()"""
    text = replace_once(text, old_save_cookies, new_save_cookies, "Auth.saveCookies", p)

    old_load_saved = """                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                val cookie = o.optString("cookie").takeIf { it.isNotBlank() } ?: continue
                val sap = o.optString("sapisid").takeIf { it.isNotBlank() } ?: continue
                list.add(
                    SavedAccount(
                        id = id,
                        channelName = o.optString("name").takeIf { it.isNotBlank() },
                        channelId = o.optString("channelId").takeIf { it.isNotBlank() },
                        handle = o.optString("handle").takeIf { it.isNotBlank() },
                        avatarUrl = o.optString("avatar").takeIf { it.isNotBlank() },
                        bannerUrl = o.optString("banner").takeIf { it.isNotBlank() },
                        description = o.optString("description").takeIf { it.isNotBlank() },
                        cookieHeader = cookie,
                        sapisid = sap,
                    ),
                )"""

    new_load_saved = """                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                val typeName = o.optString("type").ifBlank { AccountType.YOUTUBE.name }
                val type = runCatching { AccountType.valueOf(typeName) }.getOrDefault(AccountType.YOUTUBE)
                val cookie = o.optString("cookie")
                val sap = o.optString("sapisid")
                if (type == AccountType.YOUTUBE && (cookie.isBlank() || sap.isBlank())) continue
                list.add(
                    SavedAccount(
                        id = id,
                        channelName = o.optString("name").takeIf { it.isNotBlank() },
                        channelId = o.optString("channelId").takeIf { it.isNotBlank() },
                        handle = o.optString("handle").takeIf { it.isNotBlank() },
                        avatarUrl = o.optString("avatar").takeIf { it.isNotBlank() },
                        bannerUrl = o.optString("banner").takeIf { it.isNotBlank() },
                        description = o.optString("description").takeIf { it.isNotBlank() },
                        cookieHeader = cookie,
                        sapisid = sap,
                        type = type,
                    ),
                )"""
    text = replace_once(text, old_load_saved, new_load_saved, "loadSavedAccounts", p)

    old_persist_item = """                    put("cookie", a.cookieHeader)
                    put("sapisid", a.sapisid)
                },"""
    new_persist_item = """                    put("cookie", a.cookieHeader)
                    put("sapisid", a.sapisid)
                    put("type", a.type.name)
                },"""
    text = replace_once(text, old_persist_item, new_persist_item, "persistSavedAccounts type", p)

    old_switch_and_incognito = """    private fun upsertCurrentAccount(context: Context) {
        val sess = session ?: return
        val accountKey = channelId?.takeIf { it.isNotBlank() }
            ?: activeAccountId?.takeIf { it.isNotBlank() }
            ?: "acc_${sha1Hex(sess.sapisid).take(12)}"
        activeAccountId = accountKey
        val entry = SavedAccount(
            id = accountKey,
            channelName = channelName,
            channelId = channelId,
            handle = channelHandle,
            avatarUrl = channelAvatarUrl,
            bannerUrl = channelBannerUrl,
            description = channelDescription,
            cookieHeader = sess.cookieHeader,
            sapisid = sess.sapisid,
        )
        val current = savedAccounts.toMutableList()
        val idxExisting = current.indexOfFirst { it.id == accountKey || (!channelId.isNullOrBlank() && it.channelId == channelId) }
        if (idxExisting >= 0) {
            current[idxExisting] = entry
        } else {
            current.add(entry)
        }
        savedAccounts = current
        persistSavedAccounts(context, current)
    }

    fun switchAccount(context: Context, accountId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (savedAccounts.isEmpty()) savedAccounts = loadSavedAccounts(prefs)
        val target = savedAccounts.firstOrNull { it.id == accountId } ?: return
        generation++
        isIncognito = false
        activeAccountId = target.id
        session = CookieSession(target.cookieHeader, target.sapisid)
        channelName = target.channelName
        channelId = target.channelId
        channelHandle = target.handle
        channelAvatarUrl = target.avatarUrl
        channelBannerUrl = target.bannerUrl
        channelDescription = target.description
        prefs.edit()
            .putString(KEY_COOKIE, target.cookieHeader)
            .putString(KEY_CHANNEL, target.channelName)
            .putString(KEY_CHANNEL_ID, target.channelId)
            .putString(KEY_HANDLE, target.handle)
            .putString(KEY_AVATAR, target.avatarUrl)
            .putString(KEY_BANNER, target.bannerUrl)
            .putString(KEY_DESCRIPTION, target.description)
            .putString(KEY_ACTIVE_ACCOUNT_ID, target.id)
            .putBoolean(KEY_INCOGNITO, false)
            .apply()
        AccountRepo.onSessionChanged()
    }

    fun enableIncognito(context: Context) {
        if (session != null) upsertCurrentAccount(context)
        generation++
        isIncognito = true
        session = null
        channelName = null
        channelId = null
        channelHandle = null
        channelAvatarUrl = null
        channelBannerUrl = null
        channelDescription = null
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_INCOGNITO, true)
            .apply()
        AccountRepo.onSessionChanged()
    }

    fun disableIncognito(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (savedAccounts.isEmpty()) savedAccounts = loadSavedAccounts(prefs)
        val targetId = activeAccountId
            ?: prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)
            ?: savedAccounts.firstOrNull()?.id
        if (targetId != null) {
            switchAccount(context, targetId)
        } else {
            isIncognito = false
            prefs.edit().putBoolean(KEY_INCOGNITO, false).apply()
        }
    }"""

    new_switch_and_incognito = """    fun markLocalSetupSkipped(context: Context) {
        hasCompletedLocalSetup = true
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_LOCAL_SETUP_DONE, true)
            .apply()
    }

    fun createOrUpdateLocalAccount(context: Context, name: String, avatarUri: Uri? = null) {
        val cleanName = name.trim().ifBlank { "Conta local" }
        val existing = savedAccounts.firstOrNull { it.id == LOCAL_ACCOUNT_ID && it.type == AccountType.LOCAL }
        val copiedAvatar = avatarUri?.let { AccountAvatarStorage.copyAvatarToInternal(context, LOCAL_ACCOUNT_ID, it) }
            ?: existing?.avatarUrl
        val entry = SavedAccount(
            id = LOCAL_ACCOUNT_ID,
            channelName = cleanName,
            channelId = null,
            handle = null,
            avatarUrl = copiedAvatar,
            bannerUrl = existing?.bannerUrl,
            description = existing?.description,
            cookieHeader = "",
            sapisid = "",
            type = AccountType.LOCAL,
        )
        val current = savedAccounts.toMutableList()
        val idx = current.indexOfFirst { it.id == LOCAL_ACCOUNT_ID }
        if (idx >= 0) current[idx] = entry else current.add(0, entry)
        savedAccounts = current
        hasCompletedLocalSetup = true
        persistSavedAccounts(context, current)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_LOCAL_SETUP_DONE, true)
            .apply()
        switchAccount(context, LOCAL_ACCOUNT_ID)
    }

    private fun upsertCurrentAccount(context: Context) {
        if (isIncognito) return
        if (activeAccountType == AccountType.LOCAL) {
            val key = activeAccountId ?: LOCAL_ACCOUNT_ID
            val entry = SavedAccount(
                id = key,
                channelName = channelName ?: "Conta local",
                channelId = null,
                handle = null,
                avatarUrl = channelAvatarUrl,
                bannerUrl = channelBannerUrl,
                description = channelDescription,
                cookieHeader = "",
                sapisid = "",
                type = AccountType.LOCAL,
            )
            val current = savedAccounts.toMutableList()
            val idx = current.indexOfFirst { it.id == key }
            if (idx >= 0) current[idx] = entry else current.add(0, entry)
            savedAccounts = current
            persistSavedAccounts(context, current)
            return
        }
        val sess = session ?: return
        val accountKey = channelId?.takeIf { it.isNotBlank() }
            ?: activeAccountId?.takeIf { it.isNotBlank() }
            ?: "acc_${sha1Hex(sess.sapisid).take(12)}"
        activeAccountId = accountKey
        _activeAccountKey.value = accountKey
        val entry = SavedAccount(
            id = accountKey,
            channelName = channelName,
            channelId = channelId,
            handle = channelHandle,
            avatarUrl = channelAvatarUrl,
            bannerUrl = channelBannerUrl,
            description = channelDescription,
            cookieHeader = sess.cookieHeader,
            sapisid = sess.sapisid,
            type = AccountType.YOUTUBE,
        )
        val current = savedAccounts.toMutableList()
        val idxExisting = current.indexOfFirst { it.id == accountKey || (!channelId.isNullOrBlank() && it.channelId == channelId) }
        if (idxExisting >= 0) {
            current[idxExisting] = entry
        } else {
            current.add(entry)
        }
        savedAccounts = current
        persistSavedAccounts(context, current)
    }

    fun switchAccount(context: Context, accountId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (savedAccounts.isEmpty()) savedAccounts = loadSavedAccounts(prefs)
        val target = savedAccounts.firstOrNull { it.id == accountId } ?: return
        if (!isIncognito && activeAccountKey.value != null) {
            runCatching { AccountRepo.saveCurrentToCache() }
            runCatching { upsertCurrentAccount(context) }
        }
        shortChannels.clear()
        liked.clear()
        subscriptions.clear()
        isIncognito = false
        activeAccountId = target.id
        activeAccountType = target.type
        if (target.type == AccountType.LOCAL) {
            session = null
            channelName = target.channelName ?: "Conta local"
            channelId = null
            channelHandle = null
            channelAvatarUrl = target.avatarUrl
            channelBannerUrl = target.bannerUrl
            channelDescription = target.description
            prefs.edit()
                .putString(KEY_ACTIVE_ACCOUNT_ID, target.id)
                .putBoolean(KEY_INCOGNITO, false)
                .apply()
        } else {
            session = CookieSession(target.cookieHeader, target.sapisid)
            channelName = target.channelName
            channelId = target.channelId
            channelHandle = target.handle
            channelAvatarUrl = target.avatarUrl
            channelBannerUrl = target.bannerUrl
            channelDescription = target.description
            prefs.edit()
                .putString(KEY_COOKIE, target.cookieHeader)
                .putString(KEY_CHANNEL, target.channelName)
                .putString(KEY_CHANNEL_ID, target.channelId)
                .putString(KEY_HANDLE, target.handle)
                .putString(KEY_AVATAR, target.avatarUrl)
                .putString(KEY_BANNER, target.bannerUrl)
                .putString(KEY_DESCRIPTION, target.description)
                .putString(KEY_ACTIVE_ACCOUNT_ID, target.id)
                .putBoolean(KEY_INCOGNITO, false)
                .apply()
            restoreCookiesToWebView(target.cookieHeader)
        }
        bumpGeneration(target.id)
        AccountRepo.onSessionChanged()
    }

    fun enableIncognito(context: Context) {
        if (!isIncognito && activeAccountKey.value != null) {
            runCatching { AccountRepo.saveCurrentToCache() }
            runCatching { upsertCurrentAccount(context) }
        }
        shortChannels.clear()
        liked.clear()
        subscriptions.clear()
        isIncognito = true
        activeAccountType = AccountType.INCOGNITO
        session = null
        channelName = null
        channelId = null
        channelHandle = null
        channelAvatarUrl = null
        channelBannerUrl = null
        channelDescription = null
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_INCOGNITO, true)
            .apply()
        bumpGeneration(null)
        AccountRepo.onSessionChanged()
    }

    fun disableIncognito(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (savedAccounts.isEmpty()) savedAccounts = loadSavedAccounts(prefs)
        val targetId = activeAccountId
            ?: prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)
            ?: savedAccounts.firstOrNull()?.id
        if (targetId != null) {
            switchAccount(context, targetId)
        } else {
            isIncognito = false
            activeAccountType = AccountType.LOCAL
            prefs.edit().putBoolean(KEY_INCOGNITO, false).apply()
            bumpGeneration(null)
        }
    }"""

    text = replace_once(text, old_switch_and_incognito, new_switch_and_incognito, "switchAccount & incognito", p)

    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_account_repo(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/AccountRepo.kt"
    text = p.read_text(encoding="utf-8")

    old_tail = """    fun onSessionChanged() {
        impl?.resetAccountState()
        if (Auth.isLoggedIn) scope.launch { runCatching { impl?.sync(force = true) } }
    }"""
    new_tail = """    fun saveCurrentToCache() {
        impl?.persistCurrentSnapshot()
    }
    fun onSessionChanged() {
        impl?.reloadForActiveAccount()
        if (Auth.isLoggedIn) scope.launch { runCatching { impl?.sync(force = true) } }
    }"""
    text = replace_once(text, old_tail, new_tail, "AccountRepo.onSessionChanged", p)
    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_cookie_repo(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/data/auth/CookieAccountRepository.kt"
    text = p.read_text(encoding="utf-8")

    old_reset = """    fun resetAccountState() {
        stateFlow.value = AccountState(isLoggedIn = Auth.isLoggedIn, syncSettings = stateFlow.value.syncSettings)
    }"""
    new_reset = """    fun resetAccountState() {
        stateFlow.value = AccountState(isLoggedIn = Auth.isLoggedIn, syncSettings = stateFlow.value.syncSettings)
    }

    fun persistCurrentSnapshot() {
        if (Auth.isIncognito || Auth.activeAccountKey.value.isNullOrBlank()) return
        persistCurrent()
    }

    fun reloadForActiveAccount() {
        val accKey = Auth.activeAccountKey.value
        val settings = SyncSettingsStore.load(appContext)
        if (Auth.isIncognito || accKey.isNullOrBlank()) {
            stateFlow.value = AccountState(isLoggedIn = false, syncSettings = settings)
            pushToVzAuth(emptySet(), emptySet())
            return
        }
        val cached = AccountCacheStore.load(appContext, accKey)
        stateFlow.value = AccountState(
            isLoggedIn = Auth.isLoggedIn,
            channelName = Auth.channelName ?: cached.channelName,
            channelId = Auth.channelId ?: cached.channelId,
            avatarUrl = Auth.channelAvatarUrl ?: cached.avatarUrl,
            bannerUrl = Auth.channelBannerUrl ?: cached.bannerUrl,
            likedVideoIds = cached.likedVideoIds,
            likedMusicIds = cached.likedMusicIds,
            subscribedChannelIds = cached.subscribedChannelIds,
            subscribedChannels = cached.subscribedChannels,
            myCommentedVideoIds = cached.myCommentedVideoIds,
            myComments = cached.myComments,
            myPlaylists = cached.myPlaylists,
            myPublishedVideos = cached.myPublishedVideos,
            allTags = cached.allTags,
            lastSyncMillis = cached.lastSyncMillis,
            syncSettings = settings,
            connection = if (Auth.isLoggedIn) ConnectionState.ONLINE else ConnectionState.OFFLINE,
        )
        pushToVzAuth(cached.likedVideoIds, cached.subscribedChannelIds)
    }"""
    text = replace_once(text, old_reset, new_reset, "reloadForActiveAccount", p)

    old_persist = """    private fun persistCurrent() {
        val s = stateFlow.value
        AccountCacheStore.save(appContext, CachedAccount(s.likedVideoIds, s.likedMusicIds, s.subscribedChannelIds, s.subscribedChannels, s.myCommentedVideoIds, s.myComments, s.myPlaylists, s.myPublishedVideos, s.allTags, s.lastSyncMillis, s.channelName, s.channelId, s.avatarUrl, s.bannerUrl))
    }"""
    new_persist = """    private fun persistCurrent() {
        val accKey = Auth.activeAccountKey.value ?: return
        if (Auth.isIncognito) return
        val s = stateFlow.value
        AccountCacheStore.save(appContext, accKey, CachedAccount(s.likedVideoIds, s.likedMusicIds, s.subscribedChannelIds, s.subscribedChannels, s.myCommentedVideoIds, s.myComments, s.myPlaylists, s.myPublishedVideos, s.allTags, s.lastSyncMillis, s.channelName, s.channelId, s.avatarUrl, s.bannerUrl))
    }"""
    text = replace_once(text, old_persist, new_persist, "persistCurrent scoped", p)

    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def patch_app_nav_host(root: Path) -> None:
    p = root / "app/src/main/kotlin/com/vztechcore/vztune/ui/navigation/AppNavHost.kt"
    text = p.read_text(encoding="utf-8")

    text = ensure_import(
        text,
        "import com.vztechcore.vztune.ui.components.auth.Auth",
        "import com.vztechcore.vztune.ui.components.AppCredits",
        p,
    )
    text = ensure_import(
        text,
        "import com.vztechcore.vztune.ui.components.auth.LocalAccountSetupSheet",
        "import com.vztechcore.vztune.ui.components.auth.Auth",
        p,
    )

    old_actions = """    com.vztechcore.vztune.ui.components.auth.YouTubeActions()
    val navController = rememberNavController()"""
    new_actions = """    com.vztechcore.vztune.ui.components.auth.YouTubeActions()
    val navController = rememberNavController()
    var showLocalSetup by remember {
        mutableStateOf(
            !Auth.hasCompletedLocalSetup &&
                !Auth.isLoggedIn &&
                !Auth.isIncognito &&
                Auth.savedAccounts.isEmpty(),
        )
    }
    if (showLocalSetup) {
        LocalAccountSetupSheet(
            onCreate = { name, uri ->
                Auth.createOrUpdateLocalAccount(
                    context = navController.context,
                    name = name,
                    avatarUri = uri,
                )
                showLocalSetup = false
            },
            onSkip = {
                Auth.markLocalSetupSkipped(navController.context)
                showLocalSetup = false
            },
            onGoYouTubeLogin = {
                Auth.markLocalSetupSkipped(navController.context)
                showLocalSetup = false
                navController.navigate(Routes.Login) { launchSingleTop = true }
            },
        )
    }"""
    text = replace_once(text, old_actions, new_actions, "LocalAccountSetupSheet in AppNavHost", p)

    old_own = """                    if (com.vztechcore.vztune.ui.components.auth.Auth.isLoggedIn &&
                        !com.vztechcore.vztune.ui.components.auth.Auth.channelId.isNullOrBlank() &&
                        visit.id == com.vztechcore.vztune.ui.components.auth.Auth.channelId
                    ) {"""
    new_own = """                    if (Auth.isOwnChannel(visit.id)) {"""
    text = replace_once(text, old_own, new_own, "Auth.isOwnChannel in AppNavHost", p)

    p.write_text(text, encoding="utf-8")
    print(f"OK: {p}")


def main() -> None:
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(".").resolve()
    write_new_files(root)
    patch_auth(root)
    patch_account_repo(root)
    patch_cookie_repo(root)
    patch_app_nav_host(root)
    print("\nFase 1 aplicada com sucesso!")


if __name__ == "__main__":
    main()