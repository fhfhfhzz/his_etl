package com.medical.etl.loader.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.Serializable;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * ==================== 数据模型 ====================
 */

/**
 * RAG数据块模型
 */
@Data
@Builder
@AllArgsConstructor
class RagChunk implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private Long id;
    private String docId;
    private Integer chunkId;
    private String content;
    private String embedding;        // pgvector格式: "[0.1,0.2,...]"
    private String icd10Codes;       // JSON数组
    private String metadata;         // JSONB
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    
    public RagChunk() {}
}

/**
 * 图实体模型
 */
@Data
@Builder
@AllArgsConstructor
class GraphEntity implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String id;
    private String type;            // Disease, Medicine, Treatment等
    private String code;            // ICD编码、药品编码等
    private String name;
    private Map<String, Object> properties;
    
    public GraphEntity() {}
}

/**
 * 图关系模型
 */
@Data
@Builder
@AllArgsConstructor
class GraphRelation implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String fromId;
    private String toId;
    private String type;            // TREATS, USE_MEDICINE, CAUSES等
    private Map<String, Object> properties;
    
    public GraphRelation() {}
}

/**
 * ==================== PostgreSQL + pgvector服务 ====================
 */

/**
 * PostgreSQL向量存储服务
 */
@Service
@Slf4j
class PostgresVectorService {
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    @Value("${spring.datasource.url}")
    private String datasourceUrl;
    
    /**
     * 初始化pgvector表
     */
    public void initializeTable() {
        String createExtensionSql = "CREATE EXTENSION IF NOT EXISTS vector;";
        
        String createTableSql = """
            CREATE TABLE IF NOT EXISTS rag_chunks (
                id BIGSERIAL PRIMARY KEY,
                doc_id VARCHAR(255) NOT NULL,
                chunk_id INTEGER,
                content TEXT NOT NULL,
                embedding vector(768),
                icd10_codes TEXT[],
                metadata JSONB,
                created_at TIMESTAMPTZ DEFAULT now(),
                updated_at TIMESTAMPTZ DEFAULT now()
            );
            """;
        
        String createIndexSql = """
            CREATE INDEX IF NOT EXISTS idx_rag_chunks_embedding_cosine
            ON rag_chunks
            USING ivfflat (embedding vector_cosine_ops)
            WITH (lists = 100);
            """;
        
        String createDocIndexSql = 
            "CREATE INDEX IF NOT EXISTS idx_rag_chunks_doc_id ON rag_chunks(doc_id);";
        
        try {
            jdbcTemplate.execute(createExtensionSql);
            jdbcTemplate.execute(createTableSql);
            jdbcTemplate.execute(createIndexSql);
            jdbcTemplate.execute(createDocIndexSql);
            log.info("RAG chunks table initialized successfully");
        } catch (Exception e) {
            log.error("Failed to initialize RAG chunks table", e);
            throw new RuntimeException("Table initialization failed", e);
        }
    }
    
    /**
     * 保存RAG chunk到PostgreSQL
     */
    public void saveChunk(RagChunk chunk) {
        String sql = """
            INSERT INTO rag_chunks (doc_id, chunk_id, content, embedding, icd10_codes, metadata)
            VALUES (?, ?, ?, ?::vector, ?, ?::jsonb)
            """;
        
        try {
            jdbcTemplate.update(sql, ps -> {
                ps.setString(1, chunk.getDocId());
                ps.setInt(2, chunk.getChunkId());
                ps.setString(3, chunk.getContent());
                ps.setString(4, chunk.getEmbedding());
                ps.setString(5, chunk.getIcd10Codes());
                ps.setString(6, chunk.getMetadata());
            });
            
            log.debug("Saved RAG chunk: docId={}, chunkId={}", 
                chunk.getDocId(), chunk.getChunkId());
        } catch (Exception e) {
            log.error("Failed to save RAG chunk", e);
            throw new RuntimeException("Failed to save chunk", e);
        }
    }
    
    /**
     * 批量保存RAG chunks
     */
    public void saveChunksBatch(List<RagChunk> chunks) {
        String sql = """
            INSERT INTO rag_chunks (doc_id, chunk_id, content, embedding, icd10_codes, metadata)
            VALUES (?, ?, ?, ?::vector, ?, ?::jsonb)
            """;
        
        try {
            jdbcTemplate.batchUpdate(sql, chunks, chunks.size(), 
                (ps, chunk) -> {
                    ps.setString(1, chunk.getDocId());
                    ps.setInt(2, chunk.getChunkId());
                    ps.setString(3, chunk.getContent());
                    ps.setString(4, chunk.getEmbedding());
                    ps.setString(5, chunk.getIcd10Codes());
                    ps.setString(6, chunk.getMetadata());
                });
            
            log.info("Saved {} RAG chunks in batch", chunks.size());
        } catch (Exception e) {
            log.error("Failed to save RAG chunks batch", e);
            throw new RuntimeException("Batch save failed", e);
        }
    }
    
    /**
     * 向量相似度搜索
     */
    public List<RagChunk> searchByEmbedding(float[] queryEmbedding, 
                                            int topK, double threshold) {
        String embeddingStr = convertEmbeddingToString(queryEmbedding);
        
        String sql = """
            SELECT id, doc_id, chunk_id, content, embedding, icd10_codes, metadata, created_at, updated_at
            FROM rag_chunks
            WHERE embedding <=> CAST(? AS vector) < ?
            ORDER BY embedding <=> CAST(? AS vector)
            LIMIT ?
            """;
        
        try {
            return jdbcTemplate.query(sql, ps -> {
                ps.setString(1, embeddingStr);
                ps.setDouble(2, threshold);
                ps.setString(3, embeddingStr);
                ps.setInt(4, topK);
            }, (rs, rowNum) -> RagChunk.builder()
                .id(rs.getLong("id"))
                .docId(rs.getString("doc_id"))
                .chunkId(rs.getInt("chunk_id"))
                .content(rs.getString("content"))
                .embedding(rs.getString("embedding"))
                .icd10Codes(rs.getString("icd10_codes"))
                .metadata(rs.getString("metadata"))
                .createdAt(rs.getTimestamp("created_at").toLocalDateTime())
                .updatedAt(rs.getTimestamp("updated_at").toLocalDateTime())
                .build());
        } catch (Exception e) {
            log.error("Failed to search by embedding", e);
            return new ArrayList<>();
        }
    }
    
    /**
     * 混合搜索：ICD编码 + 向量相似度
     */
    public List<RagChunk> hybridSearch(List<String> icdCodes, 
                                       float[] queryEmbedding, 
                                       int topK) {
        String embeddingStr = convertEmbeddingToString(queryEmbedding);
        String icdArray = convertListToPostgresArray(icdCodes);
        
        String sql = """
            SELECT id, doc_id, chunk_id, content, embedding, icd10_codes, metadata, created_at, updated_at
            FROM rag_chunks
            WHERE icd10_codes && ?::text[]
            AND embedding <=> CAST(? AS vector) < 0.3
            ORDER BY embedding <=> CAST(? AS vector)
            LIMIT ?
            """;
        
        try {
            return jdbcTemplate.query(sql, ps -> {
                ps.setString(1, icdArray);
                ps.setString(2, embeddingStr);
                ps.setString(3, embeddingStr);
                ps.setInt(4, topK);
            }, (rs, rowNum) -> RagChunk.builder()
                .id(rs.getLong("id"))
                .docId(rs.getString("doc_id"))
                .chunkId(rs.getInt("chunk_id"))
                .content(rs.getString("content"))
                .embedding(rs.getString("embedding"))
                .icd10Codes(rs.getString("icd10_codes"))
                .metadata(rs.getString("metadata"))
                .createdAt(rs.getTimestamp("created_at").toLocalDateTime())
                .updatedAt(rs.getTimestamp("updated_at").toLocalDateTime())
                .build());
        } catch (Exception e) {
            log.error("Failed to perform hybrid search", e);
            return new ArrayList<>();
        }
    }
    
    /**
     * 按文档ID查询所有chunks
     */
    public List<RagChunk> findByDocId(String docId) {
        String sql = """
            SELECT id, doc_id, chunk_id, content, embedding, icd10_codes, metadata, created_at, updated_at
            FROM rag_chunks
            WHERE doc_id = ?
            ORDER BY chunk_id
            """;
        
        return jdbcTemplate.query(sql, new Object[]{docId}, 
            (rs, rowNum) -> RagChunk.builder()
                .id(rs.getLong("id"))
                .docId(rs.getString("doc_id"))
                .chunkId(rs.getInt("chunk_id"))
                .content(rs.getString("content"))
                .embedding(rs.getString("embedding"))
                .icd10Codes(rs.getString("icd10_codes"))
                .metadata(rs.getString("metadata"))
                .createdAt(rs.getTimestamp("created_at").toLocalDateTime())
                .updatedAt(rs.getTimestamp("updated_at").toLocalDateTime())
                .build());
    }
    
    /**
     * 将float数组转换为pgvector格式字符串
     */
    private String convertEmbeddingToString(float[] embedding) {
        return "[" + Arrays.stream(embedding)
            .mapToObj(String::valueOf)
            .collect(Collectors.joining(",")) + "]";
    }
    
    /**
     * 将List转换为PostgreSQL数组格式
     */
    private String convertListToPostgresArray(List<String> list) {
        return "{" + list.stream()
            .map(s -> "\"" + s + "\"")
            .collect(Collectors.joining(",")) + "}";
    }
}

/**
 * ==================== Neo4j图数据库服务 ====================
 */

/**
 * Neo4j图数据库服务
 */
@Service
@Slf4j
class Neo4jGraphService {
    
    @Autowired
    private RestTemplate restTemplate;
    
    @Value("${neo4j.uri:bolt://localhost:7687}")
    private String neo4jUri;
    
    @Value("${neo4j.authentication.username:neo4j}")
    private String neo4jUsername;
    
    @Value("${neo4j.authentication.password:password}")
    private String neo4jPassword;
    
    /**
     * 创建或更新疾病节点
     */
    public void createDiseaseNode(String icdCode, String diseaseName) {
        String cypher = """
            MERGE (d:Disease {code: $code})
            SET d.name = $name, d.updatedAt = timestamp()
            """;
        
        Map<String, Object> params = Map.of(
            "code", icdCode,
            "name", diseaseName
        );
        
        try {
            executeCypher(cypher, params);
            log.debug("Created disease node: code={}, name={}", 
                icdCode, diseaseName);
        } catch (Exception e) {
            log.error("Failed to create disease node", e);
        }
    }
    
    /**
     * 创建或更新药品节点
     */
    public void createMedicineNode(String drugCode, String drugName) {
        String cypher = """
            MERGE (m:Medicine {code: $code})
            SET m.name = $name, m.updatedAt = timestamp()
            """;
        
        Map<String, Object> params = Map.of(
            "code", drugCode,
            "name", drugName
        );
        
        try {
            executeCypher(cypher, params);
            log.debug("Created medicine node: code={}, name={}", 
                drugCode, drugName);
        } catch (Exception e) {
            log.error("Failed to create medicine node", e);
        }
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
        
        Map<String, Object> params = Map.of(
            "drugCode", drugCode,
            "diseaseCode", diseaseCode
        );
        
        try {
            executeCypher(cypher, params);
            log.debug("Created treatment relation: {} -> {}", 
                drugCode, diseaseCode);
        } catch (Exception e) {
            log.error("Failed to create treatment relation", e);
        }
    }
    
    /**
     * 查询相关实体（用于GraphRAG扩展）
     */
    public List<GraphEntity> queryRelatedEntities(String entityCode, 
                                                  String entityType, 
                                                  int depth) {
        String cypher = String.format("""
            MATCH (n {code: $code})-[*1..%d]-(related)
            RETURN related.code as code, 
                   labels(related)[0] as type, 
                   related.name as name
            """, depth);
        
        Map<String, Object> params = Map.of("code", entityCode);
        
        try {
            // 这里应该调用Neo4j驱动执行查询
            // 示例实现
            List<GraphEntity> entities = new ArrayList<>();
            log.debug("Queried related entities for: {}", entityCode);
            return entities;
        } catch (Exception e) {
            log.error("Failed to query related entities", e);
            return new ArrayList<>();
        }
    }
    
    /**
     * 执行Cypher查询
     */
    private void executeCypher(String cypher, Map<String, Object> params) {
        // 这里应该使用Neo4j驱动执行查询
        // 示例：使用org.neo4j.driver.Driver
        log.debug("Executing Cypher: {}", cypher);
    }
}

/**
 * ==================== Redis缓存服务 ====================
 */

/**
 * Redis缓存服务
 */
@Service
@Slf4j
class RedisService {
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    private static final long CACHE_TTL = 3600;  // 1小时
    private static final String KEY_PREFIX = "medical-etl:";
    
    /**
     * 缓存医疗知识/常用问答
     */
    public void cacheQaAnswer(String questionKey, String answer) {
        try {
            String key = buildKey("qa", questionKey);
            redisTemplate.opsForValue().set(key, answer, 
                java.time.Duration.ofSeconds(CACHE_TTL));
            log.debug("Cached QA answer for: {}", questionKey);
        } catch (Exception e) {
            log.error("Failed to cache QA answer", e);
        }
    }
    
    /**
     * 获取缓存的问答
     */
    public String getQaAnswer(String questionKey) {
        try {
            String key = buildKey("qa", questionKey);
            Object value = redisTemplate.opsForValue().get(key);
            return value != null ? value.toString() : null;
        } catch (Exception e) {
            log.error("Failed to get QA answer from cache", e);
            return null;
        }
    }
    
    /**
     * 缓存医疗指南片段
     */
    public void cacheGuideline(String guidelineId, String content) {
        try {
            String key = buildKey("guideline", guidelineId);
            redisTemplate.opsForValue().set(key, content, 
                java.time.Duration.ofSeconds(CACHE_TTL));
            log.debug("Cached guideline: {}", guidelineId);
        } catch (Exception e) {
            log.error("Failed to cache guideline", e);
        }
    }
    
    /**
     * 获取缓存的指南
     */
    public String getGuideline(String guidelineId) {
        try {
            String key = buildKey("guideline", guidelineId);
            Object value = redisTemplate.opsForValue().get(key);
            return value != null ? value.toString() : null;
        } catch (Exception e) {
            log.error("Failed to get guideline from cache", e);
            return null;
        }
    }
    
    /**
     * 缓存患者上下文（用于RAG）
     */
    public void cachePatientContext(String patientId, String context) {
        try {
            String key = buildKey("patient", patientId);
            redisTemplate.opsForValue().set(key, context, 
                java.time.Duration.ofSeconds(CACHE_TTL));
            log.debug("Cached patient context: {}", patientId);
        } catch (Exception e) {
            log.error("Failed to cache patient context", e);
        }
    }
    
    /**
     * 获取患者上下文
     */
    public String getPatientContext(String patientId) {
        try {
            String key = buildKey("patient", patientId);
            Object value = redisTemplate.opsForValue().get(key);
            return value != null ? value.toString() : null;
        } catch (Exception e) {
            log.error("Failed to get patient context from cache", e);
            return null;
        }
    }
    
    /**
     * 缓存热点数据（ICD编码等）
     */
    public void cacheHotData(String key, Object value, long ttl) {
        try {
            String fullKey = buildKey("hot", key);
            redisTemplate.opsForValue().set(fullKey, value, 
                java.time.Duration.ofSeconds(ttl));
            log.debug("Cached hot data: {}", key);
        } catch (Exception e) {
            log.error("Failed to cache hot data", e);
        }
    }
    
    /**
     * 获取热点数据
     */
    public Object getHotData(String key) {
        try {
            String fullKey = buildKey("hot", key);
            return redisTemplate.opsForValue().get(fullKey);
        } catch (Exception e) {
            log.error("Failed to get hot data from cache", e);
            return null;
        }
    }
    
    /**
     * 删除缓存
     */
    public void deleteCache(String prefix, String key) {
        try {
            String fullKey = buildKey(prefix, key);
            redisTemplate.delete(fullKey);
            log.debug("Deleted cache: {}", fullKey);
        } catch (Exception e) {
            log.error("Failed to delete cache", e);
        }
    }
    
    /**
     * 构建缓存键
     */
    private String buildKey(String prefix, String key) {
        return KEY_PREFIX + prefix + ":" + key;
    }
}

/**
 * ==================== 加载服务 ====================
 */

/**
 * 统一加载服务
 */
@Service
@Slf4j
class UnifiedLoaderService {
    
    @Autowired
    private PostgresVectorService postgresService;
    
    @Autowired
    private Neo4jGraphService neo4jService;
    
    @Autowired
    private RedisService redisService;
    
    /**
     * 加载增强的数据块到所有存储
     */
    public void loadEnrichedChunk(Map<String, Object> enrichedChunk) {
        try {
            // 1. 保存到PostgreSQL
            saveToPostgres(enrichedChunk);
            
            // 2. 保存到Neo4j
            saveToNeo4j(enrichedChunk);
            
            // 3. 缓存热点数据到Redis
            cacheHotData(enrichedChunk);
            
            log.info("Enriched chunk loaded successfully");
        } catch (Exception e) {
            log.error("Failed to load enriched chunk", e);
            throw new RuntimeException("Chunk loading failed", e);
        }
    }
    
    /**
     * 保存到PostgreSQL
     */
    private void saveToPostgres(Map<String, Object> enrichedChunk) {
        Map<String, Object> chunk = (Map<String, Object>) enrichedChunk.get("chunk");
        
        RagChunk ragChunk = RagChunk.builder()
            .docId((String) enrichedChunk.get("doc_id"))
            .chunkId(((Number) chunk.get("id")).intValue())
            .content((String) chunk.get("content"))
            .embedding(convertEmbeddingToString((float[]) enrichedChunk.get("embedding")))
            .icd10Codes(convertListToJson((List<?>) enrichedChunk.get("icd10_codes")))
            .metadata((String) enrichedChunk.get("metadata"))
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
        
        postgresService.saveChunk(ragChunk);
    }
    
    /**
     * 保存到Neo4j
     */
    private void saveToNeo4j(Map<String, Object> enrichedChunk) {
        List<?> icdCodes = (List<?>) enrichedChunk.get("icd10_codes");
        
        if (icdCodes != null) {
            for (Object code : icdCodes) {
                String icdCode = code.toString();
                neo4jService.createDiseaseNode(icdCode, "Disease");
            }
        }
    }
    
    /**
     * 缓存热点数据
     */
    private void cacheHotData(Map<String, Object> enrichedChunk) {
        String docId = (String) enrichedChunk.get("doc_id");
        String content = (String) ((Map<String, Object>) enrichedChunk.get("chunk")).get("content");
        
        // 缓存文档内容
        redisService.cacheHotData(docId, content, 3600);
    }
    
    /**
     * 将float数组转换为字符串
     */
    private String convertEmbeddingToString(float[] embedding) {
        return "[" + Arrays.stream(embedding)
            .mapToObj(String::valueOf)
            .collect(Collectors.joining(",")) + "]";
    }
    
    /**
     * 将List转换为JSON字符串
     */
    private String convertListToJson(List<?> list) {
        if (list == null || list.isEmpty()) {
            return "[]";
        }
        return "[" + list.stream()
            .map(item -> "\"" + item.toString() + "\"")
            .collect(Collectors.joining(",")) + "]";
    }
}

/**
 * ==================== 查询服务 ====================
 */

/**
 * RAG查询服务
 */
@Service
@Slf4j
class RagQueryService {
    
    @Autowired
    private PostgresVectorService postgresService;
    
    @Autowired
    private RedisService redisService;
    
    /**
     * 执行RAG查询
     */
    public List<RagChunk> ragQuery(float[] queryEmbedding, 
                                   List<String> icdFilters, 
                                   int topK) {
        // 1. 先检查缓存
        String cacheKey = "rag_query_" + Arrays.hashCode(queryEmbedding);
        Object cached = redisService.getHotData(cacheKey);
        if (cached != null) {
            log.debug("Cache hit for RAG query");
            return (List<RagChunk>) cached;
        }
        
        // 2. 执行查询
        List<RagChunk> results;
        if (icdFilters != null && !icdFilters.isEmpty()) {
            results = postgresService.hybridSearch(icdFilters, queryEmbedding, topK);
        } else {
            results = postgresService.searchByEmbedding(queryEmbedding, topK, 0.3);
        }
        
        // 3. 缓存结果
        redisService.cacheHotData(cacheKey, results, 600);
        
        return results;
    }
}
