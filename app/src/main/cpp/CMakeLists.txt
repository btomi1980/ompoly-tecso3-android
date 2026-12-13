cmake_minimum_required(VERSION 3.22.1)
project(ompolylame C)

# LAME 3.100 (LGPL) + sajat JNI-reteg
set(LAME_DIR ${CMAKE_CURRENT_SOURCE_DIR}/lame)
set(LAME_SRCS
    ${LAME_DIR}/bitstream.c ${LAME_DIR}/id3tag.c ${LAME_DIR}/presets.c
    ${LAME_DIR}/reservoir.c ${LAME_DIR}/util.c ${LAME_DIR}/encoder.c
    ${LAME_DIR}/lame.c ${LAME_DIR}/psymodel.c ${LAME_DIR}/set_get.c
    ${LAME_DIR}/vbrquantize.c ${LAME_DIR}/fft.c ${LAME_DIR}/quantize.c
    ${LAME_DIR}/tables.c ${LAME_DIR}/VbrTag.c ${LAME_DIR}/gain_analysis.c
    ${LAME_DIR}/newmdct.c ${LAME_DIR}/quantize_pvt.c ${LAME_DIR}/takehiro.c
    ${LAME_DIR}/version.c)

add_library(ompolylame SHARED ${LAME_SRCS} lame_jni.c)
target_include_directories(ompolylame PRIVATE ${LAME_DIR})
target_compile_definitions(ompolylame PRIVATE HAVE_CONFIG_H)
target_compile_options(ompolylame PRIVATE -O3 -w)
# Android 15+: 16 KB-os memorialapok
target_link_options(ompolylame PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(ompolylame m log)
