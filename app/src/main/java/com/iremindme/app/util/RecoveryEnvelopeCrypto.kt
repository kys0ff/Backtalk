package com.iremindme.app.util

import java.security.SecureRandom
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import android.util.Base64

/**
 * Cross-device recoverable master-key envelope.
 *
 * Because Android Keystore keys do not restore across devices via Android Auto Backup,
 * the 256-bit vault master key is wrapped inside a password/recovery-phrase-encrypted
 * [RecoveryEnvelope] using [VaultCrypto] (AES-256-GCM + PBKDF2-HMAC-SHA256).
 *
 * Note: Losing the recovery phrase/password makes this envelope permanently unrecoverable.
 */
@Serializable
data class RecoveryEnvelope(
    val version: Int = 1,
    val createdAt: Long,
    val hint: String? = null,
    val wrappedMasterKeyBase64: String
)

object RecoveryEnvelopeCrypto {
    private val json = Json { ignoreUnknownKeys = true }
    private val WORD_LIST = listOf(
        "amber", "anchor", "atlas", "aurora", "bamboo", "beacon", "breeze", "canyon",
        "cedar", "cipher", "cloud", "compass", "coral", "crest", "dawn", "delta",
        "echo", "ember", "falcon", "fern", "fjord", "forest", "glacier", "granite",
        "harbor", "horizon", "indigo", "island", "jade", "jasmine", "kestrel", "lagoon",
        "lantern", "meadow", "meteor", "mist", "nebula", "nectar", "oak", "obsidian",
        "oasis", "orbit", "pebble", "phoenix", "pine", "prism", "quartz", "raven",
        "ridge", "river", "saffron", "sequoia", "shadow", "silver", "solstice", "spark",
        "spruce", "summit", "timber", "topaz", "trail", "valley", "verge", "willow"
    )
    private val secureRandom = SecureRandom()

    fun generateRecoveryPhrase(wordCount: Int = 12): String {
        require(wordCount >= 8) { "Recovery phrase must be at least 8 words" }
        return (1..wordCount).joinToString(" ") {
            WORD_LIST[secureRandom.nextInt(WORD_LIST.size)]
        }
    }

    fun sealMasterKey(
        masterKey: ByteArray,
        recoveryCredential: CharArray,
        hint: String? = null,
        createdAt: Long = System.currentTimeMillis(),
        kdfIterations: Int = 210_000
    ): RecoveryEnvelope {
        require(recoveryCredential.isNotEmpty()) { "Recovery credential cannot be empty" }
        val wrapped = VaultCrypto.encrypt(masterKey, recoveryCredential, iterations = kdfIterations)
        return RecoveryEnvelope(
            version = 1,
            createdAt = createdAt,
            hint = hint?.trim()?.takeIf { it.isNotEmpty() },
            wrappedMasterKeyBase64 = java.util.Base64.getEncoder().encodeToString(wrapped)
        )
    }

    fun openMasterKey(
        envelope: RecoveryEnvelope,
        recoveryCredential: CharArray,
        kdfIterations: Int = 210_000
    ): Result<ByteArray> = runCatching {
        require(envelope.version == 1) { "Unsupported recovery envelope version: ${envelope.version}" }
        val wrapped = java.util.Base64.getDecoder().decode(envelope.wrappedMasterKeyBase64)
        VaultCrypto.decrypt(wrapped, recoveryCredential, iterations = kdfIterations)
    }

    fun serialize(envelope: RecoveryEnvelope): String = json.encodeToString(envelope)

    fun deserialize(raw: String): RecoveryEnvelope = json.decodeFromString(raw)
}
