package io.github.yomitsuapp.yomitsu.onenovel.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FollowedAuthorsDao {

	@Query("SELECT * FROM followed_authors ORDER BY has_unread_update DESC, last_checked_at DESC, author_name ASC")
	fun observeAll(): Flow<List<FollowedAuthorEntity>>

	@Query("SELECT COUNT(*) FROM followed_authors WHERE has_unread_update = 1")
	fun observeUnreadCount(): Flow<Int>

	@Query("SELECT * FROM followed_authors WHERE notifications_enabled = 1")
	suspend fun getEnabled(): List<FollowedAuthorEntity>

	@Query("SELECT * FROM followed_authors")
	suspend fun getAll(): List<FollowedAuthorEntity>

	@Query("SELECT * FROM followed_authors WHERE id = :id LIMIT 1")
	suspend fun findById(id: String): FollowedAuthorEntity?

	@Upsert
	suspend fun upsert(entity: FollowedAuthorEntity)

	@Query("DELETE FROM followed_authors WHERE id = :id")
	suspend fun deleteById(id: String)

	@Query("UPDATE followed_authors SET notifications_enabled = :enabled WHERE id = :id")
	suspend fun setNotificationsEnabled(id: String, enabled: Boolean)

	@Query("UPDATE followed_authors SET has_unread_update = 0 WHERE id = :id")
	suspend fun markRead(id: String)

	@Query("UPDATE followed_authors SET has_unread_update = 0")
	suspend fun markAllRead()
}
