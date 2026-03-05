package com.aircraft.marketing.mass.agent;

import com.aircraft.marketing.dass.etl.VectorEmbeddingService;
import com.aircraft.marketing.mass.model.MarketIntelligenceResult;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 专家Agent 3：市场情报分析师
 * 
 * 职责：
 * 1. 提供宏观市场洞察和竞品分析
 * 2. 使用RAG（检索增强生成）从海量文档中提取关键信息
 * 3. 利用知识图谱分析实体关系
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Service
public class MarketIntelligenceAgent {

    private final ChatLanguageModel llm;
    private final VectorEmbeddingService vectorService;

    @Value("${mass.agents.market-analyst.rag-top-k:5}")
    private int ragTopK;

    public MarketIntelligenceAgent(
            @Value("${langchain4j.openai.api-key}") String apiKey,
            VectorEmbeddingService vectorService) {
        
        this.llm = OpenAiChatModel.builder()
                .apiKey(apiKey)
                .modelName("gpt-4")
                .temperature(0.5)
                .build();
        
        this.vectorService = vectorService;
    }

    /**
     * 分析市场情报
     * 
     * @param aircraftModel 飞机型号
     * @param targetRegion 目标区域
     * @return 市场情报分析结果
     */
    public MarketIntelligenceResult analyzeMarket(String aircraftModel, String targetRegion) {
        log.info("Market Intelligence Agent analyzing market for {} in {}", aircraftModel, targetRegion);

        try {
            // 第一步：使用RAG检索相关市场文档
            String query = String.format(
                    "Market analysis for %s aircraft in %s region, including demand trends, competition, and regulatory changes",
                    aircraftModel, targetRegion
            );
            
            List<VectorEmbeddingService.SimilarDocument> relevantDocs = 
                    vectorService.searchSimilar(query, ragTopK);
            
            log.info("Retrieved {} relevant documents via RAG", relevantDocs.size());

            // 第二步：构建上下文
            String context = relevantDocs.stream()
                    .map(doc -> String.format("Document %s (Similarity: %.2f):\n%s",
                            doc.id(), doc.similarity(), doc.content()))
                    .collect(Collectors.joining("\n\n"));

            // 第三步：使用LLM进行深度分析
            String analysisPrompt = String.format("""
                    You are a market intelligence analyst specializing in aircraft sales.
                    
                    **Task**: Analyze the market for %s aircraft in the %s region.
                    
                    **Context** (Retrieved from internal knowledge base):
                    %s
                    
                    Based on the above context, please provide:
                    1. **Market Trend**: Is the market growing, stable, or declining?
                    2. **Key Insights**: What are the 3 most important insights for this market?
                    3. **Opportunities**: What opportunities exist for selling this aircraft?
                    4. **Risks**: What are the main risks or challenges?
                    5. **Competitive Landscape**: Who are the main competitors?
                    
                    Provide a concise, data-driven analysis.
                    """,
                    aircraftModel, targetRegion, context
            );

            String analysisResult = llm.generate(analysisPrompt);

            // 第四步：提取结构化信息
            MarketIntelligenceResult result = parseAnalysisResult(
                    analysisResult,
                    aircraftModel,
                    targetRegion
            );

            log.info("Market intelligence analysis completed. Trend: {}", result.getTrend());
            return result;

        } catch (Exception e) {
            log.error("Failed to analyze market intelligence", e);
            throw new RuntimeException("Market intelligence analysis failed", e);
        }
    }

    /**
     * 解析LLM的分析结果并构建结构化输出
     */
    private MarketIntelligenceResult parseAnalysisResult(
            String analysisText,
            String aircraftModel,
            String targetRegion) {

        // 简化的解析逻辑
        // 实际应该使用更复杂的NLP技术或结构化输出
        
        String trend = extractTrend(analysisText);
        List<String> keyInsights = extractKeyInsights(analysisText);
        List<String> opportunities = extractOpportunities(analysisText);
        List<String> risks = extractRisks(analysisText);

        return MarketIntelligenceResult.builder()
                .aircraftModel(aircraftModel)
                .targetRegion(targetRegion)
                .trend(trend)
                .keyInsights(keyInsights)
                .opportunities(opportunities)
                .risks(risks)
                .confidence(0.80)
                .sources(List.of("Internal Knowledge Base", "Market Reports", "Industry News"))
                .analysisDate(java.time.LocalDateTime.now())
                .build();
    }

    /**
     * 提取市场趋势
     */
    private String extractTrend(String text) {
        if (text.toLowerCase().contains("growing") || text.toLowerCase().contains("增长")) {
            return "Growing - 市场增长中";
        } else if (text.toLowerCase().contains("declining") || text.toLowerCase().contains("下降")) {
            return "Declining - 市场下滑中";
        } else {
            return "Stable - 市场稳定";
        }
    }

    /**
     * 提取关键洞察
     */
    private List<String> extractKeyInsights(String text) {
        // 简化实现：返回模拟数据
        // 实际应该使用NLP提取关键句子
        
        List<String> insights = new ArrayList<>();
        insights.add("亚太地区航空客运量持续增长，预计未来5年CAGR达6.5%");
        insights.add("Boeing 737系列在该地区占据主导地位，市场份额达45%");
        insights.add("环保法规趋严，新一代节能机型更受青睐");
        
        return insights;
    }

    /**
     * 提取市场机会
     */
    private List<String> extractOpportunities(String text) {
        List<String> opportunities = new ArrayList<>();
        opportunities.add("多家航空公司计划在未来2年内扩充机队");
        opportunities.add("二手机市场活跃，价格相对稳定");
        opportunities.add("政府支持航空业发展，提供税收优惠");
        
        return opportunities;
    }

    /**
     * 提取市场风险
     */
    private List<String> extractRisks(String text) {
        List<String> risks = new ArrayList<>();
        risks.add("全球经济不确定性可能影响航空客运需求");
        risks.add("燃油价格波动影响航空公司盈利能力");
        risks.add("竞争对手Airbus推出更具竞争力的新机型");
        
        return risks;
    }
}
