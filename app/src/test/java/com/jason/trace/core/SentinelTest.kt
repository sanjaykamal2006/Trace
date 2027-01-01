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
    @Test fun `manifest restricts to local-first permissions only`() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).first { it.exists() }.readText()
        // INTERNET is used solely for opt-in direct device-to-mail IMAP sync;
        // invasive tracking permissions must never appear.
        listOf(
            "ACCESS_FINE_LOCATION",
            "ACCESS_COARSE_LOCATION",
            "READ_CONTACTS",
            "READ_CALL_LOG",
            "RECORD_AUDIO",
            "AD_ID"
        ).forEach { banned -> assertFalse(manifest.contains(banned)) }
    }
}
