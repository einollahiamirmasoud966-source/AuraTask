package com.auratask.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AuraTaskTests {

    @Test
    fun jalaliRoundTripAndKnownDate() {
        val tz = TimeZone.getTimeZone("UTC")
        // 2026-03-21 is 1 Farvardin 1405
        val j = Jalali.fromGregorian(2026, 3, 21)
        assertEquals(Jalali.JDate(1405, 1, 1), j)
        assertEquals(Triple(2026, 3, 21), Jalali.toGregorian(j.year, j.month, j.day))
        // Round-trip a leap year edge
        val j2 = Jalali.fromGregorian(2025, 3, 20)
        assertEquals(Triple(2025, 3, 20), Jalali.toGregorian(j2.year, j2.month, j2.day))
        assertTrue(Jalali.formatFullFa(Store.at(1742472000000L, 12, 0, 0), tz).isNotEmpty())
    }

    @Test
    fun persianArabicSearchNormalization() {
        assertEquals(normalizeSearch("کتاب‌خوانی"), normalizeSearch("كتاب خواني"))
        assertEquals(normalizeSearch("نسخه ۱.۶"), normalizeSearch("نسخه 1.6"))
        assertEquals(normalizeSearch("آزمون"), normalizeSearch("ازمون"))
    }

    @Test
    fun naturalLanguageQuickAddFaAndEn() {
        val now = Store.at(1798620000000L, 10, 0, 0)
        val fa = parseQuickAdd("خرید شیر فردا ساعت ۱۸ !1", now)
        assertEquals("خرید شیر", fa.title)
        assertEquals(1, fa.priority)
        assertTrue(fa.dueMillis > now)

        val en = parseQuickAdd("call Sara tomorrow 18:30 !2", now)
        assertEquals("call Sara", en.title)
        assertEquals(2, en.priority)
        assertTrue(en.dueMillis > now)

        val plain = parseQuickAdd("مرتب کردن میز", now)
        assertEquals("مرتب کردن میز", plain.title)
        assertEquals(0L, plain.dueMillis)
        assertEquals(4, plain.priority)

        // v1.8: Persian digits inside task title MUST stay Persian
        val digitsKept = parseQuickAdd("مرور ۲ فصل فردا ساعت ۱۸", now)
        assertEquals("مرور ۲ فصل", digitsKept.title)
        assertTrue(digitsKept.dueMillis > now)
    }

    @Test
    fun normalizedMatchRangesFindsArabicAndPersianVariants() {
        val text = "این یک كتاب عالی درباره برنامه\u200Cنویسی است"
        val hits = normalizedMatchRanges(text, "کتاب")
        assertEquals(1, hits.size)
        assertEquals("كتاب", text.substring(hits.first()))

        val zwnjHits = normalizedMatchRanges(text, "برنامه نویسی")
        assertEquals(1, zwnjHits.size)
        assertEquals("برنامه\u200Cنویسی", text.substring(zwnjHits.first()))
    }

    @Test
    fun weeklyStatsAndStreakCalculation() {
        val now = Store.at(1798620000000L, 15, 0, 0)
        val p1 = ProjectItem(1L, "درس", 0xFF0E7C6BL)
        val tasks = listOf(
            TaskItem(1L, "t1", completed = true, completedAt = now, projectId = 1L),
            TaskItem(2L, "t2", completed = true, completedAt = addDays(now, -1), projectId = 1L),
            TaskItem(3L, "t3", completed = true, completedAt = addDays(now, -2), projectId = 1L),
            // Gap at -3 breaks streak at 3 days
            TaskItem(4L, "t4", completed = true, completedAt = addDays(now, -4), projectId = 1L),
            TaskItem(5L, "open", dueMillis = addDays(now, -1), energy = 1, projectId = 1L),
            TaskItem(6L, "open2", energy = 3, projectId = 0L),
        )
        val files = listOf(
            StoredFile(10L, "book.pdf", "1.pdf", "application/pdf", 1024L, now),
            StoredFile(11L, "deck.pptx", "2.pptx", "", 2048L, now),
        )
        val snap = computeStats(AppData(projects = listOf(p1), tasks = tasks, files = files), now, isPersian = true)
        assertEquals(3, snap.streakDays)
        assertEquals(1, snap.completedToday)
        assertEquals(4, snap.completedThisWeek)
        assertEquals(4, snap.completedTotal)
        assertEquals(2, snap.openCount)
        assertEquals(1, snap.overdueCount)
        assertEquals(1, snap.lowEnergyOpen)
        assertEquals(1, snap.highEnergyOpen)
        assertEquals(1, snap.pdfCount)
        assertEquals(1, snap.pptCount)
        assertEquals(3072L, snap.totalLibraryBytes)
        assertEquals(7, snap.last7Days.size)
        assertTrue(snap.last7Days.last().isToday)
        assertEquals(4, snap.byProject.first().doneCount)
        assertEquals(5, snap.byProject.first().totalCount)
    }

    @Test
    fun fileHelpersAndCategoryDeletion() {
        assertEquals("pdf", fileExtension("Lecture.PDF"))
        assertEquals(FileKind.PDF, fileKind("Lecture.pdf", ""))
        assertEquals(FileKind.WORD, fileKind("notes.docx", ""))
        assertEquals(FileKind.PRESENTATION, fileKind("slides.pptx", ""))
        assertTrue(hasBuiltInReader(StoredFile(1, "a.pdf", "x.pdf", "application/pdf", 10, 0)))
        assertTrue(hasBuiltInReader(StoredFile(2, "a.docx", "x.docx", "", 10, 0)))
        assertTrue(hasBuiltInReader(StoredFile(3, "a.pptx", "x.pptx", "", 10, 0)))
        assertFalse(hasBuiltInReader(StoredFile(4, "a.zip", "x.zip", "application/zip", 10, 0)))

        assertEquals("", sanitizeStoredName("../evil.pdf"))
        assertEquals("", sanitizeStoredName("sub/file.pdf"))
        assertEquals("abc.pdf", sanitizeStoredName("abc.pdf"))
        assertEquals("doc (2).pdf", uniqueDisplayName("doc.pdf", listOf("doc.pdf")))

        val cat = FileCategory(10L, "درسی", 0xFF0E7C6BL)
        val f1 = StoredFile(20L, "a.pdf", "a.pdf", "application/pdf", 100L, 1L, categoryId = 10L)
        val t1 = TaskItem(30L, "خواندن جزوه", linkedFileIds = listOf(20L))
        val d = AppData(fileCategories = listOf(cat), files = listOf(f1), tasks = listOf(t1))

        val (kept, rmKept) = deleteFileCategory(d, 10L, deleteFilesToo = false)
        assertTrue(rmKept.isEmpty())
        assertEquals(1, kept.files.size)
        assertEquals(0L, kept.files.first().categoryId)

        val (deleted, rmAll) = deleteFileCategory(d, 10L, deleteFilesToo = true)
        assertEquals(1, rmAll.size)
        assertTrue(deleted.files.isEmpty())
        assertTrue(deleted.tasks.first().linkedFileIds.isEmpty())
    }

    @Test
    fun storeJsonRoundTripAndV15BackwardCompat() {
        val seed = Store.seed(1798620000000L)
        val json = Store.exportJson(seed)
        val loaded = Store.importJson(json)
        assertNotNull(loaded)
        assertEquals(seed.tasks.size, loaded!!.tasks.size)
        assertEquals(seed.projects.size, loaded.projects.size)
        assertNull(Store.importJson("{broken"))
        assertNull(Store.importJson("{\"hello\":\"world\"}"))
    }

    @Test
    fun parseDocxWithHeadingBoldTableAndRtl() {
        val tmp = File.createTempFile("test_", ".docx")
        try {
            val docXml = """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p>
                      <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                      <w:r><w:t>عنوان فصل اول</w:t></w:r>
                    </w:p>
                    <w:p>
                      <w:r><w:rPr><w:b/></w:rPr><w:t>Hello </w:t></w:r>
                      <w:r><w:t>World</w:t></w:r>
                    </w:p>
                    <w:tbl>
                      <w:tr>
                        <w:tc><w:p><w:r><w:t>Name</w:t></w:r></w:p></w:tc>
                        <w:tc><w:p><w:r><w:t>Score</w:t></w:r></w:p></w:tc>
                      </w:tr>
                      <w:tr>
                        <w:tc><w:p><w:r><w:t>Ali</w:t></w:r></w:p></w:tc>
                        <w:tc><w:p><w:r><w:t>20</w:t></w:r></w:p></w:tc>
                      </w:tr>
                    </w:tbl>
                  </w:body>
                </w:document>
            """.trimIndent()
            ZipOutputStream(FileOutputStream(tmp)).use { z ->
                z.putNextEntry(ZipEntry("word/document.xml"))
                z.write(docXml.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            val parsed = DocumentParsers.parseDocx(tmp)
            assertEquals(3, parsed.blocks.size)
            val h = parsed.blocks[0] as DocBlock.Paragraph
            assertEquals(1, h.headingLevel)
            assertTrue(h.isRtl)
            assertEquals("عنوان فصل اول", h.plainText)
            val p = parsed.blocks[1] as DocBlock.Paragraph
            assertEquals("Hello World", p.plainText)
            assertTrue(p.runs.first().bold)
            val tbl = parsed.blocks[2] as DocBlock.Table
            assertEquals(2, tbl.rows.size)
            assertEquals(listOf("Ali", "20"), tbl.rows[1])
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun parsePptxOrderBackgroundAndNotes() {
        val tmp = File.createTempFile("test_", ".pptx")
        try {
            val presXml = """
                <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <p:sldIdLst>
                    <p:sldId id="256" r:id="rId2"/>
                    <p:sldId id="257" r:id="rId1"/>
                  </p:sldIdLst>
                  <p:sldSz cx="12192000" cy="6858000"/>
                </p:presentation>
            """.trimIndent()
            val presRels = """
                <Relationships>
                  <Relationship Id="rId1" Target="slides/slide2.xml"/>
                  <Relationship Id="rId2" Target="slides/slide1.xml"/>
                </Relationships>
            """.trimIndent()
            val s1 = """
                <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                       xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                  <p:cSld>
                    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="0E3D38"/></a:solidFill></p:bgPr></p:bg>
                    <p:spTree>
                      <p:sp>
                        <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                        <p:txBody><a:p><a:r><a:t>اسلاید اول</a:t></a:r></a:p></p:txBody>
                      </p:sp>
                    </p:spTree>
                  </p:cSld>
                </p:sld>
            """.trimIndent()
            val s1Rels = """<Relationships><Relationship Id="n1" Target="../notesSlides/notesSlide1.xml"/></Relationships>"""
            val n1 = """<p:notes xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:txBody><a:p><a:r><a:t>نکته مهم ارائه</a:t></a:r></a:p></p:txBody></p:notes>"""
            val s2 = """
                <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                       xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                  <p:cSld><p:spTree>
                    <p:sp><p:txBody><a:p><a:r><a:t>Second Slide</a:t></a:r></a:p></p:txBody></p:sp>
                  </p:spTree></p:cSld>
                </p:sld>
            """.trimIndent()

            ZipOutputStream(FileOutputStream(tmp)).use { z ->
                listOf(
                    "ppt/presentation.xml" to presXml,
                    "ppt/_rels/presentation.xml.rels" to presRels,
                    "ppt/slides/slide1.xml" to s1,
                    "ppt/slides/_rels/slide1.xml.rels" to s1Rels,
                    "ppt/notesSlides/notesSlide1.xml" to n1,
                    "ppt/slides/slide2.xml" to s2,
                ).forEach { (name, body) ->
                    z.putNextEntry(ZipEntry(name))
                    z.write(body.toByteArray(Charsets.UTF_8))
                    z.closeEntry()
                }
            }
            val deck = DocumentParsers.parsePptx(tmp)
            assertEquals(2, deck.slides.size)
            assertEquals(0xFF0E3D38L, deck.slides[0].backgroundArgb)
            assertEquals("نکته مهم ارائه", deck.slides[0].notes)
            assertEquals("اسلاید اول", deck.slides[0].elements.first().paragraphs.first().plainText)
            assertEquals("Second Slide", deck.slides[1].elements.first().paragraphs.first().plainText)
        } finally {
            tmp.delete()
        }
    }
}
