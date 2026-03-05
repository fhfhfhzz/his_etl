# Aircraft Marketing Center - AI驱动的飞机营销决策支持平台

## 项目概述

**Aircraft Marketing Center** 是一个基于AI多Agent协同的智能决策支持平台，旨在提升飞机营销的效率和成功率。该平台通过整合数据资产化（DASS）和模型资产化（MASS）两大核心能力，实现了从数据采集到智能决策的全链路自动化。

## 核心架构

### 双平台架构：DASS + MASS

```
┌─────────────────────────────────────────────────────────────┐
│                    MASS Platform                             │
│              (Model Asset Service System)                    │
│  ┌──────────────────────────────────────────────────────┐   │
│  │         Chief Marketing Agent (主Agent)              │   │
│  │              任务理解 & 编排调度                      │   │
│  └──────────────────┬───────────────────────────────────┘   │
│                     │                                        │
│     ┌───────────────┼───────────────┐                       │
│     ▼               ▼               ▼                       │
│  ┌─────┐        ┌─────┐        ┌─────┐                     │
│  │Agent1│        │Agent2│        │Agent3│                    │
│  │客户  │        │估值  │        │市场  │                    │
│  │选型  │        │分析  │        │情报  │                    │
│  └─────┘        └─────┘        └─────┘                     │
│  XGBoost        ARIMA          RAG+LLM                      │
└─────────────────────────────────────────────────────────────┘
                            ▲
                            │ 数据服务
                            │
┌─────────────────────────────────────────────────────────────┐
│                    DASS Platform                             │
│              (Data Asset Service System)                     │
│  ┌──────────┐    ┌──────────┐    ┌──────────┐              │
│  │Flink CDC │───▶│Transform │───▶│  Load    │              │
│  │  Extract │    │ Cleanse  │    │PostgreSQL│              │
│  │          │    │Vectorize │    │Neo4j     │              │
│  └──────────┘    └──────────┘    └──────────┘              │
└─────────────────────────────────────────────────────────────┘
```

## 技术栈

### 后端框架
- **Spring Boot 3.2.0** - 企业级应用框架
- **LangChain4j 0.27.1** - AI Agent开发框架
- **Apache Flink 1.18.0** - 实时流处理

### 数据存储
- **PostgreSQL + pgvector** - 结构化数据 + 向量存储
- **Neo4j** - 知识图谱
- **Elasticsearch** - 全文检索
- **Redis** - 缓存

### 消息队列
- **Apache Kafka** - 事件流处理

### AI/ML
- **OpenAI GPT-4** - 大语言模型
- **XGBoost** - 客户评分模型
- **ARIMA** - 时间序列预测

### 部署运维
- **Docker & Docker Compose** - 容器化
- **Kubernetes** - 容器编排
- **Prometheus + Grafana** - 监控告警

## 项目结构

```
aircraft-marketing-center/
├── src/main/java/com/aircraft/marketing/
│   ├── dass/                          # DASS平台：数据资产化
│   │   ├── sync/                      # 数据同步
│   │   │   └── FlinkCDCService.java   # Flink CDC实时同步
│   │   ├── etl/                       # 数据转换
│   │   │   ├── DataTransformProcessor.java  # ETL处理器
│   │   │   └── VectorEmbeddingService.java  # 向量化服务
│   │   └── vector/                    # 向量存储
│   │
│   ├── mass/                          # MASS平台：模型资产化
│   │   ├── orchestrator/              # Agent编排
│   │   │   └── ChiefMarketingAgent.java     # 主Agent
│   │   ├── agent/                     # 专家Agent
│   │   │   ├── CustomerSelectionAgent.java  # 客户选型Agent
│   │   │   ├── AircraftValuationAgent.java  # 飞机估值Agent
│   │   │   └── MarketIntelligenceAgent.java # 市场情报Agent
│   │   └── model/                     # 数据模型
│   │       └── MarketingModels.java
│   │
│   ├── controller/                    # REST API
│   │   └── MarketingController.java
│   │
│   └── AircraftMarketingApplication.java  # 主应用
│
├── src/main/resources/
│   └── application.yml                # 应用配置
│
├── deploy/                            # 部署配置
│   ├── Dockerfile                     # Docker镜像
│   ├── docker-compose.yml             # 本地开发环境
│   └── k8s-deployment.yml             # Kubernetes部署
│
├── docs/                              # 项目文档
│   ├── PROJECT_AIRCRAFT_MARKETING_CENTER.md  # 项目深度解析
│   └── PROJECT_INTRO_3MIN_SCRIPT.md          # 3分钟介绍脚本
│
├── pom.xml                            # Maven配置
└── README.md                          # 本文档
```

## 快速开始

### 前置要求

- Java 17+
- Maven 3.9+
- Docker & Docker Compose
- OpenAI API Key

### 本地开发

1. **克隆项目**
```bash
git clone https://github.com/your-org/aircraft-marketing-center.git
cd aircraft-marketing-center
```

2. **配置环境变量**
```bash
export OPENAI_API_KEY="your-openai-api-key"
```

3. **启动依赖服务**
```bash
cd deploy
docker-compose up -d postgres redis neo4j kafka elasticsearch
```

4. **编译运行**
```bash
mvn clean package
java -jar target/aircraft-marketing-center-1.0.0.jar
```

5. **验证服务**
```bash
curl http://localhost:8080/api/marketing/health
```

### Docker部署

```bash
cd deploy
docker-compose up -d
```

### Kubernetes部署

```bash
kubectl apply -f deploy/k8s-deployment.yml
```

## API使用示例

### 执行营销决策分析

```bash
curl -X POST http://localhost:8080/api/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC001",
    "aircraftModel": "Boeing 737-800",
    "manufactureYear": 2015,
    "flightHours": 25000,
    "targetRegion": "Asia-Pacific",
    "businessGoal": "Find best buyer for this aircraft"
  }'
```

### 响应示例

```json
{
  "aircraftId": "AC001",
  "recommendedCustomer": {
    "customerId": "CUST001",
    "companyName": "东方航空",
    "potentialScore": 87.5,
    "reasoning": "财务实力雄厚；大型航空公司，机队规模大；已有同类机型，维护成本低"
  },
  "valuationRange": {
    "minValue": 40.5,
    "maxValue": 49.5
  },
  "marketTrend": "Growing - 市场增长中",
  "strategyRecommendation": "基于综合分析，建议优先接触东方航空...",
  "confidenceScore": 0.85,
  "generatedAt": "2026-01-21T10:30:00"
}
```

## 核心功能

### 1. DASS平台：数据资产化

- **实时数据同步**：使用Flink CDC捕获CRM/ERP数据变更
- **智能数据清洗**：自动化的数据标准化和脱敏处理
- **语义向量化**：将非结构化文本转换为可检索的向量
- **多模态存储**：结构化、图谱、向量三位一体的存储架构

### 2. MASS平台：多Agent协同

- **主Agent编排**：理解业务需求，拆解任务，协调专家Agent
- **客户选型Agent**：使用XGBoost模型筛选高潜力客户
- **飞机估值Agent**：基于ARIMA和历史数据的量化估值
- **市场情报Agent**：通过RAG技术提供市场洞察

### 3. 业务价值

- **决策效率提升**：从数周缩短到几小时
- **机会识别准确率提升30%**
- **报价精准度显著提高**
- **知识沉淀与复用**

## 监控与运维

### Prometheus指标

访问 http://localhost:9090 查看系统指标

### Grafana仪表板

访问 http://localhost:3000 (默认密码: admin123)

### 日志查看

```bash
# Docker环境
docker logs -f aircraft-marketing-app

# Kubernetes环境
kubectl logs -f deployment/aircraft-marketing-app -n aircraft-marketing
```

## 面试要点

### 架构亮点

1. **多Agent协同**：借鉴医疗MDT模式，构建AI专家委员会
2. **LLM+专用模型融合**：通用推理能力与精准计算能力结合
3. **双平台架构**：数据资产化与模型资产化分离，职责清晰
4. **企业级可靠性**：容器化、K8s编排、监控告警全覆盖

### 技术深度

- **CDC实时同步**：解决数据孤岛问题
- **向量化检索**：pgvector实现语义搜索
- **ReAct模式**：主Agent的推理与行动循环
- **时间序列预测**：ARIMA模型预测维护成本

### 业务价值

- 量化指标：决策周期缩短、准确率提升、利润率提高
- 知识沉淀：专家经验模型化、可复用
- 战略意义：从人工决策到AI辅助决策的转型

## 贡献者

- **核心架构师**：[Your Name]
- **技术栈**：Spring Boot, LangChain4j, Flink, PostgreSQL, Neo4j

## 许可证

Copyright © 2026 Aircraft Marketing Center. All rights reserved.
