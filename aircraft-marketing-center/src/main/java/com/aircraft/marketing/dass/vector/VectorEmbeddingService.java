package com.aircraft.marketing.dass.etl;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 向量嵌入服务：将文本转换为向量并存储到pgvector
 * 
 * 核心功能：
 * 1. 使用OpenAI Embedding模型将文本转换为向量
 * 2. 将向量存储到PostgreSQL的pgvector扩展中
 * 3. 支持语义相似度检索
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Service
public class VectorEmbeddingService {

    private final EmbeddingModel embeddingModel;
    private final JdbcTemplate jdbcTemplate;

    @Value("${langchain4j.embeddings.dimension:1536}")
    private int embeddingDimension;

    public VectorEmbeddingService(
            @Value("${langchain4j.openai.api-key}") String apiKey,
            JdbcTemplate jdbcTemplate) {
        
        this.embeddingModel = OpenAiEmbeddingModel.builder()
                .apiKey(apiKey)
                .modelName("text-embedding-ada-002")
                .build();
        
        this.jdbcTemplate = jdbcTemplate;
        
        // 初始化pgvector扩展和表
        initializePgVector();
    }

    /**
     * 初始化pgvector扩展和向量表
     */
    private void initializePgVector() {
        try {
            // 1. 启用pgvector扩展
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS vector");
            
            // 2. 创建向量存储表
            String createTableSql = String.format("""
                CREATE TABLE IF NOT EXISTS document_embeddings (
                    id VARCHAR(255) PRIMARY KEY,
                    content TEXT NOT NULL,
                    embedding vector(%d) NOT NULL,
                    metadata JSONB,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """, embeddingDimension);
            
            jdbcTemplate.execute(createTableSql);
            
            // 3. 创建向量索引（使用HNSW算法加速检索）
            jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS document_embeddings_vector_idx 
                ON document_embeddings 
                USING hnsw (embedding vector_cosine_ops)
                """);
            
            log.info("pgvector initialized successfully");
            
        } catch (Exception e) {
            log.error("Failed to initialize pgvector", e);
            throw new RuntimeException("pgvector initialization failed", e);
        }
    }

    /**
     * 生成文本的向量嵌入并存储
     * 
     * @param documentId 文档ID
     * @param text 文本内容
     */
    public void generateAndStoreEmbedding(String documentId, String text) {
        try {
            log.debug("Generating embedding for document: {}", documentId);

            // 1. 文本分块（如果文本过长）
            List<String> chunks = chunkText(text, 512);

            // 2. 为每个分块生成向量
            for (int i = 0; i < chunks.size(); i++) {
                String chunk = chunks.get(i);
                String chunkId = documentId + "_chunk_" + i;

                // 3. 调用Embedding模型
                Embedding embedding = embeddingModel.embed(chunk).content();
                float[] vector = embedding.vectorAsList().stream()
                        .map(Double::floatValue)
                        .toArray(Float[]::new);

                // 4. 存储到pgvector
                storeEmbedding(chunkId, chunk, vector);
            }

            log.info("Successfully generated and stored embeddings for document: {}", documentId);

        } catch (Exception e) {
            log.error("Failed to generate embedding for document: {}", documentId, e);
            throw new RuntimeException("Embedding generation failed", e);
        }
    }

    /**
     * 将向量存储到PostgreSQL
     */
    private void storeEmbedding(String id, String content, Float[] vector) {
        String sql = """
            INSERT INTO document_embeddings (id, content, embedding)
            VALUES (?, ?, ?::vector)
            ON CONFLICT (id) DO UPDATE 
            SET content = EXCLUDED.content,
                embedding = EXCLUDED.embedding,
                created_at = CURRENT_TIMESTAMP
            """;

        // 将Float数组转换为pgvector格式的字符串
        String vectorString = "[" + String.join(",", 
                java.util.Arrays.stream(vector)
                        .map(String::valueOf)
                        .toArray(String[]::new)
        ) + "]";

        jdbcTemplate.update(sql, id, content, vectorString);
    }

    /**
     * 语义相似度检索：根据查询文本找到最相似的文档
     * 
     * @param queryText 查询文本
     * @param topK 返回前K个最相似的结果
     * @return 相似文档列表
     */
    public List<SimilarDocument> searchSimilar(String queryText, int topK) {
        try {
            // 1. 生成查询文本的向量
            Embedding queryEmbedding = embeddingModel.embed(queryText).content();
            float[] queryVector = queryEmbedding.vectorAsList().stream()
                    .map(Double::floatValue)
                    .toArray(Float[]::new);

            String vectorString = "[" + String.join(",", 
                    java.util.Arrays.stream(queryVector)
                            .map(String::valueOf)
                            .toArray(String[]::new)
            ) + "]";

            // 2. 使用余弦相似度检索
            String sql = """
                SELECT id, content, 
                       1 - (embedding <=> ?::vector) AS similarity
                FROM document_embeddings
                ORDER BY embedding <=> ?::vector
                LIMIT ?
                """;

            return jdbcTemplate.query(
                    sql,
                    new Object[]{vectorString, vectorString, topK},
                    (rs, rowNum) -> new SimilarDocument(
                            rs.getString("id"),
                            rs.getString("content"),
                            rs.getDouble("similarity")
                    )
            );

        } catch (Exception e) {
            log.error("Failed to search similar documents", e);
            throw new RuntimeException("Similarity search failed", e);
        }
    }

    /**
     * 文本分块：将长文本切分为固定大小的块
     */
    private List<String> chunkText(String text, int chunkSize) {
        List<String> chunks = new ArrayList<>();
        
        if (text.length() <= chunkSize) {
            chunks.add(text);
            return chunks;
        }

        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + chunkSize, text.length());
            chunks.add(text.substring(start, end));
            start += chunkSize - 50; // 50字符重叠，保证上下文连贯性
        }

        return chunks;
    }

    /**
     * 相似文档结果
     */
    public record SimilarDocument(String id, String content, double similarity) {}
}
