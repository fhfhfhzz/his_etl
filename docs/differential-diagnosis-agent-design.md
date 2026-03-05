> 本文档为您提供一个完整的、可直接用于面试讲解的“鉴别诊断AI Agent”设计方案，包括详细的工作流程、技术栈实现和完整的代码示例。

# 鉴别诊断AI Agent - 完整设计方案

## 一、核心设计理念：构建医生的“智能副驾”

在设计这个Agent时，我们的首要原则是将其定位为医生的“智能副驾”（Copilot），而非“自动驾驶”（Autopilot）。这意味着Agent的核心任务是**增强（Augment）**而非**替代（Replace）**医生的决策过程。它必须做到：

- **信息全面**：快速整合分散在病历、文献、知识库中的海量信息。
- **过程透明**：每一步推理和每一个证据都必须清晰可查，有据可循。
- **交互自然**：能通过自然语言与医生进行高效的多轮对话。
- **安全可控**：设有严格的“护栏”，绝不提供未经证实的、或超越其能力范围的结论。

## 二、Agent工作流程：五步法ReAct循环

Agent的工作流程遵循一个经过精心设计的、包含五个核心阶段的ReAct（Reason + Act）循环。这个流程确保了诊断过程的严谨性和逻辑性。

```mermaid
graph TD
    A[1. 症状解析与澄清] --> B(2. 初步假设生成);
    B --> C{3. 多源证据收集};
    C --> D[4. 综合分析与排序];
    D --> E(5. 生成可溯源报告);

    subgraph "ReAct循环核心"
        C
    end

    subgraph "知识与数据源"
        direction LR
        F[fa:fa-book 向量知识库<br>(文献/指南)]
        G[fa:fa-database 结构化数据库<br>(患者EMR/FHIR)]
        H[fa:fa-sitemap 图数据库<br>(药品/疾病关系)]
    end

    F --> C;
    G --> C;
    H --> C;

    classDef default fill:#f9f9f9,stroke:#333,stroke-width:2px;
    classDef core fill:#dae8fc,stroke:#6c8ebf,stroke-width:2px;
    classDef sources fill:#d5e8d4,stroke:#82b366,stroke-width:2px;

    class C core;
    class F,G,H sources;
```

### 工作流程详解：

1.  **阶段一：症状解析与澄清 (Symptom Parsing & Clarification)**
    -   **输入**: 医生输入的初步信息，如“患者，男，45岁，突发胸痛3小时”。
    -   **Agent思考**: “信息不足。胸痛的性质、位置、有无放射痛、伴随症状等关键信息缺失，无法进行有效鉴别。”
    -   **Agent行动**: 调用`ask_clarifying_questions`工具，生成一系列针对性的问题清单，如：“疼痛是锐痛还是压榨性疼痛？是否向左肩或背部放射？是否伴有呼吸困难、出汗或恶心？”

2.  **阶段二：初步假设生成 (Hypothesis Generation)**
    -   **输入**: 医生补充的详细信息。
    -   **Agent思考**: “根据‘45岁男性、急性压榨性胸痛、向左肩放射、伴大汗’等特征，我需要生成一个初步的鉴别诊断列表。高风险疾病应优先考虑。”
    -   **Agent行动**: 调用`generate_initial_hypotheses`工具（内部调用LLM），生成一个包含3-5个最可能诊断的列表，例如：[“急性心肌梗死”, “肺栓塞”, “主动脉夹层”, “急性心包炎”]。

3.  **阶段三：多源证据收集 (Multi-source Evidence Gathering)**
    -   这是最核心的循环阶段。Agent会遍历每一个初步假设，为其寻找支持和排除的证据。
    -   **Agent思考**: “现在，我需要验证‘急性心肌梗死’这个假设。我应该检查患者的个人病史（有无高血压、糖尿病），并查找最新的心梗诊断指南。”
    -   **Agent行动 (并行或串行)**:
        -   调用`get_patient_history(patient_id)`工具，从FHIR服务器获取患者的过往病史、用药史和过敏史。
        -   调用`search_medical_knowledge_base(query="急性心肌梗死的诊断标准")`RAG工具，从向量化的医学文献/指南中检索相关证据。
        -   调用`lookup_entity_relations(entity="心肌梗死")`图数据库工具，查找与其相关的风险因素或并发症。
    -   **Agent观察**: 收集到所有工具返回的结果，并对下一个假设重复此过程。

4.  **阶段四：综合分析与排序 (Synthesis & Ranking)**
    -   **Agent思考**: “所有证据已收集完毕。我需要对这些信息进行整理，比较每个诊断假设与患者临床表现及检查结果的匹配程度，并进行排序。”
    -   **Agent行动**: 调用`synthesize_and_rank_diagnoses`工具，将所有证据喂给LLM，进行一次复杂的综合分析，并输出一个结构化的、包含排序和置信度的结果。

5.  **阶段五：生成可溯源报告 (Generating a Traceable Report)**
    -   **Agent思考**: “任务即将完成。我需要将最终结果以清晰、专业、且完全可溯源的方式呈现给医生。”
    -   **Agent行动**: 生成一份Markdown格式的报告，其中包含一个鉴别诊断表格，并为**每一条证据**附上明确的**来源链接**（如文献ID、EMR记录时间点、知识图谱节点ID）。

## 三、技术架构与选型

我们将使用Java生态中的主流AI框架和库来构建这个Agent，确保其企业级的稳定性和可维护性。

| 组件 | 技术选型 | 核心职责 |
| :--- | :--- | :--- |
| **核心框架** | **LangChain4j** | 提供Agent、Chains、Tools等核心抽象，粘合所有组件。 |
| **大语言模型** | **OpenAI GPT-4 / Gemini** | 作为Agent的“大脑”，负责推理、决策和生成。 |
| **向量知识库** | **PostgreSQL + pgvector** | 存储和检索医学文献、临床指南等非结构化知识。 |
| **患者数据服务** | **HAPI FHIR Server** | 提供标准的、RESTful的患者电子病历（EMR）访问接口。 |
| **实体关系库** | **Neo4j** | 存储疾病、药品、基因之间的复杂关系，用于深度查询。 |
| **服务编排** | **Spring Boot 3** | 将Agent封装为可部署的微服务，提供REST API接口。 |

### Agent工具集 (Tools) 设计

这是Agent能力的具体体现。我们将为Agent提供以下几个精心设计的Java方法作为工具：

-   `get_patient_history(String patientId)`: 通过调用FHIR API，获取指定患者的个人信息、过敏史、既往病史等。
-   `search_medical_knowledge_base(String query)`: 连接到pgvector，执行向量相似度搜索，召回最相关的医学文献片段。
-   `lookup_entity_relations(String entityName, String relationType)`: 查询Neo4j图数据库，获取与某个实体（如疾病）相关的其他实体（如典型症状、治疗药物）。
-   `ask_clarifying_questions(List<String> currentSymptoms)`: 这是一个特殊的工具，它不调用外部API，而是调用LLM自身，根据已有症状生成需要进一步澄清的问题列表。

## 四、安全、伦理与“护栏”设计

对于医疗Agent，安全是第一原则。我们将实施三层护栏机制：

1.  **输入护栏**: 对用户输入进行预处理，过滤掉不相关的、或带有恶意引导的提示。
2.  **逻辑护栏**: 在Agent的系统提示词（System Prompt）中，以最严格的语言设定其角色和禁令。例如：
    > “你是一个专业的临床诊断辅助AI。你的任务是根据医生提供的信息，整合多源知识，提供一个带有证据和来源的鉴别诊断列表。**你绝不能直接给出最终诊断，也绝不能推荐具体的治疗方案。** 你的所有输出都必须以‘仅供临床参考’作为结尾。”
3.  **输出护栏**: 在Agent生成最终报告后，会有一个独立的校验模块（`Output Validator`）来检查其内容。该模块会：
    -   **检查禁令词**: 确保报告中不包含“确诊为”、“建议使用XX药物”等绝对性或指导性词汇。
    -   **检查溯源链接**: 确保报告中的每一条关键信息都有对应的来源引用。
    -   **检查一致性**: 检查报告内容与患者的过敏史等关键信息是否存在冲突。

    如果校验失败，将不会返回Agent的原始输出，而是返回一个安全的、预设的提示信息。

---

接下来，我将为您提供这个Agent的完整Java代码实现。


---

## 五、完整Java代码实现

以下是使用**LangChain4j**和**Spring Boot**构建此鉴别诊断Agent的完整代码。代码结构清晰地展示了数据模型、工具集、Agent服务和REST API的实现。

```java
// differential-diagnosis-agent-code.java

package com.medical.ai.agent.diagnosis;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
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

@Data @Builder
class PatientInfo implements Serializable {
    private String patientId; private String name; private int age; private String gender;
    private List<String> allergies; private List<String> pastMedicalHistory; private List<String> currentMedications;
}

@Data @Builder
class MedicalKnowledge implements Serializable {
    private String id; private String content; private String source; private String sourceUrl; private double relevanceScore;
}

@Data @Builder
class DiagnosisHypothesis implements Serializable {
    private String diseaseCode; private String diseaseName; private double confidenceScore;
    private List<String> supportingEvidence; private List<String> excludingEvidence; private List<String> evidenceSources; private int rank;
}

@Data @Builder
class DiagnosisReport implements Serializable {
    private String reportId; private String patientId; private String initialPresentation;
    private List<DiagnosisHypothesis> hypotheses; private String analysisProcess; private String disclaimer;
    private LocalDateTime generatedAt; private String agentVersion;
}

/**
 * ==================== 工具集实现 ====================
 */

@Service @Slf4j
class PatientDataService {
    @Autowired private RestTemplate restTemplate;
    private String fhirServerUrl = "http://localhost:8080/fhir";

    @Tool(value = "get_patient_history", description = "获取指定患者的基本信息、过敏史和既往病史")
    public PatientInfo getPatientHistory(String patientId) {
        log.info("获取患者信息: patientId={}", patientId);
        // 伪代码：调用FHIR API并解析数据
        return PatientInfo.builder().patientId(patientId).name("张三").age(45).gender("男")
            .allergies(Arrays.asList("青霉素")).pastMedicalHistory(Arrays.asList("高血压")).build();
    }
}

@Service @Slf4j
class MedicalKnowledgeService {
    @Autowired private JdbcTemplate jdbcTemplate;

    @Tool(value = "search_medical_knowledge_base", description = "在医学知识库中搜索相关的文献、指南和诊断标准")
    public List<MedicalKnowledge> searchMedicalKnowledgeBase(String query) {
        log.info("搜索医学知识库: query={}", query);
        // 伪代码：调用Embedding模型，并使用pgvector进行向量搜索
        return Arrays.asList(MedicalKnowledge.builder().id("doc1").content("急性心梗的典型症状包括...").source("2023年ACC指南").relevanceScore(0.92).build());
    }
}

@Service @Slf4j
class KnowledgeGraphService {
    @Tool(value = "lookup_entity_relations", description = "在知识图谱中查询疾病的相关症状、风险因素和并发症")
    public Map<String, List<String>> lookupEntityRelations(String entityName, String relationType) {
        log.info("查询实体关系: entity={}, type={}", entityName, relationType);
        // 伪代码：调用Neo4j查询
        Map<String, List<String>> result = new HashMap<>();
        result.put("symptoms", Arrays.asList("胸痛", "呼吸困难"));
        return result;
    }
}

/**
 * ==================== Agent主服务 ====================
 */

interface DifferentialDiagnosisAgent {
    String performDifferentialDiagnosis(String patientPresentation);
}

@Service @Slf4j
class DifferentialDiagnosisAgentService {
    
    private final DifferentialDiagnosisAgent agent;

    public DifferentialDiagnosisAgentService(ChatLanguageModel chatLanguageModel, PatientDataService patientDataService, 
                                           MedicalKnowledgeService medicalKnowledgeService, KnowledgeGraphService knowledgeGraphService) {
        this.agent = AiServices.builder(DifferentialDiagnosisAgent.class)
            .chatLanguageModel(chatLanguageModel)
            .chatMemory(MessageWindowChatMemory.withMaxMessages(10))
            .tools(patientDataService, medicalKnowledgeService, knowledgeGraphService)
            .systemMessageProvider(chatSessionId -> """
                你是一个专业的临床诊断辅助AI。你的任务是根据医生提供的信息，整合多源知识，提供一个带有证据和来源的鉴别诊断列表。
                你必须遵循以下工作流程：
                1.  首先调用 get_patient_history 工具获取患者的背景信息。
                2.  然后，针对初步诊断，并行调用 search_medical_knowledge_base 和 lookup_entity_relations 工具收集证据。
                3.  最后，综合所有信息，生成一个结构化的鉴别诊断报告。
                你绝不能直接给出最终诊断，也绝不能推荐具体的治疗方案。你的所有输出都必须以‘仅供临床参考’作为结尾。
            """)
            .build();
    }

    public String performDiagnosis(String patientId, String initialPresentation) {
        log.info("开始鉴别诊断: patientId={}, presentation={}", patientId, initialPresentation);
        String fullQuery = String.format("患者ID: %s, 初步表现: %s", patientId, initialPresentation);
        return agent.performDifferentialDiagnosis(fullQuery);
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
    public Map<String, Object> performDifferentialDiagnosis(@RequestParam String patientId, @RequestBody Map<String, String> request) {
        String initialPresentation = request.get("presentation");
        try {
            String report = agentService.performDiagnosis(patientId, initialPresentation);
            return Map.of("status", "success", "report", report);
        } catch (Exception e) {
            log.error("诊断请求失败", e);
            return Map.of("status", "error", "message", e.getMessage());
        }
    }
}
```
