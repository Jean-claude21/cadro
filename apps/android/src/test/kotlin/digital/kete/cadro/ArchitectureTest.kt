package digital.kete.cadro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Keeps the constitution true: tools stay in their package, features ignore each other, no text in code. */
class ArchitectureTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
    private val sources = listOf("packages", "apps").flatMap { File(root, it).walk().filter { f -> f.extension == "kt" && "/build/" !in f.invariantSeparatorsPath }.toList() }
    private val File.where get() = relativeTo(root).invariantSeparatorsPath
    private fun File.imports() = readLines().filter { it.startsWith("import ") }.map { it.removePrefix("import ") }

    private fun offenders(broken: (File, String) -> Boolean) = sources.filter { "/main/" in it.where }.flatMap { f -> f.imports().filter { broken(f, it) }.map { "${f.where}: $it" } }

    @Test fun sourcesAreFound() = assertTrue(sources.size > 10)

    @Test fun domainIsPure() = assertEquals(emptyList<String>(), offenders { f, i -> f.where.startsWith("packages/domain") && (i.startsWith("android") || i.startsWith("org.vosk")) })

    @Test fun eachToolStaysInItsPackage() {
        val homes = mapOf("androidx.camera." to "packages/camera", "org.vosk." to "packages/voice", "androidx.media3." to "packages/media", "androidx.room." to "packages/storage", "com.google.mlkit." to "packages/vision")
        assertEquals(emptyList<String>(), offenders { f, i -> homes.any { (tool, home) -> i.startsWith(tool) && !f.where.startsWith(home) } })
    }

    /** One door to the network: whoever wants to know what leaves the phone reads one package. */
    @Test fun onlyTheLinkUsesTheNetwork() = assertEquals(emptyList<String>(), offenders { f, i -> !f.where.startsWith("packages/link") && (i.startsWith("java.net.") || i.startsWith("javax.net.") || i.startsWith("okhttp3.") || i.startsWith("android.webkit.")) })

    @Test fun featuresIgnoreEachOther() {
        val feature = Regex("features[./]([a-z]+)[./]")
        assertEquals(emptyList<String>(), offenders { f, i -> feature.find(f.where)?.groupValues?.get(1)?.let { own -> feature.find(i)?.groupValues?.get(1)?.let { it != own } } ?: false })
    }

    @Test fun visibleTextLivesInResources() {
        val text = Regex("""\b(Text|Action|Heading|Quiet|Item|Message|Tag)\(\s*"[^"$]*\p{L}{2}""")
        assertEquals(emptyList<String>(), sources.filter { "/main/" in it.where }.filter { text.containsMatchIn(it.readText()) }.map { it.where })
    }

    @Test fun noTopicInTheCode() {
        val topic = Regex("""\b(cooking|recipe|sport|travel|tutorial|cuisine|recette|voyage)\b""", RegexOption.IGNORE_CASE)
        assertEquals(emptyList<String>(), sources.filter { "/main/" in it.where }.filter { topic.containsMatchIn(it.readText()) }.map { it.where })
    }
}
