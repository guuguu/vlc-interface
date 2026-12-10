package app.prj007.player.ff;

import android.os.Handler;
import android.view.Surface;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.decoder.CryptoConfig;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.decoder.SimpleDecoder;
import androidx.media3.decoder.VideoDecoderOutputBuffer;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.video.DecoderVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * engine007's FFmpeg picture decoder (2026-12-10, libVLC removed): every codec FFmpeg knows, for what the phone can't
 * decode — WMV / VC-1, RealVideo, Theora, MPEG-2 (TV recordings), MPEG-4 ASP (DivX / Xvid), MJPEG, and any codec
 * when the phone's decoder fails on a file ("software" decoding). Frames are drawn on the video surface as YV12;
 * Media3 keeps the timing, dropping late frames and the sync with the sound.
 */
@UnstableApi
public final class FfVideo {
    private FfVideo() {}

    /** Samples demuxed by FFmpeg itself: the codec parameters travel in initializationData[0]. */
    public static final String MIME = "video/x-ff007";

    @Nullable
    static String codecFor(String mime) {
        switch (mime) {
            case MimeTypes.VIDEO_H264: return "h264";
            case MimeTypes.VIDEO_H265: return "hevc";
            case MimeTypes.VIDEO_MP4V: case MimeTypes.VIDEO_DIVX: return "mpeg4";
            case MimeTypes.VIDEO_MPEG2: return "mpeg2video";
            case MimeTypes.VIDEO_MPEG: return "mpeg1video";
            case MimeTypes.VIDEO_H263: return "h263";
            case MimeTypes.VIDEO_VP8: return "vp8";
            case MimeTypes.VIDEO_VP9: return "vp9";
            case MimeTypes.VIDEO_VC1: return "vc1";
            case MimeTypes.VIDEO_MJPEG: return "mjpeg";
            default: return null;
        }
    }

    static boolean handles(Format f) {
        String m = f.sampleMimeType;
        if (m == null) return false;
        if (MIME.equals(m)) return !f.initializationData.isEmpty();
        return codecFor(m) != null;
    }

    /** Codec set-up data for FFmpeg: H.264 / HEVC parameter sets one after the other (with their start codes). */
    @Nullable
    static byte[] extraFor(List<byte[]> init) {
        if (init.isEmpty()) return null;
        if (init.size() == 1) return init.get(0);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : init) o.write(b, 0, b.length);
        return o.toByteArray();
    }

    public static final class Decoder extends SimpleDecoder<DecoderInputBuffer, VideoDecoderOutputBuffer, FfDecoderException> {
        private long h;
        private volatile int outputMode = C.VIDEO_OUTPUT_MODE_NONE;
        private final int[] info = new int[5];
        private final long[] ts = new long[1];
        private final String name;

        Decoder(Format f) throws FfDecoderException {
            super(new DecoderInputBuffer[8], new VideoDecoderOutputBuffer[8]);
            if (!FfNative.available()) throw new FfDecoderException("FFmpeg isn't in this build");
            String m = f.sampleMimeType == null ? "" : f.sampleMimeType;
            if (MIME.equals(m)) h = FfNative.vOpen(f.initializationData.get(0), null, null, 0, 0);
            else h = FfNative.vOpen(null, codecFor(m), extraFor(f.initializationData), Math.max(f.width, 0), Math.max(f.height, 0));
            if (h == 0) throw new FfDecoderException("FFmpeg couldn't open the picture decoder: " + FfNative.lastError());
            name = "ffmpeg-" + FfNative.vName(h);
            setInitialInputBufferSize(f.maxInputSize != Format.NO_VALUE ? f.maxInputSize : 1024 * 1024);
        }

        @Override public String getName() { return name; }
        @Override protected DecoderInputBuffer createInputBuffer() { return new DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT, 64); }
        @Override protected VideoDecoderOutputBuffer createOutputBuffer() { return new VideoDecoderOutputBuffer(this::releaseOutputBuffer); }
        @Override protected FfDecoderException createUnexpectedDecodeException(Throwable error) { return new FfDecoderException("FFmpeg picture decoding failed", error); }

        @Nullable
        @Override
        protected FfDecoderException decode(DecoderInputBuffer in, VideoDecoderOutputBuffer out, boolean reset) {
            if (reset) FfNative.vFlush(h);
            ByteBuffer data = in.data;
            int size = data == null ? 0 : data.limit();
            int r = FfNative.vDecode(h, data == null ? ByteBuffer.allocateDirect(0) : data, size, in.timeUs, info, ts);
            if (r == -2) return new FfDecoderException("FFmpeg picture decoding failed: " + FfNative.lastError());
            if (r != 0) { out.shouldBeSkipped = true; return null; }      // no picture yet (reordering) or a bad packet
            long t = ts[0];
            // The picture that came out may be an earlier packet's (B-frames): its own time decides.
            out.init(t, outputMode, null);
            out.shouldBeSkipped = !isAtLeastOutputStartTimeUs(t);
            if (out.shouldBeSkipped || outputMode == C.VIDEO_OUTPUT_MODE_NONE) { out.shouldBeSkipped = true; return null; }
            if (!out.initForYuvFrame(info[0], info[1], info[2], info[3], info[4]))
                return new FfDecoderException("Picture too large (" + info[0] + "×" + info[1] + ")");
            ByteBuffer d = out.data;
            if (d == null || FfNative.vCopy(h, d) != 0) { out.shouldBeSkipped = true; return null; }
            out.format = in.format;
            return null;
        }

        void setOutputMode(int mode) { outputMode = mode; }

        void render(VideoDecoderOutputBuffer b, Surface s) throws FfDecoderException {
            ByteBuffer d = b.data;
            int[] st = b.yuvStrides;
            if (d == null || st == null) return;
            if (FfNative.vRender(h, s, d, b.width, b.height, st[0], st[1]) < 0) throw new FfDecoderException("Couldn't draw the picture");
        }

        @Override
        public void release() {
            super.release();
            if (h != 0) { FfNative.vClose(h); h = 0; }
        }
    }

    /** The renderer engine007 adds after Android's own picture renderer (before it, for software decoding). */
    public static final class Renderer extends DecoderVideoRenderer {
        @Nullable private Decoder decoder;

        public Renderer(long allowedJoiningTimeMs, @Nullable Handler handler, @Nullable VideoRendererEventListener listener, int maxDroppedFramesToNotify) {
            super(allowedJoiningTimeMs, handler, listener, maxDroppedFramesToNotify);
        }

        @Override public String getName() { return "engine007-ffmpeg-video"; }

        @Override
        public final int supportsFormat(Format format) {
            String m = format.sampleMimeType;
            if (!FfNative.available() || m == null || !MimeTypes.isVideo(m)) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE);
            if (!handles(format)) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE);
            if (format.cryptoType != C.CRYPTO_TYPE_NONE) return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_DRM);
            return RendererCapabilities.create(C.FORMAT_HANDLED, ADAPTIVE_SEAMLESS, TUNNELING_NOT_SUPPORTED);
        }

        @Override
        protected Decoder createDecoder(Format format, @Nullable CryptoConfig cryptoConfig) throws FfDecoderException {
            Decoder d = new Decoder(format);
            decoder = d;
            return d;
        }

        @Override
        protected void renderOutputBufferToSurface(VideoDecoderOutputBuffer outputBuffer, Surface surface) throws FfDecoderException {
            Decoder d = decoder;
            try {
                if (d == null) throw new FfDecoderException("No picture decoder");
                d.render(outputBuffer, surface);
            } finally {
                outputBuffer.release();
            }
        }

        @Override
        protected void setDecoderOutputMode(int outputMode) {
            Decoder d = decoder;
            if (d != null) d.setOutputMode(outputMode);
        }
    }
}
