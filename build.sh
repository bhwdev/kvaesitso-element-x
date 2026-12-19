#!/bin/sh
# Run Gradle on Guix System: the JDK from Guix, zlib and libgcc for aapt2.
cd "$(dirname "$0")" || exit 1
libs=$(sed -n 's/^export LD_LIBRARY_PATH=\([^$]*\).*/\1/p' "$(command -v uv)")
exec guix shell openjdk@17:jdk -- sh -c '
  export LD_LIBRARY_PATH=$0 JAVA_HOME=$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")
  exec sh ./gradlew "$@"' "$libs" "$@"
