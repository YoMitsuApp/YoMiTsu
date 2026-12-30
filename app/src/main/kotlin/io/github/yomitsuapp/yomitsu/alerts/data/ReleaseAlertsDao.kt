package io.github.yomitsuapp.yomitsu.alerts.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReleaseAlertsDao {

	@Query("SELECT * FROM release_alerts WHERE manga_id = :mangaId LIMIT 1")
	suspend fun findByMangaId(mangaId: Long): ReleaseAlertEntity?

	@Query("SELECT * FROM release_alerts WHERE manga_id = :mangaId AND enabled = 1 LIMIT 1")
	fun observeEnabled(mangaId: Long): Flow<ReleaseAlertEntity?>

	@Query("SELECT * FROM release_alerts WHERE enabled = 1 ORDER BY last_checked_at ASC")
	suspend fun getAllEnabled(): List<ReleaseAlertEntity>

	@Query("SELECT * FROM release_alerts ORDER BY last_checked_at DESC")
	fun observeAll(): Flow<List<ReleaseAlertEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsert(entity: ReleaseAlertEntity)

	@Query("DELETE FROM release_alerts WHERE manga_id = :mangaId")
	suspend fun deleteByMangaId(mangaId: Long)

	@Query(
		"""UPDATE release_alerts SET
			last_known_chapter_id = :chapterId,
			last_known_chapter_number = :chapterNumber,
			last_known_chapter_title = :chapterTitle,
			last_checked_at = :checkedAt
		WHERE manga_id = :mangaId""",
	)
	suspend fun updateSnapshot(
		mangaId: Long,
		chapterId: Long,
		chapterNumber: Float,
		chapterTitle: String,
		checkedAt: Long,
	)

	@Query("UPDATE release_alerts SET last_checked_at = :checkedAt WHERE manga_id = :mangaId")
	suspend fun touchCheckedAt(mangaId: Long, checkedAt: Long)
}
