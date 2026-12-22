package com.example

import com.example.util.PdfReportGenerator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfShareAndStagingSafetyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun safePdfFileName_sanitizesSpecialCharactersAndPreservesPdfExtension() {
        assertEquals(
            "Laporan_Uang_Saku_Ahmad_Zaki.pdf",
            PdfReportGenerator.safePdfFileName("Laporan Uang Saku / Ahmad*Zaki.pdf")
        )
        assertEquals(
            "dokumen.pdf",
            PdfReportGenerator.safePdfFileName("   ")
        )
        assertEquals(
            "Rekap_2026.pdf",
            PdfReportGenerator.safePdfFileName("Rekap 2026")
        )
    }

    @Test
    fun stageFileForSharing_copiesValidPdfIntoCacheSharedPdfsDirectoryWithExactBytes() {
        val externalDir = tempFolder.newFolder("external_laporan")
        val cacheDir = tempFolder.newFolder("app_cache")
        val sourcePdf = File(externalDir, "Laporan Uang Saku Ahmad.pdf")
        val pdfBytes = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n".toByteArray()
        sourcePdf.writeBytes(pdfBytes)

        val staged = PdfReportGenerator.stageFileForSharing(sourcePdf, cacheDir)

        assertNotNull(staged)
        assertTrue(staged!!.exists())
        assertEquals("shared_pdfs", staged.parentFile?.name)
        assertEquals("Laporan_Uang_Saku_Ahmad.pdf", staged.name)
        assertArrayEquals(pdfBytes, staged.readBytes())
    }

    @Test
    fun stageFileForSharing_rejectsMissingOrEmptyFilesSafely() {
        val cacheDir = tempFolder.newFolder("app_cache_empty")
        val missingFile = File(tempFolder.root, "tidak_ada.pdf")
        val emptyFile = File(tempFolder.root, "kosong.pdf").apply { writeBytes(ByteArray(0)) }

        assertNull(PdfReportGenerator.stageFileForSharing(missingFile, cacheDir))
        assertNull(PdfReportGenerator.stageFileForSharing(emptyFile, cacheDir))
    }

    @Test
    fun stageFileForSharing_prunesStaleCachedFilesBeyondLimit() {
        val sourceDir = tempFolder.newFolder("src_many")
        val cacheDir = tempFolder.newFolder("cache_many")
        val payload = "%PDF-1.4\n%%EOF".toByteArray()

        repeat(25) { idx ->
            val src = File(sourceDir, "Laporan_$idx.pdf").apply { writeBytes(payload) }
            val staged = PdfReportGenerator.stageFileForSharing(src, cacheDir)
            assertNotNull(staged)
            staged!!.setLastModified(1_700_000_000_000L + (idx * 1000L))
        }

        val sharedDir = File(cacheDir, "shared_pdfs")
        val remaining = sharedDir.listFiles()?.filter { it.isFile }.orEmpty()
        assertTrue("Cache shared_pdfs harus dibatasi maksimal 20 berkas, aktual: ${remaining.size}", remaining.size <= 20)
    }
}
