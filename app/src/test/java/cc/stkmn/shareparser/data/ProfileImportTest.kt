package cc.stkmn.shareparser.data

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class ProfileImportTest {
    @Test fun countsBytesAcrossChunks() {
        val value = "a".repeat(8191) + "ä"
        assertEquals(value, readProfileImport(value.byteInputStream(), 8193))
        assertFailsWith<IllegalArgumentException> { readProfileImport(value.byteInputStream(), 8192) }
    }

    @Test fun rejectsMalformedUtf8() {
        assertFailsWith<java.nio.charset.CharacterCodingException> {
            readProfileImport(byteArrayOf(0xc3.toByte()).inputStream())
        }
    }
}
