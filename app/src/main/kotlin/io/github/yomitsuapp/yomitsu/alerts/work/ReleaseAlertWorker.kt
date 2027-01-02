package io.github.yomitsuapp.yomitsu.alerts.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil3.ImageLoader
import coil3.request.ImageRequest
import dagger.Reusable
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.yomitsuapp.parsers.model.ContentRating
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaChapter
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.model.RATING_UNKNOWN
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.alerts.data.ReleaseAlertEntity
import io.github.yomitsuapp.yomitsu.core.parser.MangaDataRepository
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.model.isStreamingDomain
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.parser.MangaRepository
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
import io.github.yomitsuapp.yomitsu.core.util.ext.mangaSourceExtra
import io.github.yomitsuapp.yomitsu.core.util.ext.toBitmapOrNull
import io.github.yomitsuapp.yomitsu.tracker.data.TrackLogEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Checks all enabled universal `release_alerts` subscriptions across Comic, Novel, One Novel,
 * Anime, Donghua, and Drama. Newly discovered releases are stored directly inside `track_logs`
 * (so they appear immediately in the Kotatsu-Redo date-grouped Feed and increment the unread
 * badge count) and fire a high-priority notification opening `DetailsActivity`.
 */
@HiltWorker
class ReleaseAlertWorker @AssistedInject constructor(
	@Assisted appContext: Context,
	@Assisted params: WorkerParameters,
	private val database: MangaDatabase,
	private val mangaDataRepository: MangaDataRepository,
	private val mangaRepositoryFactory: MangaRepository.Factory,
	private val coil: ImageLoader,
) : CoroutineWorker(appContext, params) {

	override suspend fun doWork(): Result {
		val dao = database.getReleaseAlertsDao()
		val subscriptions = dao.getAllEnabled()
		if (subscriptions.isEmpty()) return Result.success()

		val now = System.currentTimeMillis()
		for (sub in subscriptions) {
			runCatching {
				val source = ActiveParsers.findSource(sub.sourceName) ?: return@runCatching
				val repo = mangaRepositoryFactory.create(source)
				val stub = Manga(
					id = sub.mangaId,
					title = sub.title,
					altTitles = emptySet(),
					url = sub.url,
					publicUrl = sub.publicUrl,
					rating = RATING_UNKNOWN,
					contentRating = ContentRating.SAFE,
					coverUrl = sub.coverUrl,
					tags = emptySet(),
					state = null,
					authors = emptySet(),
					source = source,
				)
				val details = repo.getDetails(stub)
				val chapters = details.chapters.orEmpty()
				if (chapters.isEmpty()) {
					dao.touchCheckedAt(sub.mangaId, now)
					return@runCatching
				}
				val newChapters = detectNewReleases(sub, chapters)
				if (newChapters.isNotEmpty()) {
					recordAndNotify(
						context = applicationContext,
						database = database,
						mangaDataRepository = mangaDataRepository,
						coil = coil,
						manga = details,
						mediaDomainRaw = sub.mediaDomain,
						newChapters = newChapters,
						now = now,
					)
				} else {
					dao.touchCheckedAt(sub.mangaId, now)
				}
			}
		}
		return Result.success()
	}

	@Reusable
	class Scheduler @Inject constructor(
		private val workManager: WorkManager,
	) {
		fun schedulePeriodic() {
			val request = PeriodicWorkRequestBuilder<ReleaseAlertWorker>(6, TimeUnit.HOURS)
				.setConstraints(
					Constraints.Builder()
						.setRequiredNetworkType(NetworkType.CONNECTED)
						.build(),
				)
				.setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
				.addTag(WORK_TAG)
				.build()
			workManager.enqueueUniquePeriodicWork(
				PERIODIC_WORK_NAME,
				ExistingPeriodicWorkPolicy.KEEP,
				request,
			)
		}

		fun startNow() {
			val request = OneTimeWorkRequestBuilder<ReleaseAlertWorker>()
				.setConstraints(
					Constraints.Builder()
						.setRequiredNetworkType(NetworkType.CONNECTED)
						.build(),
				)
				.addTag(WORK_TAG)
				.build()
			workManager.enqueueUniqueWork(
				IMMEDIATE_WORK_NAME,
				ExistingWorkPolicy.REPLACE,
				request,
			)
		}

		fun observeIsRunning(): Flow<Boolean> =
			workManager.getWorkInfosByTagFlow(WORK_TAG).map { infos ->
				infos.any { it.state == androidx.work.WorkInfo.State.RUNNING }
			}
	}

	companion object {
		const val PERIODIC_WORK_NAME = "yomitsu_release_alert_check"
		const val IMMEDIATE_WORK_NAME = "yomitsu_release_alert_check_now"
		const val WORK_TAG = "yomitsu_release_alerts"
		const val CHANNEL_ID = "yomitsu_release_alerts"

		fun detectNewReleases(
			subscription: ReleaseAlertEntity,
			liveChapters: List<MangaChapter>,
		): List<MangaChapter> {
			if (liveChapters.isEmpty()) return emptyList()
			if (subscription.lastKnownChapterId == 0L && subscription.lastKnownChapterTitle.isBlank()) {
				return emptyList()
			}
			val knownIdx = liveChapters.indexOfLast {
				it.id == subscription.lastKnownChapterId ||
					(subscription.lastKnownChapterTitle.isNotBlank() && it.title == subscription.lastKnownChapterTitle)
			}
			if (knownIdx >= 0) {
				return if (knownIdx < liveChapters.lastIndex) {
					liveChapters.subList(knownIdx + 1, liveChapters.size)
				} else {
					emptyList()
				}
			}
			return liveChapters.filter { ch ->
				ch.number > subscription.lastKnownChapterNumber && ch.id != subscription.lastKnownChapterId
			}
		}

		fun notificationTitleForDomain(mediaDomainRaw: String): String {
			val domain = runCatching { MediaDomain.valueOf(mediaDomainRaw.uppercase()) }.getOrNull()
			return if (domain == MediaDomain.ANIME || domain == MediaDomain.DONGHUA || domain == MediaDomain.DRAMA) {
				"New Episode Released"
			} else {
				"New Chapter Released"
			}
		}

		suspend fun recordAndNotify(
			context: Context,
			database: MangaDatabase,
			mangaDataRepository: MangaDataRepository,
			coil: ImageLoader?,
			manga: Manga,
			mediaDomainRaw: String,
			newChapters: List<MangaChapter>,
			now: Long = System.currentTimeMillis(),
		) {
			if (newChapters.isEmpty()) return
			mangaDataRepository.storeManga(manga, replaceExisting = true)
			val chaptersText = newChapters.joinToString("\n") { it.title.orEmpty().ifBlank { "Update ${it.number}" } }
			database.getTrackLogsDao().insert(
				TrackLogEntity(
					mangaId = manga.id,
					chapters = chaptersText,
					createdAt = now,
					isUnread = true,
				),
			)
			val latest = newChapters.last()
			val latestTitle = latest.title.orEmpty()
			database.getReleaseAlertsDao().updateSnapshot(
				mangaId = manga.id,
				chapterId = latest.id,
				chapterNumber = latest.number,
				chapterTitle = latestTitle,
				checkedAt = now,
			)
			postReleaseNotification(context, coil, manga, mediaDomainRaw, latestTitle)
		}

		suspend fun postReleaseNotification(
			context: Context,
			coil: ImageLoader?,
			manga: Manga,
			mediaDomainRaw: String,
			newItemTitle: String,
		) {
			val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
				ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
				PackageManager.PERMISSION_GRANTED
			if (!canNotify) return

			val manager = NotificationManagerCompat.from(context)
			manager.createNotificationChannel(
				NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
					.setName("Release Alerts")
					.setDescription("Instant notifications when subscribed series release new chapters or episodes")
					.build(),
			)
			val title = notificationTitleForDomain(mediaDomainRaw)
			val body = if (newItemTitle.isNotBlank()) "${manga.title} — $newItemTitle" else manga.title
			val largeIcon = runCatching {
				coil?.execute(
					ImageRequest.Builder(context)
						.data(manga.coverUrl)
						.mangaSourceExtra(manga.source)
						.build(),
				)?.toBitmapOrNull()
			}.getOrNull()
			val intent = AppRouter.detailsIntent(context, manga)
			val notifId = ("release_alert_${manga.id}").hashCode()
			val pendingIntent = PendingIntentCompat.getActivity(
				context,
				notifId,
				intent,
				PendingIntent.FLAG_UPDATE_CURRENT,
				false,
			)
			val notification = NotificationCompat.Builder(context, CHANNEL_ID)
				.setSmallIcon(io.github.yomitsuapp.yomitsu.core.util.YoMiTsuNotificationIcon.smallIconRes(context))
				.setLargeIcon(largeIcon ?: io.github.yomitsuapp.yomitsu.core.util.YoMiTsuNotificationIcon.largeIcon(context))
				.setContentTitle(title)
				.setContentText(body)
				.setStyle(NotificationCompat.BigTextStyle().bigText(body))
				.setPriority(NotificationCompat.PRIORITY_HIGH)
				.setAutoCancel(true)
				.setContentIntent(pendingIntent)
				.build()
			manager.notify(notifId, notification)
		}
	}
}
