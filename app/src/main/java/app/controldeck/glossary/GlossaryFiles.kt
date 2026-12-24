package app.controldeck.glossary

import android.content.Context
import android.os.Environment
import app.controldeck.text.GameGlossary
import java.io.File

/**
 * Finds the game's own localization on the tablet.
 *
 * Control Deck Link (or a file manager) can place the English reference and
 * the wanted global.ini in the app's external files folder. A user who copied
 * a whole Star Citizen Localization tree to Downloads can also be detected
 * there. If nothing is found the Link screen offers the system file picker;
 * the chosen pair is copied into the app's private files and reused on every
 * launch without asking again.
 */
object GlossaryFiles {
    const val ENGLISH = "global-en.ini"
    const val LOCALIZED = "global-localized.ini"
    private const val MAX_FILE = 32 * 1024 * 1024
    private const val MIN_FILE = 1024

    data class Loaded(val glossary: GameGlossary, val label: String, val file: File)

    fun loadAutomatic(context: Context, languageTag: String): Loaded? {
        val pair = findPair(context, languageTag) ?: return null
        val (en, localized) = pair
        val loaded = parseFiles(en, localized) ?: return null
        // The app-folder transfer names are global-localized.ini / global.ini;
        // don't show the generic parent folder name ("files") in the status line.
        val label = if (localized.name.equals(LOCALIZED, ignoreCase = true) || localized.name.equals("global.ini", ignoreCase = true)) {
            "global.ini"
        } else localized.parentFile?.name?.takeIf { it.isNotBlank() } ?: localized.name
        return Loaded(loaded, label, localized)
    }

    fun parseFiles(english: File, localized: File): GameGlossary? {
        val enText = readText(english) ?: return null
        val locText = readText(localized) ?: return null
        if (enText == locText) return null
        val glossary = GameGlossary.parse(enText, locText)
        return glossary.takeIf { it.size > 0 }
    }

    fun readText(file: File): String? {
        if (!file.isFile || file.length() !in MIN_FILE..MAX_FILE) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    /** The reference file from a previous selection or a Link transfer. */
    fun cachedEnglish(context: Context): File? =
        listOfNotNull(File(context.filesDir, ENGLISH), outbox(context)?.let { File(it, ENGLISH) })
            .firstOrNull { it.isFile && it.length() in MIN_FILE..MAX_FILE }
            ?.takeIf { readText(it) != null }

    /** Save a manually chosen pair so it is picked up automatically next time. */
    fun save(context: Context, english: ByteArray, localized: ByteArray): GameGlossary? {
        if (english.size !in MIN_FILE..MAX_FILE || localized.size !in MIN_FILE..MAX_FILE) return null
        val dir = context.filesDir
        runCatching {
            File(dir, ENGLISH).writeBytes(english)
            File(dir, LOCALIZED).writeBytes(localized)
        }.onFailure { return null }
        return parseFiles(File(dir, ENGLISH), File(dir, LOCALIZED))
    }

    fun clear(context: Context) {
        listOf(context.filesDir, outbox(context), external(context)).filterNotNull().forEach { dir ->
            listOf(ENGLISH, LOCALIZED).forEach { runCatching { File(dir, it).delete() }.getOrNull() }
        }
    }

    private fun outbox(context: Context): File? = runCatching { context.getExternalFilesDir(null) }.getOrNull()
    private fun external(context: Context): File? = runCatching { context.getExternalFilesDir("GameLocalization") }.getOrNull()

    private fun findPair(context: Context, languageTag: String): Pair<File, File>? {
        // 1. Files placed for this app (Link over adb or a previous manual choice).
        val ownDirs = listOfNotNull(context.filesDir, outbox(context), external(context))
        for (dir in ownDirs) {
            val en = File(dir, ENGLISH)
            val localized = File(dir, LOCALIZED)
            if (readText(en) != null && readText(localized) != null) return en to localized
        }

        // 2. A Star Citizen Localization tree copied to tablet storage.
        val roots = listOfNotNull(
            runCatching { Environment.getExternalStorageDirectory() }.getOrNull(),
            runCatching { context.getExternalFilesDir(null) }.getOrNull()?.parentFile?.parentFile?.parentFile?.parentFile,
        ).distinct()
        val suffixes = listOf(
            "StarCitizen/LIVE/data/Localization",
            "StarCitizen/PTU/data/Localization",
            "StarCitizen/LIVE/data/localization",
            "StarCitizen/PTU/data/localization",
            "StarCitizen/Local/LIVE/data/Localization",
            "StarCitizen/data/Localization",
        )
        for (root in roots) for (suffix in suffixes) {
            val base = File(root, suffix)
            val english = File(base, "english/global.ini")
            if (readText(english) == null) continue
            val wanted = localizedDirs(base, languageTag)
            for (dir in wanted) {
                val localized = File(dir, "global.ini")
                if (readText(localized) != null) return english to localized
            }
        }
        return null
    }

    private fun localizedDirs(base: File, tag: String): List<File> {
        val dirs = runCatching { base.listFiles { f -> f.isDirectory }?.toList() }.getOrNull() ?: return emptyList()
        return when (tag.lowercase().substringBefore('-')) {
            "ru" -> dirs.filter { it.name.lowercase().let { n -> n == "ru" || n.startsWith("russian") || n.startsWith("russ") || n.startsWith("ru_") } }
            "uk" -> dirs.filter { it.name.lowercase().let { n -> n == "uk" || n.startsWith("ukrain") || n.startsWith("uk_") } }
            "en" -> dirs.filter { it.name.equals("english", ignoreCase = true) }
            else -> dirs.filter { it.name.lowercase().startsWith(tag.lowercase()) }
        }
    }
}
