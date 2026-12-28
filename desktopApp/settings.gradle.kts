pluginManagement {
	repositories {
		google()
		mavenCentral()
		gradlePluginPortal()
	}
}

dependencyResolutionManagement {
	repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
	repositories {
		google()
		mavenCentral()
		mavenLocal()
		maven { url = uri("https://jitpack.io") }
	}
}

rootProject.name = "yomitsu-desktop"

if (file("../../yomitsu-parsers").exists()) {
	includeBuild("../../yomitsu-parsers") {
		dependencySubstitution {
			substitute(module("io.github.yomitsuapp:yomitsu-parsers")).using(project(":"))
		}
	}
}
