// ff007 — engine007's own FFmpeg decoding (2026-12-10 20:34, engine step 3: "all missing decoding capabilities
// compared to libVLC"). Step 1: sound. Opens any file or stream FFmpeg reads (a path, an http address of the app's
// SMB / SFTP bridges or Plex, or an open file descriptor for content:// files), decodes its sound to 32-bit float
// stereo (or mono) at its own rate (above 192 kHz: halved, e.g. DSD), and reports its length, format and tags. The
// Kotlin side (player/FfAudio.kt) serves it to Media3 as a WAV stream, so everything after the decoder (DSP, gapless,
// crossfade, meters) works unchanged. FFmpeg 7.x, LGPL build (see ffmpeg/LICENSE).
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <errno.h>
#include <android/log.h>
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libavutil/opt.h>
#include <libavutil/channel_layout.h>
#include <libswresample/swresample.h>
#ifdef HAVE_NFS
#include "nfs007.h"
#endif

#define TAG "ff007"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

typedef struct {
    AVFormatContext *fmt;
    AVCodecContext *dec;
    SwrContext *swr;
    AVPacket *pkt;
    AVFrame *frm;
    int stream;
    int fd;                 // >= 0: reading an open file descriptor through our own I/O
    AVIOContext *avio;
    void *nfs;              // nfs:// read through libnfs (nfs007)
    int out_rate, out_ch;
    int eof;
    // decoded but not yet handed out (interleaved float)
    float *pend; int pend_frames, pend_pos, pend_cap;
    int64_t skip_until;     // after a seek: frames before this sample position are dropped (exact position)
    int64_t pos;            // current output sample position
    int landing;            // after a seek: the next decoded frame tells where the decoder landed
    char err[256];
} Ff;

static int fd_read(void *op, uint8_t *buf, int n) {
    Ff *f = (Ff *) op;
    ssize_t r = read(f->fd, buf, (size_t) n);
    if (r == 0) return AVERROR_EOF;
    return r < 0 ? AVERROR(errno) : (int) r;
}

static int64_t fd_seek(void *op, int64_t off, int whence) {
    Ff *f = (Ff *) op;
    if (whence == AVSEEK_SIZE) {
        off_t cur = lseek(f->fd, 0, SEEK_CUR), end = lseek(f->fd, 0, SEEK_END);
        lseek(f->fd, cur, SEEK_SET);
        return end;
    }
    return lseek(f->fd, off, whence & ~AVSEEK_FORCE);
}

static void ff_free(Ff *f) {
    if (!f) return;
    if (f->swr) swr_free(&f->swr);
    if (f->dec) avcodec_free_context(&f->dec);
    if (f->fmt) avformat_close_input(&f->fmt);
    if (f->avio) { av_freep(&f->avio->buffer); avio_context_free(&f->avio); }
#ifdef HAVE_NFS
    if (f->nfs) nfsio_close((NfsIo *) f->nfs);
#endif
    if (f->pkt) av_packet_free(&f->pkt);
    if (f->frm) av_frame_free(&f->frm);
    free(f->pend);
    free(f);
}

static void set_err(Ff *f, const char *what, int e) {
    char b[128]; av_strerror(e, b, sizeof b);
    snprintf(f->err, sizeof f->err, "%s: %s", what, b);
}

static int open_ff(Ff *f, const char *url) {
    int e;
    f->fmt = avformat_alloc_context();
    if (f->fd >= 0) {
        unsigned char *buf = av_malloc(65536);
        f->avio = avio_alloc_context(buf, 65536, 0, f, fd_read, NULL, fd_seek);
        f->fmt->pb = f->avio;
        f->fmt->flags |= AVFMT_FLAG_CUSTOM_IO;
    }
#ifdef HAVE_NFS
    else if (url && strncmp(url, "nfs://", 6) == 0) {
        f->nfs = nfsio_open(url, f->err, sizeof f->err);
        if (!f->nfs) return -1;
        unsigned char *buf = av_malloc(262144);
        f->avio = avio_alloc_context(buf, 262144, 0, f->nfs, nfsio_read, NULL, nfsio_seek);
        f->fmt->pb = f->avio;
        f->fmt->flags |= AVFMT_FLAG_CUSTOM_IO;
    }
#endif
    AVDictionary *opt = NULL;
    av_dict_set(&opt, "user_agent", "prj007", 0);
    av_dict_set(&opt, "reconnect", "1", 0);
    av_dict_set(&opt, "rw_timeout", "15000000", 0);
    e = avformat_open_input(&f->fmt, f->avio ? "" : url, NULL, &opt);
    av_dict_free(&opt);
    if (e < 0) { set_err(f, "open", e); return e; }
    avformat_find_stream_info(f->fmt, NULL);
    const AVCodec *codec = NULL;
    f->stream = av_find_best_stream(f->fmt, AVMEDIA_TYPE_AUDIO, -1, -1, &codec, 0);
    if (f->stream < 0 || !codec) { snprintf(f->err, sizeof f->err, "no sound in the file"); return -1; }
    // Only the sound is read: the other streams (pictures, video) are skipped.
    for (unsigned i = 0; i < f->fmt->nb_streams; i++) if ((int) i != f->stream) f->fmt->streams[i]->discard = AVDISCARD_ALL;
    f->dec = avcodec_alloc_context3(codec);
    avcodec_parameters_to_context(f->dec, f->fmt->streams[f->stream]->codecpar);
    f->dec->pkt_timebase = f->fmt->streams[f->stream]->time_base;
    if ((e = avcodec_open2(f->dec, codec, NULL)) < 0) { set_err(f, "decoder", e); return e; }
    int in_rate = f->dec->sample_rate > 0 ? f->dec->sample_rate : 44100;
    f->out_rate = in_rate; while (f->out_rate > 192000) f->out_rate /= 2;      // DSD 2.8 MHz → 176.4 kHz
    f->out_ch = f->dec->ch_layout.nb_channels == 1 ? 1 : 2;                     // more than 2 channels: mixed down to stereo
    AVChannelLayout out_l; av_channel_layout_default(&out_l, f->out_ch);
    AVChannelLayout in_l;
    if (f->dec->ch_layout.order == AV_CHANNEL_ORDER_UNSPEC || f->dec->ch_layout.nb_channels == 0)
        av_channel_layout_default(&in_l, f->dec->ch_layout.nb_channels > 0 ? f->dec->ch_layout.nb_channels : 2);
    else av_channel_layout_copy(&in_l, &f->dec->ch_layout);
    e = swr_alloc_set_opts2(&f->swr, &out_l, AV_SAMPLE_FMT_FLT, f->out_rate, &in_l, f->dec->sample_fmt, in_rate, 0, NULL);
    av_channel_layout_uninit(&in_l);
    if (e < 0 || swr_init(f->swr) < 0) { snprintf(f->err, sizeof f->err, "resampler"); return -1; }
    f->pkt = av_packet_alloc(); f->frm = av_frame_alloc();
    return 0;
}

JNIEXPORT jlong JNICALL Java_app_prj007_player_FfAudio_nOpen(JNIEnv *env, jclass c, jstring jurl, jint fd) {
    Ff *f = calloc(1, sizeof(Ff));
    f->fd = fd;
    const char *url = jurl ? (*env)->GetStringUTFChars(env, jurl, NULL) : NULL;
    int e = open_ff(f, url ? url : "");
    if (url) (*env)->ReleaseStringUTFChars(env, jurl, url);
    if (e < 0) { LOGE("open failed: %s", f->err); jlong r = -(jlong) 1; ff_free(f); return r; }
    return (jlong) (intptr_t) f;
}

/** Why the last open failed (a short text). */
static char last_err[256];
JNIEXPORT jstring JNICALL Java_app_prj007_player_FfAudio_nOpenError(JNIEnv *env, jclass c, jstring jurl, jint fd) {
    // Opens again only to tell why (called after a failed open, rarely).
    Ff *f = calloc(1, sizeof(Ff)); f->fd = fd;
    const char *url = jurl ? (*env)->GetStringUTFChars(env, jurl, NULL) : NULL;
    if (f->fd >= 0) lseek(f->fd, 0, SEEK_SET);
    open_ff(f, url ? url : "");
    if (url) (*env)->ReleaseStringUTFChars(env, jurl, url);
    strncpy(last_err, f->err, sizeof last_err - 1);
    ff_free(f);
    return (*env)->NewStringUTF(env, last_err);
}

static void json_str(char *out, size_t cap, const char *k, const char *v) {
    size_t n = strlen(out);
    snprintf(out + n, cap - n, "\"%s\":\"", k);
    n = strlen(out);
    for (const char *p = v; *p && n + 8 < cap; p++) {
        unsigned char ch = (unsigned char) *p;
        if (ch == '"' || ch == '\\') { out[n++] = '\\'; out[n++] = (char) ch; }
        else if (ch < 0x20) { out[n++] = ' '; }
        else out[n++] = (char) ch;
    }
    out[n] = 0;
    strncat(out, "\",", cap - strlen(out) - 1);
}

/** Length, format and tags as JSON (tag keys in lower case). */
JNIEXPORT jstring JNICALL Java_app_prj007_player_FfAudio_nInfo(JNIEnv *env, jclass c, jlong h) {
    Ff *f = (Ff *) (intptr_t) h;
    static char out[16384];
    out[0] = 0;
    AVStream *st = f->fmt->streams[f->stream];
    int64_t dur = f->fmt->duration != AV_NOPTS_VALUE ? f->fmt->duration / 1000 :
        (st->duration != AV_NOPTS_VALUE ? av_rescale_q(st->duration, st->time_base, (AVRational){1, 1000}) : -1);
    char num[64];
    strcat(out, "{");
    snprintf(num, sizeof num, "\"durationMs\":%lld,", (long long) dur); strcat(out, num);
    snprintf(num, sizeof num, "\"rate\":%d,", f->dec->sample_rate); strcat(out, num);
    snprintf(num, sizeof num, "\"outRate\":%d,", f->out_rate); strcat(out, num);
    snprintf(num, sizeof num, "\"channels\":%d,", f->dec->ch_layout.nb_channels); strcat(out, num);
    snprintf(num, sizeof num, "\"outChannels\":%d,", f->out_ch); strcat(out, num);
    snprintf(num, sizeof num, "\"bits\":%d,", f->dec->bits_per_raw_sample > 0 ? f->dec->bits_per_raw_sample : av_get_bytes_per_sample(f->dec->sample_fmt) * 8); strcat(out, num);
    snprintf(num, sizeof num, "\"bitrate\":%lld,", (long long) (f->fmt->bit_rate > 0 ? f->fmt->bit_rate : f->dec->bit_rate)); strcat(out, num);
    json_str(out, sizeof out, "codec", f->dec->codec ? f->dec->codec->name : "?");
    json_str(out, sizeof out, "container", f->fmt->iformat ? f->fmt->iformat->name : "?");
    strcat(out, "\"tags\":{");
    const AVDictionaryEntry *t = NULL;
    AVDictionary *dicts[2] = { f->fmt->metadata, st->metadata };
    int any = 0;
    for (int d = 0; d < 2; d++) {
        t = NULL;
        while ((t = av_dict_iterate(dicts[d], t))) {
            char k[96]; size_t i = 0;
            for (; t->key[i] && i < sizeof k - 1; i++) k[i] = (char) ((t->key[i] >= 'A' && t->key[i] <= 'Z') ? t->key[i] + 32 : t->key[i]);
            k[i] = 0;
            if (strlen(out) + strlen(t->value) + 200 > sizeof out) break;
            json_str(out, sizeof out, k, t->value);
            any = 1;
        }
    }
    if (any) out[strlen(out) - 1] = 0;                 // the last comma
    strcat(out, "}}");
    return (*env)->NewStringUTF(env, out);
}

/** Decodes into the pending buffer; 0 when something was added, 1 at the end, < 0 on an error. */
static int decode_more(Ff *f) {
    for (;;) {
        int e = avcodec_receive_frame(f->dec, f->frm);
        if (e == 0) {
            if (f->landing) {
                // Where the seek landed (the key frame before the target): counted from there, the rest dropped.
                AVStream *st = f->fmt->streams[f->stream];
                int64_t t = f->frm->best_effort_timestamp;
                if (t != AV_NOPTS_VALUE) {
                    if (st->start_time != AV_NOPTS_VALUE) t -= st->start_time;
                    int64_t landed = av_rescale_q(t, st->time_base, (AVRational){1, f->out_rate});
                    if (landed >= 0 && landed <= f->skip_until) f->pos = landed;
                }
                f->landing = 0;
            }
            int max = swr_get_out_samples(f->swr, f->frm->nb_samples);
            int need = (f->pend_frames + max) * f->out_ch;
            if (need > f->pend_cap) { f->pend_cap = need * 2; f->pend = realloc(f->pend, (size_t) f->pend_cap * sizeof(float)); }
            uint8_t *dst = (uint8_t *) (f->pend + f->pend_frames * f->out_ch);
            int n = swr_convert(f->swr, &dst, max, (const uint8_t **) f->frm->extended_data, f->frm->nb_samples);
            av_frame_unref(f->frm);
            if (n > 0) { f->pend_frames += n; return 0; }
            continue;
        }
        if (e == AVERROR_EOF) {
            // The resampler's last samples.
            int max = swr_get_out_samples(f->swr, 0);
            if (max > 0) {
                int need = (f->pend_frames + max) * f->out_ch;
                if (need > f->pend_cap) { f->pend_cap = need * 2; f->pend = realloc(f->pend, (size_t) f->pend_cap * sizeof(float)); }
                uint8_t *dst = (uint8_t *) (f->pend + f->pend_frames * f->out_ch);
                int n = swr_convert(f->swr, &dst, max, NULL, 0);
                if (n > 0) { f->pend_frames += n; return 0; }
            }
            return 1;
        }
        if (e != AVERROR(EAGAIN)) return e;
        if (f->eof) { avcodec_send_packet(f->dec, NULL); continue; }
        e = av_read_frame(f->fmt, f->pkt);
        if (e < 0) { f->eof = 1; avcodec_send_packet(f->dec, NULL); continue; }
        if (f->pkt->stream_index == f->stream) {
            int s = avcodec_send_packet(f->dec, f->pkt);
            if (s < 0 && s != AVERROR(EAGAIN) && s != AVERROR_INVALIDDATA) { av_packet_unref(f->pkt); return s; }
        }
        av_packet_unref(f->pkt);
    }
}

/** Fills [dst] (room for [cap] floats) with interleaved float samples; the number of floats, 0 at the end, < 0 on an error. */
int ff_read(Ff *f, float *dst, int cap) {
    int wanted = cap / f->out_ch;
    int got = 0;
    int result = 0;
    while (got < wanted) {
        if (f->pend_pos >= f->pend_frames) {
            f->pend_pos = f->pend_frames = 0;
            int e = decode_more(f);
            if (e == 1) break;
            if (e < 0) { result = e; break; }
            continue;
        }
        int avail = f->pend_frames - f->pend_pos;
        // After a seek: drop what lies before the asked position.
        if (f->pos < f->skip_until) {
            int drop = (int) (f->skip_until - f->pos); if (drop > avail) drop = avail;
            f->pend_pos += drop; f->pos += drop; continue;
        }
        int n = wanted - got; if (n > avail) n = avail;
        memcpy(dst + got * f->out_ch, f->pend + f->pend_pos * f->out_ch, (size_t) n * f->out_ch * sizeof(float));
        f->pend_pos += n; got += n; f->pos += n;
    }
    if (got == 0 && result < 0) return result;
    return got * f->out_ch;
}

/** Fills [out] with up to its size of interleaved float samples; returns the number of floats, 0 at the end, < 0 on an error. */
JNIEXPORT jint JNICALL Java_app_prj007_player_FfAudio_nRead(JNIEnv *env, jclass c, jlong h, jfloatArray out) {
    Ff *f = (Ff *) (intptr_t) h;
    jsize cap = (*env)->GetArrayLength(env, out);
    // Decoded into a plain buffer first (decoding may take a while; the Java array isn't held meanwhile).
    float *tmp = malloc((size_t) cap * sizeof(float));
    int n = ff_read(f, tmp, cap);
    if (n > 0) (*env)->SetFloatArrayRegion(env, out, 0, n, tmp);
    free(tmp);
    return n;
}

/** Moves to [ms] (exact to the sample: decoded from the key frame before it, the rest dropped). */
int ff_seek(Ff *f, int64_t ms) {
    AVStream *st = f->fmt->streams[f->stream];
    int64_t ts = av_rescale_q(ms, (AVRational){1, 1000}, st->time_base);
    if (st->start_time != AV_NOPTS_VALUE) ts += st->start_time;
    int e = av_seek_frame(f->fmt, f->stream, ts, AVSEEK_FLAG_BACKWARD);
    if (e < 0) e = avformat_seek_file(f->fmt, -1, INT64_MIN, ms * 1000, ms * 1000, 0);
    avcodec_flush_buffers(f->dec);
    swr_close(f->swr); swr_init(f->swr);
    f->eof = 0; f->pend_frames = f->pend_pos = 0;
    // Until the first decoded frame says where the decoder landed, the target counts as the position.
    f->skip_until = av_rescale(ms, f->out_rate, 1000);
    f->pos = f->skip_until;
    f->landing = e >= 0;
    return e < 0 ? e : 0;
}

JNIEXPORT jint JNICALL Java_app_prj007_player_FfAudio_nSeek(JNIEnv *env, jclass c, jlong h, jlong ms) {
    return ff_seek((Ff *) (intptr_t) h, ms);
}

JNIEXPORT void JNICALL Java_app_prj007_player_FfAudio_nClose(JNIEnv *env, jclass c, jlong h) {
    ff_free((Ff *) (intptr_t) h);
}

JNIEXPORT jstring JNICALL Java_app_prj007_player_FfAudio_nVersion(JNIEnv *env, jclass c) {
    char b[128];
    snprintf(b, sizeof b, "FFmpeg %s (avcodec %d.%d)", av_version_info(), LIBAVCODEC_VERSION_MAJOR, LIBAVCODEC_VERSION_MINOR);
    return (*env)->NewStringUTF(env, b);
}
