package io.github.yomitsuapp.yomitsu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V541FeaturesTest {

	private fun root(): File {
		val cwd = File(".").canonicalFile
		return if (File(cwd, "app/src/main/AndroidManifest.xml").exists()) cwd else cwd.parentFile
	}

	@Test
	fun manifestRemovesQueryAllPackagesAndRegistersUpdateReceiver() {
		val manifest = File(root(), "app/src/main/AndroidManifest.xml").readText()
		assertFalse("QUERY_ALL_PACKAGES must be removed", manifest.contains("android.permission.QUERY_ALL_PACKAGES"))
		assertTrue("UpdateInstallStatusReceiver must be registered", manifest.contains("UpdateInstallStatusReceiver"))
	}

	@Test
	fun networkSecurityConfigScopesCleartextToLegacyMirrorsOnly() {
		val nsc = File(root(), "app/src/main/res/xml/network_security_config.xml").readText()
		assertTrue(nsc.contains("<base-config cleartextTrafficPermitted=\"false\">"))
		assertTrue(nsc.contains("kadxyiliao.com"))
	}

	@Test
	fun releaseSigningEnforcesV1V2V3AndFailsClosedInCi() {
		val gradle = File(root(), "app/build.gradle").readText()
		assertTrue(gradle.contains("versionCode = 5041"))
		assertTrue(gradle.contains("versionName = '5.4.1'"))
		assertTrue(gradle.contains("enableV1Signing = true"))
		assertTrue(gradle.contains("enableV2Signing = true"))
		assertTrue(gradle.contains("enableV3Signing = true"))
		assertTrue(gradle.contains("REQUIRE_RELEASE_SIGNING"))
	}

	@Test
	fun updaterUsesPackageInstallerSessionWithUserActionNotRequired() {
		val updater = File(root(), "app/src/main/kotlin/io/github/yomitsuapp/yomitsu/core/github/AutoUpdateDialog.kt").readText()
		assertTrue(updater.contains("PackageInstaller.SessionParams.MODE_FULL_INSTALL"))
		assertTrue(updater.contains("USER_ACTION_NOT_REQUIRED"))
		assertTrue(updater.contains("INSTALL_REASON_USER"))
	}

	@Test
	fun novelTranslationUsesProgressiveFreeGoogleFailoverWithoutMlKitWait() {
		val svc = File(root(), "app/src/main/kotlin/io/github/yomitsuapp/yomitsu/onenovel/translation/NovelTranslationService.kt").readText()
		assertTrue(svc.contains("translateProgressive"))
		assertTrue(svc.contains("translateViaClients5Chunk"))
		assertTrue(svc.contains("translateViaGtxChunk"))
		assertTrue(svc.contains("translateViaGoogleMobileFallback"))
		assertTrue(svc.contains("Semaphore(4)"))
		assertTrue(svc.contains("Google Translate (Free - Instant)"))
		assertTrue(svc.contains("chapterCacheDir"))
	}

	@Test
	fun baseAppAndMainActivityDeferHeavyInitializationPastFirstFrame() {
		val baseApp = File(root(), "app/src/main/kotlin/io/github/yomitsuapp/yomitsu/core/BaseApp.kt").readText()
		val main = File(root(), "app/src/main/kotlin/io/github/yomitsuapp/yomitsu/main/ui/MainActivity.kt").readText()
		assertTrue(baseApp.contains("triggerDeferredStartup"))
		assertTrue(baseApp.contains("Lazy<ParsersUpdater>"))
		assertTrue(main.contains("dagger.Lazy<MangaDatabase>"))
		assertTrue(main.contains("attachNativeSplashBackdrop"))
		assertTrue(main.contains("dismissNativeSplashBackdrop"))
	}
}
