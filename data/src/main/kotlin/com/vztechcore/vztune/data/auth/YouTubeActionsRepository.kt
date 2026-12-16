// Copyright (C) 2026 VzTechCore - Vtzin x
// Authenticated actions: like, subscribe, comment, playlists.
// Every call uses the ACTIVE cookie account. No account -> throw
// with a Portuguese message, the UI turns it into "Entre para continuar".
package com.vztechcore.vztune.data.auth

import com.vztechcore.vztune.data.prefs.models.FollowedArtist
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class AuthenticatedPlaylist(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val videoCount: Int? = null,
    val sourceName: String = "YOUTUBE",
)

data class AuthenticatedLibraryData(
    val subscriptions: List<FollowedArtist> = emptyList(),
    val youtubePlaylists: List<AuthenticatedPlaylist> = emptyList(),
)

enum class VideoRating { LIKE, DISLIKE, NONE }

class NotLoggedInException : Exception("Entre na sua conta do YouTube para continuar.")

@Singleton
class YouTubeActionsRepository @Inject constructor(
    private val auth: YouTubeAuthRepository,
    private val innerTube: AuthenticatedInnerTube,
) {
    private fun activeOrThrow(): YouTubeAccount =
        auth.currentActive() ?: throw NotLoggedInException()

    // ---- Like / dislike ----

    suspend fun setVideoRating(videoId: String, rating: VideoRating) {
        val account = activeOrThrow()
        val endpoint = when (rating) {
            VideoRating.LIKE -> "like/like"
            VideoRating.DISLIKE -> "like/dislike"
            VideoRating.NONE -> "like/removelike"
        }
        innerTube.post(endpoint, account) { body ->
            body.put("target", JSONObject().put("videoId", videoId))
        }
    }

    suspend fun toggleLike(videoId: String, currentlyLiked: Boolean) {
        setVideoRating(videoId, if (currentlyLiked) VideoRating.NONE else VideoRating.LIKE)
    }

    // ---- Subscribe ----

    suspend fun setSubscribed(channelId: String, subscribed: Boolean) {
        val account = activeOrThrow()
        val endpoint = if (subscribed) "subscription/subscribe" else "subscription/unsubscribe"
        innerTube.post(endpoint, account) { body ->
            body.put("channelIds", JSONArray().put(channelId))
        }
    }

    suspend fun toggleSubscribe(channelId: String, currentlySubscribed: Boolean) {
        setSubscribed(channelId, !currentlySubscribed)
    }

    // ---- Comments ----

    suspend fun likeComment(commentId: String, like: Boolean) {
        val account = activeOrThrow()
        innerTube.post("comment/perform_comment_action", account) { body ->
            body.put("target", JSONObject().put("commentId", commentId))
            body.put("action", if (like) "LIKE" else "UNDO_LIKE")
        }
    }

    suspend fun postComment(videoId: String, text: String) {
        val account = activeOrThrow()
        val clean = text.trim()
        require(clean.isNotEmpty()) { "Escreva o comentario antes de enviar." }
        innerTube.post("comment/create_comment", account) { body ->
            val params = JSONObject()
                .put("videoId", videoId)
                .put("commentText", clean)
            body.put("createCommentParams", params)
        }
    }

    suspend fun replyToComment(videoId: String, parentCommentId: String, text: String) {
        val account = activeOrThrow()
        val clean = text.trim()
        require(clean.isNotEmpty()) { "Escreva a resposta antes de enviar." }
        innerTube.post("comment/create_comment_reply", account) { body ->
            val params = JSONObject()
                .put("videoId", videoId)
                .put("commentText", clean)
                .put("parentCommentId", parentCommentId)
            body.put("createCommentReplyParams", params)
        }
    }

    // ---- Playlists ----

    suspend fun createPlaylist(title: String, description: String = "", privatePlaylist: Boolean = false): String {
        val account = activeOrThrow()
        val clean = title.trim()
        require(clean.isNotEmpty()) { "De um nome para a playlist." }
        val json = innerTube.post("playlist/create", account) { body ->
            body.put("title", clean)
            body.put("description", description)
            body.put("privacyStatus", if (privatePlaylist) "PRIVATE" else "PUBLIC")
        }
        val id = findFirstString(json, "playlistId")
            ?: throw InnerTubeAuthException(0, "YouTube criou a playlist, mas nao devolveu o ID.")
        return id
    }

    suspend fun addVideosToPlaylist(playlistId: String, videoIds: List<String>) {
        val account = activeOrThrow()
        require(videoIds.isNotEmpty()) { "Nenhum video para adicionar." }
        innerTube.post("browse/edit_playlist", account) { body ->
            body.put("playlistId", playlistId)
            val actions = JSONArray()
            for (videoId in videoIds) {
                actions.put(
                    JSONObject()
                        .put("action", "ACTION_ADD_VIDEO")
                        .put("addedVideoId", videoId),
                )
            }
            body.put("actions", actions)
        }
    }

    // ---- Library sync (subscriptions + own playlists) ----

    suspend fun fetchLibraryData(): AuthenticatedLibraryData {
        val account = activeOrThrow()
        val subscriptions = runCatching { fetchSubscriptions(account) }.getOrDefault(emptyList())
        val playlists = runCatching { fetchMyPlaylists(account) }.getOrDefault(emptyList())
        return AuthenticatedLibraryData(subscriptions, playlists)
    }

    suspend fun fetchSubscriptions(account: YouTubeAccount = activeOrThrow()): List<FollowedArtist> {
        val json = innerTube.post("browse", account) { it.put("browseId", "FEsubscriptions") }
        val out = mutableListOf<FollowedArtist>()
        collect(json) { obj ->
            val renderer = obj.optJSONObject("subscriptionRenderer") ?: return@collect
            val channelId = renderer.optString("channelId")
            if (channelId.isBlank()) return@collect
            val name = textOf(renderer.optJSONObject("title"))
            val avatar = thumbnailOf(renderer.optJSONObject("thumbnail"))
            val handle = textOf(renderer.optJSONObject("shortBylineText")).takeIf { it.startsWith("@") }
            out.add(
                FollowedArtist(
                    id = channelId,
                    name = name.ifBlank { "Canal" },
                    thumbnailUrl = avatar,
                    isYouTubeChannel = true,
                    handle = handle,
                    subscriberLabel = textOf(renderer.optJSONObject("subscriberCountText")).takeIf { it.isNotBlank() },
                ),
            )
        }
        return out.distinctBy { it.id }
    }

    suspend fun fetchMyPlaylists(account: YouTubeAccount = activeOrThrow()): List<AuthenticatedPlaylist> {
        val json = innerTube.post("browse", account) { it.put("browseId", "FEplaylist_aggregation") }
        val out = mutableListOf<AuthenticatedPlaylist>()
        collect(json) { obj ->
            val renderer = obj.optJSONObject("playlistRenderer") ?: return@collect
            val id = renderer.optString("playlistId")
            if (id.isBlank()) return@collect
            out.add(
                AuthenticatedPlaylist(
                    id = id,
                    title = textOf(renderer.optJSONObject("title")).ifBlank { "Playlist" },
                    subtitle = textOf(renderer.optJSONObject("shortBylineText")).takeIf { it.isNotBlank() },
                    thumbnailUrl = thumbnailOf(renderer.optJSONObject("thumbnail")),
                    videoCount = renderer.optString("videoCount").toIntOrNull(),
                ),
            )
        }
        return out.distinctBy { it.id }
    }

    // ---- Small JSON walkers (same style as YouTubeAuthRepository) ----

    private fun textOf(obj: JSONObject?): String {
        if (obj == null) return ""
        if (obj.has("simpleText")) return obj.optString("simpleText", "")
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) sb.append(runs.optJSONObject(i)?.optString("text", ""))
        return sb.toString()
    }

    private fun thumbnailOf(obj: JSONObject?): String? {
        if (obj == null) return null
        val thumbs = obj.optJSONArray("thumbnails") ?: return null
        if (thumbs.length() == 0) return null
        return thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
    }

    private fun collect(root: Any, visit: (JSONObject) -> Unit) {
        when (root) {
            is JSONObject -> {
                visit(root)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val v = root.opt(keys.next()) ?: continue
                    collect(v, visit)
                }
            }
            is JSONArray -> {
                for (i in 0 until root.length()) {
                    val v = root.opt(i) ?: continue
                    collect(v, visit)
                }
            }
        }
    }

    private fun findFirstString(root: Any, key: String): String? {
        when (root) {
            is JSONObject -> {
                if (root.has(key)) return root.optString(key).takeIf { it.isNotBlank() }
                val keys = root.keys()
                while (keys.hasNext()) {
                    val v = root.opt(keys.next()) ?: continue
                    findFirstString(v, key)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until root.length()) {
                    val v = root.opt(i) ?: continue
                    findFirstString(v, key)?.let { return it }
                }
            }
        }
        return null
    }
}
