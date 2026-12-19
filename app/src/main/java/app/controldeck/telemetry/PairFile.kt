package app.controldeck.telemetry

import java.io.File

/**
 * Control Deck Link on the PC leaves the passphrase here over USB, so nobody has to type it on the
 * tablet. Only this app and adb can open the folder. The file is gone as soon as it has been read.
 */
object PairFile {
    private const val NAME = "pair.txt"

    /** The passphrase that is waiting, or null. Anything the game would not accept is dropped. */
    fun take(folder: File?): String? {
        val file = File(folder ?: return null, NAME)
        if (!file.isFile) return null
        val text = runCatching { if (file.length() <= 1024) file.readText().trim() else "" }.getOrDefault("")
        file.delete()
        return text.takeIf { it.length in 1..128 && it.all { c -> c in ' '..'~' } }
    }
}
