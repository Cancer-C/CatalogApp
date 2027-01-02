package com.example.avcatalog.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object UserCollectionStore {
    private const val PREFS = "user_collections_v1"
    private const val KEY_FOLLOWED_ACTRESSES = "followed_actresses_json"
    private const val KEY_FAVORITE_VIDEOS = "favorite_videos_json"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // --- Followed Actresses (我的關注) ---

    fun getFollowedActresses(context: Context): List<ActressEntity> {
        val raw = prefs(context).getString(KEY_FOLLOWED_ACTRESSES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isBlank()) continue
                    add(
                        ActressEntity(
                            name = name,
                            tags = o.optString("tags"),
                            notes = o.optString("notes"),
                            avatarUrl = o.optString("avatarUrl"),
                            sourceSite = o.optString("sourceSite")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isFollowingActress(context: Context, name: String): Boolean {
        val clean = JavBusFetcher.cleanActressName(name).trim()
        if (clean.isBlank()) return false
        return getFollowedActresses(context).any {
            JavBusFetcher.cleanActressName(it.name).equals(clean, ignoreCase = true)
        }
    }

    fun toggleFollowActress(context: Context, actress: ActressEntity): Boolean {
        val clean = JavBusFetcher.cleanActressName(actress.name).trim()
        if (clean.isBlank()) return false
        val current = getFollowedActresses(context).toMutableList()
        val existingIdx = current.indexOfFirst {
            JavBusFetcher.cleanActressName(it.name).equals(clean, ignoreCase = true)
        }
        val nowFollowing = if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            false
        } else {
            current.add(0, actress.copy(name = clean))
            true
        }
        saveFollowedActresses(context, current)
        return nowFollowing
    }

    private fun saveFollowedActresses(context: Context, list: List<ActressEntity>) {
        val arr = JSONArray()
        list.take(300).forEach { a ->
            arr.put(
                JSONObject()
                    .put("name", a.name)
                    .put("tags", a.tags)
                    .put("notes", a.notes)
                    .put("avatarUrl", a.avatarUrl)
                    .put("sourceSite", a.sourceSite)
            )
        }
        prefs(context).edit().putString(KEY_FOLLOWED_ACTRESSES, arr.toString()).apply()
    }

    // --- Favorite Videos (我的收藏) ---

    fun getFavoriteVideos(context: Context): List<VideoCodeEntity> {
        val raw = prefs(context).getString(KEY_FAVORITE_VIDEOS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val code = o.optString("code").trim()
                    if (code.isBlank()) continue
                    add(
                        VideoCodeEntity(
                            code = code,
                            actressName = o.optString("actressName"),
                            title = o.optString("title"),
                            category = o.optString("category"),
                            coverUrl = o.optString("coverUrl"),
                            detailUrl = o.optString("detailUrl"),
                            sourceSite = o.optString("sourceSite")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isFavoriteVideo(context: Context, code: String): Boolean {
        val key = code.trim().uppercase()
        if (key.isBlank()) return false
        return getFavoriteVideos(context).any { it.code.trim().uppercase() == key }
    }

    fun toggleFavoriteVideo(context: Context, video: VideoCodeEntity): Boolean {
        val key = video.code.trim().uppercase()
        if (key.isBlank()) return false
        val current = getFavoriteVideos(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.code.trim().uppercase() == key }
        val nowFav = if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            false
        } else {
            current.add(0, video)
            true
        }
        saveFavoriteVideos(context, current)
        return nowFav
    }

    private fun saveFavoriteVideos(context: Context, list: List<VideoCodeEntity>) {
        val arr = JSONArray()
        list.take(400).forEach { v ->
            arr.put(
                JSONObject()
                    .put("code", v.code)
                    .put("actressName", v.actressName)
                    .put("title", v.title)
                    .put("category", v.category)
                    .put("coverUrl", v.coverUrl)
                    .put("detailUrl", v.detailUrl)
                    .put("sourceSite", v.sourceSite)
            )
        }
        prefs(context).edit().putString(KEY_FAVORITE_VIDEOS, arr.toString()).apply()
    }
}
