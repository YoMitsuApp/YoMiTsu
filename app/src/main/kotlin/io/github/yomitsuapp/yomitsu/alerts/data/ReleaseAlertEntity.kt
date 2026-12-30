package io.github.yomitsuapp.yomitsu.alerts.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Universal per-series release alert subscription across all 6 YoMiTsu panels
 * (`COMIC`, `NOVEL`, `ONE_NOVEL`, `ANIME`, `DONGHUA`, `DRAMA`). Works independently
 * of whether the series is favorited or inside `tracks`.
 */
@Entity(tableName = "release_alerts")
data class ReleaseAlertEntity(
	@PrimaryKey
	@ColumnInfo(name = "manga_id")
	val mangaId: Long,
	@ColumnInfo(name = "source_name")
	val sourceName: String,
	@ColumnInfo(name = "media_domain")
	val mediaDomain: String,
	@ColumnInfo(name = "title")
	val title: String,
	@ColumnInfo(name = "url")
	val url: String,
	@ColumnInfo(name = "public_url")
	val publicUrl: String,
	@ColumnInfo(name = "cover_url")
	val coverUrl: String?,
	@ColumnInfo(name = "last_known_chapter_id")
	val lastKnownChapterId: Long,
	@ColumnInfo(name = "last_known_chapter_number")
	val lastKnownChapterNumber: Float,
	@ColumnInfo(name = "last_known_chapter_title")
	val lastKnownChapterTitle: String,
	@ColumnInfo(name = "last_checked_at")
	val lastCheckedAt: Long,
	@ColumnInfo(name = "enabled")
	val enabled: Boolean = true,
)
