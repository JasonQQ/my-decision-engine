#!/bin/bash

# 决策引擎启动脚本

echo "=========================================="
echo "决策引擎系统启动脚本"
echo "=========================================="

# 检查Java版本
echo "检查Java版本..."
java -version
if [ $? -ne 0 ]; then
    echo "错误: 未找到Java，请安装Java 11或更高版本"
    exit 1
fi

# 检查Maven版本
echo "检查Maven版本..."
mvn -version
if [ $? -ne 0 ]; then
    echo "错误: 未找到Maven，请安装Maven 3.6或更高版本"
    exit 1
fi

# 检查Docker是否可用
echo "检查Docker..."
docker --version
if [ $? -eq 0 ]; then
    echo "Docker可用，使用Docker Compose启动依赖服务..."
    
    # 启动依赖服务
    echo "启动Redis和Kafka..."
    docker-compose up -d redis kafka zookeeper
    
    # 等待服务启动
    echo "等待服务启动..."
    sleep 30
    
    # 检查服务状态
    echo "检查服务状态..."
    docker-compose ps
else
    echo "Docker不可用，请手动启动Redis和Kafka服务"
    echo "Redis: redis-server"
    echo "Kafka: kafka-server-start config/server.properties"
fi

# 编译项目
echo "编译项目..."
mvn clean compile

if [ $? -ne 0 ]; then
    echo "错误: 项目编译失败"
    exit 1
fi

# 启动决策引擎API
echo "启动决策引擎API..."
cd decision-engine-api
mvn spring-boot:run &

# 等待API启动
echo "等待API启动..."
sleep 30

# 检查API状态
echo "检查API状态..."
curl -f http://localhost:8080/api/v1/decision/health
if [ $? -eq 0 ]; then
    echo "=========================================="
    echo "决策引擎系统启动成功！"
    echo "API地址: http://localhost:8080"
    echo "Swagger文档: http://localhost:8080/swagger-ui/"
    echo "健康检查: http://localhost:8080/actuator/health"
    echo "=========================================="
else
    echo "错误: API启动失败"
    exit 1
fi

# 保持脚本运行
echo "按 Ctrl+C 停止服务"
wait 