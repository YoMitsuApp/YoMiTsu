package io.github.yomitsuapp.yomitsu.settings.about

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.yomitsu.core.github.AppUpdateRepository
import io.github.yomitsuapp.yomitsu.core.github.downloadApkToCache
import io.github.yomitsuapp.yomitsu.core.ui.BaseViewModel
import io.github.yomitsuapp.yomitsu.core.util.ext.MutableEventFlow
import io.github.yomitsuapp.yomitsu.core.util.ext.call
import io.github.yomitsuapp.yomitsu.core.util.ext.requireValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import javax.inject.Inject

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
	private val repository: AppUpdateRepository,
	@ApplicationContext private val appContext: Context,
) : BaseViewModel() {

	val nextVersion = repository.observeAvailableUpdate()
	val downloadProgress = MutableStateFlow(-1f)
	val downloadState = MutableStateFlow(DownloadManager.STATUS_PENDING)
	val installIntent = MutableStateFlow<Intent?>(null)
	val downloadedApkFile = MutableStateFlow<File?>(null)
	val onDownloadDone = MutableEventFlow<Intent>()

	init {
		if (nextVersion.value == null) {
			launchLoadingJob(Dispatchers.Default) {
				repository.fetchUpdate()
			}
		}
	}

	fun startDownload() {
		launchLoadingJob(Dispatchers.IO) {
			val version = nextVersion.requireValue()
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appContext.packageManager.canRequestPackageInstalls()) {
				val permIntent = Intent(
					Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
					Uri.parse("package:${appContext.packageName}"),
				).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
				onDownloadDone.call(permIntent)
				return@launchLoadingJob
			}
			downloadState.value = DownloadManager.STATUS_RUNNING
			downloadProgress.value = 0f
			val res = downloadApkToCache(
				url = version.apkUrl,
				fileName = "yomitsu-v${version.name}.apk",
				cacheDir = appContext.cacheDir,
				expectedSize = version.apkSize,
			) { pct ->
				downloadProgress.value = pct
			}
			res.onSuccess { file ->
				downloadState.value = DownloadManager.STATUS_SUCCESSFUL
				downloadedApkFile.value = file
				val installer = buildInstallerIntent(file)
				installIntent.value = installer
				onDownloadDone.call(installer)
			}.onFailure { err ->
				downloadState.value = DownloadManager.STATUS_FAILED
				throw err
			}
		}
	}

	fun onDownloadComplete(intent: Intent) {
		// Kept for receiver compatibility with AppUpdateActivity; direct OkHttp streaming handles completion directly.
	}

	private fun buildInstallerIntent(apkFile: File): Intent {
		val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", apkFile)
		return Intent(Intent.ACTION_VIEW).apply {
			setDataAndType(uri, "application/vnd.android.package-archive")
			addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
		}
	}
}
