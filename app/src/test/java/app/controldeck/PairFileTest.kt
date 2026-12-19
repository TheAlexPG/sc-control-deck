package app.controldeck

import app.controldeck.telemetry.PairFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PairFileTest {
    @get:Rule val folder = TemporaryFolder()

    private fun leave(text: String): File = File(folder.root, "pair.txt").apply { writeText(text) }

    @Test fun readsOnceAndDeletes() {
        val file = leave("MySecret123\r\n")
        assertEquals("MySecret123", PairFile.take(folder.root))
        assertFalse(file.exists())
        assertNull(PairFile.take(folder.root))
    }

    @Test fun dropsWhatTheGameWouldNotAccept() {
        for (bad in listOf("", "   ", "фраза", "two\nlines", "x".repeat(129), "x".repeat(5000))) {
            val file = leave(bad)
            assertNull(PairFile.take(folder.root))
            assertFalse(file.exists())
        }
    }

    @Test fun noFolderIsFine() = assertNull(PairFile.take(null))
}
