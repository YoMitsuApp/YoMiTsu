package io.github.yomitsuapp.yomitsu.core.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds strict `media_world` tagging to existing `manga` rows without losing history or favourites.
 */
class Migration30To31 : Migration(30, 31) {

	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL(
			"ALTER TABLE `manga` ADD COLUMN `media_world` TEXT NOT NULL DEFAULT 'COMIC'",
		)
		db.execSQL(
			"""UPDATE `manga` SET `media_world` = CASE
				WHEN UPPER(`source`) = 'ONENOVEL' THEN 'ONE_NOVEL'
				WHEN UPPER(`source`) IN ('SONICMTL', 'WTRLAB', 'NOVELHALL', 'NOVGO', 'NOVELBUDDY') THEN 'NOVEL'
				WHEN UPPER(`source`) IN ('ANIMEXIN', 'DONGHUASTREAM', 'DONGHUAWORLD', 'LUCIFERDONGHUA') THEN 'DONGHUA'
				WHEN UPPER(`source`) IN ('ANILISTANIME', 'HIANIME') THEN 'ANIME'
				WHEN UPPER(`source`) IN ('DRAMACOOL', 'KISSKH', 'ASIANC', 'MYASIANTV', 'DRAMAHQ') THEN 'DRAMA'
				ELSE 'COMIC'
			END""",
		)
	}
}
