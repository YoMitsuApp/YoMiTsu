#!/usr/bin/env bash
set -euo pipefail

echo "[verify_ci] Running YoMiTsu Android CI checks..."
./gradlew --no-daemon --no-parallel --max-workers=1 \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx3584m -XX:MaxMetaspaceSize=768m" \
  testDebugUnitTest assembleDebug
echo "[verify_ci] YoMiTsu checks PASSED."
