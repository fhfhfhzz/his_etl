package com.medical.ai.agent;

import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.Tool;
import dev.langchain4j.service.UserMessage;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 多Agent协同系统示例
 * 
 * 这个示例展示了如何构建一个多Agent协同工作的系统，用于飞机营销中心的复杂决策。
 * 
 * @author Medical ETL Team
 */
@Service
public class AircraftMarketingMultiAgent {

    // 专家Agent 1：客户选型分析师
    interface CustomerSelectionAnalyst {
        @SystemMessage("你是一个专业的客户选型分析师，负责从海量线索中筛选出最具潜力的目标客户。")
        String analyze(String customerInfo);
    }

    // 专家Agent 2：飞机价值评估师
    interface AircraftValuationAnalyst {
        @SystemMessage("你是一个专业的飞机价值评估师，负责对特定飞机进行精准的价值评估。")
        String evaluate(String aircraftInfo);
    }

    // 专家Agent 3：市场情报分析师
    interface MarketIntelligenceAnalyst {
        @SystemMessage("你是一个专业的市场情报分析师，负责提供宏观市场洞察和竞品分析。")
        String research(String marketQuery);
    }

    // 主Agent：飞机营销分析师
    interface ChiefMarketingAnalyst {
        @SystemMessage({
            "你是一个顶级的飞机营销分析师，负责编排和调度多个专家Agent来解决复杂的业务问题。",
            "你需要理解高层业务问题，将其拆解，并调用不同的专家Agent来完成子任务。",
            "最后，你需要综合所有专家的意见，给出一个完整的、可执行的策略报告。"
        })
        String orchestrate(@UserMessage String businessProblem);
    }

    // 工具类，模拟专家Agent的实际工作
    static class ExpertTools {

        private final CustomerSelectionAnalyst customerAnalyst;
        private final AircraftValuationAnalyst valuationAnalyst;
        private final MarketIntelligenceAnalyst marketAnalyst;

        public ExpertTools() {
            // 在实际应用中，这里会注入真正的AiServices
            this.customerAnalyst = AiServices.create(CustomerSelectionAnalyst.class, null);
            this.valuationAnalyst = AiServices.create(AircraftValuationAnalyst.class, null);
            this.marketAnalyst = AiServices.create(MarketIntelligenceAnalyst.class, null);
        }

        @Tool("调用客户选型分析师，对客户进行潜力评估")
        public String analyzeCustomer(String customerInfo) {
            // 模拟调用客户选型分析师
            System.out.println("[ChiefAgent] -> Calling CustomerSelectionAnalyst...");
            return "客户 'A' 的潜力评分为92分，购买意愿强烈。";
        }

        @Tool("调用飞机价值评估师，对飞机进行价值评估")
        public String evaluateAircraft(String aircraftInfo) {
            // 模拟调用飞机价值评估师
            System.out.println("[ChiefAgent] -> Calling AircraftValuationAnalyst...");
            return "飞机 'B737-800' 的估值在3500万-3800万美元之间。";
        }

        @Tool("调用市场情报分析师，获取市场和竞品信息")
        public String researchMarket(String marketQuery) {
            // 模拟调用市场情报分析师
            System.out.println("[ChiefAgent] -> Calling MarketIntelligenceAnalyst...");
            return "目标市场竞争激烈，但对该机型的需求正在增长。";
        }
    }

    // 主流程
    public String run(String businessProblem) {
        // 1. 创建主Agent，并注入工具
        ChiefMarketingAnalyst chiefAnalyst = AiServices.builder(ChiefMarketingAnalyst.class)
                .chatLanguageModel(null) // 注入您的ChatLanguageModel
                .tools(new ExpertTools())
                .build();

        // 2. 执行任务
        return chiefAnalyst.orchestrate(businessProblem);
    }

    public static void main(String[] args) {
        AircraftMarketingMultiAgent multiAgentSystem = new AircraftMarketingMultiAgent();
        String businessProblem = "为我们这架5年机龄的波音737-800，寻找3个最合适的买家，并给出一个合理的报价范围。";
        
        // 模拟运行
        System.out.println("Business Problem: " + businessProblem);
        System.out.println("--- Chief Agent is thinking... ---");
        
        // 模拟主Agent的思考和行动
        ExpertTools tools = new ExpertTools();
        String customerAnalysis = tools.analyzeCustomer("所有对中短程窄体机有需求的客户");
        String valuationAnalysis = tools.evaluateAircraft("5年机龄的波音737-800");
        String marketAnalysis = tools.researchMarket("中短程窄体机市场");
        
        System.out.println("--- Chief Agent received results: ---");
        System.out.println("Customer Analysis: " + customerAnalysis);
        System.out.println("Valuation Analysis: " + valuationAnalysis);
        System.out.println("Market Analysis: " + marketAnalysis);
        
        System.out.println("--- Chief Agent is generating final report... ---");
        String finalReport = String.format(
            "## 最终策略报告\n\n" +
            "**1. 飞机价值评估**：\n   - %s\n\n" +
            "**2. 目标客户分析**：\n   - %s\n\n" +
            "**3. 市场洞察**：\n   - %s\n\n" +
            "**4. 综合建议**：\n   - 建议优先接触客户'A'。\n   - 建议报价范围为3600万-3800万美元。\n   - 注意市场竞争风险，制定灵活的谈判策略。",
            valuationAnalysis, customerAnalysis, marketAnalysis
        );
        
        System.out.println(finalReport);
    }
}
