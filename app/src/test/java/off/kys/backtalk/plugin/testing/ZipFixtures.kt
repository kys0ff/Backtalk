package off.kys.backtalk.plugin.testing

import off.kys.backtalk.plugin.engine.LuaCoercion
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** An archive the way a plugin author would send one: file names and their text. */
fun zipOf(vararg entries: Pair<String, String>): ByteArray =
    zipOfBytes(*entries.map { (name, text) -> name to text.toByteArray() }.toTypedArray())

fun zipOfBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
    val buffer = ByteArrayOutputStream()
    ZipOutputStream(buffer.buffered()).use { zip ->
        entries.forEach { (name, bytes) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return buffer.toByteArray()
}

private const val LOCAL_HEADER = 0x04034b50
private const val CENTRAL_HEADER = 0x02014b50
private const val ARCHIVE_END = 0x06054b50
private const val DOS_DATE = 33
private const val LOCAL_HEADER_BYTES = 30

/**
 * An archive laid out by hand, storing rather than packing every file, for the shapes no honest writer
 * produces: [ZipOutputStream] refuses to write the same name twice, but an archive somebody else built
 * can still carry it, and that is a case the unpacker has to survive.
 */
fun zipOfRaw(vararg entries: Pair<String, String>): ByteArray {
    val files = ByteArrayOutputStream()
    val directory = ByteArrayOutputStream()
    var offset = 0

    entries.forEach { (name, text) ->
        val bytes = text.toByteArray()
        val crc = CRC32().apply { update(bytes) }.value.toInt()

        files.writeFields(
            4 to LOCAL_HEADER, 2 to 20, 2 to 0, 2 to ZipEntry.STORED, 2 to 0, 2 to DOS_DATE,
            4 to crc, 4 to bytes.size, 4 to bytes.size, 2 to name.length, 2 to 0
        )
        files.write(name.toByteArray())
        files.write(bytes)

        directory.writeFields(
            4 to CENTRAL_HEADER, 2 to 20, 2 to 20, 2 to 0, 2 to ZipEntry.STORED, 2 to 0, 2 to DOS_DATE,
            4 to crc, 4 to bytes.size, 4 to bytes.size, 2 to name.length, 2 to 0, 2 to 0, 2 to 0,
            2 to 0, 4 to 0, 4 to offset
        )
        directory.write(name.toByteArray())

        offset += LOCAL_HEADER_BYTES + name.length + bytes.size
    }

    val index = directory.toByteArray()
    files.write(index)
    files.writeFields(
        4 to ARCHIVE_END, 2 to 0, 2 to 0, 2 to entries.size, 2 to entries.size,
        4 to index.size, 4 to offset, 2 to 0
    )
    return files.toByteArray()
}

/** Each field as `bytes to value`, little-endian, which is the only order an archive is written in. */
private fun ByteArrayOutputStream.writeFields(vararg fields: Pair<Int, Int>) {
    fields.forEach { (bytes, value) ->
        repeat(bytes) { shift -> write(value shr (8 * shift) and 0xFF) }
    }
}

/** The files of a package that draws both of its entries, as text. */
fun manifestReturning(pluginId: String, entries: String) = """
    return {
      id = "$pluginId", title = "My modes", apiVersion = ${LuaCoercion.API_VERSION},
      entries = { feed = { module = "feed", handler = "build" },
                  detail = { module = "detail", handler = "build" } },
      $entries
    }
"""
