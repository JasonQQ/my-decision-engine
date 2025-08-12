# 决策引擎 (Decision Engine)

基于 Drools + Redis + Kafka + Conductor 架构的决策引擎系统，提供策略管理、规则执行、流程编排等功能。

## 功能特性

### 1. 策略工程管理
- **变量超市**: 定义所有可用的变量，支持多种数据类型
- **常量集**: 管理策略中使用的常量
- **变量集**: 组织输入、输出和中间变量
- **策略流程**: 定义策略执行流程

### 2. 策略包管理
- **策略工程发布**: 将策略工程发布为可执行的策略包
- **环境部署**: 支持开发、测试、生产环境部署
- **版本管理**: 支持策略包版本控制

### 3. 决策引擎核心
- **Drools规则引擎**: 执行复杂的业务规则
- **Redis缓存**: 存储决策结果和缓存策略包
- **Kafka消息**: 异步消息处理
- **Conductor流程编排**: 工作流管理

### 4. API接口
- **RESTful API**: 提供标准的HTTP接口
- **同步/异步执行**: 支持同步和异步决策执行
- **结果查询**: 支持决策结果查询

### 5. SDK集成
- **Java SDK**: 提供JAR包供应用程序集成
- **简单易用**: 提供简洁的API接口
- **配置灵活**: 支持多种配置选项

## 系统架构

```
┌─────────────────┐    ┌─────────────────┐    ┌─────────────────┐
│   应用程序      │    │   决策引擎API    │    │   决策引擎核心   │
│   (集成SDK)     │◄──►│   (RESTful)     │◄──►│   (Drools)      │
└─────────────────┘    └─────────────────┘    └─────────────────┘
                                │                       │
                                ▼                       ▼
                       ┌─────────────────┐    ┌─────────────────┐
                       │   Conductor     │    │     Redis       │
                       │   (流程编排)     │    │   (结果存储)     │
                       └─────────────────┘    └─────────────────┘
                                │                       │
                                ▼                       ▼
                       ┌─────────────────┐    ┌─────────────────┐
                       │     Kafka       │    │   数据库        │
                       │   (消息队列)     │    │   (持久化)      │
                       └─────────────────┘    └─────────────────┘
```

## 快速开始

### 环境要求

- Java 11+
- Maven 3.6+
- Redis 6.0+
- Kafka 2.8+
- Conductor (可选)

### 安装步骤

1. **克隆项目**
```bash
git clone https://github.com/your-repo/my-decision-engine.git
cd my-decision-engine
```

2. **编译项目**
```bash
mvn clean compile
```

3. **启动Redis和Kafka**
```bash
# 启动Redis
redis-server

# 启动Kafka
kafka-server-start config/server.properties
```

4. **启动决策引擎API**
```bash
cd decision-engine-api
mvn spring-boot:run
```

5. **访问API文档**
```
http://localhost:8080/swagger-ui/
```

### 使用示例

#### 1. 通过API执行决策

```bash
curl -X POST "http://localhost:8080/api/v1/decision/execute/1" \
  -H "Content-Type: application/json" \
  -d '{
    "requestId": "req-001",
    "inputParams": {
      "customerId": "12345",
      "amount": 1000,
      "riskLevel": "MEDIUM"
    }
  }'
```

#### 2. 使用SDK集成

```java
// 配置SDK
SdkConfig config = SdkConfig.builder()
    .apiUrl("http://localhost:8080")
    .connectTimeout(5000)
    .readTimeout(30000)
    .build();

// 创建SDK实例
DecisionEngineSdk sdk = new DecisionEngineSdk(config);

// 执行决策
Map<String, Object> inputParams = new HashMap<>();
inputParams.put("customerId", "12345");
inputParams.put("amount", 1000);
inputParams.put("riskLevel", "MEDIUM");

Map<String, Object> result = sdk.executeDecision(1L, inputParams);
System.out.println("决策结果: " + result);

// 关闭SDK
sdk.close();
```

## 项目结构

```
my-decision-engine/
├── decision-engine-core/          # 核心模块
│   ├── entity/                   # 实体类
│   ├── service/                  # 服务类
│   └── repository/               # 数据访问层
├── decision-engine-api/          # API模块
│   ├── controller/               # 控制器
│   ├── dto/                     # 数据传输对象
│   └── config/                  # 配置类
├── decision-engine-sdk/          # SDK模块
│   ├── client/                  # 客户端
│   └── config/                  # SDK配置
├── decision-engine-conductor/    # Conductor模块
│   └── service/                 # 工作流服务
└── docs/                        # 文档
```

## 配置说明

### 数据库配置
```yaml
spring:
  datasource:
    url: jdbc:h2:mem:decision_engine
    driver-class-name: org.h2.Driver
    username: sa
    password: 
```

### Redis配置
```yaml
spring:
  redis:
    host: localhost
    port: 6379
    database: 0
```

### Kafka配置
```yaml
spring:
  kafka:
    bootstrap-servers: localhost:9092
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.apache.kafka.common.serialization.StringSerializer
```

## API文档

### 决策执行API

#### 同步执行决策
```
POST /api/v1/decision/execute/{projectId}
```

#### 异步执行决策
```
POST /api/v1/decision/execute-async/{projectId}
```

#### 获取决策结果
```
GET /api/v1/decision/result/{requestId}
```

#### 健康检查
```
GET /api/v1/decision/health
```

## 开发指南

### 添加新的策略类型

1. 在 `decision-engine-core/entity` 中添加新的实体类
2. 在 `decision-engine-core/service` 中添加对应的服务类
3. 在 `decision-engine-api/controller` 中添加API接口
4. 更新SDK以支持新的功能

### 自定义规则引擎

1. 继承 `DroolsRuleService` 类
2. 重写 `executeRule` 方法
3. 在配置中指定自定义的规则引擎实现

### 扩展工作流

1. 在 `ConductorWorkflowService` 中添加新的任务类型
2. 实现对应的任务处理方法
3. 更新工作流定义

## 部署指南

### Docker部署

```bash
# 构建镜像
docker build -t decision-engine:1.0.0 .

# 运行容器
docker run -d \
  --name decision-engine \
  -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  decision-engine:1.0.0
```

### Kubernetes部署

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: decision-engine
spec:
  replicas: 3
  selector:
    matchLabels:
      app: decision-engine
  template:
    metadata:
      labels:
        app: decision-engine
    spec:
      containers:
      - name: decision-engine
        image: decision-engine:1.0.0
        ports:
        - containerPort: 8080
```

## 监控和运维

### 健康检查
```
GET /actuator/health
```

### 指标监控
```
GET /actuator/metrics
```

### 日志配置
```yaml
logging:
  level:
    com.decision.engine: INFO
    org.springframework.kafka: WARN
    org.springframework.data.redis: WARN
```

## 贡献指南

1. Fork 项目
2. 创建功能分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'Add some AmazingFeature'`)
4. 推送到分支 (`git push origin feature/AmazingFeature`)
5. 打开 Pull Request

## 许可证

本项目采用 MIT 许可证 - 查看 [LICENSE](LICENSE) 文件了解详情。

## 联系方式

- 项目主页: https://github.com/your-repo/my-decision-engine
- 问题反馈: https://github.com/your-repo/my-decision-engine/issues
- 邮箱: your-email@example.com 