package com.cinetra.shared.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class LiveSportsChannel(
    val id: String = "",
    val name: String = "",
    val logoUrl: String = "",
    val groupTitle: String = "General",
    val streamUrl: String = ""
)

@Keep
@IgnoreExtraProperties
data class LiveSportsConfig(
    val updatedAt: Timestamp? = null,
    val channelCount: Int = 0,
    val sourceType: String = "file",
    val chunksCount: Int = 0
)

@Keep
@IgnoreExtraProperties
data class LiveSportsChunk(
    val chunkIndex: Int = 0,
    val channels: List<LiveSportsChannel> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class SportsMatchFixture(
    val id: String = "",
    val title: String = "",
    val teamA: String = "",
    val teamB: String = "",
    val competition: String = "",
    val sport: String = "",
    val startTimeEpochMs: Long = 0L,
    val endTimeEpochMs: Long = 0L,
    val status: String = "",
    val channelHint: String = "",
    val published: Boolean = true,
)

