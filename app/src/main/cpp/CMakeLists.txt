cmake_minimum_required(VERSION 3.22.1)
project(hymt2_android LANGUAGES C CXX)

get_filename_component(THIRD_PARTY_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party" ABSOLUTE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)

# Keep the inference kernels optimized even for local debug packages.
add_compile_options(-O3)
add_subdirectory("${THIRD_PARTY_DIR}/llama.cpp" llama.cpp EXCLUDE_FROM_ALL)

# Only the CPU kernels need a second build. The JNI bridge and llama core
# use the baseline ABI. Load exactly one engine after checking HWCAP.
add_library(hymt2_features SHARED cpu_features.cpp)
get_target_property(cpu_dir ggml-cpu SOURCE_DIR)
get_target_property(cpu_sources ggml-cpu SOURCES)
list(TRANSFORM cpu_sources PREPEND "${cpu_dir}/" REGEX "^[^/][^:]")
add_library(cpu_dot OBJECT ${cpu_sources})
target_compile_features(cpu_dot PRIVATE c_std_11 cxx_std_17)
target_include_directories(cpu_dot PRIVATE "$<TARGET_PROPERTY:ggml-cpu,INCLUDE_DIRECTORIES>")
target_compile_definitions(cpu_dot PRIVATE "$<TARGET_PROPERTY:ggml-cpu,COMPILE_DEFINITIONS>")
target_compile_options(cpu_dot PRIVATE -march=armv8-a+dotprod)
set_target_properties(cpu_dot PROPERTIES POSITION_INDEPENDENT_CODE ON)

foreach(engine hymt2_android hymt2_dot)
    add_library(${engine} SHARED translator_jni.cpp)
    target_compile_features(${engine} PRIVATE cxx_std_17)
    target_link_libraries(${engine} PRIVATE llama android log)
endforeach()
# Object definitions precede the static archives, so the generic kernels
# are only extracted for the baseline engine.
target_sources(hymt2_dot PRIVATE $<TARGET_OBJECTS:cpu_dot>)
