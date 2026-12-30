package io.github.yomitsuapp.yomitsu.core.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds `followed_authors` table for YoMiTsu One Novel / Novel author release alerts.
 */
class Migration31To32 : Migration(31, 32) {

	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL(
			"""CREATE TABLE IF NOT EXISTS `followed_authors` (
				`id` TEXT NOT NULL,
				`source_name` TEXT NOT NULL,
				`author_name` TEXT NOT NULL,
				`author_url` TEXT,
				`latest_book_title` TEXT NOT NULL,
				`latest_chapter_title` TEXT NOT NULL,
				`last_checked_at` INTEGER NOT NULL,
				`notifications_enabled` INTEGER NOT NULL,
				`has_unread_update` INTEGER NOT NULL,
				PRIMARY KEY(`id`)
			)""".trimIndent(),
		)
	}
}
