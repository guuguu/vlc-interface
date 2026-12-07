package app.prj007.player

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.InputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * One connection per station (2026-12-07 01:04): the new engine's own stream connection also feeds the recording kept
 * for saving songs (RadioCapture), instead of a second connection to the same station — half the data, and the
 * recording holds exactly what is heard. The bytes are handed over raw (ICY title blocks included, as the recording
 * reads them); the engine never waits for the recording. If the recording falls far behind, the tap lets go and the
 * recording goes back to its own connection.
 */
object RadioTap {
    /** The station (its address as in the queue) the new engine plays now as a plain stream; "" = none (HLS, songs…). */
    @Volatile var station = ""
    /** The recording reads from the tap (else the bytes aren't kept at all). */
    @Volatile var wanted = false
    /** Bumped at each connection the engine opens (a reconnect is a new one). */
    @Volatile var gen = 0
        private set
    @Volatile var open = false
        private set
    /** The connection's response headers, keys in lower case (content-type, icy-metaint, icy-br …). */
    @Volatile var headers: Map<String, String> = emptyMap()
        private set
    /** The recording fell behind by more than [MAX_CHUNKS]: given up for this station (it uses its own connection). */
    @Volatile var overflowed = false

    private const val MAX_CHUNKS = 2048
    /** Kept from the connection's first byte (the recording counts the song-title blocks from there) for at most this
     *  long while the recording hasn't started reading yet; after that, nothing is kept for this connection. */
    private const val WAIT_MS = 30_000L
    @Volatile private var openedAt = 0L

    /** The recording can still read this connection from its first byte. */
    val attachable: Boolean get() = open && !overflowed && (wanted || System.currentTimeMillis() - openedAt < WAIT_MS)
    private val END = ByteArray(0)
    private val q = LinkedBlockingQueue<ByteArray>()

    fun opened(h: Map<String, List<String>>) {
        headers = h.entries.filter { it.key != null }.associate { it.key.lowercase() to (it.value.firstOrNull() ?: "") }
        q.clear(); gen++; open = true; openedAt = System.currentTimeMillis()
    }

    fun data(b: ByteArray, off: Int, n: Int) {
        if (!open || overflowed) return
        if (!wanted && System.currentTimeMillis() - openedAt >= WAIT_MS) { if (q.isNotEmpty()) q.clear(); return }
        if (q.size >= MAX_CHUNKS) { overflowed = true; q.clear(); q.offer(END); return }
        q.offer(b.copyOfRange(off, off + n))
    }

    fun closed() { if (open) { open = false; q.offer(END) } }

    /** The recording stops reading (a reader still waiting ends with its job; a newer connection's bytes are kept). */
    fun release() { wanted = false }

    /** The engine left this station (another item, stopped): nothing more comes from it. */
    fun leave() { station = ""; closed() }

    /**
     * The stream of connection [forGen] as the recording reads it: ends (-1) when that connection closes or another one
     * opens; no data for [idleMs] → an error (the recording then reconnects like with its own connection).
     */
    fun input(forGen: Int, alive: () -> Boolean, idleMs: Long = 20_000): InputStream = object : InputStream() {
        private var cur: ByteArray? = null; private var pos = 0; private var done = false
        private fun fill(): Boolean {
            while (!done && (cur == null || pos >= cur!!.size)) {
                if (gen != forGen || !alive()) { done = true; break }
                var waited = 0L; var c: ByteArray? = null
                while (c == null && alive() && gen == forGen) {
                    c = q.poll(500, TimeUnit.MILLISECONDS)
                    if (c == null) { waited += 500; if (waited >= idleMs) throw java.io.IOException("no data from the station for ${idleMs / 1000} s") }
                }
                if (c === END && open && gen == forGen) continue      // an end mark left from an earlier connection
                if (c == null || c === END) { done = true; break }
                cur = c; pos = 0
            }
            return !done
        }
        override fun read(): Int = if (!fill()) -1 else (cur!![pos++].toInt() and 0xff)
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val c = cur!!; val n = minOf(len, c.size - pos)
            System.arraycopy(c, pos, b, off, n); pos += n
            return n
        }
    }
}

/** The engine's network source for a station: reads as usual and hands every byte to [RadioTap] too. */
@UnstableApi
class TapDataSource(private val up: DataSource, private val tap: Boolean) : DataSource {
    override fun addTransferListener(transferListener: TransferListener) = up.addTransferListener(transferListener)
    override fun open(dataSpec: DataSpec): Long {
        val n = up.open(dataSpec)
        if (tap) RadioTap.opened(up.responseHeaders)
        return n
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val k = up.read(buffer, offset, length)
        if (tap && k > 0) RadioTap.data(buffer, offset, k)
        return k
    }
    override fun getUri() = up.uri
    override fun getResponseHeaders(): Map<String, List<String>> = up.responseHeaders
    override fun close() { try { up.close() } finally { if (tap) RadioTap.closed() } }
}
