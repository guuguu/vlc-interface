// nfs007 — NFS inside engine007 (2026-12-10, "create nfs capabilities inside engine007"): libnfs (LGPL 2.1, built by
// the "Build libnfs for engine007" workflow into libnfs/) reads nfs:// files for FFmpeg (ff007.c / ffmedia.c custom
// I/O) and for Media3 (player/NfsDataSource through the JNI below), and lists an NFS server's exports and folders for
// the Library (sources/net/Nfs.kt). NFS v3 by default, v4 with ?version=4; ?uid= / ?gid= as the server expects.
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <errno.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <nfsc/libnfs.h>
#include <nfsc/libnfs-raw-mount.h>
#include <nfsc/libnfs-raw-nfs.h>
#include "nfs007.h"

#define AVSEEK_SIZE_ 0x10000
#define AVSEEK_FORCE_ 0x20000
#define AVERROR_EOF_ (-(int)(('E') | ('O' << 8) | ('F' << 16) | ((unsigned)(' ') << 24)))

struct NfsIo {
    struct nfs_context *nfs;
    struct nfsfh *fh;
    uint64_t pos, size;
};

/** The address with its %xx escapes turned back into characters (the app's addresses are encoded; libnfs wants them plain). */
static char *plain(const char *url) {
    size_t n = strlen(url);
    char *o = malloc(n + 1), *w = o;
    if (!o) return NULL;
    for (size_t i = 0; i < n; i++) {
        if (url[i] == '%' && i + 2 < n) {
            char hx[3] = {url[i + 1], url[i + 2], 0}; char *e;
            long v = strtol(hx, &e, 16);
            if (*e == 0) { *w++ = (char) v; i += 2; continue; }
        }
        *w++ = url[i];
    }
    *w = 0;
    return o;
}

static void set(char *err, size_t n, const char *what, const char *why) { if (err && n) snprintf(err, n, "%s: %s", what, why ? why : "failed"); }

NfsIo *nfsio_open(const char *url, char *err, size_t errn) {
    NfsIo *io = calloc(1, sizeof(NfsIo));
    if (!io) { set(err, errn, "NFS", "out of memory"); return NULL; }
    io->nfs = nfs_init_context();
    if (!io->nfs) { set(err, errn, "NFS", "no context"); free(io); return NULL; }
    nfs_set_timeout(io->nfs, 15000);
    char *pu = plain(url);
    struct nfs_url *u = pu ? nfs_parse_url_full(io->nfs, pu) : NULL;
    free(pu);
    if (!u) { set(err, errn, "NFS address", nfs_get_error(io->nfs)); goto fail; }
    if (nfs_mount(io->nfs, u->server, u->path) != 0) { set(err, errn, "NFS mount", nfs_get_error(io->nfs)); nfs_destroy_url(u); goto fail; }
    if (nfs_open(io->nfs, u->file, O_RDONLY, &io->fh) != 0) { set(err, errn, "NFS open", nfs_get_error(io->nfs)); nfs_destroy_url(u); goto fail; }
    nfs_destroy_url(u);
    struct nfs_stat_64 st;
    if (nfs_fstat64(io->nfs, io->fh, &st) == 0) io->size = st.nfs_size;
    return io;
fail:
    nfs_destroy_context(io->nfs);
    free(io);
    return NULL;
}

int nfsio_read(void *op, uint8_t *buf, int n) {
    NfsIo *io = (NfsIo *) op;
    if (io->size && io->pos >= io->size) return AVERROR_EOF_;
    int r = nfs_pread(io->nfs, io->fh, io->pos, (uint64_t) n, buf);
    if (r == 0) return AVERROR_EOF_;
    if (r < 0) return r;
    io->pos += (uint64_t) r;
    return r;
}

int64_t nfsio_seek(void *op, int64_t off, int whence) {
    NfsIo *io = (NfsIo *) op;
    if (whence & AVSEEK_SIZE_) return io->size ? (int64_t) io->size : -1;
    whence &= ~AVSEEK_FORCE_;
    int64_t p = whence == SEEK_SET ? off : whence == SEEK_CUR ? (int64_t) io->pos + off : whence == SEEK_END ? (int64_t) io->size + off : -1;
    if (p < 0) return -1;
    io->pos = (uint64_t) p;
    return p;
}

void nfsio_close(NfsIo *io) {
    if (!io) return;
    if (io->fh) nfs_close(io->nfs, io->fh);
    if (io->nfs) nfs_destroy_context(io->nfs);
    free(io);
}

// ---------------------------------------------------------------- JNI: app.prj007.sources.net.Nfs

static char last_err[256];
#define NFN(ret, name) JNIEXPORT ret JNICALL Java_app_prj007_sources_net_Nfs_##name

NFN(jstring, nError)(JNIEnv *env, jclass cls) { return (*env)->NewStringUTF(env, last_err); }

NFN(jlong, nOpen)(JNIEnv *env, jclass cls, jstring jurl) {
    const char *url = (*env)->GetStringUTFChars(env, jurl, NULL);
    last_err[0] = 0;
    NfsIo *io = nfsio_open(url, last_err, sizeof last_err);
    (*env)->ReleaseStringUTFChars(env, jurl, url);
    return (jlong) (intptr_t) io;
}

NFN(jlong, nSize)(JNIEnv *env, jclass cls, jlong h) { return h ? (jlong) ((NfsIo *) (intptr_t) h)->size : -1; }

/** Reads up to [len] bytes at [pos] into buf[off…]; returns the count, 0 at the end, < 0 on error. */
NFN(jint, nRead)(JNIEnv *env, jclass cls, jlong h, jlong pos, jbyteArray buf, jint off, jint len) {
    NfsIo *io = (NfsIo *) (intptr_t) h;
    if (!io || len <= 0) return 0;
    if (io->size && (uint64_t) pos >= io->size) return 0;
    jbyte *tmp = malloc((size_t) len);
    if (!tmp) return -ENOMEM;
    int r = nfs_pread(io->nfs, io->fh, (uint64_t) pos, (uint64_t) len, tmp);
    if (r > 0) (*env)->SetByteArrayRegion(env, buf, off, r, tmp);
    else if (r < 0) snprintf(last_err, sizeof last_err, "NFS read: %s", nfs_get_error(io->nfs));
    free(tmp);
    return r;
}

NFN(void, nClose)(JNIEnv *env, jclass cls, jlong h) { nfsio_close((NfsIo *) (intptr_t) h); }

static void json_add(char **o, size_t *cap, size_t *len, const char *s) {
    size_t n = strlen(s);
    if (*len + n + 1 > *cap) {
        size_t nc = (*cap + n + 1) * 2;
        char *no = realloc(*o, nc);
        if (!no) return;
        *o = no; *cap = nc;
    }
    memcpy(*o + *len, s, n + 1); *len += n;
}
static void json_str(char **o, size_t *cap, size_t *len, const char *s) {
    json_add(o, cap, len, "\"");
    char b[8];
    for (; s && *s; s++) {
        unsigned char c = (unsigned char) *s;
        if (c == '"' || c == '\\') { b[0] = '\\'; b[1] = (char) c; b[2] = 0; json_add(o, cap, len, b); }
        else if (c < 0x20) json_add(o, cap, len, " ");
        else { b[0] = (char) c; b[1] = 0; json_add(o, cap, len, b); }
    }
    json_add(o, cap, len, "\"");
}

/**
 * Lists nfs://server/ (the exports) or nfs://server/export/folder/ (its entries): JSON array of {name, dir, size};
 * null on failure (nError says why).
 */
NFN(jstring, nList)(JNIEnv *env, jclass cls, jstring jurl) {
    const char *url = (*env)->GetStringUTFChars(env, jurl, NULL);
    last_err[0] = 0;
    size_t cap = 4096, len = 0;
    char *o = malloc(cap); o[0] = 0;
    char tmp[64];
    int ok = 0, first = 1;
    struct nfs_context *nfs = nfs_init_context();
    if (!nfs) { snprintf(last_err, sizeof last_err, "NFS: no context"); goto out; }
    nfs_set_timeout(nfs, 15000);
    char *pu = plain(url);
    struct nfs_url *u = pu ? nfs_parse_url_incomplete(nfs, pu) : NULL;
    free(pu);
    if (!u || !u->server) { snprintf(last_err, sizeof last_err, "NFS address: %s", nfs_get_error(nfs)); if (u) nfs_destroy_url(u); goto out; }
    json_add(&o, &cap, &len, "[");
    if (!u->path || !*u->path || strcmp(u->path, "/") == 0) {
        // The server itself: its exports, as folders.
        struct exportnode *ex = mount_getexports_timeout(u->server, 15);
        if (!ex) { snprintf(last_err, sizeof last_err, "NFS: the server gave no exports (is it an NFS server, and allowed for this phone?)"); nfs_destroy_url(u); goto out; }
        for (struct exportnode *e = ex; e; e = e->ex_next) {
            if (!first) json_add(&o, &cap, &len, ",");
            json_add(&o, &cap, &len, "{\"name\":"); json_str(&o, &cap, &len, e->ex_dir);
            json_add(&o, &cap, &len, ",\"dir\":1,\"size\":-1}");
            first = 0;
        }
        mount_free_export_list(ex);
        ok = 1;
    } else {
        // A folder: mounted at its own path (servers allow mounting below an export), then read.
        char path[1024];
        snprintf(path, sizeof path, "%s%s%s", u->path, u->file ? "/" : "", u->file ? u->file : "");
        size_t pl = strlen(path);
        while (pl > 1 && path[pl - 1] == '/') path[--pl] = 0;
        if (nfs_mount(nfs, u->server, path) != 0) { snprintf(last_err, sizeof last_err, "NFS mount: %s", nfs_get_error(nfs)); nfs_destroy_url(u); goto out; }
        struct nfsdir *dir = NULL;
        if (nfs_opendir(nfs, "", &dir) != 0) { snprintf(last_err, sizeof last_err, "NFS folder: %s", nfs_get_error(nfs)); nfs_destroy_url(u); goto out; }
        struct nfsdirent *d;
        while ((d = nfs_readdir(nfs, dir)) != NULL) {
            if (!d->name || strcmp(d->name, ".") == 0 || strcmp(d->name, "..") == 0) continue;
            int isdir = d->type == NF3DIR || S_ISDIR(d->mode);
            if (!first) json_add(&o, &cap, &len, ",");
            json_add(&o, &cap, &len, "{\"name\":"); json_str(&o, &cap, &len, d->name);
            snprintf(tmp, sizeof tmp, ",\"dir\":%d,\"size\":%lld}", isdir, isdir ? -1LL : (long long) d->size);
            json_add(&o, &cap, &len, tmp);
            first = 0;
        }
        nfs_closedir(nfs, dir);
        ok = 1;
    }
    nfs_destroy_url(u);
    json_add(&o, &cap, &len, "]");
out:
    if (nfs) nfs_destroy_context(nfs);
    (*env)->ReleaseStringUTFChars(env, jurl, url);
    jstring r = ok ? (*env)->NewStringUTF(env, o) : NULL;
    free(o);
    return r;
}
