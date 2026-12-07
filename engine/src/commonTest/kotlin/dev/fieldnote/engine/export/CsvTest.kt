package dev.fieldnote.engine.export

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CsvTest {
    @Test
    fun plainFieldsAreUnquoted() {
        assertEquals("abc", Csv.escape("abc"))
        assertEquals("", Csv.escape(""))
    }

    @Test
    fun specialCharactersAreQuoted() {
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.escape("say \"hi\""))
        assertEquals("\"line1\nline2\"", Csv.escape("line1\nline2"))
        assertEquals("\"a\r\nb\"", Csv.escape("a\r\nb"))
        assertEquals("\" padded \"", Csv.escape(" padded "))
    }

    @Test
    fun documentUsesCrlfAndOptionalByteOrderMark() {
        val document = Csv.document(listOf("a", "b"), listOf(listOf("1", "x,y")))
        assertTrue(document.startsWith(Csv.BYTE_ORDER_MARK))
        assertEquals("a,b\r\n1,\"x,y\"\r\n", document.removePrefix(Csv.BYTE_ORDER_MARK))
        assertEquals("a\r\n", Csv.document(listOf("a"), emptyList(), byteOrderMark = false))
    }
}
