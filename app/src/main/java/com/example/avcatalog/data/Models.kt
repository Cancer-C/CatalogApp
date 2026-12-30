package com.example.avcatalog.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "actresses")
data class ActressEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isAmateur: Boolean = false,
    val tags: String = "",
    val sourceSite: String = "",
    val notes: String = ""
)

@Entity(tableName = "video_codes")
data class VideoCodeEntity(
    @PrimaryKey val code: String,
    val actressName: String,
    val category: String = "",
    val title: String = "",
    val sourceSite: String = ""
)

data class BackupPayload(
    val actresses: List<ActressEntity> = emptyList(),
    val codes: List<VideoCodeEntity> = emptyList()
)
data class SearchTemplateConfig(
    val endpointTemplate: String = "",
    val headersJson: String = "",
    val titleKey: String = "title",
    val urlKey: String = "url",
    val avatarKey: String = "avatar"
)

data class ActressCandidate(
    val name: String,
    val profileUrl: String,
    val avatarUrl: String = ""
)
