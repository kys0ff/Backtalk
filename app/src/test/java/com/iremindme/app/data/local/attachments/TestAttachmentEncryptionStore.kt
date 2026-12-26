package com.iremindme.app.data.local.attachments

import com.iremindme.app.util.HashUtils
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

class TestAttachmentEncryptionStore : AttachmentEncryptionStore {
    override fun encryptFile(source: File, destination: File) {
        source.copyTo(destination)
    }

    override fun copyPlaintextToOutput(file: File, output: OutputStream) {
        FileInputStream(file).use { it.copyTo(output) }
    }

    override fun calculatePlaintextSha256(file: File): String =
        HashUtils.calculateSha256(FileInputStream(file))
}
