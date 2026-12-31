cmake_minimum_required(VERSION 3.31)
project(vec0 C)

# sqlite-vec, the add-on to SQLite that compares vectors. It must not touch files, and needs nothing but SQLite itself.
add_library(vec0 SHARED ${VEC_DIR}/sqlite-vec.c)
target_include_directories(vec0 PRIVATE ${VEC_DIR})
target_compile_definitions(vec0 PRIVATE SQLITE_VEC_OMIT_FS)
target_link_libraries(vec0 PRIVATE m)
target_link_options(vec0 PRIVATE -s -Wl,-z,max-page-size=16384)
