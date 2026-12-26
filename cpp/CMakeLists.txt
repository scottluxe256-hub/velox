cmake_minimum_required(VERSION 3.22)
project(aeroshi LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

if(ANDROID)
    find_library(log-lib log)
endif()

function(aeroshi_add_lib target src)
    add_library(${target} SHARED ${src})
    target_include_directories(${target} PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}
    )

    if(NOT MSVC)
        target_compile_options(${target} PRIVATE
            -Wall
            -Wextra
            -fvisibility=hidden
            -ffunction-sections
            -fdata-sections
            $<$<CONFIG:Release>:-Os>
        )
    endif()

    if(ANDROID)
        if(log-lib)
            target_link_libraries(${target} PRIVATE ${log-lib})
        endif()

        target_link_options(${target} PRIVATE
            -Wl,--gc-sections
            -Wl,-z,max-page-size=16384
            $<$<CONFIG:Release>:-Wl,-s>
        )
    endif()
endfunction()

aeroshi_add_lib(aeroshivideo video/VideoBridge.cpp)
aeroshi_add_lib(aeroshiphoto photo/PhotoBridge.cpp)
aeroshi_add_lib(aeroshiaudio audio/AudioBridge.cpp)
