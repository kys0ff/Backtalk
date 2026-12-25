package com.iremindme.app.util

import java.net.InetAddress
import java.net.URI
import java.util.Locale

enum class LinkRiskLevel {
    SAFE_HTTPS,
    CAUTION,
    UNSAFE_BLOCKED
}

enum class LinkWarningReason(val label: String) {
    UNSUPPORTED_SCHEME("Unsupported or unsafe link scheme"),
    INVALID_URL("Malformed URL"),
    UNENCRYPTED_HTTP("Unencrypted HTTP connection"),
    USERINFO_SPOOFING("Contains '@' before host and may disguise the destination"),
    IP_LITERAL_HOST("Uses raw IP address instead of a domain"),
    PRIVATE_OR_LOCAL_HOST("Points to a local or private network address"),
    PUNYCODE_DOMAIN("Uses internationalized punycode characters (xn--)"),
    URL_SHORTENER("Shortened URL hides the final destination")
}

data class LinkSafetyAssessment(
    val normalizedUrl: String,
    val scheme: String?,
    val host: String?,
    val displayDomain: String,
    val isHttps: Boolean,
    val riskLevel: LinkRiskLevel,
    val warnings: List<LinkWarningReason>
) {
    val isBlocked: Boolean get() = riskLevel == LinkRiskLevel.UNSAFE_BLOCKED
    val canFetchMetadata: Boolean get() = !isBlocked && !warnings.contains(LinkWarningReason.PRIVATE_OR_LOCAL_HOST)
}

object UrlSafetyValidator {

    private val ALLOWED_SCHEMES = setOf("http", "https")

    private val SHORTENER_DOMAINS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd",
        "buff.ly", "shorturl.at", "rebrand.ly", "rb.gy", "cutt.ly",
        "tiny.cc", "lnkd.in", "youtu.be", "fb.me"
    )

    private val IPV4_REGEX = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun assess(rawUrl: String): LinkSafetyAssessment {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return LinkSafetyAssessment(
                normalizedUrl = trimmed,
                scheme = null,
                host = null,
                displayDomain = "Invalid link",
                isHttps = false,
                riskLevel = LinkRiskLevel.UNSAFE_BLOCKED,
                warnings = listOf(LinkWarningReason.INVALID_URL)
            )
        }

        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return LinkSafetyAssessment(
                normalizedUrl = trimmed,
                scheme = null,
                host = null,
                displayDomain = trimmed.take(48),
                isHttps = false,
                riskLevel = LinkRiskLevel.UNSAFE_BLOCKED,
                warnings = listOf(LinkWarningReason.INVALID_URL)
            )

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme == null || scheme !in ALLOWED_SCHEMES) {
            return LinkSafetyAssessment(
                normalizedUrl = trimmed,
                scheme = scheme,
                host = uri.host,
                displayDomain = scheme ?: "Unknown",
                isHttps = false,
                riskLevel = LinkRiskLevel.UNSAFE_BLOCKED,
                warnings = listOf(LinkWarningReason.UNSUPPORTED_SCHEME)
            )
        }

        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')
        if (host.isNullOrBlank()) {
            return LinkSafetyAssessment(
                normalizedUrl = trimmed,
                scheme = scheme,
                host = null,
                displayDomain = trimmed.take(48),
                isHttps = false,
                riskLevel = LinkRiskLevel.UNSAFE_BLOCKED,
                warnings = listOf(LinkWarningReason.INVALID_URL)
            )
        }

        val warnings = mutableListOf<LinkWarningReason>()
        val isHttps = scheme == "https"
        if (!isHttps) {
            warnings += LinkWarningReason.UNENCRYPTED_HTTP
        }

        if (!uri.rawUserInfo.isNullOrEmpty()) {
            warnings += LinkWarningReason.USERINFO_SPOOFING
        }

        val cleanDisplayDomain = host.removePrefix("www.")
        val isIpLiteral = isIpAddressLiteral(host)
        if (isIpLiteral) {
            warnings += LinkWarningReason.IP_LITERAL_HOST
        }

        if (isPrivateOrLocalHost(host)) {
            warnings += LinkWarningReason.PRIVATE_OR_LOCAL_HOST
        }

        if (host.split('.').any { it.startsWith("xn--") }) {
            warnings += LinkWarningReason.PUNYCODE_DOMAIN
        }

        if (cleanDisplayDomain in SHORTENER_DOMAINS) {
            warnings += LinkWarningReason.URL_SHORTENER
        }

        val riskLevel = when {
            warnings.isEmpty() -> LinkRiskLevel.SAFE_HTTPS
            else -> LinkRiskLevel.CAUTION
        }

        return LinkSafetyAssessment(
            normalizedUrl = uri.toString(),
            scheme = scheme,
            host = host,
            displayDomain = cleanDisplayDomain,
            isHttps = isHttps,
            riskLevel = riskLevel,
            warnings = warnings
        )
    }

    fun isSafeForNetworkFetch(rawUrl: String): Boolean {
        val assessment = assess(rawUrl)
        return assessment.canFetchMetadata
    }

    fun isSafeToOpenExternally(rawUrl: String): Boolean {
        return !assess(rawUrl).isBlocked
    }

    private fun isIpAddressLiteral(host: String): Boolean {
        val stripped = host.removePrefix("[").removeSuffix("]")
        val ipv4 = IPV4_REGEX.matchEntire(stripped)
        if (ipv4 != null) {
            return ipv4.groupValues.drop(1).all { octet ->
                val n = octet.toIntOrNull()
                n != null && n in 0..255
            }
        }
        return stripped.contains(':')
    }

    fun isPrivateOrLocalHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.ROOT).removePrefix("[").removeSuffix("]").trimEnd('.')
        if (normalized == "localhost" || normalized.endsWith(".localhost") || normalized.endsWith(".local")) {
            return true
        }

        val ipv4 = IPV4_REGEX.matchEntire(normalized)
        if (ipv4 != null) {
            val parts = ipv4.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (parts.size == 4 && parts.all { it in 0..255 }) {
                val (a, b) = parts
                return a == 0 ||
                    a == 10 ||
                    a == 127 ||
                    (a == 169 && b == 254) ||
                    (a == 172 && b in 16..31) ||
                    (a == 192 && b == 168) ||
                    (a == 100 && b in 64..127)
            }
        }

        if (normalized.contains(':')) {
            return runCatching {
                val addr = InetAddress.getByName(normalized)
                addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress ||
                    normalized.startsWith("fc") ||
                    normalized.startsWith("fd")
            }.getOrDefault(true)
        }

        return false
    }
}
