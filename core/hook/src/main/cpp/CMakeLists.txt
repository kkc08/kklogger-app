cmake_minimum_required(VERSION 3.22)
project(nextvm-native-hook LANGUAGES C CXX)

# On Windows, a project path containing spaces can make the NDK invoke Clang
# through an 8.3 short path. With -no-canonical-prefixes Clang can then fail
# to locate its C++ runtime, leaving std::__ndk1 symbols unresolved at link.
# Remove the toolchain-supplied flag after project() initializes the C/C++
# flags, so Clang can canonicalize its path and find the static libc++.
if(ANDROID AND CMAKE_HOST_WIN32)
    foreach(flag_var CMAKE_C_FLAGS CMAKE_CXX_FLAGS)
        string(REPLACE "-no-canonical-prefixes" "" ${flag_var} "${${flag_var}}")
    endforeach()
endif()

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Visibility: only export JNI functions
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)

# Main hook library — outputs libnextvm-native.so to match System.loadLibrary("nextvm-native")
add_library(nextvm-native SHARED
    native-hook.cpp
)

# Link against Android log + dynamic linker
target_link_libraries(nextvm-native
    log     # __android_log_print
    dl      # dlsym, dlopen
)

# Compiler flags
target_compile_options(nextvm-native PRIVATE
    -Wall
    -Wextra
    -Werror=return-type
    -fno-exceptions
    -fno-rtti
    -O2
)

# 16KB page alignment for Android 15+ (CRITICAL)
target_link_options(nextvm-native PRIVATE
    -Wl,-z,max-page-size=16384
)
