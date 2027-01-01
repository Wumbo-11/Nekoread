package eu.kanade.tachiyomi.network

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import javax.net.ssl.SSLHandshakeException

class NetworkArmorTest {

    @Before
    fun setUp() {
        NetworkArmor.setAntiDpiEnabledForTest(true)
        NetworkArmor.resetHostOverridesForTest()
    }

    @After
    fun tearDown() {
        NetworkArmor.setAntiDpiEnabledForTest(true)
        NetworkArmor.resetHostOverridesForTest()
    }

    /** Builds a realistic minimal RFC 5246/8446 TLS ClientHello record with an SNI extension. */
    private fun buildClientHelloRecord(host: String): ByteArray {
        val hostBytes = host.toByteArray(Charsets.US_ASCII)
        // SNI extension body: list_len(2) + type(1=0x00) + name_len(2) + host
        val sniEntryLen = 1 + 2 + hostBytes.size
        val sniExtData = ByteArrayOutputStream().apply {
            write((sniEntryLen ushr 8) and 0xFF)
            write(sniEntryLen and 0xFF)
            write(0x00)
            write((hostBytes.size ushr 8) and 0xFF)
            write(hostBytes.size and 0xFF)
            write(hostBytes)
        }.toByteArray()

        // Extensions block: SNI ext (type=0x0000) + dummy ALPN ext (type=0x0010)
        val extensions = ByteArrayOutputStream().apply {
            write(0x00); write(0x00) // SNI type
            write((sniExtData.size ushr 8) and 0xFF)
            write(sniExtData.size and 0xFF)
            write(sniExtData)
            write(0x00); write(0x10) // dummy ALPN
            write(0x00); write(0x02)
            write(0x00); write(0x00)
        }.toByteArray()

        val body = ByteArrayOutputStream().apply {
            write(0x03); write(0x03) // ClientVersion TLS 1.2
            write(ByteArray(32) { 0x42 }) // Random
            write(0x00) // Session ID len = 0
            write(0x00); write(0x02); write(0x13); write(0x01) // Cipher suites (1 suite)
            write(0x01); write(0x00) // Compression methods (null)
            write((extensions.size ushr 8) and 0xFF)
            write(extensions.size and 0xFF)
            write(extensions)
        }.toByteArray()

        val handshake = ByteArrayOutputStream().apply {
            write(0x01) // HandshakeType = ClientHello
            write((body.size ushr 16) and 0xFF)
            write((body.size ushr 8) and 0xFF)
            write(body.size and 0xFF)
            write(body)
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            write(0x16) // ContentType = Handshake
            write(0x03); write(0x01) // Record legacy version TLS 1.0
            write((handshake.size ushr 8) and 0xFF)
            write(handshake.size and 0xFF)
            write(handshake)
        }.toByteArray()
    }

    @Test
    fun parsesSniAndSplitsRightThroughHostnameInTlsRecordSplit() {
        val record = buildClientHelloRecord("voratoon.co")
        val recordLen = ((record[3].toInt() and 0xFF) shl 8) or (record[4].toInt() and 0xFF)
        val payload = record.copyOfRange(5, 5 + recordLen)

        val info = DpiBypassClientHelloSplitter.findSniSplitInfo(payload)
        assertNotNull(info)
        assertEquals("voratoon.co", info!!.host)

        val (r1, r2) = DpiBypassClientHelloSplitter.splitTlsRecord(record, recordLen, info.splitOffsetInPayload)

        // Both fragments must be valid TLS Handshake records (0x16 0x03 0x01 + 2-byte len)
        assertEquals(0x16.toByte(), r1[0])
        assertEquals(0x03.toByte(), r1[1])
        assertEquals(0x16.toByte(), r2[0])
        assertEquals(0x03.toByte(), r2[1])

        val len1 = ((r1[3].toInt() and 0xFF) shl 8) or (r1[4].toInt() and 0xFF)
        val len2 = ((r2[3].toInt() and 0xFF) shl 8) or (r2[4].toInt() and 0xFF)
        assertEquals(r1.size - 5, len1)
        assertEquals(r2.size - 5, len2)
        assertEquals(recordLen, len1 + len2)

        // Neither fragment may contain the full hostname "voratoon.co" intact!
        val r1Str = String(r1, Charsets.ISO_8859_1)
        val r2Str = String(r2, Charsets.ISO_8859_1)
        assertFalse("First TLS record must not contain full SNI", r1Str.contains("voratoon.co"))
        assertFalse("Second TLS record must not contain full SNI", r2Str.contains("voratoon.co"))

        // Reassembled handshake payload must match original byte-for-byte
        val reassembled = ByteArray(len1 + len2)
        System.arraycopy(r1, 5, reassembled, 0, len1)
        System.arraycopy(r2, 5, reassembled, len1, len2)
        assertArrayEquals(payload, reassembled)
    }

    @Test
    fun dpiBypassOutputStreamSplitsHeaderAndBodyWriteAndPassesSubsequentTrafficThrough() {
        val writes = mutableListOf<ByteArray>()
        val recorder = object : OutputStream() {
            override fun write(b: Int) { writes.add(byteArrayOf(b.toByte())) }
            override fun write(b: ByteArray, off: Int, len: Int) {
                writes.add(b.copyOfRange(off, off + len))
            }
        }

        val stream = DpiBypassOutputStream(
            socket = null,
            out = recorder,
            modeProvider = { DpiBypassMode.TLS_RECORD_SPLIT },
            interFragmentDelayMs = 0L,
        )

        val record = buildClientHelloRecord("api.mangadex.org")
        // Simulate caller writing 5-byte TLS header separately from body
        stream.write(record, 0, 5)
        assertTrue("Header alone should buffer until full record arrives", writes.isEmpty())
        stream.write(record, 5, record.size - 5)

        assertEquals("ClientHello should be emitted as 2 split writes", 2, writes.size)
        assertFalse(String(writes[0], Charsets.ISO_8859_1).contains("api.mangadex.org"))
        assertFalse(String(writes[1], Charsets.ISO_8859_1).contains("api.mangadex.org"))

        // Subsequent writes (application data) must pass straight through untouched
        val appData = byteArrayOf(0x17, 0x03, 0x03, 0x00, 0x04, 1, 2, 3, 4)
        stream.write(appData)
        assertEquals(3, writes.size)
        assertArrayEquals(appData, writes[2])
    }

    @Test
    fun plainHttpPassesStraightThroughUnmodified() {
        val writes = mutableListOf<ByteArray>()
        val recorder = object : OutputStream() {
            override fun write(b: Int) { writes.add(byteArrayOf(b.toByte())) }
            override fun write(b: ByteArray, off: Int, len: Int) {
                writes.add(b.copyOfRange(off, off + len))
            }
        }
        val stream = DpiBypassOutputStream(socket = null, out = recorder, interFragmentDelayMs = 0L)
        val http = "GET / HTTP/1.1\r\nHost: example.com\r\n\r\n".toByteArray()
        stream.write(http)
        assertEquals(1, writes.size)
        assertArrayEquals(http, writes[0])
    }

    @Test
    fun hostDowngradeProgressesCleanlyAndSkipsLocalHosts() {
        assertEquals(DpiBypassMode.DIRECT, NetworkArmor.modeForHost("localhost"))
        assertEquals(DpiBypassMode.DIRECT, NetworkArmor.modeForHost("127.0.0.1"))
        assertEquals(DpiBypassMode.DIRECT, NetworkArmor.modeForHost("192.168.1.1"))
        assertEquals(DpiBypassMode.TLS_RECORD_SPLIT, NetworkArmor.modeForHost("voratoon.co"))

        assertTrue(NetworkArmor.downgradeHost("voratoon.co"))
        assertEquals(DpiBypassMode.TCP_SPLIT, NetworkArmor.modeForHost("voratoon.co"))

        assertTrue(NetworkArmor.downgradeHost("voratoon.co"))
        assertEquals(DpiBypassMode.DIRECT, NetworkArmor.modeForHost("voratoon.co"))

        assertFalse(NetworkArmor.downgradeHost("voratoon.co"))
    }

    @Test
    fun sslErrorClassifierDistinguishesIspResetFromProtocolAlert() {
        val ispReset = SSLHandshakeException("SSL handshake aborted: I/O error during system call, Connection reset by peer")
        assertFalse(NetworkArmor.shouldDowngradeOnSslError(ispReset))

        val decodeAlert = SSLHandshakeException("javax.net.ssl.SSLProtocolException: SSL_PROTOCOL_ERROR: decode_error")
        assertTrue(NetworkArmor.shouldDowngradeOnSslError(decodeAlert))
    }
}
