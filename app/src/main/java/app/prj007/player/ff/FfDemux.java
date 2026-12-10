package app.prj007.player.ff;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.util.ParsableByteArray;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorInput;
import androidx.media3.extractor.ExtractorOutput;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.PositionHolder;
import androidx.media3.extractor.SeekMap;
import androidx.media3.extractor.SeekPoint;
import androidx.media3.extractor.TrackOutput;
import androidx.media3.extractor.text.SubtitleParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Containers Media3 can't read — ASF / WMV / WMA, RealMedia, Ogg Theora, NUT, WTV, DV … — demuxed by FFmpeg for
 * engine007 (2026-12-10, libVLC removed). The player asks for {@code ffdemux://play?u=<source>}: {@link Source} hands
 * Media3 a small header naming the source, then zeros; {@link Extractor} reads the header, opens the source with
 * FFmpeg and gives Media3 the packets as samples (sound and picture), skipping as many zeros as each packet's size so
 * Media3's own buffering limits apply. Seeking goes to FFmpeg; the decoders are {@link FfAudio} / {@link FfVideo}.
 */
@UnstableApi
public final class FfDemux {
    private FfDemux() {}

    public static final String SCHEME = "ffdemux";
    static final byte[] MAGIC = "FF007DMX".getBytes(StandardCharsets.US_ASCII);
    @Nullable static volatile Context app;

    public static void init(Context ctx) { app = ctx.getApplicationContext(); }

    public static String urlFor(String source) { return SCHEME + "://play?u=" + Uri.encode(source); }

    // ------------------------------------------------------------------ the data source

    /** The header (magic, length, source) then zeros, from any position. */
    public static final class Source extends BaseDataSource {
        @Nullable private Uri uri;
        private byte[] header = new byte[0];
        private long pos;
        private boolean opened;

        public Source() { super(false); }

        @Override
        public long open(DataSpec spec) throws IOException {
            transferInitializing(spec);
            uri = spec.uri;
            String src = spec.uri.getQueryParameter("u");
            if (src == null) throw new IOException("no source");
            byte[] s = src.getBytes(StandardCharsets.UTF_8);
            ByteBuffer b = ByteBuffer.allocate(MAGIC.length + 4 + s.length);
            b.put(MAGIC); b.putInt(s.length); b.put(s);
            header = b.array();
            pos = spec.position;
            opened = true;
            transferStarted(spec);
            return C.LENGTH_UNSET;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) {
            if (length == 0) return 0;
            int n;
            if (pos < header.length) {
                n = (int) Math.min(length, header.length - pos);
                System.arraycopy(header, (int) pos, buffer, offset, n);
            } else {
                n = Math.min(length, 65536);
                Arrays.fill(buffer, offset, offset + n, (byte) 0);
            }
            pos += n;
            bytesTransferred(n);
            return n;
        }

        @Nullable @Override public Uri getUri() { return uri; }

        @Override
        public void close() {
            uri = null;
            if (opened) { opened = false; transferEnded(); }
        }
    }

    // ------------------------------------------------------------------ extractors

    /** Media3's own extractors, plus FFmpeg's for ffdemux:// addresses. */
    public static final class Factory implements ExtractorsFactory {
        private final DefaultExtractorsFactory inner = new DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true);

        @SuppressWarnings("deprecation")
        @Override
        public ExtractorsFactory experimentalSetTextTrackTranscodingEnabled(boolean on) {
            inner.experimentalSetTextTrackTranscodingEnabled(on);
            return this;
        }

        @Override
        public ExtractorsFactory setSubtitleParserFactory(SubtitleParser.Factory f) {
            inner.setSubtitleParserFactory(f);
            return this;
        }

        @Override public Extractor[] createExtractors() { return inner.createExtractors(); }

        @Override
        public Extractor[] createExtractors(Uri uri, Map<String, List<String>> headers) {
            if (SCHEME.equals(uri.getScheme())) return new Extractor[] {new FfExtractor()};
            return inner.createExtractors(uri, headers);
        }
    }

    static final class FfExtractor implements Extractor {
        @Nullable private ExtractorOutput out;
        private long h;
        @Nullable private ParcelFileDescriptor pfd;
        private TrackOutput[] tracks = new TrackOutput[0];
        private boolean[] audio = new boolean[0];
        private long[] lastTs = new long[0];
        private ByteBuffer buf = ByteBuffer.allocateDirect(1 << 20);
        private final long[] meta = new long[4];
        private final ParsableByteArray pba = new ParsableByteArray();
        private long seekUs = C.TIME_UNSET;
        private int headerLen;
        private long durationUs = C.TIME_UNSET;

        @Override
        public boolean sniff(ExtractorInput input) throws IOException {
            byte[] b = new byte[MAGIC.length];
            if (!input.peekFully(b, 0, b.length, true)) return false;
            return Arrays.equals(b, MAGIC);
        }

        @Override public void init(ExtractorOutput output) { out = output; }

        private void open(ExtractorInput input) throws IOException {
            byte[] m = new byte[MAGIC.length + 4];
            input.readFully(m, 0, m.length);
            int n = ByteBuffer.wrap(m, MAGIC.length, 4).getInt();
            if (n <= 0 || n > 65536) throw new IOException("bad ffdemux header");
            byte[] s = new byte[n];
            input.readFully(s, 0, n);
            headerLen = m.length + n;
            String src = new String(s, StandardCharsets.UTF_8);
            int fd = -1;
            String url = src;
            if (src.startsWith("content://")) {
                Context c = app;
                if (c == null) throw new IOException("no app context");
                pfd = c.getContentResolver().openFileDescriptor(Uri.parse(src), "r");
                if (pfd == null) throw new IOException("can't open the file");
                fd = pfd.getFd(); url = null;
            } else if (src.startsWith("file://")) url = Uri.parse(src).getPath();
            if (!FfNative.available()) throw new IOException("FFmpeg isn't in this build");
            h = FfNative.dOpen(url, fd);
            if (h == 0) throw new IOException("FFmpeg couldn't open it: " + FfNative.lastError());
            ExtractorOutput o = out;
            if (o == null) throw new IOException("not initialised");
            JSONArray st;
            boolean seekable;
            try {
                JSONObject j = new JSONObject(FfNative.dInfo(h));
                long d = j.optLong("durationUs", -1);
                durationUs = d > 0 ? d : C.TIME_UNSET;
                seekable = j.optInt("seekable", 1) == 1 && durationUs != C.TIME_UNSET;
                st = j.getJSONArray("streams");
            } catch (Exception e) { throw new IOException("FFmpeg stream info unreadable", e); }
            int max = 0;
            for (int i = 0; i < st.length(); i++) max = Math.max(max, st.optJSONObject(i).optInt("index") + 1);
            tracks = new TrackOutput[max]; audio = new boolean[max]; lastTs = new long[max];
            for (int i = 0; i < st.length(); i++) {
                JSONObject t = st.optJSONObject(i);
                int idx = t.optInt("index");
                byte[] params = FfNative.dParams(h, idx);
                if (params == null) continue;
                boolean isVideo = "video".equals(t.optString("type"));
                Format.Builder f = new Format.Builder().setId(idx).setCodecs(t.optString("codec"))
                    .setInitializationData(Collections.singletonList(params));
                String lang = t.optString("lang"), title = t.optString("title");
                if (!lang.isEmpty()) f.setLanguage(lang);
                if (!title.isEmpty()) f.setLabel(title);
                if (t.optInt("default") == 1) f.setSelectionFlags(C.SELECTION_FLAG_DEFAULT);
                long br = t.optLong("bitrate");
                if (br > 0 && br < Integer.MAX_VALUE) f.setAverageBitrate((int) br);
                TrackOutput to;
                if (isVideo) {
                    f.setSampleMimeType(FfVideo.MIME).setWidth(t.optInt("width")).setHeight(t.optInt("height"));
                    double fps = t.optDouble("fps", 0);
                    if (fps > 0 && fps < 1000) f.setFrameRate((float) fps);
                    int sn = t.optInt("sarNum"), sd = t.optInt("sarDen");
                    if (sn > 0 && sd > 0) f.setPixelWidthHeightRatio((float) sn / sd);
                    to = o.track(idx, C.TRACK_TYPE_VIDEO);
                } else {
                    f.setSampleMimeType(FfAudio.MIME).setSampleRate(t.optInt("rate")).setChannelCount(t.optInt("channels"));
                    to = o.track(idx, C.TRACK_TYPE_AUDIO);
                    audio[idx] = true;
                }
                to.format(f.build());
                tracks[idx] = to;
                lastTs[idx] = Long.MIN_VALUE;
            }
            o.endTracks();
            final boolean canSeek = seekable;
            final long dur = durationUs;
            final long at = headerLen;
            o.seekMap(new SeekMap() {
                @Override public boolean isSeekable() { return canSeek; }
                @Override public long getDurationUs() { return dur; }
                @Override public SeekPoints getSeekPoints(long timeUs) { return new SeekPoints(new SeekPoint(timeUs, at)); }
            });
        }

        @Override
        public int read(ExtractorInput input, PositionHolder seekPosition) throws IOException {
            if (h == 0) { open(input); return RESULT_CONTINUE; }
            if (seekUs != C.TIME_UNSET) {
                FfNative.dSeek(h, seekUs);
                seekUs = C.TIME_UNSET;
                Arrays.fill(lastTs, Long.MIN_VALUE);
            }
            int n = FfNative.dRead(h, buf, buf.capacity(), meta);
            if (n == -1) return RESULT_END_OF_INPUT;
            if (n == -2) throw new IOException("FFmpeg read failed: " + FfNative.lastError());
            if (n <= -10) {
                int need = -n - 10;
                buf = ByteBuffer.allocateDirect(need + need / 4);
                return RESULT_CONTINUE;
            }
            int idx = (int) meta[0];
            TrackOutput t = idx >= 0 && idx < tracks.length ? tracks[idx] : null;
            if (t == null || n == 0) return RESULT_CONTINUE;
            long ts = meta[1];
            if (ts == Long.MIN_VALUE) ts = lastTs[idx] == Long.MIN_VALUE ? 0 : lastTs[idx] + Math.max(meta[3], 0);
            lastTs[idx] = ts;
            pba.reset(n);
            buf.position(0);
            buf.get(pba.getData(), 0, n);
            t.sampleData(pba, n);
            int flags = audio[idx] || meta[2] == 1 ? C.BUFFER_FLAG_KEY_FRAME : 0;
            t.sampleMetadata(ts, flags, n, 0, null);
            // As far into the (empty) stream as the packet's size: Media3 pauses loading when its buffer is full.
            input.skipFully(n);
            return RESULT_CONTINUE;
        }

        @Override
        public void seek(long position, long timeUs) {
            if (h != 0) seekUs = Math.max(timeUs, 0);
        }

        @Override
        public void release() {
            if (h != 0) { FfNative.dClose(h); h = 0; }
            if (pfd != null) { try { pfd.close(); } catch (IOException ignored) {} pfd = null; }
        }
    }
}
