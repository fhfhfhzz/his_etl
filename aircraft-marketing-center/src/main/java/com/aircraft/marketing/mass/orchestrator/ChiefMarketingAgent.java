package com.aircraft.marketing.mass.orchestrator;

import com.aircraft.marketing.mass.agent.CustomerSelectionAgent;
import com.aircraft.marketing.mass.agent.AircraftValuationAgent;
import com.aircraft.marketing.mass.agent.MarketIntelligenceAgent;
import com.aircraft.marketing.mass.model.*;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 主Agent：飞机营销首席分析师
 * 
 * 职责：
 * 1. 理解高层业务问题（如"为这架波音737找到最合适的买家"）
 * 2. 将复杂任务拆解为子任务
 * 3. 编排三个专家Agent协同工作
 * 4. 综合所有专家意见，生成最终的营销策略报告
 * 
 * 架构模式：ReAct（Reason + Act）
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Service
public class ChiefMarketingAgent {

    private final ChatLanguageModel llm;
    private final CustomerSelectionAgent customerAgent;
    private final AircraftValuationAgent valuationAgent;
    private final MarketIntelligenceAgent marketAgent;

    @Value("${mass.orchestrator.max-retry:3}")
    private int maxRetry;

    @Value("${mass.orchestrator.timeout-seconds:300}")
    private int timeoutSeconds;

    public ChiefMarketingAgent(
            @Value("${langchain4j.openai.api-key}") String apiKey,
            @Value("${langchain4j.openai.model-name}") String modelName,
            CustomerSelectionAgent customerAgent,
            AircraftValuationAgent valuationAgent,
            MarketIntelligenceAgent marketAgent) {
        
        this.llm = OpenAiChatModel.builder()
                .apiKey(apiKey)
                .modelName(modelName)
                .temperature(0.7)
                .maxTokens(2000)
                .build();
        
        this.customerAgent = customerAgent;
        this.valuationAgent = valuationAgent;
        this.marketAgent = marketAgent;
    }

    /**
     * 执行完整的营销决策流程
     * 
     * @param request 营销决策请求
     * @return 综合营销策略报告
     */
    public MarketingStrategyReport executeMarketingStrategy(MarketingDecisionRequest request) {
        log.info("Chief Agent received request: {}", request);

        try {
            // 第一步：任务理解与规划
            String taskPlan = planTask(request);
            log.info("Task plan generated: {}", taskPlan);

            // 第二步：并行调用三个专家Agent
            List<AgentResult> expertResults = new ArrayList<>();

            // 2.1 客户选型分析
            log.info("Invoking Customer Selection Agent...");
            CustomerAnalysisResult customerResult = customerAgent.analyzeCustomers(
                    request.getAircraftModel(),
                    request.getTargetRegion()
            );
            expertResults.add(new AgentResult("CustomerSelectionAgent", customerResult));

            // 2.2 飞机估值分析
            log.info("Invoking Aircraft Valuation Agent...");
            ValuationResult valuationResult = valuationAgent.evaluateAircraft(
                    request.getAircraftId(),
                    request.getAircraftModel(),
                    request.getManufactureYear(),
                    request.getFlightHours()
            );
            expertResults.add(new AgentResult("AircraftValuationAgent", valuationResult));

            // 2.3 市场情报分析
            log.info("Invoking Market Intelligence Agent...");
            MarketIntelligenceResult marketResult = marketAgent.analyzeMarket(
                    request.getAircraftModel(),
                    request.getTargetRegion()
            );
            expertResults.add(new AgentResult("MarketIntelligenceAgent", marketResult));

            // 第三步：综合所有专家意见，生成最终策略
            log.info("Synthesizing expert results...");
            MarketingStrategyReport finalReport = synthesizeStrategy(
                    request,
                    customerResult,
                    valuationResult,
                    marketResult
            );

            log.info("Marketing strategy report generated successfully");
            return finalReport;

        } catch (Exception e) {
            log.error("Failed to execute marketing strategy", e);
            throw new RuntimeException("Marketing strategy execution failed", e);
        }
    }

    /**
     * 任务规划：使用LLM理解业务需求并生成执行计划
     */
    private String planTask(MarketingDecisionRequest request) {
        String prompt = String.format("""
                You are a chief marketing analyst for aircraft sales. 
                
                A new task has been assigned:
                - Aircraft: %s (Model: %s, Year: %d, Flight Hours: %.2f)
                - Target Region: %s
                - Business Goal: %s
                
                Please create a detailed execution plan that outlines:
                1. What information we need to gather
                2. Which expert agents should be involved
                3. What the expected outcome should be
                
                Keep the plan concise and actionable.
                """,
                request.getAircraftId(),
                request.getAircraftModel(),
                request.getManufactureYear(),
                request.getFlightHours(),
                request.getTargetRegion(),
                request.getBusinessGoal()
        );

        return llm.generate(prompt);
    }

    /**
     * 综合策略：将所有专家的分析结果整合成最终报告
     */
    private MarketingStrategyReport synthesizeStrategy(
            MarketingDecisionRequest request,
            CustomerAnalysisResult customerResult,
            ValuationResult valuationResult,
            MarketIntelligenceResult marketResult) {

        // 使用LLM进行深度推理和综合
        String synthesisPrompt = String.format("""
                You are synthesizing a comprehensive marketing strategy based on expert analyses.
                
                **Aircraft Information:**
                - Model: %s
                - Year: %d
                - Flight Hours: %.2f
                
                **Customer Selection Analysis:**
                Top Customer: %s (Score: %.2f)
                Reasoning: %s
                
                **Aircraft Valuation:**
                Estimated Value: $%.2fM - $%.2fM
                Market Position: %s
                
                **Market Intelligence:**
                Market Trend: %s
                Key Insights: %s
                
                Based on these expert analyses, please provide:
                1. **Recommended Strategy**: Should we pursue this deal? Why or why not?
                2. **Target Customer**: Who should we approach first?
                3. **Pricing Strategy**: What price range should we quote?
                4. **Risk Assessment**: What are the key risks and mitigation strategies?
                5. **Action Plan**: What are the next steps?
                
                Provide a clear, actionable, and data-driven recommendation.
                """,
                request.getAircraftModel(),
                request.getManufactureYear(),
                request.getFlightHours(),
                customerResult.getTopCustomer().getCompanyName(),
                customerResult.getTopCustomer().getPotentialScore(),
                customerResult.getTopCustomer().getReasoning(),
                valuationResult.getMinValue(),
                valuationResult.getMaxValue(),
                valuationResult.getMarketPosition(),
                marketResult.getTrend(),
                String.join("; ", marketResult.getKeyInsights())
        );

        String synthesisResult = llm.generate(synthesisPrompt);

        // 构建最终报告
        return MarketingStrategyReport.builder()
                .aircraftId(request.getAircraftId())
                .recommendedCustomer(customerResult.getTopCustomer())
                .valuationRange(new ValuationRange(
                        valuationResult.getMinValue(),
                        valuationResult.getMaxValue()
                ))
                .marketTrend(marketResult.getTrend())
                .strategyRecommendation(synthesisResult)
                .confidenceScore(calculateConfidenceScore(customerResult, valuationResult, marketResult))
                .generatedAt(java.time.LocalDateTime.now())
                .build();
    }

    /**
     * 计算策略的置信度分数
     */
    private double calculateConfidenceScore(
            CustomerAnalysisResult customerResult,
            ValuationResult valuationResult,
            MarketIntelligenceResult marketResult) {
        
        // 简单的加权平均算法
        double customerConfidence = customerResult.getTopCustomer().getPotentialScore() / 100.0;
        double valuationConfidence = valuationResult.getConfidence();
        double marketConfidence = marketResult.getConfidence();

        return (customerConfidence * 0.4 + valuationConfidence * 0.3 + marketConfidence * 0.3);
    }

    /**
     * Agent执行结果的通用包装类
     */
    private record AgentResult(String agentName, Object result) {}
}
