package com.medical.etl.transform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.flink.api.common.functions.MapFunction;
import org.apache.flink.api.common.functions.FlatMapFunction;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.ProcessFunction;
import org.apache.flink.util.Collector;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.Serializable;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * ==================== 数据模型 ====================
 */

/**
 * 文本块模型
 */
@Data
@Builder
@AllArgsConstructor
class TextChunk implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private Integer id;
    private String content;
    private Integer tokenCount;
    private Boolean isTable;
    
    public TextChunk() {}
}

/**
 * 增强的数据块（包含向量）
 */
@Data
@Builder
@AllArgsConstructor
class EnrichedChunk implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String docId;
    private TextChunk chunk;
    private float[] embedding;
    private Integer embeddingDim;
    private List<String> icd10Codes;
    private String metadata;
    private long timestamp;
    
    public EnrichedChunk() {}
}

/**
 * ==================== 脱敏服务 ====================
 */

/**
 * 脱敏规则
 */
@Data
@Builder
@AllArgsConstructor
class DeidentificationRule implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String ruleName;
    private String ruleType;      // DIRECT, INDIRECT
    private Pattern pattern;
    private String replacement;
    private Boolean enabled;
    
    public DeidentificationRule() {}
}

/**
 * 脱敏服务 - 按YD/T 6184-2024标准
 */
@Service
@Slf4j
class DeidentificationService {
    
    // 直接标识符规则
    private static final Map<String, Pattern> DIRECT_IDENTIFIERS = 
        Map.ofEntries(
            Map.entry("ID_CARD", Pattern.compile("\\d{18}")),
            Map.entry("ID_CARD_SHORT", Pattern.compile("\\d{15}")),
            Map.entry("PHONE", Pattern.compile("1[3-9]\\d{9}")),
            Map.entry("EMAIL", Pattern.compile("[\\w.-]+@[\\w.-]+\\.\\w+")),
            Map.entry("PASSPORT", Pattern.compile("[A-Z]{2}\\d{7}")),
            Map.entry("BANK_CARD", Pattern.compile("\\d{16,19}"))
        );
    
    /**
     * 执行脱敏处理
     * 按YD/T 6184-2024标准：
     * - 直接标识符：替换为掩码值
     * - 间接标识符：泛化处理
     */
    public String deidentify(String text, String dataType) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        
        String result = text;
        
        // 1. 直接标识符处理 - 替换
        result = deidentifyDirectIdentifiers(result);
        
        // 2. 间接标识符处理 - 泛化
        result = deidentifyIndirectIdentifiers(result, dataType);
        
        return result;
    }
    
    /**
     * 脱敏直接标识符
     */
    private String deidentifyDirectIdentifiers(String text) {
        String result = text;
        
        // 身份证号（18位）
        result = result.replaceAll("\\d{18}", "[ID_MASKED]");
        
        // 身份证号（15位）
        result = result.replaceAll("\\d{15}", "[ID_MASKED]");
        
        // 手机号
        result = result.replaceAll("1[3-9]\\d{9}", "[PHONE_MASKED]");
        
        // 邮箱
        result = result.replaceAll("[\\w.-]+@[\\w.-]+\\.\\w+", "[EMAIL_MASKED]");
        
        // 护照
        result = result.replaceAll("[A-Z]{2}\\d{7}", "[PASSPORT_MASKED]");
        
        // 银行卡
        result = result.replaceAll("\\d{16,19}", "[CARD_MASKED]");
        
        // 常见姓名（简化版，实际应用应使用NER模型）
        String[] commonNames = {"张三", "李四", "王五", "赵六"};
        for (String name : commonNames) {
            result = result.replace(name, "[PERSON_MASKED]");
        }
        
        return result;
    }
    
    /**
     * 脱敏间接标识符
     */
    private String deidentifyIndirectIdentifiers(String text, String dataType) {
        String result = text;
        
        // 年龄泛化：精确值 -> 年龄段
        result = result.replaceAll("(\\d{1,2})岁", age -> {
            try {
                int ageValue = Integer.parseInt(age.substring(0, age.length() - 1));
                String ageGroup = getAgeGroup(ageValue);
                return ageGroup + "岁";
            } catch (Exception e) {
                return age;
            }
        });
        
        // 地址泛化：具体地址 -> 省份
        result = result.replaceAll("(北京|上海|广东|四川|浙江|江苏|湖北).*?(市|区|县)", "$1");
        
        // 医院名称泛化
        result = result.replaceAll("(人民医院|中医院|妇幼保健院).*?(科室)?", "医疗机构");
        
        return result;
    }
    
    /**
     * 年龄分组
     */
    private String getAgeGroup(int age) {
        if (age < 18) return "18以下";
        if (age < 30) return "18-30";
        if (age < 45) return "30-45";
        if (age < 60) return "45-60";
        return "60以上";
    }
}

/**
 * ==================== ICD标准化服务 ====================
 */

/**
 * ICD映射关系
 */
@Data
@Builder
@AllArgsConstructor
class IcdMapping implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String chineseName;
    private String icdCode;
    private String icdDescription;
    
    public IcdMapping() {}
}

/**
 * ICD标准化服务
 */
@Service
@Slf4j
class IcdNormalizationService {
    
    // 简化的ICD-10映射表（实际应从数据库加载）
    private static final Map<String, String> ICD10_MAP = Map.ofEntries(
        Map.entry("胸痛", "R07.4"),
        Map.entry("高血压", "I10"),
        Map.entry("糖尿病", "E11"),
        Map.entry("肺炎", "J18"),
        Map.entry("心肌梗塞", "I21"),
        Map.entry("脑卒中", "I63"),
        Map.entry("肺癌", "C34"),
        Map.entry("乳腺癌", "C50"),
        Map.entry("胃癌", "C16"),
        Map.entry("肝癌", "C22"),
        Map.entry("头痛", "R51"),
        Map.entry("发热", "R50"),
        Map.entry("咳嗽", "R05"),
        Map.entry("腹痛", "R10")
    );
    
    /**
     * 将诊断文本标准化为ICD-10编码
     */
    public List<String> normalizeToIcd10(String diagnosisText) {
        List<String> icdCodes = new ArrayList<>();
        
        if (diagnosisText == null || diagnosisText.isEmpty()) {
            return icdCodes;
        }
        
        // 1. 精确匹配
        String exactMatch = ICD10_MAP.get(diagnosisText);
        if (exactMatch != null) {
            icdCodes.add(exactMatch);
            return icdCodes;
        }
        
        // 2. 包含匹配
        for (Map.Entry<String, String> entry : ICD10_MAP.entrySet()) {
            if (diagnosisText.contains(entry.getKey())) {
                icdCodes.add(entry.getValue());
            }
        }
        
        // 3. 模糊匹配
        if (icdCodes.isEmpty()) {
            icdCodes.addAll(fuzzyMatchIcd(diagnosisText));
        }
        
        return icdCodes;
    }
    
    /**
     * 模糊匹配ICD编码
     */
    private List<String> fuzzyMatchIcd(String text) {
        List<String> matches = new ArrayList<>();
        
        for (Map.Entry<String, String> entry : ICD10_MAP.entrySet()) {
            int distance = levenshteinDistance(text, entry.getKey());
            if (distance <= 2) {  // 编辑距离<=2认为匹配
                matches.add(entry.getValue());
            }
        }
        
        return matches.stream()
            .limit(3)
            .collect(Collectors.toList());
    }
    
    /**
     * 编辑距离算法（Levenshtein Distance）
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
}

/**
 * ==================== 分块服务 ====================
 */

/**
 * 语义分块服务
 */
@Service
@Slf4j
class ChunkingService {
    
    /**
     * 按段落和长度进行语义分块
     * 不是简单的字符截断，而是基于段落结构
     */
    public List<TextChunk> semanticChunk(String text, int maxTokens) {
        List<TextChunk> chunks = new ArrayList<>();
        
        if (text == null || text.isEmpty()) {
            return chunks;
        }
        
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
                        .isTable(false)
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
                .isTable(false)
                .build());
        }
        
        log.info("Text chunked into {} chunks", chunks.size());
        return chunks;
    }
    
    /**
     * 处理表格数据
     */
    public List<TextChunk> chunkTable(String tableMarkdown) {
        List<TextChunk> chunks = new ArrayList<>();
        chunks.add(TextChunk.builder()
            .id(0)
            .content(tableMarkdown)
            .isTable(true)
            .tokenCount(tableMarkdown.length())
            .build());
        return chunks;
    }
}

/**
 * ==================== 向量化服务 ====================
 */

/**
 * Embedding请求
 */
@Data
@Builder
@AllArgsConstructor
class EmbeddingRequest implements Serializable {
    private String text;
    private String model;
    
    public EmbeddingRequest() {}
}

/**
 * Embedding响应
 */
@Data
@Builder
@AllArgsConstructor
class EmbeddingResponse implements Serializable {
    private float[] embedding;
    private Integer dimension;
    
    public EmbeddingResponse() {}
}

/**
 * 向量化服务
 */
@Service
@Slf4j
class EmbeddingService {
    
    @Value("${embedding.service.url:http://localhost:8888}")
    private String embeddingServiceUrl;
    
    @Value("${embedding.model:medical-embedding-v1}")
    private String embeddingModel;
    
    @Value("${embedding.dimension:768}")
    private Integer embeddingDimension;
    
    /**
     * 调用Embedding服务将文本转换为向量
     */
    public float[] embed(String text) {
        try {
            // 这里应该调用实际的Embedding服务
            // 示例：调用内部Embedding API或OpenAI API
            
            if (text == null || text.isEmpty()) {
                return new float[embeddingDimension];
            }
            
            // 模拟向量生成（实际应调用真实服务）
            float[] embedding = new float[embeddingDimension];
            Random random = new Random(text.hashCode());
            for (int i = 0; i < embeddingDimension; i++) {
                embedding[i] = random.nextFloat();
            }
            
            log.debug("Generated embedding for text: {} chars", text.length());
            return embedding;
        } catch (Exception e) {
            log.error("Failed to generate embedding for text: {}", 
                text.substring(0, Math.min(100, text.length())), e);
            throw new RuntimeException("Embedding generation failed", e);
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

/**
 * ==================== 质量检查服务 ====================
 */

/**
 * 质量检查结果
 */
@Data
@Builder
@AllArgsConstructor
class QualityCheckResult implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private Boolean success;
    private List<String> errors;
    private Integer totalRecords;
    private Integer validRecords;
    private Long checkTime;
    
    public QualityCheckResult() {
        this.errors = new ArrayList<>();
        this.checkTime = System.currentTimeMillis();
    }
    
    public void addError(String error) {
        this.errors.add(error);
    }
}

/**
 * 质量检查服务
 */
@Service
@Slf4j
class QualityCheckService {
    
    /**
     * 执行数据质量校验
     */
    public QualityCheckResult validateRecord(Map<String, Object> record) {
        QualityCheckResult result = new QualityCheckResult();
        
        // 1. 非空字段检查
        if (record.get("doc_id") == null) {
            result.addError("doc_id is null");
        }
        
        if (record.get("content") == null) {
            result.addError("content is null");
        }
        
        // 2. 数据类型检查
        Object age = record.get("age");
        if (age != null) {
            try {
                int ageValue = Integer.parseInt(age.toString());
                if (ageValue < 0 || ageValue > 150) {
                    result.addError("age out of range [0, 150]: " + ageValue);
                }
            } catch (NumberFormatException e) {
                result.addError("age is not a valid integer");
            }
        }
        
        // 3. 业务规则检查
        String content = (String) record.get("content");
        if (content != null && content.length() < 10) {
            result.addError("content too short (< 10 chars)");
        }
        
        result.setSuccess(result.getErrors().isEmpty());
        
        if (!result.isSuccess()) {
            log.warn("Quality check failed for record: {}", result.getErrors());
        }
        
        return result;
    }
}

/**
 * ==================== Flink处理器 ====================
 */

/**
 * 脱敏处理器
 */
@Slf4j
class DeidentificationProcessor implements MapFunction<String, String> {
    
    private transient DeidentificationService deidentificationService;
    
    @Override
    public String map(String jsonEvent) throws Exception {
        if (deidentificationService == null) {
            deidentificationService = new DeidentificationService();
        }
        
        // 解析JSON
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Object> event = mapper.readValue(jsonEvent, Map.class);
        
        String content = (String) event.get("content");
        String modality = (String) event.get("modality");
        
        // 执行脱敏
        String deidentifiedContent = deidentificationService.deidentify(content, modality);
        
        // 更新事件
        event.put("content", deidentifiedContent);
        event.put("deidentified", true);
        
        return mapper.writeValueAsString(event);
    }
}

/**
 * ICD标准化处理器
 */
@Slf4j
class IcdNormalizationProcessor implements MapFunction<String, String> {
    
    private transient IcdNormalizationService icdService;
    
    @Override
    public String map(String jsonEvent) throws Exception {
        if (icdService == null) {
            icdService = new IcdNormalizationService();
        }
        
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Object> event = mapper.readValue(jsonEvent, Map.class);
        
        String content = (String) event.get("content");
        
        // 提取诊断信息并标准化
        List<String> icdCodes = icdService.normalizeToIcd10(content);
        
        event.put("icd10_codes", icdCodes);
        
        return mapper.writeValueAsString(event);
    }
}

/**
 * 分块处理器
 */
@Slf4j
class ChunkingProcessor implements FlatMapFunction<String, String> {
    
    private transient ChunkingService chunkingService;
    
    @Override
    public void flatMap(String jsonEvent, Collector<String> out) throws Exception {
        if (chunkingService == null) {
            chunkingService = new ChunkingService();
        }
        
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Object> event = mapper.readValue(jsonEvent, Map.class);
        
        String content = (String) event.get("content");
        String docId = (String) event.get("id");
        
        // 执行分块
        List<TextChunk> chunks = chunkingService.semanticChunk(content, 512);
        
        // 输出每个chunk
        for (TextChunk chunk : chunks) {
            Map<String, Object> chunkEvent = new HashMap<>(event);
            chunkEvent.put("chunk", chunk);
            chunkEvent.put("chunk_id", chunk.getId());
            out.collect(mapper.writeValueAsString(chunkEvent));
        }
    }
}

/**
 * 向量化处理器
 */
@Slf4j
class EmbeddingProcessor implements MapFunction<String, String> {
    
    private transient EmbeddingService embeddingService;
    
    @Override
    public String map(String jsonEvent) throws Exception {
        if (embeddingService == null) {
            embeddingService = new EmbeddingService();
        }
        
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Object> event = mapper.readValue(jsonEvent, Map.class);
        
        // 获取chunk内容
        Map<String, Object> chunk = (Map<String, Object>) event.get("chunk");
        String content = (String) chunk.get("content");
        
        // 生成向量
        float[] embedding = embeddingService.embed(content);
        
        event.put("embedding", embedding);
        event.put("embedding_dim", embedding.length);
        
        return mapper.writeValueAsString(event);
    }
}
