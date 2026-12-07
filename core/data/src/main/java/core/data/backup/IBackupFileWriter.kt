package core.data.backup

import java.io.OutputStream
import java.time.Instant

/** Writes a Backup file of Rail's setup. */
interface IBackupFileWriter {
    /** Writes the Backup file to [output] and closes it. */
    fun write(output: OutputStream, createdAt: Instant)
}
