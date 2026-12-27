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
 * GitHub Release is available. Downloads the APK directly into `cacheDir/updates/` with live
 * progress and launches Android's `FileProvider` `ACTION_VIEW` package installer seamlessly.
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

	val accent = Color(0xFF38BDF8)
	val gold = Color(0xFFF5C542)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color(0xCC06070D))
			.clickable(enabled = false) {},
		contentAlignment = Alignment.Center,
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 18.dp, vertical = 24.dp)
				.clip(RoundedCornerShape(26.dp))
				.background(Color(0xFF0C0E18))
				.border(1.4.dp, Brush.linearGradient(listOf(accent, gold)), RoundedCornerShape(26.dp)),
		) {
			Image(
				painter = painterResource(R.drawable.portal_comic),
				contentDescription = null,
				contentScale = ContentScale.Crop,
				alpha = 0.24f,
				modifier = Modifier.matchParentSize(),
			)
			Box(
				modifier = Modifier
					.matchParentSize()
					.background(
						Brush.verticalGradient(
							listOf(Color(0xBA0C0E1A), Color(0xE60A0B14), Color(0xF708080F)),
						),
					),
			)
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.padding(20.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Image(
						painter = painterResource(R.drawable.ic_emblem_main),
						contentDescription = null,
						modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)),
					)
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = "NEW VERSION AVAILABLE",
							color = gold,
							fontSize = 10.sp,
							fontWeight = FontWeight.ExtraBold,
							letterSpacing = 1.2.sp,
						)
						Text(
							text = "v${BuildConfig.VERSION_NAME} → v${version.name}",
							color = Color.White,
							fontSize = 19.sp,
							fontWeight = FontWeight.ExtraBold,
						)
					}
				}

				Column(
					modifier = Modifier
						.fillMaxWidth()
						.heightIn(min = 60.dp, max = 210.dp)
						.clip(RoundedCornerShape(16.dp))
						.background(Color(0x99111424))
						.border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
						.verticalScroll(rememberScrollState())
						.padding(12.dp),
				) {
					Text(
						text = "What's New",
						color = accent,
						fontSize = 11.sp,
						fontWeight = FontWeight.Bold,
					)
					Spacer(Modifier.height(4.dp))
					Text(
						text = version.description.ifBlank { "Performance improvements, parser repairs, and bug fixes." },
						color = Color(0xFFE0D9EE),
						fontSize = 12.sp,
					)
				}

				if (isDownloading || statusText != null) {
					Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
						if (isDownloading) {
							LinearProgressIndicator(
								progress = { progress.coerceIn(0f, 1f) },
								color = accent,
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
							.background(Color(0x99161828))
							.border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
							.clickable(enabled = !isDownloading, onClick = onDismiss)
							.padding(horizontal = 18.dp, vertical = 12.dp),
						contentAlignment = Alignment.Center,
					) {
						Text("Later", color = Color(0xFFD0C9DF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
								statusText = "Enable 'Install unknown apps', then tap Download & Update again."
								return@Button
							}
							isDownloading = true
							progress = 0f
							statusText = "Downloading v${version.name}…"
							scope.launch {
								val result = downloadApkToCache(
									url = version.apkUrl,
									fileName = "yomitsu-v${version.name}.apk",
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
						colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A0A12)),
						modifier = Modifier.weight(1f).height(44.dp),
					) {
						Text(
							text = if (isDownloading) "Downloading…" else "Download & Update",
							fontSize = 13.sp,
							fontWeight = FontWeight.ExtraBold,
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

fun launchApkInstaller(context: android.content.Context, apkFile: File) {
	val authority = "${context.packageName}.files"
	val uri = FileProvider.getUriForFile(context, authority, apkFile)
	val installIntent = Intent(Intent.ACTION_VIEW).apply {
		setDataAndType(uri, "application/vnd.android.package-archive")
		addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
	}
	if (context !is Activity) {
		installIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
	}
	context.startActivity(installIntent)
}
