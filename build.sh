#!/usr/bin/env bash
# 决策引擎构建脚本：编译 + 全量测试 + 打包。任何测试失败都会导致构建失败。
set -euo pipefail
cd "$(dirname "$0")"

MVN="./mvnw"
if [ ! -x "$MVN" ]; then
  MVN="mvn"
fi

java -version
"$MVN" -version

echo "==> clean verify (compile + tests + package)"
"$MVN" -B clean verify

echo "==> artifacts"
ls -lh decision-engine-api/target/decision-engine-api-*.jar
ls -lh decision-engine-sdk/target/decision-engine-sdk-*.jar
