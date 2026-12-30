cmake_minimum_required(VERSION 3.22.1)
project(kubelaunch LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Alineación obligatoria para dispositivos Android 15+ con páginas de memoria de 16 KB
add_link_options("-Wl,-z,max-page-size=16384")

add_library(kubelaunch SHARED
    launcher_jni.c
    glfw_bridge.c
    awt_bridge.c
)

target_include_directories(kubelaunch PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

target_compile_definitions(kubelaunch PRIVATE
    KUBELAUNCH_PAGE_SIZE_16K=1
    ANDROID_NDK_BUILD=1
)

find_library(log-lib log)
find_library(android-lib android)
find_library(egl-lib EGL)
find_library(glesv2-lib GLESv2)

target_link_libraries(kubelaunch
    ${log-lib}
    ${android-lib}
    ${egl-lib}
    ${glesv2-lib}
    dl
    pthread
)
