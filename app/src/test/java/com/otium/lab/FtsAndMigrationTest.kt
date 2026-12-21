package com.otium.lab

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.otium.lab.core.database.OtiumDbHelper
import com.otium.lab.pdf.text.PdfTextCacheStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FtsAndMigrationTest {

    private lateinit var context: Context
    private lateinit var store: PdfTextCacheStore

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        store = PdfTextCacheStore(context)
        store.clearAll()
    }

    @Test
    fun databaseVersionIsV11AndFtsSearchMatchesNormalizedArabic() {
        val db = OtiumDbHelper.getInstance(context).readableDatabase
        assertEquals(11, db.version)

        val uri = Uri.parse("file:///test_arabic_fts.pdf")
        store.putPageText(uri, 4, "هذا كِتَابٌ مُفِيدٌ في الفيزياء الحديثة ١٢٣")

        val docHits = store.searchFts("كتاب مفيد", uri = uri)
        assertEquals(1, docHits.size)
        assertEquals(4, docHits.first().pageIndex)
        assertEquals(uri.toString(), docHits.first().uriString)

        val globalHits = store.searchFts("123", uri = null)
        assertTrue(globalHits.any { it.uriString == uri.toString() && it.pageIndex == 4 })

        store.clearForDocument(uri)
        assertTrue(store.searchFts("كتاب", uri = uri).isEmpty())
    }

    @Test
    fun upgradeFromV10ToV11PreservesDocumentsAndEnablesFts() {
        val helper = OtiumDbHelper.getInstance(context)
        val db = helper.writableDatabase
        // Insert a v10-era document and run onUpgrade(db, 10, 11) idempotently
        db.execSQL(
            "INSERT OR REPLACE INTO ${OtiumDbHelper.TABLE_DOCUMENTS} " +
                "(${OtiumDbHelper.COL_DOC_URI}, ${OtiumDbHelper.COL_DOC_TITLE}, ${OtiumDbHelper.COL_DOC_TIMESTAMP}) " +
                "VALUES ('file:///legacy_v10.pdf', 'Legacy Book', 123456)"
        )
        helper.onUpgrade(db, 10, 11)

        db.rawQuery(
            "SELECT ${OtiumDbHelper.COL_DOC_TITLE} FROM ${OtiumDbHelper.TABLE_DOCUMENTS} WHERE ${OtiumDbHelper.COL_DOC_URI} = 'file:///legacy_v10.pdf'",
            null
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy Book", c.getString(0))
        }

        val uri = Uri.parse("file:///legacy_v10.pdf")
        store.putPageText(uri, 1, "مقدمة في علم الرياضيات")
        assertEquals(1, store.searchFts("الرياضيات", uri = uri).size)
    }
}
