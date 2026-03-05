package com.aircraft.marketing.mass.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 飞机营销中心的数据模型集合
 * 
 * @author Your Name
 * @since 1.0.0
 */

// ==================== 请求模型 ====================

/**
 * 营销决策请求
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketingDecisionRequest {
    private String aircraftId;
    private String aircraftModel;
    private int manufactureYear;
    private double flightHours;
    private String targetRegion;
    private String businessGoal;
}

// ==================== 客户相关模型 ====================

/**
 * 客户画像
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerProfile {
    private String customerId;
    private String companyName;
    private String region;
    private int fleetSize;
    private double annualRevenue;
    private List<String> currentFleet;
    private String recentActivity;
    private String financialHealth;
    private double potentialScore;
    private String reasoning;
}

/**
 * 客户分析结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerAnalysisResult {
    private CustomerProfile topCustomer;
    private List<CustomerProfile> alternativeCustomers;
    private int totalCandidates;
    private LocalDateTime analysisTimestamp;
}

// ==================== 估值相关模型 ====================

/**
 * 飞机估值结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValuationResult {
    private String aircraftId;
    private double baseValue;
    private double minValue;
    private double maxValue;
    private double recommendedPrice;
    private String marketPosition;
    private double confidence;
    private Map<String, Double> factors;
    private LocalDateTime valuationDate;
}

/**
 * 估值区间
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ValuationRange {
    private double minValue;
    private double maxValue;
}

// ==================== 市场情报相关模型 ====================

/**
 * 市场情报分析结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketIntelligenceResult {
    private String aircraftModel;
    private String targetRegion;
    private String trend;
    private List<String> keyInsights;
    private List<String> opportunities;
    private List<String> risks;
    private double confidence;
    private List<String> sources;
    private LocalDateTime analysisDate;
}

// ==================== 综合报告模型 ====================

/**
 * 营销策略综合报告
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketingStrategyReport {
    private String aircraftId;
    private CustomerProfile recommendedCustomer;
    private ValuationRange valuationRange;
    private String marketTrend;
    private String strategyRecommendation;
    private double confidenceScore;
    private LocalDateTime generatedAt;
}
