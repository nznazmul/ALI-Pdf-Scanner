package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.Formatters
import com.example.core.IdCardPdfEngine
import com.example.core.ImagePdfEngine
import com.example.core.ImagePdfPageInput
import com.example.core.ImagePdfPageSize
import com.example.core.ImagePdfQuality
import com.example.core.MergeErrorKind
import com.example.core.MergeResult
import com.example.core.MergeSourceInput
import com.example.core.NormalizedCrop
import com.example.core.PdfBuildResult
import com.example.core.PdfEngine
import com.example.core.PdfMergeEngine
import com.example.core.PdfSplitEngine
import com.example.core.RangeParseResult
import com.example.core.ScanFilter
import com.example.core.SplitErrorKind
import com.example.core.SplitMode
import com.example.core.SplitResult
import com.example.core.UriFileOps
import com.example.core.VerifyPasswordResult
import com.example.data.AliPdfDatabase
import com.example.data.DocumentEntity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AliPdfVerificationTest {

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var db: AliPdfDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        runCatching { PDFBoxResourceLoader.init(context) }
        tempDir = File(context.cacheDir, "unit_test_pdfs").apply {
            deleteRecursively()
            mkdirs()
        }
        db = Room.inMemoryDatabaseBuilder(context, AliPdfDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
        PdfEngine.purgeTempDirs(context)
        UriFileOps.savedPdfsDir(context).deleteRecursively()
    }

    private fun createSamplePdf(name: String, pageCount: Int, password: String? = null): File {
        val file = File(tempDir, name)
        PDDocument().use { doc ->
            repeat(pageCount) { doc.addPage(PDPage()) }
            if (password != null) {
                val ap = AccessPermission()
                val spp = StandardProtectionPolicy(password, password, ap)
                spp.encryptionKeyLength = 128
                doc.protect(spp)
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun `range parser validates singles, ranges, duplicates, bounds and errors`() {
        val mixed = PdfSplitEngine.parsePageRanges("1-3, 5, 2-4", 10)
        assertTrue(mixed is RangeParseResult.Valid)
        val valid = mixed as RangeParseResult.Valid
        assertEquals(3, valid.groups.size)
        assertEquals(5, valid.uniquePageCount)

        assertTrue(PdfSplitEngine.parsePageRanges("", 10) is RangeParseResult.Empty)
        assertTrue(PdfSplitEngine.parsePageRanges("abc", 10) is RangeParseResult.InvalidSyntax)
        assertTrue(PdfSplitEngine.parsePageRanges("1-2-3", 10) is RangeParseResult.InvalidSyntax)
        assertTrue(PdfSplitEngine.parsePageRanges("5-2", 10) is RangeParseResult.ReversedRange)
        val oob = PdfSplitEngine.parsePageRanges("1, 11", 10)
        assertTrue(oob is RangeParseResult.OutOfBounds && oob.maxPage == 10)
    }

    @Test
    fun `computeOutputSpecs handles all three split modes`() {
        val parsed = PdfSplitEngine.parsePageRanges("1-2, 4", 5) as RangeParseResult.Valid

        val one = PdfSplitEngine.computeOutputSpecs(SplitMode.EXTRACT_TO_ONE, parsed.groups, 5)
        assertEquals(1, one.size)
        assertEquals(listOf(1, 2, 4), one.first().second)

        val byRange = PdfSplitEngine.computeOutputSpecs(SplitMode.SPLIT_BY_RANGE, parsed.groups, 5)
        assertEquals(2, byRange.size)
        assertEquals(listOf(1, 2), byRange[0].second)
        assertEquals(listOf(4), byRange[1].second)

        val eachSelected = PdfSplitEngine.computeOutputSpecs(SplitMode.EACH_PAGE, parsed.groups, 5)
        assertEquals(3, eachSelected.size)

        val eachAll = PdfSplitEngine.computeOutputSpecs(SplitMode.EACH_PAGE, emptyList(), 5)
        assertEquals(5, eachAll.size)
    }

    @Test
    fun `filename sanitization and formatters behave safely`() {
        assertTrue(UriFileOps.hasInvalidFileNameChars("bad/name"))
        assertTrue(UriFileOps.hasInvalidFileNameChars("bad:name"))
        assertFalse(UriFileOps.hasInvalidFileNameChars("My Report 2026"))
        assertEquals("a_b_c.pdf", UriFileOps.sanitizeFileName("a/b:c.pdf"))
        assertEquals("0 B", Formatters.formatFileSize(0L))
        assertTrue(Formatters.formatFileSize(1536L).contains("KB"))
    }

    @Test
    fun `merge engine combines unprotected and encrypted pdfs and cleans temps`() = runBlocking {
        val pdfA = createSamplePdf("a.pdf", 2)
        val pdfB = createSamplePdf("b.pdf", 3, password = "secret")

        // Inspect encrypted file
        val infoB = PdfMergeEngine.inspectPdf(context, Uri.fromFile(pdfB))
        assertTrue("Expected encrypted flag", infoB.isEncrypted)

        // Wrong password fails cleanly
        assertTrue(
            PdfMergeEngine.verifyPassword(context, Uri.fromFile(pdfB), "wrong") is VerifyPasswordResult.InvalidPassword
        )
        // Right password returns valid page count
        val verified = PdfMergeEngine.verifyPassword(context, Uri.fromFile(pdfB), "secret")
        assertTrue(verified is VerifyPasswordResult.Valid && verified.pageCount == 3)

        // Missing password fails cleanly in merge
        val failNoPwd = PdfMergeEngine.mergePdfs(
            context = context,
            sources = listOf(
                MergeSourceInput(Uri.fromFile(pdfA).toString(), "a.pdf"),
                MergeSourceInput(Uri.fromFile(pdfB).toString(), "b.pdf")
            ),
            outputBaseName = "should_fail"
        ) { _, _, _ -> }
        assertTrue(failNoPwd is MergeResult.Failure && failNoPwd.kind == MergeErrorKind.ENCRYPTED_MISSING_PASSWORD)

        // Successful merge with in-memory password produces 5-page PDF and deletes temp files
        val merged = PdfMergeEngine.mergePdfs(
            context = context,
            sources = listOf(
                MergeSourceInput(Uri.fromFile(pdfA).toString(), "a.pdf"),
                MergeSourceInput(Uri.fromFile(pdfB).toString(), "b.pdf", inMemoryPassword = "secret")
            ),
            outputBaseName = "CombinedDoc"
        ) { _, _, _ -> }

        assertTrue("Expected MergeResult.Success", merged is MergeResult.Success)
        val item = (merged as MergeResult.Success).mergedItem
        assertEquals(5, item.pageCount)
        assertTrue(item.isAppManaged)
        assertFalse(item.isPasswordProtected)
        assertTrue(File(Uri.parse(item.uriString).path!!).exists())

        // Verify zero leftover temp files in decrypted_pdfs
        val leftovers = PdfEngine.decryptedDir(context).listFiles().orEmpty()
        assertTrue("Expected decrypted_pdfs to be empty after merge", leftovers.isEmpty())
    }

    @Test
    fun `split engine extracts range and individual pages and cleans temps`() = runBlocking {
        val src = createSamplePdf("book.pdf", 6)

        val parsed = PdfSplitEngine.parsePageRanges("1-2, 5", 6) as RangeParseResult.Valid
        val oneRes = PdfSplitEngine.splitPdf(
            context = context,
            uriString = Uri.fromFile(src).toString(),
            inMemoryPassword = null,
            mode = SplitMode.EXTRACT_TO_ONE,
            groups = parsed.groups,
            outputPrefix = "book_extract"
        ) { _, _ -> }
        assertTrue(oneRes is SplitResult.Success)
        val oneItems = (oneRes as SplitResult.Success).outputItems
        assertEquals(1, oneItems.size)
        assertEquals(3, oneItems.first().pageCount)

        val rangeRes = PdfSplitEngine.splitPdf(
            context = context,
            uriString = Uri.fromFile(src).toString(),
            inMemoryPassword = null,
            mode = SplitMode.SPLIT_BY_RANGE,
            groups = parsed.groups,
            outputPrefix = "book_ranges"
        ) { _, _ -> }
        assertTrue(rangeRes is SplitResult.Success)
        val rangeItems = (rangeRes as SplitResult.Success).outputItems
        assertEquals(2, rangeItems.size)
        assertEquals(2, rangeItems[0].pageCount)
        assertEquals(1, rangeItems[1].pageCount)

        val leftovers = PdfEngine.decryptedDir(context).listFiles().orEmpty()
        assertTrue("Expected decrypted_pdfs to be empty after split", leftovers.isEmpty())
    }

    @Test
    fun `corrupt pdf is safely rejected`() = runBlocking {
        val corrupt = File(tempDir, "broken.pdf").apply {
            writeText("not a real pdf document at all")
        }
        val info = PdfMergeEngine.inspectPdf(context, Uri.fromFile(corrupt))
        assertTrue(info.isCorrupt)

        val splitRes = PdfSplitEngine.splitPdf(
            context = context,
            uriString = Uri.fromFile(corrupt).toString(),
            inMemoryPassword = null,
            mode = SplitMode.EACH_PAGE,
            groups = emptyList(),
            outputPrefix = "fail"
        ) { _, _ -> }
        assertTrue(splitRes is SplitResult.Failure && splitRes.kind == SplitErrorKind.CORRUPT_FILE)
    }

    @Test
    fun `room dao supports recents, favorites, progress and uri migration`() = runBlocking {
        val dao = db.documentDao()
        val uri1 = "file:///storage/emulated/0/Download/old.pdf"
        val uri2 = "file:///storage/emulated/0/Download/new.pdf"

        dao.upsert(
            DocumentEntity(
                uriString = uri1,
                displayName = "old.pdf",
                sizeBytes = 2048L,
                lastModifiedMs = 1000L,
                pageCount = 20,
                lastReadPage = 7,
                lastOpenedMs = 5000L,
                isFavorite = true
            )
        )
        assertEquals(1, dao.observeRecents().first().size)
        assertEquals(1, dao.observeFavorites().first().size)

        dao.migrateUri(uri1, uri2, "new.pdf", 2000L, 2048L, false)
        assertEquals(null, dao.getByUri(uri1))
        val migrated = dao.getByUri(uri2)
        assertNotNull(migrated)
        assertEquals("new.pdf", migrated!!.displayName)
        assertEquals(7, migrated.lastReadPage)
        assertTrue(migrated.isFavorite)
    }

    @Test
    fun `purgeTempDirs deletes leftover decrypted files`() {
        val dir = PdfEngine.decryptedDir(context).apply { mkdirs() }
        val leftover = File(dir, "dec_old.pdf").apply { writeText("secret") }
        assertTrue(leftover.exists())
        PdfEngine.purgeTempDirs(context)
        assertFalse(leftover.exists())
    }

    private fun createSampleJpeg(name: String, width: Int = 320, height: Int = 200, color: Int = Color.BLUE): File {
        val file = File(tempDir, name)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        file.outputStream().use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }
        bmp.recycle()
        return file
    }

    @Test
    fun `image pdf engine builds multi-page scanned pdf and cleans temps`() = runBlocking {
        val img1 = createSampleJpeg("p1.jpg", color = Color.RED)
        val img2 = createSampleJpeg("p2.jpg", color = Color.GREEN)

        val result = ImagePdfEngine.buildPdfFromImages(
            context = context,
            pages = listOf(
                ImagePdfPageInput(
                    uriString = Uri.fromFile(img1).toString(),
                    rotationDegrees = 90,
                    filter = ScanFilter.ENHANCED,
                    crop = NormalizedCrop(0.05f, 0.05f, 0.95f, 0.95f)
                ),
                ImagePdfPageInput(
                    uriString = Uri.fromFile(img2).toString(),
                    filter = ScanFilter.GRAYSCALE
                )
            ),
            outputBaseName = "MyPhotos",
            pageSize = ImagePdfPageSize.A4,
            quality = ImagePdfQuality.BALANCED,
            isScanned = true
        )

        assertTrue("Expected PdfBuildResult.Success", result is PdfBuildResult.Success)
        val doc = (result as PdfBuildResult.Success).document
        assertEquals(2, doc.pageCount)
        assertTrue(doc.isScanned)
        assertTrue(doc.isAppManaged)
        assertTrue(File(Uri.parse(doc.uriString).path!!).exists())

        val leftovers = PdfEngine.decryptedDir(context).listFiles().orEmpty()
        assertTrue("Expected zero leftover scan temps", leftovers.isEmpty())
    }

    @Test
    fun `id card engine arranges front and back on single A4 pdf`() = runBlocking {
        val front = createSampleJpeg("front.jpg", width = 420, height = 260, color = Color.CYAN)
        val back = createSampleJpeg("back.jpg", width = 420, height = 260, color = Color.YELLOW)

        val result = IdCardPdfEngine.buildIdCardPdf(
            context = context,
            frontUriString = Uri.fromFile(front).toString(),
            backUriString = Uri.fromFile(back).toString(),
            outputBaseName = "TestID",
            filter = ScanFilter.ENHANCED,
            stackedVertically = true
        )

        assertTrue("Expected PdfBuildResult.Success", result is PdfBuildResult.Success)
        val doc = (result as PdfBuildResult.Success).document
        assertEquals(1, doc.pageCount)
        assertTrue(doc.isScanned)
        assertTrue(File(Uri.parse(doc.uriString).path!!).exists())

        val leftovers = PdfEngine.decryptedDir(context).listFiles().orEmpty()
        assertTrue("Expected zero leftover idcard temps", leftovers.isEmpty())
    }

    @Test
    fun `text to pdf handles unicode punctuation safely and creates scanned pdf`() = runBlocking {
        val result = ImagePdfEngine.buildPdfFromText(
            context = context,
            title = "OCR Summary — Test",
            bodyText = "Hello “ALI PDF Scanner”!\nLine 2 with unicode note: বাংলা.",
            outputBaseName = "OcrOut"
        )
        assertTrue("Expected PdfBuildResult.Success", result is PdfBuildResult.Success)
        val doc = (result as PdfBuildResult.Success).document
        assertEquals(1, doc.pageCount)
        assertTrue(doc.isScanned)
        assertTrue(File(Uri.parse(doc.uriString).path!!).exists())
    }
}
