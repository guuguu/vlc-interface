package app.prj007.player.ff;

import android.os.Handler;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.common.util.Util;
import androidx.media3.decoder.CryptoConfig;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.decoder.SimpleDecoder;
import androidx.media3.decoder.SimpleDecoderOutputBuffer;
import androidx.media3.exoplayer.audio.AudioRendererEventListener;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DecoderAudioRenderer;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * engine007's FFmpeg sound decoder (2026-12-10, libVLC removed): every codec FFmpeg knows, for the formats the phone
 * can't decode — WMA, Cook / RealAudio, AC-3, E-AC-3, DTS, TrueHD, MP1 / MP2 … in films and in containers only
 * FFmpeg reads (FfExtractor, MIME {@link #MIME}). Placed after Android's own decoders, so it's used only when those
 * can't. Float (or 16-bit) PCM, at most 2 channels, into the same sink as everything else (DspSink: the app's sound
 * processing, meters, Bluetooth sync).
 */
@UnstableApi
public final class FfAudio {
    private FfAudio() {}

    /** Samples demuxed by FFmpeg itself: the codec parameters travel in initializationData[0]. */
    public static final String MIME = "audio/x-ff007";

    /** FFmpeg's decoder name for a standard sound MIME type; null when it isn't handled here. */
    @Nullable
    static String codecFor(String mime) {
        switch (mime) {
            case MimeTypes.AUDIO_AC3: return "ac3";
            case MimeTypes.AUDIO_E_AC3: case MimeTypes.AUDIO_E_AC3_JOC: return "eac3";
            case MimeTypes.AUDIO_DTS: case MimeTypes.AUDIO_DTS_HD: case MimeTypes.AUDIO_DTS_EXPRESS: return "dca";
            case MimeTypes.AUDIO_TRUEHD: return "truehd";
            case MimeTypes.AUDIO_MPEG: return "mp3float";
            case MimeTypes.AUDIO_MPEG_L1: return "mp1float";
            case MimeTypes.AUDIO_MPEG_L2: return "mp2float";
            case MimeTypes.AUDIO_ALAC: return "alac";
            case MimeTypes.AUDIO_ALAW: return "pcm_alaw";
            case MimeTypes.AUDIO_MLAW: return "pcm_mulaw";
            case MimeTypes.AUDIO_AMR_NB: return "amrnb";
            case MimeTypes.AUDIO_AMR_WB: return "amrwb";
            default: return null;
        }
    }

    static boolean handles(Format f) {
        String m = f.sampleMimeType;
        if (m == null) return false;
        if (MIME.equals(m)) return !f.initializationData.isEmpty();
        return codecFor(m) != null;
    }

    @Nullable
    static byte[] extraFor(String mime, List<byte[]> init) {
        if (init.isEmpty()) return null;
        if (MimeTypes.AUDIO_ALAC.equals(mime)) {
            byte[] cookie = init.get(0);
            ByteBuffer b = ByteBuffer.allocate(12 + cookie.length);
            b.putInt(12 + cookie.length); b.putInt(0x616c6163); b.putInt(0); b.put(cookie);
            return b.array();
        }
        return init.get(0);
    }

    /** One decoder per stream; packets in, PCM out. */
    public static final class Decoder extends SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, FfDecoderException> {
        private long h;
        private final boolean outFloat;
        private volatile int channels;
        private volatile int rate;
        private final String name;

        Decoder(Format f, boolean outFloat) throws FfDecoderException {
            super(new DecoderInputBuffer[16], new SimpleDecoderOutputBuffer[16]);
            if (!FfNative.available()) throw new FfDecoderException("FFmpeg isn't in this build");
            this.outFloat = outFloat;
            String m = f.sampleMimeType == null ? "" : f.sampleMimeType;
            if (MIME.equals(m)) h = FfNative.aOpen(f.initializationData.get(0), null, null, 0, 0, outFloat);
            else h = FfNative.aOpen(null, codecFor(m), extraFor(m, f.initializationData), Math.max(f.sampleRate, 0), Math.max(f.channelCount, 0), outFloat);
            if (h == 0) throw new FfDecoderException("FFmpeg couldn't open the sound decoder: " + FfNative.lastError());
            name = "ffmpeg-" + FfNative.aName(h);
            // Before the first packet: the stream's own values (the decoder's real ones replace them).
            rate = f.sampleRate > 0 ? f.sampleRate : 48000;
            while (rate > 192000) rate /= 2;
            channels = f.channelCount >= 2 || f.channelCount <= 0 ? 2 : 1;
            setInitialInputBufferSize(f.maxInputSize != Format.NO_VALUE ? f.maxInputSize : 64 * 1024);
        }

        @Override public String getName() { return name; }
        @Override protected DecoderInputBuffer createInputBuffer() { return new DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT, 64); }
        @Override protected SimpleDecoderOutputBuffer createOutputBuffer() { return new SimpleDecoderOutputBuffer(this::releaseOutputBuffer); }
        @Override protected FfDecoderException createUnexpectedDecodeException(Throwable error) { return new FfDecoderException("FFmpeg sound decoding failed", error); }

        @Nullable
        @Override
        protected FfDecoderException decode(DecoderInputBuffer in, SimpleDecoderOutputBuffer out, boolean reset) {
            if (reset) FfNative.aFlush(h);
            ByteBuffer data = in.data;
            if (data == null) { out.shouldBeSkipped = true; return null; }
            int n = FfNative.aDecode(h, data, data.limit());
            if (n == -2) return new FfDecoderException("FFmpeg sound decoding failed: " + FfNative.lastError());
            if (n <= 0) { out.shouldBeSkipped = true; return null; }     // bad packet (skipped, like Android's decoders) or no sound yet
            int r = FfNative.aRate(h), c = FfNative.aChannels(h);
            if (r > 0) rate = r;
            if (c > 0) channels = c;
            ByteBuffer o = out.init(in.timeUs, n);
            FfNative.aCopy(h, o, n);
            o.position(0);
            o.limit(n);
            return null;
        }

        @Override
        public void release() {
            super.release();
            if (h != 0) { FfNative.aClose(h); h = 0; }
        }

        int channels() { return channels; }
        int rate() { return rate; }
        int encoding() { return outFloat ? C.ENCODING_PCM_FLOAT : C.ENCODING_PCM_16BIT; }
    }

    /** The renderer engine007 adds after Android's own sound renderer. */
    public static final class Renderer extends DecoderAudioRenderer<Decoder> {
        public Renderer(@Nullable Handler handler, @Nullable AudioRendererEventListener listener, AudioSink sink) {
            super(handler, listener, sink);
        }

        @Override public String getName() { return "engine007-ffmpeg-audio"; }

        @Override
        protected int supportsFormatInternal(Format format) {
            String m = format.sampleMimeType;
            if (!FfNative.available() || m == null || !MimeTypes.isAudio(m)) return C.FORMAT_UNSUPPORTED_TYPE;
            if (!handles(format)) return C.FORMAT_UNSUPPORTED_SUBTYPE;
            if (format.cryptoType != C.CRYPTO_TYPE_NONE) return C.FORMAT_UNSUPPORTED_DRM;
            if (!sinkSupportsFormat(pcm(format, C.ENCODING_PCM_16BIT)) && !sinkSupportsFormat(pcm(format, C.ENCODING_PCM_FLOAT)))
                return C.FORMAT_UNSUPPORTED_SUBTYPE;
            return C.FORMAT_HANDLED;
        }

        private static Format pcm(Format f, int enc) {
            int ch = f.channelCount >= 2 || f.channelCount <= 0 ? 2 : 1;
            int r = f.sampleRate > 0 ? f.sampleRate : 48000;
            while (r > 192000) r /= 2;
            return Util.getPcmFormat(enc, ch, r);
        }

        @Override
        protected Decoder createDecoder(Format format, @Nullable CryptoConfig cryptoConfig) throws FfDecoderException {
            boolean fl = getSinkFormatSupport(pcm(format, C.ENCODING_PCM_FLOAT)) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
                || !sinkSupportsFormat(pcm(format, C.ENCODING_PCM_16BIT));
            return new Decoder(format, fl);
        }

        @Override
        protected Format getOutputFormat(Decoder decoder) {
            return new Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setChannelCount(decoder.channels())
                .setSampleRate(decoder.rate()).setPcmEncoding(decoder.encoding()).build();
        }
    }
}
