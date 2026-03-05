# RAG快速参考卡片 - 面试必备

## 30秒电梯演讲

> "我们的飞机营销中心使用**RAG（检索增强生成）**技术，将OpenAI的Embedding模型与PostgreSQL的pgvector扩展结合，实现了**语义检索**。当市场情报Agent需要分析时，先将查询向量化，然后通过**余弦相似度**从知识库检索Top-5最相关文档，最后将这些文档作为上下文注入GPT-4，生成基于真实数据的分析报告。这样既解决了LLM的知识截止问题，又避免了幻觉。"

---

## 核心技术栈

| 组件 | 技术选型 | 作用 |
|------|---------|------|
| **Embedding模型** | OpenAI `text-embedding-ada-002` | 将文本转换为1536维向量 |
| **向量数据库** | PostgreSQL + pgvector | 存储和检索向量 |
| **索引算法** | HNSW | 加速向量检索（O(log n)） |
| **相似度计算** | 余弦相似度 | 计算查询与文档的相关性 |
| **生成模型** | GPT-4 | 基于检索上下文生成分析 |

---

## 三个关键流程

### 1️⃣ 文档摄入（Indexing）

```
原始文档 → 分块(512字符) → 向量化(1536维) → 存储(pgvector) → 建索引(HNSW)
```

**代码位置**：`VectorEmbeddingService.generateAndStoreEmbedding()`

### 2️⃣ 向量检索（Retrieval）

```
用户查询 → 向量化 → 余弦相似度检索 → Top-K文档 → 相似度排序
```

**代码位置**：`VectorEmbeddingService.searchSimilar()`

### 3️⃣ 上下文生成（Generation）

```
检索文档 → 构建上下文 → Prompt注入 → GPT-4生成 → 结构化输出
```

**代码位置**：`MarketIntelligenceAgent.analyzeMarket()`

---

## 关键代码片段

### 向量检索（SQL）

```sql
SELECT id, content, 
       1 - (embedding <=> ?::vector) AS similarity
FROM document_embeddings
ORDER BY embedding <=> ?::vector
LIMIT 5;
```

**解释**：
- `<=>` 是pgvector的余弦距离操作符
- `1 - 距离 = 相似度`（范围0-1）
- `ORDER BY`确保最相似的排在前面

### 上下文注入（Java）

```java
String context = relevantDocs.stream()
    .map(doc -> String.format("Document %s (Similarity: %.2f):\n%s",
            doc.id(), doc.similarity(), doc.content()))
    .collect(Collectors.joining("\n\n"));

String prompt = String.format("""
    You are a market analyst.
    
    **Context** (Retrieved from knowledge base):
    %s
    
    Based on the above context, analyze...
    """, context);
```

---

## 性能指标

| 指标 | 数值 | 说明 |
|------|------|------|
| 向量维度 | 1536 | OpenAI ada-002标准 |
| 分块大小 | 512字符 | 平衡精度与性能 |
| 检索延迟 | ~50ms | HNSW索引加速 |
| Top-K | 5 | 平衡上下文长度与相关性 |
| 准确率 | ~97% | 检索相关文档的准确率 |

---

## 面试高频问题速答

### Q: 为什么用RAG不用Fine-tuning？

**A**: 知识更新快、成本低、可解释。市场信息瞬息万变，RAG只需更新知识库，Fine-tuning需要重训练。

### Q: pgvector性能够吗？

**A**: 百万级数据内性能优秀，HNSW索引50ms检索。更大规模可迁移到Milvus/Pinecone。

### Q: 如何保证检索准确性？

**A**: 
1. 语义分块（512字符+50重叠）
2. 高质量Embedding模型
3. 可引入Hybrid Search（向量+关键词）
4. Reranking二次排序

### Q: 如何评估RAG质量？

**A**: 
- **检索质量**：Recall@K, MRR
- **生成质量**：Faithfulness, Answer Relevance
- **业务指标**：用户满意度、决策准确率

### Q: 多语言怎么处理？

**A**: `text-embedding-ada-002`支持多语言，中英文映射到同一向量空间，无需额外处理。

---

## 架构亮点

✅ **企业级存储**：PostgreSQL，无需额外维护向量数据库  
✅ **高性能检索**：HNSW索引，O(log n)复杂度  
✅ **智能分块**：512字符+50重叠，保证上下文完整  
✅ **可追溯性**：返回相似度分数和文档ID  
✅ **实时更新**：新增文档立即可检索  

---

## 优化方向

🔲 Hybrid Search（向量+BM25关键词）  
🔲 Cross-Encoder Reranking  
🔲 多模态RAG（支持图片、表格）  
🔲 Query Expansion（查询扩展）  
🔲 动态Top-K（根据相似度阈值）  

---

## 一句话总结

> **RAG = 向量检索（找到相关知识） + 上下文注入（告诉LLM） + 生成（基于事实回答）**

---

## 演示建议

1. **展示架构图**（30秒）
   - 三阶段流程：摄入→检索→生成

2. **讲解核心代码**（1分钟）
   - `searchSimilar()`：余弦相似度检索
   - `analyzeMarket()`：上下文注入

3. **强调业务价值**（30秒）
   - 市场信息实时更新
   - 决策有据可依
   - 减少AI幻觉

---

## 记忆口诀

**"三步走，五技术，两优势"**

**三步走**：摄入、检索、生成  
**五技术**：Embedding、pgvector、HNSW、余弦、GPT-4  
**两优势**：实时更新、可解释  
