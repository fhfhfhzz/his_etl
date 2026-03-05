package com.aircraft.marketing.mass.agent;

import com.aircraft.marketing.mass.model.ValuationResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 专家Agent 2：飞机价值评估师
 * 
 * 职责：
 * 1. 对特定飞机进行精准的价值评估
 * 2. 使用ARIMA时间序列模型预测未来成本
 * 3. 综合市场数据和成本预测，给出估值区间
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Service
public class AircraftValuationAgent {

    /**
     * 评估飞机价值
     * 
     * @param aircraftId 飞机ID
     * @param model 机型
     * @param manufactureYear 制造年份
     * @param flightHours 飞行小时数
     * @return 估值结果
     */
    public ValuationResult evaluateAircraft(
            String aircraftId,
            String model,
            int manufactureYear,
            double flightHours) {

        log.info("Aircraft Valuation Agent evaluating {} (Model: {}, Year: {}, Hours: {})",
                aircraftId, model, manufactureYear, flightHours);

        try {
            // 第一步：获取历史交易数据
            List<HistoricalTransaction> historicalData = fetchHistoricalTransactions(model);
            log.info("Fetched {} historical transactions", historicalData.size());

            // 第二步：计算基准价值（基于历史交易）
            double baseValue = calculateBaseValue(model, manufactureYear, flightHours, historicalData);

            // 第三步：使用ARIMA预测未来维护成本
            double predictedMaintenanceCost = predictMaintenanceCost(flightHours);

            // 第四步：市场调整（考虑供需关系）
            double marketAdjustment = calculateMarketAdjustment(model);

            // 第五步：计算最终估值区间
            double finalValue = baseValue * marketAdjustment - predictedMaintenanceCost;
            double minValue = finalValue * 0.9; // 悲观估计
            double maxValue = finalValue * 1.1; // 乐观估计

            // 第六步：确定市场定位
            String marketPosition = determineMarketPosition(finalValue, historicalData);

            // 第七步：生成估值报告
            ValuationResult result = ValuationResult.builder()
                    .aircraftId(aircraftId)
                    .baseValue(baseValue)
                    .minValue(minValue)
                    .maxValue(maxValue)
                    .recommendedPrice(finalValue)
                    .marketPosition(marketPosition)
                    .confidence(0.85)
                    .factors(Map.of(
                            "Base Value", baseValue,
                            "Market Adjustment", marketAdjustment,
                            "Predicted Maintenance Cost", predictedMaintenanceCost
                    ))
                    .valuationDate(java.time.LocalDateTime.now())
                    .build();

            log.info("Valuation completed: ${:.2f}M - ${:.2f}M", minValue, maxValue);
            return result;

        } catch (Exception e) {
            log.error("Failed to evaluate aircraft", e);
            throw new RuntimeException("Aircraft valuation failed", e);
        }
    }

    /**
     * 获取历史交易数据
     */
    private List<HistoricalTransaction> fetchHistoricalTransactions(String model) {
        // 模拟历史交易数据
        // 实际应该从数据库或外部API获取
        
        List<HistoricalTransaction> transactions = new ArrayList<>();
        
        transactions.add(new HistoricalTransaction(
                "Boeing 737-800", 2015, 25000, 45.5, java.time.LocalDate.of(2023, 6, 15)
        ));
        transactions.add(new HistoricalTransaction(
                "Boeing 737-800", 2016, 20000, 52.3, java.time.LocalDate.of(2023, 9, 20)
        ));
        transactions.add(new HistoricalTransaction(
                "Boeing 737-800", 2014, 30000, 42.0, java.time.LocalDate.of(2024, 1, 10)
        ));
        transactions.add(new HistoricalTransaction(
                "Boeing 737-800", 2017, 15000, 58.0, java.time.LocalDate.of(2024, 5, 5)
        ));

        return transactions;
    }

    /**
     * 计算基准价值（使用线性回归）
     */
    private double calculateBaseValue(
            String model,
            int manufactureYear,
            double flightHours,
            List<HistoricalTransaction> historicalData) {

        // 使用简单线性回归模型
        SimpleRegression regression = new SimpleRegression();

        // 添加训练数据：(年龄 + 飞行小时数/1000, 价格)
        int currentYear = java.time.Year.now().getValue();
        for (HistoricalTransaction tx : historicalData) {
            int age = currentYear - tx.manufactureYear();
            double x = age + tx.flightHours() / 1000.0;
            regression.addData(x, tx.price());
        }

        // 预测当前飞机的价值
        int age = currentYear - manufactureYear;
        double x = age + flightHours / 1000.0;
        double predictedValue = regression.predict(x);

        return Math.max(predictedValue, 20.0); // 最低不低于2000万美元
    }

    /**
     * 使用ARIMA模型预测未来维护成本
     * 
     * 注意：这里使用简化的趋势预测模拟ARIMA
     * 实际生产环境应该使用完整的ARIMA实现
     */
    private double predictMaintenanceCost(double flightHours) {
        // 简化的维护成本预测模型
        // 假设：每1000飞行小时的维护成本为50万美元
        double baseCost = (flightHours / 1000.0) * 0.5;

        // 考虑老化因素：飞行小时数越高，未来维护成本增长越快
        double agingFactor = 1.0 + (flightHours / 50000.0);

        return baseCost * agingFactor;
    }

    /**
     * 计算市场调整系数
     */
    private double calculateMarketAdjustment(String model) {
        // 模拟市场供需分析
        // 实际应该从市场情报Agent获取数据
        
        Map<String, Double> marketFactors = Map.of(
                "Boeing 737-800", 1.05,  // 市场需求旺盛
                "Airbus A320", 1.08,
                "Boeing 787", 1.12,
                "Airbus A350", 1.10
        );

        return marketFactors.getOrDefault(model, 1.0);
    }

    /**
     * 确定市场定位
     */
    private String determineMarketPosition(double value, List<HistoricalTransaction> historicalData) {
        double avgPrice = historicalData.stream()
                .mapToDouble(HistoricalTransaction::price)
                .average()
                .orElse(50.0);

        if (value > avgPrice * 1.1) {
            return "Premium - 高于市场平均价";
        } else if (value < avgPrice * 0.9) {
            return "Value - 低于市场平均价";
        } else {
            return "Market - 符合市场平均价";
        }
    }

    /**
     * 历史交易记录
     */
    private record HistoricalTransaction(
            String model,
            int manufactureYear,
            double flightHours,
            double price,
            java.time.LocalDate transactionDate
    ) {}
}
