package com.example

import com.example.config.ConfigCodec
import com.example.data.local.ConfigEntity
import com.example.logging.TunnelLogBus
import com.example.model.ProtocolType
import com.example.payload.PayloadEngine
import com.example.security.PasswordCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DroidTunnelUnitTest {

    @Test
    fun payloadEngine_rendersVariablesAndValidatesConnectRequest() {
        val template = "CONNECT [host_port] [protocol][crlf]Host: [sni][crlf]User-Agent: [ua][crlf][crlf]"
        val rendered = PayloadEngine.render(
            template = template,
            host = "vpn.example.org",
            port = 443,
            sni = "edge.example.org",
        )
        assertTrue(rendered.startsWith("CONNECT vpn.example.org:443 HTTP/1.1\r\n"))
        assertTrue(rendered.contains("Host: edge.example.org\r\n"))
        assertTrue(rendered.endsWith("\r\n\r\n"))

        val validation = PayloadEngine.validate(template, sampleHost = "vpn.example.org", samplePort = 443)
        assertTrue(validation.isValid)
        assertTrue(validation.errors.isEmpty())
    }

    @Test
    fun payloadEngine_detectsInvalidRequestLine() {
        val validation = PayloadEngine.validate("INVALID_HEADER_ONLY[crlf]")
        assertFalse(validation.isValid)
        assertTrue(validation.errors.isNotEmpty())
    }

    @Test
    fun tunnelLogBus_redactsSensitiveCredentials() {
        val raw = "Auth password=superSecret123 Authorization: Bearer abcdefghijklmnop token=xyz789"
        val redacted = TunnelLogBus.redact(raw)
        assertFalse(redacted.contains("superSecret123"))
        assertFalse(redacted.contains("abcdefghijklmnop"))
        assertFalse(redacted.contains("xyz789"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun configCodec_roundTripsStandardDrCfgAndStripsSecrets() {
        val cfg = ConfigEntity(
            name = "Test HTTP Profile",
            description = "Authorized test node",
            protocol = ProtocolType.HTTPS_PROXY.name,
            serverHost = "proxy.example.org",
            serverPort = 443,
            sniHost = "proxy.example.org",
            payloadText = PayloadEngine.presetPayloads.first().third,
        )
        val exported = ConfigCodec.exportToDrCfg(cfg, includeSecrets = false)
        assertTrue(exported.contains("\"format\": \"droid-tunnel-drcfg\""))
        assertTrue(exported.contains("\"secretsStripped\": true"))

        val preview = ConfigCodec.parseAndPreview(exported)
        assertTrue(preview.isValid)
        assertEquals(ProtocolType.HTTPS_PROXY, preview.protocol)
        assertEquals("proxy.example.org", preview.host)
        assertEquals(443, preview.port)
    }

    @Test
    fun configCodec_parsesWireGuardConfAndRedactsPrivateKey() {
        val conf = """
            [Interface]
            PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
            Address = 10.0.0.2/32

            [Peer]
            PublicKey = BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=
            Endpoint = wg.example.org:51820
        """.trimIndent()

        val preview = ConfigCodec.parseAndPreview(conf)
        assertTrue(preview.isValid)
        assertEquals(ProtocolType.WIREGUARD, preview.protocol)
        assertEquals("wg.example.org", preview.host)
        assertEquals(51820, preview.port)
        assertFalse(preview.rawSanitized.contains("AAAA"))
    }

    @Test
    fun passwordCrypto_encryptsAndDecryptsDrCfgEnvelope() {
        val secretJson = """{"format":"droid-tunnel-drcfg","server":{"host":"edge.example.org","secret":"top-secret-pw"}}"""
        val envelope = PasswordCrypto.encryptToEnvelope(secretJson, "strongPass123!")
        assertTrue(PasswordCrypto.isEncryptedEnvelope(envelope))
        assertFalse(envelope.contains("top-secret-pw"))

        val badResult = PasswordCrypto.decryptEnvelope(envelope, "wrongPass123!")
        assertTrue(badResult.isFailure)

        val goodResult = PasswordCrypto.decryptEnvelope(envelope, "strongPass123!")
        assertTrue(goodResult.isSuccess)
        assertEquals(secretJson, goodResult.getOrNull())
    }

    @Test
    fun configCodec_requestsPassphraseAndUnlocksGeneratedKey() {
        val key = PasswordCrypto.generateStrongPassphrase()
        assertEquals(2048, key.length)
        assertTrue(key.any { it in 'A'..'Z' })
        assertTrue(key.any { it in 'a'..'z' })
        assertTrue(key.any { it in '0'..'9' })
        assertTrue(key.any { !it.isLetterOrDigit() })
        assertTrue(PasswordCrypto.estimateEntropyBits(key) > 12000)

        val cfg = ConfigEntity(
            name = "Private Node",
            protocol = ProtocolType.HTTPS_PROXY.name,
            serverHost = "priv.example.org",
            serverPort = 443,
        )
        val encrypted = ConfigCodec.exportEncryptedDrCfg(cfg, key)
        assertTrue(encrypted.contains("\"format\": \"drcfg-encrypted-v2\""))
        assertTrue(encrypted.contains("\"cipher\": \"DUAL-AES-256-GCM\""))
        assertTrue(encrypted.contains("\"iterations\": 600000"))

        val lockedPreview = ConfigCodec.parseAndPreview(encrypted)
        assertTrue(lockedPreview.isEncrypted)
        assertFalse(lockedPreview.isValid)

        val wrongPreview = ConfigCodec.parseAndPreview(encrypted, "wrong-key-123456")
        assertTrue(wrongPreview.isEncrypted)
        assertFalse(wrongPreview.isValid)

        // Header AAD tampering must fail decryption
        val tampered = encrypted.replace("\"iterations\": 600000", "\"iterations\": 600001")
        assertTrue(PasswordCrypto.decryptEnvelope(tampered, key).isFailure)

        val unlockedPreview = ConfigCodec.parseAndPreview(encrypted, key)
        assertTrue(unlockedPreview.isEncrypted)
        assertTrue(unlockedPreview.isValid)
        assertEquals("priv.example.org", unlockedPreview.host)
    }
}
