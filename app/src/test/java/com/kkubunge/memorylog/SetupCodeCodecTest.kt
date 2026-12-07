package com.kkubunge.memorylog

import com.kkubunge.memorylog.model.SetupPayload
import com.kkubunge.memorylog.util.SetupCodeCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SetupCodeCodecTest {
    @Test
    fun `encode and decode setup code roundtrip`() {
        val original = SetupPayload(
            repo = "kkubunge/MemoryLog-Data",
            branch = "main",
            token = "test_token_value_12345",
        )
        val code = SetupCodeCodec.encodeToCode(original)
        val decoded = SetupCodeCodec.decode(code)
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `decode deep link memorylog setup uri`() {
        val original = SetupPayload(
            repo = "kkubunge/MemoryLog-Data",
            branch = "main",
            token = "sample_pat_abc",
        )
        val uri = SetupCodeCodec.encodeToDeepLink(original)
        val decoded = SetupCodeCodec.decode(uri)
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `invalid input returns null safely`() {
        assertNull(SetupCodeCodec.decode(""))
        assertNull(SetupCodeCodec.decode("not_valid_base64_or_json"))
        assertNull(SetupCodeCodec.decode("memorylog://setup?other=123"))
    }
}
