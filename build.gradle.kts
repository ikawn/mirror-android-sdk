buildscript {
    repositories { google(); mavenCentral() }
    dependencies {
        classpath("com.android.tools.build:gradle:8.11.0")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.1.20")
    }
}
apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")

configure<com.android.build.api.dsl.ApplicationExtension> {
    namespace = "com.ikawn.wardrobe"
    compileSdk = 36
    defaultConfig { minSdk = 26; targetSdk = 36; applicationId = "com.ikawn.wardrobe" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    "implementation"(files("Binary/mirror-android-1.0.0.aar"))
    "implementation"("io.livekit:livekit-android:2.25.3")
    "implementation"("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    "implementation"("com.squareup.okhttp3:okhttp:4.12.0")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}
