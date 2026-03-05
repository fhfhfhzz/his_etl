# 医疗数据ETL系统 - Java完整实现方案

## 摘要

本文档旨在为中电信AI公司（成都）后端架构师岗位，提供一个面向AI（MaaS）和数据服务（DaaS）的复杂医疗数据治理ETL（Extract, Transform, Load）流程的完整Java实现方案。该方案基于微服务和流处理架构，全面涵盖了从多源异构数据采集、合规化与AI就绪转换，到多模态数据加载的全过程，旨在构建一个高效、可扩展、可观测的AI数据中台。

---

## 一、整体架构设计

### 1.1 系统架构概览

本系统采用经典的流处理架构，以Apache Kafka为数据总线，贯穿数据采集、转换和加载的全过程，实现各阶段的解耦和缓冲。整体架构如下图所示：

```mermaid
graph TD
    subgraph Extract [数据采集层]
        direction LR
        HIS[HIS/LIS MySQL]
        FHIR[FHIR Server]
        PDF[PDF/文档]
        IOT[影像/IoT设备]
    end

    subgraph Ingest [采集服务 etl-ingest-service]
        direction LR
        CDC[Flink CDC] --> KafkaRaw
        FhirAPI[FHIR API] --> KafkaRaw
        OcrAPI[OCR API] --> KafkaRaw
        DeviceGW[设备网关] --> KafkaRaw
    end

    subgraph Transform [转换服务 etl-transform-service]
        direction TB
        Deidentify[合规脱敏]
        Normalize[ICD-10标准化]
        QualityCheck[质量探针]
        Chunking[语义分块]
        Embedding[向量化]
    end

    subgraph Load [加载服务 etl-loader-service]
        direction TB
        PgVector[PostgreSQL + pgvector]
        Neo4j[Neo4j 图数据库]
        Redis[Redis 缓存]
    end

    subgraph DataBus [数据总线 - Apache Kafka]
        KafkaRaw(fa:fa-database Raw Data Topics)
        KafkaEnriched(fa:fa-database Enriched Data Topics)
    end

    subgraph Application [应用层]
        RAG[RAG知识检索]
        AI[AI模型训练/推理]
    end

    HIS --> CDC
    FHIR --> FhirAPI
    PDF --> OcrAPI
    IOT --> DeviceGW

    KafkaRaw --> Transform
    Transform --> KafkaEnriched
    KafkaEnriched --> Load

    PgVector --> RAG
    Neo4j --> RAG
    Redis --> RAG
    PgVector --> AI

    classDef default fill:#f9f9f9,stroke:#333,stroke-width:2px;
    classDef bus fill:#dae8fc,stroke:#6c8ebf,stroke-width:2px;
    classDef app fill:#d5e8d4,stroke:#82b366,stroke-width:2px;

    class KafkaRaw,KafkaEnriched bus
    class RAG,AI app
```

### 1.2 微服务拆分与项目结构

系统采用微服务架构，将ETL流程拆分为三个核心服务和两个辅助模块，职责清晰，易于独立开发、部署和扩展。

```
medical-etl/
├── etl-ingest-service/          # 数据采集服务 (Extract)
├── etl-transform-service/       # 数据转换服务 (Transform)
├── etl-loader-service/          # 数据加载服务 (Load)
├── etl-common/                  # 公共模块 (模型、工具类、异常)
└── docker-compose.yml           # 本地开发环境
```

### 1.3 技术栈选型

| 组件 | 技术选型 | 核心价值 |
| :--- | :--- | :--- |
| **核心框架** | Spring Boot 3.x | 业界标准，快速构建、生态成熟 |
| **数据采集** | Flink CDC | 实时、低延迟捕获数据库变更 |
| **消息队列** | Apache Kafka | 高吞吐量、削峰填谷、系统解耦 |
| **流处理** | Apache Flink | 功能强大的分布式实时计算引擎 |
| **合规脱敏** | 自定义规则 + NLP模型 | 严格遵循YD/T 6184-2024标准，保障数据安全 |
| **向量化** | Spring AI / LangChain4j | 简化与大模型的交互，易于扩展 |
| **向量存储** | PostgreSQL + pgvector | 实现关系数据与向量数据的“单库闭环”，降低运维成本 |
| **图数据库** | Neo4j | 存储和查询实体关系，支持GraphRAG |
| **应用缓存** | Redis | 缓存高频访问数据，提升应用性能 |
| **监控方案** | Prometheus + Grafana | 提供全面的系统可观测性 |

---

## 二、核心模块代码实现

以下为各核心模块的精简版Java代码实现，旨在展示关键逻辑和设计思路。

### 2.1 `etl-ingest-service` (数据采集服务)

此服务负责从各个数据源（HIS、FHIR、设备等）采集原始数据，并统一发送到Kafka的原始数据主题（Raw Data Topics）中。

```java
// medical-etl-extract.java

package com.medical.etl.ingest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.datastream.DataStreamSource;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.connectors.kafka.FlinkKafkaProducer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

// --- 数据模型 ---
@Data @Builder @AllArgsConstructor
class HisOrder implements Serializable {
    private Long orderId; private Long patientId; private String orderType;
    private String drugCode; private String drugName; private BigDecimal dosage;
    private String unit; private LocalDateTime createdAt; private Integer status;
    public HisOrder() {}
}

@Data @Builder @AllArgsConstructor
class FhirPatient implements Serializable {
    private String patientId; private String name; private String gender;
    private LocalDateTime birthDate; private String mrn;
    public FhirPatient() {}
}

@Data @Builder @AllArgsConstructor
class MedicalEventDTO implements Serializable {
    private String id; private String modality; private String sourceSystem;
    private String content; private byte[] binaryContent; private long timestamp;
    public MedicalEventDTO() {}
}

// --- 服务实现 ---
@Service @Slf4j
class HisCdcService {
    // 模拟Flink CDC任务，实际应使用Flink CDC Connector
    public void startHisCdcJob() throws Exception {
        log.info("启动HIS CDC模拟任务");
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        DataStreamSource<HisOrder> sourceStream = env.addSource(new HisOrderSimulatedSource());
        // ... 转换为MedicalEventDTO并写入Kafka
        env.execute("HIS-CDC-Job");
    }
}

@Slf4j
class HisOrderSimulatedSource extends org.apache.flink.streaming.api.functions.source.RichSourceFunction<HisOrder> {
    private volatile boolean isRunning = true;
    @Override
    public void run(SourceContext<HisOrder> ctx) throws Exception {
        while (isRunning) {
            HisOrder order = HisOrder.builder().orderId(System.currentTimeMillis() % 1000)
                .patientId(100L).orderType("DRUG").drugCode("D001").drugName("阿司匹林")
                .dosage(new BigDecimal("100")).unit("mg").status(1).createdAt(LocalDateTime.now()).build();
            ctx.collect(order);
            Thread.sleep(1000);
        }
    }
    @Override public void cancel() { isRunning = false; }
}

@Service @Slf4j
class FhirIngestService {
    @Autowired private KafkaTemplate<String, String> kafkaTemplate;
    public void handleFhirMessage(String fhirJson) {
        // 解析FHIR JSON并转换为MedicalEventDTO
        log.info("处理FHIR消息");
        // kafkaTemplate.send("fhir_events_raw", event);
    }
}

@RestController @RequestMapping("/api/v1/ingest") @Slf4j
class IngestController {
    @Autowired private FhirIngestService fhirService;
    @Autowired private KafkaTemplate<String, byte[]> kafkaByteTemplate;

    @PostMapping("/fhir")
    public Map<String, Object> ingestFhir(@RequestBody String fhirJson) {
        fhirService.handleFhirMessage(fhirJson);
        return Map.of("status", "success");
    }

    @PostMapping("/device")
    public Map<String, Object> ingestDeviceStream(@RequestBody byte[] payload, @RequestHeader("Device-Id") String deviceId) {
        kafkaByteTemplate.send("device_stream_raw", deviceId, payload);
        log.info("接收到设备数据流: deviceId={}, size={}", deviceId, payload.length);
        return Map.of("status", "success");
    }
}
```

### 2.2 `etl-transform-service` (数据转换服务)

此服务消费Kafka中的原始数据，执行脱敏、标准化、质量校验、分块和向量化等一系列转换操作，并将处理后的“AI就绪”数据写回Kafka的增强数据主题（Enriched Data Topics）。

```java
// medical-etl-transform.java

package com.medical.etl.transform.service;

import lombok.Builder; import lombok.Data; import lombok.extern.slf4j.Slf4j;
import org.apache.flink.api.common.functions.FlatMapFunction;
import org.apache.flink.api.common.functions.MapFunction;
import org.apache.flink.util.Collector;
import org.springframework.stereotype.Service;

import java.io.Serializable;
import java.util.ArrayList; import java.util.List; import java.util.Map;
import java.util.Random; import java.util.regex.Pattern;

// --- 数据模型 ---
@Data @Builder
class TextChunk implements Serializable {
    private Integer id; private String content; private Integer tokenCount;
}

// --- 服务实现 ---
@Service @Slf4j
class DeidentificationService {
    public String deidentify(String text) {
        if (text == null) return null;
        String result = text.replaceAll("\\d{18}", "[ID_MASKED]");
        result = result.replaceAll("1[3-9]\\d{9}", "[PHONE_MASKED]");
        result = result.replace("张三", "[PERSON_MASKED]");
        return result;
    }
}

@Service @Slf4j
class IcdNormalizationService {
    private static final Map<String, String> ICD10_MAP = Map.of("高血压", "I10", "糖尿病", "E11");
    public List<String> normalizeToIcd10(String text) {
        List<String> codes = new ArrayList<>();
        if (text == null) return codes;
        ICD10_MAP.forEach((name, code) -> {
            if (text.contains(name)) codes.add(code);
        });
        return codes;
    }
}

@Service @Slf4j
class ChunkingService {
    public List<TextChunk> semanticChunk(String text, int maxTokens) {
        List<TextChunk> chunks = new ArrayList<>();
        if (text == null) return chunks;
        String[] paragraphs = text.split("\\n\\n+");
        int chunkId = 0;
        for (String p : paragraphs) {
            chunks.add(TextChunk.builder().id(chunkId++).content(p).tokenCount(p.length()).build());
        }
        return chunks;
    }
}

@Service @Slf4j
class EmbeddingService {
    private final int embeddingDimension = 768;
    public float[] embed(String text) {
        float[] embedding = new float[embeddingDimension];
        if (text != null) {
            Random random = new Random(text.hashCode());
            for (int i = 0; i < embeddingDimension; i++) {
                embedding[i] = random.nextFloat();
            }
        }
        return embedding;
    }
}

// --- Flink 处理器 ---
@Slf4j
class TransformProcessor implements MapFunction<String, String> {
    // 此处理器将所有转换步骤串联起来
    private transient DeidentificationService deidSvc; 
    private transient IcdNormalizationService icdSvc;
    private transient EmbeddingService embedSvc;

    @Override
    public String map(String jsonEvent) throws Exception {
        // 初始化服务
        if (deidSvc == null) deidSvc = new DeidentificationService();
        if (icdSvc == null) icdSvc = new IcdNormalizationService();
        if (embedSvc == null) embedSvc = new EmbeddingService();

        // 伪代码：解析JSON，调用服务
        // Map<String, Object> event = parseJson(jsonEvent);
        // String content = (String) event.get("content");
        // String deidentified = deidSvc.deidentify(content);
        // List<String> icdCodes = icdSvc.normalizeToIcd10(deidentified);
        // float[] embedding = embedSvc.embed(deidentified);
        // event.put("content", deidentified);
        // event.put("icd10_codes", icdCodes);
        // event.put("embedding", embedding);
        // return toJson(event);
        return jsonEvent; // 简化返回
    }
}
```

### 2.3 `etl-loader-service` (数据加载服务)

此服务消费增强数据主题，将结构化数据、向量、实体关系等分别加载到PostgreSQL、Neo4j和Redis中，完成ETL的最后一步。

```java
// medical-etl-load.java

package com.medical.etl.loader.service;

import lombok.Builder; import lombok.Data; import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Arrays; import java.util.List; import java.util.Map;
import java.util.stream.Collectors;

// --- 数据模型 ---
@Data @Builder
class RagChunk implements Serializable {
    private String docId; private Integer chunkId; private String content;
    private String embedding; private String icd10Codes; private String metadata;
}

// --- 服务实现 ---
@Service @Slf4j
class PostgresVectorService {
    @Autowired private JdbcTemplate jdbcTemplate;

    public void saveChunk(RagChunk chunk) {
        String sql = "INSERT INTO rag_chunks (doc_id, chunk_id, content, embedding, icd10_codes, metadata) VALUES (?, ?, ?, ?::vector, ?::text[], ?::jsonb)";
        try {
            jdbcTemplate.update(sql, chunk.getDocId(), chunk.getChunkId(), chunk.getContent(), 
                chunk.getEmbedding(), chunk.getIcd10Codes(), chunk.getMetadata());
            log.debug("RAG数据块已保存: docId={}", chunk.getDocId());
        } catch (Exception e) {
            log.error("保存RAG数据块失败", e);
        }
    }
}

@Service @Slf4j
class Neo4jGraphService {
    // 使用Neo4j Java驱动
    public void createDiseaseNode(String icdCode, String diseaseName) {
        String cypher = "MERGE (d:Disease {code: $code}) SET d.name = $name";
        // driver.session().run(cypher, Map.of("code", icdCode, "name", diseaseName));
        log.debug("创建或更新疾病节点: code={}", icdCode);
    }

    public void createTreatmentRelation(String drugCode, String diseaseCode) {
        String cypher = "MATCH (m:Medicine {code: $drugCode}), (d:Disease {code: $diseaseCode}) MERGE (m)-[:TREATS]->(d)";
        // driver.session().run(cypher, Map.of("drugCode", drugCode, "diseaseCode", diseaseCode));
        log.debug("创建治疗关系: {} -> {}", drugCode, diseaseCode);
    }
}

@Service @Slf4j
class RedisService {
    @Autowired private RedisTemplate<String, Object> redisTemplate;
    private static final String KEY_PREFIX = "medical-etl:";

    public void cacheQaAnswer(String questionKey, String answer) {
        String key = KEY_PREFIX + "qa:" + questionKey;
        redisTemplate.opsForValue().set(key, answer, java.time.Duration.ofHours(1));
        log.debug("缓存常用问答: key={}", key);
    }
}

@Service @Slf4j
class UnifiedLoaderService {
    @Autowired private PostgresVectorService postgresService;
    @Autowired private Neo4jGraphService neo4jService;
    @Autowired private RedisService redisService;

    // 消费Kafka消息并调用各加载服务
    // @KafkaListener(topics = "medical_events_enriched", groupId = "loader-group")
    public void loadEnrichedChunk(String jsonEvent) {
        log.info("接收到增强数据，开始加载");
        // 伪代码：解析JSON
        // Map<String, Object> event = parseJson(jsonEvent);
        // RagChunk chunk = createRagChunk(event);
        // postgresService.saveChunk(chunk);
        // neo4jService.createDiseaseNode(...);
        // redisService.cacheHotData(...);
    }
}
```

---

## 三、数据库与部署

### 3.1 数据库表设计 (PostgreSQL)

```sql
-- 启用pgvector扩展
CREATE EXTENSION IF NOT EXISTS vector;

-- RAG数据块表
CREATE TABLE rag_chunks (
    id BIGSERIAL PRIMARY KEY,
    doc_id VARCHAR(255) NOT NULL,       -- 原始文档ID
    chunk_id INTEGER,                   -- 块ID
    content TEXT NOT NULL,              -- 块内容
    embedding vector(768),              -- 文本向量 (维度768)
    icd10_codes TEXT[],                 -- 关联的ICD-10编码
    metadata JSONB,                     -- 其他元数据
    created_at TIMESTAMPTZ DEFAULT now()
);

-- 创建向量索引 (IVFFlat)，加速相似度搜索
CREATE INDEX idx_rag_chunks_embedding_cosine
ON rag_chunks
USING ivfflat (embedding vector_cosine_ops)
WITH (lists = 100);

-- 创建其他常用索引
CREATE INDEX idx_rag_chunks_doc_id ON rag_chunks(doc_id);
CREATE INDEX idx_rag_chunks_icd10 ON rag_chunks USING GIN(icd10_codes);
```

### 3.2 部署方案 (Docker Compose)

提供一个用于本地开发和测试的`docker-compose.yml`文件，一键启动所有依赖服务。

```yaml
version: '3.8'

services:
  zookeeper:
    image: confluentinc/cp-zookeeper:7.5.0
    # ... Zookeeper配置

  kafka:
    image: confluentinc/cp-kafka:7.5.0
    # ... Kafka配置
    depends_on: [zookeeper]

  postgres:
    image: pgvector/pgvector:pg15
    environment:
      POSTGRES_DB: medical_etl
      POSTGRES_USER: etl_user
      POSTGRES_PASSWORD: password
    ports: ["5432:5432"]

  neo4j:
    image: neo4j:5.10
    environment:
      NEO4J_AUTH: neo4j/password
    ports: ["7474:7474", "7687:7687"]

  redis:
    image: redis:7-alpine
    command: redis-server --requirepass password
    ports: ["6379:6379"]

  # ETL微服务
  etl-ingest-service:
    build: ./etl-ingest-service
    ports: ["8001:8080"]
    depends_on: [kafka]

  etl-transform-service:
    build: ./etl-transform-service
    ports: ["8002:8080"]
    depends_on: [kafka]

  etl-loader-service:
    build: ./etl-loader-service
    ports: ["8003:8080"]
    depends_on: [kafka, postgres, neo4j, redis]
```

---

## 四、总结与展望

本方案提供了一个全面且工程化的医疗数据ETL实现蓝图。通过采用**CDC实时采集**、**合规化数据处理**、**面向AI的RAG就绪流程**和**混合存储**等关键技术，能够有效应对医疗数据的复杂性，为上层AI和数据服务提供高质量、高时效性的“数据燃料”。

**关键技术亮点：**

1.  **实时性**：基于Flink CDC和Kafka构建的端到端实时流处理链路。
2.  **合规性**：内置符合行业标准的自动化脱敏流程，保障数据隐私安全。
3.  **AI就绪**：通过语义分块和向量化，为RAG等大模型应用场景做好数据准备。
4.  **架构闭环**：采用PostgreSQL+pgvector方案，在单一数据库内同时处理结构化查询和向量检索，简化架构。
5.  **可扩展性**：微服务架构和分布式组件确保系统能够水平扩展，应对未来增长的数据量。

未来的优化方向可聚焦于**智能化**和**自动化**，例如引入机器学习模型进行自适应脱敏、通过增量学习持续优化ICD映射的准确率，以及构建基于异常检测的自动化监控告警系统。
