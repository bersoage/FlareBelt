plugins { kotlin("jvm") version "2.0.20" }
repositories { google(); mavenCentral() }
dependencies {
    implementation("com.hierynomus:smbj:0.13.0")
    implementation("com.rapid7.client:dcerpc:0.12.1") { exclude(group = "org.bouncycastle", module = "bcprov-jdk15on") }
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("androidx.room:room-common:2.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.6.4") { isTransitive = false }
    implementation("org.json:json:20231013")
    testImplementation(kotlin("test-junit"))
    testImplementation("com.google.zxing:core:3.5.3")
    testImplementation("com.google.zxing:javase:3.5.3")
}
sourceSets["main"].kotlin.srcDir("../../app/src/main/java/app/flarebelt/scan")
sourceSets["main"].kotlin.include("**/Fingerprint.kt", "**/Fs.kt", "**/LocalFs.kt", "**/SmbFs.kt", "**/NameParser.kt", "**/Items.kt", "**/Match.kt", "**/Engine.kt", "**/Sort.kt", "**/Watched.kt", "**/StreamServer.kt", "**/Tech.kt", "**/Marks.kt", "**/Soon.kt", "**/Sagas.kt", "**/Explore.kt", "**/Nest.kt", "**/Subs.kt", "**/Folders.kt", "**/Search.kt", "**/SubsOrder.kt", "**/Hevc.kt", "**/OsHash.kt", "**/I18nStub.kt")
sourceSets["main"].kotlin.srcDir("../../app/src/main/java/app/flarebelt/data")
sourceSets["main"].kotlin.include("**/Rows.kt")

tasks.test { useJUnit(); testLogging { events("passed","failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
sourceSets["main"].kotlin.srcDir("../../app/src/main/java/app/flarebelt/play")
sourceSets["main"].kotlin.exclude("**/Player.kt")
sourceSets["main"].kotlin.srcDir("../../app/src/main/java/app/flarebelt/simkl")
sourceSets["main"].kotlin.include("**/SimklSync.kt")
sourceSets["main"].kotlin.srcDir("../../app/src/main/java/app/flarebelt/util")
sourceSets["main"].kotlin.include("**/Qr.kt")
sourceSets["main"].kotlin.srcDir("../../app/src/main/java/app/flarebelt/tmdb")
sourceSets["main"].kotlin.include("**/TmdbLang.kt")
