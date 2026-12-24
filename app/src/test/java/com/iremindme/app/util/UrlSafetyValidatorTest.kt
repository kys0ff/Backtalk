package com.iremindme.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlSafetyValidatorTest {

    @Test
    fun `safe https domain has no warnings`() {
        val result = UrlSafetyValidator.assess("https://www.kotlinlang.org/docs/home.html")
        assertEquals(LinkRiskLevel.SAFE_HTTPS, result.riskLevel)
        assertTrue(result.isHttps)
        assertTrue(result.canFetchMetadata)
        assertEquals("kotlinlang.org", result.displayDomain)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `http url raises unencrypted caution`() {
        val result = UrlSafetyValidator.assess("http://example.com/page")
        assertEquals(LinkRiskLevel.CAUTION, result.riskLevel)
        assertFalse(result.isHttps)
        assertTrue(result.warnings.contains(LinkWarningReason.UNENCRYPTED_HTTP))
        assertTrue(result.canFetchMetadata)
    }

    @Test
    fun `unsafe schemes are blocked`() {
        listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "intent://scan/#Intent;scheme=zxing;end",
            "content://com.android.contacts/contacts",
            "data:text/html,<script>alert(1)</script>"
        ).forEach { raw ->
            val result = UrlSafetyValidator.assess(raw)
            assertEquals("Expected blocked for $raw", LinkRiskLevel.UNSAFE_BLOCKED, result.riskLevel)
            assertFalse("Expected canFetchMetadata=false for $raw", result.canFetchMetadata)
            assertFalse("Expected isSafeToOpenExternally=false for $raw", UrlSafetyValidator.isSafeToOpenExternally(raw))
        }
    }

    @Test
    fun `private and loopback hosts cannot be fetched`() {
        listOf(
            "http://localhost:8080/admin",
            "http://127.0.0.1/secret",
            "http://192.168.1.1/router",
            "http://10.0.0.5/internal",
            "http://172.16.0.1/status",
            "http://169.254.169.254/latest/meta-data/"
        ).forEach { raw ->
            val result = UrlSafetyValidator.assess(raw)
            assertTrue("Expected private host warning for $raw", result.warnings.contains(LinkWarningReason.PRIVATE_OR_LOCAL_HOST))
            assertFalse("Expected fetch blocked for $raw", result.canFetchMetadata)
        }
    }

    @Test
    fun `userinfo spoofing punycode and shorteners trigger warnings`() {
        val spoof = UrlSafetyValidator.assess("https://trusted.com@evil.example/login")
        assertTrue(spoof.warnings.contains(LinkWarningReason.USERINFO_SPOOFING))

        val puny = UrlSafetyValidator.assess("https://xn--pple-43d.com")
        assertTrue(puny.warnings.contains(LinkWarningReason.PUNYCODE_DOMAIN))

        val shortener = UrlSafetyValidator.assess("https://bit.ly/abc123")
        assertTrue(shortener.warnings.contains(LinkWarningReason.URL_SHORTENER))
    }
}
