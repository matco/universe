plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
}

android {
	namespace = "name.matco.universe"
	compileSdk {
		version = release(37)
	}

	defaultConfig {
		applicationId = "name.matco.universe"
		minSdk = 35
		targetSdk = 37
		versionCode = 1
		versionName = "1.0"
	}

	buildTypes {
		debug {
			applicationIdSuffix = ".debug"
		}
		release {
		}
	}

	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_25
		targetCompatibility = JavaVersion.VERSION_25
	}

	buildFeatures {
		compose = true
	}

	testOptions {
		unitTests {
			isIncludeAndroidResources = true
			//let unmocked Android framework calls (such as android.util.Log) return defaults instead of throwing
			isReturnDefaultValues = true
		}
	}
}

kotlin {
	compilerOptions {
		jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
	}
}

java {
	toolchain {
		languageVersion.set(JavaLanguageVersion.of(25))
	}
}

dependencies {
	implementation(libs.kotlinx.coroutines.core)
	implementation(libs.androidx.core.ktx)
	implementation(libs.androidx.lifecycle.runtime.ktx)
	implementation(libs.androidx.lifecycle.viewmodel.compose)
	implementation(libs.androidx.activity.compose)
	implementation(platform(libs.androidx.compose.bom))
	implementation(libs.androidx.compose.ui)
	implementation(libs.androidx.compose.ui.graphics)
	implementation(libs.androidx.compose.material3)
	implementation(libs.androidx.compose.material.icons.extended)
	debugImplementation(libs.androidx.compose.ui.tooling)

	testImplementation(libs.junit)
	testImplementation(libs.robolectric)
}
