package io.github.yomitsuapp.yomitsu.core.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds `release_alerts` table for the universal cross-panel "Alert Release" subscription button.
 */
class Migration32To33 : Migration(32, 33) {

	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL(
			"""CREATE TABLE IF NOT EXISTS `release_alerts` (
				`manga_id` INTEGER NOT NULL,
				`source_name` TEXT NOT NULL,
				`media_domain` TEXT NOT NULL,
				`title` TEXT NOT NULL,
				`url` TEXT NOT NULL,
				`public_url` TEXT NOT NULL,
				`cover_url` TEXT,
				`last_known_chapter_id` INTEGER NOT NULL,
				`last_known_chapter_number` REAL NOT NULL,
				`last_known_chapter_title` TEXT NOT NULL,
				`last_checked_at` INTEGER NOT NULL,
				`enabled` INTEGER NOT NULL,
				PRIMARY KEY(`manga_id`)
			)""".trimIndent(),
		)
	}
}
