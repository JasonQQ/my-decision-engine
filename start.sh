#!/usr/bin/env bash
# 本地启动脚本：启动依赖（Redis/Kafka）-> 构建 -> 启动 API。
# 生产环境请使用容器/编排平台运行镜像，并显式配置 REDIS_HOST、KAFKA_BOOTSTRAP_SERVERS 等环境变量。
set -euo pipefail
cd "$(dirname "$0")"

if command -v docker >/dev/null 2>&1; then
  echo "==> starting Redis and Kafka via docker compose"
  docker compose up -d redis zookeeper kafka
else
  echo "Docker is not available. Start Redis on localhost:6379 and Kafka on localhost:9092 manually."
fi

./build.sh

echo "==> starting decision-engine-api"
exec java -jar decision-engine-api/target/decision-engine-api-1.0.0.jar
