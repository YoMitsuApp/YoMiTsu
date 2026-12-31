package io.github.yomitsuapp.yomitsu.core.cache

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.yomitsuapp.yomitsu.core.util.ext.processLifecycleScope
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ephemeral 2.5-hour session cache (`cacheDir/yomitsu_session_tmp/`) paired with a hard **60 MB**
 * total app cache cap across `cacheDir` and `externalCacheDir`.
 *
 * - Strictly isolated inside `cacheDir` — **never** touches `filesDir` (preserving
 *   `SourceHealthRegistryStore`, `installId`, `custom_websites.json`, and user settings).
 * - Automatically purges `yomitsu_session_tmp/` on app stop (`ON_STOP`) and on cold startup, and
 *   trims LRU files whenever total cache size exceeds [HARD_CACHE_CAP_BYTES] (`60 MB`).
 */
@Singleton
class SessionTempCacheManager @Inject constructor(
	@ApplicationContext private val context: Context,
) : DefaultLifecycleObserver {

	val sessionDir: File
		get() = File(context.cacheDir, SESSION_DIR_NAME).apply { if (!exists()) mkdirs() }

	fun registerLifecycle() {
		runCatching {
			ProcessLifecycleOwner.get().lifecycle.addObserver(this)
		}
		processLifecycleScope.launch(Dispatchers.IO) {
			purgeSessionTemp()
			trimTotalCacheToCap()
		}
	}

	override fun onStop(owner: LifecycleOwner) {
		processLifecycleScope.launch(Dispatchers.IO) {
			purgeSessionTemp()
			trimTotalCacheToCap()
		}
	}

	suspend fun putBytes(key: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
		val file = keyFile(key)
		runCatching {
			file.parentFile?.mkdirs()
			file.writeBytes(bytes)
		}
		trimTotalCacheToCap()
	}

	suspend fun getBytes(key: String, nowMs: Long = System.currentTimeMillis()): ByteArray? =
		withContext(Dispatchers.IO) {
			val file = keyFile(key)
			if (!file.exists()) return@withContext null
			if (nowMs - file.lastModified() > SESSION_TTL_MS) {
				runCatching { file.delete() }
				return@withContext null
			}
			runCatching {
				file.setLastModified(nowMs)
				file.readBytes()
			}.getOrNull()
		}

	fun clearCompositedPrefix(prefix: String) {
		val cleanPrefix = safeKey(prefix)
		runCatching {
			sessionDir.listFiles()?.forEach { f ->
				if (f.name.startsWith(cleanPrefix)) f.delete()
			}
		}
	}

	fun purgeSessionTemp() {
		purgeDirectory(File(context.cacheDir, SESSION_DIR_NAME), recreate = true)
	}

	fun trimTotalCacheToCap(capBytes: Long = HARD_CACHE_CAP_BYTES): Long {
		val roots = listOfNotNull(context.cacheDir, context.externalCacheDir).distinctBy { it.absolutePath }
		return trimDirectoriesLru(roots, capBytes)
	}

	private fun keyFile(key: String): File = File(sessionDir, safeKey(key))

	companion object {
		const val SESSION_DIR_NAME = "yomitsu_session_tmp"
		const val SESSION_TTL_MS: Long = 9_000_000L // 2.5 hours
		const val COIL_DISK_CACHE_CAP_BYTES: Long = 25L * 1024L * 1024L // 25 MB
		const val OKHTTP_DISK_CACHE_CAP_BYTES: Long = 20L * 1024L * 1024L // 20 MB
		const val HARD_CACHE_CAP_BYTES: Long = 60L * 1024L * 1024L // 60 MB

		fun safeKey(raw: String): String =
			raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)

		fun purgeDirectory(dir: File, recreate: Boolean = true) {
			runCatching {
				if (dir.exists()) dir.deleteRecursively()
				if (recreate) dir.mkdirs()
			}
		}

		fun isExpired(lastModifiedMs: Long, nowMs: Long, ttlMs: Long = SESSION_TTL_MS): Boolean =
			(nowMs - lastModifiedMs) > ttlMs

		fun trimDirectoriesLru(roots: List<File>, capBytes: Long = HARD_CACHE_CAP_BYTES): Long {
			val files = ArrayList<File>()
			var total = 0L
			for (root in roots) {
				if (!root.exists()) continue
				root.walkTopDown().forEach { f ->
					if (f.isFile) {
						files += f
						total += f.length()
					}
				}
			}
			if (total <= capBytes) return total
			// Evict oldest modified files first until total cache size <= capBytes.
			files.sortBy { it.lastModified() }
			for (f in files) {
				if (total <= capBytes) break
				val len = f.length()
				if (runCatching { f.delete() }.getOrDefault(false)) {
					total -= len
				}
			}
			return total.coerceAtLeast(0L)
		}
	}
}
