cmake_minimum_required(VERSION 3.22.1)
project(prj007audio C)
add_library(prj007audio SHARED prj007audio.c)
target_compile_options(prj007audio PRIVATE -O2 -Wall)
target_link_libraries(prj007audio aaudio log dl m)

# LAME 3.100 (LGPL, separate shared library: libmp3lame.so) — MP3 encoding of saved radio songs, with a small JNI
# wrapper (lamejni.c). Licence text in lame/COPYING-LGPL.
file(GLOB LAME_SRC lame/*.c)
add_library(mp3lame SHARED ${LAME_SRC})
target_include_directories(mp3lame PRIVATE lame)
target_compile_definitions(mp3lame PRIVATE STDC_HEADERS HAVE_STDINT_H HAVE_STDLIB_H HAVE_STRING_H HAVE_LIMITS_H
    HAVE_ERRNO_H HAVE_FCNTL_H ieee754_float32_t=float)
target_compile_options(mp3lame PRIVATE -O3 -w -fno-strict-aliasing)
target_link_libraries(mp3lame m)

add_library(lamejni SHARED lamejni.c)
target_include_directories(lamejni PRIVATE lame)
target_link_libraries(lamejni mp3lame log)

# projectM 4 (LGPL 2.1, prebuilt shared library from the "Build libprojectM" workflow: projectm/lib, headers in
# projectm/include, licence in projectm/) and the app's small bridge to it (projectmjni.c).
add_library(projectM-4 SHARED IMPORTED)
set_target_properties(projectM-4 PROPERTIES IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/projectm/lib/${ANDROID_ABI}/libprojectM-4.so)
add_library(projectmjni SHARED projectmjni.c)
target_include_directories(projectmjni PRIVATE projectm/include)
target_link_libraries(projectmjni projectM-4 prj007audio GLESv3 log)


# FFmpeg (LGPL 2.1, prebuilt shared libraries from the "Build FFmpeg for engine007" workflow: ffmpeg/lib, headers in
# ffmpeg/include) and engine007's own decoding on it: ff007.c (songs as WAV, engine step 3.1) and ffmedia.c (demuxer,
# audio and video decoders for Media3, tags and covers — engine steps 2–4, libVLC removed).
if(EXISTS ${CMAKE_CURRENT_SOURCE_DIR}/ffmpeg/lib/${ANDROID_ABI}/libavcodec.so)
    foreach(lib avformat avcodec avutil swresample swscale)
        add_library(${lib} SHARED IMPORTED)
        set_target_properties(${lib} PROPERTIES IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/ffmpeg/lib/${ANDROID_ABI}/lib${lib}.so)
    endforeach()
    add_library(ff007 SHARED ff007.c ffmedia.c)
    target_include_directories(ff007 PRIVATE ffmpeg/include)
    target_compile_options(ff007 PRIVATE -O2 -Wall)
    target_link_libraries(ff007 avformat avcodec swresample swscale avutil android log)
    # NFS (2026-12-10): libnfs (LGPL 2.1, static, from the "Build libnfs for engine007" workflow) for nfs:// files.
    if(EXISTS ${CMAKE_CURRENT_SOURCE_DIR}/libnfs/lib/${ANDROID_ABI}/libnfs.a)
        add_library(nfs STATIC IMPORTED)
        set_target_properties(nfs PROPERTIES IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/libnfs/lib/${ANDROID_ABI}/libnfs.a)
        target_sources(ff007 PRIVATE nfs007.c)
        target_include_directories(ff007 PRIVATE libnfs/include)
        target_compile_definitions(ff007 PRIVATE HAVE_NFS)
        target_link_libraries(ff007 nfs)
    endif()
endif()
