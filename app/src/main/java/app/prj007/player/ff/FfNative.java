package app.prj007.player.ff;

import java.nio.ByteBuffer;

/**
 * engine007's FFmpeg (native library ff007: ff007.c + ffmedia.c, 2026-12-10 — libVLC removed). Demuxer for containers
 * Media3 can't read, audio and video decoders for codecs the phone can't decode, tags / length / cover of any file.
 */
public final class FfNative {
    private FfNative() {}

    private static volatile Boolean loaded;

    /** The native library is in this build and loaded. */
    public static boolean available() {
        Boolean b = loaded;
        if (b == null) {
            synchronized (FfNative.class) {
                b = loaded;
                if (b == null) {
                    boolean ok;
                    try { System.loadLibrary("ff007"); ok = true; } catch (Throwable t) { ok = false; }
                    b = ok;
                    loaded = b;
                }
            }
        }
        return b;
    }

    public static native String lastError();

    // demuxer
    public static native long dOpen(String url, int fd);
    public static native String dInfo(long h);
    public static native byte[] dParams(long h, int index);
    public static native int dRead(long h, ByteBuffer buf, int cap, long[] meta);
    public static native int dSeek(long h, long us);
    public static native void dClose(long h);

    // audio decoder
    public static native long aOpen(byte[] params, String codecName, byte[] extra, int rate, int channels, boolean outFloat);
    public static native int aDecode(long h, ByteBuffer in, int size);
    public static native void aCopy(long h, ByteBuffer out, int n);
    public static native int aRate(long h);
    public static native int aChannels(long h);
    public static native String aName(long h);
    public static native void aFlush(long h);
    public static native void aClose(long h);

    // video decoder
    public static native long vOpen(byte[] params, String codecName, byte[] extra, int width, int height);
    public static native int vDecode(long h, ByteBuffer in, int size, long ptsUs, int[] info, long[] ts);
    public static native int vCopy(long h, ByteBuffer out);
    public static native int vRender(long h, android.view.Surface surface, ByteBuffer data, int w, int hh, int yStride, int uvStride);
    public static native String vName(long h);
    public static native void vFlush(long h);
    public static native void vClose(long h);

    // tags, length, cover (library, queue lengths, ReplayGain fallback)
    public static native String probe(String url, int fd, String coverPath);
    public static native byte[] cover(String url, int fd);
}
