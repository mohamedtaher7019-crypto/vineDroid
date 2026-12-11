cmake_minimum_required(VERSION 3.22.1)
project(vinedroid_qemu C)

add_library(vinedroid_qemu SHARED
    vinedroid_qemu_jni.c
)

find_library(log-lib log)

target_link_libraries(vinedroid_qemu
    ${log-lib}
)
