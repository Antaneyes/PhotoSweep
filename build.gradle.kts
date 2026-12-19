plugins {
    id("com.android.application") version "9.4.0" apply false
    // AGP 9 ya incluye Kotlin; esta línea solo fija la versión, no se aplica en :app.
    id("org.jetbrains.kotlin.android") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
}
