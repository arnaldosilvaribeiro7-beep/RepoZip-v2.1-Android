package com.repozip.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.repozip.app.model.ExtractedArchiveSummary
import com.repozip.app.model.ExtractedFileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

object ArchiveExtractor {

    suspend fun extractFromUri(
        context: Context,
        uri: Uri,
        preferredFormat: String?
    ): Result<ExtractedArchiveSummary> = withContext(Dispatchers.IO) {
        val fileName = resolveFileName(context, uri) ?: "arquivo.zip"
        val lower = fileName.lowercase()
        val format = when {
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> "TAR.GZ"
            lower.endsWith(".zip") -> "ZIP"
            lower.endsWith(".gz") -> "GZ"
            preferredFormat != null -> preferredFormat
            else -> "ZIP"
        }

        val tempArchiveFile = File(context.cacheDir, "temp_upload_${System.currentTimeMillis()}_$fileName")
        val extractDir = File(context.cacheDir, "extracted_${System.currentTimeMillis()}")
        extractDir.mkdirs()

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempArchiveFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IOException("Não foi possível ler o arquivo selecionado."))

            when (format) {
                "ZIP" -> extractZip(tempArchiveFile, extractDir)
                "TAR.GZ" -> extractTarGz(tempArchiveFile, extractDir)
                "GZ" -> extractSingleGz(tempArchiveFile, extractDir, fileName)
                else -> extractZip(tempArchiveFile, extractDir)
            }

            if (tempArchiveFile.exists()) {
                tempArchiveFile.delete()
            }

            val allFiles = collectFiles(extractDir)
            if (allFiles.isEmpty()) {
                extractDir.deleteRecursively()
                return@withContext Result.failure(IOException("O arquivo compactado está vazio."))
            }

            val normalizedEntries = normalizeEntries(extractDir, allFiles)
            val totalBytes = normalizedEntries.sumOf { it.sizeBytes }

            Result.success(
                ExtractedArchiveSummary(
                    archiveName = fileName,
                    archiveFormat = format,
                    extractDir = extractDir,
                    entries = normalizedEntries,
                    totalSizeBytes = totalBytes
                )
            )
        } catch (e: Exception) {
            if (tempArchiveFile.exists()) tempArchiveFile.delete()
            extractDir.deleteRecursively()
            Result.failure(IOException("Falha ao descompactar ($format): ${e.message ?: "formato inválido"}", e))
        }
    }

    private fun extractZip(archiveFile: File, targetDir: File) {
        val canonicalTarget = targetDir.canonicalPath
        ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(targetDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalTarget + File.separator) &&
                    outFile.canonicalPath != canonicalTarget
                ) {
                    throw IOException("Caminho inválido no ZIP: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun extractTarGz(archiveFile: File, targetDir: File) {
        GZIPInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
            extractTarStream(gzis, targetDir)
        }
    }

    private fun extractSingleGz(archiveFile: File, targetDir: File, originalName: String) {
        val innerName = originalName.removeSuffix(".gz").removeSuffix(".GZ")
            .ifBlank { "arquivo_descompactado.txt" }
        val outFile = File(targetDir, innerName)
        GZIPInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
            FileOutputStream(outFile).use { fos ->
                gzis.copyTo(fos)
            }
        }
    }

    private fun extractTarStream(input: InputStream, targetDir: File) {
        val canonicalTarget = targetDir.canonicalPath
        val header = ByteArray(512)
        while (true) {
            val read = readFully(input, header)
            if (read < 512 || header.all { it == 0.toByte() }) break

            val name = parseTarString(header, 0, 100)
            val prefix = parseTarString(header, 345, 155)
            val fullName = if (prefix.isNotEmpty()) "$prefix/$name" else name
            val sizeStr = parseTarString(header, 124, 12).trim()
            val fileSize = if (sizeStr.isNotEmpty()) sizeStr.toLong(8) else 0L
            val typeFlag = header[156].toInt().toChar()

            if (fullName.isNotEmpty() && typeFlag != 'x' && typeFlag != 'g') {
                val outFile = File(targetDir, fullName)
                if (!outFile.canonicalPath.startsWith(canonicalTarget + File.separator) &&
                    outFile.canonicalPath != canonicalTarget
                ) {
                    throw IOException("Caminho inválido no TAR: $fullName")
                }

                if (typeFlag == '5' || fullName.endsWith("/")) {
                    outFile.mkdirs()
                } else if (typeFlag == '0' || typeFlag == '\u0000') {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        copyExact(input, fos, fileSize)
                    }
                    val remainder = (512 - (fileSize % 512)) % 512
                    if (remainder > 0) skipExact(input, remainder)
                    continue
                }
            }

            if (fileSize > 0) {
                val totalToSkip = fileSize + ((512 - (fileSize % 512)) % 512)
                skipExact(input, totalToSkip)
            }
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val count = input.read(buffer, offset, buffer.size - offset)
            if (count == -1) break
            offset += count
        }
        return offset
    }

    private fun copyExact(input: InputStream, output: FileOutputStream, size: Long) {
        val buf = ByteArray(8192)
        var remaining = size
        while (remaining > 0) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val read = input.read(buf, 0, toRead)
            if (read == -1) break
            output.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun skipExact(input: InputStream, bytes: Long) {
        val buf = ByteArray(4096)
        var remaining = bytes
        while (remaining > 0) {
            val read = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
            if (read == -1) break
            remaining -= read
        }
    }

    private fun parseTarString(header: ByteArray, offset: Int, length: Int): String {
        var end = offset
        val limit = offset + length
        while (end < limit && header[end] != 0.toByte()) {
            end++
        }
        return String(header, offset, end - offset, Charsets.UTF_8)
    }

    private fun collectFiles(dir: File): List<File> {
        val result = mutableListOf<File>()
        dir.walkTopDown().forEach { f ->
            if (f.isFile && !f.name.startsWith("._") && !f.absolutePath.contains("__MACOSX")) {
                result.add(f)
            }
        }
        return result
    }

    private fun normalizeEntries(extractDir: File, files: List<File>): List<ExtractedFileEntry> {
        val rootPath = extractDir.absolutePath
        val rawPaths = files.map { f ->
            f.absolutePath.removePrefix(rootPath).trimStart(File.separatorChar).replace(File.separatorChar, '/')
        }

        val firstSegments = rawPaths.map { it.substringBefore('/') }.distinct()
        val hasSingleRootFolder = firstSegments.size == 1 && rawPaths.all { it.contains('/') }
        val prefixToStrip = if (hasSingleRootFolder) "${firstSegments.first()}/" else ""

        return files.zip(rawPaths).map { (file, rel) ->
            val cleanRel = if (prefixToStrip.isNotEmpty()) rel.removePrefix(prefixToStrip) else rel
            ExtractedFileEntry(
                relativePath = cleanRel,
                file = file,
                sizeBytes = file.length()
            )
        }.sortedBy { it.relativePath }
    }

    fun resolveFileName(context: Context, uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    return cursor.getString(nameIndex)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
