# Make the pinned, header-only source checkout available to llama.cpp's find_package.
if(NOT TARGET SPIRV-Headers::SPIRV-Headers)
    add_subdirectory("${THIRD_PARTY_DIR}/SPIRV-Headers" "${CMAKE_BINARY_DIR}/spirv-headers" EXCLUDE_FROM_ALL)
endif()
