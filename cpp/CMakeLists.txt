cmake_minimum_required(VERSION 3.22.1)
project(aeroshi_swdec LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if(NOT DEFINED FFMPEG_DEC_DIR)
    message(FATAL_ERROR "FFMPEG_DEC_DIR belum diset!")
endif()

add_library(aeroshiswdec SHARED
    video/SoftwareDecoderBridge.cpp
)

target_include_directories(aeroshiswdec PRIVATE
    "${FFMPEG_DEC_DIR}/include"
)

target_link_directories(aeroshiswdec PRIVATE
    "${FFMPEG_DEC_DIR}/lib"
)

target_compile_options(aeroshiswdec PRIVATE -O3 -ffast-math -Wall)
target_link_options(aeroshiswdec PRIVATE -Wl,-z,max-page-size=16384 -Wl,-s)

target_link_libraries(aeroshiswdec
    avformat
    avcodec
    swscale
    avutil
    EGL
    GLESv2
    android
    log
)
