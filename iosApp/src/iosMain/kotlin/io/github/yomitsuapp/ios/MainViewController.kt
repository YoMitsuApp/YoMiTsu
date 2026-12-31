package io.github.yomitsuapp.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.posix.memcpy

@Suppress("FunctionName")
fun MainViewController(): UIViewController = ComposeUIViewController {
	LaunchedEffect(Unit) {
		runCatching { IosInstallTelemetryManager.reportOnLaunch() }
	}
	YoMiTsuIosRoot()
}

@OptIn(ExperimentalForeignApi::class)
actual fun loadBundleBytes(relativePath: String): ByteArray? {
	val root = NSBundle.mainBundle.resourcePath ?: return null
	val candidates = listOf("$root/Resources/$relativePath", "$root/$relativePath")
	for (path in candidates) {
		val data = NSData.dataWithContentsOfFile(path) ?: continue
		val len = data.length.toInt()
		if (len <= 0) continue
		val out = ByteArray(len)
		out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
		return out
	}
	return null
}

actual fun openIosExternalUrl(url: String) {
	val nsUrl = NSURL.URLWithString(url) ?: return
	UIApplication.sharedApplication.openURL(nsUrl, emptyMap<Any?, Any?>(), null)
}

actual fun getIosPref(key: String, defaultValue: String): String =
	NSUserDefaults.standardUserDefaults.stringForKey(key) ?: defaultValue

actual fun setIosPref(key: String, value: String) {
	NSUserDefaults.standardUserDefaults.setObject(value, forKey = key)
}
