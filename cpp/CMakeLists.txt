cmake_minimum_required(VERSION 3.22.1)
project("dav1dJNI")

# Import libdav1d.so yang sudah kamu simpan di jniLibs/arm64-v8a/
add_library(dav1d SHARED IMPORTED)
set_target_properties(dav1d PROPERTIES
    IMPORTED_LOCATION "${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libdav1d.so"
)

add_library(dav1dJNI SHARED dav1d_jni.cc)

# Arahkan ke folder header dav1d (kita taruh di cpp/include/)
target_include_directories(dav1dJNI PRIVATE "${CMAKE_SOURCE_DIR}/include")

target_link_libraries(dav1dJNI
    dav1d
    log
    android
)
