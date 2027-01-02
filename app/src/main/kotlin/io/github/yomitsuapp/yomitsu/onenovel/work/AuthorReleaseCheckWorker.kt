package io.github.yomitsuapp.yomitsu.onenovel.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.Reusable
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.yomitsuapp.parsers.model.MangaListFilter
import io.github.yomitsuapp.parsers.model.SortOrder
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.parser.MangaRepository
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
import io.github.yomitsuapp.yomitsu.onenovel.ui.FollowedAuthorsActivity
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Periodic background worker checking followed authors/novels across Qidian and other
 * One Novel / Novel sources for newly published books or chapters.
 */
@HiltWorker
class AuthorReleaseCheckWorker @AssistedInject constructor(
	@Assisted appContext: Context,
	@Assisted params: WorkerParameters,
	private val database: MangaDatabase,
	private val mangaRepositoryFactory: MangaRepository.Factory,
) : CoroutineWorker(appContext, params) {

	override suspend fun doWork(): Result {
		val dao = database.getFollowedAuthorsDao()
		val targets = dao.getEnabled()
		if (targets.isEmpty()) return Result.success()

		val now = System.currentTimeMillis()
		var updatesFound = 0
		for (author in targets) {
			runCatching {
				val src = ActiveParsers.findSource(author.sourceName) ?: return@runCatching
				val repo = mangaRepositoryFactory.create(src)
				val results = repo.getList(
					offset = 0,
					order = SortOrder.UPDATED,
					filter = MangaListFilter(query = author.authorName),
				)
				val match = results.firstOrNull { m ->
					m.authors.any { it.contains(author.authorName, ignoreCase = true) }
				} ?: results.firstOrNull() ?: return@runCatching

				val detailed = runCatching { repo.getDetails(match) }.getOrDefault(match)
				val latestBook = detailed.title.trim()
				val latestCh = detailed.chapters?.lastOrNull()?.title?.trim().orEmpty()

				val isFirstSeed = author.lastCheckedAt == 0L
				val hasChanged = !isFirstSeed && (
					(latestBook.isNotEmpty() && latestBook != author.latestBookTitle) ||
						(latestCh.isNotEmpty() && latestCh != author.latestChapterTitle)
					)
				dao.upsert(
					author.copy(
						latestBookTitle = latestBook.ifEmpty { author.latestBookTitle },
						latestChapterTitle = latestCh.ifEmpty { author.latestChapterTitle },
						lastCheckedAt = now,
						hasUnreadUpdate = author.hasUnreadUpdate || hasChanged,
					),
				)
				if (hasChanged) {
					updatesFound++
					postNotification(
						id = author.id.hashCode(),
						authorName = author.authorName,
						bookTitle = latestBook,
						chapterTitle = latestCh,
					)
				}
			}
		}
		return if (updatesFound >= 0) Result.success() else Result.retry()
	}

	private fun postNotification(id: Int, authorName: String, bookTitle: String, chapterTitle: String) {
		val mgr = NotificationManagerCompat.from(applicationContext)
		val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
			.setName("One Novel Author Alerts")
			.setDescription("Notifies when followed Qidian & One Novel authors drop new books or chapters.")
			.build()
		mgr.createNotificationChannel(channel)
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
			ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
		) {
			return
		}
		val openIntent = Intent(applicationContext, FollowedAuthorsActivity::class.java)
			.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
		val pi = PendingIntent.getActivity(
			applicationContext,
			id,
			openIntent,
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
		)
		val body = if (chapterTitle.isNotBlank()) "$bookTitle — $chapterTitle" else "New release: $bookTitle"
		val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
			.setSmallIcon(io.github.yomitsuapp.yomitsu.core.util.YoMiTsuNotificationIcon.smallIconRes(applicationContext))
			.setLargeIcon(io.github.yomitsuapp.yomitsu.core.util.YoMiTsuNotificationIcon.largeIcon(applicationContext))
			.setContentTitle("New drop from $authorName")
			.setContentText(body)
			.setAutoCancel(true)
			.setContentIntent(pi)
			.build()
		mgr.notify(id, notif)
	}

	@Reusable
	class Scheduler @Inject constructor(
		private val workManager: WorkManager,
	) {
		fun schedulePeriodic() {
			val constraints = Constraints.Builder()
				.setRequiredNetworkType(NetworkType.CONNECTED)
				.build()
			val req = PeriodicWorkRequestBuilder<AuthorReleaseCheckWorker>(6, TimeUnit.HOURS)
				.setConstraints(constraints)
				.setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
				.addTag(WORK_TAG)
				.build()
			workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
		}

		fun checkNow() {
			val req = OneTimeWorkRequestBuilder<AuthorReleaseCheckWorker>()
				.addTag(WORK_TAG)
				.build()
			workManager.enqueue(req)
		}
	}

	companion object {
		const val WORK_NAME = "yomitsu_author_release_check"
		const val WORK_TAG = "author_release_alerts"
		const val CHANNEL_ID = "yomitsu_author_alerts"
	}
}
