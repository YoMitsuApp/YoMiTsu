package io.github.yomitsuapp.yomitsu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class SplashAliasAndNotificationTest {

	private fun locateProjectRoot(): File {
		val cwd = File(".").canonicalFile
		return when {
			File(cwd, "app/src/main/AndroidManifest.xml").exists() -> cwd
			File(cwd, "src/main/AndroidManifest.xml").exists() -> cwd.parentFile
			else -> error("Could not locate YoMiTsu project root from $cwd")
		}
	}

	@Test
	fun `default splash theme uses Digital Neko drawable in both day and night themes`() {
		val root = locateProjectRoot()
		for (folder in listOf("values", "values-night")) {
			val file = File(root, "app/src/main/res/$folder/themes_splash.xml")
			assertTrue("Missing $file", file.exists())
			val text = file.readText()
			assertTrue(
				"$folder/themes_splash.xml must default Theme.YoMiTsu.Splash to @drawable/ic_splash_digital_neko",
				text.contains("<item name=\"windowSplashScreenAnimatedIcon\">@drawable/ic_splash_digital_neko</item>"),
			)
			assertFalse(
				"$folder/themes_splash.xml must no longer default to ic_splash_cybercat_os",
				text.contains("ic_splash_cybercat_os"),
			)
		}
		assertTrue(File(root, "app/src/main/res/drawable-nodpi/ic_splash_digital_neko.png").exists())
	}

	@Test
	fun `every launcher activity-alias binds a matching splash style and safe-zone drawable`() {
		val root = locateProjectRoot()
		val manifestFile = File(root, "app/src/main/AndroidManifest.xml")
		val themesFile = File(root, "app/src/main/res/values/themes_splash.xml")
		val themesNightFile = File(root, "app/src/main/res/values-night/themes_splash.xml")
		val nodpiDir = File(root, "app/src/main/res/drawable-nodpi")

		val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
			.newDocumentBuilder().parse(manifestFile)
		val themesDoc = DocumentBuilderFactory.newInstance()
			.newDocumentBuilder().parse(themesFile)
		val themesNightDoc = DocumentBuilderFactory.newInstance()
			.newDocumentBuilder().parse(themesNightFile)

		fun collectStyles(d: org.w3c.dom.Document): Map<String, String> {
			val out = mutableMapOf<String, String>()
			val nodes = d.getElementsByTagName("style")
			for (i in 0 until nodes.length) {
				val el = nodes.item(i) as org.w3c.dom.Element
				val name = el.getAttribute("name")
				val items = el.getElementsByTagName("item")
				for (j in 0 until items.length) {
					val item = items.item(j) as org.w3c.dom.Element
					if (item.getAttribute("name") == "windowSplashScreenAnimatedIcon") {
						out[name] = item.textContent.trim()
					}
				}
			}
			return out
		}

		val dayStyles = collectStyles(themesDoc)
		val nightStyles = collectStyles(themesNightDoc)

		val ns = "http://schemas.android.com/apk/res/android"
		val aliases = doc.getElementsByTagName("activity-alias")
		var launcherAliasCount = 0
		for (i in 0 until aliases.length) {
			val el = aliases.item(i) as org.w3c.dom.Element
			val fullName = el.getAttributeNS(ns, "name")
			if (!fullName.contains(".launcher.")) continue
			launcherAliasCount++
			val suffix = fullName.substringAfterLast('.')
			val expectedTheme = "@style/Theme.YoMiTsu.Splash.$suffix"
			val actualTheme = el.getAttributeNS(ns, "theme")
			assertEquals("Alias $suffix must declare its synced splash theme", expectedTheme, actualTheme)

			val styleKey = expectedTheme.removePrefix("@style/")
			val dayIcon = dayStyles[styleKey]
			val nightIcon = nightStyles[styleKey]
			assertNotNull("Missing day style $styleKey", dayIcon)
			assertEquals("Day/night splash icon mismatch for $styleKey", dayIcon, nightIcon)

			val drawableName = dayIcon!!.removePrefix("@drawable/")
			val drawableFile = File(nodpiDir, "$drawableName.png")
			assertTrue("Missing splash icon drawable $drawableFile", drawableFile.exists())
			assertTrue("Splash drawable $drawableFile must be non-empty", drawableFile.length() > 1000L)
		}
		assertEquals("Expected all 37 launcher activity-aliases", 37, launcherAliasCount)
	}

	@Test
	fun `MainActivity defers POST_NOTIFICATIONS strictly via MainPanelReadinessGate`() {
		val root = locateProjectRoot()
		val mainActivity = File(root, "app/src/main/kotlin/io/github/yomitsuapp/yomitsu/main/ui/MainActivity.kt").readText()
		assertTrue(mainActivity.contains("MainPanelReadinessGate()"))
		assertTrue(mainActivity.contains("onSplashCompletelyDismissed()"))
		assertTrue(mainActivity.contains("delay(350L)"))
		assertTrue(mainActivity.contains("consumeIfReadyForNotificationPrompt()"))
		assertTrue(
			"onFirstStart must not invoke requestNotificationsPermission() directly",
			!mainActivity.contains("MangaPrefetchService.prefetchLast(this@MainActivity)\n\t\t\t\trequestNotificationsPermission()"),
		)
	}

	@Test
	fun `MainPanelReadinessGate blocks prompts until splash exits and main panel resumes`() {
		val gate = io.github.yomitsuapp.yomitsu.core.startup.MainPanelReadinessGate()
		gate.onSplashShown()
		gate.onMainPanelResumed()
		gate.requestNotificationPromptWhenReady()

		assertFalse("Must stay blocked while splash overlay is visible", gate.isMainPanelReadyForPrompts)
		assertFalse("Must not consume while splash is visible", gate.consumeIfReadyForNotificationPrompt())

		gate.onMainPanelPaused()
		gate.onSplashCompletelyDismissed()
		assertFalse("Must stay blocked while paused", gate.consumeIfReadyForNotificationPrompt())

		gate.onMainPanelResumed()
		assertTrue("Ready once splash dismissed and main panel resumed", gate.isMainPanelReadyForPrompts)
		assertTrue("First prompt after readiness must succeed", gate.consumeIfReadyForNotificationPrompt())
		assertFalse("Prompt must never fire twice per session", gate.consumeIfReadyForNotificationPrompt())
	}

	@Test
	fun `AppUpdateActivity includes Google Play Protect first-install note`() {
		val root = locateProjectRoot()
		val txt = File(root, "app/src/main/kotlin/io/github/yomitsuapp/yomitsu/settings/about/AppUpdateActivity.kt").readText()
		assertTrue(txt.contains("Google Play Protect"))
		assertTrue(txt.contains("Scan app"))
	}

	@Test
	fun `no legacy Telegram invite link remains in app resources or Kotlin sources`() {
		val root = locateProjectRoot()
		val expectedInvite = "https://t.me/+ZmskPRQo9RFmMTI1"
		val constants = File(root, "app/src/main/res/values/constants.xml").readText()
		assertTrue(constants.contains(expectedInvite))
		assertFalse(constants.contains("QL-ESawMITQ0M2I1"))
		val filesToCheck = listOf(
			"app/src/main/kotlin/io/github/yomitsuapp/yomitsu/settings/about/SponsorHubActivity.kt",
			"app/src/main/kotlin/io/github/yomitsuapp/yomitsu/discussion/ui/GlobalDiscussionActivity.kt",
			"app/src/main/kotlin/io/github/yomitsuapp/yomitsu/core/model/MediaWorld.kt",
		)
		for (rel in filesToCheck) {
			val text = File(root, rel).readText()
			assertFalse("Legacy invite still in $rel", text.contains("QL-ESawMITQ0M2I1"))
			assertTrue("Updated invite missing in $rel", text.contains(expectedInvite))
		}
	}
}
