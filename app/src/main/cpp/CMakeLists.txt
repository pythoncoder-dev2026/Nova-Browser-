cmake_minimum_required(VERSION 3.22.1)
project(nova_security LANGUAGES CXX)

set(EXPECTED_CERT_SHA256_HEX "" CACHE STRING "Expected signing certificate SHA-256 hex")
set(NOVA_PACKAGE_NAME "com.python.Nova" CACHE STRING "Expected Android package name")

add_library(nova_security SHARED nova_security.cpp)

target_compile_features(nova_security PRIVATE cxx_std_17)
target_compile_options(nova_security PRIVATE
    -O2
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -Wall
    -Wextra
    -Werror
    -fno-exceptions
    -fno-rtti
)

target_link_options(nova_security PRIVATE
    -Wl,--gc-sections
    -Wl,-z,relro
    -Wl,-z,now
    -Wl,-z,max-page-size=16384
)

target_compile_definitions(nova_security PRIVATE
    EXPECTED_CERT_SHA256_HEX="${EXPECTED_CERT_SHA256_HEX}"
    NOVA_PACKAGE_NAME="${NOVA_PACKAGE_NAME}"
)

find_library(android-lib android)
target_link_libraries(nova_security PRIVATE ${android-lib})
