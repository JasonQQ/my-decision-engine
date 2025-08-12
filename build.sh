#!/bin/bash

# 决策引擎构建脚本

echo "=========================================="
echo "决策引擎构建脚本"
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

# 清理项目
echo "清理项目..."
mvn clean

# 编译项目
echo "编译项目..."
mvn compile

if [ $? -ne 0 ]; then
    echo "错误: 项目编译失败"
    exit 1
fi

# 运行测试
echo "运行测试..."
mvn test

if [ $? -ne 0 ]; then
    echo "警告: 测试失败，但继续构建"
fi

# 打包项目
echo "打包项目..."
mvn package -DskipTests

if [ $? -ne 0 ]; then
    echo "错误: 项目打包失败"
    exit 1
fi

# 检查生成的JAR文件
echo "检查生成的JAR文件..."
find . -name "*.jar" -type f

echo "=========================================="
echo "构建完成！"
echo "=========================================="
echo "生成的JAR文件位置:"
echo "- API模块: decision-engine-api/target/decision-engine-api-1.0.0.jar"
echo "- SDK模块: decision-engine-sdk/target/decision-engine-sdk-1.0.0.jar"
echo "==========================================" 