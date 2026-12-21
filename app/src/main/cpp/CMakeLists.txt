cmake_minimum_required(VERSION 3.22.1)
project(swadhyay_dwg_bridge C)

set(LIBREDWG_DIR "${CMAKE_CURRENT_SOURCE_DIR}/libredwg")

if(EXISTS "${LIBREDWG_DIR}/CMakeLists.txt")
    message(STATUS "Swadhyay: Building GNU LibreDWG statically from ${LIBREDWG_DIR}")

    # Build LibreDWG as a static library with DXF writing ENABLED (needed for dwg_write_dxf).
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "Build static LibreDWG" FORCE)
    set(LIBREDWG_LIBONLY ON CACHE BOOL "Build only the LibreDWG library" FORCE)
    set(LIBREDWG_DISABLE_WRITE OFF CACHE BOOL "Keep DXF write support enabled" FORCE)
    set(LIBREDWG_DISABLE_JSON ON CACHE BOOL "Disable JSON output to reduce size" FORCE)

    # Relax non-fatal compiler warnings in upstream LibreDWG C sources under NDK Clang.
    set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -O2 -fPIC -w")

    add_subdirectory("${LIBREDWG_DIR}" "${CMAKE_CURRENT_BINARY_DIR}/libredwg")

    add_library(dwg_bridge SHARED dwg_bridge.c)
    target_compile_definitions(dwg_bridge PRIVATE HAVE_LIBREDWG=1)
    target_include_directories(dwg_bridge PRIVATE
        "${CMAKE_CURRENT_BINARY_DIR}/libredwg/src"
        "${LIBREDWG_DIR}/include"
        "${LIBREDWG_DIR}/src"
    )

    if(TARGET redwg)
        target_link_libraries(dwg_bridge PRIVATE redwg m log)
    elseif(TARGET libredwg)
        target_link_libraries(dwg_bridge PRIVATE libredwg m log)
    else()
        message(FATAL_ERROR "LibreDWG subdirectory did not define target 'redwg' or 'libredwg'")
    endif()
else()
    message(WARNING "Swadhyay: ${LIBREDWG_DIR} not found; building stub libdwg_bridge.so (Kotlin fallback active). Run GitHub Actions or fetch LibreDWG 0.13.3 to enable full vector .dwg.")
    add_library(dwg_bridge SHARED dwg_bridge.c)
    target_link_libraries(dwg_bridge PRIVATE log)
endif()
