package eu.kanade.tachiyomi.network

import android.content.Context
import android.content.SharedPreferences
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import org.conscrypt.Conscrypt
import java.io.ByteArrayOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.SocketAddress
import java.net.UnknownHostException
import java.nio.channels.SocketChannel
import java.security.KeyStore
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Built-in DNS-over-HTTPS (DoH) providers with hardcoded bootstrap IPs so ISP DNS poisoning
 * can never hijack the DoH endpoint itself.
 */
enum class DohProvider(
    val id: String,
    val label: String,
    val url: String,
    val bootstrapIps: List<String>,
) {
    CLOUDFLARE(
        id = "cloudflare",
        label = "Cloudflare (1.1.1.1)",
        url = "https://cloudflare-dns.com/dns-query",
        bootstrapIps = listOf("1.1.1.1", "1.0.0.1", "162.159.36.1", "162.159.46.1"),
    ),
    GOOGLE(
        id = "google",
        label = "Google (8.8.8.8)",
        url = "https://dns.google/dns-query",
        bootstrapIps = listOf("8.8.8.8", "8.8.4.4"),
    ),
    ADGUARD(
        id = "adguard",
        label = "AdGuard DNS",
        url = "https://dns.adguard-dns.com/dns-query",
        bootstrapIps = listOf("94.140.14.14", "94.140.15.15"),
    ),
    QUAD9(
        id = "quad9",
        label = "Quad9 (9.9.9.9)",
        url = "https://dns.quad9.net/dns-query",
        bootstrapIps = listOf("9.9.9.9", "149.112.112.112"),
    ),
    SYSTEM(
        id = "system",
        label = "System DNS (Off)",
        url = "",
        bootstrapIps = emptyList(),
    );

    companion object {
        fun fromId(id: String?): DohProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CLOUDFLARE
    }
}

/**
 * Per-host TLS ClientHello DPI bypass strategy.
 *
 * - [TLS_RECORD_SPLIT]: splits the TLS ClientHello record into two RFC-compliant TLS Handshake
 *   records right across the middle of the SNI hostname, transmitted as separate TCP segments
 *   with TCP_NODELAY. Defeats both stateless single-packet SNI filters and stateful DPI boxes
 *   that inspect only the first TLS record.
 * - [TCP_SPLIT]: keeps the TLS record header untouched and splits the TCP write right across
 *   the SNI hostname. Used automatically if a quirky server rejects multi-record ClientHello.
 * - [DIRECT]: sends the ClientHello unmodified (used for localhost/LAN/IPs or when disabled).
 */
enum class DpiBypassMode {
    TLS_RECORD_SPLIT,
    TCP_SPLIT,
    DIRECT,
}

/**
 * Permanent 3-layer network armor shared by EVERY OkHttpClient in NekoRead (extensions, Coil
 * covers/pages, MangaDex, repo/APK downloader, updater, and translator):
 *
 * 1. **Bundled Conscrypt TLS 1.3 + EngineSocket**: brings modern TLS 1.3 & cipher suites to
 *    older Android devices (e.g. Android 9/API 28 where system BoringSSL only supports TLS 1.2
 *    and fails on TLS 1.3-only hosts like api.mangadex.org). Enabling Conscrypt's EngineSocket
 *    ensures every TLS record flows through `Socket.getOutputStream()` instead of bypassing the
 *    Java socket layer via raw native FileDescriptor.
 * 2. **Anti-DPI TLS ClientHello Fragmentation ([DpiBypassSocketFactory])**: splits the first
 *    outgoing TLS ClientHello across the SNI hostname so ISP DPI filters cannot match blocked
 *    domains and inject `Connection reset by peer` TCP RST packets. Includes automatic per-host
 *    downgrade if any legacy server dislikes split TLS records.
 * 3. **Resilient DNS-over-HTTPS ([ResilientDohDns])**: encrypts DNS lookups with hardcoded
 *    bootstrap IPs, fast IPv4 preference, in-memory TTL cache, and automatic failover
 *    (primary DoH -> secondary DoH -> system DNS) so DNS poisoning is defeated without ever
 *    stranding the user on captive portals or restricted Wi-Fi.
 *
 * Both the SocketFactory and Dns instances read live volatile settings, so toggling Anti-DPI or
 * switching DoH providers in Settings applies immediately to ALL clients (including already-
 * loaded Tachiyomi/Keiyoushi extensions) without requiring an app restart.
 */
object NetworkArmor {

    private const val PREFS_NAME = "nekoread_settings"
    private const val KEY_ANTI_DPI = "network_anti_dpi"
    private const val KEY_DOH_PROVIDER = "network_doh_provider"

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    var antiDpiEnabled: Boolean = true
        private set

    @Volatile
    var dohProvider: DohProvider = DohProvider.CLOUDFLARE
        private set

    private val hostModeOverrides = ConcurrentHashMap<String, DpiBypassMode>()
    private val trackedPools = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<ConnectionPool, Boolean>()))

    private val tlsComponents: Pair<SSLSocketFactory, X509TrustManager>? by lazy {
        buildConscryptTls()
    }

    private val connectionSpecs: List<ConnectionSpec> = listOf(
        ConnectionSpec.MODERN_TLS,
        ConnectionSpec.COMPATIBLE_TLS,
        ConnectionSpec.CLEARTEXT,
    )

    val socketFactory: SocketFactory = DpiBypassSocketFactory()
    val dns: Dns = ResilientDohDns()

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        antiDpiEnabled = sp.getBoolean(KEY_ANTI_DPI, true)
        dohProvider = DohProvider.fromId(sp.getString(KEY_DOH_PROVIDER, DohProvider.CLOUDFLARE.id))
    }

    fun setAntiDpiEnabled(enabled: Boolean) {
        antiDpiEnabled = enabled
        prefs?.edit()?.putBoolean(KEY_ANTI_DPI, enabled)?.apply()
        hostModeOverrides.clear()
        evictAllPools()
    }

    fun setDohProvider(provider: DohProvider) {
        dohProvider = provider
        prefs?.edit()?.putString(KEY_DOH_PROVIDER, provider.id)?.apply()
        (dns as? ResilientDohDns)?.clearCache()
        evictAllPools()
    }

    fun trackConnectionPool(pool: ConnectionPool) {
        trackedPools.add(pool)
    }

    private fun evictAllPools() {
        val snapshot = synchronized(trackedPools) { trackedPools.toList() }
        for (pool in snapshot) {
            runCatching { pool.evictAll() }
        }
    }

    /**
     * Equips any [OkHttpClient.Builder] with Conscrypt TLS 1.3 (EngineSocket), Anti-DPI
     * ClientHello fragmentation, and Resilient DoH.
     */
    fun applyTo(builder: OkHttpClient.Builder, includeDoh: Boolean = true): OkHttpClient.Builder {
        builder.socketFactory(socketFactory)
        builder.connectionSpecs(connectionSpecs)
        tlsComponents?.let { (sslFactory, trustManager) ->
            builder.sslSocketFactory(sslFactory, trustManager)
        }
        if (includeDoh) {
            builder.dns(dns)
        }
        return builder
    }

    internal fun modeForHost(host: String?): DpiBypassMode {
        if (!antiDpiEnabled) return DpiBypassMode.DIRECT
        if (host.isNullOrBlank() || isLocalOrIpHost(host)) return DpiBypassMode.DIRECT
        return hostModeOverrides[host.lowercase()] ?: DpiBypassMode.TLS_RECORD_SPLIT
    }

    /**
     * Downgrades a specific host one step (`TLS_RECORD_SPLIT` -> `TCP_SPLIT` -> `DIRECT`).
     * Returns `true` if a downgrade happened and the caller should retry the request.
     */
    fun downgradeHost(host: String): Boolean {
        if (!antiDpiEnabled || host.isBlank() || isLocalOrIpHost(host)) return false
        val key = host.lowercase()
        val current = hostModeOverrides[key] ?: DpiBypassMode.TLS_RECORD_SPLIT
        val next = when (current) {
            DpiBypassMode.TLS_RECORD_SPLIT -> DpiBypassMode.TCP_SPLIT
            DpiBypassMode.TCP_SPLIT -> DpiBypassMode.DIRECT
            DpiBypassMode.DIRECT -> return false
        }
        hostModeOverrides[key] = next
        evictAllPools()
        return true
    }

    /**
     * Returns true when [e] looks like a server-side TLS protocol/record rejection (where
     * downgrading record splitting can help) rather than an ISP reset or timeout.
     */
    fun shouldDowngradeOnSslError(e: SSLException): Boolean {
        val msg = generateSequence<Throwable>(e) { it.cause }
            .mapNotNull { it.message?.lowercase() }
            .joinToString(" | ")
        if ("connection reset" in msg || "broken pipe" in msg || "timed out" in msg || "eof" in msg) {
            return false
        }
        return "decode_error" in msg ||
            "unexpected_message" in msg ||
            "record_overflow" in msg ||
            "handshake_failure" in msg ||
            "internal_error" in msg ||
            "bad_record_mac" in msg ||
            "protocol_version" in msg
    }

    internal fun resetHostOverridesForTest() {
        hostModeOverrides.clear()
    }

    internal fun setAntiDpiEnabledForTest(enabled: Boolean) {
        antiDpiEnabled = enabled
    }

    internal fun isLocalOrIpHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h.isEmpty() || h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".internal")) {
            return true
        }
        if (":" in h) return true // IPv6 literal
        // IPv4 literal check (digits and dots only)
        if (h.all { it in '0'..'9' || it == '.' } && h.count { it == '.' } == 3) {
            return true
        }
        return false
    }

    private fun buildConscryptTls(): Pair<SSLSocketFactory, X509TrustManager>? {
        return try {
            val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as KeyStore?)
            val trustManager = tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                ?: return null

            if (Conscrypt.isAvailable()) {
                val provider = Conscrypt.newProvider()
                val sslContext = SSLContext.getInstance("TLS", provider)
                sslContext.init(null, arrayOf(trustManager), null)
                val factory = sslContext.socketFactory
                // Crucial: EngineSocket routes TLS record writes through Socket.getOutputStream()
                // so DpiBypassSocketFactory can fragment the ClientHello on every Android API.
                Conscrypt.setUseEngineSocket(factory, true)
                factory to trustManager
            } else {
                // Unit test / desktop JVM fallback where Android Conscrypt native .so is absent.
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, arrayOf(trustManager), null)
                sslContext.socketFactory to trustManager
            }
        } catch (_: Throwable) {
            null
        }
    }
}

/**
 * Pure, stateless TLS ClientHello parser & splitter used by [DpiBypassOutputStream].
 */
internal object DpiBypassClientHelloSplitter {

    data class SniSplitInfo(
        val host: String,
        val splitOffsetInPayload: Int,
    )

    private fun u16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    /**
     * Parses a TLS ClientHello handshake message payload (bytes starting at HandshakeType `0x01`,
     * after the 5-byte TLS record header) and locates the SNI hostname extension (`0x0000`).
     * Returns the extracted hostname and the payload offset right in the middle of that hostname.
     */
    fun findSniSplitInfo(payload: ByteArray): SniSplitInfo? {
        // HandshakeType(1) + Length(3) + ClientVersion(2) + Random(32) + SessionIdLen(1) = 39 bytes min
        if (payload.size < 43) return null
        if (payload[0] != 0x01.toByte()) return null

        var pos = 38
        val sessionIdLen = payload[pos].toInt() and 0xFF
        pos += 1 + sessionIdLen
        if (pos + 2 > payload.size) return null

        val cipherSuitesLen = u16(payload, pos)
        pos += 2 + cipherSuitesLen
        if (pos + 1 > payload.size) return null

        val compressionLen = payload[pos].toInt() and 0xFF
        pos += 1 + compressionLen
        if (pos + 2 > payload.size) return null

        val extensionsLen = u16(payload, pos)
        pos += 2
        val extEnd = minOf(pos + extensionsLen, payload.size)

        while (pos + 4 <= extEnd) {
            val extType = u16(payload, pos)
            val extLen = u16(payload, pos + 2)
            val extDataStart = pos + 4
            val extDataEnd = extDataStart + extLen
            if (extDataEnd > extEnd) break

            if (extType == 0x0000 && extLen >= 5) {
                // server_name list: list_len(2) + name_type(1) + name_len(2) + host_name(name_len)
                val nameType = payload[extDataStart + 2].toInt() and 0xFF
                val nameLen = u16(payload, extDataStart + 3)
                val nameStart = extDataStart + 5
                if (nameType == 0x00 && nameLen >= 2 && nameStart + nameLen <= extDataEnd) {
                    val host = String(payload, nameStart, nameLen, Charsets.US_ASCII)
                    val splitOffset = (nameStart + nameLen / 2).coerceIn(1, payload.size - 1)
                    return SniSplitInfo(host = host, splitOffsetInPayload = splitOffset)
                }
            }
            pos = extDataEnd
        }
        return null
    }

    /**
     * Splits a complete TLS record (`5 + recordLen` bytes, plus optional trailing bytes) into
     * two valid RFC 5246 / RFC 8446 TLS Handshake records at [splitOffsetInPayload].
     */
    fun splitTlsRecord(recordAndTail: ByteArray, recordLen: Int, splitOffsetInPayload: Int): Pair<ByteArray, ByteArray> {
        val split = splitOffsetInPayload.coerceIn(1, recordLen - 1)
        val part1Len = split
        val part2Len = recordLen - split
        val tailStart = 5 + recordLen
        val tailLen = (recordAndTail.size - tailStart).coerceAtLeast(0)

        val first = ByteArray(5 + part1Len)
        first[0] = recordAndTail[0]
        first[1] = recordAndTail[1]
        first[2] = recordAndTail[2]
        first[3] = ((part1Len ushr 8) and 0xFF).toByte()
        first[4] = (part1Len and 0xFF).toByte()
        System.arraycopy(recordAndTail, 5, first, 5, part1Len)

        val second = ByteArray(5 + part2Len + tailLen)
        second[0] = recordAndTail[0]
        second[1] = recordAndTail[1]
        second[2] = recordAndTail[2]
        second[3] = ((part2Len ushr 8) and 0xFF).toByte()
        second[4] = (part2Len and 0xFF).toByte()
        System.arraycopy(recordAndTail, 5 + split, second, 5, part2Len)
        if (tailLen > 0) {
            System.arraycopy(recordAndTail, tailStart, second, 5 + part2Len, tailLen)
        }
        return first to second
    }

    /**
     * Splits the raw TCP bytes of a TLS record at `5 + splitOffsetInPayload` without altering
     * the TLS record header.
     */
    fun splitTcpBytes(recordAndTail: ByteArray, splitOffsetInPayload: Int): Pair<ByteArray, ByteArray> {
        val split = (5 + splitOffsetInPayload).coerceIn(1, recordAndTail.size - 1)
        return recordAndTail.copyOfRange(0, split) to recordAndTail.copyOfRange(split, recordAndTail.size)
    }
}

/**
 * [SocketFactory] that wraps raw TCP sockets in [DpiBypassSocket] so the first outgoing TLS
 * ClientHello is fragmented across TCP segments / TLS records.
 */
internal class DpiBypassSocketFactory(
    private val delegate: SocketFactory = getDefault(),
) : SocketFactory() {

    override fun createSocket(): Socket = DpiBypassSocket(delegate.createSocket())

    override fun createSocket(host: String, port: Int): Socket =
        DpiBypassSocket(delegate.createSocket(host, port))

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        DpiBypassSocket(delegate.createSocket(host, port, localHost, localPort))

    override fun createSocket(host: InetAddress, port: Int): Socket =
        DpiBypassSocket(delegate.createSocket(host, port))

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        DpiBypassSocket(delegate.createSocket(address, port, localAddress, localPort))
}

/**
 * Full-delegating TCP [Socket] wrapper whose [getOutputStream] returns a [DpiBypassOutputStream].
 */
internal class DpiBypassSocket(
    private val delegate: Socket,
) : Socket() {

    @Volatile
    private var wrappedOut: OutputStream? = null

    override fun getOutputStream(): OutputStream {
        wrappedOut?.let { return it }
        return synchronized(this) {
            wrappedOut ?: DpiBypassOutputStream(delegate, delegate.getOutputStream()).also {
                wrappedOut = it
            }
        }
    }

    override fun getInputStream(): InputStream = delegate.getInputStream()
    override fun connect(endpoint: SocketAddress?) = delegate.connect(endpoint)
    override fun connect(endpoint: SocketAddress?, timeout: Int) = delegate.connect(endpoint, timeout)
    override fun bind(bindpoint: SocketAddress?) = delegate.bind(bindpoint)
    override fun getInetAddress(): InetAddress? = delegate.inetAddress
    override fun getLocalAddress(): InetAddress = delegate.localAddress
    override fun getPort(): Int = delegate.port
    override fun getLocalPort(): Int = delegate.localPort
    override fun getRemoteSocketAddress(): SocketAddress? = delegate.remoteSocketAddress
    override fun getLocalSocketAddress(): SocketAddress? = delegate.localSocketAddress
    override fun getChannel(): SocketChannel? = delegate.channel
    override fun setTcpNoDelay(on: Boolean) { delegate.tcpNoDelay = on }
    override fun getTcpNoDelay(): Boolean = delegate.tcpNoDelay
    override fun setSoLinger(on: Boolean, linger: Int) = delegate.setSoLinger(on, linger)
    override fun getSoLinger(): Int = delegate.soLinger
    override fun sendUrgentData(data: Int) = delegate.sendUrgentData(data)
    override fun setOOBInline(on: Boolean) { delegate.oobInline = on }
    override fun getOOBInline(): Boolean = delegate.oobInline
    override fun setSoTimeout(timeout: Int) { delegate.soTimeout = timeout }
    override fun getSoTimeout(): Int = delegate.soTimeout
    override fun setSendBufferSize(size: Int) { delegate.sendBufferSize = size }
    override fun getSendBufferSize(): Int = delegate.sendBufferSize
    override fun setReceiveBufferSize(size: Int) { delegate.receiveBufferSize = size }
    override fun getReceiveBufferSize(): Int = delegate.receiveBufferSize
    override fun setKeepAlive(on: Boolean) { delegate.keepAlive = on }
    override fun getKeepAlive(): Boolean = delegate.keepAlive
    override fun setTrafficClass(tc: Int) { delegate.trafficClass = tc }
    override fun getTrafficClass(): Int = delegate.trafficClass
    override fun setReuseAddress(on: Boolean) { delegate.reuseAddress = on }
    override fun getReuseAddress(): Boolean = delegate.reuseAddress
    override fun close() = delegate.close()
    override fun shutdownInput() = delegate.shutdownInput()
    override fun shutdownOutput() = delegate.shutdownOutput()
    override fun isConnected(): Boolean = delegate.isConnected
    override fun isBound(): Boolean = delegate.isBound
    override fun isClosed(): Boolean = delegate.isClosed
    override fun isInputShutdown(): Boolean = delegate.isInputShutdown
    override fun isOutputShutdown(): Boolean = delegate.isOutputShutdown
    override fun setPerformancePreferences(connectionTime: Int, latency: Int, bandwidth: Int) =
        delegate.setPerformancePreferences(connectionTime, latency, bandwidth)
    override fun toString(): String = "DpiBypassSocket(${delegate})"
}

/**
 * OutputStream wrapper that intercepts ONLY the very first TLS ClientHello record on a new TCP
 * connection, fragments it across the SNI hostname, and then switches to direct zero-copy
 * passthrough for the rest of the connection.
 */
internal class DpiBypassOutputStream(
    private val socket: Socket?,
    out: OutputStream,
    private val modeProvider: (String?) -> DpiBypassMode = NetworkArmor::modeForHost,
    private val interFragmentDelayMs: Long = 3L,
) : FilterOutputStream(out) {

    private var done = false
    private var pending: ByteArrayOutputStream? = null

    override fun write(b: Int) {
        if (done) {
            out.write(b)
            return
        }
        write(byteArrayOf(b.toByte()), 0, 1)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len <= 0) return
        if (done || !NetworkArmor.antiDpiEnabled) {
            done = true
            out.write(b, off, len)
            return
        }

        // Fast-path reject for non-TLS traffic (e.g. plain HTTP) without allocating a buffer.
        if (pending == null && b[off] != 0x16.toByte()) {
            done = true
            out.write(b, off, len)
            return
        }

        val buf = pending ?: ByteArrayOutputStream(maxOf(len, 512)).also { pending = it }
        buf.write(b, off, len)
        val data = buf.toByteArray()

        // Need at least the 5-byte TLS record header before inspecting record length.
        if (data.size < 5) return

        // Validate TLS Handshake record header: ContentType=0x16, VersionMajor=0x03.
        if (data[0] != 0x16.toByte() || data[1] != 0x03.toByte()) {
            flushPendingAsIs(data)
            return
        }

        val recordLen = ((data[3].toInt() and 0xFF) shl 8) or (data[4].toInt() and 0xFF)
        if (recordLen < 2 || recordLen > 16384) {
            flushPendingAsIs(data)
            return
        }

        val totalRecordSize = 5 + recordLen
        if (data.size < totalRecordSize) {
            // Wait for the rest of the ClientHello record if the caller split header & body.
            return
        }

        // We have the complete first TLS Handshake record — never intercept again on this socket.
        done = true
        pending = null

        // Only split ClientHello (HandshakeType == 0x01).
        if (data[5] != 0x01.toByte()) {
            out.write(data)
            return
        }

        val payload = data.copyOfRange(5, totalRecordSize)
        val sniInfo = DpiBypassClientHelloSplitter.findSniSplitInfo(payload)
        val mode = modeProvider(sniInfo?.host)
        if (mode == DpiBypassMode.DIRECT) {
            out.write(data)
            return
        }

        val splitOffset = sniInfo?.splitOffsetInPayload ?: (recordLen / 2).coerceIn(1, recordLen - 1)
        val (part1, part2) = when (mode) {
            DpiBypassMode.TLS_RECORD_SPLIT ->
                DpiBypassClientHelloSplitter.splitTlsRecord(data, recordLen, splitOffset)
            DpiBypassMode.TCP_SPLIT ->
                DpiBypassClientHelloSplitter.splitTcpBytes(data, splitOffset)
            DpiBypassMode.DIRECT -> {
                out.write(data)
                return
            }
        }

        // Disable Nagle's algorithm so both fragments leave as separate TCP segments.
        runCatching { socket?.tcpNoDelay = true }
        out.write(part1)
        out.flush()
        if (interFragmentDelayMs > 0L) {
            try {
                Thread.sleep(interFragmentDelayMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        out.write(part2)
        out.flush()
    }

    override fun flush() {
        val buf = pending
        if (!done && buf != null && buf.size() > 0) {
            val data = buf.toByteArray()
            flushPendingAsIs(data)
        }
        out.flush()
    }

    private fun flushPendingAsIs(data: ByteArray) {
        done = true
        pending = null
        out.write(data)
    }
}

/**
 * Resilient DNS-over-HTTPS [Dns] implementation with:
 * - hardcoded bootstrap IPs (immune to ISP DNS poisoning),
 * - Conscrypt TLS 1.3 + Anti-DPI on its own bootstrap client,
 * - fast IPv4 preference (avoids slow IPv6 unreachable timeouts on mobile networks),
 * - 5-minute in-memory TTL cache, and
 * - automatic failover: Primary DoH -> Secondary DoH -> System DNS.
 */
internal class ResilientDohDns : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val dohClients = ConcurrentHashMap<DohProvider, DnsOverHttps>()

    private val bootstrapClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
        NetworkArmor.applyTo(builder, includeDoh = false).build()
    }

    fun clearCache() {
        cache.clear()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val provider = NetworkArmor.dohProvider
        if (provider == DohProvider.SYSTEM || NetworkArmor.isLocalOrIpHost(hostname)) {
            return sortIpv4First(Dns.SYSTEM.lookup(hostname))
        }

        val key = "${provider.id}:${hostname.lowercase()}"
        val now = System.currentTimeMillis()
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > now && entry.addresses.isNotEmpty()) {
                return entry.addresses
            }
        }

        // 1. Selected DoH provider
        tryDoh(provider, hostname)?.let { addrs ->
            putCache(key, addrs, now)
            return addrs
        }

        // 2. Automatic secondary DoH failover (Cloudflare <-> Google)
        val secondary = if (provider == DohProvider.CLOUDFLARE) DohProvider.GOOGLE else DohProvider.CLOUDFLARE
        tryDoh(secondary, hostname)?.let { addrs ->
            putCache(key, addrs, now)
            return addrs
        }

        // 3. Final fallback to system DNS (covers captive portals / offline LAN / IPv6-only)
        val systemAddrs = sortIpv4First(Dns.SYSTEM.lookup(hostname))
        if (systemAddrs.isNotEmpty()) {
            putCache(key, systemAddrs, now, ttlMs = SYSTEM_FALLBACK_TTL_MS)
            return systemAddrs
        }
        throw UnknownHostException("Unable to resolve host $hostname")
    }

    private fun tryDoh(provider: DohProvider, hostname: String): List<InetAddress>? {
        return try {
            val resolver = dohClients.getOrPut(provider) { buildDoh(provider) }
            val result = sortIpv4First(resolver.lookup(hostname))
            result.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildDoh(provider: DohProvider): DnsOverHttps {
        val bootstrapAddrs = provider.bootstrapIps.map { InetAddress.getByName(it) }
        return DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(provider.url.toHttpUrl())
            .bootstrapDnsHosts(bootstrapAddrs)
            .includeIPv6(false)
            .build()
    }

    private fun putCache(key: String, addresses: List<InetAddress>, now: Long, ttlMs: Long = DOH_CACHE_TTL_MS) {
        if (cache.size > MAX_CACHE_ENTRIES) {
            cache.clear()
        }
        cache[key] = CacheEntry(addresses, now + ttlMs)
    }

    private fun sortIpv4First(addresses: List<InetAddress>): List<InetAddress> {
        if (addresses.size <= 1) return addresses
        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
    }

    companion object {
        private const val DOH_CACHE_TTL_MS = 5L * 60L * 1000L
        private const val SYSTEM_FALLBACK_TTL_MS = 30L * 1000L
        private const val MAX_CACHE_ENTRIES = 512
    }
}
