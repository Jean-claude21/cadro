import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile

plugins { alias(libs.plugins.android.library) }

/** Small Vosk models (Apache 2.0). Not in the repository: fetched once, and checked. */
val models = mapOf(
    "fr" to Triple("vosk-model-small-fr-0.22", "https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip", "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad"),
    "en" to Triple("vosk-model-small-en-us-0.15", "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip", "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"),
)
val cache = rootProject.layout.projectDirectory.dir("models").asFile
val assets = layout.projectDirectory.dir("src/main/assets").asFile

val voiceModels = tasks.register("voiceModels") {
    group = "build"
    description = "Downloads the voice models, checks them and puts them in the app."
    outputs.dir(assets)
    val wanted = models
    val from = cache
    val to = assets
    doLast {
        wanted.forEach { (language, model) ->
            val (name, url, hash) = model
            val target = File(to, "voice-$language")
            if (File(target, "am/final.mdl").exists()) return@forEach
            val zip = File(from, "$name.zip")
            if (!zip.exists()) { from.mkdirs(); URI(url).toURL().openStream().use { input -> zip.outputStream().use { input.copyTo(it) } } }
            val found = MessageDigest.getInstance("SHA-256").let { digest -> zip.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; digest.update(b, 0, n) } }; digest.digest().joinToString("") { "%02x".format(it) } }
            if (found != hash) { zip.delete(); error("$name: unexpected content ($found)") }
            ZipFile(zip).use { archive ->
                archive.entries().asSequence().filter { !it.isDirectory }.forEach { entry ->
                    val file = File(target, entry.name.substringAfter('/'))
                    check(file.canonicalPath.startsWith(target.canonicalPath))
                    file.parentFile.mkdirs()
                    archive.getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it) } }
                }
            }
        }
    }
}
android { defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"; consumerProguardFiles("consumer-rules.pro") } }
tasks.named("preBuild") { dependsOn(voiceModels) }
dependencies {
    api(project(":packages:domain"))
    api(libs.coroutines.android)
    implementation(libs.vosk)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.rules)
    androidTestImplementation(libs.test.ext)
}
