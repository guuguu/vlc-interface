package app.prj007.player

import android.content.Context

/**
 * Crossfade on a beat (2026-12-08 22:29, "only beat sync as possible, no big math"): where the next song's first sound
 * is. Its first seconds are decoded (the phone's decoder, off the main thread) and the first 10 ms with a level above
 * −50 dBFS is taken as its start — the silence before it is skipped, so that first sound lands on the beat of the song
 * ending. Nothing more: no tempo matching, no time-stretching.
 */
object BeatSync {
    /** Milliseconds of silence at the start of [url] (0 when it starts at once or can't be read; at most 8 s looked at). */
    fun leadInMs(ctx: Context, url: String): Long {
        var frames = 0L
        var acc = 0.0; var n = 0
        var found = -1L
        PcmDecode.run(ctx, url, maxMs = 4_000, waitUs = 5_000) decode@{ ob, f ->
            val block = (f.rate / 100).coerceAtLeast(1)
            while (ob.remaining() >= f.frameBytes) {
                var m = 0.0
                for (k in 0 until f.ch) m += if (f.isFloat) ob.float.toDouble() else ob.short / 32768.0
                m /= f.ch
                acc += m * m; n++; frames++
                if (n >= block) {
                    // −50 dBFS: the first sound (a quiet fade-in already counts as sound).
                    if (acc / n > 1e-5) { found = ((frames - n) * 1000L / f.rate).coerceAtLeast(0L); return@decode false }
                    acc = 0.0; n = 0
                }
            }
            frames <= f.rate * 8L
        }
        return found.coerceAtLeast(0L)
    }
}
