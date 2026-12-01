plugins { id("org.jetbrains.kotlin.jvm") }
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    compileOnly("org.json:json:20240303") // provided by the Android platform at runtime
    compileOnly("com.microsoft.onnxruntime:onnxruntime:1.32.0") // app ships onnxruntime-android
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
    testImplementation("org.json:json:20240303")
    testImplementation(kotlin("test"))
}
tasks.test { useJUnitPlatform() }
