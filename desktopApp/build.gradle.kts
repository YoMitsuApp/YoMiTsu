import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	kotlin("jvm") version "2.2.10"
	id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
	id("org.jetbrains.compose") version "1.9.3"
}

group = "io.github.yomitsuapp"
version = "5.3.5"

java {
	sourceCompatibility = JavaVersion.VERSION_17
	targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
	compilerOptions {
		jvmTarget.set(JvmTarget.JVM_17)
		freeCompilerArgs.addAll(
			"-opt-in=io.github.yomitsuapp.parsers.DirectParsersAccess",
			"-opt-in=io.github.yomitsuapp.parsers.InternalParsersApi",
		)
	}
}

dependencies {
	implementation(compose.desktop.currentOs)
	implementation(compose.material3)
	implementation(compose.foundation)
	implementation(compose.runtime)
	implementation(compose.animation)
	implementation(compose.ui)

	implementation("io.github.yomitsuapp:yomitsu-parsers:1.0")
	implementation("io.github.yomitsuapp:yomitsu-translate:1.0.0")
	implementation("io.github.yomitsuapp:yomitsu-ai:1.0.0")
	implementation("net.dankito.readability4j:readability4j:1.0.8")
	implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
	implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
	implementation("com.squareup.okhttp3:okhttp:5.1.0")
	implementation("org.json:json:20240303")

	testImplementation(kotlin("test"))
	testImplementation("junit:junit:4.13.2")
	testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}

tasks.register<JavaExec>("renderSnapshots") {
	group = "verification"
	description = "Renders headless Compose Desktop PNG snapshots via Skia ImageComposeScene."
	dependsOn(tasks.named("classes"))
	classpath = sourceSets["main"].runtimeClasspath
	mainClass.set("io.github.yomitsuapp.desktop.DesktopSnapshotRunnerKt")
	val outDir = providers.gradleProperty("snapshotDir")
		.orElse(layout.buildDirectory.dir("snapshots").map { it.asFile.absolutePath })
	args(outDir.get())
	systemProperty("java.awt.headless", "true")
}

compose.desktop {
	application {
		mainClass = "io.github.yomitsuapp.desktop.MainKt"
		jvmArgs += listOf("-Dapple.awt.application.appearance=system")

		nativeDistributions {
			targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
			packageName = "YoMiTsu"
			packageVersion = "5.3.5"
			description = "YoMiTsu — Unified Reader, Viewer & Tracker for Comics, Novels, Anime, Donghua & Drama"
			copyright = "Copyright (c) 2026 YoMiTsuApp"
			vendor = "YoMiTsuApp"

			modules(
				"java.net.http",
				"java.desktop",
				"java.logging",
				"java.naming",
				"java.sql",
				"jdk.crypto.ec",
				"jdk.unsupported",
			)

			linux {
				iconFile.set(project.file("src/main/resources/icons/yomitsu_digital_neko.png"))
				menuGroup = "Utility"
				appCategory = "Graphics;Viewer;Education"
				shortcut = true
			}
			windows {
				iconFile.set(project.file("src/main/resources/icons/yomitsu_digital_neko.ico"))
				menuGroup = "YoMiTsu"
				upgradeUuid = "8f44a21c-7e01-4a5b-b4f2-59316a8d00e1"
				shortcut = true
				dirChooser = true
			}
			macOS {
				iconFile.set(project.file("src/main/resources/icons/yomitsu_digital_neko.icns"))
				bundleID = "io.github.yomitsuapp.desktop"
				dockName = "YoMiTsu"
			}
		}
	}
}
