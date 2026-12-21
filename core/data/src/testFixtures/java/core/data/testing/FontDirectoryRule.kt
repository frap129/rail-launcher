package core.data.testing

import java.io.File
import java.nio.file.Files
import org.junit.rules.ExternalResource

/** Creates a fresh temporary directory for font fixture files before each test and deletes it after. */
class FontDirectoryRule : ExternalResource() {
    lateinit var directory: File
        private set

    override fun before() {
        directory = Files.createTempDirectory("rail-font-test-").toFile()
    }

    override fun after() {
        directory.deleteRecursively()
    }
}
