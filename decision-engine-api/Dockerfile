# 使用OpenJDK 11作为基础镜像
FROM openjdk:11-jre-slim

# 设置工作目录
WORKDIR /app

# 复制Maven配置文件
COPY pom.xml .
COPY decision-engine-core/pom.xml decision-engine-core/
COPY decision-engine-api/pom.xml decision-engine-api/

# 复制源代码
COPY decision-engine-core/src decision-engine-core/src
COPY decision-engine-api/src decision-engine-api/src

# 安装Maven
RUN apt-get update && apt-get install -y maven

# 编译项目
RUN mvn clean package -DskipTests

# 复制生成的JAR文件
COPY decision-engine-api/target/decision-engine-api-*.jar app.jar

# 暴露端口
EXPOSE 8080

# 设置JVM参数
ENV JAVA_OPTS="-Xmx512m -Xms256m"

# 启动应用
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"] 