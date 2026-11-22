package com.jpkm.gaslockin

import com.jpkm.gaslockin.data.DocumentExtractor
import com.jpkm.gaslockin.data.UnitExtractionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UnitExtractionParserTest {

    @Test
    fun parseExtractedUnitsJson_stripsMarkdownFencesAndDropsWeightsWithoutPastPaper() {
        val raw = """
            ```json
            {
              "units": [
                {
                  "code": "U1",
                  "name": "Ukuran Pemusatan (Mean, Median, Modus)",
                  "source_reference": "pertemuan2.pdf, slides 3-10",
                  "past_paper_weight": 25,
                  "weight_basis": "invented guess"
                },
                {
                  "name": "Kuartil dan Pencilan (IQR)",
                  "source_reference": "pertemuan2.pdf, slides 11-18"
                }
              ]
            }
            ```
        """.trimIndent()

        val units = UnitExtractionParser.parseExtractedUnitsJson(raw, hasPastPapers = false)

        assertEquals(2, units.size)
        assertEquals("U1", units[0].code)
        assertEquals("Ukuran Pemusatan (Mean, Median, Modus)", units[0].name)
        assertEquals("pertemuan2.pdf, slides 3-10", units[0].sourceReference)
        assertNull(units[0].pastPaperWeight)
        assertNull(units[0].weightBasis)

        assertEquals("U2", units[1].code)
        assertEquals("Kuartil dan Pencilan (IQR)", units[1].name)
    }

    @Test
    fun parseExtractedUnitsJson_preservesPastPaperWeightsWhenPastPapersPresent() {
        val raw = """
            {
              "units": [
                {
                  "code": "U1",
                  "name": "Probabilitas Bersyarat",
                  "source_reference": "modul3.pdf, slides 1-14",
                  "past_paper_weight": 30,
                  "weight_basis": "KUIS 1 Soal 3 (30 poin)"
                }
              ]
            }
        """.trimIndent()

        val units = UnitExtractionParser.parseExtractedUnitsJson(raw, hasPastPapers = true)

        assertEquals(1, units.size)
        assertEquals(30, units[0].pastPaperWeight)
        assertEquals("KUIS 1 Soal 3 (30 poin)", units[0].weightBasis)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseExtractedUnitsJson_throwsOnEmptyUnits() {
        UnitExtractionParser.parseExtractedUnitsJson("""{"units": []}""", hasPastPapers = false)
    }

    @Test
    fun parsePastPaperWeightsJson_parsesValidMatchesAndIgnoresInvalidEntries() {
        val raw = """
            ```json
            {
              "weights": [
                {
                  "code": "U1",
                  "past_paper_weight": 25,
                  "weight_basis": "UTS Soal 1 (25 poin)"
                },
                {
                  "code": "U2",
                  "past_paper_weight": 0,
                  "weight_basis": "ignored zero"
                },
                {
                  "code": "",
                  "past_paper_weight": 15,
                  "weight_basis": "ignored blank code"
                }
              ]
            }
            ```
        """.trimIndent()

        val matches = UnitExtractionParser.parsePastPaperWeightsJson(raw)

        assertEquals(1, matches.size)
        assertEquals("U1", matches[0].code)
        assertEquals(25, matches[0].weight)
        assertEquals("UTS Soal 1 (25 poin)", matches[0].basis)
    }

    @Test
    fun extractPptxText_readsSlidesInOrderAndDecodesXmlEntities() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("ppt/slides/slide2.xml"))
            zip.write("""<p:sld><a:t>Median &amp; IQR</a:t></p:sld>""".toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("ppt/slides/slide1.xml"))
            zip.write("""<p:sld><a:t>Mean &lt; 10</a:t></p:sld>""".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val extracted = DocumentExtractor.extractPptxText(baos.toByteArray())

        val slide1Index = extracted.indexOf("--- Slide 1 ---")
        val slide2Index = extracted.indexOf("--- Slide 2 ---")
        assertTrue(slide1Index >= 0)
        assertTrue(slide2Index > slide1Index)
        assertTrue(extracted.contains("Mean < 10"))
        assertTrue(extracted.contains("Median & IQR"))
    }
}
