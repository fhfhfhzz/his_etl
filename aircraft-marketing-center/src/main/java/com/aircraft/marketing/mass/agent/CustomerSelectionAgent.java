package com.aircraft.marketing.mass.agent;

import com.aircraft.marketing.mass.model.CustomerAnalysisResult;
import com.aircraft.marketing.mass.model.CustomerProfile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 专家Agent 1：客户选型分析师
 * 
 * 职责：
 * 1. 从海量销售线索中筛选高潜力客户
 * 2. 使用XGBoost模型对客户进行潜力评分
 * 3. 分析客户的购买力、机队匹配度、战略意图
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Service
public class CustomerSelectionAgent {

    @Value("${mass.agents.customer-analyst.model-path}")
    private String modelPath;

    /**
     * 分析并筛选潜在客户
     * 
     * @param aircraftModel 飞机型号
     * @param targetRegion 目标区域
     * @return 客户分析结果
     */
    public CustomerAnalysisResult analyzeCustomers(String aircraftModel, String targetRegion) {
        log.info("Customer Selection Agent analyzing customers for {} in {}", aircraftModel, targetRegion);

        try {
            // 第一步：从数据库获取潜在客户列表
            List<CustomerProfile> candidates = fetchCandidateCustomers(aircraftModel, targetRegion);
            log.info("Found {} candidate customers", candidates.size());

            // 第二步：特征工程 - 提取关键特征
            List<CustomerWithFeatures> customersWithFeatures = candidates.stream()
                    .map(this::extractFeatures)
                    .collect(Collectors.toList());

            // 第三步：使用XGBoost模型进行评分
            List<CustomerWithScore> scoredCustomers = customersWithFeatures.stream()
                    .map(this::scoreCustomer)
                    .sorted(Comparator.comparingDouble(CustomerWithScore::score).reversed())
                    .collect(Collectors.toList());

            // 第四步：选择Top 5客户
            List<CustomerProfile> topCustomers = scoredCustomers.stream()
                    .limit(5)
                    .map(c -> {
                        CustomerProfile profile = c.customer();
                        profile.setPotentialScore(c.score());
                        profile.setReasoning(generateReasoning(c));
                        return profile;
                    })
                    .collect(Collectors.toList());

            // 第五步：生成分析报告
            CustomerAnalysisResult result = CustomerAnalysisResult.builder()
                    .topCustomer(topCustomers.get(0))
                    .alternativeCustomers(topCustomers.subList(1, topCustomers.size()))
                    .totalCandidates(candidates.size())
                    .analysisTimestamp(java.time.LocalDateTime.now())
                    .build();

            log.info("Customer analysis completed. Top customer: {}", result.getTopCustomer().getCompanyName());
            return result;

        } catch (Exception e) {
            log.error("Failed to analyze customers", e);
            throw new RuntimeException("Customer analysis failed", e);
        }
    }

    /**
     * 从数据库获取候选客户
     */
    private List<CustomerProfile> fetchCandidateCustomers(String aircraftModel, String targetRegion) {
        // 模拟从数据库查询
        // 实际应该调用Repository查询CRM数据
        
        List<CustomerProfile> candidates = new ArrayList<>();
        
        // 示例数据
        candidates.add(CustomerProfile.builder()
                .customerId("CUST001")
                .companyName("东方航空")
                .region("Asia-Pacific")
                .fleetSize(350)
                .annualRevenue(15000.0)
                .currentFleet(Arrays.asList("Boeing 737", "Airbus A320"))
                .recentActivity("Expressed interest in fleet expansion")
                .financialHealth("Strong")
                .build());

        candidates.add(CustomerProfile.builder()
                .customerId("CUST002")
                .companyName("南方航空")
                .region("Asia-Pacific")
                .fleetSize(420)
                .annualRevenue(18000.0)
                .currentFleet(Arrays.asList("Boeing 737", "Boeing 787"))
                .recentActivity("Recently retired 10 older aircraft")
                .financialHealth("Strong")
                .build());

        candidates.add(CustomerProfile.builder()
                .customerId("CUST003")
                .companyName("春秋航空")
                .region("Asia-Pacific")
                .fleetSize(120)
                .annualRevenue(5000.0)
                .currentFleet(Arrays.asList("Airbus A320"))
                .recentActivity("Expanding domestic routes")
                .financialHealth("Moderate")
                .build());

        return candidates;
    }

    /**
     * 特征工程：提取客户的关键特征
     */
    private CustomerWithFeatures extractFeatures(CustomerProfile customer) {
        Map<String, Double> features = new HashMap<>();

        // 特征1：财务实力（年收入 / 1000）
        features.put("financial_strength", customer.getAnnualRevenue() / 1000.0);

        // 特征2：机队规模
        features.put("fleet_size", (double) customer.getFleetSize());

        // 特征3：机队匹配度（是否已有同类机型）
        features.put("fleet_compatibility", customer.getCurrentFleet().stream()
                .anyMatch(model -> model.contains("Boeing 737")) ? 1.0 : 0.5);

        // 特征4：财务健康度
        features.put("financial_health", switch (customer.getFinancialHealth()) {
            case "Strong" -> 1.0;
            case "Moderate" -> 0.6;
            case "Weak" -> 0.3;
            default -> 0.5;
        });

        // 特征5：近期活跃度
        features.put("recent_activity", customer.getRecentActivity().contains("interest") ? 1.0 : 0.5);

        return new CustomerWithFeatures(customer, features);
    }

    /**
     * 使用XGBoost模型对客户进行评分
     * 
     * 注意：这里使用简化的线性模型模拟XGBoost
     * 实际生产环境应该加载训练好的XGBoost模型文件
     */
    private CustomerWithScore scoreCustomer(CustomerWithFeatures customerWithFeatures) {
        Map<String, Double> features = customerWithFeatures.features();

        // 模拟XGBoost评分（实际应该调用模型推理）
        double score = features.get("financial_strength") * 0.3
                + features.get("fleet_size") * 0.2
                + features.get("fleet_compatibility") * 0.25
                + features.get("financial_health") * 0.15
                + features.get("recent_activity") * 0.1;

        // 归一化到0-100
        score = Math.min(100.0, score * 10);

        return new CustomerWithScore(customerWithFeatures.customer(), score, features);
    }

    /**
     * 生成评分推理解释
     */
    private String generateReasoning(CustomerWithScore scored) {
        StringBuilder reasoning = new StringBuilder();
        
        reasoning.append("评分依据：");
        
        if (scored.features().get("financial_strength") > 10) {
            reasoning.append("财务实力雄厚；");
        }
        
        if (scored.features().get("fleet_size") > 200) {
            reasoning.append("大型航空公司，机队规模大；");
        }
        
        if (scored.features().get("fleet_compatibility") > 0.8) {
            reasoning.append("已有同类机型，维护成本低；");
        }
        
        if (scored.features().get("recent_activity") > 0.8) {
            reasoning.append("近期表现出购买意向。");
        }

        return reasoning.toString();
    }

    /**
     * 带特征的客户
     */
    private record CustomerWithFeatures(CustomerProfile customer, Map<String, Double> features) {}

    /**
     * 带评分的客户
     */
    private record CustomerWithScore(CustomerProfile customer, double score, Map<String, Double> features) {}
}
