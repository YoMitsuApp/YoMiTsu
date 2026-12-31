package io.github.yomitsuapp.ios

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIDevice

/**
 * Anonymous iOS/iPadOS install & 6-hour heartbeat reporter using `TELEMETRY_RELAY_URL` from
 * `Info.plist`. Safely no-ops if unset; never embeds raw Telegram bot tokens or chat IDs.
 */
object IosInstallTelemetryManager {

	private const val KEY_INSTALL_ID = "yomitsu_anon_install_id"
	private const val KEY_INSTALL_REPORTED = "yomitsu_anon_install_reported"
	private const val KEY_LAST_HB_SEC = "yomitsu_anon_last_hb_sec"
	private const val KEY_LAST_VER = "yomitsu_anon_last_ver"
	private const val HEARTBEAT_INTERVAL_SEC = 6.0 * 60.0 * 60.0

	@OptIn(ExperimentalForeignApi::class)
	fun reportOnLaunch(activePanel: String = "Comic") {
		val rawRelay = (NSBundle.mainBundle.objectForInfoDictionaryKey("TELEMETRY_RELAY_URL") as? String)
			?.trim()?.trimEnd('/')
			.orEmpty()
		if (rawRelay.isEmpty()) return

		val defaults = NSUserDefaults.standardUserDefaults
		val installId = defaults.stringForKey(KEY_INSTALL_ID)?.takeIf { it.isNotBlank() }
			?: NSUUID().UUIDString().also { defaults.setObject(it, forKey = KEY_INSTALL_ID) }
		val reported = defaults.boolForKey(KEY_INSTALL_REPORTED)
		val lastHb = defaults.doubleForKey(KEY_LAST_HB_SEC)
		val lastVer = defaults.stringForKey(KEY_LAST_VER).orEmpty()
		val nowSec = NSDate().timeIntervalSince1970
		val model = UIDevice.currentDevice.model
		val sysVer = "${UIDevice.currentDevice.systemName} ${UIDevice.currentDevice.systemVersion}"

		val json = """{"installId":"$installId","platform":"iOS","osVersion":"$sysVer","deviceModel":"$model","appVersion":"$IOS_YOMITSU_VERSION","locale":"en","timezone":"UTC","topPanel":"$activePanel"}"""
		val endpoint = when {
			!reported -> "/install"
			(lastVer.isNotEmpty() && lastVer != IOS_YOMITSU_VERSION) || (nowSec - lastHb) >= HEARTBEAT_INTERVAL_SEC -> "/heartbeat"
			else -> return
		}
		val url = NSURL.URLWithString("$rawRelay$endpoint") ?: return
		val req = NSMutableURLRequest.requestWithURL(url).apply {
			setHTTPMethod("POST")
			setValue("application/json", forHTTPHeaderField = "Content-Type")
			val body: NSData? = NSString.create(string = json).dataUsingEncoding(NSUTF8StringEncoding)
			setHTTPBody(body)
		}
		NSURLSession.sharedSession.dataTaskWithRequest(req) { _, _, err ->
			if (err == null) {
				defaults.setBool(true, forKey = KEY_INSTALL_REPORTED)
				defaults.setDouble(nowSec, forKey = KEY_LAST_HB_SEC)
				defaults.setObject(IOS_YOMITSU_VERSION, forKey = KEY_LAST_VER)
			}
		}.resume()
	}
}
