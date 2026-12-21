package core.data.files

import java.io.OutputStream

/** Writes an exported file to Downloads, leaving no entry behind when writing fails. */
interface IDownloadsFileWriter {
    /**
     * Writes the file [writeContent] produces to Downloads as a pending entry named from [spec],
     * marks it complete and returns it, or returns null when it could not be written.
     */
    fun write(spec: DownloadsFileSpec, writeContent: (OutputStream) -> Unit): ExportedFile?
}
