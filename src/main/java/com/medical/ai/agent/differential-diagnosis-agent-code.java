package com.medical.ai.agent.diagnosis;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * ==================== 数据模型 ====================
 */

/**
 * 患者基本信息（FHIR模型简化版）
 */
@Data @Builder
class PatientInfo implements Serializable {
    private String patientId;
    private String name;
    private int age;
    private String gender;
    private List<String> allergies;           // 过敏史
    private List<String> pastMedicalHistory;  // 既往病史
    private List<String> currentMedications;  // 当前用药
    private LocalDateTime lastVisit;
}

/**
 * 医学知识片段（来自RAG）
 */
@Data @Builder
class MedicalKnowledge implements Serializable {
    private String id;
    private String content;          // 知识内容
    private String source;           // 来源（如"UpToDate", "NEJM"）
    private String sourceUrl;        // 可溯源的链接
    private double relevanceScore;   // 相关度分数
    private LocalDateTime updatedAt;
}

/**
 * 诊断假设
 */
@Data @Builder
class DiagnosisHypothesis implements Serializable {
    private String diseaseCode;      // ICD-10编码
    private String diseaseName;      // 疾病名称
    private double confidenceScore;  // 置信度 (0-1)
    private List<String> supportingEvidence;   // 支持证据
    private List<String> excludingEvidence;    // 排除证据
    private List<String> evidenceSources;      // 证据来源链接
    private int rank;                // 排序
}

/**
 * 最终诊断报告
 */
@Data @Builder
class DiagnosisReport implements Serializable {
    private String reportId;
    private String patientId;
    private String initialPresentation;      // 初始表现
    private List<DiagnosisHypothesis> hypotheses;  // 鉴别诊断列表
    private String analysisProcess;          // 分析过程（用于可解释性）
    private String disclaimer;               // 免责声明
    private LocalDateTime generatedAt;
    private String agentVersion;
}

/**
 * ==================== 工具集实现 ====================
 */

/**
 * 患者数据服务（调用FHIR API）
 */
@Service @Slf4j
class PatientDataService {
    @Autowired private RestTemplate restTemplate;
    @Value("${fhir.server.url:http://localhost:8080/fhir}")
    private String fhirServerUrl;

    /**
     * 工具1：获取患者历史信息
     * 这是一个LangChain4j工具，Agent可以直接调用
     */
    @Tool(value = "get_patient_history", description = "获取指定患者的基本信息、过敏史和既往病史")
    public PatientInfo getPatientHistory(String patientId) {
        log.info("获取患者信息: patientId={}", patientId);
        try {
            // 调用FHIR API获取Patient资源
            String patientUrl = fhirServerUrl + "/Patient/" + patientId;
            Map<String, Object> patientData = restTemplate.getForObject(patientUrl, Map.class);
            
            // 调用FHIR API获取AllergyIntolerance资源
            String allergyUrl = fhirServerUrl + "/AllergyIntolerance?patient=" + patientId;
            Map<String, Object> allergyData = restTemplate.getForObject(allergyUrl, Map.class);
            
            // 调用FHIR API获取Condition资源（既往病史）
            String conditionUrl = fhirServerUrl + "/Condition?patient=" + patientId;
            Map<String, Object> conditionData = restTemplate.getForObject(conditionUrl, Map.class);
            
            // 调用FHIR API获取MedicationStatement资源（当前用药）
            String medUrl = fhirServerUrl + "/MedicationStatement?patient=" + patientId;
            Map<String, Object> medData = restTemplate.getForObject(medUrl, Map.class);
            
            // 解析并构建PatientInfo对象
            PatientInfo patient = PatientInfo.builder()
                .patientId(patientId)
                .name((String) ((Map) patientData.get("name")).get("text"))
                .age((int) patientData.get("birthDate"))
                .gender((String) patientData.get("gender"))
                .allergies(parseAllergies(allergyData))
                .pastMedicalHistory(parseConditions(conditionData))
                .currentMedications(parseMedications(medData))
                .lastVisit(LocalDateTime.now())
                .build();
            
            log.info("成功获取患者信息: patientId={}, allergies={}", patientId, patient.getAllergies());
            return patient;
        } catch (Exception e) {
            log.error("获取患者信息失败", e);
            return PatientInfo.builder().patientId(patientId).build();
        }
    }

    private List<String> parseAllergies(Map<String, Object> allergyData) {
        // 伪代码：从FHIR AllergyIntolerance资源中提取过敏信息
        return Arrays.asList("青霉素", "磺胺类");
    }

    private List<String> parseConditions(Map<String, Object> conditionData) {
        // 伪代码：从FHIR Condition资源中提取既往病史
        return Arrays.asList("高血压", "糖尿病");
    }

    private List<String> parseMedications(Map<String, Object> medData) {
        // 伪代码：从FHIR MedicationStatement资源中提取当前用药
        return Arrays.asList("阿司匹林", "美托洛尔");
    }
}

/**
 * 医学知识库服务（RAG）
 */
@Service @Slf4j
class MedicalKnowledgeService {
    @Autowired private JdbcTemplate jdbcTemplate;

    /**
     * 工具2：搜索医学知识库
     * 通过向量相似度搜索，从pgvector中检索相关的医学文献
     */
    @Tool(value = "search_medical_knowledge_base", description = "在医学知识库中搜索相关的文献、指南和诊断标准")
    public List<MedicalKnowledge> searchMedicalKnowledgeBase(String query) {
        log.info("搜索医学知识库: query={}", query);
        
        // 将查询文本转换为向量（调用Embedding模型）
        float[] queryEmbedding = generateEmbedding(query);
        
        // 在PostgreSQL + pgvector中进行向量相似度搜索
        String sql = """
            SELECT id, content, source, source_url, 
                   1 - (embedding <=> CAST(? AS vector)) as similarity
            FROM medical_knowledge
            WHERE 1 - (embedding <=> CAST(? AS vector)) > 0.7
            ORDER BY similarity DESC
            LIMIT 5
            """;
        
        try {
            List<MedicalKnowledge> results = jdbcTemplate.query(sql, 
                new Object[]{vectorToString(queryEmbedding), vectorToString(queryEmbedding)},
                (rs, rowNum) -> MedicalKnowledge.builder()
                    .id(rs.getString("id"))
                    .content(rs.getString("content"))
                    .source(rs.getString("source"))
                    .sourceUrl(rs.getString("source_url"))
                    .relevanceScore(rs.getDouble("similarity"))
                    .build());
            
            log.info("搜索到 {} 条相关知识", results.size());
            return results;
        } catch (Exception e) {
            log.error("知识库搜索失败", e);
            return new ArrayList<>();
        }
    }

    private float[] generateEmbedding(String text) {
        // 调用Embedding模型（如OpenAI的text-embedding-3-small）
        // 这里简化为返回一个随机向量
        float[] embedding = new float[768];
        Random random = new Random(text.hashCode());
        for (int i = 0; i < 768; i++) {
            embedding[i] = random.nextFloat();
        }
        return embedding;
    }

    private String vectorToString(float[] vector) {
        return "[" + Arrays.stream(vector).mapToObj(String::valueOf).collect(Collectors.joining(",")) + "]";
    }
}

/**
 * 知识图谱服务（Neo4j）
 */
@Service @Slf4j
class KnowledgeGraphService {
    @Autowired private RestTemplate restTemplate;
    @Value("${neo4j.bolt.url:bolt://localhost:7687}")
    private String neo4jUrl;

    /**
     * 工具3：查询实体关系
     * 从Neo4j中查询疾病的相关信息（症状、风险因素、并发症等）
     */
    @Tool(value = "lookup_entity_relations", description = "在知识图谱中查询疾病的相关症状、风险因素和并发症")
    public Map<String, List<String>> lookupEntityRelations(String entityName, String relationType) {
        log.info("查询实体关系: entity={}, type={}", entityName, relationType);
        
        // 构建Cypher查询语句
        String cypher = String.format("""
            MATCH (d:Disease {name: '%s'})-[r:%s]-(related)
            RETURN type(r) as relationship, collect(related.name) as items
            """, entityName, relationType);
        
        try {
            // 调用Neo4j REST API
            Map<String, Object> response = restTemplate.postForObject(
                neo4jUrl + "/db/data/transaction/commit",
                Map.of("statements", List.of(Map.of("statement", cypher))),
                Map.class
            );
            
            // 解析响应并构建结果
            Map<String, List<String>> result = new HashMap<>();
            // 伪代码：解析Neo4j响应
            result.put("symptoms", Arrays.asList("胸痛", "呼吸困难", "出汗"));
            result.put("risk_factors", Arrays.asList("高血压", "糖尿病", "吸烟"));
            result.put("complications", Arrays.asList("心律不齐", "心力衰竭"));
            
            log.info("查询到 {} 种关系", result.size());
            return result;
        } catch (Exception e) {
            log.error("知识图谱查询失败", e);
            return new HashMap<>();
        }
    }
}

/**
 * 澄清问题生成服务
 */
@Service @Slf4j
class ClarificationService {
    @Autowired private ChatLanguageModel chatModel;

    /**
     * 工具4：生成澄清问题
     * 根据已有症状，生成需要进一步澄清的问题列表
     */
    @Tool(value = "ask_clarifying_questions", description = "根据当前症状，生成需要进一步澄清的问题列表")
    public List<String> askClarifyingQuestions(List<String> currentSymptoms) {
        log.info("生成澄清问题: symptoms={}", currentSymptoms);
        
        String prompt = String.format("""
            患者当前症状：%s
            
            作为一个临床诊断助手，请根据上述症状，生成5-7个需要进一步澄清的关键问题。
            这些问题应该能帮助缩小鉴别诊断的范围。
            
            请以JSON数组格式返回，每个问题作为一个字符串。
            """, String.join(", ", currentSymptoms));
        
        try {
            String response = chatModel.generate(prompt);
            // 解析JSON响应并提取问题列表
            List<String> questions = parseJsonArray(response);
            log.info("生成了 {} 个澄清问题", questions.size());
            return questions;
        } catch (Exception e) {
            log.error("澄清问题生成失败", e);
            return Arrays.asList(
                "疼痛的性质是什么（锐痛、压榨性、酸痛）？",
                "疼痛是否向其他部位放射？",
                "是否伴有其他症状（呼吸困难、恶心、出汗）？",
                "症状何时开始，持续多长时间？",
                "之前是否有过类似的发作？"
            );
        }
    }

    private List<String> parseJsonArray(String json) {
        // 简化的JSON解析
        return Arrays.asList(json.split(","));
    }
}

/**
 * 诊断综合分析服务
 */
@Service @Slf4j
class DiagnosisSynthesisService {
    @Autowired private ChatLanguageModel chatModel;

    /**
     * 综合分析和排序诊断假设
     */
    public List<DiagnosisHypothesis> synthesizeAndRankDiagnoses(
            String patientPresentation,
            List<DiagnosisHypothesis> initialHypotheses,
            Map<String, Object> collectedEvidence) {
        
        log.info("综合分析诊断: hypotheses={}", initialHypotheses.size());
        
        // 构建一个详细的分析提示词
        String analysisPrompt = buildAnalysisPrompt(patientPresentation, initialHypotheses, collectedEvidence);
        
        try {
            // 调用LLM进行综合分析
            String response = chatModel.generate(analysisPrompt);
            
            // 解析LLM的响应，更新诊断假设的排序和置信度
            List<DiagnosisHypothesis> rankedHypotheses = parseRankedDiagnoses(response, initialHypotheses);
            
            log.info("诊断排序完成");
            return rankedHypotheses;
        } catch (Exception e) {
            log.error("诊断综合分析失败", e);
            return initialHypotheses;
        }
    }

    private String buildAnalysisPrompt(String presentation, List<DiagnosisHypothesis> hypotheses, Map<String, Object> evidence) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("患者表现：").append(presentation).append("\n\n");
        prompt.append("初步诊断假设：\n");
        for (DiagnosisHypothesis h : hypotheses) {
            prompt.append("- ").append(h.getDiseaseName()).append(" (").append(h.getDiseaseCode()).append(")\n");
        }
        prompt.append("\n收集到的证据：\n");
        prompt.append(evidence.toString());
        prompt.append("\n\n请根据患者表现和收集到的证据，对上述诊断假设进行排序，并给出每个诊断的置信度评分（0-100）。");
        return prompt.toString();
    }

    private List<DiagnosisHypothesis> parseRankedDiagnoses(String response, List<DiagnosisHypothesis> hypotheses) {
        // 伪代码：解析LLM的响应，更新排序和置信度
        hypotheses.sort((h1, h2) -> Double.compare(h2.getConfidenceScore(), h1.getConfidenceScore()));
        for (int i = 0; i < hypotheses.size(); i++) {
            hypotheses.get(i).setRank(i + 1);
        }
        return hypotheses;
    }
}

/**
 * ==================== Agent主服务 ====================
 */

/**
 * 鉴别诊断Agent接口
 * LangChain4j会根据这个接口自动生成Agent的实现
 */
interface DifferentialDiagnosisAgent {
    /**
     * 主要的Agent方法
     * LangChain4j会自动将其转换为一个能够调用工具的Agent
     */
    String performDifferentialDiagnosis(String patientId, String initialPresentation);
}

/**
 * Agent的具体实现和编排
 */
@Service @Slf4j
class DifferentialDiagnosisAgentService {
    
    @Autowired private PatientDataService patientDataService;
    @Autowired private MedicalKnowledgeService medicalKnowledgeService;
    @Autowired private KnowledgeGraphService knowledgeGraphService;
    @Autowired private ClarificationService clarificationService;
    @Autowired private DiagnosisSynthesisService diagnosisSynthesisService;
    @Autowired private ChatLanguageModel chatLanguageModel;
    @Autowired private RedisTemplate<String, String> redisTemplate;
    
    private DifferentialDiagnosisAgent agent;

    @PostConstruct
    public void initializeAgent() {
        // 使用LangChain4j的AiServices构建Agent
        this.agent = AiServices.builder(DifferentialDiagnosisAgent.class)
            .chatLanguageModel(chatLanguageModel)
            .chatMemory(new MessageWindowChatMemory(10))  // 保留最近10条消息
            .tools(
                patientDataService,
                medicalKnowledgeService,
                knowledgeGraphService,
                clarificationService
            )
            .build();
        
        log.info("鉴别诊断Agent已初始化");
    }

    /**
     * 执行鉴别诊断的主方法
     */
    public DiagnosisReport performDiagnosis(String patientId, String initialPresentation) {
        log.info("开始鉴别诊断: patientId={}, presentation={}", patientId, initialPresentation);
        
        try {
            // 第一步：获取患者历史信息
            PatientInfo patient = patientDataService.getPatientHistory(patientId);
            
            // 第二步：生成初步诊断假设
            List<DiagnosisHypothesis> initialHypotheses = generateInitialHypotheses(initialPresentation);
            
            // 第三步：为每个假设收集证据
            Map<String, Object> collectedEvidence = new HashMap<>();
            for (DiagnosisHypothesis hypothesis : initialHypotheses) {
                // 搜索医学知识库
                List<MedicalKnowledge> knowledgeResults = 
                    medicalKnowledgeService.searchMedicalKnowledgeBase(hypothesis.getDiseaseName());
                
                // 查询知识图谱
                Map<String, List<String>> graphResults = 
                    knowledgeGraphService.lookupEntityRelations(hypothesis.getDiseaseName(), "HAS_SYMPTOM");
                
                collectedEvidence.put(hypothesis.getDiseaseName(), Map.of(
                    "knowledge", knowledgeResults,
                    "graph", graphResults
                ));
            }
            
            // 第四步：综合分析和排序
            List<DiagnosisHypothesis> rankedHypotheses = 
                diagnosisSynthesisService.synthesizeAndRankDiagnoses(
                    initialPresentation, 
                    initialHypotheses, 
                    collectedEvidence
                );
            
            // 第五步：生成最终报告
            DiagnosisReport report = DiagnosisReport.builder()
                .reportId(UUID.randomUUID().toString())
                .patientId(patientId)
                .initialPresentation(initialPresentation)
                .hypotheses(rankedHypotheses)
                .analysisProcess(buildAnalysisProcessDescription(rankedHypotheses))
                .disclaimer("本报告仅供临床参考，最终诊断由执业医师确认。")
                .generatedAt(LocalDateTime.now())
                .agentVersion("1.0.0")
                .build();
            
            log.info("鉴别诊断完成: reportId={}", report.getReportId());
            
            // 缓存报告
            redisTemplate.opsForValue().set(
                "diagnosis_report:" + report.getReportId(),
                report.toString(),
                java.time.Duration.ofHours(24)
            );
            
            return report;
        } catch (Exception e) {
            log.error("鉴别诊断过程中发生错误", e);
            throw new RuntimeException("诊断失败: " + e.getMessage());
        }
    }

    private List<DiagnosisHypothesis> generateInitialHypotheses(String presentation) {
        // 伪代码：根据初始表现生成初步诊断假设
        return Arrays.asList(
            DiagnosisHypothesis.builder()
                .diseaseCode("I21")
                .diseaseName("急性心肌梗死")
                .confidenceScore(0.85)
                .supportingEvidence(Arrays.asList("压榨性胸痛", "向肩部放射", "大汗"))
                .excludingEvidence(new ArrayList<>())
                .build(),
            DiagnosisHypothesis.builder()
                .diseaseCode("I26")
                .diseaseName("肺栓塞")
                .confidenceScore(0.65)
                .supportingEvidence(Arrays.asList("急性胸痛", "呼吸困难"))
                .excludingEvidence(new ArrayList<>())
                .build(),
            DiagnosisHypothesis.builder()
                .diseaseCode("I71")
                .diseaseName("主动脉夹层")
                .confidenceScore(0.55)
                .supportingEvidence(Arrays.asList("突发胸痛", "向背部放射"))
                .excludingEvidence(new ArrayList<>())
                .build()
        );
    }

    private String buildAnalysisProcessDescription(List<DiagnosisHypothesis> hypotheses) {
        StringBuilder sb = new StringBuilder();
        sb.append("鉴别诊断分析过程：\n");
        for (DiagnosisHypothesis h : hypotheses) {
            sb.append(String.format("- %s (置信度: %.0f%%)\n", h.getDiseaseName(), h.getConfidenceScore() * 100));
        }
        return sb.toString();
    }
}

/**
 * ==================== REST API 接口 ====================
 */

@RestController
@RequestMapping("/api/v1/diagnosis")
@Slf4j
class DiagnosisController {
    
    @Autowired private DifferentialDiagnosisAgentService agentService;

    @PostMapping("/differential")
    public Map<String, Object> performDifferentialDiagnosis(
            @RequestParam String patientId,
            @RequestBody Map<String, String> request) {
        
        String initialPresentation = request.get("presentation");
        
        try {
            DiagnosisReport report = agentService.performDiagnosis(patientId, initialPresentation);
            return Map.of(
                "status", "success",
                "reportId", report.getReportId(),
                "hypotheses", report.getHypotheses(),
                "disclaimer", report.getDisclaimer()
            );
        } catch (Exception e) {
            log.error("诊断请求失败", e);
            return Map.of(
                "status", "error",
                "message", e.getMessage()
            );
        }
    }
}

/**
 * ==================== 配置 ====================
 */

@Configuration
class AgentConfiguration {
    
    @Bean
    public ChatLanguageModel chatLanguageModel() {
        // 配置OpenAI GPT-4模型
        return OpenAiChatModel.builder()
            .apiKey(System.getenv("OPENAI_API_KEY"))
            .modelName("gpt-4")
            .temperature(0.3)  // 降低温度，增加确定性
            .build();
    }
    
    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
