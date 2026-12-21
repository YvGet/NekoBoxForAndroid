@file:Suppress("UnstableApiUsage")

plugins {
    id("com.android.application")
    id("kotlin-android")
    id("com.google.devtools.ksp")
    id("kotlin-parcelize")
}

setupApp()

android {
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }
    ksp {
        arg("room.incremental", "true")
        arg("room.schemaLocation", "$projectDir/schemas")
    }
    bundle {
        language {
            enableSplit = false
        }
    }
    buildFeatures {
        buildConfig = true
        viewBinding = true
        aidl = true
    }
    namespace = "io.nekohasekai.sagernet"
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    androidResources {
        generateLocaleConfig = true
    }
}

dependencies {

    implementation(fileTree("libs"))

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.core:core-ktx:1.13.0")
    implementation("androidx.recyclerview:recyclerview:1.3.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.fragment:fragment-ktx:1.5.6")
    implementation("androidx.browser:browser:1.5.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.navigation:navigation-fragment-ktx:2.6.0")
    implementation("androidx.navigation:navigation-ui-ktx:2.6.0")
    implementation("androidx.preference:preference-ktx:1.2.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.work:work-runtime-ktx:2.8.1")
    implementation("androidx.work:work-multiprocess:2.8.1")

    implementation("com.google.android.material:material:1.12.0")
    implementation("com.google.code.gson:gson:2.14.0")

    implementation("com.github.jenly1314:zxing-lite:2.1.1")
    implementation("com.blacksquircle.ui:editorkit:2.9.0")
    implementation("com.blacksquircle.ui:language-base:2.9.0")
    implementation("com.blacksquircle.ui:language-json:2.9.0")

    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    implementation("org.yaml:snakeyaml:2.4")
    implementation("com.github.daniel-stoneuk:material-about-library:3.2.0-rc01")
    implementation("com.jakewharton:process-phoenix:2.1.2")
    implementation("com.esotericsoftware:kryo:5.6.2")
    implementation("com.google.guava:guava:33.4.8-android")
    implementation("org.ini4j:ini4j:0.5.4")

    implementation("com.simplecityapps:recyclerview-fastscroll:2.0.1") {
        exclude(group = "androidx.recyclerview")
        exclude(group = "androidx.appcompat")
    }

    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    implementation("com.github.MatrixDev.Roomigrant:RoomigrantLib:0.3.4")
    ksp("com.github.MatrixDev.Roomigrant:RoomigrantCompiler:0.3.4")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.3")

    testImplementation("junit:junit:4.13.2")
    // Real org.json implementation for JVM unit tests (the Android stub throws).
    testImplementation("org.json:json:20240303")
}

// Temporary CI diagnostic: surface the real failure into lint.txt so the
// PR failure comment can show it. Remove once the P1 CI failure is fixed.
gradle.buildFinished {
    val out = File(layout.buildDirectory.get().asFile, "lint.txt")
    val sb = StringBuilder()
    val failure = this.failure
    if (failure != null) {
        sb.append("Error: build failure: ${failure.message}\n")
        var cause = failure.cause
        var depth = 0
        while (cause != null && depth < 6) {
            sb.append("Error: caused by: ${cause.javaClass.name}: ${cause.message}\n")
            cause = cause.cause
            depth++
        }
    } else {
        sb.append("Error: build finished without failure (diagnostic marker)\n")
    }
    val resultsDir = File(layout.buildDirectory.get().asFile, "test-results")
    if (!resultsDir.exists()) {
        sb.append("Error: no test-results directory\n")
    } else {
        resultsDir.walkTopDown().filter { it.extension == "xml" }.forEach { f ->
            val text = f.readText()
            val failures = Regex("""failures="(\d+)""").find(text)?.groupValues?.get(1) ?: "?"
            val errors = Regex("""errors="(\d+)""").find(text)?.groupValues?.get(1) ?: "?"
            sb.append("Error: ${f.name} failures=$failures errors=$errors\n")
            Regex("""<failure message="([^"]*)""").findAll(text).take(5).forEach { m ->
                sb.append("Error: failure: ${m.groupValues[1].take(300)}\n")
            }
            Regex("""<error message="([^"]*)""").findAll(text).take(5).forEach { m ->
                sb.append("Error: error: ${m.groupValues[1].take(300)}\n")
            }
        }
    }
    val lintReport = File(layout.buildDirectory.get().asFile, "reports/lint-results-ossDebug.txt")
    if (lintReport.exists()) {
        sb.append("Error: lint report tail:\n")
        lintReport.readLines().takeLast(15).forEach { sb.append("Error: $it\n") }
    } else {
        sb.append("Error: no lint report file\n")
    }
    out.writeText(sb.toString())
}
tasks.withType<Test>().configureEach {
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = true
        events("failed", "standardError")
    }
}
