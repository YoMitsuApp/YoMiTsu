plugins {
	kotlin("multiplatform") version "2.2.10"
	id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
	id("org.jetbrains.compose") version "1.9.3"
}

group = "io.github.yomitsuapp"
version = "5.4.1"

kotlin {
	listOf(
		iosArm64(),
		iosSimulatorArm64(),
	).forEach { target ->
		target.binaries.framework {
			baseName = "YoMiTsuShared"
			isStatic = true
		}
	}

	sourceSets {
		commonMain.dependencies {
			implementation(compose.runtime)
			implementation(compose.foundation)
			implementation(compose.material3)
			implementation(compose.animation)
			implementation(compose.ui)
			implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
			implementation("io.github.yomitsuapp:yomitsu-parsers-kmp:5.3.0")
		}
	}
}
