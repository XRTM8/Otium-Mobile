import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
}

val desktopVersion = "5.1.6"

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared-design"))
    implementation(project(":shared-protocol"))
    implementation(project(":shared-core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.pdfbox.jvm)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)
    implementation(libs.sqlite.jdbc)
    implementation(libs.bcpkix)
    implementation(libs.okhttp)
    implementation(libs.jna)

    testImplementation(libs.junit)
}

val generateVersionProps = tasks.register("generateVersionProps") {
    val outputDir = layout.buildDirectory.dir("generated/resources/version")
    val versionStr = desktopVersion
    outputs.dir(outputDir)
    doLast {
        val dir = outputDir.get().asFile
        dir.mkdirs()
        dir.resolve("version.properties").writeText("version=$versionStr\n")
    }
}

sourceSets {
    main {
        resources.srcDir(generateVersionProps)
    }
}

compose.desktop {
    application {
        mainClass = "com.otium.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "Otium Desktop"
            packageVersion = desktopVersion
            description = "Otium Sovereign Document Reader for Desktop"
            vendor = "XRTM8"

            modules(
                "java.desktop",
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.prefs",
                "java.security.jgss",
                "java.sql",
                "jdk.unsupported"
            )

            windows {
                menu = true
                menuGroup = "Otium"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "9a7e4f2c-8b13-4d6e-a21c-3f8b5e1d9c40"
                dirChooser = true
                iconFile.set(project.file("src/main/resources/icons/otium.ico"))
            }
            fileAssociation(
                mimeType = "application/pdf",
                extension = "pdf",
                description = "PDF Document"
            )
        }
    }
}
