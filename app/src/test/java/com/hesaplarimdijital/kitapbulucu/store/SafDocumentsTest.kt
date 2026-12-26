package com.hesaplarimdijital.kitapbulucu.store

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.InputStream

/** What a misbehaving provider does to the real [SafDocuments]. */
@RunWith(AndroidJUnit4::class)
class SafDocumentsTest {
    private val uri: Uri = Uri.parse("content://test/Babam.xlsx")
    private val resolver: ContentResolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
    private val documents = SafDocuments(resolver)

    @Test
    fun readsWhatTheProviderGives() {
        shadowOf(resolver).registerInputStream(uri, byteArrayOf(1, 2, 3).inputStream())
        assertArrayEquals(byteArrayOf(1, 2, 3), documents.readBytes(uri))
    }

    @Test
    fun anUnexpectedProviderErrorIsAnOrdinaryFailure() {
        shadowOf(resolver).registerInputStreamSupplier(uri) { throw IllegalStateException("provider") }
        assertFailure(DocumentFailure.IO) { documents.readBytes(uri) }
        shadowOf(resolver).registerInputStreamSupplier(uri) {
            object : InputStream() {
                override fun read(): Int = throw IllegalArgumentException("provider")
            }
        }
        assertFailure(DocumentFailure.IO) { documents.readBytes(uri) }
        shadowOf(resolver).registerOutputStreamSupplier(uri) { throw IllegalStateException("provider") }
        assertFailure(DocumentFailure.IO) { documents.writeBytes(uri, byteArrayOf(1)) }
    }

    @Test
    fun aLostPermissionKeepsItsOwnReason() {
        shadowOf(resolver).registerInputStreamSupplier(uri) { throw SecurityException("lost") }
        assertFailure(DocumentFailure.NO_PERMISSION) { documents.readBytes(uri) }
        shadowOf(resolver).registerOutputStreamSupplier(uri) { throw SecurityException("lost") }
        assertFailure(DocumentFailure.NO_PERMISSION) { documents.writeBytes(uri, byteArrayOf(1)) }
    }

    private fun assertFailure(expected: DocumentFailure, action: () -> Unit) {
        try {
            action()
        } catch (e: DocumentException) {
            assertEquals(expected, e.failure)
            return
        }
        fail("expected $expected")
    }
}
