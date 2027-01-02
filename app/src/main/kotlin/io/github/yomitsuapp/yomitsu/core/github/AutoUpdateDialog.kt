package io.github.yomitsuapp.yomitsu.core.github

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Automatic glassmorphic "New Version Available" modal card triggered on cold start when a newer
 * GitHub Release is available. Renders complete structured What's New release notes directly inside
 * the card (categorized with bold headings & bullets, with offline bundled fallback), downloads
 * `YoMiTsu-android-v<version>.apk` into `cacheDir/updates/`, and launches Android's installer.
 */
@Composable
fun AutoUpdateModalOverlay(
	version: AppVersion,
	onDismiss: () -> Unit,
) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var isDownloading by remember { mutableStateOf(false) }
	var progress by remember { mutableFloatStateOf(0f) }
	var statusText by remember { mutableStateOf<String?>(null) }

	val sections = remember(version.name, version.description) {
		ReleaseNotesHelper.resolveStructuredSections(version.name, version.description)
	}

	val accent = Color(0xFF8B5CF6)
	val violet = Color(0xFFC084FC)
	val gold = Color(0xFFF5C542)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color(0xD605040A))
			.clickable(enabled = false) {},
		contentAlignment = Alignment.Center,
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp, vertical = 24.dp)
				.clip(RoundedCornerShape(26.dp))
				.background(Color(0xFF0C0A18))
				.border(1.5.dp, Brush.linearGradient(listOf(accent, violet, gold)), RoundedCornerShape(26.dp)),
		) {
			Image(
				painter = painterResource(R.drawable.portal_comic),
				contentDescription = null,
				contentScale = ContentScale.Crop,
				alpha = 0.16f,
				modifier = Modifier.matchParentSize(),
			)
			Box(
				modifier = Modifier
					.matchParentSize()
					.background(
						Brush.verticalGradient(
							listOf(Color(0xC40D0A1B), Color(0xEB090713), Color(0xFA07060E)),
						),
					),
			)
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.padding(18.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Image(
						painter = painterResource(R.drawable.ic_emblem_main),
						contentDescription = null,
						modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)),
					)
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = "UPDATE AVAILABLE • WHAT'S NEW",
							color = gold,
							fontSize = 10.sp,
							fontWeight = FontWeight.ExtraBold,
							letterSpacing = 1.1.sp,
						)
						Text(
							text = "v${BuildConfig.VERSION_NAME} → v${version.name}",
							color = Color.White,
							fontSize = 20.sp,
							fontWeight = FontWeight.ExtraBold,
						)
						val meta = buildList {
							if (version.publishedAt.isNotBlank()) add(version.publishedAt)
							if (version.apkSize > 0L) add("${"%.1f".format(version.apkSize / (1024f * 1024f))} MB")
						}.joinToString(" • ")
						if (meta.isNotBlank()) {
							Text(meta, color = Color(0xFFB5A8D4), fontSize = 11.sp)
						}
					}
				}

				// Full structured categorized Markdown release notes
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.heightIn(min = 120.dp, max = 320.dp)
						.clip(RoundedCornerShape(18.dp))
						.background(Color(0xB8110E22))
						.border(1.dp, accent.copy(alpha = 0.32f), RoundedCornerShape(18.dp))
						.verticalScroll(rememberScrollState())
						.padding(14.dp),
					verticalArrangement = Arrangement.spacedBy(12.dp),
				) {
					sections.forEach { section ->
						val sectionColor = Color(section.kind.colorHex)
						Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
							Row(
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(8.dp),
							) {
								Box(
									modifier = Modifier
										.clip(RoundedCornerShape(6.dp))
										.background(sectionColor.copy(alpha = 0.22f))
										.border(1.dp, sectionColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
										.padding(horizontal = 6.dp, vertical = 2.dp),
								) {
									Text(
										text = section.kind.badgeLabel,
										color = Color.White,
										fontSize = 9.sp,
										fontWeight = FontWeight.ExtraBold,
									)
								}
								Text(
									text = section.title,
									color = Color.White,
									fontSize = 13.5.sp,
									fontWeight = FontWeight.Bold,
								)
							}
							section.items.forEach { bullet ->
								Row(
									verticalAlignment = Alignment.Top,
									horizontalArrangement = Arrangement.spacedBy(8.dp),
									modifier = Modifier.padding(start = 2.dp),
								) {
									Box(
										modifier = Modifier
											.padding(top = 6.dp)
											.size(5.dp)
											.clip(CircleShape)
											.background(sectionColor),
									)
									Text(
										text = bullet,
										color = Color(0xFFE7E1F5),
										fontSize = 12.sp,
										lineHeight = 17.sp,
										modifier = Modifier.weight(1f),
									)
								}
							}
						}
					}
				}

				if (isDownloading || statusText != null) {
					Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
						if (isDownloading) {
							LinearProgressIndicator(
								progress = { progress.coerceIn(0f, 1f) },
								color = violet,
								trackColor = Color(0x33FFFFFF),
								modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
							)
						}
						statusText?.let {
							Text(it, color = gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
						}
					}
				}

				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.spacedBy(10.dp),
				) {
					Box(
						modifier = Modifier
							.clip(RoundedCornerShape(14.dp))
							.background(Color(0x9918142C))
							.border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
							.clickable(enabled = !isDownloading, onClick = onDismiss)
							.padding(horizontal = 16.dp, vertical = 12.dp),
						contentAlignment = Alignment.Center,
					) {
						Text("Later", color = Color(0xFFD6CEE6), fontSize = 12.sp, fontWeight = FontWeight.Bold)
					}
					Button(
						enabled = !isDownloading,
						onClick = {
							if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
								val settingsIntent = Intent(
									Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
									Uri.parse("package:${context.packageName}"),
								).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
								runCatching { context.startActivity(settingsIntent) }
								statusText = "Enable 'Install unknown apps', then tap Download Update again."
								return@Button
							}
							isDownloading = true
							progress = 0f
							statusText = "Downloading YoMiTsu-android-v${version.name}.apk…"
							scope.launch {
								val result = downloadApkToCache(
									url = version.apkUrl,
									fileName = "YoMiTsu-android-v${version.name}.apk",
									cacheDir = context.cacheDir,
									expectedSize = version.apkSize,
								) { pct ->
									progress = pct
									statusText = "Downloading v${version.name}… ${(pct * 100).toInt()}%"
								}
								isDownloading = false
								result.onSuccess { file ->
									statusText = "Launching installer…"
									launchApkInstaller(context, file)
									onDismiss()
								}.onFailure { err ->
									statusText = "Download failed: ${err.message ?: "network error"}"
									Toast.makeText(context, "Update download failed", Toast.LENGTH_SHORT).show()
								}
							}
						},
						shape = RoundedCornerShape(14.dp),
						colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
						modifier = Modifier.weight(1f).height(44.dp),
					) {
						Text(
							text = if (isDownloading) "Downloading…" else "Download Update",
							fontSize = 13.sp,
							fontWeight = FontWeight.ExtraBold,
						)
					}
				}

				if (version.url.isNotBlank()) {
					Box(
						modifier = Modifier
							.align(Alignment.CenterHorizontally)
							.clickable {
								runCatching {
									context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(version.url)))
								}
							}
							.padding(vertical = 2.dp, horizontal = 8.dp),
					) {
						Text(
							text = "View Release on GitHub →",
							color = Color(0xFFC084FC),
							fontSize = 11.5.sp,
							fontWeight = FontWeight.SemiBold,
						)
					}
				}
			}
		}
	}
}

suspend fun downloadApkToCache(
	url: String,
	fileName: String,
	cacheDir: File,
	expectedSize: Long,
	onProgress: (Float) -> Unit,
): Result<File> = withContext(Dispatchers.IO) {
	runCatching {
		val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
		val outFile = File(updatesDir, fileName)
		val client = OkHttpClient.Builder()
			.connectTimeout(15, TimeUnit.SECONDS)
			.readTimeout(120, TimeUnit.SECONDS)
			.followRedirects(true)
			.build()
		val req = Request.Builder().url(url).get().build()
		client.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) error("HTTP ${resp.code}")
			val body = resp.body ?: error("Empty body")
			val total = body.contentLength().takeIf { it > 0 } ?: expectedSize.coerceAtLeast(1L)
			body.byteStream().use { input ->
				outFile.outputStream().use { output ->
					val buf = ByteArray(16 * 1024)
					var read: Int
					var copied = 0L
					var lastEmit = 0L
					while (input.read(buf).also { read = it } != -1) {
						output.write(buf, 0, read)
						copied += read
						val now = System.currentTimeMillis()
						if (now - lastEmit >= 120L || copied >= total) {
							lastEmit = now
							val pct = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
							withContext(Dispatchers.Main) { onProgress(pct) }
						}
					}
				}
			}
		}
		outFile
	}
}

/**
 * Receives `PackageInstaller.Session` commit status updates for YoMiTsu in-app APK upgrades.
 * Launches the system confirmation UI when [android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION]
 * is returned, and surfaces a concise Toast on failures.
 */
class UpdateInstallStatusReceiver : android.content.BroadcastReceiver() {
	override fun onReceive(context: android.content.Context, intent: Intent) {
		when (intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, android.content.pm.PackageInstaller.STATUS_FAILURE)) {
			android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION -> {
				val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
					intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
				} else {
					@Suppress("DEPRECATION")
					intent.getParcelableExtra(Intent.EXTRA_INTENT)
				}
				if (confirmIntent != null) {
					confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
					runCatching { context.startActivity(confirmIntent) }
				}
			}
			android.content.pm.PackageInstaller.STATUS_SUCCESS -> Unit
			else -> {
				val msg = intent.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE)
				if (!msg.isNullOrBlank()) {
					Toast.makeText(context, "Update install: $msg", Toast.LENGTH_SHORT).show()
				}
			}
		}
	}
}

fun launchApkInstaller(context: android.content.Context, apkFile: File) {
	val appCtx = context.applicationContext
	val sessionResult = runCatching {
		val installer = appCtx.packageManager.packageInstaller
		val params = android.content.pm.PackageInstaller.SessionParams(
			android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL,
		).apply {
			setAppPackageName(appCtx.packageName)
			setSize(apkFile.length())
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
				setInstallReason(android.content.pm.PackageManager.INSTALL_REASON_USER)
			}
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
				setRequireUserAction(android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
			}
		}
		val sessionId = installer.createSession(params)
		installer.openSession(sessionId).use { session ->
			apkFile.inputStream().use { input ->
				session.openWrite("yomitsu_update", 0, apkFile.length()).use { out ->
					input.copyTo(out, bufferSize = 64 * 1024)
					session.fsync(out)
				}
			}
			val callbackIntent = Intent(appCtx, UpdateInstallStatusReceiver::class.java)
			val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
				android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE
			} else {
				android.app.PendingIntent.FLAG_UPDATE_CURRENT
			}
			val pi = android.app.PendingIntent.getBroadcast(appCtx, sessionId, callbackIntent, flags)
			session.commit(pi.intentSender)
		}
	}
	if (sessionResult.isSuccess) return

	// Graceful fallback to FileProvider ACTION_VIEW if PackageInstaller session fails on restricted OEM ROMs.
	val authority = "${context.packageName}.files"
	val uri = FileProvider.getUriForFile(context, authority, apkFile)
	val installIntent = Intent(Intent.ACTION_VIEW).apply {
		setDataAndType(uri, "application/vnd.android.package-archive")
		addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
	}
	context.startActivity(installIntent)
}
