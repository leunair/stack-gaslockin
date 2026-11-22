package com.jpkm.gaslockin.data

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

sealed class PreparedMaterial {
    abstract val displayName: String
    abstract val kind: String

    data class BinaryInline(
        override val displayName: String,
        override val kind: String,
        val mimeType: String,
        val bytes: ByteArray
    ) : PreparedMaterial()

    data class ExtractedText(
        override val displayName: String,
        override val kind: String,
        val text: String
    ) : PreparedMaterial()
}

object DocumentExtractor {
    const val MAX_INLINE_BYTES = 18 * 1024 * 1024L
    private const val MAX_TEXT_CHARS = 120_000

    private val SLIDE_PATH_REGEX = Regex("""^ppt/slides/slide(\d+)\.xml$""")
    private val TEXT_TAG_REGEX = Regex("""<a:t[^>]*>(.*?)</a:t>""", RegexOption.DOT_MATCHES_ALL)

    fun prepareMaterial(material: MaterialEntity): PreparedMaterial {
        val file = File(material.localFilePath)
        if (!file.exists()) {
            throw IOException("File '${material.displayName}' is missing on your phone. Please remove and re-add it.")
        }

        val lowerName = material.displayName.lowercase()
        val mime = material.mimeType.lowercase()

        if (mime == "application/vnd.ms-powerpoint" || lowerName.endsWith(".ppt")) {
            throw IOException(
                "Legacy .ppt files ('${material.displayName}') cannot be parsed directly. Please export it to PDF or .pptx first."
            )
        }

        if (mime == "application/vnd.openxmlformats-officedocument.presentationml.presentation" ||
            lowerName.endsWith(".pptx")
        ) {
            val extracted = file.inputStream().use { extractPptxText(it) }
            if (extracted.isBlank()) {
                throw IOException(
                    "Could not find readable slide text inside '${material.displayName}'. Try exporting it to PDF instead."
                )
            }
            return PreparedMaterial.ExtractedText(
                displayName = material.displayName,
                kind = material.kind,
                text = extracted.take(MAX_TEXT_CHARS)
            )
        }

        if (mime.startsWith("text/") || lowerName.endsWith(".txt")) {
            val text = file.readText(Charsets.UTF_8).trim()
            if (text.isBlank()) {
                throw IOException("Text file '${material.displayName}' is empty.")
            }
            return PreparedMaterial.ExtractedText(
                displayName = material.displayName,
                kind = material.kind,
                text = text.take(MAX_TEXT_CHARS)
            )
        }

        if (file.length() > MAX_INLINE_BYTES) {
            throw IOException(
                "'${material.displayName}' is larger than 18 MB, which exceeds the free-tier upload limit. Please split or compress the PDF."
            )
        }

        val normalizedMime = when {
            mime == "application/pdf" || lowerName.endsWith(".pdf") -> "application/pdf"
            mime.startsWith("image/") -> mime
            lowerName.endsWith(".png") -> "image/png"
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") -> "image/jpeg"
            lowerName.endsWith(".webp") -> "image/webp"
            else -> throw IOException(
                "Unsupported file format for '${material.displayName}'. Please use PDF, .pptx, .txt, or images."
            )
        }

        return PreparedMaterial.BinaryInline(
            displayName = material.displayName,
            kind = material.kind,
            mimeType = normalizedMime,
            bytes = file.readBytes()
        )
    }

    fun extractPptxText(inputStream: InputStream): String {
        val slides = mutableListOf<Pair<Int, String>>()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val match = SLIDE_PATH_REGEX.matchEntire(entry.name)
                if (!entry.isDirectory && match != null) {
                    val slideNumber = match.groupValues[1].toIntOrNull() ?: 0
                    val xmlBytes = zip.readBytes()
                    val xml = xmlBytes.toString(Charsets.UTF_8)
                    val runs = TEXT_TAG_REGEX.findAll(xml)
                        .map { decodeXmlEntities(it.groupValues[1]).trim() }
                        .filter { it.isNotEmpty() }
                        .toList()
                    if (runs.isNotEmpty()) {
                        slides.add(slideNumber to runs.joinToString(" "))
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (slides.isEmpty()) return ""
        return slides.sortedBy { it.first }
            .joinToString("\n\n") { (num, body) -> "--- Slide $num ---\n$body" }
    }

    fun extractPptxText(bytes: ByteArray): String = extractPptxText(ByteArrayInputStream(bytes))

    private fun decodeXmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
    }
}
