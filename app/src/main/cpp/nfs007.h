// nfs007 — NFS for engine007 (2026-12-10): reading nfs:// files with libnfs (LGPL 2.1), for FFmpeg (a custom I/O),
// Media3 (NfsDataSource through JNI) and browsing (exports and folders).
#pragma once
#include <stdint.h>
#include <stddef.h>

typedef struct NfsIo NfsIo;
/** Opens nfs://server/export/path/file (URL options such as ?uid=&gid= / ?version=4 as libnfs takes them); NULL on failure (why in err). */
NfsIo *nfsio_open(const char *url, char *err, size_t errn);
/** FFmpeg custom I/O: read / seek (AVSEEK_SIZE gives the size). */
int nfsio_read(void *op, uint8_t *buf, int n);
int64_t nfsio_seek(void *op, int64_t off, int whence);
void nfsio_close(NfsIo *io);
