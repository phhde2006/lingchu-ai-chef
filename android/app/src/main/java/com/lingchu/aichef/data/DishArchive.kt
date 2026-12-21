package com.lingchu.aichef.data

import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** User-initiated export. Never follow a stored path outside our gallery or export conversation ids. */
object DishArchive {
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    fun photo(directory: File, path: String): File? {
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return null
        return file.takeIf { it.parentFile == directory.canonicalFile && it.extension == "jpg" && it.isFile }
    }

    fun write(records: List<CookedDishRecord>, directory: File, output: OutputStream): Int {
        var missing = 0
        ZipOutputStream(output.buffered()).use { zip ->
            val copies = records.mapIndexed { i, record ->
                val photoPath = record.photoPath?.let { path ->
                    val file = photo(directory, path)
                    if (file == null) {
                        missing++
                        null
                    } else {
                        val name = "photos/" + (i + 1) + ".jpg"
                        zip.putNextEntry(ZipEntry(name))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                        name
                    }
                }
                record.copy(photoPath = photoPath, chatSessionId = null)
            }
            zip.putNextEntry(ZipEntry("recipes.json"))
            zip.write(json.encodeToString(copies).toByteArray())
            zip.closeEntry()
        }
        return missing
    }
}
