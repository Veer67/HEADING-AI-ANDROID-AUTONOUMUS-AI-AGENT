import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose") version "1.7.1"
    id("org.jetbrains.kotlin.plugin.compose")
}

group = "heading.ai.desktop"
version = "1.9.2"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")
    implementation("org.json:json:20240303")

    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "heading.desktop.MainKt"
        jvmArgs += listOf(
            "-Xms64m",
            "-Xmx512m",
            "-XX:+UseG1GC"
        )

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "heading-ai"
            packageVersion = "1.9.2"
            description = "HEADING AI Lightweight Desktop Assistant"
            vendor = "HEADING AI"
            copyright = "HEADING AI"

            // Minimal jlink runtime modules so the app stays lightweight for any laptop
            modules(
                "java.base",
                "java.desktop",
                "java.logging",
                "java.net.http",
                "java.prefs",
                "jdk.crypto.ec"
            )

            linux {
                iconFile.set(project.file("src/main/resources/icon.png"))
                debMaintainer = "veerff7766@gmail.com"
                menuGroup = "Utility;Development"
                shortcut = true
            }
        }
    }
}
