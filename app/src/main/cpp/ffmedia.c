// ffmedia — engine007's FFmpeg parts for whatever Media3 and the phone can't do themselves (2026-12-10, engine steps
// 2–4: libVLC removed). Three pieces, each used from Kotlin (player/ff/*):
//  - demuxer: opens a file / stream FFmpeg reads (ASF / WMV, RealMedia, Ogg Theora, NUT, WTV, DV …) and hands out its
//    packets; FfExtractor turns them into Media3 samples (Media3 keeps timing, buffering, seeking, A/V sync);
//  - audio decoder: any codec FFmpeg knows (WMA, AC-3, E-AC-3, DTS, TrueHD, Cook, MP2 …) to float or 16-bit PCM,
//    at most 2 channels (mixed down), at most 192 kHz — FfAudioRenderer;
//  - video decoder: any codec FFmpeg knows (WMV / VC-1, MPEG-2, MPEG-4 ASP, RealVideo, Theora, H.264 / HEVC when
//    the phone can't …) to I420 frames, drawn on the video surface as YV12 — FfVideoRenderer.
// Codec parameters travel between the demuxer and the decoders as one byte array (struct + extradata, same process).
// FFmpeg 7.x, LGPL build.
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <errno.h>
#include <stdio.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libavutil/opt.h>
#include <libavutil/imgutils.h>
#include <libavutil/channel_layout.h>
#include <libswresample/swresample.h>
#include <libswscale/swscale.h>
#ifdef HAVE_NFS
#include "nfs007.h"
#endif

#define TAG "ffmedia"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)
#define FN(ret, name) JNIEXPORT ret JNICALL Java_app_prj007_player_ff_FfNative_##name

// ---------------------------------------------------------------- codec parameters as bytes

#define PMAGIC 0x31504646   /* "FFP1" */
typedef struct {
    int32_t magic, type, codec_id; uint32_t codec_tag; int32_t format;
    int64_t bit_rate;
    int32_t bits_per_coded_sample, bits_per_raw_sample, profile, level;
    int32_t width, height, sar_num, sar_den, field_order;
    int32_t color_range, color_primaries, color_trc, color_space, chroma_location;
    int32_t sample_rate, channels; uint64_t ch_mask;
    int32_t block_align, frame_size, initial_padding, trailing_padding, seek_preroll;
    int32_t extradata_size;
} Params;

static jbyteArray params_to_bytes(JNIEnv *env, const AVCodecParameters *p) {
    Params q; memset(&q, 0, sizeof q);
    q.magic = PMAGIC; q.type = p->codec_type; q.codec_id = p->codec_id; q.codec_tag = p->codec_tag; q.format = p->format;
    q.bit_rate = p->bit_rate; q.bits_per_coded_sample = p->bits_per_coded_sample; q.bits_per_raw_sample = p->bits_per_raw_sample;
    q.profile = p->profile; q.level = p->level; q.width = p->width; q.height = p->height;
    q.sar_num = p->sample_aspect_ratio.num; q.sar_den = p->sample_aspect_ratio.den; q.field_order = p->field_order;
    q.color_range = p->color_range; q.color_primaries = p->color_primaries; q.color_trc = p->color_trc;
    q.color_space = p->color_space; q.chroma_location = p->chroma_location;
    q.sample_rate = p->sample_rate; q.channels = p->ch_layout.nb_channels;
    q.ch_mask = p->ch_layout.order == AV_CHANNEL_ORDER_NATIVE ? p->ch_layout.u.mask : 0;
    q.block_align = p->block_align; q.frame_size = p->frame_size; q.initial_padding = p->initial_padding;
    q.trailing_padding = p->trailing_padding; q.seek_preroll = p->seek_preroll;
    q.extradata_size = p->extradata ? p->extradata_size : 0;
    jbyteArray a = (*env)->NewByteArray(env, (jsize) (sizeof q + q.extradata_size));
    if (!a) return NULL;
    (*env)->SetByteArrayRegion(env, a, 0, sizeof q, (const jbyte *) &q);
    if (q.extradata_size > 0) (*env)->SetByteArrayRegion(env, a, sizeof q, q.extradata_size, (const jbyte *) p->extradata);
    return a;
}

/** Fills [p] from a byte array made by params_to_bytes; 0 = done. */
static int params_from_bytes(JNIEnv *env, jbyteArray a, AVCodecParameters *p) {
    jsize n = (*env)->GetArrayLength(env, a);
    if (n < (jsize) sizeof(Params)) return -1;
    Params q; (*env)->GetByteArrayRegion(env, a, 0, sizeof q, (jbyte *) &q);
    if (q.magic != PMAGIC || q.extradata_size < 0 || (jsize) sizeof q + q.extradata_size > n) return -1;
    p->codec_type = q.type; p->codec_id = q.codec_id; p->codec_tag = q.codec_tag; p->format = q.format;
    p->bit_rate = q.bit_rate; p->bits_per_coded_sample = q.bits_per_coded_sample; p->bits_per_raw_sample = q.bits_per_raw_sample;
    p->profile = q.profile; p->level = q.level; p->width = q.width; p->height = q.height;
    p->sample_aspect_ratio = (AVRational) {q.sar_num, q.sar_den}; p->field_order = q.field_order;
    p->color_range = q.color_range; p->color_primaries = q.color_primaries; p->color_trc = q.color_trc;
    p->color_space = q.color_space; p->chroma_location = q.chroma_location;
    p->sample_rate = q.sample_rate;
    av_channel_layout_uninit(&p->ch_layout);
    if (q.ch_mask) av_channel_layout_from_mask(&p->ch_layout, q.ch_mask);
    else if (q.channels > 0) av_channel_layout_default(&p->ch_layout, q.channels);
    p->block_align = q.block_align; p->frame_size = q.frame_size; p->initial_padding = q.initial_padding;
    p->trailing_padding = q.trailing_padding; p->seek_preroll = q.seek_preroll;
    av_freep(&p->extradata); p->extradata_size = 0;
    if (q.extradata_size > 0) {
        p->extradata = av_mallocz(q.extradata_size + AV_INPUT_BUFFER_PADDING_SIZE);
        if (!p->extradata) return -1;
        (*env)->GetByteArrayRegion(env, a, sizeof q, q.extradata_size, (jbyte *) p->extradata);
        p->extradata_size = q.extradata_size;
    }
    return 0;
}

/** A decoder context from a params array, or from a codec name + extradata (formats Media3 reads itself). */
static AVCodecContext *open_codec(JNIEnv *env, jbyteArray params, jstring jname, jbyteArray extra, int rate, int ch,
                                  int width, int height, int video, char *err, size_t errn) {
    AVCodecParameters *p = avcodec_parameters_alloc();
    const AVCodec *codec = NULL;
    AVCodecContext *c = NULL;
    if (!p) { snprintf(err, errn, "out of memory"); return NULL; }
    if (params) {
        if (params_from_bytes(env, params, p) != 0) { snprintf(err, errn, "bad codec parameters"); goto fail; }
        codec = avcodec_find_decoder(p->codec_id);
    } else if (jname) {
        const char *name = (*env)->GetStringUTFChars(env, jname, NULL);
        codec = avcodec_find_decoder_by_name(name);
        (*env)->ReleaseStringUTFChars(env, jname, name);
        if (codec) {
            p->codec_type = video ? AVMEDIA_TYPE_VIDEO : AVMEDIA_TYPE_AUDIO;
            p->codec_id = codec->id;
            if (video) { p->width = width; p->height = height; }
            else { p->sample_rate = rate; if (ch > 0) av_channel_layout_default(&p->ch_layout, ch); }
            if (extra) {
                jsize n = (*env)->GetArrayLength(env, extra);
                if (n > 0) {
                    p->extradata = av_mallocz(n + AV_INPUT_BUFFER_PADDING_SIZE);
                    (*env)->GetByteArrayRegion(env, extra, 0, n, (jbyte *) p->extradata);
                    p->extradata_size = n;
                }
            }
        }
    }
    if (!codec) { snprintf(err, errn, "no FFmpeg decoder for this codec"); goto fail; }
    c = avcodec_alloc_context3(codec);
    if (!c || avcodec_parameters_to_context(c, p) < 0) { snprintf(err, errn, "decoder set-up failed"); goto fail; }
    c->pkt_timebase = (AVRational) {1, 1000000};
    if (video) { c->thread_count = 0; c->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE; }
    int e = avcodec_open2(c, codec, NULL);
    if (e < 0) { char b[96]; av_strerror(e, b, sizeof b); snprintf(err, errn, "%s: %s", codec->name, b); goto fail; }
    avcodec_parameters_free(&p);
    return c;
fail:
    if (c) avcodec_free_context(&c);
    avcodec_parameters_free(&p);
    return NULL;
}

static char last_err[256];
FN(jstring, lastError)(JNIEnv *env, jclass cls) { return (*env)->NewStringUTF(env, last_err); }

// ---------------------------------------------------------------- demuxer

typedef struct {
    AVFormatContext *fmt;
    AVIOContext *avio;
    int fd;
    void *nfs;            // nfs:// read through libnfs (nfs007)
    AVPacket *pkt;
    int pending;          // pkt holds a packet not yet handed out (the Kotlin buffer was too small)
    int64_t start;        // container start time (µs) — taken off every timestamp, so the media starts at 0
    unsigned char *used;  // streams handed out (audio / video, not cover pictures)
} Dmx;

static int dmx_read(void *op, uint8_t *buf, int n) {
    Dmx *d = (Dmx *) op;
    ssize_t r = read(d->fd, buf, (size_t) n);
    if (r == 0) return AVERROR_EOF;
    return r < 0 ? AVERROR(errno) : (int) r;
}
static int64_t dmx_seek(void *op, int64_t off, int whence) {
    Dmx *d = (Dmx *) op;
    if (whence == AVSEEK_SIZE) {
        off_t cur = lseek(d->fd, 0, SEEK_CUR), end = lseek(d->fd, 0, SEEK_END);
        lseek(d->fd, cur, SEEK_SET);
        return end;
    }
    return lseek(d->fd, off, whence & ~AVSEEK_FORCE);
}

static void dmx_free(Dmx *d) {
    if (!d) return;
    if (d->fmt) avformat_close_input(&d->fmt);
    if (d->avio) { av_freep(&d->avio->buffer); avio_context_free(&d->avio); }
#ifdef HAVE_NFS
    if (d->nfs) nfsio_close((NfsIo *) d->nfs);
#endif
    if (d->pkt) av_packet_free(&d->pkt);
    free(d->used);
    free(d);
}

FN(jlong, dOpen)(JNIEnv *env, jclass cls, jstring jurl, jint fd) {
    Dmx *d = calloc(1, sizeof(Dmx));
    const char *url = NULL;
    int e;
    last_err[0] = 0;
    if (!d) return 0;
    d->fd = fd;
    d->fmt = avformat_alloc_context();
    d->pkt = av_packet_alloc();
    if (fd >= 0) {
        unsigned char *buf = av_malloc(65536);
        d->avio = avio_alloc_context(buf, 65536, 0, d, dmx_read, NULL, dmx_seek);
        d->fmt->pb = d->avio;
        d->fmt->flags |= AVFMT_FLAG_CUSTOM_IO;
    } else if (jurl) url = (*env)->GetStringUTFChars(env, jurl, NULL);
#ifdef HAVE_NFS
    if (url && strncmp(url, "nfs://", 6) == 0) {
        d->nfs = nfsio_open(url, last_err, sizeof last_err);
        if (!d->nfs) { (*env)->ReleaseStringUTFChars(env, jurl, url); avformat_free_context(d->fmt); d->fmt = NULL; dmx_free(d); return 0; }
        unsigned char *buf = av_malloc(262144);
        d->avio = avio_alloc_context(buf, 262144, 0, d->nfs, nfsio_read, NULL, nfsio_seek);
        d->fmt->pb = d->avio;
        d->fmt->flags |= AVFMT_FLAG_CUSTOM_IO;
    }
#endif
    AVDictionary *opt = NULL;
    av_dict_set(&opt, "rw_timeout", "15000000", 0);
    e = avformat_open_input(&d->fmt, url && !d->avio ? url : "", NULL, &opt);
    av_dict_free(&opt);
    if (url) (*env)->ReleaseStringUTFChars(env, jurl, url);
    if (e < 0) { char b[96]; av_strerror(e, b, sizeof b); snprintf(last_err, sizeof last_err, "open: %s", b); d->fmt = NULL; dmx_free(d); return 0; }
    e = avformat_find_stream_info(d->fmt, NULL);
    if (e < 0) { char b[96]; av_strerror(e, b, sizeof b); snprintf(last_err, sizeof last_err, "stream info: %s", b); dmx_free(d); return 0; }
    d->start = d->fmt->start_time != AV_NOPTS_VALUE ? d->fmt->start_time : 0;
    // Containers that store only decode times (AVI with B-frames …): FFmpeg works out each packet's presentation time.
    d->fmt->flags |= AVFMT_FLAG_GENPTS;
    d->used = calloc(d->fmt->nb_streams ? d->fmt->nb_streams : 1, 1);
    int any = 0;
    for (unsigned i = 0; i < d->fmt->nb_streams; i++) {
        AVStream *st = d->fmt->streams[i];
        int t = st->codecpar->codec_type;
        if ((t == AVMEDIA_TYPE_AUDIO || t == AVMEDIA_TYPE_VIDEO) && !(st->disposition & AV_DISPOSITION_ATTACHED_PIC)
            && st->codecpar->codec_id != AV_CODEC_ID_NONE) { d->used[i] = 1; any = 1; }
        else st->discard = AVDISCARD_ALL;
    }
    if (!any) { snprintf(last_err, sizeof last_err, "no sound or picture inside"); dmx_free(d); return 0; }
    return (jlong) (intptr_t) d;
}

static void json_str(char *o, size_t n, const char *s) {
    size_t k = strlen(o);
    if (k + 2 >= n) return;
    o[k++] = '"';
    for (; s && *s && k + 3 < n; s++) {
        unsigned char ch = (unsigned char) *s;
        if (ch == '"' || ch == '\\') { o[k++] = '\\'; o[k++] = ch; }
        else if (ch < 0x20) o[k++] = ' ';
        else o[k++] = ch;
    }
    o[k++] = '"'; o[k] = 0;
}

FN(jstring, dInfo)(JNIEnv *env, jclass cls, jlong h) {
    Dmx *d = (Dmx *) (intptr_t) h;
    const size_t on = 16384;
    char *o = malloc(on);
    char t[512];
    if (!o) return NULL;
    o[0] = 0;
    int64_t dur = d->fmt->duration != AV_NOPTS_VALUE ? d->fmt->duration : -1;
    snprintf(o, on, "{\"durationUs\":%lld,\"seekable\":%d,\"container\":", (long long) dur,
             d->fmt->pb ? (d->fmt->pb->seekable & AVIO_SEEKABLE_NORMAL ? 1 : 0) : 1);
    json_str(o, on, d->fmt->iformat ? d->fmt->iformat->name : "");
    strncat(o, ",\"streams\":[", on - strlen(o) - 1);
    int first = 1;
    for (unsigned i = 0; i < d->fmt->nb_streams; i++) {
        if (!d->used[i]) continue;
        AVStream *st = d->fmt->streams[i];
        AVCodecParameters *p = st->codecpar;
        const AVCodecDescriptor *cd = avcodec_descriptor_get(p->codec_id);
        AVDictionaryEntry *lang = av_dict_get(st->metadata, "language", NULL, 0);
        AVDictionaryEntry *title = av_dict_get(st->metadata, "title", NULL, 0);
        double fps = st->avg_frame_rate.den ? av_q2d(st->avg_frame_rate) : (st->r_frame_rate.den ? av_q2d(st->r_frame_rate) : 0);
        snprintf(t, sizeof t, "%s{\"index\":%u,\"type\":\"%s\",\"width\":%d,\"height\":%d,\"fps\":%.3f,\"rate\":%d,\"channels\":%d,"
                 "\"bitrate\":%lld,\"default\":%d,\"sarNum\":%d,\"sarDen\":%d,\"codec\":",
                 first ? "" : ",", i, p->codec_type == AVMEDIA_TYPE_VIDEO ? "video" : "audio", p->width, p->height, fps,
                 p->sample_rate, p->ch_layout.nb_channels, (long long) p->bit_rate,
                 (st->disposition & AV_DISPOSITION_DEFAULT) ? 1 : 0, p->sample_aspect_ratio.num, p->sample_aspect_ratio.den);
        strncat(o, t, on - strlen(o) - 1);
        json_str(o, on, cd ? cd->name : "unknown");
        strncat(o, ",\"lang\":", on - strlen(o) - 1); json_str(o, on, lang ? lang->value : "");
        strncat(o, ",\"title\":", on - strlen(o) - 1); json_str(o, on, title ? title->value : "");
        strncat(o, "}", on - strlen(o) - 1);
        first = 0;
    }
    strncat(o, "]}", on - strlen(o) - 1);
    jstring r = (*env)->NewStringUTF(env, o);
    free(o);
    return r;
}

FN(jbyteArray, dParams)(JNIEnv *env, jclass cls, jlong h, jint index) {
    Dmx *d = (Dmx *) (intptr_t) h;
    if (index < 0 || (unsigned) index >= d->fmt->nb_streams) return NULL;
    return params_to_bytes(env, d->fmt->streams[index]->codecpar);
}

/**
 * The next packet of a stream handed out: its bytes into [buf] (direct, [cap] bytes); meta = stream, pts µs (or
 * Long.MIN_VALUE), flags (1 = key frame), duration µs. Returns its size; -1 at the end; -2 on a read error; a packet
 * larger than [cap] returns -(size + 10) and is kept for the next call (with a bigger buffer).
 */
FN(jint, dRead)(JNIEnv *env, jclass cls, jlong h, jobject buf, jint cap, jlongArray jmeta) {
    Dmx *d = (Dmx *) (intptr_t) h;
    if (!d->pending) {
        for (;;) {
            int e = av_read_frame(d->fmt, d->pkt);
            if (e == AVERROR_EOF || (e < 0 && avio_feof(d->fmt->pb))) return -1;
            if (e < 0) { char b[96]; av_strerror(e, b, sizeof b); snprintf(last_err, sizeof last_err, "read: %s", b); return -2; }
            if ((unsigned) d->pkt->stream_index < d->fmt->nb_streams && d->used[d->pkt->stream_index] && d->pkt->size > 0) break;
            av_packet_unref(d->pkt);
        }
        d->pending = 1;
    }
    AVPacket *k = d->pkt;
    if (k->size > cap) return -(k->size + 10);
    uint8_t *dst = (*env)->GetDirectBufferAddress(env, buf);
    if (!dst) return -2;
    memcpy(dst, k->data, k->size);
    AVStream *st = d->fmt->streams[k->stream_index];
    int64_t ts = k->pts != AV_NOPTS_VALUE ? k->pts : k->dts;
    jlong meta[4];
    meta[0] = k->stream_index;
    meta[1] = ts != AV_NOPTS_VALUE ? av_rescale_q(ts, st->time_base, AV_TIME_BASE_Q) - d->start : (jlong) INT64_MIN;
    meta[2] = (k->flags & AV_PKT_FLAG_KEY) ? 1 : 0;
    meta[3] = k->duration > 0 ? av_rescale_q(k->duration, st->time_base, AV_TIME_BASE_Q) : 0;
    (*env)->SetLongArrayRegion(env, jmeta, 0, 4, meta);
    int n = k->size;
    av_packet_unref(k);
    d->pending = 0;
    return n;
}

FN(jint, dSeek)(JNIEnv *env, jclass cls, jlong h, jlong us) {
    Dmx *d = (Dmx *) (intptr_t) h;
    if (d->pending) { av_packet_unref(d->pkt); d->pending = 0; }
    int e = avformat_seek_file(d->fmt, -1, INT64_MIN, us + d->start, us + d->start, 0);
    if (e < 0) e = av_seek_frame(d->fmt, -1, us + d->start, AVSEEK_FLAG_BACKWARD);
    return e < 0 ? -1 : 0;
}

FN(void, dClose)(JNIEnv *env, jclass cls, jlong h) { dmx_free((Dmx *) (intptr_t) h); }

// ---------------------------------------------------------------- audio decoder

typedef struct {
    AVCodecContext *c;
    SwrContext *swr;
    AVPacket *pkt;
    AVFrame *frm;
    int out_float, out_rate, out_ch;
    AVChannelLayout in_layout; int in_rate, in_fmt;
    uint8_t *scratch; int scratch_cap, scratch_n;
    char err[256];
} ADec;

static void adec_free(ADec *a) {
    if (!a) return;
    if (a->swr) swr_free(&a->swr);
    if (a->c) avcodec_free_context(&a->c);
    if (a->pkt) av_packet_free(&a->pkt);
    if (a->frm) av_frame_free(&a->frm);
    av_channel_layout_uninit(&a->in_layout);
    free(a->scratch);
    free(a);
}

FN(jlong, aOpen)(JNIEnv *env, jclass cls, jbyteArray params, jstring name, jbyteArray extra, jint rate, jint ch, jboolean outFloat) {
    ADec *a = calloc(1, sizeof(ADec));
    if (!a) return 0;
    last_err[0] = 0;
    a->c = open_codec(env, params, name, extra, rate, ch, 0, 0, 0, last_err, sizeof last_err);
    if (!a->c) { adec_free(a); return 0; }
    a->pkt = av_packet_alloc(); a->frm = av_frame_alloc();
    a->out_float = outFloat ? 1 : 0;
    return (jlong) (intptr_t) a;
}

/** (Re)builds the converter when the decoded format changes: ≤ 2 channels, ≤ 192 kHz, float or 16-bit, interleaved. */
static int adec_swr(ADec *a, AVFrame *f) {
    if (a->swr && f->sample_rate == a->in_rate && f->format == a->in_fmt && !av_channel_layout_compare(&f->ch_layout, &a->in_layout)) return 0;
    if (a->swr) swr_free(&a->swr);
    av_channel_layout_uninit(&a->in_layout);
    av_channel_layout_copy(&a->in_layout, &f->ch_layout);
    if (a->in_layout.nb_channels <= 0) av_channel_layout_default(&a->in_layout, 2);
    a->in_rate = f->sample_rate; a->in_fmt = f->format;
    int outr = f->sample_rate > 0 ? f->sample_rate : 48000;
    while (outr > 192000) outr /= 2;
    int outc = a->in_layout.nb_channels >= 2 ? 2 : 1;
    if (a->out_rate && (a->out_rate != outr || a->out_ch != outc)) {
        // The output format was already given to the player: keep it, convert to it.
        outr = a->out_rate; outc = a->out_ch;
    }
    AVChannelLayout ol; av_channel_layout_default(&ol, outc);
    int e = swr_alloc_set_opts2(&a->swr, &ol, a->out_float ? AV_SAMPLE_FMT_FLT : AV_SAMPLE_FMT_S16, outr,
                                &a->in_layout, f->format, f->sample_rate, 0, NULL);
    av_channel_layout_uninit(&ol);
    if (e < 0 || swr_init(a->swr) < 0) { snprintf(last_err, sizeof last_err, "sound conversion set-up failed"); return -1; }
    a->out_rate = outr; a->out_ch = outc;
    return 0;
}

static int adec_take(ADec *a, AVFrame *f) {
    if (adec_swr(a, f) < 0) return -1;
    int bps = (a->out_float ? 4 : 2) * a->out_ch;
    int max = swr_get_out_samples(a->swr, f->nb_samples) + 32;
    int need = a->scratch_n + max * bps;
    if (need > a->scratch_cap) {
        int nc = need + need / 2;
        uint8_t *nb = realloc(a->scratch, nc);
        if (!nb) return -1;
        a->scratch = nb; a->scratch_cap = nc;
    }
    uint8_t *out = a->scratch + a->scratch_n;
    int got = swr_convert(a->swr, &out, max, (const uint8_t **) f->extended_data, f->nb_samples);
    if (got < 0) return -1;
    a->scratch_n += got * bps;
    return 0;
}

/** Decodes one packet; returns the bytes of PCM waiting (taken with aCopy), -1 bad data (skipped), -2 failure. */
FN(jint, aDecode)(JNIEnv *env, jclass cls, jlong h, jobject in, jint size) {
    ADec *a = (ADec *) (intptr_t) h;
    a->scratch_n = 0;
    uint8_t *src = (*env)->GetDirectBufferAddress(env, in);
    if (!src) return -2;
    if (av_new_packet(a->pkt, size) < 0) return -2;
    memcpy(a->pkt->data, src, size);
    int e = avcodec_send_packet(a->c, a->pkt);
    av_packet_unref(a->pkt);
    if (e < 0 && e != AVERROR(EAGAIN)) return e == AVERROR_INVALIDDATA ? -1 : -2;
    for (;;) {
        e = avcodec_receive_frame(a->c, a->frm);
        if (e == AVERROR(EAGAIN) || e == AVERROR_EOF) break;
        if (e < 0) return e == AVERROR_INVALIDDATA ? -1 : -2;
        int r = adec_take(a, a->frm);
        av_frame_unref(a->frm);
        if (r < 0) return -2;
    }
    return a->scratch_n;
}

FN(void, aCopy)(JNIEnv *env, jclass cls, jlong h, jobject out, jint n) {
    ADec *a = (ADec *) (intptr_t) h;
    uint8_t *dst = (*env)->GetDirectBufferAddress(env, out);
    if (dst && n <= a->scratch_n) memcpy(dst, a->scratch, n);
}
FN(jint, aRate)(JNIEnv *env, jclass cls, jlong h) { return ((ADec *) (intptr_t) h)->out_rate; }
FN(jint, aChannels)(JNIEnv *env, jclass cls, jlong h) { return ((ADec *) (intptr_t) h)->out_ch; }
FN(jstring, aName)(JNIEnv *env, jclass cls, jlong h) { return (*env)->NewStringUTF(env, ((ADec *) (intptr_t) h)->c->codec->name); }
FN(void, aFlush)(JNIEnv *env, jclass cls, jlong h) {
    ADec *a = (ADec *) (intptr_t) h;
    avcodec_flush_buffers(a->c);
    if (a->swr) { swr_free(&a->swr); a->in_rate = 0; }
}
FN(void, aClose)(JNIEnv *env, jclass cls, jlong h) { adec_free((ADec *) (intptr_t) h); }

// ---------------------------------------------------------------- video decoder

#define VQ 16
typedef struct {
    AVCodecContext *c;
    AVPacket *pkt;
    AVPacket *q[VQ]; int qn;   // packets the decoder didn't take yet (it had frames to give first)
    AVFrame *frm;          // the frame decoded last, until copied out
    int have;
    struct SwsContext *sws; int sws_w, sws_h, sws_f;
    ANativeWindow *win; jobject surface; int win_w, win_h;
} VDec;

static void vdec_window_free(JNIEnv *env, VDec *v) {
    if (v->win) { ANativeWindow_release(v->win); v->win = NULL; }
    if (v->surface) { (*env)->DeleteGlobalRef(env, v->surface); v->surface = NULL; }
    v->win_w = v->win_h = 0;
}

FN(jlong, vOpen)(JNIEnv *env, jclass cls, jbyteArray params, jstring name, jbyteArray extra, jint w, jint hh) {
    VDec *v = calloc(1, sizeof(VDec));
    if (!v) return 0;
    last_err[0] = 0;
    v->c = open_codec(env, params, name, extra, 0, 0, w, hh, 1, last_err, sizeof last_err);
    if (!v->c) { free(v); return 0; }
    v->pkt = av_packet_alloc(); v->frm = av_frame_alloc();
    return (jlong) (intptr_t) v;
}

static int colorspace_of(const AVFrame *f) {
    switch (f->colorspace) {
        case AVCOL_SPC_BT709: return 2;
        case AVCOL_SPC_BT2020_NCL: case AVCOL_SPC_BT2020_CL: return 3;
        case AVCOL_SPC_BT470BG: case AVCOL_SPC_SMPTE170M: return 1;
        default: return f->height > 576 ? 2 : 1;
    }
}

/**
 * Sends one packet ([pts] µs) and takes one frame if the decoder has one. Returns 0 = a frame is ready (info: width,
 * height, Y stride, UV stride, colour space; ts[0] its time µs), 1 = none yet, -1 bad data (skipped), -2 failure.
 */
FN(jint, vDecode)(JNIEnv *env, jclass cls, jlong h, jobject in, jint size, jlong pts, jintArray jinfo, jlongArray jts) {
    VDec *v = (VDec *) (intptr_t) h;
    if (v->have) { av_frame_unref(v->frm); v->have = 0; }
    uint8_t *src = (*env)->GetDirectBufferAddress(env, in);
    if (!src) return -2;
    if (size > 0) {
        if (v->qn >= VQ) { av_packet_free(&v->q[0]); memmove(v->q, v->q + 1, sizeof(AVPacket *) * (VQ - 1)); v->qn--; }
        AVPacket *k = av_packet_alloc();
        if (!k || av_new_packet(k, size) < 0) { av_packet_free(&k); return -2; }
        memcpy(k->data, src, size);
        k->pts = pts; k->dts = AV_NOPTS_VALUE;
        v->q[v->qn++] = k;
    }
    int bad = 0;
    while (v->qn > 0) {
        int e = avcodec_send_packet(v->c, v->q[0]);
        if (e == AVERROR(EAGAIN)) break;                 // frames to take first: the packet waits
        av_packet_free(&v->q[0]); memmove(v->q, v->q + 1, sizeof(AVPacket *) * (VQ - 1)); v->qn--;
        if (e < 0) { if (e == AVERROR_INVALIDDATA) bad = 1; else return -2; }
    }
    int e = avcodec_receive_frame(v->c, v->frm);
    if (e == AVERROR(EAGAIN) && bad) return -1;
    if (e == AVERROR(EAGAIN) || e == AVERROR_EOF) return 1;
    if (e < 0) return e == AVERROR_INVALIDDATA ? -1 : -2;
    v->have = 1;
    int w = v->frm->width, ht = v->frm->height;
    jint info[5] = {w, ht, (w + 15) & ~15, (((w + 1) / 2) + 15) & ~15, colorspace_of(v->frm)};
    (*env)->SetIntArrayRegion(env, jinfo, 0, 5, info);
    jlong t = v->frm->best_effort_timestamp != AV_NOPTS_VALUE ? v->frm->best_effort_timestamp : v->frm->pts;
    if (t == AV_NOPTS_VALUE) t = pts;
    (*env)->SetLongArrayRegion(env, jts, 0, 1, &t);
    return 0;
}

/** Copies the ready frame into [out] as I420 with the strides vDecode gave (converted when it's another format). */
FN(jint, vCopy)(JNIEnv *env, jclass cls, jlong h, jobject out) {
    VDec *v = (VDec *) (intptr_t) h;
    if (!v->have) return -1;
    uint8_t *dst = (*env)->GetDirectBufferAddress(env, out);
    if (!dst) return -1;
    AVFrame *f = v->frm;
    int w = f->width, ht = f->height;
    int ys = (w + 15) & ~15, uvs = (((w + 1) / 2) + 15) & ~15, uvh = (ht + 1) / 2;
    uint8_t *planes[4] = {dst, dst + (size_t) ys * ht, dst + (size_t) ys * ht + (size_t) uvs * uvh, NULL};
    int strides[4] = {ys, uvs, uvs, 0};
    if (f->format == AV_PIX_FMT_YUV420P || f->format == AV_PIX_FMT_YUVJ420P) {
        for (int y = 0; y < ht; y++) memcpy(planes[0] + (size_t) y * ys, f->data[0] + (size_t) y * f->linesize[0], w);
        int cw = (w + 1) / 2;
        for (int y = 0; y < uvh; y++) {
            memcpy(planes[1] + (size_t) y * uvs, f->data[1] + (size_t) y * f->linesize[1], cw);
            memcpy(planes[2] + (size_t) y * uvs, f->data[2] + (size_t) y * f->linesize[2], cw);
        }
    } else {
        if (!v->sws || v->sws_w != w || v->sws_h != ht || v->sws_f != f->format) {
            sws_freeContext(v->sws);
            v->sws = sws_getContext(w, ht, f->format, w, ht, AV_PIX_FMT_YUV420P, SWS_BILINEAR, NULL, NULL, NULL);
            v->sws_w = w; v->sws_h = ht; v->sws_f = f->format;
            if (!v->sws) return -1;
        }
        sws_scale(v->sws, (const uint8_t *const *) f->data, f->linesize, 0, ht, planes, strides);
    }
    av_frame_unref(f); v->have = 0;
    return 0;
}

/** Draws an I420 frame (as laid out by vCopy) on [surface] as YV12. */
FN(jint, vRender)(JNIEnv *env, jclass cls, jlong h, jobject surface, jobject data, jint w, jint ht, jint ys, jint uvs) {
    VDec *v = (VDec *) (intptr_t) h;
    if (!surface) return 1;
    if (!v->surface || !(*env)->IsSameObject(env, v->surface, surface)) {
        vdec_window_free(env, v);
        v->win = ANativeWindow_fromSurface(env, surface);
        if (!v->win) return 1;
        v->surface = (*env)->NewGlobalRef(env, surface);
    }
    if (v->win_w != w || v->win_h != ht) {
        ANativeWindow_setBuffersGeometry(v->win, w, ht, 0x32315659 /* YV12 */);
        v->win_w = w; v->win_h = ht;
    }
    uint8_t *src = (*env)->GetDirectBufferAddress(env, data);
    if (!src) return -1;
    ANativeWindow_Buffer b;
    if (ANativeWindow_lock(v->win, &b, NULL) != 0 || !b.bits) return -1;
    uint8_t *d0 = (uint8_t *) b.bits;
    int rows = ht < b.height ? ht : b.height, cols = w < b.stride ? w : b.stride;
    for (int y = 0; y < rows; y++) memcpy(d0 + (size_t) y * b.stride, src + (size_t) y * ys, cols);
    int duvs = (b.stride / 2 + 15) & ~15, buvh = (b.height + 1) / 2;
    int uvh = (ht + 1) / 2; if (uvh > buvh) uvh = buvh;
    int cw = (w + 1) / 2; if (cw > duvs) cw = duvs;
    uint8_t *dv = d0 + (size_t) b.stride * b.height, *du = dv + (size_t) buvh * duvs;
    const uint8_t *su = src + (size_t) ys * ht, *sv = su + (size_t) uvs * ((ht + 1) / 2);
    for (int y = 0; y < uvh; y++) {
        memcpy(du + (size_t) y * duvs, su + (size_t) y * uvs, cw);
        memcpy(dv + (size_t) y * duvs, sv + (size_t) y * uvs, cw);
    }
    return ANativeWindow_unlockAndPost(v->win);
}

FN(jstring, vName)(JNIEnv *env, jclass cls, jlong h) { return (*env)->NewStringUTF(env, ((VDec *) (intptr_t) h)->c->codec->name); }
FN(void, vFlush)(JNIEnv *env, jclass cls, jlong h) {
    VDec *v = (VDec *) (intptr_t) h;
    if (v->have) { av_frame_unref(v->frm); v->have = 0; }
    while (v->qn > 0) av_packet_free(&v->q[--v->qn]);
    avcodec_flush_buffers(v->c);
}
FN(void, vClose)(JNIEnv *env, jclass cls, jlong h) {
    VDec *v = (VDec *) (intptr_t) h;
    if (!v) return;
    vdec_window_free(env, v);
    while (v->qn > 0) av_packet_free(&v->q[--v->qn]);
    if (v->sws) sws_freeContext(v->sws);
    if (v->c) avcodec_free_context(&v->c);
    if (v->pkt) av_packet_free(&v->pkt);
    if (v->frm) av_frame_free(&v->frm);
    free(v);
}

// ---------------------------------------------------------------- tags and length (library, queue lengths)

/**
 * Opens a file only to read its tags and length (no decoding): JSON {durationMs, codec, rate, channels, bits,
 * bitrate, container, video, width, height, cover, tags{…}}; null when it can't be opened. [jcover]: when given, the
 * embedded cover picture is written to that file (cover = 1).
 */
FN(jstring, probe)(JNIEnv *env, jclass cls, jstring jurl, jint fd, jstring jcover) {
    jlong h = Java_app_prj007_player_ff_FfNative_dOpen(env, cls, jurl, fd);
    if (!h) return NULL;
    Dmx *d = (Dmx *) (intptr_t) h;
    const size_t on = 16384;
    char *o = malloc(on);
    char t[512];
    if (!o) { dmx_free(d); return NULL; }
    int64_t dur = d->fmt->duration != AV_NOPTS_VALUE ? d->fmt->duration / 1000 : -1;
    int ai = av_find_best_stream(d->fmt, AVMEDIA_TYPE_AUDIO, -1, -1, NULL, 0);
    int vi = av_find_best_stream(d->fmt, AVMEDIA_TYPE_VIDEO, -1, -1, NULL, 0);
    AVCodecParameters *ap = ai >= 0 ? d->fmt->streams[ai]->codecpar : NULL;
    AVCodecParameters *vp = vi >= 0 ? d->fmt->streams[vi]->codecpar : NULL;
    const AVCodecDescriptor *cd = ap ? avcodec_descriptor_get(ap->codec_id) : NULL;
    snprintf(o, on, "{\"durationMs\":%lld,\"rate\":%d,\"channels\":%d,\"bits\":%d,\"bitrate\":%lld,\"video\":%d,\"width\":%d,\"height\":%d,\"codec\":",
             (long long) dur, ap ? ap->sample_rate : 0, ap ? ap->ch_layout.nb_channels : 0,
             ap ? (ap->bits_per_raw_sample ? ap->bits_per_raw_sample : ap->bits_per_coded_sample) : 0,
             (long long) (d->fmt->bit_rate > 0 ? d->fmt->bit_rate : (ap ? ap->bit_rate : 0)),
             vp && !(d->fmt->streams[vi]->disposition & AV_DISPOSITION_ATTACHED_PIC) ? 1 : 0, vp ? vp->width : 0, vp ? vp->height : 0);
    json_str(o, on, cd ? cd->name : "");
    strncat(o, ",\"container\":", on - strlen(o) - 1);
    json_str(o, on, d->fmt->iformat ? d->fmt->iformat->name : "");
    int wrote = 0;
    if (jcover) {
        const char *cp = (*env)->GetStringUTFChars(env, jcover, NULL);
        for (unsigned i = 0; i < d->fmt->nb_streams && !wrote; i++) {
            AVStream *st = d->fmt->streams[i];
            if ((st->disposition & AV_DISPOSITION_ATTACHED_PIC) && st->attached_pic.size > 0) {
                FILE *fp = fopen(cp, "wb");
                if (fp) { wrote = fwrite(st->attached_pic.data, 1, st->attached_pic.size, fp) == (size_t) st->attached_pic.size; fclose(fp); }
            }
        }
        (*env)->ReleaseStringUTFChars(env, jcover, cp);
    }
    snprintf(t, sizeof t, ",\"cover\":%d", wrote);
    strncat(o, t, on - strlen(o) - 1);
    strncat(o, ",\"tags\":{", on - strlen(o) - 1);
    int first = 1;
    for (int pass = 0; pass < 2; pass++) {
        AVDictionary *m = pass == 0 ? d->fmt->metadata : (ai >= 0 ? d->fmt->streams[ai]->metadata : NULL);
        const AVDictionaryEntry *e = NULL;
        while ((e = av_dict_iterate(m, e))) {
            char key[96]; size_t k = 0;
            for (; e->key[k] && k < sizeof key - 1; k++) key[k] = (char) (e->key[k] >= 'A' && e->key[k] <= 'Z' ? e->key[k] + 32 : e->key[k]);
            key[k] = 0;
            snprintf(t, sizeof t, "%s", first ? "" : ",");
            strncat(o, t, on - strlen(o) - 1);
            json_str(o, on, key);
            strncat(o, ":", on - strlen(o) - 1);
            json_str(o, on, e->value);
            first = 0;
        }
    }
    strncat(o, "}}", on - strlen(o) - 1);
    jstring r = (*env)->NewStringUTF(env, o);
    free(o);
    dmx_free(d);
    return r;
}

/** The embedded cover picture (front cover first) of a file, or null. */
FN(jbyteArray, cover)(JNIEnv *env, jclass cls, jstring jurl, jint fd) {
    jlong h = Java_app_prj007_player_ff_FfNative_dOpen(env, cls, jurl, fd);
    if (!h) return NULL;
    Dmx *d = (Dmx *) (intptr_t) h;
    jbyteArray r = NULL;
    for (unsigned i = 0; i < d->fmt->nb_streams && !r; i++) {
        AVStream *st = d->fmt->streams[i];
        if ((st->disposition & AV_DISPOSITION_ATTACHED_PIC) && st->attached_pic.size > 0) {
            r = (*env)->NewByteArray(env, st->attached_pic.size);
            if (r) (*env)->SetByteArrayRegion(env, r, 0, st->attached_pic.size, (const jbyte *) st->attached_pic.data);
        }
    }
    dmx_free(d);
    return r;
}
