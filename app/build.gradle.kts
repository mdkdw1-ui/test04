plugins {
id("com.android.application")
id("org.jetbrains.kotlin.android")
}

// 고정 서명 키: GitHub Secrets(KEYSTORE_BASE64 등)가 있으면 그 키로 서명해
// 덮어쓰기 업데이트가 가능하게 하고, 없으면 디버그 키로 폴백합니다.
// 버전은 0.01씩 올립니다 (1.00 -> 1.01 ...), versionCode도 함께 1씩 올립니다.
val ksFile = file(System.getenv("KEYSTORE_PATH") ?: "release.keystore")
val ksPassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
val ksAlias = System.getenv("KEY_ALIAS") ?: ""
val ksKeyPassword = System.getenv("KEY_PASSWORD") ?: ""
val hasKeystore = ksFile.exists()

android {
namespace = "com.dsa.test04"
compileSdk = 35

defaultConfig {
applicationId = "com.dsa.test04"
minSdk = 26
targetSdk = 35
versionCode = 112
versionName = "1.12"
}

signingConfigs {
if (hasKeystore) {
create("release") {
storeFile = ksFile
storePassword = ksPassword
storeType = "PKCS12"
keyAlias = ksAlias
keyPassword = ksKeyPassword
}
}
}

buildTypes {
debug {
if (hasKeystore) {
signingConfig = signingConfigs.getByName("release")
}
}
release {
if (hasKeystore) {
signingConfig = signingConfigs.getByName("release")
}
}
}

buildFeatures {
viewBinding = true
}

testOptions {
unitTests.isReturnDefaultValues = true
}

sourceSets {
getByName("test") {
resources.srcDir("src/main/assets")
}
}

compileOptions {
sourceCompatibility = JavaVersion.VERSION_17
targetCompatibility = JavaVersion.VERSION_17
}

kotlinOptions {
jvmTarget = "17"
}
}

dependencies {
implementation("androidx.core:core-ktx:1.13.1")
implementation("androidx.appcompat:appcompat:1.7.0")
implementation("com.google.android.material:material:1.12.0")

implementation("androidx.camera:camera-core:1.3.4")
implementation("androidx.camera:camera-camera2:1.3.4")
implementation("androidx.camera:camera-lifecycle:1.3.4")
implementation("androidx.camera:camera-view:1.3.4")

testImplementation("junit:junit:4.13.2")
}

// 워크플로우(.github/workflows)는 수정하지 않고, 기존 CI의 assembleDebug가
// 단위 테스트까지 함께 실행하도록 태스크를 연결한다.
tasks.configureEach {
if (name == "assembleDebug") {
dependsOn("testDebugUnitTest")
}
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
testLogging {
events("passed", "failed", "skipped")
exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}
}
