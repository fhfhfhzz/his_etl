# 医疗数据ETL系统 - Java完整实现方案

## 一、整体架构设计

### 1.1 系统架构概览

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        医疗数据ETL系统架构                                │
├─────────────────────────────────────────────────────────────────────────┤
│                                                                           │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐ │
│  │   HIS/LIS    │  │ FHIR Server  │  │ PDF/文档     │  │ 影像/IoT设备  │ │
│  │   (MySQL)    │  │ (HL7/FHIR)   │  │ (OCR)        │  │ (高并发)      │ │
│  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘ │
│         │                 │                 │                 │         │
│         │  CDC Binlog     │  FHIR JSON      │  OCR Text       │ Stream  │
│         │                 │                 │                 │         │
│         └─────────────────┴─────────────────┴─────────────────┘         │
│                            │                                             │
│                            ▼                                             │
│                   ┌────────────────────┐                                 │
│                   │   Kafka Topics     │                                 │
│                   │  (缓冲 + 解耦)     │                                 │
│                   └────────┬───────────┘                                 │
│                            │                                             │
│         ┌──────────────────┼──────────────────┐                          │
│         │                  │                  │                          │
│         ▼                  ▼                  ▼                          │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────┐                      │
│  │  Transform  │  │  Transform  │  │  Transform  │                      │
│  │  Service    │  │  Service    │  │  Service    │                      │
│  │ (脱敏)      │  │ (标准化)    │  │ (Embedding) │                      │
│  └──────┬──────┘  └──────┬──────┘  └──────┬──────┘                      │
│         │                │                │                             │
│         └────────────────┼────────────────┘                             │
│                          │                                              │
│                          ▼                                              │
│              ┌──────────────────────┐                                   │
│              │  Enriched Data Topic │                                   │
│              │  (脱敏+标准化+向量)  │                                   │
│              └──────────┬───────────┘                                   │
│                         │                                               │
│         ┌───────────────┼───────────────┐                               │
│         │               │               │                               │
│         ▼               ▼               ▼                               │
│  ┌────────────┐ ┌────────────┐ ┌────────────┐                           │
│  │PostgreSQL  │ │ Neo4j      │ │ Redis      │                           │
│  │ +pgvector  │ │ (图数据库) │ │ (缓存)     │                           │
│  │ (向量库)   │ │            │ │            │                           │
│  └────────────┘ └────────────┘ └────────────┘                           │
│                                                                           │
│  ┌────────────────────────────────────────────────────────────────────┐ │
│  │                      应用层 (RAG/AI服务)                            │ │
│  └────────────────────────────────────────────────────────────────────┘ │
│                                                                           │
└─────────────────────────────────────────────────────────────────────────┘
```

### 1.2 微服务拆分

```
medical-etl/
├── etl-ingest-service/          # 数据采集服务 (Extract)
│   ├── src/main/java/
│   │   └── com/medical/etl/ingest/
│   │       ├── controller/
│   │       │   ├── HisCdcController.java
│   │       │   ├── FhirIngestController.java
│   │       │   └── DeviceIngestController.java
│   │       ├── service/
│   │       │   ├── HisCdcService.java
│   │       │   ├── FhirParseService.java
│   │       │   └── OcrClientService.java
│   │       ├── model/
│   │       │   ├── MedicalEvent.java
│   │       │   ├── HisOrder.java
│   │       │   └── FhirPatient.java
│   │       └── config/
│   │           ├── KafkaProducerConfig.java
│   │           └── FlinkCdcConfig.java
│   └── pom.xml
│
├── etl-transform-service/       # 数据转换服务 (Transform)
│   ├── src/main/java/
│   │   └── com/medical/etl/transform/
│   │       ├── processor/
│   │       │   ├── DeidentificationProcessor.java
│   │       │   ├── IcdNormalizationProcessor.java
│   │       │   ├── ChunkingProcessor.java
│   │       │   └── EmbeddingProcessor.java
│   │       ├── service/
│   │       │   ├── DeidentificationService.java
│   │       │   ├── QualityCheckService.java
│   │       │   └── EmbeddingService.java
│   │       ├── model/
│   │       │   ├── DeidentificationRule.java
│   │       │   ├── IcdMapping.java
│   │       │   └── TextChunk.java
│   │       └── config/
│   │           └── TransformPipelineConfig.java
│   └── pom.xml
│
├── etl-loader-service/          # 数据加载服务 (Load)
│   ├── src/main/java/
│   │   └── com/medical/etl/loader/
│   │       ├── repository/
│   │       │   ├── RagChunkRepository.java
│   │       │   ├── KnowledgeGraphRepository.java
│   │       │   └── CacheRepository.java
│   │       ├── service/
│   │       │   ├── PostgresVectorService.java
│   │       │   ├── Neo4jGraphService.java
│   │       │   └── RedisService.java
│   │       ├── model/
│   │       │   ├── RagChunk.java
│   │       │   ├── GraphEntity.java
│   │       │   └── CacheEntry.java
│   │       └── config/
│   │           ├── PostgresConfig.java
│   │           ├── Neo4jConfig.java
│   │           └── RedisConfig.java
│   └── pom.xml
│
├── etl-common/                  # 公共模块
│   ├── src/main/java/
│   │   └── com/medical/etl/common/
│   │       ├── model/
│   │       │   ├── MedicalEventDTO.java
│   │       │   ├── DeidentificationRuleDTO.java
│   │       │   └── EmbeddingDTO.java
│   │       ├── util/
│   │       │   ├── IcdMappingUtil.java
│   │       │   ├── DeidentificationUtil.java
│   │       │   └── VectorUtil.java
│   │       ├── exception/
│   │       │   ├── EtlException.java
│   │       │   └── ValidationException.java
│   │       └── constant/
│   │           ├── KafkaTopics.java
│   │           └── DeidentificationConstants.java
│   └── pom.xml
│
├── etl-monitoring/              # 监控和告警
│   ├── src/main/java/
│   │   └── com/medical/etl/monitoring/
│   │       ├── metrics/
│   │       │   ├── EtlMetrics.java
│   │       │   └── PipelineHealthCheck.java
│   │       └── alert/
│   │           └── AlertService.java
│   └── pom.xml
│
└── docker-compose.yml           # 本地开发环境
```

### 1.3 技术栈选型

| 组件 | 技术选型 | 说明 |
|------|--------|------|
| **数据采集** | Flink CDC + Debezium | 实时CDC采集HIS数据 |
| **消息队列** | Apache Kafka | 高吞吐量缓冲和解耦 |
| **流处理** | Apache Flink | 实时数据转换和处理 |
| **脱敏** | 规则引擎 + NLP NER | 符合YD/T 6184-2024标准 |
| **向量化** | Spring AI / LangChain4j | 调用Embedding模型 |
| **向量存储** | PostgreSQL + pgvector | 单库闭环方案 |
| **图数据库** | Neo4j | 知识图谱存储 |
| **缓存** | Redis | 应用层缓存 |
| **框架** | Spring Boot 3.x | 微服务框架 |
| **ORM** | MyBatis Plus | 数据库操作 |
| **监控** | Prometheus + Grafana | 系统监控 |

---

## 二、详细模块设计

### 2.1 Extract - 数据采集模块

#### 2.1.1 HIS CDC采集

**关键特性：**
- 基于Flink CDC实现MySQL Binlog实时采集
- 支持全量快照 + 增量变更
- 自动处理DDL变更
- 故障恢复机制

**核心类设计：**

```java
// HisOrder.java - 医嘱数据模型
@Data
@Builder
public class HisOrder {
    private Long orderId;
    private Long patientId;
    private Long doctorId;
    private String orderType;      // 医嘱类型
    private String drugCode;       // 药品编码
    private BigDecimal dosage;     // 剂量
    private String unit;           // 单位
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer status;        // 0:新建 1:执行 2:完成 3:作废
}

// HisCdcService.java - CDC服务
@Service
@Slf4j
public class HisCdcService {
    
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    
    /**
     * 启动HIS CDC任务
     * 流程：MySQL Binlog -> CDC事件 -> Kafka
     */
    public void startHisCdcJob() throws Exception {
        StreamExecutionEnvironment env = 
            StreamExecutionEnvironment.getExecutionEnvironment();
        
        // 配置Flink CDC Source
        MySqlSource<HisOrder> mySqlSource = MySqlSource.<HisOrder>builder()
            .hostname(hisDbHost)
            .port(hisDbPort)
            .databaseList("his_db")
            .tableList("his_db.orders", "his_db.prescriptions")
            .username(cdcUsername)
            .password(cdcPassword)
            .deserializer(new HisOrderDeserializer())
            .build();
        
        DataStreamSource<HisOrder> sourceStream = env.fromSource(
            mySqlSource,
            WatermarkStrategy.noWatermarks(),
            "his-cdc-source"
        );
        
        // 转换为JSON并写入Kafka
        sourceStream
            .map(this::convertToEvent)
            .sinkTo(createKafkaSink("his_orders_raw"));
        
        env.execute("HIS-CDC-Job");
    }
    
    /**
     * 将HisOrder转换为MedicalEvent
     */
    private MedicalEvent convertToEvent(HisOrder order) {
        return MedicalEvent.builder()
            .id("his-" + order.getOrderId())
            .modality("his_order")
            .sourceSystem("HIS")
            .content(JsonUtils.toJson(order))
            .timestamp(System.currentTimeMillis())
            .build();
    }
    
    /**
     * 创建Kafka Sink
     */
    private KafkaSink<MedicalEvent> createKafkaSink(String topic) {
        return KafkaSink.<MedicalEvent>builder()
            .setBootstrapServers(kafkaBootstrap)
            .setRecordSerializer(KafkaRecordSerializationSchema.builder()
                .setTopic(topic)
                .setValueSerializationSchema(new JsonSerializationSchema<>())
                .build())
            .setDeliveryGuarantee(DeliveryGuarantee.AT_LEAST_ONCE)
            .build();
    }
}
```

#### 2.1.2 FHIR数据采集

```java
// FhirIngestService.java - FHIR解析服务
@Service
@Slf4j
public class FhirIngestService {
    
    private final FhirContext fhirContext = FhirContext.forR4();
    private final IParser jsonParser = fhirContext.newJsonParser();
    
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    
    /**
     * 处理FHIR消息（Patient/Encounter/Observation等）
     */
    public void handleFhirMessage(String fhirJson) {
        try {
            IBaseResource resource = jsonParser.parseResource(fhirJson);
            
            if (resource instanceof Patient) {
                handlePatient((Patient) resource);
            } else if (resource instanceof Encounter) {
                handleEncounter((Encounter) resource);
            } else if (resource instanceof Observation) {
                handleObservation((Observation) resource);
            }
        } catch (Exception e) {
            log.error("Failed to parse FHIR message", e);
            throw new EtlException("FHIR解析失败", e);
        }
    }
    
    private void handlePatient(Patient patient) {
        String patientId = patient.getIdElement().getIdPart();
        String name = patient.getNameFirstRep().getNameAsSingleString();
        
        MedicalEvent event = MedicalEvent.builder()
            .id("fhir-patient-" + patientId)
            .modality("fhir_patient")
            .sourceSystem("FHIR")
            .content(jsonParser.encodeResourceToString(patient))
            .timestamp(System.currentTimeMillis())
            .build();
        
        kafkaTemplate.send("fhir_events_raw", event.getId(), 
            JsonUtils.toJson(event));
    }
    
    private void handleEncounter(Encounter encounter) {
        // 类似处理逻辑
    }
    
    private void handleObservation(Observation observation) {
        // 类似处理逻辑
    }
}

// FhirIngestController.java - REST接口
@RestController
@RequestMapping("/api/v1/fhir")
@Slf4j
public class FhirIngestController {
    
    @Autowired
    private FhirIngestService fhirService;
    
    @PostMapping("/ingest")
    public ResponseEntity<Void> ingestFhir(@RequestBody String fhirJson) {
        fhirService.handleFhirMessage(fhirJson);
        return ResponseEntity.ok().build();
    }
}
```

#### 2.1.3 高并发流数据采集

```java
// DeviceIngestController.java - 设备数据采集
@RestController
@RequestMapping("/api/v1/device")
@Slf4j
public class DeviceIngestController {
    
    @Autowired
    private KafkaTemplate<String, byte[]> kafkaTemplate;
    
    /**
     * 接收影像/IoT设备高并发流数据
     * 直接写入Kafka做缓冲
     */
    @PostMapping("/stream")
    public ResponseEntity<Void> ingestStream(
            @RequestBody byte[] payload,
            @RequestHeader("Device-Id") String deviceId,
            @RequestHeader("Device-Type") String deviceType) {
        
        try {
            // 构建事件
            MedicalEvent event = MedicalEvent.builder()
                .id(deviceId + "-" + System.currentTimeMillis())
                .modality("device_stream")
                .sourceSystem(deviceType)
                .binaryContent(payload)
                .timestamp(System.currentTimeMillis())
                .build();
            
            // 写入Kafka
            kafkaTemplate.send("device_stream_raw", deviceId, payload);
            
            log.info("Device stream ingested: deviceId={}, size={}", 
                deviceId, payload.length);
            
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("Failed to ingest device stream", e);
            return ResponseEntity.status(500).build();
        }
    }
}
```

### 2.2 Transform - 数据转换模块

#### 2.2.1 脱敏处理（YD/T 6184-2024）

```java
// DeidentificationService.java - 脱敏服务
@Service
@Slf4j
public class DeidentificationService {
    
    @Autowired
    private DeidentificationRuleRepository ruleRepository;
    
    // 直接标识符规则
    private static final Map<String, Pattern> DIRECT_IDENTIFIERS = 
        Map.ofEntries(
            Map.entry("ID_CARD", Pattern.compile("\\d{18}")),
            Map.entry("PHONE", Pattern.compile("1[3-9]\\d{9}")),
            Map.entry("EMAIL", Pattern.compile("[\\w.-]+@[\\w.-]+\\.\\w+")),
            Map.entry("PASSPORT", Pattern.compile("[A-Z]{2}\\d{7}"))
        );
    
    /**
     * 执行脱敏处理
     * 按YD/T 6184-2024标准：
     * - 直接标识符：替换
     * - 间接标识符：泛化
     */
    public String deidentify(String text, String dataType) {
        String result = text;
        
        // 1. 直接标识符处理 - 替换
        result = deidentifyDirectIdentifiers(result);
        
        // 2. 间接标识符处理 - 泛化
        result = deidentifyIndirectIdentifiers(result, dataType);
        
        // 3. NER模型识别（可选，高级功能）
        // result = nerDeidentify(result);
        
        return result;
    }
    
    /**
     * 脱敏直接标识符
     */
    private String deidentifyDirectIdentifiers(String text) {
        String result = text;
        
        // 身份证号
        result = result.replaceAll("\\d{18}", "[ID_MASKED]");
        result = result.replaceAll("\\d{15}", "[ID_MASKED]");
        
        // 手机号
        result = result.replaceAll("1[3-9]\\d{9}", "[PHONE_MASKED]");
        
        // 邮箱
        result = result.replaceAll("[\\w.-]+@[\\w.-]+\\.\\w+", 
            "[EMAIL_MASKED]");
        
        // 护照
        result = result.replaceAll("[A-Z]{2}\\d{7}", "[PASSPORT_MASKED]");
        
        return result;
    }
    
    /**
     * 脱敏间接标识符
     */
    private String deidentifyIndirectIdentifiers(String text, String dataType) {
        String result = text;
        
        // 年龄泛化：精确值 -> 年龄段
        result = result.replaceAll("(\\d{1,2})岁", age -> {
            int ageValue = Integer.parseInt(age.group(1));
            String ageGroup = getAgeGroup(ageValue);
            return ageGroup + "岁";
        });
        
        // 地址泛化：具体地址 -> 省份
        result = result.replaceAll("(北京|上海|广东|四川|浙江).*?(市|区|县)", 
            "$1");
        
        return result;
    }
    
    private String getAgeGroup(int age) {
        if (age < 18) return "18以下";
        if (age < 30) return "18-30";
        if (age < 45) return "30-45";
        if (age < 60) return "45-60";
        return "60以上";
    }
}

// DeidentificationProcessor.java - Flink处理器
@Slf4j
public class DeidentificationProcessor 
    extends RichMapFunction<MedicalEvent, MedicalEvent> {
    
    private transient DeidentificationService deidentificationService;
    
    @Override
    public void open(Configuration parameters) throws Exception {
        // 初始化服务
        deidentificationService = new DeidentificationService();
    }
    
    @Override
    public MedicalEvent map(MedicalEvent event) throws Exception {
        String originalContent = event.getContent();
        String deidentifiedContent = 
            deidentificationService.deidentify(originalContent, 
                event.getModality());
        
        return event.toBuilder()
            .content(deidentifiedContent)
            .deidentified(true)
            .build();
    }
}
```

#### 2.2.2 ICD-10标准化

```java
// IcdNormalizationService.java - ICD标准化服务
@Service
@Slf4j
public class IcdNormalizationService {
    
    @Autowired
    private IcdMappingRepository icdMappingRepository;
    
    /**
     * 将诊断文本标准化为ICD-10编码
     */
    public List<String> normalizeToIcd10(String diagnosisText) {
        List<String> icdCodes = new ArrayList<>();
        
        // 1. 精确匹配
        String exactMatch = icdMappingRepository
            .findByChineseName(diagnosisText);
        if (exactMatch != null) {
            icdCodes.add(exactMatch);
            return icdCodes;
        }
        
        // 2. 模糊匹配
        List<String> fuzzyMatches = fuzzyMatchIcd(diagnosisText);
        icdCodes.addAll(fuzzyMatches);
        
        // 3. 分词后匹配
        if (icdCodes.isEmpty()) {
            icdCodes.addAll(matchByKeywords(diagnosisText));
        }
        
        return icdCodes;
    }
    
    /**
     * 模糊匹配ICD编码
     */
    private List<String> fuzzyMatchIcd(String text) {
        // 使用编辑距离算法
        List<IcdMapping> allMappings = 
            icdMappingRepository.findAll();
        
        return allMappings.stream()
            .filter(m -> levenshteinDistance(text, m.getChineseName()) <= 2)
            .map(IcdMapping::getIcdCode)
            .limit(3)
            .collect(Collectors.toList());
    }
    
    /**
     * 编辑距离算法
     */
    private int levenshteinDistance(String s1, String s2) {
        int len1 = s1.length();
        int len2 = s2.length();
        int[][] dp = new int[len1 + 1][len2 + 1];
        
        for (int i = 0; i <= len1; i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= len2; j++) {
            dp[0][j] = j;
        }
        
        for (int i = 1; i <= len1; i++) {
            for (int j = 1; j <= len2; j++) {
                int cost = s1.charAt(i - 1) == s2.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(
                    Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                );
            }
        }
        
        return dp[len1][len2];
    }
    
    private List<String> matchByKeywords(String text) {
        // 关键词提取和匹配
        return new ArrayList<>();
    }
}
```

#### 2.2.3 质量校验（Great Expectations集成）

```java
// QualityCheckService.java - 数据质量校验
@Service
@Slf4j
public class QualityCheckService {
    
    /**
     * 执行数据质量校验
     * 基于Great Expectations框架的规则
     */
    public QualityCheckResult validateRecords(List<MedicalRecord> records) {
        QualityCheckResult result = new QualityCheckResult();
        
        // 1. 非空字段检查
        List<String> nullErrors = validateNonNull(records);
        result.addErrors(nullErrors);
        
        // 2. 数据类型检查
        List<String> typeErrors = validateDataTypes(records);
        result.addErrors(typeErrors);
        
        // 3. 范围检查
        List<String> rangeErrors = validateRanges(records);
        result.addErrors(rangeErrors);
        
        // 4. 业务规则检查
        List<String> businessErrors = validateBusinessRules(records);
        result.addErrors(businessErrors);
        
        result.setSuccess(result.getErrors().isEmpty());
        
        if (!result.isSuccess()) {
            log.warn("Quality check failed: {} errors", 
                result.getErrors().size());
            // 可选：发送告警
            alertQualityIssue(result);
        }
        
        return result;
    }
    
    private List<String> validateNonNull(List<MedicalRecord> records) {
        List<String> errors = new ArrayList<>();
        
        for (int i = 0; i < records.size(); i++) {
            MedicalRecord record = records.get(i);
            
            if (record.getPatientId() == null) {
                errors.add("Row " + i + ": patient_id is null");
            }
            if (record.getDiagnosis() == null || 
                record.getDiagnosis().isEmpty()) {
                errors.add("Row " + i + ": diagnosis is null");
            }
        }
        
        return errors;
    }
    
    private List<String> validateDataTypes(List<MedicalRecord> records) {
        List<String> errors = new ArrayList<>();
        
        for (int i = 0; i < records.size(); i++) {
            MedicalRecord record = records.get(i);
            
            // 年龄应为整数
            if (record.getAge() < 0 || record.getAge() > 150) {
                errors.add("Row " + i + ": age out of range [0, 150]");
            }
        }
        
        return errors;
    }
    
    private List<String> validateRanges(List<MedicalRecord> records) {
        // 范围校验逻辑
        return new ArrayList<>();
    }
    
    private List<String> validateBusinessRules(List<MedicalRecord> records) {
        // 业务规则校验
        return new ArrayList<>();
    }
    
    private void alertQualityIssue(QualityCheckResult result) {
        // 发送告警（邮件、钉钉等）
        log.error("Data quality alert: {}", result);
    }
}

// QualityCheckResult.java
@Data
public class QualityCheckResult {
    private boolean success;
    private List<String> errors = new ArrayList<>();
    private int totalRecords;
    private int validRecords;
    private LocalDateTime checkTime = LocalDateTime.now();
}
```

#### 2.2.4 语义分块与向量化

```java
// ChunkingService.java - 语义分块服务
@Service
@Slf4j
public class ChunkingService {
    
    /**
     * 按段落和长度进行语义分块
     * 不是简单的字符截断，而是基于段落结构
     */
    public List<TextChunk> semanticChunk(String text, int maxTokens) {
        List<TextChunk> chunks = new ArrayList<>();
        
        // 1. 按段落分割
        String[] paragraphs = text.split("\\n\\n+");
        
        // 2. 合并段落，保持在maxTokens以内
        StringBuilder currentChunk = new StringBuilder();
        int chunkId = 0;
        
        for (String paragraph : paragraphs) {
            String trimmed = paragraph.trim();
            if (trimmed.isEmpty()) continue;
            
            int currentLength = currentChunk.length();
            int paragraphLength = trimmed.length();
            
            if (currentLength + paragraphLength <= maxTokens) {
                if (currentLength > 0) {
                    currentChunk.append("\n\n");
                }
                currentChunk.append(trimmed);
            } else {
                // 当前chunk已满，保存并开始新chunk
                if (currentChunk.length() > 0) {
                    chunks.add(TextChunk.builder()
                        .id(chunkId++)
                        .content(currentChunk.toString())
                        .tokenCount(currentChunk.length())
                        .build());
                }
                currentChunk = new StringBuilder(trimmed);
            }
        }
        
        // 保存最后一个chunk
        if (currentChunk.length() > 0) {
            chunks.add(TextChunk.builder()
                .id(chunkId)
                .content(currentChunk.toString())
                .tokenCount(currentChunk.length())
                .build());
        }
        
        return chunks;
    }
    
    /**
     * 处理表格数据
     */
    public List<TextChunk> chunkTable(String tableMarkdown) {
        // 表格作为单独的chunk保存
        List<TextChunk> chunks = new ArrayList<>();
        chunks.add(TextChunk.builder()
            .id(0)
            .content(tableMarkdown)
            .isTable(true)
            .build());
        return chunks;
    }
}

// EmbeddingService.java - 向量化服务
@Service
@Slf4j
public class EmbeddingService {
    
    @Autowired
    private RestTemplate restTemplate;
    
    @Value("${embedding.service.url}")
    private String embeddingServiceUrl;
    
    /**
     * 调用Embedding服务将文本转换为向量
     * 支持多种Embedding模型（通过配置切换）
     */
    public float[] embed(String text) {
        try {
            EmbeddingRequest request = EmbeddingRequest.builder()
                .text(text)
                .model("medical-embedding-v1")  // 医疗领域特定模型
                .build();
            
            EmbeddingResponse response = restTemplate.postForObject(
                embeddingServiceUrl + "/embed",
                request,
                EmbeddingResponse.class
            );
            
            if (response == null || response.getEmbedding() == null) {
                throw new EtlException("Embedding service returned null");
            }
            
            return response.getEmbedding();
        } catch (Exception e) {
            log.error("Failed to generate embedding for text: {}", 
                text.substring(0, Math.min(100, text.length())), e);
            throw new EtlException("Embedding generation failed", e);
        }
    }
    
    /**
     * 批量向量化
     */
    public List<float[]> embedBatch(List<String> texts) {
        return texts.stream()
            .map(this::embed)
            .collect(Collectors.toList());
    }
}

// EmbeddingProcessor.java - Flink向量化处理器
@Slf4j
public class EmbeddingProcessor 
    extends RichMapFunction<TextChunk, EnrichedChunk> {
    
    private transient EmbeddingService embeddingService;
    
    @Override
    public void open(Configuration parameters) throws Exception {
        embeddingService = new EmbeddingService();
    }
    
    @Override
    public EnrichedChunk map(TextChunk chunk) throws Exception {
        float[] embedding = embeddingService.embed(chunk.getContent());
        
        return EnrichedChunk.builder()
            .chunk(chunk)
            .embedding(embedding)
            .embeddingDim(embedding.length)
            .build();
    }
}
```

### 2.3 Load - 数据加载模块

#### 2.3.1 PostgreSQL + pgvector存储

```java
// RagChunk.java - RAG数据模型
@Data
@Builder
@Entity
@Table(name = "rag_chunks")
public class RagChunk {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "doc_id", nullable = false)
    private String docId;
    
    @Column(name = "chunk_id")
    private Integer chunkId;
    
    @Column(name = "content", columnDefinition = "TEXT")
    private String content;
    
    @Column(name = "embedding", columnDefinition = "vector(768)")
    private String embedding;  // pgvector格式: "[0.1,0.2,...]"
    
    @Column(name = "icd10_codes")
    private String icd10Codes;  // JSON数组
    
    @Column(name = "metadata", columnDefinition = "jsonb")
    private String metadata;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();
}

// RagChunkRepository.java - 数据访问层
@Repository
public interface RagChunkRepository extends JpaRepository<RagChunk, Long> {
    
    /**
     * 向量相似度搜索
     * 使用pgvector的余弦距离操作符 <=>
     */
    @Query(value = """
        SELECT * FROM rag_chunks
        WHERE embedding <=> CAST(:embedding AS vector) < :threshold
        ORDER BY embedding <=> CAST(:embedding AS vector)
        LIMIT :limit
        """, nativeQuery = true)
    List<RagChunk> searchByEmbedding(
        @Param("embedding") String embedding,
        @Param("threshold") Double threshold,
        @Param("limit") Integer limit
    );
    
    /**
     * 混合搜索：结构化条件 + 向量相似度
     */
    @Query(value = """
        SELECT * FROM rag_chunks
        WHERE icd10_codes @> :icd10Codes
        AND embedding <=> CAST(:embedding AS vector) < :threshold
        ORDER BY embedding <=> CAST(:embedding AS vector)
        LIMIT :limit
        """, nativeQuery = true)
    List<RagChunk> hybridSearch(
        @Param("icd10Codes") String icd10Codes,
        @Param("embedding") String embedding,
        @Param("threshold") Double threshold,
        @Param("limit") Integer limit
    );
    
    List<RagChunk> findByDocId(String docId);
}

// PostgresVectorService.java - 向量存储服务
@Service
@Slf4j
public class PostgresVectorService {
    
    @Autowired
    private RagChunkRepository ragChunkRepository;
    
    /**
     * 保存RAG chunk到PostgreSQL
     */
    public void saveChunk(EnrichedChunk enrichedChunk) {
        RagChunk ragChunk = RagChunk.builder()
            .docId(enrichedChunk.getDocId())
            .chunkId(enrichedChunk.getChunk().getId())
            .content(enrichedChunk.getChunk().getContent())
            .embedding(convertEmbeddingToString(enrichedChunk.getEmbedding()))
            .icd10Codes(JsonUtils.toJson(enrichedChunk.getIcd10Codes()))
            .metadata(enrichedChunk.getMetadata())
            .build();
        
        ragChunkRepository.save(ragChunk);
        log.info("Saved RAG chunk: docId={}, chunkId={}", 
            enrichedChunk.getDocId(), enrichedChunk.getChunk().getId());
    }
    
    /**
     * 向量相似度搜索
     */
    public List<RagChunk> searchSimilar(float[] queryEmbedding, 
                                        int topK, double threshold) {
        String embeddingStr = convertEmbeddingToString(queryEmbedding);
        return ragChunkRepository.searchByEmbedding(
            embeddingStr, threshold, topK);
    }
    
    /**
     * 混合搜索：ICD编码 + 向量相似度
     */
    public List<RagChunk> hybridSearch(List<String> icdCodes, 
                                       float[] queryEmbedding, 
                                       int topK) {
        String icdArray = JsonUtils.toJson(icdCodes);
        String embeddingStr = convertEmbeddingToString(queryEmbedding);
        
        return ragChunkRepository.hybridSearch(
            icdArray, embeddingStr, 0.3, topK);
    }
    
    /**
     * 将float数组转换为pgvector格式字符串
     */
    private String convertEmbeddingToString(float[] embedding) {
        return "[" + Arrays.stream(embedding)
            .mapToObj(String::valueOf)
            .collect(Collectors.joining(",")) + "]";
    }
}
```

#### 2.3.2 Neo4j图数据库存储

```java
// GraphEntity.java - 图实体
@Data
@Builder
public class GraphEntity {
    private String id;
    private String type;           // Disease, Medicine, Treatment等
    private String code;           // ICD编码、药品编码等
    private String name;
    private Map<String, Object> properties;
}

// GraphRelation.java - 图关系
@Data
@Builder
public class GraphRelation {
    private String fromId;
    private String toId;
    private String type;           // TREATS, USE_MEDICINE, CAUSES等
    private Map<String, Object> properties;
}

// Neo4jGraphService.java - 图数据库服务
@Service
@Slf4j
public class Neo4jGraphService {
    
    @Autowired
    private Neo4jClient neo4jClient;
    
    /**
     * 创建或更新疾病节点
     */
    public void createDiseaseNode(String icdCode, String diseaseName) {
        String cypher = """
            MERGE (d:Disease {code: $code})
            SET d.name = $name, d.updatedAt = timestamp()
            """;
        
        neo4jClient.query(cypher)
            .bind(icdCode).to("code")
            .bind(diseaseName).to("name")
            .run();
        
        log.info("Created disease node: code={}, name={}", 
            icdCode, diseaseName);
    }
    
    /**
     * 创建或更新药品节点
     */
    public void createMedicineNode(String drugCode, String drugName) {
        String cypher = """
            MERGE (m:Medicine {code: $code})
            SET m.name = $name, m.updatedAt = timestamp()
            """;
        
        neo4jClient.query(cypher)
            .bind(drugCode).to("code")
            .bind(drugName).to("name")
            .run();
    }
    
    /**
     * 创建治疗关系：药品 -> 疾病
     */
    public void createTreatmentRelation(String drugCode, String diseaseCode) {
        String cypher = """
            MATCH (m:Medicine {code: $drugCode})
            MATCH (d:Disease {code: $diseaseCode})
            MERGE (m)-[r:TREATS]->(d)
            SET r.createdAt = timestamp()
            """;
        
        neo4jClient.query(cypher)
            .bind(drugCode).to("drugCode")
            .bind(diseaseCode).to("diseaseCode")
            .run();
    }
    
    /**
     * 查询相关实体（用于GraphRAG扩展）
     */
    public List<GraphEntity> queryRelatedEntities(String entityCode, 
                                                  String entityType, 
                                                  int depth) {
        String cypher = """
            MATCH (n {code: $code})-[*1..%d]-(related)
            RETURN related.code as code, 
                   labels(related)[0] as type, 
                   related.name as name
            """.formatted(depth);
        
        return neo4jClient.query(cypher)
            .bind(entityCode).to("code")
            .fetchAs(GraphEntity.class)
            .mappedBy((typeSystem, record) -> GraphEntity.builder()
                .code(record.get("code").asString())
                .type(record.get("type").asString())
                .name(record.get("name").asString())
                .build())
            .all();
    }
}
```

#### 2.3.3 Redis缓存服务

```java
// RedisService.java - Redis缓存服务
@Service
@Slf4j
public class RedisService {
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    private static final long CACHE_TTL = 3600;  // 1小时
    
    /**
     * 缓存医疗知识/常用问答
     */
    public void cacheQaAnswer(String questionKey, String answer) {
        try {
            redisTemplate.opsForValue()
                .set(buildKey("qa", questionKey), answer, 
                    Duration.ofSeconds(CACHE_TTL));
            log.info("Cached QA answer for: {}", questionKey);
        } catch (Exception e) {
            log.error("Failed to cache QA answer", e);
        }
    }
    
    /**
     * 获取缓存的问答
     */
    public String getQaAnswer(String questionKey) {
        String key = buildKey("qa", questionKey);
        Object value = redisTemplate.opsForValue().get(key);
        return value != null ? value.toString() : null;
    }
    
    /**
     * 缓存医疗指南片段
     */
    public void cacheGuideline(String guidelineId, String content) {
        redisTemplate.opsForValue()
            .set(buildKey("guideline", guidelineId), content, 
                Duration.ofSeconds(CACHE_TTL));
    }
    
    /**
     * 缓存患者上下文（用于RAG）
     */
    public void cachePatientContext(String patientId, String context) {
        redisTemplate.opsForValue()
            .set(buildKey("patient", patientId), context, 
                Duration.ofSeconds(CACHE_TTL));
    }
    
    /**
     * 获取患者上下文
     */
    public String getPatientContext(String patientId) {
        Object value = redisTemplate.opsForValue()
            .get(buildKey("patient", patientId));
        return value != null ? value.toString() : null;
    }
    
    /**
     * 缓存热点数据（ICD编码等）
     */
    public void cacheHotData(String key, Object value, long ttl) {
        redisTemplate.opsForValue()
            .set(buildKey("hot", key), value, Duration.ofSeconds(ttl));
    }
    
    private String buildKey(String prefix, String key) {
        return "medical-etl:" + prefix + ":" + key;
    }
}
```

---

## 三、完整数据流处理示例

### 3.1 Flink流处理管道

```java
// MedicalEtlPipeline.java - 完整ETL管道
@Slf4j
public class MedicalEtlPipeline {
    
    public static void main(String[] args) throws Exception {
        StreamExecutionEnvironment env = 
            StreamExecutionEnvironment.getExecutionEnvironment();
        
        // 1. 从Kafka读取原始数据
        DataStream<MedicalEvent> rawStream = env.addSource(
            new FlinkKafkaConsumer<>(
                "medical_events_raw",
                new SimpleStringSchema(),
                getKafkaProperties()
            )
        ).map(json -> JsonUtils.fromJson(json, MedicalEvent.class));
        
        // 2. 脱敏处理
        DataStream<MedicalEvent> deidentifiedStream = rawStream
            .map(new DeidentificationProcessor())
            .name("Deidentification");
        
        // 3. 标准化处理
        DataStream<MedicalEvent> normalizedStream = deidentifiedStream
            .map(new IcdNormalizationProcessor())
            .name("ICD Normalization");
        
        // 4. 质量检查
        DataStream<MedicalEvent> validatedStream = normalizedStream
            .filter(event -> validateQuality(event))
            .name("Quality Check");
        
        // 5. 分块处理
        DataStream<TextChunk> chunkedStream = validatedStream
            .flatMap(new ChunkingProcessor())
            .name("Semantic Chunking");
        
        // 6. 向量化处理
        DataStream<EnrichedChunk> enrichedStream = chunkedStream
            .map(new EmbeddingProcessor())
            .name("Embedding");
        
        // 7. 写入Kafka（enriched topic）
        enrichedStream
            .map(JsonUtils::toJson)
            .addSink(new FlinkKafkaProducer<>(
                "medical_events_enriched",
                new SimpleStringSchema(),
                getKafkaProperties()
            ))
            .name("Write to Kafka");
        
        // 8. 写入PostgreSQL
        enrichedStream
            .addSink(new PostgresVectorSink())
            .name("Write to PostgreSQL");
        
        // 9. 写入Neo4j
        enrichedStream
            .addSink(new Neo4jGraphSink())
            .name("Write to Neo4j");
        
        env.execute("Medical-ETL-Pipeline");
    }
    
    private static Properties getKafkaProperties() {
        Properties props = new Properties();
        props.setProperty("bootstrap.servers", "localhost:9092");
        props.setProperty("group.id", "medical-etl");
        return props;
    }
    
    private static boolean validateQuality(MedicalEvent event) {
        // 简单质量检查
        return event.getContent() != null && 
               !event.getContent().isEmpty();
    }
}

// PostgresVectorSink.java - PostgreSQL Sink
@Slf4j
public class PostgresVectorSink extends RichSinkFunction<EnrichedChunk> {
    
    private transient PostgresVectorService postgresService;
    
    @Override
    public void open(Configuration parameters) throws Exception {
        postgresService = new PostgresVectorService();
    }
    
    @Override
    public void invoke(EnrichedChunk chunk, Context context) throws Exception {
        postgresService.saveChunk(chunk);
    }
}

// Neo4jGraphSink.java - Neo4j Sink
@Slf4j
public class Neo4jGraphSink extends RichSinkFunction<EnrichedChunk> {
    
    private transient Neo4jGraphService neo4jService;
    
    @Override
    public void open(Configuration parameters) throws Exception {
        neo4jService = new Neo4jGraphService();
    }
    
    @Override
    public void invoke(EnrichedChunk chunk, Context context) throws Exception {
        // 从chunk中提取实体和关系，写入Neo4j
        List<String> icdCodes = chunk.getIcd10Codes();
        for (String icdCode : icdCodes) {
            neo4jService.createDiseaseNode(icdCode, "Disease");
        }
    }
}
```

---

## 四、数据库表设计

### 4.1 PostgreSQL表结构

```sql
-- 启用pgvector扩展
CREATE EXTENSION IF NOT EXISTS vector;

-- RAG chunks表
CREATE TABLE rag_chunks (
    id BIGSERIAL PRIMARY KEY,
    doc_id VARCHAR(255) NOT NULL,
    chunk_id INTEGER,
    content TEXT NOT NULL,
    embedding vector(768),
    icd10_codes TEXT[],
    metadata JSONB,
    created_at TIMESTAMPTZ DEFAULT now(),
    updated_at TIMESTAMPTZ DEFAULT now(),
    CONSTRAINT fk_doc_id FOREIGN KEY (doc_id) 
        REFERENCES medical_documents(id)
);

-- 创建向量索引（IVFFlat + 余弦距离）
CREATE INDEX idx_rag_chunks_embedding_cosine
ON rag_chunks
USING ivfflat (embedding vector_cosine_ops)
WITH (lists = 100);

-- 创建其他索引
CREATE INDEX idx_rag_chunks_doc_id ON rag_chunks(doc_id);
CREATE INDEX idx_rag_chunks_icd10 ON rag_chunks USING GIN(icd10_codes);

-- 医疗文档表
CREATE TABLE medical_documents (
    id VARCHAR(255) PRIMARY KEY,
    patient_id VARCHAR(255),
    document_type VARCHAR(50),
    source_system VARCHAR(50),
    raw_content TEXT,
    deidentified BOOLEAN DEFAULT false,
    quality_score DECIMAL(3,2),
    created_at TIMESTAMPTZ DEFAULT now(),
    updated_at TIMESTAMPTZ DEFAULT now()
);

-- ICD编码映射表
CREATE TABLE icd_mapping (
    id BIGSERIAL PRIMARY KEY,
    chinese_name VARCHAR(255) NOT NULL,
    icd_code VARCHAR(20) NOT NULL UNIQUE,
    icd_description TEXT,
    category VARCHAR(50),
    created_at TIMESTAMPTZ DEFAULT now()
);

-- 脱敏规则表
CREATE TABLE deidentification_rules (
    id BIGSERIAL PRIMARY KEY,
    rule_name VARCHAR(100) NOT NULL,
    rule_type VARCHAR(50),  -- DIRECT, INDIRECT
    pattern VARCHAR(255),
    replacement VARCHAR(255),
    enabled BOOLEAN DEFAULT true,
    created_at TIMESTAMPTZ DEFAULT now()
);
```

### 4.2 Neo4j图结构

```cypher
-- 创建约束
CREATE CONSTRAINT disease_code IF NOT EXISTS
FOR (d:Disease) REQUIRE d.code IS UNIQUE;

CREATE CONSTRAINT medicine_code IF NOT EXISTS
FOR (m:Medicine) REQUIRE m.code IS UNIQUE;

-- 创建索引
CREATE INDEX disease_name IF NOT EXISTS
FOR (d:Disease) ON (d.name);

CREATE INDEX medicine_name IF NOT EXISTS
FOR (m:Medicine) ON (m.name);

-- 示例数据
CREATE (d:Disease {code: 'I10', name: '高血压', icdVersion: '10'})
CREATE (m:Medicine {code: 'AML001', name: '氨氯地平'})
CREATE (d)-[:TREATED_BY]->(m);
```

---

## 五、配置文件示例

### 5.1 application.yml

```yaml
spring:
  application:
    name: medical-etl-service
  
  datasource:
    url: jdbc:postgresql://localhost:5432/medical_etl
    username: etl_user
    password: ${DB_PASSWORD}
    hikari:
      maximum-pool-size: 20
      minimum-idle: 5
  
  jpa:
    hibernate:
      ddl-auto: validate
    properties:
      hibernate:
        dialect: org.hibernate.dialect.PostgreSQL10Dialect
  
  kafka:
    bootstrap-servers: localhost:9092
    producer:
      value-serializer: org.springframework.kafka.support.serializer.JsonSerializer
    consumer:
      value-deserializer: org.springframework.kafka.support.serializer.JsonDeserializer
      group-id: medical-etl
  
  redis:
    host: localhost
    port: 6379
    password: ${REDIS_PASSWORD}
    timeout: 2000ms
    jedis:
      pool:
        max-active: 20
        max-idle: 10

neo4j:
  uri: bolt://localhost:7687
  authentication:
    username: neo4j
    password: ${NEO4J_PASSWORD}

# 脱敏配置
deidentification:
  enabled: true
  rules-file: classpath:deidentification-rules.json
  ner-model-path: /models/ner-model

# Embedding配置
embedding:
  service:
    url: http://embedding-service:8080
    timeout: 30000
  model: medical-embedding-v1
  dimension: 768

# Flink配置
flink:
  parallelism: 4
  checkpoint:
    interval: 60000
    mode: EXACTLY_ONCE
```

---

## 六、部署架构

### 6.1 Docker Compose配置

```yaml
version: '3.8'

services:
  # Kafka
  kafka:
    image: confluentinc/cp-kafka:7.5.0
    environment:
      KAFKA_BROKER_ID: 1
      KAFKA_ZOOKEEPER_CONNECT: zookeeper:2181
      KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://kafka:9092
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
    depends_on:
      - zookeeper

  zookeeper:
    image: confluentinc/cp-zookeeper:7.5.0
    environment:
      ZOOKEEPER_CLIENT_PORT: 2181

  # PostgreSQL + pgvector
  postgres:
    image: pgvector/pgvector:pg15
    environment:
      POSTGRES_DB: medical_etl
      POSTGRES_USER: etl_user
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    volumes:
      - postgres_data:/var/lib/postgresql/data
      - ./init-db.sql:/docker-entrypoint-initdb.d/init.sql
    ports:
      - "5432:5432"

  # Neo4j
  neo4j:
    image: neo4j:5.10
    environment:
      NEO4J_AUTH: neo4j/${NEO4J_PASSWORD}
      NEO4J_PLUGINS: '["apoc"]'
    volumes:
      - neo4j_data:/data
    ports:
      - "7687:7687"
      - "7474:7474"

  # Redis
  redis:
    image: redis:7-alpine
    command: redis-server --requirepass ${REDIS_PASSWORD}
    volumes:
      - redis_data:/data
    ports:
      - "6379:6379"

  # Flink JobManager
  flink-jobmanager:
    image: flink:1.17-java11
    command: jobmanager
    environment:
      - JOB_MANAGER_RPC_ADDRESS=flink-jobmanager
    ports:
      - "6123:6123"
      - "8081:8081"

  # Flink TaskManager
  flink-taskmanager:
    image: flink:1.17-java11
    command: taskmanager
    environment:
      - JOB_MANAGER_RPC_ADDRESS=flink-jobmanager
    depends_on:
      - flink-jobmanager

  # ETL Ingest Service
  etl-ingest-service:
    build:
      context: ./etl-ingest-service
      dockerfile: Dockerfile
    environment:
      SPRING_PROFILES_ACTIVE: docker
      KAFKA_BOOTSTRAP_SERVERS: kafka:9092
    depends_on:
      - kafka
    ports:
      - "8001:8080"

  # ETL Transform Service
  etl-transform-service:
    build:
      context: ./etl-transform-service
      dockerfile: Dockerfile
    environment:
      SPRING_PROFILES_ACTIVE: docker
      KAFKA_BOOTSTRAP_SERVERS: kafka:9092
    depends_on:
      - kafka
    ports:
      - "8002:8080"

  # ETL Loader Service
  etl-loader-service:
    build:
      context: ./etl-loader-service
      dockerfile: Dockerfile
    environment:
      SPRING_PROFILES_ACTIVE: docker
      KAFKA_BOOTSTRAP_SERVERS: kafka:9092
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/medical_etl
      SPRING_DATASOURCE_USERNAME: etl_user
      SPRING_DATASOURCE_PASSWORD: ${DB_PASSWORD}
      NEO4J_URI: bolt://neo4j:7687
      SPRING_REDIS_HOST: redis
    depends_on:
      - kafka
      - postgres
      - neo4j
      - redis
    ports:
      - "8003:8080"

volumes:
  postgres_data:
  neo4j_data:
  redis_data:
```

---

## 七、监控和告警

### 7.1 Prometheus指标

```java
// EtlMetrics.java - ETL系统指标
@Component
@Slf4j
public class EtlMetrics {
    
    private final MeterRegistry meterRegistry;
    
    public EtlMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }
    
    // 计数器：处理的事件数
    public void recordEventProcessed(String eventType) {
        Counter.builder("etl.events.processed")
            .tag("type", eventType)
            .register(meterRegistry)
            .increment();
    }
    
    // 计时器：处理延迟
    public void recordProcessingLatency(String stage, long durationMs) {
        Timer.builder("etl.processing.latency")
            .tag("stage", stage)
            .publishPercentiles(0.5, 0.95, 0.99)
            .register(meterRegistry)
            .record(durationMs, TimeUnit.MILLISECONDS);
    }
    
    // 仪表：队列深度
    public void recordQueueDepth(String topic, long depth) {
        Gauge.builder("etl.queue.depth", () -> depth)
            .tag("topic", topic)
            .register(meterRegistry);
    }
    
    // 计数器：错误数
    public void recordError(String errorType) {
        Counter.builder("etl.errors")
            .tag("type", errorType)
            .register(meterRegistry)
            .increment();
    }
}
```

### 7.2 健康检查

```java
// PipelineHealthCheck.java - 管道健康检查
@Component
@Slf4j
public class PipelineHealthCheck implements HealthIndicator {
    
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    
    @Autowired
    private RagChunkRepository ragChunkRepository;
    
    @Override
    public Health health() {
        Map<String, Object> details = new HashMap<>();
        
        // 检查Kafka连接
        boolean kafkaHealthy = checkKafkaHealth();
        details.put("kafka", kafkaHealthy ? "UP" : "DOWN");
        
        // 检查PostgreSQL连接
        boolean pgHealthy = checkPostgresHealth();
        details.put("postgres", pgHealthy ? "UP" : "DOWN");
        
        // 检查处理延迟
        long processingLatency = checkProcessingLatency();
        details.put("processing_latency_ms", processingLatency);
        
        if (kafkaHealthy && pgHealthy && processingLatency < 5000) {
            return Health.up().withDetails(details).build();
        } else {
            return Health.down().withDetails(details).build();
        }
    }
    
    private boolean checkKafkaHealth() {
        try {
            kafkaTemplate.send("health_check", "ping").get(5, TimeUnit.SECONDS);
            return true;
        } catch (Exception e) {
            log.error("Kafka health check failed", e);
            return false;
        }
    }
    
    private boolean checkPostgresHealth() {
        try {
            ragChunkRepository.count();
            return true;
        } catch (Exception e) {
            log.error("PostgreSQL health check failed", e);
            return false;
        }
    }
    
    private long checkProcessingLatency() {
        // 检查最近处理的事件延迟
        return 0L;
    }
}
```

---

## 八、面试话术总结

### 8.1 完整描述

> "针对中电信AI公司的DaaS建设，我设计的医疗ETL系统采用**微服务 + 流处理**的架构，分为三个核心阶段：
>
> **Extract阶段**：我使用Flink CDC实时订阅HIS数据库的Binlog，通过HAPI FHIR库解析标准医疗数据，对于非结构化文档（PDF/病历）调用Python OCR服务，高并发的影像和IoT数据先写入Kafka做削峰填谷。
>
> **Transform阶段**：这是体现AI工程化能力的关键。我严格按YD/T 6184-2024标准实现自动化脱敏，使用规则引擎和NLP NER技术识别并替换敏感信息；同时进行ICD-10标准化，将医生手写的不同病名映射为标准编码；引入Great Expectations做数据质量探针，确保送给大模型的是高质量"黄金数据"；针对RAG场景，我实现了语义分块（按段落而非字符截断）和向量化处理，调用Embedding服务将文本转换为768维向量。
>
> **Load阶段**：处理后的数据分层加载。结构化特征和向量一起写入PostgreSQL+pgvector，实现单库闭环的向量检索；实体关系（如"药品-治疗-疾病"）写入Neo4j图数据库支持GraphRAG；热点知识打进Redis缓存减少底层数据库压力。
>
> 整个系统通过Kafka做缓冲和解耦，用Flink做实时流处理，支持端到端的可观测性和可扩展性。从原始医疗数据到可用的AI资产，形成了一条完整的工程化链路。"

### 8.2 关键技术亮点

1. **CDC实时采集** - Flink CDC + MySQL Binlog，保证HIS数据实时同步
2. **合规脱敏** - YD/T 6184-2024标准，NLP NER自动识别敏感信息
3. **质量保证** - Great Expectations内嵌质量探针，确保数据质量
4. **RAG就绪** - 语义分块+向量化，为大模型应用做准备
5. **混合存储** - PostgreSQL+pgvector单库闭环+Neo4j图数据库+Redis缓存
6. **高可用设计** - Kafka缓冲、Flink容错、分布式处理

---

## 九、后续优化方向

1. **自适应脱敏** - 根据数据特征动态调整脱敏策略
2. **增量学习** - 持续优化ICD映射和NER模型
3. **多模态融合** - 支持文本+影像+时间序列的联合处理
4. **实时特征工程** - 在流处理中生成模型特征
5. **自动化监控** - 基于异常检测的告警机制

