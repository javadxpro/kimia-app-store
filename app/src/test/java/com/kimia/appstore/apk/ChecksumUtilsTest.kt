package com.kimia.appstore.apk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecksumUtilsTest {
    @Test fun computesStandardSha256() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ChecksumUtils.sha256("abc".toByteArray()),
        )
        assertTrue(ChecksumUtils.isSha256("a".repeat(64)))
    }
}
