package com.jason.trace.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SentinelTest {
    @Test fun `sentinels flagged real merchants not`() {
        listOf("(unknown)", "NA", "UPI", "payment", "", null, "---")
            .forEach { assertTrue(MerchantMemory.isSentinel(it)) }
        listOf("Bank Bazaar", "Swiggy", "Accountants Inc")
            .forEach { assertFalse(MerchantMemory.isSentinel(it)) }
    }
    @Test fun `manifest has no internet permission`() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).first { it.exists() }.readText()
        assertFalse(manifest.contains("android.permission.INTERNET"))
    }
}
