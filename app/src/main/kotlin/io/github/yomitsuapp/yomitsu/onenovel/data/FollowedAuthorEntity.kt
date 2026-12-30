package io.github.yomitsuapp.yomitsu.onenovel.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "followed_authors")
data class FollowedAuthorEntity(
	@PrimaryKey
	@ColumnInfo(name = "id")
	val id: String,
	@ColumnInfo(name = "source_name")
	val sourceName: String,
	@ColumnInfo(name = "author_name")
	val authorName: String,
	@ColumnInfo(name = "author_url")
	val authorUrl: String? = null,
	@ColumnInfo(name = "latest_book_title")
	val latestBookTitle: String = "",
	@ColumnInfo(name = "latest_chapter_title")
	val latestChapterTitle: String = "",
	@ColumnInfo(name = "last_checked_at")
	val lastCheckedAt: Long = 0L,
	@ColumnInfo(name = "notifications_enabled")
	val notificationsEnabled: Boolean = true,
	@ColumnInfo(name = "has_unread_update")
	val hasUnreadUpdate: Boolean = false,
) {
	companion object {
		fun buildId(sourceName: String, authorName: String): String =
			"${sourceName.trim().uppercase()}|${authorName.trim()}"
	}
}
