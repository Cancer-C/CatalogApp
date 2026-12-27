package com.example.avcatalog.data

import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class OnlineStatsPayload(
    val updatedAt: String = "",
    val actressTotal: Int = 0,
    val amateurTotal: Int = 0,
    val codeTotal: Int = 0,
    val actressTagCounts: Map<String, Int> = emptyMap(),
    val codeTagCounts: Map<String, Int> = emptyMap(),
    val actresses: List<ActressEntity> = emptyList(),
    val codes: List<VideoCodeEntity> = emptyList()
)

object OnlineStatsClient {
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun fetchStats(statsUrl: String): OnlineStatsPayload = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(statsUrl.trim())
            .header("User-Agent", "AvCatalogApp/1.0")
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            gson.fromJson(body, OnlineStatsPayload::class.java)
        }
    }
}
