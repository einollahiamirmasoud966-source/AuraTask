package com.auratask.app

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

// --- Shared Rich Text Model (Word + PowerPoint) ---

data class DocRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val colorHex: Long? = null, // ARGB
    val sizeSp: Float? = null,
)

sealed interface DocBlock {
    data class Paragraph(
        val runs: List<DocRun>,
        val headingLevel: Int = 0, // 0=body, 1..6=heading
        val isBullet: Boolean = false,
        val listLevel: Int = 0,
        val isRtl: Boolean = false,
        val centered: Boolean = false,
    ) : DocBlock {
        val plainText: String get() = runs.joinToString("") { it.text }
    }

    data class Table(
        val rows: List<List<String>>,
    ) : DocBlock

    data class Image(
        val bytes: ByteArray,
        val name: String,
    ) : DocBlock {
        override fun equals(other: Any?): Boolean =
            other is Image && name == other.name && bytes.contentEquals(other.bytes)
        override fun hashCode(): Int = 31 * name.hashCode() + bytes.contentHashCode()
    }

    data object PageBreak : DocBlock
}

data class ParsedDocument(
    val blocks: List<DocBlock>,
    val truncated: Boolean = false,
)

data class SlideElement(
    val isTitle: Boolean = false,
    val paragraphs: List<DocBlock.Paragraph> = emptyList(),
    val table: DocBlock.Table? = null,
    val imageBytes: ByteArray? = null,
    val imageName: String = "",
)

data class ParsedSlide(
    val index: Int, // 1-based
    val backgroundArgb: Long? = null,
    val elements: List<SlideElement> = emptyList(),
    val notes: String = "",
)

data class ParsedPresentation(
    val slides: List<ParsedSlide>,
    val aspectRatio: Float = 16f / 9f, // width / height
)

object DocumentParsers {
    private const val MAX_ENTRY_BYTES = 20 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    private const val MAX_TOTAL_IMAGE_BYTES = 24 * 1024 * 1024
    private const val MAX_BLOCKS = 6000
    private const val MAX_TEXT_FILE_BYTES = 2 * 1024 * 1024

    private fun localName(raw: String?): String = raw?.substringAfter(':') ?: ""

    private fun attr(parser: XmlPullParser, local: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (localName(parser.getAttributeName(i)) == local) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private fun newParser(bytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        return parser
    }

    private fun readZipEntryBounded(zip: ZipFile, entry: ZipEntry, maxBytes: Int): ByteArray? {
        if (entry.size > maxBytes) return null
        return zip.getInputStream(entry).use { readBounded(it, maxBytes) }
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun parseHexColor(hex: String?): Long? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#").lowercase(Locale.ROOT)
        if (clean == "auto" || clean.length != 6) return null
        val rgb = clean.toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }

    private fun resolveZipPath(baseDir: String, target: String): String {
        val clean = target.replace('\\', '/')
        if (clean.startsWith("/")) return clean.removePrefix("/")
        val parts = (baseDir.split('/') + clean.split('/')).filter { it.isNotEmpty() && it != "." }
        val resolved = mutableListOf<String>()
        for (p in parts) {
            if (p == "..") {
                if (resolved.isNotEmpty()) resolved.removeAt(resolved.lastIndex)
            } else {
                resolved.add(p)
            }
        }
        return resolved.joinToString("/")
    }

    private fun parseRels(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        runCatching {
            val p = newParser(bytes)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && localName(p.name) == "Relationship") {
                    val id = attr(p, "Id")
                    val target = attr(p, "Target")
                    val mode = attr(p, "TargetMode")
                    if (!id.isNullOrEmpty() && !target.isNullOrEmpty() && mode != "External") {
                        map[id] = target
                    }
                }
                ev = p.next()
            }
        }
        return map
    }

    fun readTextFile(file: File): Pair<String, Boolean> {
        val bytes = file.inputStream().use { readBounded(it, MAX_TEXT_FILE_BYTES) }
        if (bytes == null) {
            val chunk = ByteArray(MAX_TEXT_FILE_BYTES)
            val n = file.inputStream().use { it.read(chunk) }.coerceAtLeast(0)
            return decodeText(chunk.copyOf(n)) to true
        }
        return decodeText(bytes) to false
    }

    private fun decodeText(bytes: ByteArray): String {
        val s = String(bytes, Charsets.UTF_8)
        return s.removePrefix("\uFEFF")
    }

    // ==================== DOCX ====================

    fun parseDocx(file: File): ParsedDocument {
        ZipFile(file).use { zip ->
            val docEntry = zip.getEntry("word/document.xml")
                ?: throw IllegalArgumentException("Missing word/document.xml")
            val docBytes = readZipEntryBounded(zip, docEntry, MAX_ENTRY_BYTES)
                ?: throw IllegalArgumentException("document.xml too large")
            val relsBytes = zip.getEntry("word/_rels/document.xml.rels")?.let {
                readZipEntryBounded(zip, it, 1024 * 1024)
            }
            val rels = parseRels(relsBytes)
            val headingStyles = parseDocxHeadingStyles(
                zip.getEntry("word/styles.xml")?.let { readZipEntryBounded(zip, it, 2 * 1024 * 1024) },
            )
            return parseDocxDocumentXml(docBytes, rels, headingStyles) { target ->
                val full = resolveZipPath("word", target)
                val entry = zip.getEntry(full) ?: return@parseDocxDocumentXml null
                readZipEntryBounded(zip, entry, MAX_IMAGE_BYTES)
            }
        }
    }

    fun parseDocxHeadingStyles(stylesBytes: ByteArray?): Map<String, Int> {
        if (stylesBytes == null) return emptyMap()
        val result = mutableMapOf<String, Int>()
        runCatching {
            val p = newParser(stylesBytes)
            var currentId: String? = null
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (localName(p.name)) {
                        "style" -> currentId = attr(p, "styleId")
                        "name" -> {
                            val v = attr(p, "val")?.lowercase(Locale.ROOT).orEmpty()
                            val id = currentId
                            if (id != null) {
                                when {
                                    v == "title" -> result[id] = 1
                                    v == "subtitle" -> result[id] = 2
                                    v.startsWith("heading ") -> {
                                        val lvl = v.removePrefix("heading ").trim().toIntOrNull()
                                        if (lvl != null && lvl in 1..6) result[id] = lvl
                                    }
                                    v.startsWith("heading") -> {
                                        val lvl = v.removePrefix("heading").trim().toIntOrNull()
                                        if (lvl != null && lvl in 1..6) result[id] = lvl
                                    }
                                }
                            }
                        }
                    }
                } else if (ev == XmlPullParser.END_TAG && localName(p.name) == "style") {
                    currentId = null
                }
                ev = p.next()
            }
        }
        return result
    }

    fun parseDocxDocumentXml(
        docBytes: ByteArray,
        rels: Map<String, String> = emptyMap(),
        headingStyles: Map<String, Int> = emptyMap(),
        imageLoader: (String) -> ByteArray? = { null },
    ): ParsedDocument {
        val blocks = mutableListOf<DocBlock>()
        var truncated = false
        var totalImageBytes = 0

        val parser = newParser(docBytes)
        var inTable = false
        val tableRows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var currentCellText = StringBuilder()
        var inCell = false

        var inParagraph = false
        var paragraphDepth = 0
        var runs = mutableListOf<DocRun>()
        var headingLevel = 0
        var isBullet = false
        var listLevel = 0
        var bidiHint: Boolean? = null
        var centered = false

        var inRun = false
        var runBold = false
        var runItalic = false
        var runUnderline = false
        var runStrike = false
        var runColor: Long? = null
        var runSizeSp: Float? = null
        var runText = StringBuilder()
        var inText = false

        fun flushRun() {
            if (runText.isNotEmpty()) {
                runs.add(
                    DocRun(
                        text = runText.toString(),
                        bold = runBold,
                        italic = runItalic,
                        underline = runUnderline,
                        strike = runStrike,
                        colorHex = runColor,
                        sizeSp = runSizeSp,
                    ),
                )
                runText = StringBuilder()
            }
        }

        fun flushParagraph() {
            flushRun()
            if (inCell) {
                val t = runs.joinToString("") { it.text }.trim()
                if (t.isNotEmpty()) {
                    if (currentCellText.isNotEmpty()) currentCellText.append('\n')
                    currentCellText.append(t)
                }
            } else if (runs.isNotEmpty()) {
                val plain = runs.joinToString("") { it.text }
                if (plain.isNotBlank()) {
                    val rtl = bidiHint ?: isLikelyRtl(plain)
                    blocks.add(
                        DocBlock.Paragraph(
                            runs = runs.toList(),
                            headingLevel = headingLevel,
                            isBullet = isBullet,
                            listLevel = listLevel,
                            isRtl = rtl,
                            centered = centered,
                        ),
                    )
                }
            }
            runs = mutableListOf()
            headingLevel = 0
            isBullet = false
            listLevel = 0
            bidiHint = null
            centered = false
        }

        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (blocks.size >= MAX_BLOCKS) {
                truncated = true
                break
            }
            when (ev) {
                XmlPullParser.START_TAG -> {
                    when (localName(parser.name)) {
                        "tbl" -> {
                            if (!inTable) {
                                inTable = true
                                tableRows.clear()
                            }
                        }
                        "tr" -> if (inTable) currentRow = mutableListOf()
                        "tc" -> if (inTable) {
                            inCell = true
                            currentCellText = StringBuilder()
                        }
                        "p" -> {
                            paragraphDepth++
                            if (paragraphDepth == 1) {
                                inParagraph = true
                                runs = mutableListOf()
                                headingLevel = 0
                                isBullet = false
                                listLevel = 0
                                bidiHint = null
                                centered = false
                            }
                        }
                        "pStyle" -> if (inParagraph) {
                            val styleVal = attr(parser, "val").orEmpty()
                            headingStyles[styleVal]?.let { headingLevel = it }
                            val lower = styleVal.lowercase(Locale.ROOT)
                            if (headingLevel == 0) {
                                when {
                                    lower == "title" -> headingLevel = 1
                                    lower == "subtitle" -> headingLevel = 2
                                    lower.startsWith("heading") -> {
                                        lower.removePrefix("heading").trim().toIntOrNull()
                                            ?.takeIf { it in 1..6 }
                                            ?.let { headingLevel = it }
                                    }
                                }
                            }
                        }
                        "numPr" -> if (inParagraph) isBullet = true
                        "ilvl" -> if (inParagraph) {
                            listLevel = (attr(parser, "val")?.toIntOrNull() ?: 0).coerceIn(0, 4)
                        }
                        "bidi" -> if (inParagraph) {
                            val v = attr(parser, "val")
                            bidiHint = v == null || (v != "0" && v != "false")
                        }
                        "jc" -> if (inParagraph) {
                            val v = attr(parser, "val")?.lowercase(Locale.ROOT)
                            if (v == "center") centered = true
                        }
                        "r" -> if (inParagraph) {
                            inRun = true
                            runBold = false
                            runItalic = false
                            runUnderline = false
                            runStrike = false
                            runColor = null
                            runSizeSp = null
                            runText = StringBuilder()
                        }
                        "b" -> if (inRun) {
                            val v = attr(parser, "val")
                            runBold = v == null || (v != "0" && v != "false")
                        }
                        "i" -> if (inRun) {
                            val v = attr(parser, "val")
                            runItalic = v == null || (v != "0" && v != "false")
                        }
                        "u" -> if (inRun) {
                            val v = attr(parser, "val")
                            runUnderline = v != "none" && v != "0" && v != "false"
                        }
                        "strike" -> if (inRun) {
                            val v = attr(parser, "val")
                            runStrike = v == null || (v != "0" && v != "false")
                        }
                        "color" -> if (inRun) {
                            runColor = parseHexColor(attr(parser, "val"))
                        }
                        "sz" -> if (inRun) {
                            val halfPts = attr(parser, "val")?.toFloatOrNull()
                            if (halfPts != null && halfPts in 10f..144f) {
                                runSizeSp = halfPts / 2f
                            }
                        }
                        "t" -> if (inRun) inText = true
                        "tab" -> if (inRun) runText.append("    ")
                        "br" -> {
                            val type = attr(parser, "type")
                            if (type == "page" && !inCell) {
                                flushParagraph()
                                blocks.add(DocBlock.PageBreak)
                            } else if (inRun) {
                                runText.append('\n')
                            }
                        }
                        "blip", "imagedata" -> if (!inCell) {
                            val rid = attr(parser, "embed") ?: attr(parser, "id")
                            val target = rid?.let { rels[it] }
                            if (target != null && totalImageBytes < MAX_TOTAL_IMAGE_BYTES) {
                                val bytes = imageLoader(target)
                                if (bytes != null && bytes.isNotEmpty() && totalImageBytes + bytes.size <= MAX_TOTAL_IMAGE_BYTES) {
                                    totalImageBytes += bytes.size
                                    flushParagraph()
                                    blocks.add(DocBlock.Image(bytes, target.substringAfterLast('/')))
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText && inRun) {
                        runText.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localName(parser.name)) {
                        "t" -> inText = false
                        "r" -> {
                            if (inRun) {
                                flushRun()
                                inRun = false
                            }
                        }
                        "p" -> {
                            if (paragraphDepth == 1 && inParagraph) {
                                flushParagraph()
                                inParagraph = false
                            }
                            if (paragraphDepth > 0) paragraphDepth--
                        }
                        "tc" -> {
                            if (inCell) {
                                currentRow.add(currentCellText.toString())
                                inCell = false
                            }
                        }
                        "tr" -> {
                            if (inTable && currentRow.isNotEmpty()) {
                                tableRows.add(currentRow.toList())
                            }
                        }
                        "tbl" -> {
                            if (inTable) {
                                if (tableRows.isNotEmpty()) {
                                    blocks.add(DocBlock.Table(tableRows.toList()))
                                }
                                inTable = false
                            }
                        }
                    }
                }
            }
            ev = parser.next()
        }
        return ParsedDocument(blocks = blocks, truncated = truncated)
    }

    // ==================== PPTX ====================

    fun parsePptx(file: File): ParsedPresentation {
        ZipFile(file).use { zip ->
            val presBytes = zip.getEntry("ppt/presentation.xml")?.let {
                readZipEntryBounded(zip, it, 2 * 1024 * 1024)
            }
            val presRels = parseRels(
                zip.getEntry("ppt/_rels/presentation.xml.rels")?.let {
                    readZipEntryBounded(zip, it, 1024 * 1024)
                },
            )
            val (slidePaths, aspectRatio) = parsePptxPresentationOrder(presBytes, presRels)
            val resolvedPaths = if (slidePaths.isNotEmpty()) {
                slidePaths
            } else {
                // Fallback: numeric sort of slide*.xml
                val entries = zip.entries().asSequence()
                    .map { it.name }
                    .filter { it.matches(Regex("^ppt/slides/slide\\d+\\.xml$")) }
                    .sortedBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 0 }
                    .toList()
                entries
            }

            if (resolvedPaths.isEmpty()) {
                throw IllegalArgumentException("No slides found in PPTX")
            }

            var totalImageBytes = 0
            val slides = resolvedPaths.mapIndexedNotNull { idx, slidePath ->
                val slideEntry = zip.getEntry(slidePath) ?: return@mapIndexedNotNull null
                val slideBytes = readZipEntryBounded(zip, slideEntry, MAX_ENTRY_BYTES) ?: return@mapIndexedNotNull null
                val slideDir = slidePath.substringBeforeLast('/', "ppt/slides")
                val slideFile = slidePath.substringAfterLast('/')
                val relsPath = "$slideDir/_rels/$slideFile.rels"
                val slideRels = parseRels(
                    zip.getEntry(relsPath)?.let { readZipEntryBounded(zip, it, 1024 * 1024) },
                )

                val notesTarget = slideRels.values.firstOrNull { it.contains("notesSlide", ignoreCase = true) }
                val notesText = if (notesTarget != null) {
                    val notesFull = resolveZipPath(slideDir, notesTarget)
                    zip.getEntry(notesFull)?.let { ne ->
                        readZipEntryBounded(zip, ne, 1024 * 1024)?.let { parsePptxNotesXml(it) }
                    }.orEmpty()
                } else {
                    ""
                }

                parsePptxSlideXml(idx + 1, slideBytes, slideRels, notesText) { target ->
                    if (totalImageBytes >= MAX_TOTAL_IMAGE_BYTES) return@parsePptxSlideXml null
                    val full = resolveZipPath(slideDir, target)
                    val entry = zip.getEntry(full) ?: return@parsePptxSlideXml null
                    val bytes = readZipEntryBounded(zip, entry, MAX_IMAGE_BYTES) ?: return@parsePptxSlideXml null
                    if (totalImageBytes + bytes.size > MAX_TOTAL_IMAGE_BYTES) return@parsePptxSlideXml null
                    totalImageBytes += bytes.size
                    bytes
                }
            }
            return ParsedPresentation(slides = slides, aspectRatio = aspectRatio)
        }
    }

    private fun parsePptxPresentationOrder(
        presBytes: ByteArray?,
        presRels: Map<String, String>,
    ): Pair<List<String>, Float> {
        if (presBytes == null) return emptyList<String>() to (16f / 9f)
        val slidePaths = mutableListOf<String>()
        var aspect = 16f / 9f
        runCatching {
            val p = newParser(presBytes)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (localName(p.name)) {
                        "sldSz" -> {
                            val cx = attr(p, "cx")?.toFloatOrNull()
                            val cy = attr(p, "cy")?.toFloatOrNull()
                            if (cx != null && cy != null && cy > 0f) {
                                aspect = (cx / cy).coerceIn(1.1f, 2.2f)
                            }
                        }
                        "sldId" -> {
                            val rid = attr(p, "id") ?: attr(p, "embed")
                            // Actually r:id vs id: check attribute with prefix r:
                            var rId: String? = null
                            for (i in 0 until p.attributeCount) {
                                val raw = p.getAttributeName(i)
                                if (raw.endsWith(":id") || raw == "r:id") {
                                    rId = p.getAttributeValue(i)
                                    break
                                }
                            }
                            val target = (rId ?: rid)?.let { presRels[it] }
                            if (target != null) {
                                val full = resolveZipPath("ppt", target)
                                if (full.endsWith(".xml")) slidePaths.add(full)
                            }
                        }
                    }
                }
                ev = p.next()
            }
        }
        return slidePaths to aspect
    }

    fun parsePptxSlideXml(
        index: Int,
        slideBytes: ByteArray,
        rels: Map<String, String> = emptyMap(),
        notes: String = "",
        imageLoader: (String) -> ByteArray? = { null },
    ): ParsedSlide {
        val elements = mutableListOf<SlideElement>()
        var bgColor: Long? = null

        val p = newParser(slideBytes)
        var inBg = false
        var inSp = false
        var spIsTitle = false
        var spParagraphs = mutableListOf<DocBlock.Paragraph>()

        var inPic = false
        var inTbl = false
        val tblRows = mutableListOf<List<String>>()
        var curRow = mutableListOf<String>()
        var inTc = false
        var cellBuf = StringBuilder()

        var inParagraph = false
        var paragraphDepth = 0
        var runs = mutableListOf<DocRun>()
        var listLevel = 0
        var isBullet = false
        var centered = false
        var rtlHint: Boolean? = null

        var inRun = false
        var runBold = false
        var runItalic = false
        var runUnderline = false
        var runColor: Long? = null
        var runSizeSp: Float? = null
        var runText = StringBuilder()
        var inText = false
        var inSolidFill = false

        fun flushRun() {
            if (runText.isNotEmpty()) {
                runs.add(
                    DocRun(
                        text = runText.toString(),
                        bold = runBold,
                        italic = runItalic,
                        underline = runUnderline,
                        colorHex = runColor,
                        sizeSp = runSizeSp,
                    ),
                )
                runText = StringBuilder()
            }
        }

        fun flushParagraph() {
            flushRun()
            if (inTc) {
                val t = runs.joinToString("") { it.text }.trim()
                if (t.isNotEmpty()) {
                    if (cellBuf.isNotEmpty()) cellBuf.append('\n')
                    cellBuf.append(t)
                }
            } else if (runs.isNotEmpty()) {
                val plain = runs.joinToString("") { it.text }
                if (plain.isNotBlank()) {
                    spParagraphs.add(
                        DocBlock.Paragraph(
                            runs = runs.toList(),
                            headingLevel = if (spIsTitle) 1 else 0,
                            isBullet = isBullet && !spIsTitle,
                            listLevel = listLevel,
                            isRtl = rtlHint ?: isLikelyRtl(plain),
                            centered = centered,
                        ),
                    )
                }
            }
            runs = mutableListOf()
            listLevel = 0
            isBullet = false
            centered = false
            rtlHint = null
        }

        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    when (localName(p.name)) {
                        "bg" -> inBg = true
                        "solidFill" -> inSolidFill = true
                        "srgbClr" -> {
                            val c = parseHexColor(attr(p, "val"))
                            if (c != null) {
                                if (inBg && bgColor == null) bgColor = c
                                else if (inRun && inSolidFill && runColor == null) runColor = c
                            }
                        }
                        "sp" -> {
                            inSp = true
                            spIsTitle = false
                            spParagraphs = mutableListOf()
                        }
                        "ph" -> if (inSp) {
                            val t = attr(p, "type")?.lowercase(Locale.ROOT).orEmpty()
                            if (t == "title" || t == "ctrtitle") spIsTitle = true
                        }
                        "pic" -> inPic = true
                        "blip" -> if (inPic) {
                            var rid: String? = null
                            for (i in 0 until p.attributeCount) {
                                val an = localName(p.getAttributeName(i))
                                if (an == "embed") {
                                    rid = p.getAttributeValue(i)
                                    break
                                }
                            }
                            val target = rid?.let { rels[it] }
                            if (target != null) {
                                val bytes = imageLoader(target)
                                if (bytes != null && bytes.isNotEmpty()) {
                                    elements.add(
                                        SlideElement(
                                            imageBytes = bytes,
                                            imageName = target.substringAfterLast('/'),
                                        ),
                                    )
                                }
                            }
                        }
                        "tbl" -> {
                            inTbl = true
                            tblRows.clear()
                        }
                        "tr" -> if (inTbl) curRow = mutableListOf()
                        "tc" -> if (inTbl) {
                            inTc = true
                            cellBuf = StringBuilder()
                        }
                        "p" -> if (inSp || inTc) {
                            inParagraph = true
                            runs = mutableListOf()
                            listLevel = 0
                            isBullet = false
                            centered = false
                            rtlHint = null
                        }
                        "pPr" -> if (inParagraph) {
                            val lvl = attr(p, "lvl")?.toIntOrNull()
                            if (lvl != null && lvl >= 0) {
                                listLevel = lvl.coerceIn(0, 4)
                                if (lvl > 0) isBullet = true
                            }
                            val algn = attr(p, "algn")
                            if (algn == "ctr") centered = true
                            val rtl = attr(p, "rtl")
                            if (rtl != null) rtlHint = rtl == "1" || rtl == "true"
                        }
                        "buChar", "buAutoNum" -> if (inParagraph) isBullet = true
                        "buNone" -> if (inParagraph) isBullet = false
                        "r" -> if (inParagraph) {
                            inRun = true
                            runBold = false
                            runItalic = false
                            runUnderline = false
                            runColor = null
                            runSizeSp = null
                            runText = StringBuilder()
                        }
                        "rPr" -> if (inRun) {
                            val b = attr(p, "b")
                            if (b == "1" || b == "true") runBold = true
                            val it = attr(p, "i")
                            if (it == "1" || it == "true") runItalic = true
                            val u = attr(p, "u")
                            if (u != null && u != "none") runUnderline = true
                            val sz = attr(p, "sz")?.toFloatOrNull()
                            if (sz != null && sz in 800f..9600f) {
                                runSizeSp = sz / 100f
                            }
                        }
                        "t" -> if (inRun) inText = true
                        "br" -> if (inRun) runText.append('\n')
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText && inRun) {
                        runText.append(p.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localName(p.name)) {
                        "bg" -> inBg = false
                        "solidFill" -> inSolidFill = false
                        "t" -> inText = false
                        "r" -> if (inRun) {
                            flushRun()
                            inRun = false
                        }
                        "p" -> if (inParagraph) {
                            flushParagraph()
                            inParagraph = false
                        }
                        "tc" -> if (inTc) {
                            curRow.add(cellBuf.toString())
                            inTc = false
                        }
                        "tr" -> if (inTbl && curRow.isNotEmpty()) {
                            tblRows.add(curRow.toList())
                        }
                        "tbl" -> if (inTbl) {
                            if (tblRows.isNotEmpty()) {
                                elements.add(SlideElement(table = DocBlock.Table(tblRows.toList())))
                            }
                            inTbl = false
                        }
                        "pic" -> inPic = false
                        "sp" -> if (inSp) {
                            if (spParagraphs.isNotEmpty()) {
                                elements.add(SlideElement(isTitle = spIsTitle, paragraphs = spParagraphs.toList()))
                            }
                            inSp = false
                        }
                    }
                }
            }
            ev = p.next()
        }

        // Put title elements first for cleaner reading on phones
        val ordered = elements.sortedByDescending { it.isTitle }
        return ParsedSlide(index = index, backgroundArgb = bgColor, elements = ordered, notes = notes.trim())
    }

    private fun parsePptxNotesXml(bytes: ByteArray): String {
        val sb = StringBuilder()
        runCatching {
            val p = newParser(bytes)
            var inT = false
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> if (localName(p.name) == "t") inT = true
                    XmlPullParser.TEXT -> if (inT) sb.append(p.text.orEmpty())
                    XmlPullParser.END_TAG -> {
                        val ln = localName(p.name)
                        if (ln == "t") inT = false
                        else if (ln == "p" && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                    }
                }
                ev = p.next()
            }
        }
        return sb.toString().trim()
    }
}
